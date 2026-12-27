package com.nexamed.api.seguranca;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SegurancaAutenticacaoTest extends SegurancaTestBase {

    // ---------- Sem token: toda rota protegida responde 401 ----------

    @ParameterizedTest(name = "{0} {1} sem token deve responder 401")
    @CsvSource({
            "GET,/me",
            "GET,/especialidades",
            "POST,/especialidades",
            "PUT,/especialidades/1",
            "GET,/medicos",
            "POST,/medicos",
            "GET,/medicos/1/horarios",
            "POST,/medicos/1/horarios",
            "GET,/medicos/1/horarios-disponiveis?data=2026-12-28",
            "GET,/consultas",
            "POST,/consultas",
            "PATCH,/consultas/1/cancelar",
            "PATCH,/consultas/1/concluir",
            "GET,/auditoria",
            "POST,/termo-lgpd/1.0",
            "GET,/termo-lgpd/1.0/extra"
    })
    void rotasProtegidasExigemToken(String metodo, String caminho) throws Exception {
        chamar(metodo, caminho, null, corpoPara(metodo))
                .andExpect(status().isUnauthorized());
    }

    // ---------- Rotas públicas continuam abertas ----------

    @Test
    void termoLgpdEPublico() throws Exception {
        assertEquals(200, chamar("GET", "/termo-lgpd", null, null)
                .andReturn().getResponse().getStatus());
    }

    @Test
    void termoLgpdPorVersaoExistenteEPublico() throws Exception {
        chamar("GET", "/termo-lgpd/1.0", null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versao").value("1.0"));
    }

    @Test
    void termoLgpdPorVersaoDesconhecidaRetorna404SemToken() throws Exception {
        chamar("GET", "/termo-lgpd/9.9", null, null)
                .andExpect(status().isNotFound());
    }

    @Test
    void meSemTokenContinuaRetornando401() throws Exception {
        chamar("GET", "/me", null, null)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void auditoriaSemTokenContinuaRetornando401() throws Exception {
        chamar("GET", "/auditoria", null, null)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void cadastroDePacienteELoginNaoExigemToken() throws Exception {
        // Com corpo vazio a API responde 400 (validação), mas nunca 401 ou 403
        int cadastro = chamar("POST", "/pacientes", null, "{}").andReturn().getResponse().getStatus();
        int login = chamar("POST", "/login", null, "{}").andReturn().getResponse().getStatus();

        assertTrue(cadastro != 401 && cadastro != 403, "POST /pacientes deve ser público: " + cadastro);
        assertTrue(login != 401 && login != 403, "POST /login deve ser público: " + login);
    }

    // ---------- Tokens ruins: sempre 401 ----------

    @Test
    void tokenValidoAutentica() throws Exception {
        chamar("GET", "/me", tokenPaciente, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.perfil").value("PACIENTE"));
    }

    @Test
    void tokenAdulteradoEhRecusado() throws Exception {
        chamar("GET", "/me", tokenPaciente + "x", null)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenQueNaoEhUmJwtEhRecusado() throws Exception {
        chamar("GET", "/me", "isso.nao.eh.um.token", null)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenExpiradoEhRecusado() throws Exception {
        String expirado = new JwtService(segredo, -1).gerarToken(paciente);

        chamar("GET", "/me", expirado, null)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenAssinadoComOutroSegredoEhRecusado() throws Exception {
        String estranho = new JwtService("outro-segredo-completamente-diferente-1234567890", 60)
                .gerarToken(paciente);

        chamar("GET", "/me", estranho, null)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenDeUsuarioQueDeixouDeExistirEhRecusado() throws Exception {
        usuarioRepository.delete(paciente);

        chamar("GET", "/me", tokenPaciente, null)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void cabecalhoSemOPrefixoBearerEhRecusado() throws Exception {
        mockMvc.perform(get("/me").header("Authorization", tokenPaciente))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void esquemaBasicEhRecusado() throws Exception {
        mockMvc.perform(get("/me").header("Authorization", "Basic dXNlcjpzZW5oYQ=="))
                .andExpect(status().isUnauthorized());
    }
}