package com.nexamed.api.seguranca;

import com.nexamed.api.usuario.Perfil;
import com.nexamed.api.usuario.Usuario;
import com.nexamed.api.usuario.UsuarioRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

// Sobe a aplicação inteira (com banco em memória) e chama as rotas pelo MockMvc,
// passando pela cadeia real de filtros de segurança.
@SpringBootTest
abstract class SegurancaTestBase {

    // Corpos VÁLIDOS: o Spring valida o corpo antes de checar o perfil,
    // então um corpo inválido daria 400 e esconderia o 403.
    protected static final String CORPO_ESPECIALIDADE =
            "{\"nome\":\"Teste de seguranca\",\"duracaoMinutos\":30}";
    protected static final String CORPO_MEDICO =
            "{\"nome\":\"Dr. Teste\",\"email\":\"medico-seg@teste.com\",\"senha\":\"Medico1234\","
                    + "\"crm\":\"123456/ES\",\"especialidadeId\":1}";
    protected static final String CORPO_HORARIO =
            "{\"diaSemana\":\"MONDAY\",\"horaInicio\":\"08:00\",\"horaFim\":\"12:00\"}";
    protected static final String CORPO_CONSULTA =
            "{\"medicoId\":1,\"dataHoraInicio\":\"2026-12-28T09:30:00-03:00\"}";

    @Autowired
    protected WebApplicationContext contexto;
    @Autowired
    protected UsuarioRepository usuarioRepository;
    @Autowired
    protected JwtService jwtService;
    @Value("${jwt.secret}")
    protected String segredo;

    protected MockMvc mockMvc;
    protected Usuario paciente;
    protected Usuario medico;
    protected Usuario admin;
    protected String tokenPaciente;
    protected String tokenMedico;
    protected String tokenAdmin;

    @BeforeEach
    void prepararUsuariosETokens() {
        mockMvc = MockMvcBuilders.webAppContextSetup(contexto)
                .apply(springSecurity())
                .build();

        paciente = usuarioRepository.save(
                new Usuario("Paciente Seguranca", "seg-paciente@teste.com", "hash", Perfil.PACIENTE));
        medico = usuarioRepository.save(
                new Usuario("Medico Seguranca", "seg-medico@teste.com", "hash", Perfil.MEDICO));
        admin = usuarioRepository.save(
                new Usuario("Admin Seguranca", "seg-admin@teste.com", "hash", Perfil.ADMIN));

        tokenPaciente = jwtService.gerarToken(paciente);
        tokenMedico = jwtService.gerarToken(medico);
        tokenAdmin = jwtService.gerarToken(admin);
    }

    @AfterEach
    void removerUsuarios() {
        usuarioRepository.deleteAll(List.of(paciente, medico, admin));
    }

    protected ResultActions chamar(String metodo, String caminho, String token, String corpo)
            throws Exception {
        MockHttpServletRequestBuilder requisicao = request(HttpMethod.valueOf(metodo), caminho);
        if (token != null) {
            requisicao.header("Authorization", "Bearer " + token);
        }
        if (corpo != null) {
            requisicao.contentType(MediaType.APPLICATION_JSON).content(corpo);
        }
        return mockMvc.perform(requisicao);
    }

    protected static String corpoPara(String metodo) {
        return "GET".equals(metodo) ? null : "{}";
    }
}