package com.nexamed.api.seguranca;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

@Component
public class ClienteIpResolver {

    private static final String IP_DESCONHECIDO = "desconhecido";

    /**
     * Usa apenas o endereço do par TCP. Cabeçalhos como X-Forwarded-For e Forwarded
     * só devem ser considerados quando houver um proxy confiável explicitamente configurado.
     */
    public String resolver(HttpServletRequest requisicao) {
        if (requisicao == null) {
            return IP_DESCONHECIDO;
        }

        String ip = requisicao.getRemoteAddr();
        if (ip == null || ip.isBlank()) {
            return IP_DESCONHECIDO;
        }

        return ip.strip();
    }
}
