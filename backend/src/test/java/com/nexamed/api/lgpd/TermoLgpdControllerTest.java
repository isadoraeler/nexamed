package com.nexamed.api.lgpd;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TermoLgpdControllerTest {

    @Test
    void devolveOTermoComVersaoETexto() {
        TermoLgpdResponse termo = new TermoLgpdController().termo();

        assertEquals("1.0", termo.versao());
        assertFalse(termo.titulo().isBlank());
        assertTrue(termo.texto().contains("LGPD"));
        assertTrue(termo.texto().contains("Consentimento"));
    }
}