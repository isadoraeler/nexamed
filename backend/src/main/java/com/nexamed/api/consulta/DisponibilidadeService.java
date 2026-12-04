package com.nexamed.api.consulta;

import com.nexamed.api.erro.NaoEncontradoException;
import com.nexamed.api.erro.RegraDeNegocioException;
import com.nexamed.api.horario.HorarioAtendimento;
import com.nexamed.api.horario.HorarioAtendimentoRepository;
import com.nexamed.api.medico.Medico;
import com.nexamed.api.medico.MedicoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class DisponibilidadeService {

    private final MedicoRepository medicoRepository;
    private final HorarioAtendimentoRepository horarioRepository;
    private final ConsultaRepository consultaRepository;
    private final Clock clock;

    public DisponibilidadeService(MedicoRepository medicoRepository,
                                  HorarioAtendimentoRepository horarioRepository,
                                  ConsultaRepository consultaRepository,
                                  Clock clock) {
        this.medicoRepository = medicoRepository;
        this.horarioRepository = horarioRepository;
        this.consultaRepository = consultaRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public HorariosDisponiveisResponse calcular(Long medicoId, LocalDate data) {
        Medico medico = medicoRepository.findById(medicoId)
                .orElseThrow(() -> new NaoEncontradoException("Médico não encontrado"));

        if (data.isBefore(LocalDate.now(clock))) {
            throw new RegraDeNegocioException("A data não pode estar no passado");
        }

        int duracao = medico.getEspecialidade().getDuracaoMinutos();
        LocalDateTime agora = LocalDateTime.now(clock);

        List<Consulta> ocupadas = consultaRepository.buscarAgendadasDoDia(
                medicoId, StatusConsulta.AGENDADA,
                data.atStartOfDay(), data.plusDays(1).atStartOfDay());

        List<HorarioAtendimento> atendimentos =
                horarioRepository.findByMedicoIdAndDiaSemana(medicoId, data.getDayOfWeek())
                        .stream()
                        .sorted(Comparator.comparing(HorarioAtendimento::getHoraInicio))
                        .toList();

        List<HorariosDisponiveisResponse.Faixa> livres = new ArrayList<>();
        for (HorarioAtendimento atendimento : atendimentos) {
            LocalDateTime inicio = data.atTime(atendimento.getHoraInicio());
            LocalDateTime limite = data.atTime(atendimento.getHoraFim());

            while (!inicio.plusMinutes(duracao).isAfter(limite)) {
                LocalDateTime fim = inicio.plusMinutes(duracao);
                if (inicio.isAfter(agora) && !temConflito(ocupadas, inicio, fim)) {
                    livres.add(new HorariosDisponiveisResponse.Faixa(
                            inicio.toLocalTime(), fim.toLocalTime()));
                }
                inicio = fim;
            }
        }
        return new HorariosDisponiveisResponse(medicoId, data, duracao, livres);
    }

    private boolean temConflito(List<Consulta> ocupadas, LocalDateTime inicio, LocalDateTime fim) {
        return ocupadas.stream().anyMatch(c ->
                c.getDataHoraInicio().isBefore(fim) && inicio.isBefore(c.getDataHoraFim()));
    }
}