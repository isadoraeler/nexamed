package com.nexamed.api.paciente;

import com.nexamed.api.erro.ConflitoException;
import com.nexamed.api.erro.ConsentimentoLgpdInvalidoException;
import com.nexamed.api.lgpd.TermoLgpdResponse;
import com.nexamed.api.lgpd.TermoLgpdService;
import com.nexamed.api.usuario.Perfil;
import com.nexamed.api.usuario.Usuario;
import com.nexamed.api.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class PacienteServiceTest {

    private static final Instant INSTANTE = Instant.parse("2026-12-05T13:00:00Z");
    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");

    private UsuarioRepository usuarioRepository;
    private PacienteRepository pacienteRepository;
    private PasswordEncoder passwordEncoder;
    private TermoLgpdService termoLgpdService;
    private PacienteService service;
    private String hashVigente;

    @BeforeEach
    void preparar() {
        usuarioRepository = mock(UsuarioRepository.class);
        pacienteRepository = mock(PacienteRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        termoLgpdService = new TermoLgpdService();
        hashVigente = termoLgpdService.obterTermo().hash();

        Clock relogio = Clock.fixed(INSTANTE, SAO_PAULO);
        service = new PacienteService(usuarioRepository, pacienteRepository,
                passwordEncoder, termoLgpdService, relogio);

        when(passwordEncoder.encode(anyString())).thenReturn("senha-hash");
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(i -> i.getArgument(0));
        when(pacienteRepository.save(any(Paciente.class))).thenAnswer(i -> i.getArgument(0));
    }

    private CadastroPacienteRequest dados(boolean consentimento, String versao, String hash) {
        return new CadastroPacienteRequest(
                "Ana Teste", "ana@teste.com", "Senha1234", "98765432100",
                "27999990000", LocalDate.of(1998, 3, 10),
                consentimento, versao, hash);
    }

    private CadastroPacienteRequest dadosValidos() {
        return dados(true, "1.0", hashVigente);
    }

    private void verificaNadaPersistido() {
        verify(usuarioRepository, never()).save(any(Usuario.class));
        verify(pacienteRepository, never()).save(any(Paciente.class));
    }

    @Test
    void utilizaTermoOficialComDataDePublicacaoFixa() {
        TermoLgpdResponse termo = termoLgpdService.obterTermo();

        assertEquals(LocalDate.of(2026, 12, 19), termo.atualizadoEm());
        assertTrue(termoLgpdService.validar(termo.versao(), termo.hash()));
    }

    @Test
    void cadastraPersistindoVersaoHashEInstanteExatos() {
        Paciente paciente = service.cadastrar(dadosValidos());

        assertEquals("1.0", paciente.getTermoVersao());
        assertEquals(hashVigente, paciente.getTermoHash());
        assertEquals(INSTANTE, paciente.getConsentimentoEm());
        assertTrue(paciente.isConsentimentoLgpd());
        assertEquals(Perfil.PACIENTE, paciente.getUsuario().getPerfil());
        assertEquals("senha-hash", paciente.getUsuario().getSenhaHash());
        verify(usuarioRepository).save(any(Usuario.class));
        verify(pacienteRepository).save(paciente);
    }

    @Test
    void recusaConsentimentoFalso() {
        ConsentimentoLgpdInvalidoException ex = assertThrows(
                ConsentimentoLgpdInvalidoException.class,
                () -> service.cadastrar(dados(false, "1.0", hashVigente)));

        assertEquals("É obrigatório aceitar o termo LGPD", ex.getMessage());
        verificaNadaPersistido();
    }

    @Test
    void recusaVersaoIncorreta() {
        assertThrows(ConsentimentoLgpdInvalidoException.class,
                () -> service.cadastrar(dados(true, "2.0", hashVigente)));
        verificaNadaPersistido();
    }

    @Test
    void recusaHashIncorreto() {
        assertThrows(ConsentimentoLgpdInvalidoException.class,
                () -> service.cadastrar(dados(true, "1.0", "hash-incorreto")));
        verificaNadaPersistido();
    }

    @Test
    void recusaVersaoAusenteOuVazia() {
        for (String versao : new String[]{null, "", "   "}) {
            assertThrows(ConsentimentoLgpdInvalidoException.class,
                    () -> service.cadastrar(dados(true, versao, hashVigente)));
        }
        verificaNadaPersistido();
    }

    @Test
    void recusaHashAusenteOuVazio() {
        for (String hash : new String[]{null, "", "   "}) {
            assertThrows(ConsentimentoLgpdInvalidoException.class,
                    () -> service.cadastrar(dados(true, "1.0", hash)));
        }
        verificaNadaPersistido();
    }

    @Test
    void recusaEmailJaCadastrado() {
        when(usuarioRepository.existsByEmail("ana@teste.com")).thenReturn(true);

        assertThrows(ConflitoException.class, () -> service.cadastrar(dadosValidos()));
        verificaNadaPersistido();
    }

    @Test
    void recusaCpfJaCadastrado() {
        when(pacienteRepository.existsByCpf("98765432100")).thenReturn(true);

        assertThrows(ConflitoException.class, () -> service.cadastrar(dadosValidos()));
        verificaNadaPersistido();
    }

    @Test
    void geraOMesmoInstanteComRelogiosEmFusosDiferentes() {
        PacienteService servicoToquio = new PacienteService(
                usuarioRepository, pacienteRepository, passwordEncoder, termoLgpdService,
                Clock.fixed(INSTANTE, ZoneId.of("Asia/Tokyo")));

        Paciente primeiro = service.cadastrar(dadosValidos());
        Paciente segundo = servicoToquio.cadastrar(new CadastroPacienteRequest(
                "Bruno Teste", "bruno@teste.com", "Senha1234", "12345678909",
                "27999990001", LocalDate.of(1990, 5, 20), true, "1.0", hashVigente));

        assertEquals(INSTANTE, primeiro.getConsentimentoEm());
        assertEquals(INSTANTE, segundo.getConsentimentoEm());
        assertEquals(primeiro.getConsentimentoEm(), segundo.getConsentimentoEm());
        verify(usuarioRepository, times(2)).save(any(Usuario.class));
        verify(pacienteRepository, times(2)).save(any(Paciente.class));
    }
}
