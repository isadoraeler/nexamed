package com.nexamed.api.consulta;

import com.nexamed.api.consulta.ConsultaRepository;
import com.nexamed.api.especialidade.Especialidade;
import com.nexamed.api.especialidade.EspecialidadeRepository;
import com.nexamed.api.horario.HorarioAtendimento;
import com.nexamed.api.horario.HorarioAtendimentoRepository;
import com.nexamed.api.medico.Medico;
import com.nexamed.api.medico.MedicoRepository;
import com.nexamed.api.paciente.Paciente;
import com.nexamed.api.paciente.PacienteRepository;
import com.nexamed.api.seguranca.JwtService;
import com.nexamed.api.usuario.Perfil;
import com.nexamed.api.usuario.Usuario;
import com.nexamed.api.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.context.WebApplicationContext;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

@SpringBootTest
class ConsultaControllerIntegracaoTest {

    private static final ZoneId ZONA_CLINICA = ZoneId.of("America/Sao_Paulo");
    private static final String EMAIL_PACIENTE = "paciente.integracao@teste.com";
    private static final String EMAIL_MEDICO = "medico.integracao@teste.com";
    private static final String CPF_PACIENTE = "11144477735";
    private static final String CRM_MEDICO = "123456/SP";

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PacienteRepository pacienteRepository;

    @Autowired
    private MedicoRepository medicoRepository;

    @Autowired
    private EspecialidadeRepository especialidadeRepository;

    @Autowired
    private HorarioAtendimentoRepository horarioAtendimentoRepository;

    @Autowired
    private ConsultaRepository consultaRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private Clock clock;

    private MockMvc mockMvc;
    private Long medicoId;

    @BeforeEach
    void preparar() {
        mockMvc = webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        // Limpa dados de testes anteriores na ordem correta (filhos antes de pais)
        consultaRepository.deleteAll();
        horarioAtendimentoRepository.deleteAll();
        medicoRepository.deleteAll();
        pacienteRepository.deleteAll();
        especialidadeRepository.deleteAll();

        Long idPaciente = getUsuarioId(EMAIL_PACIENTE);
        if (idPaciente != null) {
            usuarioRepository.deleteById(idPaciente);
        }
        Long idMedico = getUsuarioId(EMAIL_MEDICO);
        if (idMedico != null) {
            usuarioRepository.deleteById(idMedico);
        }

        // Cria usuário paciente
        Usuario usuarioPaciente = new Usuario(
                "Paciente Integracao",
                EMAIL_PACIENTE,
                passwordEncoder.encode("senha123"),
                Perfil.PACIENTE
        );
        usuarioPaciente = usuarioRepository.saveAndFlush(usuarioPaciente);

        Paciente paciente = new Paciente(
                usuarioPaciente,
                CPF_PACIENTE,
                "11999998888",
                LocalDate.of(1990, 1, 1),
                true,
                "1.0", "hash-ficticio",
                Instant.parse("2026-12-05T13:00:00Z")
        );
        pacienteRepository.saveAndFlush(paciente);

        // Cria usuário médico
        Usuario usuarioMedico = new Usuario(
                "Medico Integracao",
                EMAIL_MEDICO,
                passwordEncoder.encode("senha123"),
                Perfil.MEDICO
        );
        usuarioMedico = usuarioRepository.saveAndFlush(usuarioMedico);

        // Cria especialidade
        Especialidade especialidade = new Especialidade("Cardiologia", 45);
        especialidade = especialidadeRepository.saveAndFlush(especialidade);

        // Cria médico
        Medico medico = new Medico(usuarioMedico, CRM_MEDICO, especialidade);
        medico = medicoRepository.saveAndFlush(medico);
        medicoId = medico.getId();

        // Cria horários de atendimento para segunda-feira
        HorarioAtendimento horario1 = new HorarioAtendimento(
                medico, DayOfWeek.MONDAY, LocalTime.of(8, 0), LocalTime.of(12, 0)
        );
        HorarioAtendimento horario2 = new HorarioAtendimento(
                medico, DayOfWeek.MONDAY, LocalTime.of(14, 0), LocalTime.of(18, 0)
        );
        horarioAtendimentoRepository.save(horario1);
        horarioAtendimentoRepository.save(horario2);
    }

    private Long getUsuarioId(String email) {
        return usuarioRepository.findByEmail(email)
                .map(Usuario::getId)
                .orElse(null);
    }

    @Test
    void deveAgendarComOffsetValidoDeSaoPaulo() throws Exception {
        LocalDate segundaFeira = proximaSegundaFeira();
        LocalDateTime dataHoraInicio = segundaFeira.atTime(LocalTime.of(9, 30));
        String dataHoraInicioStr = dataHoraInicio.atZone(ZONA_CLINICA)
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX"));
        String json = String.format(
                "{\"medicoId\":%d,\"dataHoraInicio\":\"%s\"}",
                medicoId, dataHoraInicioStr);

        mockMvc.perform(post("/consultas")
                .contentType(MediaType.APPLICATION_JSON)
                .with(user(EMAIL_PACIENTE).roles("PACIENTE"))
                .content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dataHoraInicio").value(dataHoraInicioStr))
                .andExpect(jsonPath("$.dataHoraFim").value(
                        dataHoraInicio.plusMinutes(45)
                                .atZone(ZONA_CLINICA)
                                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX"))))
                .andExpect(jsonPath("$.status").value("AGENDADA"));

        boolean persistida = consultaRepository.findAll().stream()
                .anyMatch(c -> c.getMedico().getId().equals(medicoId)
                        && c.getDataHoraInicio().equals(dataHoraInicio));
        org.junit.jupiter.api.Assertions.assertTrue(persistida,
                "Consulta deveria estar persistida no H2");
    }

    @Test
    void deveRejeitarOffsetInvalidoParaSaoPaulo() throws Exception {
        LocalDate segundaFeira = proximaSegundaFeira();
        LocalDateTime dataHoraInicio = segundaFeira.atTime(LocalTime.of(9, 30));
        String dataHoraInicioStr = dataHoraInicio.atZone(ZoneId.of("America/New_York"))
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX"));

        String json = String.format(
                "{\"medicoId\":%d,\"dataHoraInicio\":\"%s\"}",
                medicoId, dataHoraInicioStr);

        mockMvc.perform(post("/consultas")
                .contentType(MediaType.APPLICATION_JSON)
                .with(user(EMAIL_PACIENTE).roles("PACIENTE"))
                .content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem")
                        .value(org.hamcrest.Matchers.containsString("offset")));

        boolean persistida = consultaRepository.findAll().stream()
                .anyMatch(c -> c.getMedico().getId().equals(medicoId)
                        && c.getDataHoraInicio().equals(dataHoraInicio));
        org.junit.jupiter.api.Assertions.assertFalse(persistida,
                "Nenhuma consulta deveria ser persistida com offset invalido");
    }

    @Test
    void deveRejeitarDataHoraSemOffset() throws Exception {
        LocalDate segundaFeira = proximaSegundaFeira();
        LocalDateTime dataHoraInicio = segundaFeira.atTime(LocalTime.of(9, 30));
        String dataHoraSemOffset = dataHoraInicio.format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"));

        String jsonSemOffset = String.format(
                "{\"medicoId\":%d,\"dataHoraInicio\":\"%s\"}",
                medicoId, dataHoraSemOffset);

        mockMvc.perform(post("/consultas")
                .contentType(MediaType.APPLICATION_JSON)
                .with(user(EMAIL_PACIENTE).roles("PACIENTE"))
                .content(jsonSemOffset))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem")
                        .value(org.hamcrest.Matchers.containsString("Data e hora inválidas")))
                .andDo(result -> {
                    String body = result.getResponse().getContentAsString();
                    assertFalse(body.contains("DateTimeParseException"), "Resposta não deve conter DateTimeParseException");
                    assertFalse(body.contains("FusoHorarioInvalidoException"), "Resposta não deve conter FusoHorarioInvalidoException");
                    assertFalse(body.contains("stack trace"), "Resposta não deve conter stack trace");
                });

        boolean persistida = consultaRepository.findAll().stream()
                .anyMatch(c -> c.getMedico().getId().equals(medicoId));
        org.junit.jupiter.api.Assertions.assertFalse(persistida,
                "Nenhuma consulta deveria ser persistida com data/hora sem offset");
    }

    @Test
    void deveRejeitarDataHoraComFormatoInvalido() throws Exception {
        String jsonFormatoInvalido = String.format(
                "{\"medicoId\":%d,\"dataHoraInicio\":\"%s\"}",
                medicoId, "data-invalida");

        mockMvc.perform(post("/consultas")
                .contentType(MediaType.APPLICATION_JSON)
                .with(user(EMAIL_PACIENTE).roles("PACIENTE"))
                .content(jsonFormatoInvalido))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem")
                        .value(org.hamcrest.Matchers.containsString("Data e hora inválidas")))
                .andDo(result -> {
                    String body = result.getResponse().getContentAsString();
                    assertFalse(body.contains("DateTimeParseException"), "Resposta não deve conter DateTimeParseException");
                    assertFalse(body.contains("FusoHorarioInvalidoException"), "Resposta não deve conter FusoHorarioInvalidoException");
                    assertFalse(body.contains("stack trace"), "Resposta não deve conter stack trace");
                });

        boolean persistida = consultaRepository.findAll().stream()
                .anyMatch(c -> c.getMedico().getId().equals(medicoId));
        org.junit.jupiter.api.Assertions.assertFalse(persistida,
                "Nenhuma consulta deveria ser persistida com formato inválido");
    }

    @Test
    void deveRejeitarDataHoraImpossivel() throws Exception {
        String dataHoraImpossivelStr = "2026-13-45T09:30:00-03:00";

        String jsonImpossivel = String.format(
                "{\"medicoId\":%d,\"dataHoraInicio\":\"%s\"}",
                medicoId, dataHoraImpossivelStr);

        mockMvc.perform(post("/consultas")
                .contentType(MediaType.APPLICATION_JSON)
                .with(user(EMAIL_PACIENTE).roles("PACIENTE"))
                .content(jsonImpossivel))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem")
                        .value(org.hamcrest.Matchers.containsString("Data e hora inválidas")))
                .andDo(result -> {
                    String body = result.getResponse().getContentAsString();
                    assertFalse(body.contains("DateTimeParseException"), "Resposta não deve conter DateTimeParseException");
                    assertFalse(body.contains("FusoHorarioInvalidoException"), "Resposta não deve conter FusoHorarioInvalidoException");
                    assertFalse(body.contains("stack trace"), "Resposta não deve conter stack trace");
                });

        boolean persistida = consultaRepository.findAll().stream()
                .anyMatch(c -> c.getMedico().getId().equals(medicoId));
        org.junit.jupiter.api.Assertions.assertFalse(persistida,
                "Nenhuma consulta deveria ser persistida com data/hora impossível");
    }

    private LocalDate proximaSegundaFeira() {
        LocalDate hoje = LocalDate.now(clock);
        while (hoje.getDayOfWeek() != DayOfWeek.MONDAY) {
            hoje = hoje.plusDays(1);
        }
        LocalDateTime agora = LocalDateTime.now(clock);
        if (hoje.equals(LocalDate.now(clock)) && agora.toLocalTime().isAfter(LocalTime.of(18, 0))) {
            hoje = hoje.plusWeeks(1);
        }
        return hoje;
    }
}
