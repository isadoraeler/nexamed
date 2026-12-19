package com.nexamed.api.erro;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ConsentimentoLgpdInvalidoExceptionTest {

    @Test
    void preservaMensagemRecebida() {
        ConsentimentoLgpdInvalidoException ex =
                new ConsentimentoLgpdInvalidoException("Mensagem de consentimento");

        assertEquals("Mensagem de consentimento", ex.getMessage());
    }

    @Test
    void handlerRetornaBadRequestSemExporDetalhesInternos() {
        ApiExceptionHandler handler = new ApiExceptionHandler();

        ResponseEntity<Map<String, String>> resposta = handler.tratarConsentimentoLgpdInvalido(
                new ConsentimentoLgpdInvalidoException("É obrigatório aceitar o termo LGPD"));

        assertEquals(HttpStatus.BAD_REQUEST, resposta.getStatusCode());
        assertEquals(Map.of("mensagem", "É obrigatório aceitar o termo LGPD"), resposta.getBody());
        String corpo = String.valueOf(resposta.getBody());
        assertFalse(corpo.contains("ConsentimentoLgpdInvalidoException"));
        assertFalse(corpo.contains("RuntimeException"));
        assertFalse(corpo.contains("com.nexamed"));
    }

    @Test
    void respondeHttp400ParaExcecaoDeConsentimento() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new ControladorComConsentimentoInvalido())
                .setControllerAdvice(new ApiExceptionHandler())
                .build();

        String corpo = mockMvc.perform(post("/teste-consentimento"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("É obrigatório aceitar o termo LGPD"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertFalse(corpo.contains("ConsentimentoLgpdInvalidoException"));
        assertFalse(corpo.contains("RuntimeException"));
        assertFalse(corpo.contains("com.nexamed"));
    }

    @RestController
    static class ControladorComConsentimentoInvalido {

        @PostMapping("/teste-consentimento")
        public void cadastrar() {
            throw new ConsentimentoLgpdInvalidoException("É obrigatório aceitar o termo LGPD");
        }
    }
}
