package com.nexamed.api.seguranca;

import com.nexamed.api.usuario.Usuario;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.Optional;

@Service
public class JwtService {

    private final SecretKey chave;
    private final long expiracaoMinutos;

    public JwtService(@Value("${jwt.secret}") String segredo,
                      @Value("${jwt.expiracao-minutos}") long expiracaoMinutos) {
        byte[] bytes = segredo.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET deve ter pelo menos 32 caracteres");
        }
        this.chave = Keys.hmacShaKeyFor(bytes);
        this.expiracaoMinutos = expiracaoMinutos;
    }

    public String gerarToken(Usuario usuario) {
        Instant agora = Instant.now();
        return Jwts.builder()
                .subject(usuario.getEmail())
                .claim("perfil", usuario.getPerfil().name())
                .issuedAt(Date.from(agora))
                .expiration(Date.from(agora.plus(expiracaoMinutos, ChronoUnit.MINUTES)))
                .signWith(chave)
                .compact();
    }

    public Optional<String> extrairEmail(String token) {
        try {
            return Optional.of(lerClaims(token).getSubject());
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public boolean tokenValido(String token) {
        return extrairEmail(token).isPresent();
    }

    public long getExpiracaoMinutos() {
        return expiracaoMinutos;
    }

    private Claims lerClaims(String token) {
        validarAssinatura(token);
        return Jwts.parser().verifyWith(chave).build()
                .parseSignedClaims(token).getPayload();
    }

    // O decodificador Base64URL do JJWT e leniente e pode ignorar um caractere
    // extra no fim da assinatura. O decoder do JDK rejeita esse formato.
    private void validarAssinatura(String token) {
        String[] partes = token.split("\\.", -1);
        if (partes.length != 3) {
            throw new MalformedJwtException("Token JWT malformado");
        }
        try {
            Base64.getUrlDecoder().decode(partes[2]);
        } catch (IllegalArgumentException e) {
            throw new MalformedJwtException("Assinatura JWT invalida", e);
        }
    }
}
