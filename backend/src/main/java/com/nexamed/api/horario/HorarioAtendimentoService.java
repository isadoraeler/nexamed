package com.nexamed.api.horario;

import com.nexamed.api.erro.ConflitoException;
import com.nexamed.api.erro.NaoEncontradoException;
import com.nexamed.api.erro.RegraDeNegocioException;
import com.nexamed.api.medico.Medico;
import com.nexamed.api.medico.MedicoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
public class HorarioAtendimentoService {

    private final HorarioAtendimentoRepository repositorio;
    private final MedicoRepository medicoRepository;

    public HorarioAtendimentoService(HorarioAtendimentoRepository repositorio,
                                     MedicoRepository medicoRepository) {
        this.repositorio = repositorio;
        this.medicoRepository = medicoRepository;
    }

    @Transactional
    public HorarioAtendimento cadastrar(Long medicoId, HorarioAtendimentoRequest dados) {
        Medico medico = medicoRepository.findById(medicoId)
                .orElseThrow(() -> new NaoEncontradoException("Médico não encontrado"));

        if (!dados.horaInicio().isBefore(dados.horaFim())) {
            throw new RegraDeNegocioException("A hora de início deve ser anterior à hora de fim");
        }

        boolean conflito = repositorio.findByMedicoIdAndDiaSemana(medicoId, dados.diaSemana())
                .stream()
                .anyMatch(h -> h.sobrepoe(dados.horaInicio(), dados.horaFim()));
        if (conflito) {
            throw new ConflitoException(
                    "Este horário se sobrepõe a outro horário de atendimento do médico");
        }

        return repositorio.save(new HorarioAtendimento(
                medico, dados.diaSemana(), dados.horaInicio(), dados.horaFim()));
    }

    @Transactional(readOnly = true)
    public List<HorarioAtendimento> listar(Long medicoId) {
        if (!medicoRepository.existsById(medicoId)) {
            throw new NaoEncontradoException("Médico não encontrado");
        }
        return repositorio.findByMedicoId(medicoId).stream()
                .sorted(Comparator
                        .comparing((HorarioAtendimento h) -> h.getDiaSemana().getValue())
                        .thenComparing(HorarioAtendimento::getHoraInicio))
                .toList();
    }
}