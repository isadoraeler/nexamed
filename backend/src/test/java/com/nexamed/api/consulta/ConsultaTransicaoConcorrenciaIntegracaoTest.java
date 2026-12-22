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
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class ConsultaTransicaoConcorrenciaIntegracaoTest {

    private static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");
    private static final AtomicInteger SEQUENCIA = new AtomicInteger();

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

    @Autowired
    private PlatformTransactionManager transactionManager;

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
        emailPaciente = "concorrencia.paciente." + numero + "@teste.com";
        emailMedico = "concorrencia.medico." + numero + "@teste.com";

        usuarioPaciente = usuarioRepository.saveAndFlush(new Usuario(
                "Paciente Concorrencia", emailPaciente,
                passwordEncoder.encode("Senha1234"), Perfil.PACIENTE));
        paciente = pacienteRepository.saveAndFlush(new Paciente(
                usuarioPaciente,
                String.format("7%010d", numero),
                "27999990000",
                LocalDate.of(1990, 1, 1),
                true,
                "1.0",
                "a".repeat(64),
                Instant.parse("2026-12-05T13:00:00Z")));

        usuarioMedico = usuarioRepository.saveAndFlush(new Usuario(
                "Medico Concorrencia", emailMedico,
                passwordEncoder.encode("Senha1234"), Perfil.MEDICO));
        especialidade = especialidadeRepository.saveAndFlush(
                new Especialidade("Especialidade Concorrencia " + numero, 45));
        medico = medicoRepository.saveAndFlush(
                new Medico(usuarioMedico, String.format("%06d/RJ", numero), especialidade));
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
    void cancelamentosSimultaneosGeramUmaUnicaTransicaoEAuditoria() throws Exception {
        criarConsulta(LocalDateTime.now(clock).plusHours(48));

        List<Resultado> resultados = executarSimultaneamente(
                () -> statusService.cancelar(consultaId, emailPaciente));

        assertEquals(1, resultados.stream().filter(Resultado::sucesso).count());
        assertEquals(1, resultados.stream().filter(r -> r.erro() instanceof ConflitoException).count());
        assertEquals(StatusConsulta.CANCELADA,
                consultaRepository.findById(consultaId).orElseThrow().getStatus());
        assertEquals(1, logsDaAcao(emailPaciente, AcaoAuditoria.CONSULTA_CANCELADA).size());
    }

    @Test
    void conclusoesSimultaneasGeramUmaUnicaTransicaoEAuditoria() throws Exception {
        criarConsulta(LocalDateTime.now(clock).minusHours(1));

        List<Resultado> resultados = executarSimultaneamente(
                () -> statusService.concluir(consultaId, emailMedico));

        assertEquals(1, resultados.stream().filter(Resultado::sucesso).count());
        assertEquals(1, resultados.stream().filter(r -> r.erro() instanceof ConflitoException).count());
        assertEquals(StatusConsulta.CONCLUIDA,
                consultaRepository.findById(consultaId).orElseThrow().getStatus());
        assertEquals(1, logsDaAcao(emailMedico, AcaoAuditoria.CONSULTA_CONCLUIDA).size());
    }

    @Test
    void segundaTransicaoBloqueiaAteCommitDaPrimeiraEEncontraEstadoAtualizado() throws Exception {
        criarConsulta(LocalDateTime.now(clock).plusHours(48));
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<Throwable> segundaTransicao = executarAposCommit(executor);

            Throwable erro = segundaTransicao.get(10, TimeUnit.SECONDS);

            assertInstanceOf(ConflitoException.class, erro,
                    "A segunda transicao deve encontrar a consulta ja cancelada");
            assertEquals(StatusConsulta.CANCELADA,
                    consultaRepository.findById(consultaId).orElseThrow().getStatus());
            assertEquals(1, logsDaAcao(emailPaciente, AcaoAuditoria.CONSULTA_CANCELADA).size());
        } finally {
            executor.shutdownNow();
        }
    }

    private Future<Throwable> executarAposCommit(ExecutorService executor) {
        Future<Throwable>[] referencia = new Future[1];
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            statusService.cancelar(consultaId, emailPaciente);

            referencia[0] = executor.submit(() -> {
                try {
                    statusService.cancelar(consultaId, emailPaciente);
                    return null;
                } catch (Throwable t) {
                    return t;
                }
            });

            assertThrows(TimeoutException.class,
                    () -> referencia[0].get(300, TimeUnit.MILLISECONDS),
                    "A segunda transacao deve aguardar o bloqueio da primeira");
        });
        return referencia[0];
    }

    private List<Resultado> executarSimultaneamente(
            Supplier<Consulta> operacao) throws Exception {
        CountDownLatch prontos = new CountDownLatch(2);
        CountDownLatch largada = new CountDownLatch(1);
        Callable<Resultado> tarefa = () -> {
            prontos.countDown();
            largada.await(5, TimeUnit.SECONDS);
            try {
                return new Resultado(operacao.get().getStatus(), null);
            } catch (Throwable t) {
                return new Resultado(null, t);
            }
        };
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Resultado> primeiro = executor.submit(tarefa);
            Future<Resultado> segundo = executor.submit(tarefa);
            assertTrue(prontos.await(5, TimeUnit.SECONDS));
            largada.countDown();
            return List.of(primeiro.get(10, TimeUnit.SECONDS),
                    segundo.get(10, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }

    private void criarConsulta(LocalDateTime inicio) {
        Consulta consulta = consultaRepository.saveAndFlush(
                new Consulta(paciente, medico, inicio, inicio.plusMinutes(45)));
        consultaId = consulta.getId();
    }

    private List<LogAuditoria> logsDaAcao(String email, AcaoAuditoria acao) {
        return logAuditoriaRepository.findTop100ByOrderByIdDesc().stream()
                .filter(log -> email.equals(log.getUsuario()))
                .filter(log -> log.getAcao() == acao)
                .toList();
    }

    private record Resultado(StatusConsulta status, Throwable erro) {
        boolean sucesso() {
            return erro == null;
        }
    }
}
