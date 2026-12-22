package com.nexamed.api.auth;

import com.nexamed.api.auditoria.AcaoAuditoria;
import com.nexamed.api.auditoria.AuditoriaService;
import com.nexamed.api.erro.ApiExceptionHandler;
import com.nexamed.api.seguranca.ClienteIpResolver;
import com.nexamed.api.seguranca.JwtService;
import com.nexamed.api.usuario.Perfil;
import com.nexamed.api.usuario.Usuario;
import com.nexamed.api.usuario.UsuarioRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthControllerRateLimitTest {

    private static final Instant AGORA = Instant.parse("2026-01-15T12:00:00Z");
    private static final String IP = "203.0.113.10";
    private static final String EMAIL = "ana@teste.com";
    private static final String SENHA = "Senha1234";

    private RelogioMutavel relogio;
    private LoginRateLimiter limitador;
    private AuthenticationManager authenticationManager;
    private UsuarioRepository usuarioRepository;
    private JwtService jwtService;
    private AuditoriaService auditoriaService;
    private Usuario usuario;
    private MockMvc mockMvc;

    @BeforeEach
    void configurar() {
        relogio = new RelogioMutavel(AGORA);
        limitador = new LoginRateLimiter(
                relogio, 5, 20, Duration.ofMinutes(15), Duration.ofMinutes(15), 10_000);
        authenticationManager = mock(AuthenticationManager.class);
        usuarioRepository = mock(UsuarioRepository.class);
        jwtService = mock(JwtService.class);
        auditoriaService = mock(AuditoriaService.class);
        usuario = new Usuario("Ana Teste", EMAIL, "hash", Perfil.PACIENTE);
        mockMvc = mockMvcPara(new AuthController(
                authenticationManager, usuarioRepository, jwtService, auditoriaService,
                limitador, new ClienteIpResolver()));
    }

    private MockMvc mockMvcPara(AuthController controller) {
        return MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder login(
            String email, String senha, String ip) {
        return post("/login")
                .with(requisicao -> {
                    requisicao.setRemoteAddr(ip);
                    return requisicao;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"senha\":\"" + senha + "\"}");
    }

    private void prepararSucesso() {
        Authentication autenticacao = mock(Authentication.class);
        when(autenticacao.getName()).thenReturn(EMAIL);
        doReturn(autenticacao).when(authenticationManager).authenticate(any());
        when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario));
        when(jwtService.gerarToken(usuario)).thenReturn("token-jwt");
        when(jwtService.getExpiracaoMinutos()).thenReturn(60L);
    }

    private HttpServletRequest requisicaoComIp(String ip) {
        MockHttpServletRequest requisicao = new MockHttpServletRequest();
        requisicao.setRemoteAddr(ip);
        return requisicao;
    }

    private Throwable causaNaCadeia(Throwable lancada, Class<?> tipo) {
        Throwable atual = lancada;
        while (atual != null) {
            if (tipo.isInstance(atual)) {
                return atual;
            }
            atual = atual.getCause();
        }
        return null;
    }

    @Test
    void retorna429ComRetryAfterSemAutenticarNemAuditar() throws Exception {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Credenciais inválidas"));

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(login(EMAIL, "senhaErrada", IP))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.mensagem").value("Credenciais inválidas"));
        }

        verify(authenticationManager, times(5)).authenticate(any());
        verify(auditoriaService, times(5)).registrar(EMAIL, AcaoAuditoria.LOGIN_FALHA, null);

        mockMvc.perform(login(EMAIL, SENHA, IP))
                .andExpect(status().is(429))
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "900"))
                .andExpect(jsonPath("$.mensagem")
                        .value("Muitas tentativas de login. Tente novamente em 900 segundos."));

        verify(authenticationManager, times(5)).authenticate(any());
        verify(auditoriaService, times(5)).registrar(anyString(), any(), any());
        verify(auditoriaService, never()).registrar(EMAIL, AcaoAuditoria.LOGIN_SUCESSO, null);
    }

    @Test
    void retorna429SemRetryAfterQuandoCapacidadeOcupadaPorReservasEmAndamento() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertTrue(limitador.reservar(IP, EMAIL).permitida());
        }

        mockMvc.perform(login(EMAIL, SENHA, IP))
                .andExpect(status().is(429))
                .andExpect(header().doesNotExist(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.mensagem")
                        .value("Muitas tentativas de login em andamento. Tente novamente em instantes."));

        verifyNoInteractions(authenticationManager, auditoriaService);
        assertEquals(2, limitador.quantidadeDeEntradas());
    }

    @Test
    void capacidadeTemporariaAposFalhasParciaisNaoRetornaRetryAfterNemAudita() throws Exception {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Credenciais inválidas"));

        for (int i = 0; i < 4; i++) {
            mockMvc.perform(login(EMAIL, "senhaErrada", IP))
                    .andExpect(status().isUnauthorized());
        }

        LoginRateLimiter.Reserva emAndamento = limitador.reservar(IP, EMAIL);
        assertTrue(emAndamento.permitida());

        mockMvc.perform(login(EMAIL, SENHA, IP))
                .andExpect(status().is(429))
                .andExpect(header().doesNotExist(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.mensagem")
                        .value("Muitas tentativas de login em andamento. Tente novamente em instantes."));

        verify(authenticationManager, times(4)).authenticate(any());
        verify(auditoriaService, times(4)).registrar(EMAIL, AcaoAuditoria.LOGIN_FALHA, null);
        verifyNoMoreInteractions(auditoriaService);
    }

    @Test
    void bloqueioDefinitivoDaCombinacaoTemPrecedenciaSobreCapacidadeTemporariaDoIp() throws Exception {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Credenciais inválidas"));

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(login(EMAIL, "senhaErrada", IP))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.mensagem").value("Credenciais inválidas"));
        }

        for (int i = 0; i < 15; i++) {
            assertTrue(limitador.reservar(IP, "outro" + i + "@teste.com").permitida());
        }

        mockMvc.perform(login("novo@teste.com", SENHA, IP))
                .andExpect(status().is(429))
                .andExpect(header().doesNotExist(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.mensagem")
                        .value("Muitas tentativas de login em andamento. Tente novamente em instantes."));

        verify(authenticationManager, times(5)).authenticate(any());
        verify(auditoriaService, times(5)).registrar(EMAIL, AcaoAuditoria.LOGIN_FALHA, null);
        verifyNoMoreInteractions(auditoriaService);

        mockMvc.perform(login(EMAIL, SENHA, IP))
                .andExpect(status().is(429))
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "900"))
                .andExpect(jsonPath("$.mensagem")
                        .value("Muitas tentativas de login. Tente novamente em 900 segundos."));

        verify(authenticationManager, times(5)).authenticate(any());
        verify(auditoriaService, times(5)).registrar(EMAIL, AcaoAuditoria.LOGIN_FALHA, null);
        verifyNoMoreInteractions(auditoriaService);

        relogio.avancar(Duration.ofMinutes(5));

        mockMvc.perform(login(EMAIL, SENHA, IP))
                .andExpect(status().is(429))
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "600"))
                .andExpect(jsonPath("$.mensagem")
                        .value("Muitas tentativas de login. Tente novamente em 600 segundos."));

        verify(authenticationManager, times(5)).authenticate(any());
        verify(auditoriaService, times(5)).registrar(EMAIL, AcaoAuditoria.LOGIN_FALHA, null);
        verifyNoMoreInteractions(auditoriaService);
    }

    @Test
    void liberarReservaEmAndamentoPermiteNovaTentativaNoLogin() throws Exception {
        LoginRateLimiter.Reserva[] reservas = new LoginRateLimiter.Reserva[5];
        for (int i = 0; i < reservas.length; i++) {
            reservas[i] = limitador.reservar(IP, EMAIL);
            assertTrue(reservas[i].permitida());
        }

        mockMvc.perform(login(EMAIL, SENHA, IP))
                .andExpect(status().is(429))
                .andExpect(header().doesNotExist(HttpHeaders.RETRY_AFTER));
        verifyNoInteractions(authenticationManager, auditoriaService);

        limitador.cancelarReserva(reservas[0]);
        prepararSucesso();

        mockMvc.perform(login(EMAIL, SENHA, IP))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("token-jwt"));

        verify(authenticationManager).authenticate(any());
        verify(auditoriaService).registrar(EMAIL, AcaoAuditoria.LOGIN_SUCESSO, null);
        verify(auditoriaService, never()).registrar(EMAIL, AcaoAuditoria.LOGIN_FALHA, null);
    }

    @Test
    void retryAfterDefinitivoDeUmSegundoUsaMensagemNoSingular() throws Exception {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Credenciais inválidas"));

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(login(EMAIL, "senhaErrada", IP))
                    .andExpect(status().isUnauthorized());
        }

        relogio.avancar(Duration.ofMinutes(15).minusMillis(500));

        mockMvc.perform(login(EMAIL, SENHA, IP))
                .andExpect(status().is(429))
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "1"))
                .andExpect(jsonPath("$.mensagem")
                        .value("Muitas tentativas de login. Tente novamente em 1 segundo."));

        verify(authenticationManager, times(5)).authenticate(any());
        verify(auditoriaService, times(5)).registrar(EMAIL, AcaoAuditoria.LOGIN_FALHA, null);
        verifyNoMoreInteractions(auditoriaService);
    }

    @Test
    void bloqueioDefinitivoExpiraEPermiteNovoLoginComSucesso() throws Exception {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Credenciais inválidas"));

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(login(EMAIL, "senhaErrada", IP))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(login(EMAIL, SENHA, IP))
                .andExpect(status().is(429))
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "900"));
        verify(authenticationManager, times(5)).authenticate(any());
        verify(auditoriaService, times(5)).registrar(EMAIL, AcaoAuditoria.LOGIN_FALHA, null);

        relogio.avancar(Duration.ofMinutes(15));
        prepararSucesso();

        mockMvc.perform(login(EMAIL, SENHA, IP))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("token-jwt"));

        verify(authenticationManager, times(6)).authenticate(any());
        verify(auditoriaService, times(5)).registrar(EMAIL, AcaoAuditoria.LOGIN_FALHA, null);
        verify(auditoriaService).registrar(EMAIL, AcaoAuditoria.LOGIN_SUCESSO, null);
        verifyNoMoreInteractions(auditoriaService);
    }

    @Test
    void preservaLogin200NoSucesso() throws Exception {
        prepararSucesso();

        mockMvc.perform(login(EMAIL, SENHA, IP))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("token-jwt"))
                .andExpect(jsonPath("$.tipo").value("Bearer"))
                .andExpect(jsonPath("$.expiraEmMinutos").value(60));

        verify(auditoriaService).registrar(EMAIL, AcaoAuditoria.LOGIN_SUCESSO, null);
    }

    @Test
    void normalizaEmailNaChaveSemAlterarEmailEnviadoAoAuthenticationManager() throws Exception {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Credenciais inválidas"));

        for (int i = 0; i < 4; i++) {
            mockMvc.perform(login(EMAIL, "senhaErrada", IP))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(login("Ana@Teste.com", "senhaErrada", IP))
                .andExpect(status().isUnauthorized());

        ArgumentCaptor<Authentication> captor = ArgumentCaptor.forClass(Authentication.class);
        verify(authenticationManager, times(5)).authenticate(captor.capture());
        List<Authentication> tentativas = captor.getAllValues();
        Authentication quinta = tentativas.get(4);
        UsernamePasswordAuthenticationToken token =
                assertInstanceOf(UsernamePasswordAuthenticationToken.class, quinta);
        assertEquals("Ana@Teste.com", token.getPrincipal());
        assertEquals("senhaErrada", token.getCredentials());

        mockMvc.perform(login("ANA@TESTE.COM", SENHA, IP))
                .andExpect(status().is(429))
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "900"));

        verify(authenticationManager, times(5)).authenticate(any());
    }

    @Test
    void validacao400NaoChamaLimitadorNemAutenticacaoNemAuditoria() throws Exception {
        LoginRateLimiter limitadorMock = mock(LoginRateLimiter.class);
        mockMvc = mockMvcPara(new AuthController(
                authenticationManager, usuarioRepository, jwtService, auditoriaService,
                limitadorMock, new ClienteIpResolver()));

        mockMvc.perform(login("email-invalido", SENHA, IP))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("Dados inválidos"));

        verifyNoInteractions(limitadorMock, authenticationManager, auditoriaService);
    }

    @Test
    void emailCom256CaracteresRetorna400SemAutenticarAuditarNemLimitar() throws Exception {
        String email256 = "a".repeat(64) + "@" + "b".repeat(63) + "."
                + "c".repeat(63) + "." + "d".repeat(63);
        assertEquals(256, email256.length());

        mockMvc.perform(login(email256, SENHA, IP))
                .andExpect(status().isBadRequest())
                .andExpect(header().doesNotExist(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.mensagem").value("Dados inválidos"))
                .andExpect(jsonPath("$.erros.email")
                        .value("O e-mail deve ter no máximo 255 caracteres"));

        verifyNoInteractions(authenticationManager, auditoriaService);
        assertEquals(0, limitador.quantidadeDeEntradas());
    }

    @Test
    void failOpenQuandoLimitadorFalhaNaReservaPreservaLogin200() throws Exception {
        LoginRateLimiter limitadorComFalha = spy(limitador);
        doThrow(new IllegalStateException("limitador indisponível"))
                .when(limitadorComFalha).reservar(anyString(), anyString());
        MockMvc mvc = mockMvcPara(new AuthController(
                authenticationManager, usuarioRepository, jwtService, auditoriaService,
                limitadorComFalha, new ClienteIpResolver()));
        prepararSucesso();

        mvc.perform(login(EMAIL, SENHA, IP))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("token-jwt"));

        verify(authenticationManager).authenticate(any());
        verify(limitadorComFalha, never()).registrarSucesso(any());
    }

    @Test
    void failOpenQuandoLimitadorFalhaNoRegistroDeFalhaPreserva401EAuditoria() throws Exception {
        LoginRateLimiter limitadorComFalha = spy(limitador);
        doThrow(new IllegalStateException("falha ao registrar"))
                .when(limitadorComFalha).registrarFalha(any());
        MockMvc mvc = mockMvcPara(new AuthController(
                authenticationManager, usuarioRepository, jwtService, auditoriaService,
                limitadorComFalha, new ClienteIpResolver()));
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Credenciais inválidas"));

        MvcResult resultado = mvc.perform(login(EMAIL, "senhaErrada", IP))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensagem").value("Credenciais inválidas"))
                .andReturn();

        assertEquals(401, resultado.getResponse().getStatus());
        verify(limitadorComFalha).registrarFalha(any());
        verify(limitadorComFalha).cancelarReserva(any());
        assertEquals(0, limitador.quantidadeDeEntradas());
        verify(auditoriaService, times(1)).registrar(anyString(), any(), any());
        verify(auditoriaService).registrar(EMAIL, AcaoAuditoria.LOGIN_FALHA, null);
        verify(auditoriaService, never()).registrar(EMAIL, AcaoAuditoria.LOGIN_SUCESSO, null);
    }

    @Test
    void failOpenQuandoLimitadorFalhaNoRegistroDeSucessoPreservaLogin200() throws Exception {
        LoginRateLimiter limitadorComFalha = spy(limitador);
        doThrow(new IllegalStateException("falha ao registrar sucesso"))
                .when(limitadorComFalha).registrarSucesso(any());
        MockMvc mvc = mockMvcPara(new AuthController(
                authenticationManager, usuarioRepository, jwtService, auditoriaService,
                limitadorComFalha, new ClienteIpResolver()));
        prepararSucesso();

        mvc.perform(login(EMAIL, SENHA, IP))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("token-jwt"));

        verify(authenticationManager).authenticate(any());
        verify(limitadorComFalha).registrarSucesso(any());
        verify(limitadorComFalha).cancelarReserva(any());
        assertEquals(0, limitador.quantidadeDeEntradas());
        verify(auditoriaService, times(1)).registrar(anyString(), any(), any());
        verify(auditoriaService).registrar(EMAIL, AcaoAuditoria.LOGIN_SUCESSO, null);
        verify(auditoriaService, never()).registrar(EMAIL, AcaoAuditoria.LOGIN_FALHA, null);
    }

    @Test
    void excecaoInesperadaNaAutenticacaoPreservaExcecaoOriginalELiberaReserva() throws Exception {
        IllegalStateException original = new IllegalStateException("erro inesperado na autenticação");
        when(authenticationManager.authenticate(any())).thenThrow(original);
        AuthController controller = new AuthController(
                authenticationManager, usuarioRepository, jwtService, auditoriaService,
                limitador, new ClienteIpResolver());

        for (int i = 0; i < 5; i++) {
            IllegalStateException lancada = assertThrows(IllegalStateException.class,
                    () -> controller.login(new LoginRequest(EMAIL, SENHA), requisicaoComIp(IP)));

            assertSame(original, lancada);
            assertEquals(0, limitador.quantidadeDeEntradas());
        }

        verifyNoInteractions(auditoriaService);

        prepararSucesso();
        mockMvc.perform(login(EMAIL, SENHA, IP))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("token-jwt"));

        verify(auditoriaService, times(1)).registrar(anyString(), any(), any());
        verify(auditoriaService).registrar(EMAIL, AcaoAuditoria.LOGIN_SUCESSO, null);
        verify(auditoriaService, never()).registrar(EMAIL, AcaoAuditoria.LOGIN_FALHA, null);
    }

    @Test
    void excecaoInesperadaNaoEhConvertidaEm401Nem429() {
        IllegalStateException original = new IllegalStateException("erro inesperado");
        when(authenticationManager.authenticate(any())).thenThrow(original);

        Throwable lancada = assertThrows(Throwable.class,
                () -> mockMvc.perform(login(EMAIL, SENHA, IP)));

        Throwable encontrada = causaNaCadeia(lancada, IllegalStateException.class);
        assertNotNull(encontrada);
        assertSame(original, encontrada);
        assertEquals(0, limitador.quantidadeDeEntradas());
        verifyNoInteractions(auditoriaService);
    }

    @Test
    void excecaoInesperadaNaoConsomeVagasELimitesContinuamFuncionando() throws Exception {
        AuthController controller = new AuthController(
                authenticationManager, usuarioRepository, jwtService, auditoriaService,
                limitador, new ClienteIpResolver());
        MockMvc mvc = mockMvcPara(controller);
        IllegalStateException inesperada = new IllegalStateException("erro interno");
        when(authenticationManager.authenticate(any())).thenThrow(inesperada);

        for (int i = 0; i < 5; i++) {
            assertThrows(IllegalStateException.class,
                    () -> controller.login(new LoginRequest(EMAIL, SENHA), requisicaoComIp(IP)));
        }
        assertEquals(0, limitador.quantidadeDeEntradas());
        verifyNoInteractions(auditoriaService);

        doThrow(new BadCredentialsException("Credenciais inválidas"))
                .when(authenticationManager).authenticate(any());
        for (int i = 0; i < 5; i++) {
            mvc.perform(login(EMAIL, "senhaErrada", IP))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.mensagem").value("Credenciais inválidas"));
        }
        verify(auditoriaService, times(5))
                .registrar(EMAIL, AcaoAuditoria.LOGIN_FALHA, null);

        mvc.perform(login(EMAIL, SENHA, IP))
                .andExpect(status().is(429))
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "900"));

        verify(authenticationManager, times(10)).authenticate(any());
        verify(auditoriaService, times(5)).registrar(anyString(), any(), any());
    }

    @Test
    void falhaNoRegistroDeFalhaPreservaExcecaoOriginalDaAutenticacaoELimpaReserva() {
        LoginRateLimiter limitadorComFalha = spy(limitador);
        doThrow(new IllegalStateException("falha ao registrar falha"))
                .when(limitadorComFalha).registrarFalha(any());
        BadCredentialsException original = new BadCredentialsException("Credenciais inválidas");
        when(authenticationManager.authenticate(any())).thenThrow(original);
        AuthController controller = new AuthController(
                authenticationManager, usuarioRepository, jwtService, auditoriaService,
                limitadorComFalha, new ClienteIpResolver());

        BadCredentialsException lancada = assertThrows(BadCredentialsException.class,
                () -> controller.login(new LoginRequest(EMAIL, SENHA), requisicaoComIp(IP)));

        assertSame(original, lancada);
        verify(limitadorComFalha).registrarFalha(any());
        verify(limitadorComFalha).cancelarReserva(any());
        assertEquals(0, limitador.quantidadeDeEntradas());
        verify(auditoriaService, times(1)).registrar(anyString(), any(), any());
        verify(auditoriaService).registrar(EMAIL, AcaoAuditoria.LOGIN_FALHA, null);
        verify(auditoriaService, never()).registrar(EMAIL, AcaoAuditoria.LOGIN_SUCESSO, null);
    }

    @Test
    void falhaNoCancelamentoNaoMascaraExcecaoOriginalDeAutenticacao() {
        LoginRateLimiter limitadorComFalha = spy(limitador);
        doThrow(new IllegalStateException("falha ao registrar falha"))
                .when(limitadorComFalha).registrarFalha(any());
        doThrow(new IllegalStateException("falha ao cancelar reserva"))
                .when(limitadorComFalha).cancelarReserva(any());
        BadCredentialsException original = new BadCredentialsException("Credenciais inválidas");
        when(authenticationManager.authenticate(any())).thenThrow(original);
        AuthController controller = new AuthController(
                authenticationManager, usuarioRepository, jwtService, auditoriaService,
                limitadorComFalha, new ClienteIpResolver());

        BadCredentialsException lancada = assertThrows(BadCredentialsException.class,
                () -> controller.login(new LoginRequest(EMAIL, SENHA), requisicaoComIp(IP)));

        assertSame(original, lancada);
        verify(limitadorComFalha).cancelarReserva(any());
        verify(auditoriaService).registrar(EMAIL, AcaoAuditoria.LOGIN_FALHA, null);
        verify(auditoriaService, never()).registrar(EMAIL, AcaoAuditoria.LOGIN_SUCESSO, null);
    }

    @Test
    void falhaNoCancelamentoNaoMascaraExcecaoOriginalInesperada() {
        LoginRateLimiter limitadorComFalha = spy(limitador);
        doThrow(new IllegalStateException("falha ao cancelar reserva"))
                .when(limitadorComFalha).cancelarReserva(any());
        IllegalStateException original = new IllegalStateException("erro inesperado");
        when(authenticationManager.authenticate(any())).thenThrow(original);
        AuthController controller = new AuthController(
                authenticationManager, usuarioRepository, jwtService, auditoriaService,
                limitadorComFalha, new ClienteIpResolver());

        IllegalStateException lancada = assertThrows(IllegalStateException.class,
                () -> controller.login(new LoginRequest(EMAIL, SENHA), requisicaoComIp(IP)));

        assertSame(original, lancada);
        verify(limitadorComFalha).cancelarReserva(any());
        verifyNoInteractions(auditoriaService);
    }

    @Test
    void falhaNoCancelamentoAposFalhaNoSucessoPreservaLogin200EAuditoria() throws Exception {
        LoginRateLimiter limitadorComFalha = spy(limitador);
        doThrow(new IllegalStateException("falha ao registrar sucesso"))
                .when(limitadorComFalha).registrarSucesso(any());
        doThrow(new IllegalStateException("falha ao cancelar reserva"))
                .when(limitadorComFalha).cancelarReserva(any());
        MockMvc mvc = mockMvcPara(new AuthController(
                authenticationManager, usuarioRepository, jwtService, auditoriaService,
                limitadorComFalha, new ClienteIpResolver()));
        prepararSucesso();

        mvc.perform(login(EMAIL, SENHA, IP))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("token-jwt"));

        verify(limitadorComFalha).registrarSucesso(any());
        verify(limitadorComFalha).cancelarReserva(any());
        verify(auditoriaService, times(1)).registrar(anyString(), any(), any());
        verify(auditoriaService).registrar(EMAIL, AcaoAuditoria.LOGIN_SUCESSO, null);
        verify(auditoriaService, never()).registrar(EMAIL, AcaoAuditoria.LOGIN_FALHA, null);
    }
}
