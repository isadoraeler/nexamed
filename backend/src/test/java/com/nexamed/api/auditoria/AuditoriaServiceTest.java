package com.nexamed.api.auditoria;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuditoriaServiceTest {

    private static final Clock RELOGIO = Clock.fixed(
            Instant.parse("2026-12-09T13:00:00Z"), ZoneId.of("America/Sao_Paulo"));
    private static final int MAX_REGISTROS = 3;

    private LogAuditoriaRepository repositorio;
    private AuditoriaService service;

    @BeforeEach
    void preparar() {
        repositorio = mock(LogAuditoriaRepository.class);
        service = new AuditoriaService(repositorio, RELOGIO, MAX_REGISTROS);
    }

    private LogAuditoria registrado() {
        ArgumentCaptor<LogAuditoria> captor = ArgumentCaptor.forClass(LogAuditoria.class);
        verify(repositorio).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void registraUsuarioAcaoDetalheEDataHora() {
        service.registrar("ana@teste.com", AcaoAuditoria.CONSULTA_AGENDADA, "consultaId=1");

        LogAuditoria log = registrado();
        assertEquals("ana@teste.com", log.getUsuario());
        assertEquals(AcaoAuditoria.CONSULTA_AGENDADA, log.getAcao());
        assertEquals("consultaId=1", log.getDetalhe());
        assertEquals(LocalDateTime.parse("2026-12-09T10:00:00"), log.getDataHora());
    }

    @Test
    void aceitaDetalheNulo() {
        service.registrar("ana@teste.com", AcaoAuditoria.LOGIN_SUCESSO, null);

        assertNull(registrado().getDetalhe());
    }

    @Test
    void cortaDetalheMuitoLongo() {
        service.registrar("ana@teste.com", AcaoAuditoria.LOGIN_FALHA, "x".repeat(300));

        assertEquals(255, registrado().getDetalhe().length());
    }

    @Test
    void cortaUsuarioMuitoLongo() {
        service.registrar("u".repeat(300), AcaoAuditoria.LOGIN_FALHA, null);

        assertEquals(255, registrado().getUsuario().length());
    }

    @Test
    void naoRemoveRegistrosQuandoDentroDoLimite() {
        when(repositorio.count()).thenReturn((long) MAX_REGISTROS);

        service.registrar("ana@teste.com", AcaoAuditoria.LOGIN_SUCESSO, null);

        verify(repositorio, never()).buscarIdsMaisAntigos(any());
        verify(repositorio, never()).deletarPorIds(any());
    }

    @Test
    void removeMaisAntigosQuandoUltrapassaOLimite() {
        when(repositorio.count()).thenReturn((long) MAX_REGISTROS + 2);
        when(repositorio.buscarIdsMaisAntigos(PageRequest.of(0, 2))).thenReturn(List.of(1L, 2L));

        service.registrar("ana@teste.com", AcaoAuditoria.LOGIN_SUCESSO, null);

        verify(repositorio).buscarIdsMaisAntigos(PageRequest.of(0, 2));
        verify(repositorio).deletarPorIds(List.of(1L, 2L));
    }

    @Test
    void rejeitaLimiteDeRegistrosInvalido() {
        assertThrows(IllegalArgumentException.class,
                () -> new AuditoriaService(repositorio, RELOGIO, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new AuditoriaService(repositorio, RELOGIO, -1));
    }

    @Test
    void listaTudoQuandoNaoHaFiltro() {
        LogAuditoria log = new LogAuditoria("ana@teste.com", AcaoAuditoria.LOGIN_SUCESSO, null,
                LocalDateTime.parse("2026-12-09T10:00:00"));
        when(repositorio.findTop100ByOrderByIdDesc()).thenReturn(List.of(log));

        assertEquals(1, service.listar(null).size());
        verify(repositorio, never()).findTop100ByAcaoOrderByIdDesc(any());
    }

    @Test
    void filtraPorAcao() {
        when(repositorio.findTop100ByAcaoOrderByIdDesc(AcaoAuditoria.LOGIN_FALHA)).thenReturn(List.of());

        assertTrue(service.listar(AcaoAuditoria.LOGIN_FALHA).isEmpty());
        verify(repositorio, never()).findTop100ByOrderByIdDesc();
    }
}