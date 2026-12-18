package com.nexamed.api.auth;

import com.nexamed.api.auditoria.AcaoAuditoria;
import com.nexamed.api.auditoria.AuditoriaService;
import com.nexamed.api.erro.MuitasTentativasLoginException;
import com.nexamed.api.seguranca.ClienteIpResolver;
import com.nexamed.api.seguranca.JwtService;
import com.nexamed.api.usuario.Usuario;
import com.nexamed.api.usuario.UsuarioRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/login")
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    private final AuthenticationManager authenticationManager;
    private final UsuarioRepository usuarioRepository;
    private final JwtService jwtService;
    private final AuditoriaService auditoriaService;
    private final LoginRateLimiter loginRateLimiter;
    private final ClienteIpResolver clienteIpResolver;

    public AuthController(AuthenticationManager authenticationManager,
                          UsuarioRepository usuarioRepository,
                          JwtService jwtService,
                          AuditoriaService auditoriaService,
                          LoginRateLimiter loginRateLimiter,
                          ClienteIpResolver clienteIpResolver) {
        this.authenticationManager = authenticationManager;
        this.usuarioRepository = usuarioRepository;
        this.jwtService = jwtService;
        this.auditoriaService = auditoriaService;
        this.loginRateLimiter = loginRateLimiter;
        this.clienteIpResolver = clienteIpResolver;
    }

    @PostMapping
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest dados,
                                               HttpServletRequest requisicao) {
        LoginRateLimiter.Reserva reserva = reservarTentativa(dados.email(), requisicao);
        if (reserva != null && !reserva.permitida()) {
            if (reserva.bloqueioDefinitivo()) {
                throw MuitasTentativasLoginException.bloqueioDefinitivo(reserva.esperaSegundos());
            }
            throw MuitasTentativasLoginException.capacidadeTemporariamenteOcupada();
        }

        Authentication autenticacao;
        try {
            autenticacao = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(dados.email(), dados.senha()));
        } catch (AuthenticationException e) {
            registrarFalhaSemInterromperFluxo(reserva);
            auditoriaService.registrar(dados.email(), AcaoAuditoria.LOGIN_FALHA, null);
            throw e;
        } catch (RuntimeException | Error e) {
            cancelarReservaSemInterromperFluxo(reserva);
            throw e;
        }

        registrarSucessoSemInterromperFluxo(reserva);

        Usuario usuario = usuarioRepository.findByEmail(autenticacao.getName()).orElseThrow();
        String token = jwtService.gerarToken(usuario);
        auditoriaService.registrar(usuario.getEmail(), AcaoAuditoria.LOGIN_SUCESSO, null);

        return ResponseEntity.ok(
                new LoginResponse(token, "Bearer", jwtService.getExpiracaoMinutos()));
    }

    private LoginRateLimiter.Reserva reservarTentativa(String email, HttpServletRequest requisicao) {
        try {
            String ip = clienteIpResolver.resolver(requisicao);
            return loginRateLimiter.reservar(ip, email);
        } catch (RuntimeException ex) {
            log.warn("Limitador de tentativas de login indisponível; autenticação seguirá sem limitação", ex);
            return null;
        }
    }

    private void registrarFalhaSemInterromperFluxo(LoginRateLimiter.Reserva reserva) {
        if (reserva == null) {
            return;
        }
        try {
            loginRateLimiter.registrarFalha(reserva);
        } catch (RuntimeException ex) {
            log.warn("Falha ao registrar tentativa de login no limitador; liberando reserva e preservando fluxo de autenticação", ex);
            cancelarReservaSemInterromperFluxo(reserva);
        }
    }

    private void registrarSucessoSemInterromperFluxo(LoginRateLimiter.Reserva reserva) {
        if (reserva == null) {
            return;
        }
        try {
            loginRateLimiter.registrarSucesso(reserva);
        } catch (RuntimeException ex) {
            log.warn("Falha ao registrar sucesso de login no limitador; liberando reserva e preservando fluxo de autenticação", ex);
            cancelarReservaSemInterromperFluxo(reserva);
        }
    }

    private void cancelarReservaSemInterromperFluxo(LoginRateLimiter.Reserva reserva) {
        if (reserva == null) {
            return;
        }
        try {
            loginRateLimiter.cancelarReserva(reserva);
        } catch (RuntimeException ex) {
            log.warn("Falha ao liberar reserva do limitador de login; fluxo de autenticação preservado", ex);
        }
    }
}