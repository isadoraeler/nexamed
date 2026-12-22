package com.nexamed.api.consulta;

import com.nexamed.api.auditoria.AcaoAuditoria;
import com.nexamed.api.auditoria.AuditoriaService;
import com.nexamed.api.erro.ConflitoException;
import com.nexamed.api.erro.FusoHorarioInvalidoException;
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
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.zone.ZoneRules;
import java.time.format.DateTimeParseException;

@Service
public class AgendamentoService {

    private static final ZoneId ZONA_CLINICA = ZoneId.of("America/Sao_Paulo");

    private final PacienteRepository pacienteRepository;
    private final MedicoRepository medicoRepository;
    private final ConsultaRepository consultaRepository;
    private final DisponibilidadeService disponibilidadeService;
    private final AuditoriaService auditoriaService;
    private final Clock clock;

    public AgendamentoService(PacienteRepository pacienteRepository,
                              MedicoRepository medicoRepository,
                              ConsultaRepository consultaRepository,
                              DisponibilidadeService disponibilidadeService,
                              AuditoriaService auditoriaService,
                              Clock clock) {
        this.pacienteRepository = pacienteRepository;
        this.medicoRepository = medicoRepository;
        this.consultaRepository = consultaRepository;
        this.disponibilidadeService = disponibilidadeService;
        this.auditoriaService = auditoriaService;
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

        OffsetDateTime inicioComOffset;
        try {
            inicioComOffset = OffsetDateTime.parse(dados.dataHoraInicio());
        } catch (DateTimeParseException e) {
            throw new FusoHorarioInvalidoException(
                    "Data e hora inválidas. Informe a data e hora no formato ISO 8601 com offset de fuso horário, "
                            + "por exemplo: 2026-12-07T09:30:00-03:00.");
        }
        validarOffsetSaoPaulo(inicioComOffset);

        LocalDateTime inicio = inicioComOffset.toInstant()
                .atZone(ZONA_CLINICA)
                .toLocalDateTime();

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

        Consulta consulta = consultaRepository.save(new Consulta(paciente, medico, inicio, fim));
        auditoriaService.registrar(
                emailPaciente, AcaoAuditoria.CONSULTA_AGENDADA, "consultaId=" + consulta.getId());
        return consulta;
    }

    private void validarOffsetSaoPaulo(OffsetDateTime dataHora) {
        ZoneRules regras = ZONA_CLINICA.getRules();
        OffsetDateTime esperado = dataHora.atZoneSameInstant(ZONA_CLINICA).toOffsetDateTime();
        if (!regras.isValidOffset(dataHora.toLocalDateTime(), dataHora.getOffset())) {
            throw new FusoHorarioInvalidoException(
                    "O offset do fuso horário informado não corresponde à zona America/Sao_Paulo. " +
                            "Informe o horário com o offset da clínica (exemplo: -03:00).");
        }
        if (!esperado.getOffset().equals(dataHora.getOffset())) {
            throw new FusoHorarioInvalidoException(
                    "O offset do fuso horário informado não corresponde ao offset da clínica America/Sao_Paulo " +
                            "para este instante. Esperado: " + esperado.getOffset() + ", informado: " +
                            dataHora.getOffset() + ".");
        }
    }
}
