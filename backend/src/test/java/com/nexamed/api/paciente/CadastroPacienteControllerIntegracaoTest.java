package com.nexamed.api.paciente;

import com.nexamed.api.auditoria.AcaoAuditoria;
import com.nexamed.api.auditoria.LogAuditoria;
import com.nexamed.api.auditoria.LogAuditoriaRepository;
import com.nexamed.api.lgpd.TermoLgpdResponse;
import com.nexamed.api.lgpd.TermoLgpdService;
import com.nexamed.api.usuario.Perfil;
import com.nexamed.api.usuario.Usuario;
import com.nexamed.api.usuario.UsuarioRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

@SpringBootTest
class CadastroPacienteControllerIntegracaoTest {

    private static final AtomicInteger SEQUENCIA = new AtomicInteger();

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PacienteRepository pacienteRepository;

    @Autowired
    private TermoLgpdService termoLgpdService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private LogAuditoriaRepository logAuditoriaRepository;

    private MockMvc mockMvc;
    private String emailAtual;
    private String cpfAtual;

    @BeforeEach
    void preparar() {
        mockMvc = webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        int numero = SEQUENCIA.incrementAndGet();
        emailAtual = "cadastro.integracao." + numero + "@teste.com";
        cpfAtual = String.format(Locale.ROOT, "9%010d", numero);
    }

    @AfterEach
    void limparDadosDoTeste() {
        List<LogAuditoria> logsDoEmail = logAuditoriaRepository.findTop100ByOrderByIdDesc()
                .stream()
                .filter(log -> emailAtual.equals(log.getUsuario()))
                .toList();
        logAuditoriaRepository.deleteAll(logsDoEmail);
        pacienteRepository.findByUsuarioEmail(emailAtual)
                .ifPresent(pacienteRepository::delete);
        pacienteRepository.flush();
        usuarioRepository.findByEmail(emailAtual)
                .ifPresent(usuarioRepository::delete);
        usuarioRepository.flush();
    }

    @Test
    void getTermoLgpdRetornaVersaoTituloTextoHashOficiais() throws Exception {
        TermoLgpdResponse oficial = termoLgpdService.obterTermo();

        MvcResult resultado = mockMvc.perform(get("/termo-lgpd"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.versao").value(oficial.versao()))
                .andExpect(jsonPath("$.titulo").value(oficial.titulo()))
                .andExpect(jsonPath("$.texto").value(oficial.texto()))
                .andExpect(jsonPath("$.atualizadoEm").value("2026-12-19"))
                .andExpect(jsonPath("$.hash").value(oficial.hash()))
                .andReturn();

        String corpo = resultado.getResponse().getContentAsString(StandardCharsets.UTF_8);
        String versaoRetornada = extrairCampoString(corpo, "versao");
        String hashRetornado = extrairCampoString(corpo, "hash");
        String atualizadoEmRetornado = extrairCampoString(corpo, "atualizadoEm");

        assertEquals(LocalDate.of(2026, 12, 19), oficial.atualizadoEm());
        assertEquals("2026-12-19", atualizadoEmRetornado);
        assertEquals(oficial.versao(), versaoRetornada);
        assertEquals(oficial.hash(), hashRetornado);
        assertEquals(sha256Hex(oficial.texto()), hashRetornado);
        assertTrue(hashRetornado.matches("[0-9a-f]{64}"));
        assertTrue(termoLgpdService.validar(versaoRetornada, hashRetornado));
        assertFalse(termoLgpdService.validar(versaoRetornada, sha256Hex("termo adulterado")));
    }

    @Test
    void cadastraPacienteComConsentimentoValidoEPersisteDadosNoBanco() throws Exception {
        String corpoTermo = mockMvc.perform(get("/termo-lgpd"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String versaoOficial = extrairCampoString(corpoTermo, "versao");
        String hashOficial = extrairCampoString(corpoTermo, "hash");
        assertTrue(termoLgpdService.validar(versaoOficial, hashOficial));

        long usuariosAntes = usuarioRepository.count();
        long pacientesAntes = pacienteRepository.count();
        Instant antes = Instant.now();

        mockMvc.perform(post("/pacientes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .characterEncoding("UTF-8")
                        .content(corpoCadastro(true, versaoOficial, hashOficial, true, true)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.nome").value("Paciente Integracao HTTP"))
                .andExpect(jsonPath("$.email").value(emailAtual));

        Instant depois = Instant.now();

        assertEquals(usuariosAntes + 1, usuarioRepository.count());
        assertEquals(pacientesAntes + 1, pacienteRepository.count());

        Usuario usuario = usuarioRepository.findByEmail(emailAtual).orElseThrow();
        Paciente paciente = pacienteRepository.findByUsuarioEmail(emailAtual).orElseThrow();

        assertEquals(Perfil.PACIENTE, usuario.getPerfil());
        assertNotEquals("Senha1234", usuario.getSenhaHash());
        assertTrue(passwordEncoder.matches("Senha1234", usuario.getSenhaHash()));
        assertEquals(usuario.getId(), paciente.getUsuario().getId());
        assertTrue(paciente.isConsentimentoLgpd());
        assertEquals(versaoOficial, paciente.getTermoVersao());
        assertEquals(hashOficial, paciente.getTermoHash());
        assertNotNull(paciente.getConsentimentoEm());
        assertFalse(paciente.getConsentimentoEm().isBefore(antes));
        assertFalse(paciente.getConsentimentoEm().isAfter(depois));

        List<LogAuditoria> logsConsentimento = logAuditoriaRepository.findTop100ByOrderByIdDesc()
                .stream()
                .filter(log -> emailAtual.equals(log.getUsuario()))
                .filter(log -> log.getAcao() == AcaoAuditoria.CONSENTIMENTO_LGPD_REGISTRADO)
                .toList();
        assertEquals(1, logsConsentimento.size());
        LogAuditoria log = logsConsentimento.get(0);
        String prefixoDetalhe = "termoVersao=" + versaoOficial
                + ";termoHash=" + hashOficial
                + ";consentimentoEm=";
        assertTrue(log.getDetalhe().startsWith(prefixoDetalhe));
        Instant consentimentoNoLog = Instant.parse(
                log.getDetalhe().substring(prefixoDetalhe.length()));
        assertEquals(paciente.getConsentimentoEm(),
                consentimentoNoLog.truncatedTo(java.time.temporal.ChronoUnit.MICROS));
        assertTrue(log.getDetalhe().length() <= 255);
    }

    @Test
    void rejeitaConsentimentoLgpdFalso() throws Exception {
        TermoLgpdResponse oficial = termoLgpdService.obterTermo();

        assertCadastroRejeitado(
                corpoCadastro(false, oficial.versao(), oficial.hash(), true, true),
                "consentimentoLgpd",
                "É obrigatório aceitar o termo LGPD");
    }

    @Test
    void rejeitaVersaoIncorreta() throws Exception {
        TermoLgpdResponse oficial = termoLgpdService.obterTermo();

        assertCadastroRejeitado(
                corpoCadastro(true, "2.0", oficial.hash(), true, true),
                null,
                "Versão ou hash do termo não corresponde ao termo vigente. " +
                        "Informe o hash do termo vigente.");
    }

    @Test
    void rejeitaHashIncorreto() throws Exception {
        TermoLgpdResponse oficial = termoLgpdService.obterTermo();

        assertCadastroRejeitado(
                corpoCadastro(true, oficial.versao(), "0".repeat(64), true, true),
                null,
                "Versão ou hash do termo não corresponde ao termo vigente. " +
                        "Informe o hash do termo vigente.");
    }

    @Test
    void rejeitaVersaoAusente() throws Exception {
        TermoLgpdResponse oficial = termoLgpdService.obterTermo();

        assertCadastroRejeitado(
                corpoCadastro(true, null, oficial.hash(), false, true),
                "termoVersao",
                "Versão do termo é obrigatória");
    }

    @Test
    void rejeitaHashAusente() throws Exception {
        TermoLgpdResponse oficial = termoLgpdService.obterTermo();

        assertCadastroRejeitado(
                corpoCadastro(true, oficial.versao(), null, true, false),
                "termoHash",
                "Hash do termo é obrigatório");
    }

    @Test
    void rejeitaVersaoVazia() throws Exception {
        TermoLgpdResponse oficial = termoLgpdService.obterTermo();

        assertCadastroRejeitado(
                corpoCadastro(true, "", oficial.hash(), true, true),
                "termoVersao",
                "Versão do termo é obrigatória");
    }

    @Test
    void rejeitaHashVazio() throws Exception {
        TermoLgpdResponse oficial = termoLgpdService.obterTermo();

        assertCadastroRejeitado(
                corpoCadastro(true, oficial.versao(), "", true, true),
                "termoHash",
                "Hash do termo é obrigatório");
    }

    @Test
    void rejeitaEmailCom256CaracteresSemPersistir() throws Exception {
        TermoLgpdResponse oficial = termoLgpdService.obterTermo();
        String email256 = "a".repeat(64) + "@" + "b".repeat(63) + "."
                + "c".repeat(63) + "." + "d".repeat(63);
        assertEquals(256, email256.length());
        String corpo = corpoCadastro(true, oficial.versao(), oficial.hash(), true, true)
                .replace("\"email\":\"" + emailAtual + "\"", "\"email\":\"" + email256 + "\"");

        mockMvc.perform(post("/pacientes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .characterEncoding("UTF-8")
                        .content(corpo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("Dados inválidos"))
                .andExpect(jsonPath("$.erros.email")
                        .value("O e-mail deve ter no máximo 255 caracteres"));

        assertTrue(usuarioRepository.findByEmail(email256).isEmpty());
        assertTrue(pacienteRepository.findByUsuarioEmail(email256).isEmpty());
    }

    private void assertCadastroRejeitado(String corpo, String campoErro,
                                         String mensagemEsperada) throws Exception {
        long usuariosAntes = usuarioRepository.count();
        long pacientesAntes = pacienteRepository.count();

        ResultActions acao = mockMvc.perform(post("/pacientes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .characterEncoding("UTF-8")
                        .content(corpo))
                .andExpect(status().isBadRequest());

        if (campoErro == null) {
            acao.andExpect(jsonPath("$.mensagem").value(mensagemEsperada));
        } else {
            acao.andExpect(jsonPath("$.mensagem").value("Dados inválidos"))
                    .andExpect(jsonPath("$.erros." + campoErro).value(mensagemEsperada));
        }

        String resposta = acao.andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        assertFalse(resposta.contains("Exception"), "Resposta não deve conter nomes de exceções");
        assertFalse(resposta.contains("com.nexamed"), "Resposta não deve conter pacotes internos");
        assertFalse(resposta.contains("org.springframework"), "Resposta não deve conter pacotes internos");
        assertFalse(resposta.contains("java."), "Resposta não deve conter detalhes internos");
        assertFalse(resposta.toLowerCase(Locale.ROOT).contains("stack"),
                "Resposta não deve conter stack trace");

        assertEquals(usuariosAntes, usuarioRepository.count(),
                "Nenhum usuário deveria ser persistido");
        assertEquals(pacientesAntes, pacienteRepository.count(),
                "Nenhum paciente deveria ser persistido");
        assertTrue(usuarioRepository.findByEmail(emailAtual).isEmpty(),
                "Usuário não deveria ser persistido");
        assertTrue(pacienteRepository.findByUsuarioEmail(emailAtual).isEmpty(),
                "Paciente não deveria ser persistido");
    }

    private String corpoCadastro(boolean consentimento, String versao, String hash,
                                 boolean incluirVersao, boolean incluirHash) {
        StringBuilder json = new StringBuilder();
        json.append("{")
                .append("\"nome\":\"Paciente Integracao HTTP\",")
                .append("\"email\":\"").append(emailAtual).append("\",")
                .append("\"senha\":\"Senha1234\",")
                .append("\"cpf\":\"").append(cpfAtual).append("\",")
                .append("\"telefone\":\"27999990000\",")
                .append("\"dataNascimento\":\"1998-03-10\",")
                .append("\"consentimentoLgpd\":").append(consentimento);
        if (incluirVersao) {
            json.append(",\"termoVersao\":").append(valorJson(versao));
        }
        if (incluirHash) {
            json.append(",\"termoHash\":").append(valorJson(hash));
        }
        return json.append("}").toString();
    }

    private String valorJson(String valor) {
        return valor == null ? "null" : "\"" + valor + "\"";
    }

    private String extrairCampoString(String json, String campo) {
        Matcher matcher = Pattern.compile(
                        "\"" + Pattern.quote(campo) + "\"\\s*:\\s*\"([^\"]*)\"")
                .matcher(json);
        assertTrue(matcher.find(), "Campo não encontrado no JSON: " + campo);
        return matcher.group(1);
    }

    private String sha256Hex(String texto) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(texto.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }
}
