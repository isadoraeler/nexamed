package com.nexamed.api.seguranca;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClienteIpResolverTest {

    private final ClienteIpResolver resolver = new ClienteIpResolver();

    @Test
    void usaORemoteAddrComoFonteDoIp() {
        MockHttpServletRequest requisicao = new MockHttpServletRequest();
        requisicao.setRemoteAddr("198.51.100.7");
        requisicao.addHeader("X-Forwarded-For", "203.0.113.99");
        requisicao.addHeader("Forwarded", "for=203.0.113.99");

        assertEquals("198.51.100.7", resolver.resolver(requisicao));
    }

    @Test
    void usaDesconhecidoQuandoRemoteAddrEstaAusente() {
        MockHttpServletRequest requisicao = new MockHttpServletRequest();
        requisicao.setRemoteAddr("   ");

        assertEquals("desconhecido", resolver.resolver(requisicao));
    }

    @Test
    void aceitaRequisicaoNula() {
        assertEquals("desconhecido", resolver.resolver(null));
    }
}
