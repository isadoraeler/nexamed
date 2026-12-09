package com.nexamed.api.consulta;

import com.nexamed.api.erro.ConflitoException;
import com.nexamed.api.erro.NaoEncontradoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;

@Service
public class ConsultaStatusService {

    private static final Duration ANTECEDENCIA_MINIMA = Duration.ofHours(24);

    private final ConsultaRepository consultaRepository;
    private final Clock clock;

    public ConsultaStatusService(ConsultaRepository consultaRepository, Clock clock) {
        this.consultaRepository = consultaRepository;
        this.clock = clock;
    }

    @Transactional
    public Consulta cancelar(Long id, String emailPaciente) {
        Consulta consulta = consultaRepository.findByIdAndPacienteUsuarioEmail(id, emailPaciente)
                .orElseThrow(() -> new NaoEncontradoException("Consulta não encontrada"));
        exigirAgendada(consulta, "canceladas");

        Duration antecedencia = Duration.between(LocalDateTime.now(clock), consulta.getDataHoraInicio());
        if (antecedencia.compareTo(ANTECEDENCIA_MINIMA) < 0) {
            throw new ConflitoException(
                    "O cancelamento só é permitido com pelo menos 24 horas de antecedência");
        }

        consulta.cancelar();
        return consulta;
    }

    @Transactional
    public Consulta concluir(Long id, String emailMedico) {
        Consulta consulta = consultaRepository.findByIdAndMedicoUsuarioEmail(id, emailMedico)
                .orElseThrow(() -> new NaoEncontradoException("Consulta não encontrada"));
        exigirAgendada(consulta, "concluídas");

        if (consulta.getDataHoraInicio().isAfter(LocalDateTime.now(clock))) {
            throw new ConflitoException("A consulta só pode ser concluída depois do horário de início");
        }

        consulta.concluir();
        return consulta;
    }

    private void exigirAgendada(Consulta consulta, String acao) {
        if (consulta.getStatus() != StatusConsulta.AGENDADA) {
            throw new ConflitoException("Apenas consultas agendadas podem ser " + acao);
        }
    }
}