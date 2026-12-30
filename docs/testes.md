# Testes e regras de negócio

Este documento relaciona as regras de negócio do NexaMed às classes de teste que as verificam e registra as limitações atuais da suíte. A suíte do backend usa JUnit 5, Mockito, MockMvc e Spring Boot Test.

## Como executar

Backend (Windows):

```powershell
cd backend
.\mvnw.cmd test
```

Backend (Linux/macOS):

```bash
cd backend
./mvnw test
```

O JaCoCo é executado durante `test` e gera o relatório em `backend/target/site/jacoco/index.html` (pasta ignorada pelo Git). Para gerar a partir de um build limpo: `.\mvnw.cmd clean test`.

Testes de front-end (Node.js, executados a partir da pasta `frontend`):

```powershell
cd frontend
node test/api.test.js
node test/cadastro-lgpd.test.js
node test/timezone.test.js
```

Esses scripts de front-end são executados manualmente e não fazem parte do workflow Maven do backend. Resultados atuais: `api.test.js` com 12 verificações aprovadas (configuração local/produção, despertar da API, retry apenas de GET, métodos de escrita sem repetição, 401 e concorrência); `cadastro-lgpd.test.js` com 13 verificações aprovadas; `timezone.test.js` com 33 verificações aprovadas (11 verificações em cada um dos fusos UTC, America/New_York e America/Sao_Paulo), incluindo ano de 4 dígitos, ano incompleto no campo de data, virada de dia/ano e offsets.

Na execução local de 26/12/2026, a suíte do backend teve 346 testes aprovados (0 falhas, 0 erros). Em 30/12/2026, após o tratamento genérico de erros 500 e seus testes, a suíte teve 357 testes aprovados (0 falhas, 0 erros); os checks de CI dos PRs #80, #90, #91 e #92 concluíram com sucesso. Esses resultados automatizados não substituem a validação manual em produção descrita abaixo.

## Tabela de regras de negócio e classes de teste

| Área | Regra ou comportamento coberto | Classes de teste |
|---|---|---|
| Erros padronizados da API | Conflito retorna 409 com a mensagem da exceção; recurso não encontrado retorna 404; regra de negócio retorna 400; falha de autenticação retorna 401 com mensagem genérica sem expor e-mail ou detalhes da exceção; corpo inválido retorna 400 com mensagem genérica sem expor detalhes do parser; parâmetro obrigatório ausente retorna 400 informando o nome do parâmetro. Exceções inesperadas retornam 500 com mensagem genérica sem expor detalhes internos; `AccessDeniedException` mantém 403 e `AuthenticationException` mantém 401; erros 405 e 415 do Spring MVC preservam status e cabeçalhos, com corpo genérico. Também cobre consentimento LGPD inválido com 400 e sem vazar detalhes internos. | `ApiExceptionHandlerTest`, `ApiExceptionHandlerErroInesperadoTest`, `ConsentimentoLgpdInvalidoExceptionTest`, `AuthControllerRateLimitTest` |
| Cadastro de paciente e LGPD | Entidade exige aceite LGPD verdadeiro e registra versão, hash e instante do consentimento. Cadastro usa perfil `PACIENTE`, senha em hash BCrypt, valida versão/hash do termo vigente e recusa consentimento falso, versão/hash ausentes, vazios ou incorretos, e-mail ou CPF duplicado. Usuário é salvo antes do paciente e nada é persistido em erro. O mesmo instante de consentimento é gerado com relógios em fusos diferentes. O aceite gera auditoria `CONSENTIMENTO_LGPD_REGISTRADO` com versão, hash e instante, e a resposta expõe esses dados de comprovação. | `PacienteTest`, `PacienteServiceTest`, `CadastroPacienteRequestTest`, `PacienteResponseTest`, `CadastroPacienteControllerIntegracaoTest` |
| Termo LGPD | `GET /termo-lgpd` devolve versão, título, texto, hash oficial e data de publicação fixa (`2026-12-19`), estável entre chamadas. O histórico append-only permite consultar versão específica (`GET /termo-lgpd/{versao}`), recusar versão desconhecida com 404 e validar a integridade de um consentimento contra a versão/hash aceitos. O fluxo integrado obtém o termo oficial, cadastra paciente com consentimento válido, persiste os dados e a auditoria do consentimento, rejeitando consentimento falso, versão/hash incorretos, ausentes ou vazios. | `TermoLgpdControllerTest`, `CadastroPacienteControllerIntegracaoTest` |
| Persistência do consentimento | Persistência e recuperação de versão, hash e `Instant` após `flush` e `clear`; leitura de paciente legado com versão/hash nulos; round-trip do instante preserva o mesmo momento. | `PacientePersistenciaIntegracaoTest` |
| Validação de cadastro | Limites de tamanho de nome, e-mail e telefone; CPF e consentimento LGPD; senha entre 8 caracteres e 72 bytes UTF-8; versão e hash do termo obrigatórios e não vazios. Validações de login e médico também respeitam os limites de nome/e-mail (máximo 255 caracteres) e senha; e-mails de 256 caracteres retornam HTTP 400 antes de autenticar, limitar tentativas, auditar ou persistir, sem HTTP 500. | `CadastroPacienteRequestTest`, `LoginRequestTest`, `MedicoRequestTest`, `MedicoControllerValidationTest`, `AuthControllerRateLimitTest`, `CadastroPacienteControllerIntegracaoTest` |
| Autenticação, JWT e bloqueio por tentativas | Login válido retorna token; e-mail/senha inválidos retornam 401 genérico; e-mail com 256 caracteres retorna 400 com erro de campo sem consumir reserva do limitador nem gerar auditoria; limite de 5 falhas por combinação IP + e-mail e 20 falhas por IP em 15 minutos, com bloqueio de 15 minutos, `Retry-After` em 429, expiração do bloqueio, limpeza e isolamento de chaves, concorrência de reservas no limitador e comportamento fail-open em falhas do limitador. JWT válido autentica o usuário; token adulterado, expirado ou ausente não autentica; segredo curto é rejeitado. Usuário inexistente gera falha ao carregar credenciais. O filtro JWT não imprime e-mail, perfil nem autoridades em `stdout`. | `AuthControllerRateLimitTest`, `LoginRateLimiterTest`, `LoginRequestTest`, `JwtServiceTest`, `JwtAuthenticationFilterTest`, `UsuarioDetailsServiceTest` |
| Inicialização e CORS | Admin inicial só é criado com variáveis presentes e senha válida (8 caracteres a 72 bytes UTF-8); não duplica admin existente. CORS aceita apenas origens configuradas, recusa origem desconhecida ou mesma origem em outra porta, não usa `*`, não permite credenciais e restringe métodos e cabeçalhos necessários. | `AdminInicialInitializerTest`, `CorsConfigTest` |
| Especialidades | Criação com nome normalizado (espaços removidos); nome único na criação e atualização; atualização de especialidade existente; recusa de especialidade inexistente na atualização; duração entre 5 e 480 minutos na entidade. | `EspecialidadeServiceTest`, `EspecialidadeTest` |
| Médicos | Cadastro com perfil `MEDICO` e senha em hash BCrypt; recusa e-mail ou CRM duplicado e especialidade inexistente; listagem por especialidade inexistente retorna não encontrado. Validação de senha mínima/máxima, nome e e-mail (até 255 caracteres) ocorre antes de chamar o serviço. | `MedicoServiceTest`, `MedicoRequestTest`, `MedicoControllerValidationTest` |
| Horários de atendimento | Início deve ser anterior ao fim; horários do mesmo médico no mesmo dia não podem se sobrepor; intervalos que apenas encostam são permitidos; listagem ordenada por dia da semana e horário; médico inexistente é recusado no cadastro e na listagem. | `HorarioAtendimentoTest`, `HorarioAtendimentoServiceTest` |
| Disponibilidade | Gera horários seguidos com a duração da especialidade, une faixas do mesmo dia, só inclui horários que cabem inteiros no período, remove horários que sobrepõem consultas agendadas, permite encosto entre consulta e horário, retorna vazio em dia sem atendimento, oculta horários que já começaram no dia de hoje (incluindo o que começa exatamente agora) no fuso de São Paulo, recusa data passada e médico inexistente. | `DisponibilidadeServiceTest` |
| Consulta (entidade) | Consulta nasce `AGENDADA`; início deve ser anterior ao fim; cancelar altera o status para `CANCELADA`; concluir altera o status para `CONCLUIDA`. | `ConsultaTest` |
| Agendamento de consultas | Agenda horário livre com duração da especialidade; aceita offset de São Paulo e recusa outros offsets, data/hora sem offset, formato inválido ou data impossível; recusa horário no passado e exatamente no instante atual; recusa conflito com consulta do médico ou do paciente; recusa horário fora do atendimento ou da grade; recusa médico ou paciente inexistente; não persiste em erro. Registra a auditoria `CONSULTA_AGENDADA` dentro da transação do serviço e faz rollback da consulta se a auditoria falhar. Testes de concorrência real com H2 provam que dois agendamentos simultâneos do mesmo médico/horário geram apenas uma consulta e uma auditoria, e que o segundo aguarda o commit do primeiro e recebe 409. | `AgendamentoServiceTest`, `ConsultaControllerIntegracaoTest`, `ConsultaAuditoriaTransacionalIntegracaoTest`, `AgendamentoConcorrenciaIntegracaoTest` |
| Cancelamento e conclusão | Cancelamento permitido com mais de 24 horas e exatamente 24 horas de antecedência; recusado com menos de 24 horas, consulta já cancelada ou concluída, e consulta de outra pessoa/inexistente; conclusão permitida após o início e exatamente no minuto de início, recusada antes do início, em consulta já concluída ou cancelada e em consulta de outro médico. Auditoria `CONSULTA_CANCELADA`/`CONSULTA_CONCLUIDA` na mesma transação, com rollback do status em falha de auditoria. A linha da consulta é bloqueada com lock pessimista; testes de concorrência real com H2 provam uma única transição e uma única auditoria em cancelamentos ou conclusões simultâneos, bloqueando a segunda transação até o commit da primeira. | `ConsultaStatusServiceTest`, `ConsultaAuditoriaTransacionalIntegracaoTest`, `ConsultaTransicaoConcorrenciaIntegracaoTest` |
| Listagem de consultas | Lista consultas do paciente e do médico, filtra por status e devolve datas com offset de São Paulo. | `ConsultaServiceTest` |
| Auditoria | Registra usuário, ação, detalhe e data/hora; aceita detalhe nulo; trunca usuário e detalhe acima de 255 caracteres; lista todos os registros sem filtro e filtra por ação. Limita o total de registros à propriedade `auditoria.max-registros` (padrão 10000), removendo os mais antigos na mesma transação, e valida o limite mínimo positivo na configuração. | `AuditoriaServiceTest`, `AuditoriaRetencaoIntegracaoTest` |
| Resolução de IP e contexto da aplicação | Usa `remoteAddr` como fonte do IP, retorna valor desconhecido quando ausente e aceita requisição nula. O contexto Spring Boot carrega corretamente. | `ClienteIpResolverTest`, `ApiApplicationTests` |

## Testes de segurança de acesso

Os testes de segurança de acesso ficam em `backend/src/test/java/com/nexamed/api/seguranca/` e usam Spring Boot Test, MockMvc com a cadeia real de filtros de segurança (`springSecurity()`), banco H2 em memória e tokens JWT reais gerados por `JwtService`.

- **`SegurancaTestBase`:** classe base abstrata que sobe o contexto Spring Boot, monta o `MockMvc`, cria usuários `PACIENTE`, `MEDICO` e `ADMIN`, gera um token JWT real para cada perfil e fornece o helper `chamar(metodo, caminho, token, corpo)`. Os usuários são removidos no `@AfterEach`; as subclasses podem limpar dados próprios antes dessa remoção.
- **`SegurancaAutenticacaoTest` (24 execuções):** cobre 14 rotas protegidas sem token (HTTP 401), as rotas públicas `GET /termo-lgpd`, `POST /pacientes` e `POST /login`, token válido autenticando em `/me`, token adulterado, token com formato inválido, token expirado, token assinado com outro segredo, token de usuário removido, ausência do prefixo `Bearer` e esquema `Basic` recusado.
- **`SegurancaAutorizacaoTest` (42 execuções):** cobre 17 cenários de acesso negado (HTTP 403) para perfis sem o papel exigido e 25 cenários de acesso permitido: 5 exclusivos de `ADMIN`, 3 de `PACIENTE`, 2 de `MEDICO` e 15 combinações dos três perfis em rotas abertas a qualquer autenticado. As regras verificadas correspondem aos `@PreAuthorize` dos controllers e à configuração de `SecurityConfig`.
- **Eficácia da autorização:** em verificação manual, a remoção temporária de `@PreAuthorize("hasRole('ADMIN')")` do método `criar` de `EspecialidadeController` (`POST /especialidades`) fez `SegurancaAutorizacaoTest` falhar em 2 cenários: `PACIENTE` recebeu 201 e `MEDICO` recebeu 409 em vez de 403 (o 409 decorreu da especialidade criada pelo primeiro cenário mutado, que permaneceu no banco em memória). Restaurado o arquivo original, a classe voltou a passar com 42/42. Essa verificação é manual e não faz parte da suíte automatizada.

Limitações confirmadas:

- Os testes usam MockMvc e H2 em memória; não exercitam servidor HTTP real nem PostgreSQL.
- A matriz cobre autorização por perfil (`PACIENTE`, `MEDICO` e `ADMIN`) nas rotas listadas; não é uma matriz exaustiva de isolamento entre usuários do mesmo perfil, como acesso de um paciente aos dados de outro.
- Não há configuração de execução paralela de testes no projeto; a classe base reutiliza e-mails fixos por execução e a limpeza é sequencial.

## Validação manual em produção (26/12/2026 e 30/12/2026)

As verificações foram executadas contra o site <https://isadoraeler.github.io/nexamed/> e a API <https://nexamed-api.onrender.com>, com dados fictícios e contas de teste existentes, sem registrar senhas ou tokens e sem executar `scripts/preparar-teste.ps1` em produção. Em 26/12/2026 foram cadastrados os dados de demonstração e validados os acessos administrativo e médico; em 30/12/2026 foram feitas verificações públicas e somente leitura, sem nova entrada de senhas. O detalhamento completo está em [`docs/deploy.md`](deploy.md).

| Funcionalidade ou verificação | Procedimento | Resultado observado |
|---|---|---|
| Publicação e CI | Workflow `Publicar front-end (GitHub Pages)` (run `52004702659`) e workflow `CI` na `main` (run `52004702668`) em 26/12/2026; checks do PR #90 em 30/12/2026 | Todos concluídos com `success` |
| Carregamento e assets | `GET` em `/nexamed/`, `/index.html`, `/login.html`, `/cadastro.html`, `/css/style.css`, `/js/config.js` e `/js/api.js` em 30/12/2026 | Todos `200 OK`; `config.js` publicado aponta para a API de produção com `DORME: true` fora de localhost |
| Comunicação front-end ↔ API | Página inicial publicada e botão "Testar conexão" em 26/12/2026 e 30/12/2026 | `API conectada! Termo LGPD, versão 1.0.`; preflight CORS permitido retornou `200 OK` e origem desconhecida retornou `403` em 30/12/2026 |
| API pública e LGPD | `GET /termo-lgpd` com `Origin: https://isadoraeler.github.io` em 30/12/2026 | `200 OK`, versão `1.0`, hash SHA-256 com 64 caracteres, CORS correto, HSTS e `nosniff` |
| Cadastro de paciente | Preenchimento de `cadastro.html` com paciente fictício em 26/12/2026 | Cadastro concluído e redirecionamento para `login.html?cadastro=ok`; o registro permaneceu persistido |
| Login e sessão | Login pelo site com o paciente fictício e consulta a `GET /me` em 26/12/2026; acesso sem sessão em 30/12/2026 | Login redirecionou para `index.html`; `GET /me` retornou `200` com perfil `PACIENTE`; em 30/12/2026 páginas protegidas redirecionaram para `login.html` e `/me` sem token retornou `401` |
| Minhas consultas | Abertura de `consultas.html` autenticado como paciente em 26/12/2026 | Estado vazio exibido: "Você ainda não tem consultas." |
| Dados de demonstração | Cadastro administrativo em 26/12/2026 | Especialidades `Cardiologia` e `Pediatria`, médicos `Dra. Ana Fictícia` e `Dr. Bruno Fictício` e 20 faixas de horário (10 por médico, segunda a sexta, 08:00–12:00 e 14:00–18:00) |
| Login administrativo e painel | Login `ADMIN`, `GET /me` e painel administrativo em 26/12/2026 | Validados; a consulta autenticada a `/auditoria?acao=LOGIN_FALHA` não foi concluída |
| Login médico e agenda | Login dos dois médicos fictícios e carregamento da agenda em 26/12/2026 | Validados para ambos os médicos |
| Agendamento e cancelamento | Abertura de `agendar.html` antes e depois dos dados de demonstração em 26/12/2026 | Antes dos dados, `GET /especialidades` retornou `[]`; depois, o agendamento e o cancelamento não foram concluídos porque as credenciais do paciente fictício não foram armazenadas |
| Rotas protegidas e disponibilidade | `GET /especialidades`, `/medicos`, `/medicos/1/horarios`, `/medicos/{1,2}/horarios-disponiveis`, `/me`, `/consultas` e `/auditoria?acao=LOGIN_FALHA` sem token em 30/12/2026 | Todas retornaram `401 Unauthorized` |
| Logs e painel do Render | Janela `Last 7 days` do serviço `nexamed-api` e painéis do serviço e do banco `nexamed-db` em 30/12/2026 | Sem correspondências para erros, exceções, segredos ou dados pessoais; na verificação inicial, serviço `Live` com deploy `07acdc0` (PR #82) e 6 deploys; após o A10, serviço `Live` com deploy `042324c` (PR #91) e 7 deploys; banco PostgreSQL 18.7 `Available`, 4,96% de 1 GB usado, expiração em 23/01/2027 |
| Despertar após inatividade | Observação durante as validações e cobertura automatizada em `api.test.js` | A API respondeu normalmente durante os testes; não houve espera controlada de spin-down/spin-up no Render, então o ciclo real de hibernação permanece sem validação em produção |
| Console do navegador | Carregamento do site publicado em 30/12/2026 | Único erro: `404` em `/favicon.ico`, recurso estático ausente que não afeta a aplicação |

Pendências e integridade:

- A auditoria autenticada `GET /auditoria?acao=LOGIN_FALHA`, o agendamento/cancelamento com a conta de paciente fictício existente e a persistência após reinício controlado permanecem pendentes; as senhas das contas de teste não estão armazenadas no repositório nem no ambiente do agente.
- Um paciente fictício de validação e os dados de demonstração cadastrados em 26/12/2026 permanecem em produção; não há endpoint ou procedimento de limpeza autorizado. Não foi registrada consulta de teste criada ou cancelada.
- Não foram alterados dados de usuários reais, não houve migração de schema em produção e `scripts/preparar-teste.ps1` não foi executado em produção.
- A validação foi manual/assistida em navegador e via HTTP; não faz parte da suíte automatizada nem do CI.

## Limitações conhecidas

- **Segurança por perfil e respostas 401/403:** a matriz de autenticação e autorização com MockMvc, H2 em memória e tokens reais foi adicionada em `SegurancaAutenticacaoTest` e `SegurancaAutorizacaoTest`, descrita na seção "Testes de segurança de acesso". Permanecem as limitações indicadas nessa seção.
- **Concorrência:** há testes de concorrência real com H2 em memória usando threads, `CountDownLatch` e transações separadas para reservas do limitador de login, agendamentos simultâneos do mesmo horário e transições simultâneas de consulta (cancelar/concluir), incluindo cenários determinísticos que seguram o lock de uma transação e verificam o bloqueio da segunda até o commit. Esses testes não substituem uma validação de concorrência contra PostgreSQL nem contra o Compose.
- **Transações e banco:** os testes de integração usam Spring Boot com banco H2 em memória. Cobrem rollback de consulta e de consentimento quando a auditoria falha, além de bloqueio pessimista e concorrência de transições; não há suíte automatizada contra PostgreSQL (a validação PostgreSQL/Docker é manual, conforme a issue de Docker). Parte dos serviços ainda usa repositórios mockados para regras unitárias.
- **Front-end:** existem scripts de teste em Node com DOM, relógio e `fetch` simulados para o cliente da API (configuração, despertar da API, retry apenas de GET, métodos de escrita, 401 e concorrência), cadastro LGPD e fusos horários (incluindo `validarData`, ano incompleto e virada de dia/ano). As validações de 26/12/2026 e 30/12/2026 em produção foram manuais/assistidas em navegador e via HTTP, conforme a seção acima. Não há testes de interface em navegador real (E2E) automatizados, validação automatizada do workflow do GitHub Pages nem execução desses scripts no workflow Maven/CI do backend nesta etapa.

## Integração contínua (CI)

Os workflows ficam em `.github/workflows/` e executam no GitHub Actions. Os workflows de teste e build usam `permissions: contents: read` (somente leitura do repositório), sem segredos nem publicação de imagens; o workflow de Pages usa permissões específicas para publicar o site estático, descritas abaixo.

### `ci.yml` (`CI`)

- Disparado em `push` para `main` e em `pull_request`.
- Em Pull Requests, o `concurrency` cancela execuções antigas da mesma branch.
- Job `testes` (`Testes (Java 21)`): `ubuntu-latest`, `timeout-minutes: 15`, checkout, Java 21 Temurin com `cache: maven`, `chmod +x mvnw` e `./mvnw -B -ntp test` em `backend`.
- Em falha, envia `backend/target/surefire-reports/` como artefato `relatorios-de-teste`, com retenção de 7 dias.
- Job `imagem-docker`: `ubuntu-latest`, `timeout-minutes: 20`, checkout e `docker build --tag nexamed-api:ci ./backend`, sem publicar a imagem.

### `backend-tests.yml` (`Backend Tests`)

- Disparado em `pull_request` para `main`.
- Job `test`: `ubuntu-latest`, `timeout-minutes: 15`, checkout, Java 21 Temurin com `cache: maven`, `chmod +x mvnw` e `./mvnw -B -ntp test` em `backend`.
- Em falha, envia `backend/target/surefire-reports/*` como artefato `surefire-reports`, com retenção de 7 dias.

### `pages.yml` (`Publicar front-end (GitHub Pages)`)

- Disparado em `push` na `main` que altere `frontend/**` ou o próprio workflow e em `workflow_dispatch`.
- Job `publicar`: `permissions` com `contents: read`, `pages: write` e `id-token: write`, ambiente `github-pages`, `timeout-minutes: 10` e `concurrency` do grupo `pages` com `cancel-in-progress: false`.
- Faz checkout, configura o Pages, envia a pasta `frontend` como artefato e publica com `actions/deploy-pages@v4` na URL do ambiente.
- Não executa testes; é o workflow de publicação usado após o merge do PR #80 (run `52004702659`, concluído com sucesso em 26/12/2026).

### Limitações do CI

- Os workflows de CI não executam os scripts de teste Node.js do front-end; o workflow de Pages apenas publica o site.
- O job Docker apenas constrói a imagem; não sobe containers, não executa o Compose nem testa contra PostgreSQL real.
- A suíte de testes continua usando H2 em memória; a validação PostgreSQL/Docker é manual.
- O cache Maven reduz o tempo de download, mas não substitui a execução completa da suíte.
