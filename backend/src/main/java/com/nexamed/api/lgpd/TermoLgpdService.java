package com.nexamed.api.lgpd;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;

@Service
public class TermoLgpdService {

    static final String VERSAO = "1.0";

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

    public TermoLgpdResponse obterTermo() {
        String hash = hashSha256(TEXTO.strip());
        return new TermoLgpdResponse(
                VERSAO,
                "Termo de consentimento para tratamento de dados pessoais",
                TEXTO.strip(),
                DATA_PUBLICACAO,
                hash
        );
    }

    public boolean validar(String versao, String hash) {
        if (versao == null || hash == null) {
            return false;
        }
        return VERSAO.equals(versao) && hashSha256(TEXTO.strip()).equals(hash);
    }

    private String hashSha256(String texto) {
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
