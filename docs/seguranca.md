# Segurança do NexaMed

## 1. Introdução e escopo

O NexaMed é um projeto acadêmico e de portfólio de agendamento de consultas médicas. Os dados usados na demonstração são fictícios e o sistema não deve ser utilizado para armazenar dados pessoais reais de pacientes.

Este documento descreve as medidas de segurança implementadas no repositório, as evidências encontradas no código e nos testes e as lacunas identificadas. Ele **não substitui uma auditoria de segurança independente nem uma revisão jurídica**. Também não afirma que o sistema seja totalmente seguro.

As referências utilizadas são:

- [OWASP Top 10:2025 — Introduction](https://owasp.org/Top10/2025/0x00_2025-Introduction/)
- Lei Geral de Proteção de Dados Pessoais (Lei nº 13.709/2018), tratada aqui apenas como resumo técnico.

O OWASP Top 10 é um documento de conscientização sobre os riscos mais críticos de segurança em aplicações web, e não um checklist completo de segurança. As classificações usadas neste documento são: **mitigado**, **parcial**, **não implementado** e **não verificado**.

A revisão foi iniciada sobre a branch `main` no commit `1807f75` em 30/12/2026 e registrada após os merges das PRs #89 (`74ccb8a`) e #90 (`e8bf1f7`), sendo complementada após as PRs #91 (`042324c`, tratamento A10) e #92 (`73fdc0e`, registro do deploy), sem executar operações de escrita em produção.

## 2. Visão geral de segurança

O NexaMed é uma API REST Spring Boot com front-end estático em HTML, CSS e JavaScript puro. Os principais controles observados são:

- Autenticação stateless com token JWT assinado e expiração configurada para 60 minutos.
- Senhas armazenadas com hash BCrypt.
- Autorização por perfis `PACIENTE`, `MEDICO` e `ADMIN`, com regras de rota e `@PreAuthorize`.
- Consultas filtradas pelo usuário autenticado; operações sobre consultas de terceiros retornam 404.
- CORS com lista fechada de origens, sem credenciais e com métodos/cabeçalhos restritos.
- Validação de entrada com Bean Validation e tratamento padronizado de erros de domínio.
- Registro de auditoria para login, consentimento LGPD e ciclo das consultas.
- Termo LGPD versionado com hash SHA-256 e registro do consentimento.
- CI com testes do backend e construção da imagem Docker; publicação do front-end pelo GitHub Pages.
- Secret scanning e push protection habilitados no GitHub na data da revisão.

As limitações e os pontos ainda não verificados estão detalhados nas seções 3, 5 e 6. Em 30/12/2026 foram feitas verificações públicas e somente leitura da produção, dos logs, do painel do Render e do GitHub. A validação autenticada de produção com nova entrada de senhas, a auditoria autenticada (`GET /auditoria?acao=LOGIN_FALHA`), o agendamento/cancelamento e a persistência após reinício controlado permanecem sem repetição nesta data por indisponibilidade das credenciais de teste no ambiente; o histórico de 26/12/2026 está registrado em `docs/deploy.md`.

Para relatar uma vulnerabilidade, consulte [`SECURITY.md`](../SECURITY.md).

## 3. Checklist OWASP Top 10:2025

| Categoria | Classificação | Resumo |
|---|---|---|
| A01 Broken Access Control | Mitigado | Perfis, `@PreAuthorize` e filtros por usuário autenticado; faltam testes HTTP exaustivos de isolamento entre usuários do mesmo perfil |
| A02 Security Misconfiguration | Parcial | Variáveis de ambiente, CORS restrito, Docker sem root e `open-in-view=false`; sem CSP, `ddl-auto=update`, origens locais no CORS de produção e opções do GitHub desabilitadas |
| A03 Software Supply Chain Failures | Parcial | Dependabot, CI, Maven Wrapper e permissões de workflow; Actions e imagens sem pinagem por digest/SHA, sem CodeQL/SBOM e Dependabot security updates desabilitado |
| A04 Cryptographic Failures | Parcial | BCrypt, JWT assinado, HTTPS nos provedores e CPF mascarado nas respostas; CPF em claro no banco, criptografia em repouso não verificada e sem rotação de chave JWT |
| A05 Injection | Mitigado | Spring Data JPA com parâmetros nomeados, Bean Validation e uso de `textContent`/DOM no front-end; sem CSP e sem testes automatizados de XSS |
| A06 Insecure Design | Parcial | Regras de negócio nos serviços, locks pessimistas, transações e consentimento LGPD; sem verificação de e-mail, CAPTCHA, MFA, direitos automatizados ou retenção de pacientes/consultas |
| A07 Authentication Failures | Parcial | BCrypt, mensagem genérica, JWT com expiração e limitador de tentativas; sem MFA, recuperação/troca de senha, revogação de token e limitador em memória/fail-open |
| A08 Software or Data Integrity Failures | Parcial | Assinatura JWT, releitura do usuário no banco, CI e hash do termo LGPD; sem assinatura de artefatos/imagens, SBOM ou proteção criptográfica da auditoria |
| A09 Security Logging and Alerting Failures | Parcial | Auditoria de eventos de negócio e login, restrita a `ADMIN` e limitada a 10.000 registros; sem alertas/monitoramento e sem auditoria de ações administrativas |
| A10 Mishandling of Exceptional Conditions | Parcial | Tratamento de 400, 401, 403, 404, 405, 409, 415, 429 e 500 genérico, logs de erro e rollback transacional; sem correlação/alertas de erros 500 e limitador fail-open |

### A01 — Broken Access Control

**Classificação:** mitigado.

**O que o sistema faz**

- Mantém uma cadeia Spring Security stateless com JWT e habilita segurança por método com `@EnableMethodSecurity`.
- Define como públicas apenas `POST /pacientes`, `POST /login`, `GET /termo-lgpd` e `GET /termo-lgpd/*`; as demais rotas exigem autenticação.
- Restringe criação/atualização de especialidades, cadastro de médicos, cadastro de horários e leitura da auditoria a `ADMIN`.
- Restringe agendamento e cancelamento a `PACIENTE`, conclusão a `MEDICO` e listagem de consultas a `PACIENTE` ou `MEDICO`.
- Obtém o paciente ou médico a partir do e-mail do usuário autenticado, sem aceitar o identificador do usuário no corpo da requisição.
- Cancela e conclui consultas somente quando o registro pertence ao paciente ou ao médico autenticado; caso contrário, responde 404.
- Não expõe CPF nas respostas de consultas e mascara o CPF na resposta de cadastro de paciente.

**Evidências**

- `backend/src/main/java/com/nexamed/api/config/SecurityConfig.java` — regras de rotas, `@EnableMethodSecurity`, sessão `STATELESS` e entry point 401.
- `backend/src/main/java/com/nexamed/api/consulta/ConsultaController.java` — `@PreAuthorize` por operação.
- `backend/src/main/java/com/nexamed/api/especialidade/EspecialidadeController.java`, `medico/MedicoController.java`, `horario/HorarioAtendimentoController.java` e `auditoria/AuditoriaController.java` — `@PreAuthorize("hasRole('ADMIN')")` nas operações administrativas.
- `backend/src/main/java/com/nexamed/api/consulta/AgendamentoService.java` — paciente obtido pelo e-mail autenticado.
- `backend/src/main/java/com/nexamed/api/consulta/ConsultaStatusService.java` e `ConsultaRepository.java` — consultas de cancelamento e conclusão filtradas por paciente/médico autenticado, com retorno de `NaoEncontradoException`.
- `backend/src/main/java/com/nexamed/api/consulta/ConsultaService.java` — listagem filtrada por e-mail do paciente ou do médico.
- `backend/src/main/java/com/nexamed/api/paciente/PacienteResponse.java` — CPF mascarado no formato `***.xxx.xxx-**`.
- `backend/src/test/java/com/nexamed/api/seguranca/SegurancaAutenticacaoTest.java` — rotas protegidas sem token, rotas públicas, token válido, adulterado, expirado, assinado com outro segredo, token de usuário removido e esquema inválido.
- `backend/src/test/java/com/nexamed/api/seguranca/SegurancaAutorizacaoTest.java` — cenários de 403 por perfil e cenários permitidos para `ADMIN`, `PACIENTE` e `MEDICO`.
- `backend/src/test/java/com/nexamed/api/consulta/ConsultaStatusServiceTest.java` — testes unitários de cancelamento de consulta de outra pessoa e conclusão de consulta de outro médico, ambos retornando recurso não encontrado.
- `docs/testes.md` — matriz de autenticação/autorização e limitações declaradas.

**Lacunas**

- Os testes de autorização cobrem a matriz por perfil, mas não há teste HTTP de integração com dois pacientes reais ou dois médicos reais tentando acessar dados um do outro. A verificação de propriedade é feita por consultas com o e-mail autenticado e por testes unitários com repositório mockado.
- Não há isolamento adicional no banco (como row-level security); a proteção depende da camada de aplicação.
- A validação autenticada das rotas administrativas não foi repetida em 30/12/2026 porque as senhas das contas de teste não estavam disponíveis no ambiente; login administrativo, `/me` e painel administrativo foram validados em 26/12/2026 conforme `docs/deploy.md`, enquanto a auditoria autenticada permanece pendente na issue #20.

### A02 — Security Misconfiguration

**Classificação:** parcial.

**O que o sistema faz**

- Lê segredos e configurações de ambiente: `JWT_SECRET`, `DB_URL`, `DB_USUARIO`, `DB_SENHA`, `ADMIN_EMAIL`, `ADMIN_SENHA` e `APP_CORS_ORIGENS`.
- Rejeita a inicialização do `JwtService` quando o segredo tem menos de 32 bytes.
- Mantém no repositório apenas `.env.example` com valores vazios/placeholders; `.env` está no `.gitignore` e o `.dockerignore` do backend exclui arquivos de ambiente.
- Configura CORS com lista fechada de origens, sem `*`, sem credenciais, com métodos `GET`, `POST`, `PUT`, `PATCH`, `OPTIONS` e cabeçalhos `Authorization` e `Content-Type`.
- Desativa CSRF em uma API stateless autenticada por token no cabeçalho `Authorization`.
- Executa o container da API com o usuário sem privilégios `nexamed`.
- Desativa `spring.jpa.open-in-view` e, no perfil PostgreSQL, também desativa `spring.jpa.show-sql`.
- No Docker Compose, o PostgreSQL não publica porta para o host; a API escuta apenas em `127.0.0.1:8080`.

**Evidências**

- `backend/src/main/resources/application.properties` — `jwt.secret=${JWT_SECRET}`, expiração, CORS local padrão, rate limit e `open-in-view=false`.
- `backend/src/main/resources/application-postgres.properties` — datasource por variáveis de ambiente, `show-sql=false` e `ddl-auto=update`.
- `backend/src/main/java/com/nexamed/api/seguranca/JwtService.java` e `backend/src/test/java/com/nexamed/api/seguranca/JwtServiceTest.java` — validação de segredo curto.
- `backend/src/main/java/com/nexamed/api/config/CorsConfig.java` e `backend/src/test/java/com/nexamed/api/config/CorsConfigTest.java` — origens, métodos, cabeçalhos e ausência de credenciais.
- `backend/Dockerfile` — criação e troca para `USER nexamed`.
- `docker-compose.yml` — banco sem porta publicada e API restrita a loopback.
- `backend/.dockerignore` e `.gitignore` — exclusão de `.env`/arquivos locais.
- `.env.example` — apenas placeholders e nomes de variáveis.
- `.github/workflows/ci.yml`, `.github/workflows/backend-tests.yml` e `.github/workflows/pages.yml` — permissões explícitas.
- `docs/deploy.md` — configuração declarada do Render, incluindo PostgreSQL gerenciado, acesso externo bloqueado e variáveis cadastradas no dashboard.

**Lacunas**

- O front-end está no GitHub Pages, que não permite configurar cabeçalhos HTTP de resposta próprios; não há `Content-Security-Policy` em meta tag nem outros cabeçalhos de segurança nas páginas revisadas.
- O perfil de produção usa `spring.jpa.hibernate.ddl-auto=update`; não há migrações versionadas (Flyway/Liquibase).
- O perfil padrão de desenvolvimento mantém `spring.jpa.show-sql=true`.
- A lista padrão de origens inclui `localhost`/`127.0.0.1`; a documentação de deploy registra que a produção mantém essas origens locais junto com o domínio do GitHub Pages. Isso amplia a lista de origens permitidas em produção.
- Na verificação read-only da API do GitHub em 30/12/2026, `dependabot_security_updates`, `secret_scanning_non_provider_patterns` e `secret_scanning_validity_checks` estavam desabilitados.
- Em 30/12/2026 o painel do Render foi consultado somente em leitura: após o merge da PR #91 (A10), o serviço `nexamed-api` estava `Live` com o deploy do commit `042324c` e 7 deploys registrados (antes desse merge, a verificação inicial registrou o último deploy bem-sucedido `07acdc0`, PR #82, com 6 deploys); o banco `nexamed-db` estava `Available`, PostgreSQL 18.7, com 4,96% de 1 GB usado e expiração exibida em 23/01/2027. Os valores das variáveis de ambiente não foram abertos nesta verificação.
- Pode haver configuração duplicada de `spring.jpa.open-in-view=false` em `application.properties`; não altera o comportamento efetivo, mas é um ponto de manutenção.

### A03 — Software Supply Chain Failures

**Classificação:** parcial.

**O que o sistema faz**

- Configura Dependabot semanalmente para Maven (`/backend`), Docker (`/`) e GitHub Actions (`/`).
- Executa CI em pull requests e pushes na `main`, com testes Maven e construção da imagem Docker sem publicação.
- Mantém Maven Wrapper no repositório (`mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties`).
- Usa permissões explícitas nos workflows: `contents: read` nos workflows de testes/build; no Pages, `contents: read`, `pages: write` e `id-token: write` no job de publicação.
- Possui `secret_scanning` e `secret_scanning_push_protection` habilitados no repositório público, segundo a API do GitHub em 30/12/2026.

**Evidências**

- `.github/dependabot.yml` — três ecossistemas com intervalo semanal.
- `.github/workflows/ci.yml` — testes em Java 21 e build `docker build` sem push.
- `.github/workflows/backend-tests.yml` — testes em pull requests para `main`.
- `.github/workflows/pages.yml` — publicação do front-end por GitHub Actions Pages.
- `backend/mvnw`, `backend/mvnw.cmd` e `backend/.mvn/wrapper/maven-wrapper.properties` — Maven Wrapper 3.3.4 com Maven 3.10.3.
- `backend/Dockerfile` — build e runtime com `eclipse-temurin`.
- Consulta read-only à API do GitHub em 30/12/2026: `secret_scanning=enabled`, `secret_scanning_push_protection=enabled`.

**Lacunas**

- As Actions são referenciadas por tags de versão maior (`@v7`, `@v6`, `@v5`, `@v4`), que podem ser movidas; não há pinagem por SHA de commit.
- As imagens base (`eclipse-temurin:21-jdk`, `eclipse-temurin:21-jre` e `postgres:16-alpine`) não são fixadas por digest.
- O `maven-wrapper.properties` não informa checksum SHA-256 da distribuição Maven baixada.
- Não há workflow de CodeQL/SAST, geração de SBOM, verificação de vulnerabilidades de dependências em CI, assinatura de imagens ou atestação de proveniência.
- `dependabot_security_updates` estava desabilitado na verificação de 30/12/2026; as atualizações de versão dependem dos PRs semanais do Dependabot e de revisão/merge humano.
- O histórico Git foi revisado em 30/12/2026 sem encontrar segredo real; a comparação exata com os valores secretos reais de produção não foi possível porque eles não estavam disponíveis no ambiente (ver seção específica).

### A04 — Cryptographic Failures

**Classificação:** parcial.

**O que o sistema faz**

- Armazena senhas somente como hash BCrypt, usando `BCryptPasswordEncoder`, no cadastro de pacientes, médicos e administrador inicial.
- Assina tokens JWT com chave HMAC derivada de `JWT_SECRET`, exigindo pelo menos 32 bytes; o token contém e-mail (`sub`), perfil e expiração, sem senha.
- Valida assinatura, formato e expiração do JWT; o filtro recarrega o usuário no banco a cada requisição e não confia apenas no perfil declarado no token.
- Expõe a API e o front-end por HTTPS nos provedores (Render e GitHub Pages), conforme a configuração documentada e as verificações públicas registradas em `docs/deploy.md`.
- Mascara o CPF nas respostas da API de cadastro de paciente; o CPF não aparece nas respostas de consultas e o e-mail do médico não é exposto na listagem resumida.
- Guarda o token no `sessionStorage` do navegador, não no `localStorage`.
- Calcula hash SHA-256 do texto normalizado do termo LGPD para validar a versão/hash aceitos.

**Evidências**

- `backend/src/main/java/com/nexamed/api/config/SecurityConfig.java` — `BCryptPasswordEncoder`.
- `backend/src/main/java/com/nexamed/api/paciente/PacienteService.java`, `medico/MedicoService.java` e `config/AdminInicialInitializer.java` — uso de `passwordEncoder.encode(...)`.
- `backend/src/main/java/com/nexamed/api/seguranca/JwtService.java` — assinatura, expiração, validação de tamanho mínimo do segredo e verificação da assinatura Base64URL.
- `backend/src/main/java/com/nexamed/api/seguranca/JwtAuthenticationFilter.java` — extração do e-mail e recarga do usuário.
- `backend/src/main/java/com/nexamed/api/paciente/PacienteResponse.java` e `Paciente.java` — mascaramento na resposta e armazenamento do CPF na entidade.
- `backend/src/main/java/com/nexamed/api/lgpd/TermoLgpdService.java` — SHA-256 do texto do termo.
- `frontend/js/sessao.js` — token em `sessionStorage`.
- `backend/src/test/java/com/nexamed/api/seguranca/JwtServiceTest.java`, `JwtAuthenticationFilterTest.java` e `SegurancaAutenticacaoTest.java` — token adulterado, expirado, assinado com outro segredo e segredo curto.
- `docs/deploy.md` — HTTPS/HSTS observados no Render e uso de HTTPS no GitHub Pages.

**Lacunas**

- O CPF é armazenado em texto claro no banco (`paciente.cpf`); não há criptografia ou tokenização em nível de aplicação. O mascaramento existe apenas nas respostas da API.
- A criptografia em repouso do PostgreSQL gerenciado e dos backups não foi verificada nesta etapa.
- A conexão JDBC de `application-postgres.properties` não define explicitamente `sslmode`; no Render, a documentação informa que a API usa a rede interna do provedor, mas isso não foi auditado no painel nesta etapa.
- Não há rotação de chave JWT, suporte a `kid` ou revogação de tokens antes da expiração.
- O token fica acessível ao JavaScript da própria origem via `sessionStorage`; sem CSP, uma eventual XSS teria impacto maior.
- O ambiente local usa `http://localhost:8080`; isso é esperado para desenvolvimento, mas não deve ser confundido com o ambiente publicado, que usa HTTPS.
- Não há política de complexidade de senha além do mínimo de 8 caracteres e do máximo de 72 bytes exigido pelo BCrypt.

### A05 — Injection

**Classificação:** mitigado.

**O que o sistema faz**

- Usa Spring Data JPA para acesso ao banco, com consultas JPQL e parâmetros nomeados (`@Param`), sem `nativeQuery`, `JdbcTemplate` ou concatenação de SQL.
- Valida os corpos de entrada com Bean Validation (`@Valid`, `@NotBlank`, `@Email`, `@Size`, `@Pattern`, `@NotNull`, `@Past`, `@SenhaBcrypt`) antes de executar as regras de negócio.
- Converte JSON malformado em resposta 400 genérica, sem detalhes do parser, por meio de `ApiExceptionHandler`.
- No front-end, usa `textContent` e APIs de DOM para inserir dados recebidos da API; não foram encontrados usos de `innerHTML`, `outerHTML`, `insertAdjacentHTML`, `eval`, `document.write` ou `new Function`.
- O termo LGPD é carregado da API e exibido em elementos de texto; o hash e a versão são validados antes do envio do cadastro.

**Evidências**

- `backend/src/main/java/com/nexamed/api/consulta/ConsultaRepository.java`, `paciente/PacienteRepository.java`, `medico/MedicoRepository.java` e `auditoria/LogAuditoriaRepository.java` — consultas JPQL com parâmetros vinculados.
- Busca no código principal por `nativeQuery`, `JdbcTemplate`, `createNativeQuery` e `createQuery(` — nenhum resultado.
- Controllers com `@Valid` e DTOs de requisição com anotações de validação.
- `backend/src/main/java/com/nexamed/api/erro/ApiExceptionHandler.java` — tratamento de validação, corpo inválido e parâmetros.
- `backend/src/test/java/com/nexamed/api/erro/ApiExceptionHandlerTest.java`, `paciente/CadastroPacienteRequestTest.java`, `medico/MedicoRequestTest.java`, `auth/LoginRequestTest.java` e `medico/MedicoControllerValidationTest.java`.
- Busca no front-end por `innerHTML`, `outerHTML`, `insertAdjacentHTML`, `eval(`, `document.write` e `new Function` — nenhum resultado.
- `frontend/js/formulario.js`, `cadastro.js`, `login.js`, `admin.js`, `agenda.js` e demais scripts usam `textContent` para mensagens e dados.

**Lacunas**

- Não há `Content-Security-Policy` no front-end publicado (ver A02), o que reduz a defesa em profundidade contra XSS caso surja uma falha de injeção no futuro.
- Não há testes automatizados de XSS nem testes E2E em navegador real; a validação do front-end é manual/assistida e há scripts Node com DOM simulado.
- A validação de CPF verifica apenas o formato de 11 dígitos (`@Pattern`), não os dígitos verificadores.
- Não há análise estática de segurança (SAST) automatizada no CI para detectar novas injeções ou padrões inseguros.

### A06 — Insecure Design

**Classificação:** parcial.

**O que o sistema faz**

- Concentra as regras de negócio nos serviços, e não nos controllers.
- Exige data/hora futura e offset compatível com `America/Sao_Paulo` no agendamento.
- Gera horários a partir da duração da especialidade, das faixas de atendimento e das consultas já agendadas.
- Impede conflito de horário para o mesmo médico e para o mesmo paciente, usando transações e bloqueios pessimistas em paciente e médico em ordem fixa.
- Permite cancelamento somente com pelo menos 24 horas de antecedência e conclusão somente depois do início, apenas para consultas `AGENDADA` e pelo paciente/médico proprietário.
- Registra auditoria na mesma transação do agendamento, cancelamento ou conclusão; os testes verificam rollback quando a auditoria falha.
- Exige consentimento LGPD no cadastro de paciente, com versão e hash do termo vigente, e persiste versão, hash e instante do consentimento.
- Minimiza dados nas respostas: não devolve CPF em consultas, mascara CPF no cadastro e não expõe e-mail do médico na listagem resumida.
- Cria o administrador inicial somente quando `ADMIN_EMAIL` e `ADMIN_SENHA` estão definidos, com senha entre 8 caracteres e 72 bytes UTF-8, e somente se o e-mail ainda não existir.
- Não expõe endpoints de exclusão de pacientes, médicos ou consultas.

**Evidências**

- `backend/src/main/java/com/nexamed/api/consulta/AgendamentoService.java`, `DisponibilidadeService.java`, `ConsultaStatusService.java`, `ConsultaService.java` e `ConsultaRepository.java`.
- `backend/src/main/java/com/nexamed/api/paciente/PacienteService.java`, `Paciente.java` e `lgpd/TermoLgpdService.java`.
- `backend/src/main/java/com/nexamed/api/config/AdminInicialInitializer.java`.
- `backend/src/test/java/com/nexamed/api/consulta/AgendamentoServiceTest.java`, `DisponibilidadeServiceTest.java`, `ConsultaStatusServiceTest.java` e `ConsultaServiceTest.java`.
- `backend/src/test/java/com/nexamed/api/consulta/AgendamentoConcorrenciaIntegracaoTest.java` e `ConsultaTransicaoConcorrenciaIntegracaoTest.java` — testes de concorrência real com H2, threads, transações separadas e bloqueio pessimista.
- `backend/src/test/java/com/nexamed/api/consulta/ConsultaAuditoriaTransacionalIntegracaoTest.java` e `paciente/PacienteConsentimentoAuditoriaIntegracaoTest.java` — rollback quando a auditoria falha.
- `backend/src/test/java/com/nexamed/api/auth/LoginRateLimiterTest.java` e `AuthControllerRateLimitTest.java` — concorrência de reservas do limitador de login.
- `backend/src/test/java/com/nexamed/api/config/AdminInicialInitializerTest.java` — criação, não duplicação, senha curta e limite de 72 bytes.
- `docs/testes.md` — regras cobertas e limitações.

**Lacunas**

- Não há verificação de e-mail, CAPTCHA, MFA ou confirmação de conta.
- O cadastro público de pacientes não tem limitador de tentativas; o limitador existe apenas para login.
- Não há fluxo de retirada de consentimento, portabilidade, correção ou eliminação automatizada de dados.
- Os testes de concorrência usam H2 em memória; não há validação automatizada equivalente contra PostgreSQL real ou Docker Compose.
- O paciente não tem endpoint para atualizar os próprios dados cadastrais.
- Não há política ou mecanismo automático de retenção para pacientes, médicos e consultas (apenas limite de registros de auditoria).
- A validação de CPF é apenas de formato, não de dígito verificador.

### A07 — Authentication Failures

**Classificação:** parcial.

**O que o sistema faz**

- Autentica pelo `AuthenticationManager` do Spring Security com `UsuarioDetailsService` e senhas BCrypt.
- Retorna 401 com mensagem genérica `Credenciais inválidas`, sem expor e-mail ou detalhes internos.
- Emite JWT assinado com expiração de 60 minutos, contendo e-mail e perfil; o filtro valida o token e recarrega o usuário no banco a cada requisição.
- Limita tentativas de login em memória: 5 falhas por combinação IP + e-mail e 20 falhas por IP em janela de 15 minutos, com bloqueio de 15 minutos e resposta 429 com `Retry-After` quando há bloqueio definitivo.
- Faz reserva atômica de tentativas para evitar que requisições concorrentes ultrapassem o limite.
- Registra tentativas de login bem-sucedidas e falhas de autenticação na auditoria; tentativas bloqueadas com 429 e erros de validação 400 não são auditadas.
- Define senha do administrador inicial entre 8 caracteres e 72 bytes UTF-8 e só cria o usuário se ainda não existir.

**Evidências**

- `backend/src/main/java/com/nexamed/api/config/SecurityConfig.java` — cadeia stateless e encoder BCrypt.
- `backend/src/main/java/com/nexamed/api/auth/AuthController.java` — autenticação, reserva de tentativa, auditoria e emissão de token.
- `backend/src/main/java/com/nexamed/api/auth/LoginRateLimiter.java` — limites, janela, bloqueio, reservas e limpeza.
- `backend/src/main/java/com/nexamed/api/seguranca/ClienteIpResolver.java` — uso de `getRemoteAddr()`.
- `backend/src/main/java/com/nexamed/api/config/AdminInicialInitializer.java` — criação do admin inicial.
- `backend/src/main/java/com/nexamed/api/erro/ApiExceptionHandler.java` — resposta 401 genérica e 429 com `Retry-After`.
- `backend/src/test/java/com/nexamed/api/auth/AuthControllerRateLimitTest.java` e `LoginRateLimiterTest.java` — limites, bloqueio, expiração, concorrência e fail-open.
- `backend/src/test/java/com/nexamed/api/seguranca/JwtServiceTest.java`, `JwtAuthenticationFilterTest.java` e `SegurancaAutenticacaoTest.java`.

**Lacunas**

- Não há MFA, recuperação de senha, troca de senha, verificação de e-mail ou bloqueio permanente de conta.
- Não há endpoint de logout/revogação de token nem lista de revogação; o token permanece válido até expirar, exceto se o usuário for removido do banco (o filtro recarrega o usuário).
- O limitador é mantido em memória por instância: reinícios zeram o estado e não há compartilhamento entre múltiplas instâncias.
- Em falha do limitador, `AuthController` adota comportamento fail-open, registra aviso com exceção e segue com a autenticação sem limitação.
- O IP é obtido somente de `getRemoteAddr()`, sem confiar em cabeçalhos de proxy; o comportamento do valor recebido atrás do proxy do Render não foi validado em produção nesta etapa.
- Não há política de complexidade de senha nem verificação contra listas de senhas vazadas.
- A senha do administrador inicial não é atualizada por `ADMIN_SENHA` se o e-mail já existir, e não há fluxo de recuperação administrativa no código.

### A08 — Software or Data Integrity Failures

**Classificação:** parcial.

**O que o sistema faz**

- Valida a assinatura e a expiração do JWT com a chave secreta configurada.
- Recarrega o usuário e suas autoridades no banco a cada requisição autenticada, em vez de confiar apenas nas claims do token.
- Executa testes automatizados e build Docker no CI para pull requests e pushes na `main`.
- Registra a versão `1.0` do termo LGPD, com data de publicação fixa em `2026-12-19` e hash SHA-256 do texto normalizado.
- Mantém um histórico append-only em memória para consultar versões anteriores do termo e validar a integridade de um consentimento contra versão/hash.
- Persiste no paciente a versão, o hash e o instante do consentimento, com campos marcados como não atualizáveis no mapeamento JPA.
- O workflow do GitHub Pages publica somente o conteúdo da pasta `frontend` após alterações nessa pasta ou no próprio workflow.

**Evidências**

- `backend/src/main/java/com/nexamed/api/seguranca/JwtService.java` — validação de assinatura e expiração.
- `backend/src/main/java/com/nexamed/api/seguranca/JwtAuthenticationFilter.java` e `UsuarioDetailsService.java` — recarga do usuário no banco.
- `backend/src/main/java/com/nexamed/api/lgpd/TermoLgpdService.java`, `TermoLgpdController.java` e `TermoLgpdResponse.java` — versão, data, hash e histórico.
- `backend/src/main/java/com/nexamed/api/paciente/Paciente.java` e `PacienteService.java` — persistência e validação do consentimento.
- `backend/src/test/java/com/nexamed/api/lgpd/TermoLgpdControllerTest.java`.
- `backend/src/test/java/com/nexamed/api/paciente/PacientePersistenciaIntegracaoTest.java` e `CadastroPacienteControllerIntegracaoTest.java`.
- `.github/workflows/ci.yml` e `.github/workflows/pages.yml`.
- `backend/.mvn/wrapper/maven-wrapper.properties` — versão do wrapper e URL da distribuição Maven.

**Lacunas**

- Não há assinatura de imagens Docker, atestação de proveniência, SBOM ou verificação de integridade de artefatos no CI.
- As Actions e imagens Docker não são fixadas por commit SHA/digest (ver A03).
- O histórico do termo LGPD é uma lista fixa no código; o hash SHA-256 protege contra alteração acidental do texto, mas não contra alguém com acesso ao código e ao deploy.
- Não há assinatura digital nem cadeia de hash nos registros de auditoria; eles podem ser alterados ou removidos por quem tem acesso ao banco/aplicação.
- O termo atual está na versão `1.0`; não há fluxo de publicação/reconsentimento para novas versões além da lista em código.
- O CI não executa os testes Node.js do front-end nem valida o conteúdo publicado no GitHub Pages.
- Em 30/12/2026 o painel do Render exibia o serviço `Live` com o deploy do commit `042324c` (PR #91, A10) e 7 deploys no total, após a verificação inicial ter registrado o último deploy bem-sucedido `07acdc0` (PR #82) com 6 deploys; o merge posterior da PR #92 (`73fdc0e`, apenas documentação) não gerou novo deploy até a verificação final.

### A09 — Security Logging and Alerting Failures

**Classificação:** parcial.

**O que o sistema faz**

- Registra em `logs_auditoria` os eventos `LOGIN_SUCESSO`, `LOGIN_FALHA`, `CONSULTA_AGENDADA`, `CONSULTA_CANCELADA`, `CONSULTA_CONCLUIDA` e `CONSENTIMENTO_LGPD_REGISTRADO`.
- Armazena usuário (e-mail), ação, detalhe e data/hora; trunca usuário e detalhe em 255 caracteres.
- Não registra senha, token ou CPF nos eventos de auditoria; os detalhes incluem ID da consulta ou versão/hash/instante do termo.
- Registra a auditoria de agendamento, cancelamento, conclusão e consentimento na mesma transação de negócio, com rollback se a gravação falhar.
- Limita o total de registros a `auditoria.max-registros` (padrão 10.000), removendo os mais antigos na mesma transação.
- Expõe `GET /auditoria` somente para `ADMIN`, retornando no máximo 100 registros mais recentes e permitindo filtro por ação.
- As chamadas de log revisadas no código não interpolam senha, token, CPF ou e-mail de login; o inicializador de admin registra apenas mensagens de status sem os valores.

**Evidências**

- `backend/src/main/java/com/nexamed/api/auditoria/AuditoriaService.java`, `AuditoriaController.java`, `LogAuditoria.java`, `LogAuditoriaRepository.java`, `LogAuditoriaResponse.java` e `AcaoAuditoria.java`.
- `backend/src/main/java/com/nexamed/api/auth/AuthController.java`, `consulta/AgendamentoService.java`, `consulta/ConsultaStatusService.java` e `paciente/PacienteService.java` — chamadas de auditoria.
- `backend/src/test/java/com/nexamed/api/auditoria/AuditoriaServiceTest.java` e `AuditoriaRetencaoIntegracaoTest.java`.
- `backend/src/test/java/com/nexamed/api/consulta/ConsultaAuditoriaTransacionalIntegracaoTest.java` e `paciente/PacienteConsentimentoAuditoriaIntegracaoTest.java`.
- `backend/src/main/resources/application.properties` — `auditoria.max-registros=10000`.
- Busca por `log.info`, `log.warn`, `log.error` e `log.debug` no backend — apenas mensagens de status e avisos do inicializador e do limitador de login.

**Lacunas**

- Não há monitoramento, métricas, alertas ou integração com SIEM; não foi encontrada configuração de Actuator/Prometheus/alertas no projeto.
- Ações administrativas não são auditadas: não há eventos para criar/atualizar especialidade, cadastrar médico ou cadastrar horário.
- Tentativas de login recusadas pelo limitador (429) não geram evento de auditoria.
- O limite de 10.000 registros remove os mais antigos; não há política de retenção legal ou preservação de evidências.
- Os registros de auditoria não têm proteção de integridade (hash chain/assinatura) e podem ser alterados por acesso direto ao banco.
- A auditoria de login armazena o e-mail informado, que é dado pessoal; o acesso é restrito a `ADMIN`, mas não há anonimização ou mascaramento.
- `AuthController` registra `log.warn` com a exceção (stack trace) em falhas do limitador; não foi feita análise de conteúdo de stack traces em produção.
- O perfil padrão de desenvolvimento mantém `spring.jpa.show-sql=true`; o perfil PostgreSQL de produção define `show-sql=false`.

### A10 — Mishandling of Exceptional Conditions

**Classificação:** parcial.

**O que o sistema faz**

- Centraliza o tratamento de erros em `ApiExceptionHandler` para validação (400 com erros por campo), parâmetro inválido (400), parâmetro obrigatório ausente (400), corpo JSON inválido (400 genérico), conflito (409), recurso não encontrado (404), regra de negócio (400), autenticação (401 genérico), acesso negado (403 genérico), muitas tentativas (429 com `Retry-After` quando aplicável), fuso inválido (400) e consentimento LGPD inválido (400).
- Converte exceções inesperadas em HTTP 500 com a mensagem genérica `Erro interno do servidor` e registra os detalhes técnicos somente no log do servidor. Erros HTTP do Spring MVC, como 405 e 415, mantêm o status original e cabeçalhos aplicáveis, com corpo genérico; os tratamentos específicos de 401 e 403 são preservados.
- Usa `HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)` para requisições sem autenticação em rotas protegidas.
- Valida entradas com Bean Validation e converte erros de parsing de data/hora em `FusoHorarioInvalidoException`.
- Usa transações nos serviços de escrita; os testes verificam rollback de consulta, status e cadastro de paciente quando a auditoria falha.
- Em falhas do limitador de login, preserva o fluxo de autenticação (fail-open), libera reservas pendentes e registra aviso; exceções inesperadas na autenticação não são convertidas em 401/429 e retornam 500 genérico.
- Em exceções de validação e em exceções inesperadas, não expõe stack trace nem detalhes internos ao cliente.

**Verificação em produção (30/12/2026)**

- Após o merge da PR #91, o painel do Render exibiu o deploy do commit `042324c` como `Live` (7 deploys) e o botão "Testar conexão" do site publicado retornou `API conectada! Termo LGPD, versão 1.0.`.
- Uma requisição pública `POST /login` com `Content-Type: text/plain` retornou `415 Unsupported Media Type`, cabeçalho `Accept` com os tipos JSON aceitos e corpo genérico `{"mensagem":"Requisição inválida"}`, sem detalhes internos e sem executar autenticação ou persistir dados; `GET /termo-lgpd` permaneceu `200 OK`.

**Evidências**

- `backend/src/main/java/com/nexamed/api/erro/ApiExceptionHandler.java` e classes de exceção em `backend/src/main/java/com/nexamed/api/erro/`.
- `backend/src/test/java/com/nexamed/api/erro/ApiExceptionHandlerTest.java`, `ApiExceptionHandlerErroInesperadoTest.java` e `ConsentimentoLgpdInvalidoExceptionTest.java`.
- `backend/src/test/java/com/nexamed/api/auth/AuthControllerRateLimitTest.java` — fail-open, exceções inesperadas, cancelamento de reserva e `Retry-After`.
- `backend/src/test/java/com/nexamed/api/consulta/ConsultaAuditoriaTransacionalIntegracaoTest.java` e `paciente/PacienteConsentimentoAuditoriaIntegracaoTest.java` — rollback transacional.
- `backend/src/test/java/com/nexamed/api/consulta/AgendamentoServiceTest.java` e `DisponibilidadeServiceTest.java` — validação de data/hora, fuso e regras de negócio.
- `backend/src/main/java/com/nexamed/api/consulta/AgendamentoService.java` — tratamento de `DateTimeParseException`.

**Lacunas**

- O tratamento de exceções inesperadas registra a exceção em log com SLF4J, mas não há logs estruturados, correlação de requisições ou alertas automáticos para erros 500; a cobertura automatizada usa `MockMvc` e não exercita um servidor HTTP real/PostgreSQL.
- O fail-open do limitador de login prioriza disponibilidade; enquanto o limitador estiver falhando, tentativas de login ficam sem limitação.
- O limitador é local à instância e não possui mecanismo de coordenação distribuída.
- A validação de entrada cobre os DTOs principais, mas não há validação de dígito verificador de CPF nem rate limit no cadastro público.

## 4. LGPD

Esta seção é um resumo técnico do que o sistema faz em relação à proteção de dados pessoais. **Não constitui parecer jurídico** e o enquadramento legal de cada tratamento não foi validado por profissional jurídico.

### Dados pessoais tratados

| Categoria | Dados | Onde ficam |
|---|---|---|
| Paciente | nome, e-mail, hash da senha, CPF, telefone, data de nascimento, consentimento LGPD, versão/hash do termo e instante do consentimento | `usuarios` e `pacientes` |
| Médico | nome, e-mail, hash da senha, CRM e especialidade | `usuarios` e `medicos` |
| Administrador | nome, e-mail, hash da senha e perfil | `usuarios` |
| Consulta | paciente, médico, especialidade, data/hora de início e fim, status | `consultas` |
| Auditoria | e-mail do usuário, ação, detalhe (ID da consulta ou versão/hash/instante do termo) e data/hora | `logs_auditoria` |
| Termo LGPD | versão, título, texto, data de publicação e hash SHA-256 | código-fonte (lista em memória) |

O modelo não possui prontuário, diagnóstico, prescrição ou outro conteúdo clínico; as consultas armazenam apenas dados de agendamento.

### Finalidade do tratamento

- Cadastrar pacientes e profissionais e permitir autenticação.
- Permitir o agendamento, o cancelamento e a conclusão de consultas.
- Registrar o consentimento LGPD e manter trilha de auditoria de login, consentimento e consultas.
- Exibir ao paciente e ao médico as consultas pertinentes ao próprio perfil.

### Base legal

O termo de consentimento apresenta o consentimento como base para o cadastro do paciente. O sistema registra o aceite e a versão/hash do termo aceito. Outras finalidades, como segurança e auditoria, não tiveram enquadramento jurídico específico analisado neste documento. Qualquer avaliação de base legal deve ser feita por responsável jurídico.

### Consentimento e registro de versão/data

- `TermoLgpdService` mantém o termo na versão `1.0`, com data de publicação fixa em `2026-12-19`, texto normalizado e hash SHA-256.
- `GET /termo-lgpd` e `GET /termo-lgpd/{versao}` são públicos e permitem consultar o termo vigente e versões do histórico.
- `POST /pacientes` exige `consentimentoLgpd=true`, `termoVersao` e `termoHash`; o servidor valida versão e hash contra o termo vigente.
- O paciente armazena `consentimentoLgpd`, `termoVersao`, `termoHash` e `consentimentoEm`, e o cadastro gera o evento de auditoria `CONSENTIMENTO_LGPD_REGISTRADO`.
- Os testes verificam a validação do termo, a persistência do consentimento e o rollback quando a auditoria falha.

### Minimização de dados

- As respostas de consulta não incluem CPF; o cadastro de paciente devolve o CPF mascarado; a listagem resumida de médicos não inclui e-mail.
- O sistema não expõe endpoints de listagem de pacientes nem de exclusão.
- Ainda assim, o CPF é armazenado integralmente em texto claro e a auditoria armazena o e-mail do usuário; não há anonimização adicional.

### Segurança

Os controles técnicos estão descritos na seção 3 (BCrypt, JWT, autorização por perfil, CORS, HTTPS nos provedores, auditoria, validação e transações). As lacunas incluem CPF sem criptografia em repouso, ausência de MFA/recuperação de senha, ausência de CSP, limitador de login em memória/fail-open e ausência de monitoramento/alertas.

### Direitos dos titulares

O texto do termo menciona que o titular pode solicitar confirmação do tratamento, acesso, correção e eliminação dos dados. No entanto, **esses direitos não estão automatizados**:

- não há endpoint para o paciente consultar todos os seus dados cadastrais além de `GET /me` (nome, e-mail e perfil);
- não há endpoint para atualizar ou corrigir dados do paciente;
- não há endpoint para excluir ou anonimizar paciente, médico, consulta ou auditoria;
- não há fluxo de retirada de consentimento ou de portabilidade;
- o termo e o repositório não definem um canal específico de atendimento ao titular ou encarregado de dados.

O atendimento, se necessário, precisa ser definido e executado manualmente pelos responsáveis pelo projeto, com autorização e procedimento próprios.

### Retenção

- Não há política automática de retenção para pacientes, médicos e consultas.
- A auditoria mantém no máximo 10.000 registros por padrão, removendo os mais antigos ao ultrapassar o limite.
- O painel do Render reconfirmou em 30/12/2026 que o banco PostgreSQL gratuito `nexamed-db` está `Available`, com 4,96% de 1 GB usado, e expira em 23/01/2027, sendo excluído se não houver upgrade.
- Não foi verificada uma rotina de backup ou de recuperação de dados.

### Limitações da implementação LGPD

- Não há verificação de idade, verificação de e-mail ou confirmação de identidade do titular.
- Não há controle de versão do termo baseado em banco; novas versões exigem alteração de código e novo deploy.
- O hash SHA-256 atesta a integridade do texto publicado, mas não substitui assinatura digital do consentimento.
- A aplicação não impede tecnicamente o cadastro de dados reais; a orientação de usar apenas dados fictícios depende do uso correto do sistema.
- Os provedores de hospedagem (Render para API/banco e GitHub Pages para o front-end) atuam como infraestrutura externa; não há integração de compartilhamento de dados com terceiros no código, mas a avaliação contratual desses provedores está fora do escopo técnico deste documento.
- A revisão jurídica e a avaliação de impacto à proteção de dados (DPIA) não foram realizadas.

## 5. Modelo de ameaças

| Agente | Objetivo do ataque | Defesa existente | Lacuna |
|---|---|---|---|
| Visitante anônimo | Acessar áreas internas, dados de pacientes ou criar registros em massa | Rotas protegidas retornam 401; apenas login, cadastro de paciente e termo LGPD são públicos; validação de entrada; CORS restrito; sem listagem pública de pacientes | Cadastro público sem rate limit, verificação de e-mail ou CAPTCHA; sem WAF; ausência de CSP; sem alertas |
| Paciente mal-intencionado | Ler ou alterar consultas de outro paciente, agendar em nome de terceiro ou manipular status | JWT por perfil; listagem e cancelamento filtrados pelo e-mail autenticado; consulta de terceiro retorna 404; CPF não aparece nas respostas de consulta; auditoria de operações | Faltam testes HTTP exaustivos com dois pacientes reais; sem isolamento no banco (RLS); CPF em texto claro no banco; sem rate limit em operações de consulta |
| Atacante de credenciais | Descobrir senha, reutilizar token roubado ou fazer credential stuffing | BCrypt; mensagem genérica de login; limitador de 5 falhas por IP+e-mail e 20 por IP em 15 minutos; 429 com `Retry-After`; JWT expira em 60 minutos; usuário recarregado do banco | Sem MFA, recuperação/troca de senha ou revogação de token; limitador em memória, por instância e fail-open; sem verificação de senhas vazadas; `remoteAddr` atrás de proxy não validado |
| Atacante de rede | Interceptar ou alterar tráfego entre navegador, API e banco | HTTPS nos provedores (Render e GitHub Pages); HSTS observado no Render na documentação anterior; JWT assinado; CORS sem credenciais | Criptografia em repouso e TLS da conexão JDBC não foram verificadas; sem pinning (não esperado em aplicação web); ambiente local usa HTTP |
| Site de terceiros | Chamar a API a partir de outra origem ou explorar configuração de CORS | CORS com lista fechada, sem `*` e sem credenciais; preflight e origem desconhecida bloqueados; token fica em `sessionStorage` da origem do front-end, não em cookie | Origens locais aparecem permitidas na configuração documentada de produção; XSS no front-end poderia ler o token; sem CSP |
| Script injetado (XSS) | Executar JavaScript na origem do front-end para ler o token ou manipular a interface | Front-end revisado usa `textContent`/DOM e não apresenta `innerHTML`, `eval` ou `document.write`; token em `sessionStorage` | Sem CSP no GitHub Pages; sem testes automatizados de XSS/E2E; qualquer XSS futura poderia acessar o token e a sessão |
| Vazamento de segredos | Obter `JWT_SECRET`, credenciais do banco ou senha administrativa para comprometer a API/banco | Segredos lidos de variáveis de ambiente; `.env` ignorado; `.env.example` com placeholders; nenhum segredo real encontrado nos arquivos versionados nem no histórico revisado em 30/12/2026; secret scanning e push protection habilitados; logs verificados não mostram valores | A comparação exata com os valores reais de produção não foi possível por indisponibilidade desses valores no ambiente; sem rotação de chave JWT; sem secret scanning de padrões não provedores/validade; valores das variáveis do Render não foram abertos; sem rotação documentada de credenciais |

## 6. Limitações conhecidas

As limitações abaixo foram confirmadas no código, nos testes, nas configurações ou na API do GitHub durante a revisão de 30/12/2026.

- **Autenticação e sessão:** não há MFA, recuperação/troca de senha, verificação de e-mail, logout com revogação no servidor ou refresh token. O JWT expira em 60 minutos e fica no `sessionStorage`.
- **Rate limit:** limitador de login em memória, por instância, com perda de estado em reinício e comportamento fail-open em falhas; não cobre o cadastro público.
- **CSP e cabeçalhos do front-end:** o GitHub Pages não permite cabeçalhos HTTP personalizados e não foi encontrada CSP em meta tag; não há testes E2E/XSS automatizados.
- **Dados sensíveis:** CPF armazenado em texto claro no banco, sem criptografia em nível de aplicação; criptografia em repouso não verificada; CPF mascarado apenas nas respostas.
- **Banco e schema:** `ddl-auto=update` no perfil PostgreSQL, sem migrações versionadas (Flyway/Liquibase); perfil padrão com `show-sql=true`; não há suíte automatizada contra PostgreSQL real.
- **Concorrência:** existem testes de concorrência com H2 em memória para agendamentos, transições de consulta e reservas do limitador; eles não substituem testes contra PostgreSQL/Compose.
- **Auditoria:** eventos limitados a login, consentimento e consultas; ações administrativas não são auditadas; tentativas bloqueadas (429) não são auditadas; limite de 10.000 registros remove os mais antigos; sem proteção de integridade, monitoramento ou alertas.
- **Exceções:** exceções inesperadas retornam 500 genérico e são registradas em log; erros HTTP do Spring MVC preservam o status e 401/403 mantêm tratamentos específicos; não há correlação/alertas de erros 500 e o fail-open do limitador privilegia disponibilidade.
- **LGPD:** direitos de acesso, correção, eliminação, portabilidade e retirada de consentimento não estão automatizados; não há política de retenção para pacientes/consultas nem canal formal de atendimento ao titular.
- **Cadeia de suprimentos:** Actions sem pinagem por SHA e imagens sem digest; sem CodeQL/SAST, SBOM, assinatura de imagens ou verificação de vulnerabilidades em CI; `dependabot_security_updates` desabilitado; `secret_scanning_non_provider_patterns` e `secret_scanning_validity_checks` desabilitados; Maven Wrapper sem checksum da distribuição.
- **Produção:** em 30/12/2026 foram validados o site e a API públicos, o botão de conexão, o CORS, os 401 sem token, os logs de 7 dias, o banco Render PostgreSQL `nexamed-db` `Available` com expiração em 23/01/2027 e os deploys `07acdc0` (verificação inicial) e `042324c` (após o A10), ambos `Live` no painel. Dados fictícios de demonstração, login administrativo/painel e login/agenda dos médicos foram registrados em 26/12/2026 em `docs/deploy.md`; em 30/12/2026 não houve nova entrada de senhas, então a auditoria autenticada (`GET /auditoria?acao=LOGIN_FALHA`), o agendamento/cancelamento e a persistência após reinício controlado não foram repetidos e permanecem pendentes na issue #20. O ciclo real de hibernação/cold start também permanece sem validação controlada.
- **Banco gratuito:** o painel do Render confirmou em 30/12/2026 a expiração do PostgreSQL gratuito para 23/01/2027, status `Available` e 4,96% de 1 GB usado; não foi localizada rotina de backup configurada.
- **Escopo do documento:** esta revisão não é auditoria independente, pentest ou parecer jurídico; os dados de demonstração são fictícios e o sistema não deve receber dados pessoais reais.

## Revisão do histórico do Git (30/12/2026)

Esta seção registra a revisão do histórico Git executada em 30/12/2026, sem reescrever o histórico nem fazer force push.

### Escopo analisado

- `git log --all --oneline`: **284 commits** analisados no histórico local, incluindo branches e referências disponíveis.
- Foram inspecionados **405 blobs únicos** (399 blobs de texto) e o inventário de arquivos atual e histórico.
- A varredura cobriu o histórico completo e o estado atual do repositório. O script usado e o resultado sanitizado ficaram fora do repositório, na pasta de evidências do Dia 30.

### Busca por valores reais

- Os valores reais de produção (`JWT_SECRET`, `ADMIN_SENHA`, `DB_SENHA` e senhas dos médicos de teste) não estavam disponíveis em disco, variáveis de ambiente ou sessão no momento da revisão; portanto, **não foi possível comparar os valores exatos do Render** contra o histórico.
- Os valores locais do `.env` (ambiente local de desenvolvimento, não produção) para `JWT_SECRET`, `ADMIN_SENHA` e `POSTGRES_PASSWORD` foram comparados em memória: **nenhuma ocorrência** em nenhum commit ou blob.
- O segredo JWT conhecido de testes em `backend/src/test/resources/application.properties` foi encontrado somente nesse arquivo de fixture (251 ocorrências de commit/caminho) e classificado como **segredo fictício de teste**, não como vazamento de produção.
- As senhas públicas de teste documentadas (`Medico1234` e `Senha1234`) apareceram em testes, documentação e `scripts/preparar-teste.ps1`, classificadas como **credenciais fictícias documentadas**, sem indício de uso em produção.

### Varredura por padrões

- Foram encontradas **24 correspondências** de padrões de atribuição de segredo longo, todas classificadas como **falso positivo** ou fixture de teste:
  - `backend/mvnw` e `backend/mvnw.cmd`: variáveis do Maven Wrapper (`token`, `password`);
  - `AuthController.java`, `JwtAuthenticationFilter.java`, `frontend/js/api.js`, `frontend/js/admin.js`, `frontend/js/cadastro.js`, `frontend/js/login.js` e testes: atribuições de variáveis/objetos com nomes `token`/`senha` contendo código ou valores de exemplo;
  - `backend/src/test/resources/application.properties`: segredo fictício de teste já identificado.
- Não foram encontrados: tokens JWT reais, chaves privadas, tokens GitHub, chaves AWS, URLs de banco com senha ou atribuições de segredo real nos commits analisados.
- A validação do scanner foi feita na branch temporária local `temp/teste-varredura`, com um valor falso de `api_key` em commit próprio (`3e5474312a302bfc3c5bfca08d01829dc39ab2af`). O scanner detectou a correspondência; a branch e o commit foram excluídos localmente, o arquivo não permaneceu e nada foi enviado ao remoto.

### Arquivos sensíveis

- Nenhum arquivo dos padrões verificados foi encontrado no histórico nem no estado atual: `.env`, `.pem`, `.key`, `.p12`, `.jks`, `.pfx`, `.log`, `application-local.properties`, `application-secret.properties`, `.sqlite`, `.db` e `target/`.
- O `.env.example` contém apenas placeholders e o `.env` local está ignorado pelo Git.

### Alertas e configuração do GitHub (30/12/2026)

- **Secret scanning:** 0 alertas abertos e 0 no total; `secret_scanning` e `secret_scanning_push_protection` habilitados.
- **Padrões não provedores e validade:** `secret_scanning_non_provider_patterns` e `secret_scanning_validity_checks` desabilitados; a alteração não foi feita por falta de autorização específica e fica registrada como decisão pendente.
- **Dependabot alerts:** 1 alerta aberto de severidade **alta** — `GHSA-j78m-9g88-c867` / `CVE-2026-142242`, "JWT vulnerable to memory exhaustion through unbounded JWE decompression", em `maven/io.jsonwebtoken:jjwt-impl` (`backend/pom.xml`, faixa `<= 0.13.0`), **sem versão corrigida disponível**; 0 alertas dispensados, corrigidos ou auto-dispensados.
- **PRs abertas do Dependabot:** #84 (`checkout` 4→7), #85 (`configure-pages` 5→6), #86 (`deploy-pages` 4→5), #87 (`upload-pages-artifact` 4→5) e #88 (`maven-wrapper` 3.3.4→3.4.0), todas com checks verdes (`Imagem Docker (build)`, `Testes (Java 21)` e `test`). Não foram mescladas porque não corrigem a vulnerabilidade alta sem versão corrigida e não houve justificativa técnica para atualização indiscriminada.
- `dependabot_security_updates` permaneceu desabilitado; a ativação e o tratamento dos padrões de secret scanning dependem de decisão da responsável.

### Logs do Render

- No painel do serviço `nexamed-api`, na janela **Last 7 days** em 30/12/2026, foram pesquisados termos como `ERROR`, `WARN`, `Exception`, `eyJ`, `Bearer`, `senha`, `password`, `secret`, `token`, `CPF`, `@`, `login`, `paciente`, `admin`, `auditoria`, `jdbc`, `Connection refused`, `timeout`, `Hikari`, `SQLException`, `PSQLException` e `Caused by`.
- Não houve correspondência para nenhum desses termos na janela consultada. Os logs de inicialização visíveis registraram entradas normais de `INFO`, incluindo versão do banco PostgreSQL 18.7 e configuração de pool, sem valores de variáveis, senhas, tokens ou dados pessoais.
- A consulta reflete a janela e a retenção disponíveis no painel naquele momento; não é uma auditoria de logs históricos além desse período.

### Auditoria autenticada

- `GET /auditoria?acao=LOGIN_FALHA` sem token retornou `401 Unauthorized` em 30/12/2026.
- Não foi possível executar a consulta autenticada de auditoria em 30/12/2026 porque as senhas das contas de teste não estavam disponíveis no ambiente seguro e não houve nova entrada de credenciais. Assim, não há conclusão sobre tentativas de login registradas nessa data; a verificação permanece pendente na issue #20.

## 7. Histórico de revisões

| Data | Revisão | Descrição |
|---|---|---|
| 30/12/2026 | 1.0 | Criação do documento com revisão do código, configurações, Docker, workflows, testes automatizados e estado público do repositório no GitHub. |
| 30/12/2026 | 1.1 | Registro da revisão do histórico Git, alertas do GitHub, logs do Render, validade do banco de produção e limitações da validação autenticada. |
| 30/12/2026 | 1.2 | Implementação do tratamento genérico de exceções inesperadas com HTTP 500, registros em log e preservação de erros HTTP do Spring MVC e de 401/403; verificação do deploy `042324c` no Render e do teste de conexão publicado. |
