package com.nexamed.api.paciente;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class CadastroPacienteRequestTest {

    private static final Validator VALIDADOR = Validation.buildDefaultValidatorFactory().getValidator();

    private static final String EMAIL_255 = "a".repeat(64) + "@" + "b".repeat(63) + "."
            + "c".repeat(63) + "." + "d".repeat(62);
    private static final String EMAIL_256 = "a".repeat(64) + "@" + "b".repeat(63) + "."
            + "c".repeat(63) + "." + "d".repeat(63);

    private CadastroPacienteRequest valido() {
        return new CadastroPacienteRequest(
                "Ana Teste", "ana@teste.com", "Senha1234", "98765432100",
                "27999990000", LocalDate.of(1998, 3, 10), true,
                "1.0", "hash-de-teste");
    }

    private CadastroPacienteRequest comNome(String nome) {
        return new CadastroPacienteRequest(
                nome, "ana@teste.com", "Senha1234", "98765432100",
                "27999990000", LocalDate.of(1998, 3, 10), true,
                "1.0", "hash-de-teste");
    }

    private CadastroPacienteRequest comEmail(String email) {
        return new CadastroPacienteRequest(
                "Ana Teste", email, "Senha1234", "98765432100",
                "27999990000", LocalDate.of(1998, 3, 10), true,
                "1.0", "hash-de-teste");
    }

    private CadastroPacienteRequest comSenha(String senha) {
        return new CadastroPacienteRequest(
                "Ana Teste", "ana@teste.com", senha, "98765432100",
                "27999990000", LocalDate.of(1998, 3, 10), true,
                "1.0", "hash-de-teste");
    }

    private CadastroPacienteRequest comTelefone(String telefone) {
        return new CadastroPacienteRequest(
                "Ana Teste", "ana@teste.com", "Senha1234", "98765432100",
                telefone, LocalDate.of(1998, 3, 10), true,
                "1.0", "hash-de-teste");
    }

    private CadastroPacienteRequest comTermo(String versao, String hash) {
        return new CadastroPacienteRequest(
                "Ana Teste", "ana@teste.com", "Senha1234", "98765432100",
                "27999990000", LocalDate.of(1998, 3, 10), true,
                versao, hash);
    }

    private Set<ConstraintViolation<CadastroPacienteRequest>> validar(CadastroPacienteRequest dados) {
        return VALIDADOR.validate(dados);
    }

    private List<String> mensagensDe(CadastroPacienteRequest dados, String campo) {
        return validar(dados).stream()
                .filter(v -> v.getPropertyPath().toString().equals(campo))
                .map(ConstraintViolation::getMessage)
                .toList();
    }

    @Test
    void aceitaCadastroValido() {
        assertTrue(validar(valido()).isEmpty());
    }

    @Test
    void aceitaNomeCom255Caracteres() {
        String nome = "n".repeat(255);
        assertTrue(validar(comNome(nome)).isEmpty());
    }

    @Test
    void rejeitaNomeCom256Caracteres() {
        String nome = "n".repeat(256);
        assertEquals(List.of("O nome deve ter no máximo 255 caracteres"),
                mensagensDe(comNome(nome), "nome"));
    }

    @Test
    void aceitaEmailCom255Caracteres() {
        assertTrue(validar(comEmail(EMAIL_255)).isEmpty());
    }

    @Test
    void rejeitaEmailCom256Caracteres() {
        assertEquals(256, EMAIL_256.length());
        assertTrue(mensagensDe(comEmail(EMAIL_256), "email")
                .contains("O e-mail deve ter no máximo 255 caracteres"));
    }

    @Test
    void aceitaTelefoneCom255Caracteres() {
        String telefone = "2".repeat(255);
        assertTrue(validar(comTelefone(telefone)).isEmpty());
    }

    @Test
    void rejeitaTelefoneCom256Caracteres() {
        String telefone = "2".repeat(256);
        assertEquals(List.of("O telefone deve ter no máximo 255 caracteres"),
                mensagensDe(comTelefone(telefone), "telefone"));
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
    void aceitaSenhaCom8Caracteres() {
        assertTrue(validar(comSenha("12345678")).isEmpty());
    }

    @Test
    void rejeitaSenhaCom7Caracteres() {
        List<String> mensagens = mensagensDe(comSenha("1234567"), "senha");
        assertEquals(List.of("A senha deve ter no mínimo 8 caracteres"), mensagens);
    }

    @Test
    void mantemValidacaoDeCpfEConsentimentoLgpd() {
        CadastroPacienteRequest dados = new CadastroPacienteRequest(
                "Ana Teste", "ana@teste.com", "Senha1234", "123",
                "27999990000", LocalDate.of(1998, 3, 10), false,
                "1.0", "hash-de-teste");

        assertTrue(mensagensDe(dados, "cpf").contains("O CPF deve ter 11 dígitos, só números"));
        assertTrue(mensagensDe(dados, "consentimentoLgpd")
                .contains("É obrigatório aceitar o termo LGPD"));
    }

    @Test
    void rejeitaVersaoDoTermoAusente() {
        assertEquals(List.of("Versão do termo é obrigatória"),
                mensagensDe(comTermo(null, "hash-de-teste"), "termoVersao"));
    }

    @Test
    void rejeitaVersaoDoTermoVazia() {
        assertEquals(List.of("Versão do termo é obrigatória"),
                mensagensDe(comTermo("", "hash-de-teste"), "termoVersao"));
    }

    @Test
    void rejeitaVersaoDoTermoComApenasEspacos() {
        assertEquals(List.of("Versão do termo é obrigatória"),
                mensagensDe(comTermo("   ", "hash-de-teste"), "termoVersao"));
    }

    @Test
    void rejeitaHashDoTermoAusente() {
        assertEquals(List.of("Hash do termo é obrigatório"),
                mensagensDe(comTermo("1.0", null), "termoHash"));
    }

    @Test
    void rejeitaHashDoTermoVazio() {
        assertEquals(List.of("Hash do termo é obrigatório"),
                mensagensDe(comTermo("1.0", ""), "termoHash"));
    }

    @Test
    void rejeitaHashDoTermoComApenasEspacos() {
        assertEquals(List.of("Hash do termo é obrigatório"),
                mensagensDe(comTermo("1.0", "   "), "termoHash"));
    }
}
