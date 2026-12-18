package com.nexamed.api.medico;

import com.nexamed.api.erro.ApiExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MedicoControllerValidationTest {

    private MedicoService service;
    private MockMvc mockMvc;

    @BeforeEach
    void configurar() {
        service = mock(MedicoService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new MedicoController(service))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    private String corpoComSenha(String senha) {
        return "{\"nome\":\"Dr. Carlos Teste\",\"email\":\"carlos@teste.com\",\"senha\":\""
                + senha + "\",\"crm\":\"123456/ES\",\"especialidadeId\":1}";
    }

    @Test
    void rejeitaSenhaAcimaDe72BytesAntesDeChamarOServico() throws Exception {
        String senha = "é".repeat(37); // 37 caracteres = 74 bytes UTF-8
        assertEquals(74, senha.getBytes(StandardCharsets.UTF_8).length);

        mockMvc.perform(post("/medicos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .characterEncoding("UTF-8")
                        .content(corpoComSenha(senha)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("Dados inválidos"))
                .andExpect(jsonPath("$.erros.senha").value("A senha deve ter no máximo 72 bytes (UTF-8)"));

        verifyNoInteractions(service);
    }

    @Test
    void rejeitaSenhaComMenosDe8CaracteresAntesDeChamarOServico() throws Exception {
        mockMvc.perform(post("/medicos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .characterEncoding("UTF-8")
                        .content(corpoComSenha("1234567")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("Dados inválidos"))
                .andExpect(jsonPath("$.erros.senha").value("A senha deve ter no mínimo 8 caracteres"));

        verifyNoInteractions(service);
    }
}
