package com.nexamed.api.auditoria;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(properties = "auditoria.max-registros=3")
class AuditoriaRetencaoIntegracaoTest {

    @Autowired
    private AuditoriaService auditoriaService;

    @Autowired
    private LogAuditoriaRepository logAuditoriaRepository;

    @BeforeEach
    @AfterEach
    void limparAuditoria() {
        logAuditoriaRepository.deleteAll();
    }

    @Test
    void mantemSomenteOsRegistrosMaisRecentesAoUltrapassarOLimite() {
        for (int i = 1; i <= 5; i++) {
            auditoriaService.registrar("usuario" + i + "@teste.com",
                    AcaoAuditoria.LOGIN_FALHA, "tentativa=" + i);
        }

        List<LogAuditoria> restantes = logAuditoriaRepository.findAll(Sort.by("id"));

        assertEquals(3, restantes.size());
        assertEquals(List.of("usuario3@teste.com", "usuario4@teste.com", "usuario5@teste.com"),
                restantes.stream().map(LogAuditoria::getUsuario).toList());
        assertEquals(List.of("tentativa=3", "tentativa=4", "tentativa=5"),
                restantes.stream().map(LogAuditoria::getDetalhe).toList());
    }

    @Test
    void noLimiteExatoNaoRemoveRegistros() {
        for (int i = 1; i <= 3; i++) {
            auditoriaService.registrar("usuario" + i + "@teste.com",
                    AcaoAuditoria.LOGIN_SUCESSO, null);
        }

        assertEquals(3, logAuditoriaRepository.count());
    }
}
