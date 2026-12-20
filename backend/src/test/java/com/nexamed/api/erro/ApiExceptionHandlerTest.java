package com.nexamed.api.erro;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.MissingServletRequestParameterException;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ApiExceptionHandlerTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    void trataConflitoComHttp409EMensagemDaExcecao() {
        ResponseEntity<Map<String, String>> resposta = handler.tratarConflito(
                new ConflitoException("Já existe um cadastro com este e-mail"));

        assertEquals(HttpStatus.CONFLICT, resposta.getStatusCode());
        assertEquals(Map.of("mensagem", "Já existe um cadastro com este e-mail"),
                resposta.getBody());
    }

    @Test
    void trataNaoEncontradoComHttp404EMensagemDaExcecao() {
        ResponseEntity<Map<String, String>> resposta = handler.tratarNaoEncontrado(
                new NaoEncontradoException("Médico não encontrado"));

        assertEquals(HttpStatus.NOT_FOUND, resposta.getStatusCode());
        assertEquals(Map.of("mensagem", "Médico não encontrado"), resposta.getBody());
    }

    @Test
    void trataRegraDeNegocioComHttp400EMensagemDaExcecao() {
        ResponseEntity<Map<String, String>> resposta = handler.tratarRegraDeNegocio(
                new RegraDeNegocioException("Horário fora do atendimento do médico"));

        assertEquals(HttpStatus.BAD_REQUEST, resposta.getStatusCode());
        assertEquals(Map.of("mensagem", "Horário fora do atendimento do médico"),
                resposta.getBody());
    }

    @Test
    void trataFalhaDeAutenticacaoComHttp401SemExporEmailOuDetalhesDaExcecao() {
        BadCredentialsException excecao =
                new BadCredentialsException("Usuário ana@teste.com não encontrado");

        ResponseEntity<Map<String, String>> resposta = handler.tratarAutenticacao(excecao);

        assertEquals(HttpStatus.UNAUTHORIZED, resposta.getStatusCode());
        assertEquals(Map.of("mensagem", "Credenciais inválidas"), resposta.getBody());
        String corpo = String.valueOf(resposta.getBody());
        assertFalse(corpo.contains("ana@teste.com"));
        assertFalse(corpo.contains(excecao.getMessage()));
        assertFalse(corpo.contains("BadCredentialsException"));
        assertFalse(corpo.contains("com.nexamed"));
    }

    @Test
    void trataCorpoInvalidoComHttp400SemExporDetalhesDoParser() {
        HttpMessageNotReadableException excecao = new HttpMessageNotReadableException(
                "JSON parse error: Unexpected character ('x' (code 120)): expected a valid value",
                new MockHttpInputMessage("{invalido}".getBytes(StandardCharsets.UTF_8)));

        ResponseEntity<Map<String, String>> resposta = handler.tratarCorpoInvalido(excecao);

        assertEquals(HttpStatus.BAD_REQUEST, resposta.getStatusCode());
        assertEquals(Map.of("mensagem", "Corpo da requisição inválido"), resposta.getBody());
        String corpo = String.valueOf(resposta.getBody());
        assertFalse(corpo.contains("JSON parse error"));
        assertFalse(corpo.contains("Unexpected character"));
        assertFalse(corpo.contains("HttpMessageNotReadableException"));
        assertFalse(corpo.contains("com.fasterxml"));
    }

    @Test
    void trataParametroObrigatorioAusenteComHttp400InformandoONome() {
        MissingServletRequestParameterException excecao =
                new MissingServletRequestParameterException("data", "String");

        ResponseEntity<Map<String, String>> resposta = handler.tratarParametroAusente(excecao);

        assertEquals(HttpStatus.BAD_REQUEST, resposta.getStatusCode());
        assertEquals(Map.of("mensagem", "Parâmetro obrigatório ausente: data"),
                resposta.getBody());
    }
}
