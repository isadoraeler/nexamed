package com.nexamed.api.seguranca;

import com.nexamed.api.auditoria.LogAuditoria;
import com.nexamed.api.auditoria.LogAuditoriaRepository;
import com.nexamed.api.consulta.Consulta;
import com.nexamed.api.consulta.ConsultaRepository;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SegurancaAutorizacaoTest extends SegurancaTestBase {

    private static final ZoneId ZONA_CLINICA = ZoneId.of("America/Sao_Paulo");
    private static final AtomicInteger SEQUENCIAL = new AtomicInteger();

    @Autowired
    private EspecialidadeRepository especialidadeRepository;
    @Autowired
    private MedicoRepository medicoRepository;
    @Autowired
    private HorarioAtendimentoRepository horarioAtendimentoRepository;
    @Autowired
    private PacienteRepository pacienteRepository;
    @Autowired
    private ConsultaRepository consultaRepository;
    @Autowired
    private LogAuditoriaRepository logAuditoriaRepository;
    @Autowired
    private Clock clock;

    private final Set<String> emailsUsados = new HashSet<>();
    private final Set<String> emailsUsuariosExtras = new HashSet<>();
    private final Set<String> nomesEspecialidadesCriadas = new HashSet<>();

    @BeforeEach
    void iniciarRastreamento() {
        emailsUsados.add(paciente.getEmail());
        emailsUsados.add(medico.getEmail());
        emailsUsados.add(admin.getEmail());
    }

    // Executa antes do @AfterEach da classe base, que remove os usuários dos três perfis.
    @AfterEach
    void limparDadosDeAutorizacao() {
        List<Medico> medicosDoTeste = medicoRepository.findAll().stream()
                .filter(m -> emailsUsados.contains(m.getUsuario().getEmail()))
                .toList();
        List<Paciente> pacientesDoTeste = pacienteRepository.findAll().stream()
                .filter(p -> emailsUsados.contains(p.getUsuario().getEmail()))
                .toList();

        Set<Long> medicoIds = medicosDoTeste.stream()
                .map(Medico::getId)
                .collect(Collectors.toSet());
        Set<Long> pacienteIds = pacientesDoTeste.stream()
                .map(Paciente::getId)
                .collect(Collectors.toSet());

        List<Consulta> consultasDoTeste = consultaRepository.findAll().stream()
                .filter(c -> medicoIds.contains(c.getMedico().getId())
                        || pacienteIds.contains(c.getPaciente().getId()))
                .toList();
        if (!consultasDoTeste.isEmpty()) {
            consultaRepository.deleteAll(consultasDoTeste);
        }

        for (Medico medicoDoTeste : medicosDoTeste) {
            List<HorarioAtendimento> horarios =
                    horarioAtendimentoRepository.findByMedicoId(medicoDoTeste.getId());
            if (!horarios.isEmpty()) {
                horarioAtendimentoRepository.deleteAll(horarios);
            }
        }

        if (!medicosDoTeste.isEmpty()) {
            medicoRepository.deleteAll(medicosDoTeste);
        }
        if (!pacientesDoTeste.isEmpty()) {
            pacienteRepository.deleteAll(pacientesDoTeste);
        }

        for (String email : emailsUsuariosExtras) {
            usuarioRepository.findByEmail(email).ifPresent(usuarioRepository::delete);
        }

        List<Especialidade> especialidadesDoTeste = especialidadeRepository.findAll().stream()
                .filter(e -> nomesEspecialidadesCriadas.contains(e.getNome()))
                .toList();
        if (!especialidadesDoTeste.isEmpty()) {
            especialidadeRepository.deleteAll(especialidadesDoTeste);
        }

        List<LogAuditoria> logsDoTeste = logAuditoriaRepository.findAll().stream()
                .filter(log -> emailsUsados.contains(log.getUsuario()))
                .toList();
        if (!logsDoTeste.isEmpty()) {
            logAuditoriaRepository.deleteAll(logsDoTeste);
        }

        emailsUsados.clear();
        emailsUsuariosExtras.clear();
        nomesEspecialidadesCriadas.clear();
    }

    // ---------- Sem permissão: respostas 403 ----------

    static Stream<Arguments> rotasExclusivasDeAdmin() {
        return Stream.of(
                Arguments.of("POST", "/especialidades", CORPO_ESPECIALIDADE),
                Arguments.of("PUT", "/especialidades/1", CORPO_ESPECIALIDADE),
                Arguments.of("POST", "/medicos", CORPO_MEDICO),
                Arguments.of("POST", "/medicos/1/horarios", CORPO_HORARIO),
                Arguments.of("GET", "/auditoria", (Object) null)
        );
    }

    @ParameterizedTest(name = "PACIENTE em {0} {1} deve responder 403")
    @MethodSource("rotasExclusivasDeAdmin")
    void pacienteNaoAcessaRecursosExclusivosDeAdmin(String metodo, String caminho, String corpo)
            throws Exception {
        chamar(metodo, caminho, tokenPaciente, corpo)
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest(name = "MEDICO em {0} {1} deve responder 403")
    @MethodSource("rotasExclusivasDeAdmin")
    void medicoNaoAcessaRecursosExclusivosDeAdmin(String metodo, String caminho, String corpo)
            throws Exception {
        chamar(metodo, caminho, tokenMedico, corpo)
                .andExpect(status().isForbidden());
    }

    static Stream<Arguments> rotasDeConsultaDePacienteOuMedico() {
        return Stream.of(
                Arguments.of("POST", "/consultas", CORPO_CONSULTA),
                Arguments.of("PATCH", "/consultas/1/cancelar", (Object) null),
                Arguments.of("PATCH", "/consultas/1/concluir", (Object) null),
                Arguments.of("GET", "/consultas", (Object) null)
        );
    }

    @ParameterizedTest(name = "ADMIN em {0} {1} deve responder 403")
    @MethodSource("rotasDeConsultaDePacienteOuMedico")
    void adminNaoAcessaRotasDeConsultaDePacienteOuMedico(String metodo, String caminho, String corpo)
            throws Exception {
        chamar(metodo, caminho, tokenAdmin, corpo)
                .andExpect(status().isForbidden());
    }

    static Stream<Arguments> rotasExclusivasDePacienteEmConsultas() {
        return Stream.of(
                Arguments.of("POST", "/consultas", CORPO_CONSULTA),
                Arguments.of("PATCH", "/consultas/1/cancelar", (Object) null)
        );
    }

    @ParameterizedTest(name = "MEDICO em {0} {1} deve responder 403")
    @MethodSource("rotasExclusivasDePacienteEmConsultas")
    void medicoNaoAcessaRotasExclusivasDePaciente(String metodo, String caminho, String corpo)
            throws Exception {
        chamar(metodo, caminho, tokenMedico, corpo)
                .andExpect(status().isForbidden());
    }

    @Test
    void pacienteNaoAcessaConclusaoDeConsulta() throws Exception {
        chamar("PATCH", "/consultas/1/concluir", tokenPaciente, null)
                .andExpect(status().isForbidden());
    }

    // ---------- ADMIN acessando recursos administrativos ----------

    @Test
    void adminPodeCriarEspecialidade() throws Exception {
        String nome = "Especialidade Admin " + SEQUENCIAL.incrementAndGet();
        nomesEspecialidadesCriadas.add(nome);

        chamar("POST", "/especialidades", tokenAdmin, corpoEspecialidade(nome))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nome").value(nome));
    }

    @Test
    void adminPodeAtualizarEspecialidade() throws Exception {
        Especialidade especialidade = criarEspecialidade();
        String novoNome = "Especialidade Atualizada " + SEQUENCIAL.incrementAndGet();
        nomesEspecialidadesCriadas.add(novoNome);

        chamar("PUT", "/especialidades/" + especialidade.getId(), tokenAdmin,
                corpoEspecialidade(novoNome))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value(novoNome));
    }

    @Test
    void adminPodeCadastrarMedico() throws Exception {
        Especialidade especialidade = criarEspecialidade();
        int numero = SEQUENCIAL.incrementAndGet();
        String email = "medico.admin." + numero + "@teste.com";
        String crm = String.format("%06d/ES", 100000 + numero);
        emailsUsados.add(email);
        emailsUsuariosExtras.add(email);

        String corpo = String.format(
                "{\"nome\":\"Dr. Admin Teste\",\"email\":\"%s\",\"senha\":\"Medico1234\","
                        + "\"crm\":\"%s\",\"especialidadeId\":%d}",
                email, crm, especialidade.getId());

        chamar("POST", "/medicos", tokenAdmin, corpo)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.crm").value(crm));
    }

    @Test
    void adminPodeCadastrarHorarioDeAtendimento() throws Exception {
        Especialidade especialidade = criarEspecialidade();
        Medico medicoDoTeste = criarMedico(medico, especialidade);

        chamar("POST", "/medicos/" + medicoDoTeste.getId() + "/horarios",
                tokenAdmin, CORPO_HORARIO)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.diaSemana").value("MONDAY"));
    }

    @Test
    void adminPodeConsultarAuditoria() throws Exception {
        chamar("GET", "/auditoria", tokenAdmin, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    // ---------- PACIENTE e MEDICO acessando recursos permitidos ----------

    @Test
    void pacientePodeListarSuasConsultas() throws Exception {
        chamar("GET", "/consultas", tokenPaciente, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    void pacientePodeAgendarConsulta() throws Exception {
        Especialidade especialidade = criarEspecialidade();
        Medico medicoDoTeste = criarMedico(medico, especialidade);
        criarPaciente(paciente);

        LocalDate data = LocalDate.now(clock).plusDays(2);
        LocalDateTime inicio = data.atTime(LocalTime.of(9, 0));
        criarHorario(medicoDoTeste, data.getDayOfWeek(), LocalTime.of(8, 0), LocalTime.of(12, 0));

        String corpo = String.format(
                "{\"medicoId\":%d,\"dataHoraInicio\":\"%s\"}",
                medicoDoTeste.getId(), formatarComOffset(inicio));

        chamar("POST", "/consultas", tokenPaciente, corpo)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("AGENDADA"));
    }

    @Test
    void pacientePodeCancelarConsultaPropria() throws Exception {
        Especialidade especialidade = criarEspecialidade();
        Medico medicoDoTeste = criarMedico(medico, especialidade);
        Paciente pacienteDoTeste = criarPaciente(paciente);
        LocalDateTime inicio = LocalDateTime.now(clock).plusHours(48);
        Consulta consulta = consultaRepository.save(
                new Consulta(pacienteDoTeste, medicoDoTeste, inicio, inicio.plusMinutes(30)));

        chamar("PATCH", "/consultas/" + consulta.getId() + "/cancelar", tokenPaciente, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELADA"));
    }

    @Test
    void medicoPodeListarSuasConsultas() throws Exception {
        chamar("GET", "/consultas", tokenMedico, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    void medicoPodeConcluirConsultaPropria() throws Exception {
        Especialidade especialidade = criarEspecialidade();
        Medico medicoDoTeste = criarMedico(medico, especialidade);
        Paciente pacienteDoTeste = criarPaciente(paciente);
        LocalDateTime inicio = LocalDateTime.now(clock).minusHours(2);
        Consulta consulta = consultaRepository.save(
                new Consulta(pacienteDoTeste, medicoDoTeste, inicio, inicio.plusMinutes(30)));

        chamar("PATCH", "/consultas/" + consulta.getId() + "/concluir", tokenMedico, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONCLUIDA"));
    }

    // ---------- Rotas abertas a qualquer usuário autenticado ----------

    @ParameterizedTest(name = "{0} pode acessar GET /me")
    @EnumSource(Perfil.class)
    void qualquerPerfilAutenticadoAcessaMe(Perfil perfil) throws Exception {
        chamar("GET", "/me", tokenPara(perfil), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.perfil").value(perfil.name()));
    }

    @ParameterizedTest(name = "{0} pode acessar GET /especialidades")
    @EnumSource(Perfil.class)
    void qualquerPerfilAutenticadoListaEspecialidades(Perfil perfil) throws Exception {
        chamar("GET", "/especialidades", tokenPara(perfil), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @ParameterizedTest(name = "{0} pode acessar GET /medicos")
    @EnumSource(Perfil.class)
    void qualquerPerfilAutenticadoListaMedicos(Perfil perfil) throws Exception {
        chamar("GET", "/medicos", tokenPara(perfil), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @ParameterizedTest(name = "{0} pode acessar GET de horarios do medico")
    @EnumSource(Perfil.class)
    void qualquerPerfilAutenticadoListaHorariosDoMedico(Perfil perfil) throws Exception {
        Especialidade especialidade = criarEspecialidade();
        Medico medicoDoTeste = criarMedico(medico, especialidade);

        chamar("GET", "/medicos/" + medicoDoTeste.getId() + "/horarios", tokenPara(perfil), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @ParameterizedTest(name = "{0} pode acessar GET de horarios disponiveis")
    @EnumSource(Perfil.class)
    void qualquerPerfilAutenticadoConsultaHorariosDisponiveis(Perfil perfil) throws Exception {
        Especialidade especialidade = criarEspecialidade();
        Medico medicoDoTeste = criarMedico(medico, especialidade);
        LocalDate data = LocalDate.now(clock).plusDays(2);
        criarHorario(medicoDoTeste, data.getDayOfWeek(), LocalTime.of(8, 0), LocalTime.of(12, 0));

        chamar("GET", "/medicos/" + medicoDoTeste.getId()
                        + "/horarios-disponiveis?data=" + data, tokenPara(perfil), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(data.toString()))
                .andExpect(jsonPath("$.horarios").isArray())
                .andExpect(jsonPath("$.horarios[0]").exists());
    }

    private String tokenPara(Perfil perfil) {
        return switch (perfil) {
            case PACIENTE -> tokenPaciente;
            case MEDICO -> tokenMedico;
            case ADMIN -> tokenAdmin;
        };
    }

    private Especialidade criarEspecialidade() {
        String nome = "Especialidade Autorizacao " + SEQUENCIAL.incrementAndGet();
        nomesEspecialidadesCriadas.add(nome);
        return especialidadeRepository.save(new Especialidade(nome, 30));
    }

    private Medico criarMedico(Usuario usuario, Especialidade especialidade) {
        emailsUsados.add(usuario.getEmail());
        String crm = String.format("%06d/ES", 100000 + SEQUENCIAL.incrementAndGet());
        return medicoRepository.save(new Medico(usuario, crm, especialidade));
    }

    private Paciente criarPaciente(Usuario usuario) {
        emailsUsados.add(usuario.getEmail());
        String cpf = String.format("%011d", 70000000000L + SEQUENCIAL.incrementAndGet());
        return pacienteRepository.save(new Paciente(
                usuario,
                cpf,
                "11999999999",
                LocalDate.of(1990, 1, 1),
                true,
                "1.0",
                "hash-teste",
                Instant.now(clock)));
    }

    private HorarioAtendimento criarHorario(Medico medicoDoTeste, DayOfWeek diaSemana,
                                            LocalTime horaInicio, LocalTime horaFim) {
        return horarioAtendimentoRepository.save(
                new HorarioAtendimento(medicoDoTeste, diaSemana, horaInicio, horaFim));
    }

    private static String corpoEspecialidade(String nome) {
        return String.format("{\"nome\":\"%s\",\"duracaoMinutos\":30}", nome);
    }

    private static String formatarComOffset(LocalDateTime dataHora) {
        return dataHora.atZone(ZONA_CLINICA)
                .toOffsetDateTime()
                .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }
}
