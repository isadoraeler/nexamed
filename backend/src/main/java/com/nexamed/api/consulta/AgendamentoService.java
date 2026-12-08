package com.nexamed.api.consulta;

import com.nexamed.api.erro.ConflitoException;
import com.nexamed.api.erro.NaoEncontradoException;
import com.nexamed.api.erro.RegraDeNegocioException;
import com.nexamed.api.medico.Medico;
import com.nexamed.api.medico.MedicoRepository;
import com.nexamed.api.paciente.Paciente;
import com.nexamed.api.paciente.PacienteRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

@Service
public class AgendamentoService {

    private final PacienteRepository pacienteRepository;
    private final MedicoRepository medicoRepository;
    private final ConsultaRepository consultaRepository;
    private final DisponibilidadeService disponibilidadeService;
    private final Clock clock;

    public AgendamentoService(PacienteRepository pacienteRepository,
                              MedicoRepository medicoRepository,
                              ConsultaRepository consultaRepository,
                              DisponibilidadeService disponibilidadeService,
                              Clock clock) {
        this.pacienteRepository = pacienteRepository;
        this.medicoRepository = medicoRepository;
        this.consultaRepository = consultaRepository;
        this.disponibilidadeService = disponibilidadeService;
        this.clock = clock;
    }

    @Transactional
    public Consulta agendar(String emailPaciente, ConsultaRequest dados) {
        Long pacienteId = pacienteRepository.findByUsuarioEmail(emailPaciente)
                .orElseThrow(() -> new NaoEncontradoException("Paciente não encontrado"))
                .getId();

        // ordem fixa de bloqueios (primeiro o paciente, depois o médico) evita impasses (deadlock)
        Paciente paciente = pacienteRepository.buscarParaAgendar(pacienteId)
                .orElseThrow(() -> new NaoEncontradoException("Paciente não encontrado"));
        Medico medico = medicoRepository.buscarParaAgendar(dados.medicoId())
                .orElseThrow(() -> new NaoEncontradoException("Médico não encontrado"));

        LocalDateTime inicio = dados.dataHoraInicio();
        if (!inicio.isAfter(LocalDateTime.now(clock))) {
            throw new RegraDeNegocioException("A consulta deve ser marcada para um horário futuro");
        }

        int duracao = medico.getEspecialidade().getDuracaoMinutos();
        LocalDateTime fim = inicio.plusMinutes(duracao);

        boolean horarioLivre = disponibilidadeService
                .calcular(dados.medicoId(), inicio.toLocalDate())
                .horarios().stream()
                .anyMatch(faixa -> faixa.inicio().equals(inicio.toLocalTime()));

        if (!horarioLivre) {
            if (consultaRepository.existeConflitoDoMedico(
                    dados.medicoId(), StatusConsulta.AGENDADA, inicio, fim)) {
                throw new ConflitoException("Este horário conflita com outra consulta do médico");
            }
            throw new RegraDeNegocioException(
                    "Horário indisponível: fora do atendimento do médico ou fora da grade de horários");
        }

        if (consultaRepository.existeConflitoDoPaciente(
                paciente.getId(), StatusConsulta.AGENDADA, inicio, fim)) {
            throw new ConflitoException("Você já tem uma consulta neste horário");
        }

        return consultaRepository.save(new Consulta(paciente, medico, inicio, fim));
    }
}