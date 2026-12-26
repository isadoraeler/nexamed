# Deploy do backend no Render e do front-end no GitHub Pages

Este documento registra como o backend do NexaMed está publicado no Render e como o front-end está publicado no GitHub Pages, quais variáveis de ambiente são necessárias, como testar a produção e quais limitações existem no plano gratuito.

- **Front-end em produção:** <https://isadoraeler.github.io/nexamed/> (GitHub Pages)
- **API em produção:** <https://nexamed-api.onrender.com> (HTTPS)
- **Projeto/ambiente no Render:** `NexaMed` / `Production`
- **Web Service:** `nexamed-api` (`srv-dcmsfol6e07s73duee0g`), instância `Free`, região Virginia (US East)
- **Banco:** PostgreSQL gerenciado `nexamed-db` (`dpg-dcmpobrtqb8s73anpufg-a`), PostgreSQL 18.7, instância `Free`, região Virginia (US East)
- **Repositório/branch:** `isadoraeler/nexamed`, branch `main`
- **Último deploy de código verificado no backend:** commit `f6ac71e`, status `Live` (24/12/2026, 22:39:30 no horário de Brasília)
- **Publicação do front-end:** PR #80 mesclado em `edc0e0f`; workflow `Publicar front-end (GitHub Pages)` concluído com sucesso em 26/12/2026 (run `52004702659`)

> ⚠️ Projeto acadêmico e de portfólio. Use somente dados fictícios. O plano gratuito do Render hiberna a instância após inatividade e o banco PostgreSQL gratuito expira em 23/01/2027. Veja [Limitações e pendências](#limitações-e-pendências).

## Arquitetura

O backend e o banco estão publicados no Render. O front-end está publicado como site estático no GitHub Pages (veja [Front-end no GitHub Pages](#front-end-no-github-pages)) e também pode ser executado localmente com Live Server. A arquitetura publicada é:

```text
Front-end estático (GitHub Pages: https://isadoraeler.github.io/nexamed/)
        │ HTTPS + CORS restrito (https://isadoraeler.github.io)
        ▼
Render Web Service "nexamed-api" (Docker, plano Free)
  - build com Eclipse Temurin 21 JDK + Maven Wrapper (Dockerfile em backend/)
  - runtime com Eclipse Temurin 21 JRE, usuário sem privilégios "nexamed"
  - aplicação Spring Boot com perfil "postgres"
  - health check do Render: GET /termo-lgpd
        │ rede interna do Render
        ▼
Render PostgreSQL "nexamed-db" (plano Free)
  - sem exposição pública (acesso externo bloqueado)
```

O `Dockerfile` em `backend/Dockerfile` compila o projeto com `./mvnw -B -DskipTests package` (os testes rodam no GitHub Actions, não na construção da imagem) e executa o JAR com `-XX:MaxRAMPercentage=75`. A API fala com o PostgreSQL pela rede interna do Render usando o perfil Spring `postgres` (`backend/src/main/resources/application-postgres.properties`).

## Configuração do serviço no Render

### Web Service

| Configuração | Valor |
|---|---|
| Tipo | Web Service |
| Nome | `nexamed-api` |
| Service ID | `srv-dcmsfol6e07s73duee0g` |
| URL pública | `https://nexamed-api.onrender.com` |
| Projeto / ambiente | `NexaMed` / `Production` |
| Repositório e branch | `isadoraeler/nexamed`, branch `main` |
| Runtime | Docker |
| Root Directory | `backend` |
| Dockerfile Path | `backend/ ./Dockerfile` |
| Build Context | `backend/ .` |
| Health Check Path | `/termo-lgpd` |
| Auto-Deploy | `After CI Checks Pass` |
| Instância | `Free` (0,1 CPU e 512 MB; nenhum plano pago foi selecionado) |
| Região | Virginia (US East) |

O Render está conectado ao repositório público `https://github.com/isadoraeler/nexamed` e acompanha a branch `main`. Com `Auto-Deploy = After CI Checks Pass`, um novo deploy só é iniciado depois que os checks de CI passam.

### Banco de dados

| Configuração | Valor |
|---|---|
| Nome | `nexamed-db` |
| Service ID | `dpg-dcmpobrtqb8s73anpufg-a` |
| Engine / versão | PostgreSQL 18.7 |
| Plano | `Free` (1 GB de armazenamento, sem autoscaling; 4,94% usado na verificação) |
| Região | Virginia (US East) |
| Status verificado | `Available` |
| Expiração informada no painel | 23/01/2027 (o banco é excluído se não houver upgrade) |
| Acesso externo | bloqueado; sem regra de liberação `0.0.0.0/0` |

No painel do banco, a seção **Networking** informa que **0 faixas de IP estão liberadas** para tráfego externo, que a URL externa e o comando `psql` externo não estão disponíveis e que todo o tráfego de internet está bloqueado. A lista **PostgreSQL Inbound IP Rules** está vazia; não há regra de liberação para `0.0.0.0/0`. As entradas `0.0.0.0/0` exibidas em "Affected by: Workspace / Environment" fazem parte das regras de bloqueio herdadas do workspace/ambiente (por isso o painel indica 0 faixas liberadas), não de liberação. A API acessa o banco pela rede interna do Render.

## Variáveis de ambiente

As variáveis não secretas foram cadastradas no dashboard do Render e os três valores secretos (`DB_SENHA`, `JWT_SECRET` e `ADMIN_SENHA`) foram digitados diretamente pelo responsável no Render. Nenhum valor secreto está neste repositório, neste documento ou nos logs verificados.

| Variável | Obrigatória | Valor/configuração | Para quê |
|---|---|---|---|
| `SPRING_PROFILES_ACTIVE` | Sim | `postgres` | Ativa o perfil PostgreSQL |
| `DB_URL` | Sim | URL JDBC interna do `nexamed-db` (host interno do Render, porta `5432`, banco `nexamed_11ys`) | Conexão da API com o banco |
| `DB_USUARIO` | Sim | `nexamed` | Usuário do PostgreSQL |
| `DB_SENHA` | Sim | **Segredo** — definido apenas no Render | Senha do PostgreSQL |
| `JWT_SECRET` | Sim | **Segredo** — definido apenas no Render (mínimo de 32 caracteres) | Assinatura dos tokens JWT |
| `ADMIN_EMAIL` | Para criar o admin inicial | `admin@nexamed.local` | E-mail do administrador inicial |
| `ADMIN_SENHA` | Para criar o admin inicial | **Segredo** — definido apenas no Render (8 caracteres a 72 bytes UTF-8) | Senha do administrador inicial |
| `APP_CORS_ORIGENS` | Não | `http://localhost:5500,http://127.0.0.1:5500,https://isadoraeler.github.io` (configurada no Render em 26/12/2026) | Origens do front-end liberadas no CORS |
| `SERVER_PORT` | Não | `10000` | Porta HTTP usada pela API no Render e pelo health check |
| `AUDITORIA_MAXREGISTROS` | Não | Padrão `10000` (não definida no Render) | Total máximo de registros de auditoria mantidos |

Observações:

- O `AdminInicialInitializer` só cria o administrador quando `ADMIN_EMAIL` e `ADMIN_SENHA` estão preenchidos, a senha é válida e o e-mail ainda não existe. A variável `ADMIN_SENHA` não atualiza a senha de um administrador já existente.
- Em execução local com Docker, o `docker-compose.yml` define `SPRING_PROFILES_ACTIVE=postgres`, `DB_URL`, `DB_USUARIO` e `DB_SENHA` a partir do `.env`. O arquivo `.env.example` contém apenas placeholders; o `.env` é ignorado pelo Git e nunca deve ser versionado.
- Alterações em variáveis ou configurações no Render disparam um novo deploy (o evento aparece com trigger `Environment updated`). Segredos devem ser alterados somente pelo dashboard do Render, nunca em arquivos versionados.

## Deploy de novas versões

1. Abra um Pull Request para `main`. Os workflows de CI (`CI` e `Backend Tests`) rodam os testes do backend e o `CI` também constrói a imagem Docker sem publicá-la.
2. Faça o merge na `main`.
3. O CI roda novamente na `main`. O Render, com `Auto-Deploy = After CI Checks Pass`, inicia o deploy depois que os checks passam.
4. O Render constrói `backend/Dockerfile`, inicia a aplicação com `SPRING_PROFILES_ACTIVE=postgres` e monitora `GET /termo-lgpd`. O deploy só fica `Live` quando o health check responde com sucesso.
5. Para mudar apenas configuração (variáveis, health check, plano), edite no dashboard do Render; a alteração gera um novo deploy.

Para reverter uma versão com problema, use o histórico de deploys do Render (redeploy de um commit anterior) ou faça um `revert` na `main`. Atenção: o schema é atualizado automaticamente com `ddl-auto=update`, então uma reversão de código não desfaz alterações de schema já aplicadas no banco.

O Render disponibiliza um Deploy Hook privado nas configurações do serviço; ele não deve ser publicado. Nenhum deploy foi disparado manualmente por hook nesta etapa.

## Testes de produção executados

Verificações realizadas em 24/12/2026 (horário de Brasília) contra `https://nexamed-api.onrender.com`, com o último deploy em estado `Live`:

| Verificação | Requisição | Resultado observado |
|---|---|---|
| HTTPS e health check | `GET /termo-lgpd` | `200 OK`, JSON do termo LGPD versão `1.0`, HTTPS com HSTS e cabeçalhos de segurança |
| Rota protegida sem token | `GET /me` sem token | `401 Unauthorized` |
| Rota protegida sem token | `GET /especialidades` sem token | `401 Unauthorized` |
| Rota administrativa sem token | `GET /auditoria` sem token | `401 Unauthorized` |
| Login com senha errada | `POST /login` com `admin@nexamed.local` e senha inválida | `401 Unauthorized`, mensagem genérica `Credenciais inválidas` |
| JSON inválido no login | `POST /login` com corpo JSON malformado | `400 Bad Request`, mensagem genérica `Corpo da requisição inválido`, sem detalhes internos |
| Validação de login | `POST /login` com e-mail inválido e senha vazia | `400 Bad Request`, mensagem `Dados inválidos` e erros de campo, sem stacktrace |
| JSON inválido em rota pública | `POST /pacientes` com corpo JSON malformado | `400 Bad Request`, mensagem genérica `Corpo da requisição inválido`, sem detalhes internos |
| CORS com origem permitida | `OPTIONS /termo-lgpd` com `Origin: http://127.0.0.1:5500` | `200 OK`, `access-control-allow-origin: http://127.0.0.1:5500`, métodos `GET,POST,PUT,PATCH,OPTIONS` e cabeçalho `Authorization` |
| CORS com origem desconhecida | `OPTIONS /termo-lgpd` com origem não configurada | `403 Forbidden` (`Invalid CORS request`) |
| CORS em requisição real | `GET /termo-lgpd` com `Origin: http://127.0.0.1:5500` | `200 OK` |
| Busca de segredos nos logs | Logs de aplicação do Render, filtro da última hora, buscas por `eyJ`, `Bearer` e `senha` | Nenhuma correspondência; o log de inicialização registra `Admin inicial criado` sem expor e-mail ou senha |
| Exposição do banco | Aba de rede do PostgreSQL no Render | 0 faixas externas liberadas, URL externa e `psql` externo bloqueados, sem regra de liberação `0.0.0.0/0` |

### Publicação e validação em produção em 26/12/2026

| Verificação | Procedimento | Resultado observado |
|---|---|---|
| Merge e publicação do front-end | PR #80 mesclado em `main` (`edc0e0f`) e workflow `Publicar front-end (GitHub Pages)` | Run `52004702659` concluído com `success`; job `publicar` e etapa de deploy concluídos; site publicado em <https://isadoraeler.github.io/nexamed/> |
| CI na `main` | Workflow `CI` após o merge | Run `52004702668` concluído com `success` |
| Disponibilidade do site e assets | `GET` em `/nexamed/`, `/index.html`, `/login.html`, `/css/style.css`, `/js/config.js` e `/js/api.js` | Todos `200 OK`; o `config.js` publicado usa `https://nexamed-api.onrender.com` e `DORME: true` fora de localhost |
| CORS de produção | `OPTIONS /termo-lgpd` com `Origin: https://isadoraeler.github.io` | `200 OK`, `access-control-allow-origin: https://isadoraeler.github.io`, métodos `GET,POST,PUT,PATCH,OPTIONS` |
| Carregamento e conexão com a API | Página inicial do site publicada e botão "Testar conexão" em navegador | Página carregou e exibiu `API conectada! Termo LGPD, versão 1.0.` |
| Cadastro de paciente | Fluxo em `cadastro.html` com paciente fictício de validação | Cadastro concluído, redirecionamento para `login.html?cadastro=ok` e mensagem de sucesso; o cadastro permaneceu persistido para o login seguinte |
| Login e sessão | Login pelo site publicado e `GET /me` com o token da sessão | Login redirecionou para `index.html` com saudação de paciente; `GET /me` retornou `200` com perfil `PACIENTE` inclusive após recarregar a página |
| Minhas consultas | Abertura de `consultas.html` autenticado como paciente | Página exibiu o estado vazio "Você ainda não tem consultas." |
| Agendamento e cancelamento | Abertura de `agendar.html` e `GET /especialidades` autenticado como paciente | `GET /especialidades` retornou `200` com lista vazia `[]`; a página exibiu "Ainda não há especialidades cadastradas."; não foi possível validar agendamento nem cancelamento |
| Console do navegador | Carregamento do site publicado | Único erro: `404` para `/favicon.ico` (recurso estático ausente, sem impacto na aplicação) |
| Hibernação do Render | Tentativa de validar o despertar durante as verificações | A API respondeu normalmente durante os testes; não houve espera controlada de spin-down/spin-up em produção. O despertar está coberto por `frontend/test/api.test.js`, mas o ciclo real de hibernação permanece pendente de validação |

Observações de integridade:

- Um paciente fictício de validação foi criado em produção em 26/12/2026 e permanece cadastrado. Não foi removido porque não há endpoint de exclusão de paciente nem procedimento de limpeza autorizado para produção.
- Nenhuma senha, token ou outro segredo foi registrado neste documento ou nos commits.
- Não foram alterados dados reais nem executado `scripts/preparar-teste.ps1` em produção.

### Verificações autenticadas pendentes

Os testes abaixo dependem de login bem-sucedido como `ADMIN` ou de um token administrativo válido. Como a senha do administrador foi definida apenas no Render e não foi compartilhada com o agente, esses testes **não foram executados** e ficam como verificação manual:

- Login de administrador bem-sucedido e `GET /me` retornando perfil `ADMIN`.
- Criar e listar a especialidade `Cardiologia` autenticado como administrador.
- `GET /auditoria` autenticado como administrador.
- Persistência dos dados (especialidade e demais registros de teste) após reiniciar o serviço no Render.
- Validar agendamento e cancelamento no site publicado, após cadastrar especialidades, médicos e horários de demonstração com autenticação administrativa.

Roteiro manual sugerido (execute em um terminal local; a senha é digitada interativamente e não fica salva em arquivo):

```powershell
$api = "https://nexamed-api.onrender.com"
$email = Read-Host "ADMIN_EMAIL"
$senhaSegura = Read-Host "ADMIN_SENHA" -AsSecureString
$senha = [System.Net.NetworkCredential]::new('', $senhaSegura).Password

$login = Invoke-RestMethod -Method Post -Uri "$api/login" -ContentType 'application/json' `
  -Body (@{ email = $email; senha = $senha } | ConvertTo-Json)
$headers = @{ Authorization = "Bearer $($login.token)" }

# /me deve retornar perfil ADMIN
Invoke-RestMethod "$api/me" -Headers $headers

# cria e lista a especialidade Cardiologia
$especialidade = @{ nome = "Cardiologia"; duracaoMinutos = 30 } | ConvertTo-Json
Invoke-RestMethod -Method Post "$api/especialidades" -Headers $headers -ContentType 'application/json' -Body $especialidade
Invoke-RestMethod "$api/especialidades" -Headers $headers

# lista a auditoria
Invoke-RestMethod "$api/auditoria" -Headers $headers
```

Depois de criar a especialidade, reinicie o serviço no Render (ou aguarde o spin-down seguido de uma nova requisição), faça login novamente e confirme que `GET /especialidades` continua retornando `Cardiologia`. Remova os dados fictícios de teste se necessário.

## Front-end no GitHub Pages

O front-end está publicado como site estático no GitHub Pages em <https://isadoraeler.github.io/nexamed/>, sem servidor próprio, usando o workflow `.github/workflows/pages.yml` (`Publicar front-end (GitHub Pages)`).

### Configuração aplicada

- **GitHub Pages:** em **Settings → Pages → Build and deployment**, a origem está configurada como **GitHub Actions**; o ambiente de publicação é `github-pages` e a URL pública é <https://isadoraeler.github.io/nexamed/>.
- **CORS no Render:** `APP_CORS_ORIGENS` está configurada com `http://localhost:5500,http://127.0.0.1:5500,https://isadoraeler.github.io`. O preflight `OPTIONS /termo-lgpd` com `Origin: https://isadoraeler.github.io` retornou `200 OK` com `access-control-allow-origin: https://isadoraeler.github.io` em 26/12/2026.
- **Publicação:** o merge do PR #80 em `main` (`edc0e0f`) disparou o workflow; o run `52004702659` foi concluído com sucesso em 26/12/2026.

### Como o workflow publica

- Dispara em `push` na `main` que altere `frontend/**` ou o próprio `.github/workflows/pages.yml`, e também em `workflow_dispatch`.
- Permissões mínimas no topo (`contents: read`); o job `publicar` recebe `contents: read`, `pages: write` e `id-token: write`.
- `concurrency` usa o grupo `pages` com `cancel-in-progress: false` para não interromper uma publicação em andamento.
- Passos: checkout (`actions/checkout@v4`), configuração do Pages (`actions/configure-pages@v5`), upload da pasta `frontend` como artefato (`actions/upload-pages-artifact@v4`) e deploy (`actions/deploy-pages@v4`) no ambiente `github-pages`.
- O timeout do job é de 10 minutos.

### Configuração do front-end

- `frontend/js/config.js`: em `localhost` ou `127.0.0.1`, usa `http://localhost:8080` com `DORME: false`; fora desses hosts (como em `isadoraeler.github.io`), usa `https://nexamed-api.onrender.com` com `DORME: true`.
- `frontend/js/api.js`: na produção, falhas de rede e respostas `502`, `503` ou `504` acionam uma única tentativa compartilhada de despertar a API, consultando `GET /termo-lgpd` a cada 4 segundos por até 90 segundos e exibindo um aviso visual com `role="status"` (classe `.aviso-api` em `frontend/css/style.css`).
- Somente requisições `GET` são repetidas uma vez depois do despertar. `POST`, `PUT`, `PATCH` e `DELETE` nunca são repetidos; se a API acordar depois da falha, a resposta orienta `"A API acabou de acordar. Envie novamente."`.
- Erros legítimos como `400`, `401`, `403` e `500` não acionam o despertar. O tratamento de `401` continua limpando a sessão e redirecionando para `login.html`, preservando o `Bearer` nas chamadas autenticadas.
- Todos os HTMLs, scripts e estilos usam caminhos relativos (`css/style.css`, `js/*.js`, `index.html`, `login.html` etc.), compatíveis com o subdiretório `/nexamed/`.
- `GET /termo-lgpd` é público; ainda assim o despertar depende de o CORS de produção permitir a origem do GitHub Pages.

### Estado da publicação e validação em 26/12/2026

- **Publicado e acessível:** sim. O site <https://isadoraeler.github.io/nexamed/> e os arquivos `index.html`, `login.html`, `css/style.css`, `js/config.js` e `js/api.js` responderam `200 OK`.
- **Front-end ↔ API:** validado. O botão "Testar conexão" retornou `API conectada! Termo LGPD, versão 1.0.` e o CORS de produção aprovou a origem do Pages.
- **Cadastro e login:** validados no site publicado com um paciente fictício, incluindo redirecionamentos para `login.html?cadastro=ok` e `index.html` e `GET /me` retornando `PACIENTE` após recarregar a página. O paciente fictício de validação permanece cadastrado, pois não há endpoint/procedimento de exclusão autorizado.
- **Agendamento e cancelamento:** não validados em produção. `GET /especialidades` retornou `[]` e a página `agendar.html` exibiu "Ainda não há especialidades cadastradas."; faltam especialidades, médicos e horários cadastrados por um administrador. O estado vazio de `consultas.html` foi validado.
- **Dados de demonstração:** não cadastrados. Os dois médicos fictícios e seus horários (segunda a sexta, das 08:00 às 12:00 e das 14:00 às 18:00) dependem de autenticação administrativa segura e devem ser criados manualmente pelo painel/API autenticada, sem versionar senhas e sem usar `preparar-teste.ps1` em produção.
- **Verificações administrativas:** login `ADMIN`, `/me` como `ADMIN`, criação/listagem de `Cardiologia`, `/auditoria` autenticado e persistência após restart continuam pendentes, conforme a seção de verificações autenticadas pendentes.
- **Hibernação do Render:** o despertar da API está implementado e coberto por testes automatizados, mas não houve espera controlada de spin-down/spin-up para validar o ciclo completo em produção.
- **Issue #20:** permanece aberta até a conclusão das verificações pendentes e dos dados de demonstração.

### Testes locais do front-end

A partir da pasta `frontend`, com Node.js instalado:

```powershell
node test/api.test.js
node test/cadastro-lgpd.test.js
node test/timezone.test.js
```

- `api.test.js`: 12 verificações do cliente da API (configuração local/produção, GET disponível, recuperação após hibernação, 502/503/504, erros legítimos, métodos de escrita sem repetição, despertar compartilhado em concorrência, 401 e limite de 90 s).
- `cadastro-lgpd.test.js`: 13 verificações do cadastro e consentimento LGPD.
- `timezone.test.js`: 33 verificações de fuso horário.

## Segurança

- Segredos (`DB_SENHA`, `JWT_SECRET`, `ADMIN_SENHA`) existem apenas no ambiente do Render; não são versionados, não aparecem no README nem neste documento e não foram encontrados nos logs verificados.
- A API usa HTTPS (`onrender.com`) com HSTS e cabeçalhos de segurança; o container roda com usuário sem privilégios.
- Senhas de usuários são armazenadas em hash BCrypt; o token JWT tem validade padrão de 60 minutos (`jwt.expiracao-minutos=60`).
- O CORS aceita somente as origens listadas em `APP_CORS_ORIGENS`, sem `*` e sem credenciais. O front-end local continua usando `http://localhost:5500` e `http://127.0.0.1:5500`; a origem de produção `https://isadoraeler.github.io` foi adicionada no Render e o preflight foi verificado em 26/12/2026.
- O PostgreSQL não aceita tráfego externo; não crie regra de liberação `0.0.0.0/0`. Se algum dia for necessário acesso externo pontual, libere apenas o IP específico.
- Em caso de vazamento de segredo, rotacione o valor no Render (e, para `DB_SENHA`, também no banco) e faça um novo deploy. Trocar `JWT_SECRET` invalida os tokens emitidos anteriormente.

## Limitações e pendências

- **Plano gratuito do Web Service:** a instância hiberna após inatividade; a primeira requisição depois do spin-down pode demorar cerca de 50 segundos ou mais. Os recursos são limitados (0,1 CPU e 512 MB). Nenhum upgrade foi contratado. O despertar implementado no front-end foi coberto por testes automatizados, mas o ciclo real de spin-down/spin-up não foi validado de forma controlada em produção.
- **Expiração do PostgreSQL gratuito:** o painel do Render informa expiração em **23/01/2027**; o banco será excluído se não houver upgrade para plano pago. Não há rotina de backup configurada. O ambiente serve apenas para demonstração acadêmica com dados fictícios.
- **Schema sem migrações versionadas:** o perfil `postgres` usa `spring.jpa.hibernate.ddl-auto=update`. Ainda não há Flyway ou Liquibase; alterações futuras de modelo exigem cuidado e recomenda-se adotar migrações antes de evoluir o sistema.
- **Sem monitoramento dedicado:** não há APM, alertas ou retenção estendida de logs configurados; o monitoramento disponível é o health check `/termo-lgpd`, o status de deploy e os logs do Render.
- **Verificações autenticadas pendentes:** os testes com login `ADMIN`, criação/listagem de `Cardiologia`, `/auditoria` autenticado e persistência após restart estão descritos na seção acima e ainda precisam ser executados manualmente.
- **Administrador inicial:** `ADMIN_SENHA` só é usada na criação do primeiro admin; não há funcionalidade de alteração ou recuperação de senha. Uma rotação futura exigirá um procedimento planejado (por exemplo, atualizar o hash no banco ou criar um novo admin).
- **Front-end no GitHub Pages:** o site está publicado e acessível, mas a validação funcional completa (agendamento, cancelamento, agenda médica e painel administrativo) e os dados de demonstração dependem de autenticação administrativa; veja [Front-end no GitHub Pages](#front-end-no-github-pages).
- **Dados de validação em produção:** permanece um paciente fictício criado durante a validação de cadastro/login em 26/12/2026; não há endpoint ou procedimento de exclusão autorizado para removê-lo.
- **Validação de produção manual:** a suíte automatizada usa H2 em memória; não há testes automatizados contra o PostgreSQL de produção nem contra o Render.

## Referências

- [`README.md`](../README.md)
- [`docs/api.md`](api.md)
- [`docs/testes.md`](testes.md)
- Dashboard do Render: <https://dashboard.render.com/web/srv-dcmsfol6e07s73duee0g>
