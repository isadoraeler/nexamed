package com.nexamed.api.auth;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class LoginRequestTest {

    private static final Validator VALIDADOR = Validation.buildDefaultValidatorFactory().getValidator();

    private static final String EMAIL_255 = "a".repeat(64) + "@" + "b".repeat(63) + "."
            + "c".repeat(63) + "." + "d".repeat(62);
    private static final String EMAIL_256 = "a".repeat(64) + "@" + "b".repeat(63) + "."
            + "c".repeat(63) + "." + "d".repeat(63);

    private LoginRequest comEmail(String email) {
        return new LoginRequest(email, "Senha1234");
    }

    private LoginRequest comSenha(String senha) {
        return new LoginRequest("ana@teste.com", senha);
    }

    private Set<ConstraintViolation<LoginRequest>> validar(LoginRequest dados) {
        return VALIDADOR.validate(dados);
    }

    private List<String> mensagensDe(LoginRequest dados, String campo) {
        return validar(dados).stream()
                .filter(v -> v.getPropertyPath().toString().equals(campo))
                .map(ConstraintViolation::getMessage)
                .toList();
    }

    @Test
    void aceitaLoginValido() {
        assertTrue(validar(new LoginRequest("ana@teste.com", "Senha1234")).isEmpty());
    }

    @Test
    void aceitaEmailCom255Caracteres() {
        assertEquals(255, EMAIL_255.length());
        assertTrue(validar(comEmail(EMAIL_255)).isEmpty());
    }

    @Test
    void rejeitaEmailCom256Caracteres() {
        assertEquals(256, EMAIL_256.length());
        assertTrue(mensagensDe(comEmail(EMAIL_256), "email")
                .contains("O e-mail deve ter no máximo 255 caracteres"));
    }

    @Test
    void mantemValidacaoDeEmailInvalido() {
        assertTrue(mensagensDe(comEmail("ana"), "email").contains("E-mail inválido"));
    }

    @Test
    void mantemEmailObrigatorio() {
        assertTrue(mensagensDe(comEmail(" "), "email").contains("E-mail é obrigatório"));
    }

    @Test
    void aceitaSenhaAsciiCom72Bytes() {
        assertTrue(validar(comSenha("a".repeat(72))).isEmpty());
    }

    @Test
    void rejeitaSenhaAsciiCom73Bytes() {
        List<String> mensagens = mensagensDe(comSenha("a".repeat(73)), "senha");
        assertEquals(List.of("A senha deve ter no máximo 72 bytes (UTF-8)"), mensagens);
    }

    @Test
    void aceitaSenhaCom36LetrasEAcute() {
        String senha = "é".repeat(36); // 36 caracteres = 72 bytes UTF-8
        assertEquals(36, senha.length());
        assertEquals(72, senha.getBytes(StandardCharsets.UTF_8).length);
        assertTrue(validar(comSenha(senha)).isEmpty());
    }

    @Test
    void rejeitaSenhaCom37LetrasEAcute() {
        String senha = "é".repeat(37); // 37 caracteres = 74 bytes UTF-8
        assertEquals(74, senha.getBytes(StandardCharsets.UTF_8).length);
        List<String> mensagens = mensagensDe(comSenha(senha), "senha");
        assertEquals(List.of("A senha deve ter no máximo 72 bytes (UTF-8)"), mensagens);
    }

    @Test
    void mantemSenhaObrigatoria() {
        assertTrue(mensagensDe(comSenha(" "), "senha").contains("Senha é obrigatória"));
    }

    @Test
    void naoAplicaMinimoDeOitoCaracteresNoLogin() {
        assertTrue(validar(comSenha("abc")).isEmpty());
    }
}
