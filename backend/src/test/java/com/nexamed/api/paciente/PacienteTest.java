package com.nexamed.api.paciente;

import com.nexamed.api.usuario.Perfil;
import com.nexamed.api.usuario.Usuario;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class PacienteTest {

    private static final String TERMO_VERSAO = "1.0";
    private static final String TERMO_HASH = "hash-ficticio";
    private static final Instant CONSENTIMENTO_EM = Instant.parse("2026-12-05T13:00:00Z");

    private Usuario usuario() {
        return new Usuario("Ana Teste", "ana@teste.com", "hash", Perfil.PACIENTE);
    }

    @Test
    void exigeOAceiteDoTermoLgpd() {
        assertThrows(IllegalArgumentException.class, () ->
                new Paciente(usuario(), "98765432100", "27999990000", LocalDate.of(1998, 3, 10),
                        false, TERMO_VERSAO, TERMO_HASH, CONSENTIMENTO_EM));
    }

    @Test
    void guardaOConsentimentoELogoDeQuandoFoiDado() {
        Paciente paciente = new Paciente(usuario(), "98765432100", "27999990000",
                LocalDate.of(1998, 3, 10), true, TERMO_VERSAO, TERMO_HASH, CONSENTIMENTO_EM);

        assertTrue(paciente.isConsentimentoLgpd());
        assertEquals(CONSENTIMENTO_EM, paciente.getConsentimentoEm());
        assertEquals(TERMO_VERSAO, paciente.getTermoVersao());
        assertEquals(TERMO_HASH, paciente.getTermoHash());
    }
}