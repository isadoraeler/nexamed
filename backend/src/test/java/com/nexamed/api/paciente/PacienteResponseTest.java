package com.nexamed.api.paciente;

import com.nexamed.api.usuario.Perfil;
import com.nexamed.api.usuario.Usuario;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class PacienteResponseTest {

    private Paciente paciente(String cpf) {
        return new Paciente(
                new Usuario("Ana Teste", "ana@teste.com", "hash", Perfil.PACIENTE),
                cpf, "27999990000", LocalDate.of(1998, 3, 10), true,
                "1.0", "hash-ficticio", Instant.parse("2026-12-05T13:00:00Z"));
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
        assertFalse(resposta.toString().contains("hash"));
    }
}