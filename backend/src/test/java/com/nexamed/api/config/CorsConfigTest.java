package com.nexamed.api.config;

import org.junit.jupiter.api.Test;
import org.springframework.web.cors.CorsConfiguration;

import static org.junit.jupiter.api.Assertions.*;

class CorsConfigTest {

    private CorsConfiguration configuracao() {
        return new CorsConfig("http://localhost:5500, http://127.0.0.1:5500").configuracao();
    }

    @Test
    void aceitaAsOrigensConfiguradas() {
        CorsConfiguration configuracao = configuracao();

        assertEquals("http://localhost:5500", configuracao.checkOrigin("http://localhost:5500"));
        assertEquals("http://127.0.0.1:5500", configuracao.checkOrigin("http://127.0.0.1:5500"));
    }

    @Test
    void recusaOrigemNaoConfigurada() {
        assertNull(configuracao().checkOrigin("http://site-malicioso.com"));
    }

    @Test
    void recusaMesmaOrigemEmOutraPorta() {
        assertNull(configuracao().checkOrigin("http://localhost:3000"));
    }

    @Test
    void naoUsaCoringaDeOrigem() {
        assertFalse(configuracao().getAllowedOrigins().contains("*"));
    }

    @Test
    void naoPermiteCredenciais() {
        assertNotEquals(Boolean.TRUE, configuracao().getAllowCredentials());
    }

    @Test
    void permiteApenasMetodosECabecalhosNecessarios() {
        CorsConfiguration configuracao = configuracao();

        assertTrue(configuracao.getAllowedMethods().contains("PATCH"));
        assertFalse(configuracao.getAllowedMethods().contains("DELETE"));
        assertTrue(configuracao.getAllowedHeaders().contains("Authorization"));
    }
}