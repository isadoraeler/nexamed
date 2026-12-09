package com.nexamed.api.auth;

import com.nexamed.api.auditoria.AcaoAuditoria;
import com.nexamed.api.auditoria.AuditoriaService;
import com.nexamed.api.seguranca.JwtService;
import com.nexamed.api.usuario.Usuario;
import com.nexamed.api.usuario.UsuarioRepository;
import jakarta.validation.Valid;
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

    private final AuthenticationManager authenticationManager;
    private final UsuarioRepository usuarioRepository;
    private final JwtService jwtService;
    private final AuditoriaService auditoriaService;

    public AuthController(AuthenticationManager authenticationManager,
                          UsuarioRepository usuarioRepository,
                          JwtService jwtService,
                          AuditoriaService auditoriaService) {
        this.authenticationManager = authenticationManager;
        this.usuarioRepository = usuarioRepository;
        this.jwtService = jwtService;
        this.auditoriaService = auditoriaService;
    }

    @PostMapping
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest dados) {
        Authentication autenticacao;
        try {
            autenticacao = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(dados.email(), dados.senha()));
        } catch (AuthenticationException e) {
            auditoriaService.registrar(dados.email(), AcaoAuditoria.LOGIN_FALHA, null);
            throw e;
        }

        Usuario usuario = usuarioRepository.findByEmail(autenticacao.getName()).orElseThrow();
        String token = jwtService.gerarToken(usuario);
        auditoriaService.registrar(usuario.getEmail(), AcaoAuditoria.LOGIN_SUCESSO, null);

        return ResponseEntity.ok(
                new LoginResponse(token, "Bearer", jwtService.getExpiracaoMinutos()));
    }
}