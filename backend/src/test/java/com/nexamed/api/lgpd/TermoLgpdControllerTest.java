package com.nexamed.api.lgpd;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class TermoLgpdControllerTest {

    private static final LocalDate DATA_PUBLICACAO = LocalDate.of(2026, 12, 19);

    @Test
    void devolveOTermoComVersaoETexto() {
        TermoLgpdService termoLgpdService = new TermoLgpdService();
        TermoLgpdController termoLgpdController = new TermoLgpdController(termoLgpdService);
        TermoLgpdResponse termo = termoLgpdController.termo();

        assertEquals("1.0", termo.versao());
        assertFalse(termo.titulo().isBlank());
        assertTrue(termo.texto().contains("LGPD"));
        assertTrue(termo.texto().contains("Consentimento"));
        assertEquals(DATA_PUBLICACAO, termo.atualizadoEm());
    }

    @Test
    void mantemDataDePublicacaoFixaEntreChamadas() {
        TermoLgpdService termoLgpdService = new TermoLgpdService();
        TermoLgpdController termoLgpdController = new TermoLgpdController(termoLgpdService);

        TermoLgpdResponse primeiro = termoLgpdController.termo();
        TermoLgpdResponse segundo = termoLgpdController.termo();

        assertEquals(DATA_PUBLICACAO, primeiro.atualizadoEm());
        assertEquals(DATA_PUBLICACAO, segundo.atualizadoEm());
        assertEquals(primeiro.atualizadoEm(), segundo.atualizadoEm());
    }
}
