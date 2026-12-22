package com.nexamed.api.paciente;

import com.nexamed.api.auditoria.AcaoAuditoria;
import com.nexamed.api.auditoria.AuditoriaService;
import com.nexamed.api.lgpd.TermoLgpdResponse;
import com.nexamed.api.lgpd.TermoLgpdService;
import com.nexamed.api.usuario.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;

@SpringBootTest
class PacienteConsentimentoAuditoriaIntegracaoTest {

    private static final AtomicInteger SEQUENCIA = new AtomicInteger();

    @Autowired
    private PacienteService pacienteService;

    @Autowired
    private TermoLgpdService termoLgpdService;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PacienteRepository pacienteRepository;

    @MockitoSpyBean
    private AuditoriaService auditoriaService;

    @Test
    void cadastroFazRollbackQuandoAuditoriaDoConsentimentoFalha() {
        int numero = SEQUENCIA.incrementAndGet();
        String email = "consentimento.rollback." + numero + "@teste.com";
        TermoLgpdResponse termo = termoLgpdService.obterTermo();
        CadastroPacienteRequest dados = new CadastroPacienteRequest(
                "Paciente Rollback",
                email,
                "Senha1234",
                String.format("5%010d", numero),
                "27999990000",
                LocalDate.of(1990, 1, 1),
                true,
                termo.versao(),
                termo.hash());

        doThrow(new IllegalStateException("falha simulada na auditoria"))
                .when(auditoriaService)
                .registrar(eq(email), eq(AcaoAuditoria.CONSENTIMENTO_LGPD_REGISTRADO), anyString());

        assertThrows(IllegalStateException.class, () -> pacienteService.cadastrar(dados));

        assertTrue(usuarioRepository.findByEmail(email).isEmpty(),
                "O usuario nao pode permanecer persistido quando a auditoria falha");
        assertTrue(pacienteRepository.findByUsuarioEmail(email).isEmpty(),
                "O paciente nao pode permanecer persistido quando a auditoria falha");
    }
}
