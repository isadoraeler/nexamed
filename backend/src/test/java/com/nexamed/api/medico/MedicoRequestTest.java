package com.nexamed.api.medico;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MedicoRequestTest {

    private static final Validator VALIDADOR = Validation.buildDefaultValidatorFactory().getValidator();

    private MedicoRequest valido() {
        return new MedicoRequest("Dr. Carlos Teste", "carlos@teste.com", "Medico1234", "123456/ES", 1L);
    }

    private MedicoRequest comSenha(String senha) {
        return new MedicoRequest("Dr. Carlos Teste", "carlos@teste.com", senha, "123456/ES", 1L);
    }

    private MedicoRequest comEmail(String email) {
        return new MedicoRequest("Dr. Carlos Teste", email, "Medico1234", "123456/ES", 1L);
    }

    private MedicoRequest comNome(String nome) {
        return new MedicoRequest(nome, "carlos@teste.com", "Medico1234", "123456/ES", 1L);
    }

    private MedicoRequest comCrm(String crm) {
        return new MedicoRequest("Dr. Carlos Teste", "carlos@teste.com", "Medico1234", crm, 1L);
    }

    private Set<ConstraintViolation<MedicoRequest>> validar(MedicoRequest dados) {
        return VALIDADOR.validate(dados);
    }

    private List<String> mensagensDe(MedicoRequest dados, String campo) {
        return validar(dados).stream()
                .filter(v -> v.getPropertyPath().toString().equals(campo))
                .map(ConstraintViolation::getMessage)
                .toList();
    }

    @Test
    void aceitaMedicoValido() {
        assertTrue(validar(valido()).isEmpty());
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
    void mantemSenhaObrigatoria() {
        assertTrue(mensagensDe(comSenha(" "), "senha").contains("Senha é obrigatória"));
    }

    @Test
    void mantemValidacaoDeEmail() {
        assertTrue(mensagensDe(comEmail("carlos"), "email").contains("E-mail inválido"));
        assertTrue(mensagensDe(comEmail(" "), "email").contains("E-mail é obrigatório"));
    }

    @Test
    void aceitaNomeEEmailCom255Caracteres() {
        String email255 = "a".repeat(64) + "@" + "b".repeat(63) + "."
                + "c".repeat(63) + "." + "d".repeat(62);
        assertEquals(255, email255.length());

        assertTrue(validar(comNome("n".repeat(255))).isEmpty());
        assertTrue(validar(comEmail(email255)).isEmpty());
    }

    @Test
    void rejeitaNomeCom256Caracteres() {
        assertEquals(List.of("O nome deve ter no máximo 255 caracteres"),
                mensagensDe(comNome("n".repeat(256)), "nome"));
    }

    @Test
    void rejeitaEmailCom256Caracteres() {
        String email256 = "a".repeat(64) + "@" + "b".repeat(63) + "."
                + "c".repeat(63) + "." + "d".repeat(63);
        assertEquals(256, email256.length());
        assertEquals(List.of("O e-mail deve ter no máximo 255 caracteres"),
                mensagensDe(comEmail(email256), "email"));
    }

    @Test
    void mantemValidacaoDeCrm() {
        assertEquals(List.of("O CRM deve seguir o formato 123456/ES"),
                mensagensDe(comCrm("123/ES"), "crm"));
        assertEquals(List.of("O CRM deve seguir o formato 123456/ES"),
                mensagensDe(comCrm("123456/es"), "crm"));
        assertEquals(List.of("O CRM deve seguir o formato 123456/ES"),
                mensagensDe(comCrm("123456/ESX"), "crm"));
    }

    @Test
    void mantemNomeEEspecialidadeObrigatorios() {
        MedicoRequest dados = new MedicoRequest(
                " ", "carlos@teste.com", "Medico1234", "123456/ES", null);

        assertTrue(mensagensDe(dados, "nome").contains("Nome é obrigatório"));
        assertTrue(mensagensDe(dados, "especialidadeId").contains("Especialidade é obrigatória"));
    }
}
