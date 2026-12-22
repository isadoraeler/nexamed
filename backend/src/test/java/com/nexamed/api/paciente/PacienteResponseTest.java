package com.nexamed.api.paciente;

import com.nexamed.api.usuario.Perfil;
import com.nexamed.api.usuario.Usuario;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class PacienteResponseTest {

    private static final String TERMO_HASH = "a".repeat(64);
    private static final Instant CONSENTIMENTO_EM = Instant.parse("2026-12-05T13:00:00Z");

    private Paciente paciente(String cpf) {
        return new Paciente(
                new Usuario("Ana Teste", "ana@teste.com", "senha-bcrypt-secreta", Perfil.PACIENTE),
                cpf, "27999990000", LocalDate.of(1998, 3, 10), true,
                "1.0", TERMO_HASH, CONSENTIMENTO_EM);
    }

    @Test
    void mascaraOCpfNaResposta() {
        PacienteResponse resposta = PacienteResponse.de(paciente("98765432100"));

        assertEquals("***.654.321-**", resposta.cpf());
    }

    @Test
    void naoExpoeOCpfCompletoEmNenhumCampo() {
        PacienteResponse resposta = PacienteResponse.de(paciente("98765432100"));

        assertFalse(resposta.toString().contains("98765432100"));
        assertFalse(resposta.cpf().matches(".*\\d{11}.*"));
    }

    @Test
    void naoTemCampoDeSenha() {
        PacienteResponse resposta = PacienteResponse.de(paciente("98765432100"));

        assertFalse(resposta.toString().toLowerCase().contains("senha"));
        assertFalse(resposta.toString().contains("senha-bcrypt-secreta"));
    }

    @Test
    void expoeComprovacaoDoConsentimentoDoTermo() {
        PacienteResponse resposta = PacienteResponse.de(paciente("98765432100"));

        assertEquals("1.0", resposta.termoVersao());
        assertEquals(TERMO_HASH, resposta.termoHash());
        assertEquals(CONSENTIMENTO_EM, resposta.consentimentoEm());
    }
}
