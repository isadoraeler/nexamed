package com.nexamed.api.lgpd;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/termo-lgpd")
public class TermoLgpdController {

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

    @GetMapping
    public TermoLgpdResponse termo() {
        return new TermoLgpdResponse(
                VERSAO,
                "Termo de consentimento para tratamento de dados pessoais",
                TEXTO.strip(),
                LocalDate.of(2026, 12, 10));
    }
}