package com.nexamed.api.consulta;

import com.nexamed.api.auditoria.AcaoAuditoria;
import com.nexamed.api.auditoria.AuditoriaService;
import com.nexamed.api.auditoria.LogAuditoria;
import com.nexamed.api.auditoria.LogAuditoriaRepository;
import com.nexamed.api.especialidade.Especialidade;
import com.nexamed.api.especialidade.EspecialidadeRepository;
import com.nexamed.api.horario.HorarioAtendimento;
import com.nexamed.api.horario.HorarioAtendimentoRepository;
import com.nexamed.api.medico.Medico;
import com.nexamed.api.medico.MedicoRepository;
import com.nexamed.api.paciente.Paciente;
import com.nexamed.api.paciente.PacienteRepository;
import com.nexamed.api.usuario.Perfil;
import com.nexamed.api.usuario.Usuario;
import com.nexamed.api.usuario.UsuarioRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;

@SpringBootTest
class ConsultaAuditoriaTransacionalIntegracaoTest {

    private static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");
    private static final AtomicInteger SEQUENCIA = new AtomicInteger();

    @Autowired
    private AgendamentoService agendamentoService;

    @Autowired
    private ConsultaStatusService statusService;

    @Autowired
    private ConsultaRepository consultaRepository;

    @Autowired
    private PacienteRepository pacienteRepository;

    @Autowired
    private MedicoRepository medicoRepository;

    @Autowired
    private EspecialidadeRepository especialidadeRepository;

    @Autowired
    private HorarioAtendimentoRepository horarioAtendimentoRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private LogAuditoriaRepository logAuditoriaRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private Clock clock;

    @MockitoSpyBean
    private AuditoriaService auditoriaService;

    private String emailPaciente;
    private String emailMedico;
    private Paciente paciente;
    private Medico medico;
    private Especialidade especialidade;
    private Usuario usuarioPaciente;
    private Usuario usuarioMedico;
    private Long consultaId;

    @BeforeEach
    void preparar() {
        int numero = SEQUENCIA.incrementAndGet();
        emailPaciente = "transacional.paciente." + numero + "@teste.com";
        emailMedico = "transacional.medico." + numero + "@teste.com";

        usuarioPaciente = usuarioRepository.saveAndFlush(new Usuario(
                "Paciente Transacional", emailPaciente,
                passwordEncoder.encode("Senha1234"), Perfil.PACIENTE));
        paciente = pacienteRepository.saveAndFlush(new Paciente(
                usuarioPaciente,
                String.format("8%010d", numero),
                "27999990000",
                LocalDate.of(1990, 1, 1),
                true,
                "1.0",
                "a".repeat(64),
                Instant.parse("2026-12-05T13:00:00Z")));

        usuarioMedico = usuarioRepository.saveAndFlush(new Usuario(
                "Medico Transacional", emailMedico,
                passwordEncoder.encode("Senha1234"), Perfil.MEDICO));
        especialidade = especialidadeRepository.saveAndFlush(
                new Especialidade("Especialidade Transacional " + numero, 45));
        medico = medicoRepository.saveAndFlush(
                new Medico(usuarioMedico, String.format("%06d/SP", numero), especialidade));
        horarioAtendimentoRepository.saveAndFlush(new HorarioAtendimento(
                medico, DayOfWeek.MONDAY, LocalTime.of(8, 0), LocalTime.of(18, 0)));
    }

    @AfterEach
    void limparDadosDoTeste() {
        if (consultaId != null) {
            consultaRepository.deleteById(consultaId);
        }
        consultaRepository.flush();
        List<LogAuditoria> logs = logAuditoriaRepository.findTop100ByOrderByIdDesc()
                .stream()
                .filter(log -> emailPaciente.equals(log.getUsuario())
                        || emailMedico.equals(log.getUsuario()))
                .toList();
        logAuditoriaRepository.deleteAll(logs);
        horarioAtendimentoRepository.deleteAll(
                horarioAtendimentoRepository.findByMedicoId(medico.getId()));
        medicoRepository.delete(medico);
        pacienteRepository.delete(paciente);
        usuarioRepository.delete(usuarioPaciente);
        usuarioRepository.delete(usuarioMedico);
        especialidadeRepository.delete(especialidade);
    }

    @Test
    void agendamentoRegistraAuditoriaNaMesmaTransacao() {
        Consulta consulta = agendar(proximaSegunda());

        List<LogAuditoria> logs = logsDaAcao(emailPaciente, AcaoAuditoria.CONSULTA_AGENDADA);
        assertEquals(1, logs.size());
        assertEquals("consultaId=" + consulta.getId(), logs.get(0).getDetalhe());
    }

    @Test
    void agendamentoFazRollbackQuandoAuditoriaFalha() {
        doThrow(new IllegalStateException("falha simulada na auditoria"))
                .when(auditoriaService)
                .registrar(anyString(), eq(AcaoAuditoria.CONSULTA_AGENDADA), anyString());

        assertThrows(IllegalStateException.class, () -> agendar(proximaSegunda()));

        assertTrue(consultaRepository.findByMedicoUsuarioEmailOrderByDataHoraInicioAsc(emailMedico)
                .isEmpty(), "A consulta nao pode permanecer persistida quando a auditoria falha");
        assertTrue(logsDaAcao(emailPaciente, AcaoAuditoria.CONSULTA_AGENDADA).isEmpty());
    }

    @Test
    void cancelamentoRegistraAuditoriaNaMesmaTransacao() {
        Consulta consulta = criarConsulta(LocalDateTime.now(clock).plusHours(48));

        Consulta cancelada = statusService.cancelar(consulta.getId(), emailPaciente);

        assertEquals(StatusConsulta.CANCELADA, cancelada.getStatus());
        List<LogAuditoria> logs = logsDaAcao(emailPaciente, AcaoAuditoria.CONSULTA_CANCELADA);
        assertEquals(1, logs.size());
        assertEquals("consultaId=" + consulta.getId(), logs.get(0).getDetalhe());
    }

    @Test
    void cancelamentoFazRollbackDoStatusQuandoAuditoriaFalha() {
        Consulta consulta = criarConsulta(LocalDateTime.now(clock).plusHours(48));
        doThrow(new IllegalStateException("falha simulada na auditoria"))
                .when(auditoriaService)
                .registrar(anyString(), eq(AcaoAuditoria.CONSULTA_CANCELADA), anyString());

        assertThrows(IllegalStateException.class,
                () -> statusService.cancelar(consulta.getId(), emailPaciente));

        assertEquals(StatusConsulta.AGENDADA,
                consultaRepository.findById(consulta.getId()).orElseThrow().getStatus());
        assertTrue(logsDaAcao(emailPaciente, AcaoAuditoria.CONSULTA_CANCELADA).isEmpty());
    }

    @Test
    void conclusaoRegistraAuditoriaNaMesmaTransacao() {
        Consulta consulta = criarConsulta(LocalDateTime.now(clock).minusHours(1));

        Consulta concluida = statusService.concluir(consulta.getId(), emailMedico);

        assertEquals(StatusConsulta.CONCLUIDA, concluida.getStatus());
        List<LogAuditoria> logs = logsDaAcao(emailMedico, AcaoAuditoria.CONSULTA_CONCLUIDA);
        assertEquals(1, logs.size());
        assertEquals("consultaId=" + consulta.getId(), logs.get(0).getDetalhe());
    }

    @Test
    void conclusaoFazRollbackDoStatusQuandoAuditoriaFalha() {
        Consulta consulta = criarConsulta(LocalDateTime.now(clock).minusHours(1));
        doThrow(new IllegalStateException("falha simulada na auditoria"))
                .when(auditoriaService)
                .registrar(anyString(), eq(AcaoAuditoria.CONSULTA_CONCLUIDA), anyString());

        assertThrows(IllegalStateException.class,
                () -> statusService.concluir(consulta.getId(), emailMedico));

        assertEquals(StatusConsulta.AGENDADA,
                consultaRepository.findById(consulta.getId()).orElseThrow().getStatus());
        assertTrue(logsDaAcao(emailMedico, AcaoAuditoria.CONSULTA_CONCLUIDA).isEmpty());
    }

    private Consulta agendar(LocalDate data) {
        LocalDateTime inicio = data.atTime(9, 30);
        String dataHora = inicio.atZone(ZONA)
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX"));
        Consulta consulta = agendamentoService.agendar(
                emailPaciente, new ConsultaRequest(medico.getId(), dataHora));
        consultaId = consulta.getId();
        return consulta;
    }

    private Consulta criarConsulta(LocalDateTime inicio) {
        Consulta consulta = consultaRepository.saveAndFlush(
                new Consulta(paciente, medico, inicio, inicio.plusMinutes(45)));
        consultaId = consulta.getId();
        return consulta;
    }

    private List<LogAuditoria> logsDaAcao(String email, AcaoAuditoria acao) {
        return logAuditoriaRepository.findTop100ByOrderByIdDesc().stream()
                .filter(log -> email.equals(log.getUsuario()))
                .filter(log -> log.getAcao() == acao)
                .toList();
    }

    private LocalDate proximaSegunda() {
        LocalDateTime agora = LocalDateTime.now(clock);
        LocalDate data = agora.toLocalDate();
        while (data.getDayOfWeek() != DayOfWeek.MONDAY) {
            data = data.plusDays(1);
        }
        if (!data.atTime(9, 30).isAfter(agora)) {
            data = data.plusWeeks(1);
        }
        return data;
    }
}
