package com.nexamed.api.erro;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ApiExceptionHandlerErroInesperadoTest {

    private static final String DETALHE_INTERNO = "detalhe-interno-sensivel";

    private MockMvc mockMvc;

    @BeforeEach
    void configurar() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ControladorDeTeste())
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void excecaoInesperadaRetorna500ComMensagemGenericaESemDetalhes() throws Exception {
        String corpo = mockMvc.perform(get("/teste/erro"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.mensagem").value("Erro interno do servidor"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertFalse(corpo.contains(DETALHE_INTERNO));
        assertFalse(corpo.contains("IllegalStateException"));
        assertFalse(corpo.contains("com.nexamed"));
        assertFalse(corpo.contains("SELECT"));
    }

    @Test
    void accessDeniedExceptionMantem403SemExporDetalhes() throws Exception {
        String corpo = mockMvc.perform(get("/teste/negado"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensagem")
                        .value("Você não tem permissão para realizar esta operação"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertFalse(corpo.contains(DETALHE_INTERNO));
        assertFalse(corpo.contains("AccessDeniedException"));
        assertFalse(corpo.contains("com.nexamed"));
    }

    @Test
    void authenticationExceptionMantem401SemExporDetalhes() throws Exception {
        String corpo = mockMvc.perform(get("/teste/autenticacao"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensagem").value("Credenciais inválidas"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertFalse(corpo.contains(DETALHE_INTERNO));
        assertFalse(corpo.contains("BadCredentialsException"));
        assertFalse(corpo.contains("com.nexamed"));
    }

    @Test
    void metodoNaoSuportadoMantem405SemExporDetalhes() throws Exception {
        String corpo = mockMvc.perform(post("/teste/metodo"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string(HttpHeaders.ALLOW, containsString("GET")))
                .andExpect(jsonPath("$.mensagem").value("Requisição inválida"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertFalse(corpo.contains("HttpRequestMethodNotSupportedException"));
        assertFalse(corpo.contains("Request method"));
        assertFalse(corpo.contains("Supported methods"));
        assertFalse(corpo.contains("com.nexamed"));
    }

    @Test
    void tipoDeMidiaNaoSuportadoMantem415SemExporDetalhes() throws Exception {
        String corpo = mockMvc.perform(post("/teste/tipo")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("texto"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(header().string(HttpHeaders.ACCEPT,
                        containsString(MediaType.APPLICATION_JSON_VALUE)))
                .andExpect(jsonPath("$.mensagem").value("Requisição inválida"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertFalse(corpo.contains("HttpMediaTypeNotSupportedException"));
        assertFalse(corpo.contains("text/plain"));
        assertFalse(corpo.contains("Content-Type"));
        assertFalse(corpo.contains("com.nexamed"));
    }

    @RestController
    static class ControladorDeTeste {

        @GetMapping("/teste/erro")
        void erroInesperado() {
            throw new IllegalStateException(DETALHE_INTERNO + ": SELECT * FROM tabela_secreta");
        }

        @GetMapping("/teste/negado")
        void acessoNegado() {
            throw new AccessDeniedException(DETALHE_INTERNO);
        }

        @GetMapping("/teste/autenticacao")
        void falhaAutenticacao() {
            throw new BadCredentialsException(DETALHE_INTERNO);
        }

        @GetMapping("/teste/metodo")
        void metodo() {
        }

        @PostMapping(value = "/teste/tipo", consumes = MediaType.APPLICATION_JSON_VALUE)
        void tipo(@RequestBody Map<String, Object> corpo) {
        }
    }
}
