# Política de Segurança do NexaMed

O NexaMed é um projeto acadêmico e de portfólio de agendamento de consultas médicas. A demonstração usa apenas dados fictícios e não deve ser utilizada para armazenar dados pessoais reais.

A segurança faz parte dos objetivos do projeto e relatos de vulnerabilidade são bem-vindos. Esta política explica como relatar um problema de forma responsável e o que esperar do processo.

## Divulgação responsável

- Não abra uma issue pública com detalhes técnicos de exploração, provas de conceito ofensivas, dados de usuários ou informações que possam ser usadas para atacar o sistema.
- Não acesse, altere, exclua ou exponha dados de terceiros. Use apenas dados fictícios e o mínimo necessário para demonstrar o problema.
- Não execute testes de carga, negação de serviço, varreduras agressivas ou qualquer ação que possa degradar ou interromper a demonstração publicada.
- Ao encontrar um problema, interrompa o teste, preserve as evidências mínimas e relato-o pelos canais abaixo.

## Relato privado de vulnerabilidades no GitHub

Quando o recurso **Private Vulnerability Reporting** estiver habilitado no repositório, use a aba **Security** do GitHub e a opção de relato privado de vulnerabilidade. Na revisão de 30/12/2026, esse recurso estava desabilitado no repositório `isadoraeler/nexamed`; a responsável pelo repositório pode habilitá-lo em **Settings → Security → Private vulnerability reporting**, se disponível para a conta.

Enquanto o relato privado estiver desabilitado, o plano alternativo é:

1. Abrir uma issue pública **sem detalhes técnicos de exploração**, informando apenas que deseja relatar uma vulnerabilidade de maneira privada.
2. Aguardar que a pessoa mantenedora indique um canal privado para receber os detalhes.

Não inclua na issue pública dados pessoais, credenciais, tokens, capturas de tela com segredos ou instruções de exploração.

## O que incluir no relato

Para facilitar a análise, informe:

- componente afetado (backend, front-end, configuração de Docker/CI ou documentação);
- endpoint, tela ou arquivo relacionado, quando aplicável;
- commit, branch ou versão em que o problema foi observado;
- descrição do impacto e das condições necessárias para reproduzir;
- passos mínimos de reprodução, usando dados fictícios;
- evidências sem segredos (trechos de resposta, logs sanitizados ou descrição do comportamento);
- sugestão de correção, se houver.

Não envie senhas, tokens, chaves, credenciais de banco, dados pessoais reais ou informações de produção.

## Expectativas de resposta

O projeto é mantido em caráter acadêmico e de portfólio, sem equipe de segurança dedicada. A expectativa é de uma resposta inicial em até sete dias úteis, mas **isso não é um SLA garantido** e os prazos podem variar conforme disponibilidade da pessoa mantenedora. O relato será analisado, e a correção e a divulgação dependerão da gravidade e do tempo disponível.

## Escopo

Estão no escopo:

- código do backend em `backend/`;
- front-end estático em `frontend/`;
- configurações de Docker, Docker Compose e workflows em `.github/`;
- documentação de segurança e operação do repositório;
- demonstração publicada no GitHub Pages e API pública no Render, dentro dos limites desta política.

Fora de escopo:

- vulnerabilidades exclusivas da infraestrutura de terceiros (Render, GitHub e provedores de rede), que devem ser relatadas aos respectivos provedores;
- engenharia social, phishing ou ataques físicos;
- testes de carga, negação de serviço ou varreduras que interrompam a demonstração;
- exploração que envolva dados reais de terceiros;
- relatos sem informações suficientes para reprodução ou sem relação com o projeto.

## Versões suportadas

Somente a branch `main` atual e a demonstração pública correspondente recebem suporte. Commits antigos, branches de desenvolvimento e forks não têm garantia de correção ou atualização.

## Boas práticas para quem testa

- Prefira um ambiente local ou uma cópia do projeto para reproduzir o problema.
- Use somente dados fictícios e não tente acessar contas ou informações de outras pessoas.
- Respeite o princípio da minimização: colete apenas o necessário para demonstrar a falha.
- Não publique detalhes exploráveis antes de a pessoa mantenedora ter oportunidade de analisar e corrigir o problema.
- Se encontrar dados sensíveis ou segredos expostos, não os copie para issues, mensagens ou arquivos; informe apenas a existência e a localização do problema.

## Documentação relacionada

Consulte [`docs/seguranca.md`](docs/seguranca.md) para o checklist OWASP Top 10:2025, o resumo técnico de LGPD, o modelo de ameaças e as limitações conhecidas do NexaMed.
