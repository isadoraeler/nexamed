package com.nexamed.api.consulta;

import com.nexamed.api.auditoria.AcaoAuditoria;
import com.nexamed.api.auditoria.LogAuditoria;
import com.nexamed.api.auditoria.LogAuditoriaRepository;
import com.nexamed.api.erro.ConflitoException;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class AgendamentoConcorrenciaIntegracaoTest {

    private static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");
    private static final AtomicInteger SEQUENCIA = new AtomicInteger();
    private static final DateTimeFormatter FORMATO_COM_OFFSET =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    @Autowired
    private AgendamentoService agendamentoService;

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

    @Autowired
    private PlatformTransactionManager transactionManager;

    private String emailPaciente1;
    private String emailPaciente2;
    private String emailMedico;
    private Paciente paciente1;
    private Paciente paciente2;
    private Medico medico;
    private Especialidade especialidade;
    private Usuario usuarioPaciente1;
    private Usuario usuarioPaciente2;
    private Usuario usuarioMedico;
    private final List<Long> consultaIds = new ArrayList<>();

    @BeforeEach
    void preparar() {
        int numero = SEQUENCIA.incrementAndGet();
        emailPaciente1 = "agendamento.concorrencia.p1." + numero + "@teste.com";
        emailPaciente2 = "agendamento.concorrencia.p2." + numero + "@teste.com";
        emailMedico = "agendamento.concorrencia.medico." + numero + "@teste.com";

        usuarioPaciente1 = usuarioRepository.saveAndFlush(new Usuario(
                "Paciente Um", emailPaciente1,
                passwordEncoder.encode("Senha1234"), Perfil.PACIENTE));
        paciente1 = pacienteRepository.saveAndFlush(new Paciente(
                usuarioPaciente1, String.format("6%010d", numero * 2 - 1),
                "27999990000", LocalDate.of(1990, 1, 1), true,
                "1.0", "a".repeat(64), Instant.parse("2026-12-05T13:00:00Z")));

        usuarioPaciente2 = usuarioRepository.saveAndFlush(new Usuario(
                "Paciente Dois", emailPaciente2,
                passwordEncoder.encode("Senha1234"), Perfil.PACIENTE));
        paciente2 = pacienteRepository.saveAndFlush(new Paciente(
                usuarioPaciente2, String.format("6%010d", numero * 2),
                "27999990001", LocalDate.of(1990, 1, 1), true,
                "1.0", "a".repeat(64), Instant.parse("2026-12-05T13:00:00Z")));

        usuarioMedico = usuarioRepository.saveAndFlush(new Usuario(
                "Medico Concorrencia", emailMedico,
                passwordEncoder.encode("Senha1234"), Perfil.MEDICO));
        especialidade = especialidadeRepository.saveAndFlush(
                new Especialidade("Especialidade Agendamento " + numero, 45));
        medico = medicoRepository.saveAndFlush(
                new Medico(usuarioMedico, String.format("%06d/SP", numero), especialidade));
        horarioAtendimentoRepository.saveAndFlush(new HorarioAtendimento(
                medico, DayOfWeek.MONDAY, LocalTime.of(8, 0), LocalTime.of(18, 0)));
    }

    @AfterEach
    void limparDadosDoTeste() {
        consultaRepository.deleteAllById(consultaIds);
        consultaRepository.flush();
        List<LogAuditoria> logs = logAuditoriaRepository.findTop100ByOrderByIdDesc()
                .stream()
                .filter(log -> emailPaciente1.equals(log.getUsuario())
                        || emailPaciente2.equals(log.getUsuario())
                        || emailMedico.equals(log.getUsuario()))
                .toList();
        logAuditoriaRepository.deleteAll(logs);
        horarioAtendimentoRepository.deleteAll(
                horarioAtendimentoRepository.findByMedicoId(medico.getId()));
        medicoRepository.delete(medico);
        pacienteRepository.delete(paciente1);
        pacienteRepository.delete(paciente2);
        usuarioRepository.delete(usuarioPaciente1);
        usuarioRepository.delete(usuarioPaciente2);
        usuarioRepository.delete(usuarioMedico);
        especialidadeRepository.delete(especialidade);
    }

    @Test
    void doisPacientesNoMesmoHorarioDoMedicoGeramUmaUnicaConsultaEAuditoria() throws Exception {
        String dataHora = dataHoraFutura(9, 30);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.CountDownLatch prontos = new java.util.concurrent.CountDownLatch(2);
            java.util.concurrent.CountDownLatch largada = new java.util.concurrent.CountDownLatch(1);
            Future<Throwable> primeiro = executor.submit(() -> {
                prontos.countDown();
                largada.await(5, TimeUnit.SECONDS);
                try {
                    Consulta consulta = agendamentoService.agendar(
                            emailPaciente1, new ConsultaRequest(medico.getId(), dataHora));
                    synchronized (consultaIds) {
                        consultaIds.add(consulta.getId());
                    }
                    return null;
                } catch (Throwable t) {
                    return t;
                }
            });
            Future<Throwable> segundo = executor.submit(() -> {
                prontos.countDown();
                largada.await(5, TimeUnit.SECONDS);
                try {
                    Consulta consulta = agendamentoService.agendar(
                            emailPaciente2, new ConsultaRequest(medico.getId(), dataHora));
                    synchronized (consultaIds) {
                        consultaIds.add(consulta.getId());
                    }
                    return null;
                } catch (Throwable t) {
                    return t;
                }
            });
            assertTrue(prontos.await(5, TimeUnit.SECONDS));
            largada.countDown();
            List<Throwable> erros = java.util.Arrays.asList(
                    primeiro.get(10, TimeUnit.SECONDS),
                    segundo.get(10, TimeUnit.SECONDS));

            assertEquals(1, erros.stream().filter(java.util.Objects::isNull).count());
            assertEquals(1, erros.stream().filter(e -> e instanceof ConflitoException).count());
            assertEquals(1, consultaRepository.findAll().stream()
                    .filter(c -> c.getMedico().getId().equals(medico.getId()))
                    .count());
            long logsAgendamento = logAuditoriaRepository.findTop100ByOrderByIdDesc().stream()
                    .filter(log -> emailPaciente1.equals(log.getUsuario())
                            || emailPaciente2.equals(log.getUsuario()))
                    .filter(log -> log.getAcao() == AcaoAuditoria.CONSULTA_AGENDADA)
                    .count();
            assertEquals(1, logsAgendamento);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void segundoAgendamentoAguardaCommitDoPrimeiroEEncontraHorarioOcupado() throws Exception {
        String dataHora = dataHoraFutura(9, 30);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<Throwable> segundo = executarAposCommit(executor, dataHora);

            Throwable erro = segundo.get(10, TimeUnit.SECONDS);

            assertInstanceOf(ConflitoException.class, erro);
            assertEquals(1, consultaRepository.findAll().stream()
                    .filter(c -> c.getMedico().getId().equals(medico.getId()))
                    .count());
        } finally {
            executor.shutdownNow();
        }
    }

    private Future<Throwable> executarAposCommit(ExecutorService executor, String dataHora) {
        Future<Throwable>[] referencia = new Future[1];
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Consulta consulta = agendamentoService.agendar(
                    emailPaciente1, new ConsultaRequest(medico.getId(), dataHora));
            consultaIds.add(consulta.getId());

            referencia[0] = executor.submit(() -> {
                try {
                    Consulta segunda = agendamentoService.agendar(
                            emailPaciente2, new ConsultaRequest(medico.getId(), dataHora));
                    consultaIds.add(segunda.getId());
                    return null;
                } catch (Throwable t) {
                    return t;
                }
            });

            assertThrows(TimeoutException.class,
                    () -> referencia[0].get(300, TimeUnit.MILLISECONDS),
                    "O segundo agendamento deve aguardar o bloqueio do medico");
        });
        return referencia[0];
    }

    private String dataHoraFutura(int hora, int minuto) {
        LocalDateTime agora = LocalDateTime.now(clock);
        LocalDate data = agora.toLocalDate();
        while (data.getDayOfWeek() != DayOfWeek.MONDAY) {
            data = data.plusDays(1);
        }
        LocalDateTime inicio = data.atTime(hora, minuto);
        if (!inicio.isAfter(agora)) {
            inicio = inicio.plusWeeks(1);
        }
        return inicio.atZone(ZONA).format(FORMATO_COM_OFFSET);
    }
}
