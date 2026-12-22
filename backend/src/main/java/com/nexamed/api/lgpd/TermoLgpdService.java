package com.nexamed.api.lgpd;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
public class TermoLgpdService {

    static final String VERSAO = "1.0";

    static final String TITULO = "Termo de consentimento para tratamento de dados pessoais";

    static final String TEXTO = """
            Este é um projeto acadêmico e de portfólio. Todos os dados devem ser fictícios: não informe dados pessoais reais.

            1. Dados tratados: nome, e-mail, CPF, telefone, data de nascimento e informações das consultas agendadas.

            2. Finalidade: cadastrar o paciente, permitir o agendamento e o cancelamento de consultas e manter registros de segurança (auditoria).

            3. Como os dados são protegidos: a senha é armazenada apenas como hash; o CPF é mascarado nas respostas da API; o acesso aos dados depende do perfil do usuário; o registro de auditoria não guarda senha nem CPF.

            4. Compartilhamento: os dados não são compartilhados com terceiros.

            5. Seus direitos (Lei nº 13.709/2018, LGPD): você pode solicitar confirmação do tratamento, acesso, correção e eliminação dos seus dados. Neste projeto acadêmico, esses pedidos ainda não estão automatizados.

            6. Consentimento: ao aceitar este termo, você declara que leu e concorda com o tratamento descrito acima.
            """;

    static final LocalDate DATA_PUBLICACAO = LocalDate.of(2026, 12, 19);

    private record TermoPublicado(String versao, String titulo, String texto,
                                  LocalDate atualizadoEm, String hash) {}

    // Histórico append-only: novos termos devem ser acrescentados ao final da lista.
    // O último item é sempre o termo vigente; os anteriores seguem disponíveis para
    // comprovar qual texto e hash foram aceitos por cada paciente.
    private static final List<TermoPublicado> HISTORICO = List.of(
            publicar(VERSAO, TITULO, TEXTO, DATA_PUBLICACAO)
    );

    private static TermoPublicado publicar(String versao, String titulo, String texto, LocalDate data) {
        String textoNormalizado = texto.strip();
        return new TermoPublicado(versao, titulo, textoNormalizado, data, hashSha256(textoNormalizado));
    }

    public TermoLgpdResponse obterTermo() {
        return converter(HISTORICO.get(HISTORICO.size() - 1));
    }

    public Optional<TermoLgpdResponse> obterPorVersao(String versao) {
        if (versao == null) {
            return Optional.empty();
        }
        return HISTORICO.stream()
                .filter(termo -> termo.versao().equals(versao))
                .findFirst()
                .map(this::converter);
    }

    public boolean validar(String versao, String hash) {
        if (versao == null || hash == null) {
            return false;
        }
        TermoLgpdResponse vigente = obterTermo();
        return vigente.versao().equals(versao) && vigente.hash().equals(hash);
    }

    /**
     * Confere a integridade de um consentimento já registrado contra o histórico
     * de termos publicados, inclusive depois que uma versão mais nova entrar em vigor.
     */
    public boolean validarIntegridade(String versao, String hash) {
        if (versao == null || hash == null) {
            return false;
        }
        return obterPorVersao(versao)
                .map(termo -> termo.hash().equals(hash))
                .orElse(false);
    }

    private TermoLgpdResponse converter(TermoPublicado termo) {
        return new TermoLgpdResponse(
                termo.versao(),
                termo.titulo(),
                termo.texto(),
                termo.atualizadoEm(),
                termo.hash()
        );
    }

    private static String hashSha256(String texto) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(texto.getBytes(StandardCharsets.UTF_8));
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) {
                    hexString.append('0');
                }
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 não disponível", e);
        }
    }
}
