# NexaMed 🏥

[![CI](https://github.com/isadoraeler/nexamed/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/isadoraeler/nexamed/actions/workflows/ci.yml)

**Agendamento de consultas com foco em segurança de dados.**

> ⚠️ Projeto acadêmico e de portfólio. Todos os dados são fictícios.

## Sobre

O NexaMed é um sistema web de agendamento de consultas médicas com três perfis de acesso: paciente, médico e administrador. O projeto aplica regras de negócio reais, como horários sem conflito e cancelamento com antecedência mínima, e prioriza segurança: autenticação com JWT, senhas com hash, controle de acesso por perfil, log de auditoria e boas práticas de LGPD.

## Demonstração online

- **Front-end (GitHub Pages):** <https://isadoraeler.github.io/nexamed/>
- **API (Render):** <https://nexamed-api.onrender.com>

O front-end está publicado e se comunica com a API de produção. Em 26/12/2026 foram validados o carregamento do site, a comunicação com a API, o cadastro e o login de paciente. O agendamento e o cancelamento ainda dependem de especialidades, médicos e horários de demonstração cadastrados por um administrador; enquanto isso, a página de agendamento informa que não há especialidades cadastradas. Veja o estado completo e as limitações em [`docs/deploy.md`](docs/deploy.md#front-end-no-github-pages).

> ⚠️ Use somente dados fictícios. A API usa o plano gratuito do Render e pode hibernar após inatividade; a primeira requisição pode demorar.

## Tecnologias

- Java 21 + Spring Boot, Spring Security, JWT
- PostgreSQL (H2 em desenvolvimento)
- HTML, CSS e JavaScript
- JUnit 5 + Mockito
- Docker + GitHub Actions

## Funcionalidades (MVP)

- [x] Cadastro de paciente com senha em hash (BCrypt), validação e aceite LGPD
- [x] CPF mascarado nas respostas da API
- [x] Login com JWT
- [x] Controle de acesso por perfil (paciente, médico e admin)
- [x] Cadastro de especialidades e médicos pelo admin
- [x] Horários de atendimento e horários disponíveis
- [x] Agendamento sem conflito de horários
- [x] Cancelamento com regra de antecedência
- [x] Log de auditoria
- [x] Front-end: cadastro, login, agendamento, minhas consultas, agenda do médico e painel do admin
- [x] Publicação do backend no Render e do front-end no GitHub Pages (validação funcional completa e dados de demonstração pendentes)

## Como rodar

### Backend

Requisitos: Java 21 ou superior.

```bash
cd backend
./mvnw spring-boot:run
```

No Windows, use `.\mvnw.cmd spring-boot:run`. A API sobe em `http://localhost:8080` com banco H2 em memória (os dados somem ao reiniciar).

Para testar a API localmente com dados fictícios, em outro terminal e com `ADMIN_EMAIL` e `ADMIN_SENHA` iguais aos da API:

```powershell
. .\scripts\preparar-teste.ps1
```

O script cria pacientes, médicos, horários e faz os logins. A documentação completa das rotas está em [`docs/api.md`](docs/api.md).

### Front-end

Instale a extensão **Live Server** no VS Code.

1. Abra a pasta `frontend` no VS Code.
2. Clique com o botão direito em `frontend/index.html`.
3. Selecione **Open with Live Server**.
4. O navegador abrirá o front-end, normalmente em `http://127.0.0.1:5500/frontend/index.html`.

O backend precisa estar em execução em `http://localhost:8080` para que o front-end consiga se comunicar com a API.

**Páginas disponíveis:**

- `index.html` (início, com saudação e logout)
- `login.html` (entrar)
- `cadastro.html` (criar conta de paciente, com o termo LGPD carregado da API)
- `agendar.html` (escolha de especialidade, médico, data e horário livre, com confirmação do agendamento; somente para pacientes)
- `consultas.html` (consultas do paciente, separadas em próximas e histórico, com cancelamento)
- `agenda.html` (agenda do médico: consultas aguardando conclusão, próximas e histórico, com o botão para concluir)
- `admin.html` (painel do administrador: cadastro de especialidades, médicos e horários de atendimento)

### Rodando tudo com Docker (API + PostgreSQL)

Requisitos: Docker Desktop em execução.

1. Copie o arquivo de exemplo e preencha os valores vazios (senha do banco, `JWT_SECRET` e senha do admin):

```powershell
Copy-Item .env.example .env
```

2. Suba a API e o banco:

```powershell
docker compose up --build -d
```

A API fica em `http://localhost:8080`, e o PostgreSQL **não** é exposto fora da rede interna do Docker. Os dados ficam em um volume e sobrevivem aos reinícios.

| Comando | O que faz |
|---|---|
| `docker compose logs api` | Mostra o log da API |
| `docker compose down` | Para tudo, **mantendo** os dados |
| `docker compose down -v` | Para tudo e **apaga** os dados |

O arquivo `.env` contém segredos e **nunca** deve ser enviado ao Git (já está no `.gitignore`).

### Variáveis de ambiente

| Variável | Obrigatória | Para quê |
|---|---|---|
| `JWT_SECRET` | Sim | Chave de assinatura dos tokens (mínimo de 32 caracteres) |
| `POSTGRES_DB` | Sim, no Docker | Nome do banco criado no PostgreSQL (definido em `.env.example`) |
| `POSTGRES_USER` | Sim, no Docker | Usuário do PostgreSQL (definido em `.env.example`) |
| `POSTGRES_PASSWORD` | Sim, no Docker | Senha do banco PostgreSQL do `docker-compose` |
| `ADMIN_EMAIL` | Não | E-mail do administrador inicial |
| `ADMIN_SENHA` | Não | Senha do administrador inicial (mínimo de 8 caracteres e no máximo 72 bytes em UTF-8) |
| `APP_CORS_ORIGENS` | Não | Origens do front-end permitidas pelo CORS, separadas por vírgula (padrão: `http://localhost:5500` e `http://127.0.0.1:5500`) |
| `AUDITORIA_MAXREGISTROS` | Não | Total máximo de registros de auditoria mantidos (padrão: `10000`); ao ultrapassar, os mais antigos são removidos |

No Docker, o `docker-compose.yml` monta automaticamente `SPRING_PROFILES_ACTIVE=postgres` e as variáveis `DB_URL`, `DB_USUARIO` e `DB_SENHA` a partir de `POSTGRES_DB`, `POSTGRES_USER` e `POSTGRES_PASSWORD`. O arquivo `.env.example` lista todas as variáveis usadas na execução local.

No PowerShell, defina-as na mesma janela em que vai rodar a API:

```powershell
$env:JWT_SECRET = "<um valor aleatório com 32 caracteres ou mais>"
$env:ADMIN_EMAIL = "<e-mail do admin>"
$env:ADMIN_SENHA = "<senha do admin>"
```

Nunca coloque esses valores no código nem no Git.

### Exemplo: cadastro de paciente

`POST /pacientes`

```json
{
  "nome": "Ana Teste",
  "email": "ana@teste.com",
  "senha": "Senha1234",
  "cpf": "98765432100",
  "telefone": "27999990000",
  "dataNascimento": "1998-03-10",
  "consentimentoLgpd": true,
  "termoVersao": "1.0",
  "termoHash": "c9e04ffe4c615e6ae40827792aa69ec9b647a0040dddd4912608ab70e93b6dea"
}
```

`consentimentoLgpd`, `termoVersao` e `termoHash` são obrigatórios. A versão e o hash oficiais devem ser obtidos em `GET /termo-lgpd` e enviados exatamente como retornados (o exemplo usa a versão vigente `1.0`).

Respostas: `201` (criado, com `termoVersao`, `termoHash` e `consentimentoEm` na resposta como prova do aceite), `400` (dados inválidos, consentimento não aceito ou versão/hash do termo inválidos) e `409` (e-mail ou CPF já cadastrado). O aceite também gera o registro de auditoria `CONSENTIMENTO_LGPD_REGISTRADO` na mesma transação do cadastro.

## API em produção

A API está publicada no Render em **https://nexamed-api.onrender.com** (HTTPS). A configuração do serviço, as variáveis de ambiente, os testes de produção e as limitações estão em [`docs/deploy.md`](docs/deploy.md).

> ⚠️ O serviço usa o plano gratuito do Render. A instância hiberna após inatividade (a primeira requisição pode demorar cerca de 50 segundos ou mais) e o banco PostgreSQL gratuito expira em 23/01/2027, sendo excluído se o plano não for atualizado. Use apenas dados fictícios.

## Testes

Para executar a suíte do backend:

```powershell
cd backend
.\mvnw.cmd test
```

No Linux/macOS, use `./mvnw test`. As regras de negócio cobertas, as classes de teste correspondentes e as limitações atuais estão documentadas em [`docs/testes.md`](docs/testes.md).

O GitHub Actions executa a suíte do backend automaticamente a cada Pull Request e a cada push na branch `main`, usando Java 21 (Temurin) e o Maven Wrapper. O workflow `CI` também constrói a imagem Docker da API sem publicá-la, e os relatórios do Surefire ficam disponíveis como artefato quando os testes falham. O workflow `Publicar front-end (GitHub Pages)` publica a pasta `frontend` a cada push na `main` que altere o front-end ou o próprio workflow, além de permitir execução manual (`workflow_dispatch`). Os detalhes estão em [`docs/testes.md`](docs/testes.md#integração-contínua-ci) e [`docs/deploy.md`](docs/deploy.md#front-end-no-github-pages).

## Documentação

- Desenho da API: [`docs/api.md`](docs/api.md)
- Segurança: em construção (`docs/seguranca.md`)

## Status

🚧 Em desenvolvimento até 31/12/2026