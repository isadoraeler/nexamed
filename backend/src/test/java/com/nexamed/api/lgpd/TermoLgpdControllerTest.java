package com.nexamed.api.lgpd;

import com.nexamed.api.erro.NaoEncontradoException;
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

    @Test
    void devolveVersaoOficialDoHistorico() {
        TermoLgpdService termoLgpdService = new TermoLgpdService();
        TermoLgpdController termoLgpdController = new TermoLgpdController(termoLgpdService);

        TermoLgpdResponse vigente = termoLgpdController.termo();
        TermoLgpdResponse historico = termoLgpdController.versao("1.0");

        assertEquals(vigente, historico);
    }

    @Test
    void recusaVersaoDesconhecidaDoTermo() {
        TermoLgpdController termoLgpdController = new TermoLgpdController(new TermoLgpdService());

        NaoEncontradoException ex = assertThrows(NaoEncontradoException.class,
                () -> termoLgpdController.versao("9.9"));
        assertEquals("Versão do termo não encontrada", ex.getMessage());
    }

    @Test
    void validaIntegridadePeloHistoricoDeVersoes() {
        TermoLgpdService termoLgpdService = new TermoLgpdService();
        TermoLgpdResponse vigente = termoLgpdService.obterTermo();

        assertTrue(termoLgpdService.validarIntegridade(vigente.versao(), vigente.hash()));
        assertFalse(termoLgpdService.validarIntegridade(vigente.versao(), "0".repeat(64)));
        assertFalse(termoLgpdService.validarIntegridade("9.9", vigente.hash()));
        assertFalse(termoLgpdService.validarIntegridade(null, vigente.hash()));
        assertFalse(termoLgpdService.validarIntegridade(vigente.versao(), null));
        assertTrue(termoLgpdService.obterPorVersao("9.9").isEmpty());
        assertTrue(termoLgpdService.obterPorVersao(null).isEmpty());
    }
}
