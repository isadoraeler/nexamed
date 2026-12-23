package com.nexamed.api.paciente;

import com.nexamed.api.auditoria.AcaoAuditoria;
import com.nexamed.api.auditoria.AuditoriaService;
import com.nexamed.api.erro.ConflitoException;
import com.nexamed.api.erro.ConsentimentoLgpdInvalidoException;
import com.nexamed.api.lgpd.TermoLgpdResponse;
import com.nexamed.api.lgpd.TermoLgpdService;
import com.nexamed.api.usuario.Perfil;
import com.nexamed.api.usuario.Usuario;
import com.nexamed.api.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PacienteServiceTest {

    private static final Instant INSTANTE = Instant.parse("2026-12-05T13:00:00Z");
    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");

    private UsuarioRepository usuarioRepository;
    private PacienteRepository pacienteRepository;
    private PasswordEncoder encoder;
    private TermoLgpdService termoLgpdService;
    private AuditoriaService auditoriaService;
    private TermoLgpdResponse termoVigente;
    private PacienteService service;

    @BeforeEach
    void preparar() {
        usuarioRepository = mock(UsuarioRepository.class);
        pacienteRepository = mock(PacienteRepository.class);
        encoder = new BCryptPasswordEncoder();
        termoLgpdService = new TermoLgpdService();
        auditoriaService = mock(AuditoriaService.class);
        termoVigente = termoLgpdService.obterTermo();

        Clock relogio = Clock.fixed(INSTANTE, SAO_PAULO);
        service = new PacienteService(usuarioRepository, pacienteRepository,
                encoder, termoLgpdService, auditoriaService, relogio);

        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(i -> i.getArgument(0));
        when(pacienteRepository.save(any(Paciente.class))).thenAnswer(i -> i.getArgument(0));
    }

    private CadastroPacienteRequest dados(boolean consentimentoLgpd) {
        return new CadastroPacienteRequest(
                "Ana Teste", "ana@teste.com", "Senha1234",
                "98765432100", "27999990000", LocalDate.of(1998, 3, 10),
                consentimentoLgpd, termoVigente.versao(), termoVigente.hash());
    }

    private CadastroPacienteRequest dados(boolean consentimentoLgpd, String termoVersao, String termoHash) {
        return new CadastroPacienteRequest(
                "Ana Teste", "ana@teste.com", "Senha1234",
                "98765432100", "27999990000", LocalDate.of(1998, 3, 10),
                consentimentoLgpd, termoVersao, termoHash);
    }

    private void verificaNadaPersistido() {
        verify(usuarioRepository, never()).save(any(Usuario.class));
        verify(pacienteRepository, never()).save(any(Paciente.class));
        verifyNoInteractions(auditoriaService);
    }

    @Test
    void cadastraPacienteComPerfilPacienteESenhaEmHash() {
        Paciente paciente = service.cadastrar(dados(true));

        assertEquals(Perfil.PACIENTE, paciente.getUsuario().getPerfil());
        assertEquals("ana@teste.com", paciente.getUsuario().getEmail());
        assertEquals("98765432100", paciente.getCpf());
        assertNotEquals("Senha1234", paciente.getUsuario().getSenhaHash());
        assertTrue(encoder.matches("Senha1234", paciente.getUsuario().getSenhaHash()));
    }

    @Test
    void registraAuditoriaDoConsentimentoComVersaoHashEInstante() {
        service.cadastrar(dados(true));

        ArgumentCaptor<String> detalhe = ArgumentCaptor.forClass(String.class);
        verify(auditoriaService).registrar(
                org.mockito.ArgumentMatchers.eq("ana@teste.com"),
                org.mockito.ArgumentMatchers.eq(AcaoAuditoria.CONSENTIMENTO_LGPD_REGISTRADO),
                detalhe.capture());
        assertEquals("termoVersao=" + termoVigente.versao()
                        + ";termoHash=" + termoVigente.hash()
                        + ";consentimentoEm=" + INSTANTE,
                detalhe.getValue());
        assertTrue(detalhe.getValue().length() <= 255);
    }

    @Test
    void registraAuditoriaDepoisDeSalvarOPaciente() {
        service.cadastrar(dados(true));

        InOrder ordem = inOrder(pacienteRepository, auditoriaService);
        ordem.verify(pacienteRepository).save(any(Paciente.class));
        ordem.verify(auditoriaService).registrar(
                org.mockito.ArgumentMatchers.eq("ana@teste.com"),
                org.mockito.ArgumentMatchers.eq(AcaoAuditoria.CONSENTIMENTO_LGPD_REGISTRADO),
                any(String.class));
    }

    @Test
    void registraOConsentimentoLgpdDoPaciente() {
        Paciente paciente = service.cadastrar(dados(true));

        assertTrue(paciente.isConsentimentoLgpd());
        assertEquals(INSTANTE, paciente.getConsentimentoEm());
        assertEquals(termoVigente.versao(), paciente.getTermoVersao());
        assertEquals(termoVigente.hash(), paciente.getTermoHash());
    }

    @Test
    void salvaOUsuarioAntesDoPaciente() {
        service.cadastrar(dados(true));

        ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);
        InOrder ordem = inOrder(usuarioRepository, pacienteRepository);
        ordem.verify(usuarioRepository).save(captor.capture());
        ordem.verify(pacienteRepository).save(any(Paciente.class));
        assertEquals("ana@teste.com", captor.getValue().getEmail());
    }

    @Test
    void recusaEmailJaCadastrado() {
        when(usuarioRepository.existsByEmail("ana@teste.com")).thenReturn(true);

        assertThrows(ConflitoException.class, () -> service.cadastrar(dados(true)));
        verify(usuarioRepository, never()).save(any());
        verify(pacienteRepository, never()).save(any());
        verifyNoInteractions(auditoriaService);
    }

    @Test
    void recusaCpfJaCadastradoSemSalvarOUsuario() {
        when(pacienteRepository.existsByCpf("98765432100")).thenReturn(true);

        assertThrows(ConflitoException.class, () -> service.cadastrar(dados(true)));
        verify(usuarioRepository, never()).save(any());
        verify(pacienteRepository, never()).save(any());
        verifyNoInteractions(auditoriaService);
    }

    @Test
    void recusaCadastroSemConsentimentoLgpd() {
        ConsentimentoLgpdInvalidoException ex = assertThrows(
                ConsentimentoLgpdInvalidoException.class,
                () -> service.cadastrar(dados(false)));

        assertEquals("É obrigatório aceitar o termo LGPD", ex.getMessage());
        verify(usuarioRepository, never()).save(any());
        verify(pacienteRepository, never()).save(any());
    }

    @Test
    void recusaVersaoIncorreta() {
        assertThrows(ConsentimentoLgpdInvalidoException.class,
                () -> service.cadastrar(dados(true, "2.0", termoVigente.hash())));
        verificaNadaPersistido();
    }

    @Test
    void recusaHashIncorreto() {
        assertThrows(ConsentimentoLgpdInvalidoException.class,
                () -> service.cadastrar(dados(true, termoVigente.versao(), "hash-incorreto")));
        verificaNadaPersistido();
    }

    @Test
    void recusaVersaoAusenteOuVazia() {
        for (String versao : new String[]{null, "", "   "}) {
            assertThrows(ConsentimentoLgpdInvalidoException.class,
                    () -> service.cadastrar(dados(true, versao, termoVigente.hash())));
        }
        verificaNadaPersistido();
    }

    @Test
    void recusaHashAusenteOuVazio() {
        for (String hash : new String[]{null, "", "   "}) {
            assertThrows(ConsentimentoLgpdInvalidoException.class,
                    () -> service.cadastrar(dados(true, termoVigente.versao(), hash)));
        }
        verificaNadaPersistido();
    }

    @Test
    void normalizaConsentimentoParaMicrossegundosAntesDePersistirEAuditar() {
        Instant comNanos = Instant.parse("2026-12-05T13:00:00.123456789Z");
        Instant esperado = Instant.parse("2026-12-05T13:00:00.123456Z");
        PacienteService servicoComNanos = new PacienteService(
                usuarioRepository, pacienteRepository, encoder, termoLgpdService,
                auditoriaService, Clock.fixed(comNanos, SAO_PAULO));

        Paciente paciente = servicoComNanos.cadastrar(dados(true));

        assertEquals(esperado, paciente.getConsentimentoEm());
        ArgumentCaptor<String> detalhe = ArgumentCaptor.forClass(String.class);
        verify(auditoriaService).registrar(
                org.mockito.ArgumentMatchers.eq("ana@teste.com"),
                org.mockito.ArgumentMatchers.eq(AcaoAuditoria.CONSENTIMENTO_LGPD_REGISTRADO),
                detalhe.capture());
        assertTrue(detalhe.getValue().endsWith(";consentimentoEm=" + esperado));
    }

    @Test
    void geraOMesmoInstanteComRelogiosEmFusosDiferentes() {
        PacienteService servicoToquio = new PacienteService(
                usuarioRepository, pacienteRepository, encoder, termoLgpdService,
                auditoriaService, Clock.fixed(INSTANTE, ZoneId.of("Asia/Tokyo")));

        Paciente primeiro = service.cadastrar(dados(true));
        Paciente segundo = servicoToquio.cadastrar(new CadastroPacienteRequest(
                "Bruno Teste", "bruno@teste.com", "Senha1234", "12345678909",
                "27999990001", LocalDate.of(1990, 5, 20), true,
                termoVigente.versao(), termoVigente.hash()));

        assertEquals(INSTANTE, primeiro.getConsentimentoEm());
        assertEquals(INSTANTE, segundo.getConsentimentoEm());
        assertEquals(primeiro.getConsentimentoEm(), segundo.getConsentimentoEm());
        verify(usuarioRepository, times(2)).save(any(Usuario.class));
        verify(pacienteRepository, times(2)).save(any(Paciente.class));
    }
}
