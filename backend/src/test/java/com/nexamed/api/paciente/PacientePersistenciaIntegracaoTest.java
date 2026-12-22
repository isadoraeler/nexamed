package com.nexamed.api.paciente;

import com.nexamed.api.auditoria.AuditoriaService;
import com.nexamed.api.lgpd.TermoLgpdService;
import com.nexamed.api.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class PacientePersistenciaIntegracaoTest {

    private static final Instant INSTANTE = Instant.parse("2026-12-05T13:00:00Z");
    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");

    @Autowired
    private PacienteRepository pacienteRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TermoLgpdService termoLgpdService;

    @Autowired
    private AuditoriaService auditoriaService;

    @Autowired
    private EntityManager entityManager;

    private PacienteService servicoComRelogioFixo() {
        return new PacienteService(usuarioRepository, pacienteRepository,
                passwordEncoder, termoLgpdService, auditoriaService,
                Clock.fixed(INSTANTE, SAO_PAULO));
    }

    private CadastroPacienteRequest dados(String email, String cpf) {
        return new CadastroPacienteRequest(
                "Paciente Persistencia", email, "Senha1234", cpf,
                "27999990000", LocalDate.of(1998, 3, 10), true,
                "1.0", termoLgpdService.obterTermo().hash());
    }

    @Test
    void persisteERecuperaVersaoHashEInstantAposFlushEClear() {
        CadastroPacienteRequest dados = dados("persistencia@teste.com", "98765432100");
        Paciente salvo = servicoComRelogioFixo().cadastrar(dados);
        Long id = salvo.getId();

        entityManager.flush();
        entityManager.clear();

        Paciente recarregado = pacienteRepository.findById(id).orElseThrow();

        assertEquals("1.0", recarregado.getTermoVersao());
        assertEquals(dados.termoHash(), recarregado.getTermoHash());
        assertEquals(INSTANTE, recarregado.getConsentimentoEm());
        assertTrue(recarregado.isConsentimentoLgpd());
        assertEquals("98765432100", recarregado.getCpf());
    }

    @Test
    void recuperaPacienteLegadoComVersaoEHashNulos() {
        Paciente salvo = servicoComRelogioFixo()
                .cadastrar(dados("legado@teste.com", "11122233344"));
        Long id = salvo.getId();

        entityManager.flush();
        entityManager.createNativeQuery(
                        "UPDATE pacientes SET termo_versao = NULL, termo_hash = NULL WHERE id = :id")
                .setParameter("id", id)
                .executeUpdate();
        entityManager.clear();

        Paciente legado = pacienteRepository.findById(id).orElseThrow();

        assertNull(legado.getTermoVersao());
        assertNull(legado.getTermoHash());
        assertTrue(legado.isConsentimentoLgpd());
        assertEquals("11122233344", legado.getCpf());
        assertEquals(INSTANTE, legado.getConsentimentoEm());
    }

    @Test
    void roundTripDoInstantPreservaOMesmoInstante() {
        Paciente salvo = servicoComRelogioFixo()
                .cadastrar(dados("roundtrip@teste.com", "55566677788"));
        Long id = salvo.getId();

        entityManager.flush();
        entityManager.clear();

        Instant recuperado = pacienteRepository.findById(id).orElseThrow().getConsentimentoEm();

        assertNotNull(recuperado);
        assertEquals(INSTANTE, recuperado);
        assertEquals(0, INSTANTE.compareTo(recuperado));
    }
}
