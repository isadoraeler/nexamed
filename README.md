# NexaMed 🏥

[![CI](https://github.com/isadoraeler/nexamed/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/isadoraeler/nexamed/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![Licença MIT](https://img.shields.io/badge/licen%C3%A7a-MIT-blue)

**Agendamento de consultas com foco em segurança de dados.**

> ⚠️ Projeto acadêmico e de portfólio. Todos os dados são fictícios.

**[▶ Ver a demonstração online](https://isadoraeler.github.io/nexamed/)** · [API](https://nexamed-api.onrender.com) · [Documentação da API](docs/api.md) · [Segurança](docs/seguranca.md)

O NexaMed é um sistema web de agendamento de consultas médicas com três perfis de acesso (paciente, médico e administrador). Ele aplica regras de negócio reais, como horários sem conflito e cancelamento com antecedência mínima, e trata a segurança como requisito: autenticação com JWT, senhas com hash, controle de acesso por perfil, log de auditoria e boas práticas de LGPD.

> A API roda no plano gratuito do Render: depois de 15 minutos parada, a primeira requisição leva cerca de 1 minuto para "acordar" o serviço (a tela avisa). O banco gratuito também expira 30 dias depois de criado, então a demonstração pode estar fora do ar. Detalhes em [`docs/deploy.md`](docs/deploy.md).

## Telas

<table>
  <tr>
    <td><b>Login</b><br><img src="docs/img/login.png" alt="Tela de login com campos de e-mail e senha" width="420"></td>
    <td><b>Cadastro com termo LGPD</b><br><img src="docs/img/cadastro.png" alt="Tela de cadastro de paciente com o termo de consentimento" width="420"></td>
  </tr>
  <tr>
    <td><b>Agendamento</b><br><img src="docs/img/agendar.png" alt="Tela de agendamento com horários livres e prévia da consulta" width="420"></td>
    <td><b>Minhas consultas</b><br><img src="docs/img/minhas-consultas.png" alt="Lista de consultas do paciente, com próximas e histórico" width="420"></td>
  </tr>
  <tr>
    <td><b>Agenda do médico</b><br><img src="docs/img/agenda-medico.png" alt="Agenda do médico com as consultas dos pacientes" width="420"></td>
    <td><b>Painel do administrador</b><br><img src="docs/img/painel-admin.png" alt="Painel do administrador com cadastro de especialidades, médicos e horários" width="420"></td>
  </tr>
</table>

## O que cada perfil faz

| Perfil | Funcionalidades |
|---|---|
| **Paciente** | Cria a conta aceitando o termo LGPD, escolhe especialidade, médico, data e horário livre, agenda, vê as próprias consultas e cancela com pelo menos 24 horas de antecedência |
| **Médico** | Vê a própria agenda (consultas aguardando conclusão, próximas e histórico) e conclui as consultas depois do horário de início |
| **Administrador** | Cadastra especialidades, médicos (com usuário e senha inicial) e horários de atendimento; consulta o log de auditoria pela API |

## Como funciona

```mermaid
flowchart LR
    N["Navegador"] -->|"carrega a página"| P["GitHub Pages<br/>HTML, CSS e JavaScript"]
    N -->|"HTTPS + token JWT"| A["API Spring Boot<br/>Render (Docker)"]
    A -->|"JDBC, rede interna"| B[("PostgreSQL<br/>Render")]
```

O front-end é estático e fala com a API por HTTPS. Cada requisição à API passa pelas camadas abaixo:

```mermaid
flowchart TB
    R["Requisição HTTP"] --> C["CORS<br/>(origens permitidas)"]
    C --> F["Filtro JWT<br/>(identifica o usuário)"]
    F --> S["Regras de acesso por perfil<br/>(401 e 403)"]
    S --> K["Controllers"]
    K --> V["Services<br/>(regras de negócio)"]
    V --> Q["Repositories (Spring Data JPA)"]
    Q --> D[("Banco de dados")]
    K -.-> L["Auditoria"]
```

Fluxo de um agendamento:

```mermaid
sequenceDiagram
    participant P as Paciente (navegador)
    participant A as API
    participant B as Banco
    P->>A: GET /medicos/{id}/horarios-disponiveis?data=...
    A->>B: horários do médico e consultas do dia
    A-->>P: horários livres
    P->>A: POST /consultas (token no cabeçalho)
    A->>B: bloqueia o médico e o paciente e confere conflitos
    A-->>P: 201 (ou 409 se alguém pegou o horário antes)
```

## Regras de negócio

| Área | Regra |
|---|---|
| Cadastro | O aceite do termo LGPD é obrigatório; e-mail e CPF são únicos; a senha é salva apenas como hash |
| Horários de atendimento | O início deve ser anterior ao fim; horários do mesmo médico no mesmo dia não podem se sobrepor (horários que apenas encostam são permitidos) |
| Agendamento | Só pacientes agendam; o horário deve ser futuro, estar dentro do atendimento do médico e na grade de horários; a duração vem da especialidade |
| Conflitos | O médico não pode ter duas consultas sobrepostas, e o paciente também não (mesmo com médicos diferentes) |
| Cancelamento | Só o paciente dono, com no mínimo 24 horas de antecedência, e só de consultas agendadas; o horário volta a ficar livre |
| Conclusão | Só o médico dono, depois do horário de início, e só de consultas agendadas |
| Privacidade | Cada pessoa vê apenas as próprias consultas; o médico vê o nome do paciente, nunca o CPF |

## Segurança em resumo

- Senhas com **BCrypt**; login com **JWT** (expira em 60 minutos); mensagem **genérica** para e-mail ou senha inválidos
- **Controle de acesso por perfil** (401 e 403), coberto por testes automatizados
- **CPF mascarado** nas respostas e **nenhuma senha, token ou CPF** nos logs
- **Log de auditoria** (login, agendamento, cancelamento e conclusão), sem dados sensíveis
- Segredos apenas em **variáveis de ambiente**; CORS com lista fechada de origens
- Limite de tentativas de login por IP e e-mail
- Registro do aceite do termo LGPD, com a versão aceita
- Contêiner da API sem privilégios de root; banco **não exposto** fora da rede interna
- Dependabot, varredura de segredos e CI a cada Pull Request

## Tecnologias

| Camada | Tecnologias |
|---|---|
| Backend | Java 21, Spring Boot, Spring Security, Spring Data JPA, Bean Validation |
| Banco | PostgreSQL (produção e Docker) e H2 em memória (desenvolvimento e testes) |
| Front-end | HTML, CSS e JavaScript puro |
| Testes | JUnit 5, Mockito, MockMvc |
| Infraestrutura | Docker e docker-compose, GitHub Actions (CI e publicação), GitHub Pages, Render |

## Como rodar

### API (desenvolvimento, com H2 em memória)
Requisitos: Java 21 ou superior. Defina as variáveis de ambiente na mesma janela em que vai rodar a API.

**PowerShell**
```powershell
cd backend
$env:JWT_SECRET = -join ((48..57)+(65..90)+(97..122) | Get-Random -Count 48 | ForEach-Object {[char]$_})
$env:ADMIN_EMAIL = "admin@nexamed.local"
$env:ADMIN_SENHA = "<uma senha de 8 a 72 caracteres>"
.\mvnw.cmd spring-boot:run
```
**Linux e macOS**
```bash
cd backend
export JWT_SECRET="$(openssl rand -hex 24)"
export ADMIN_EMAIL="admin@nexamed.local"
export ADMIN_SENHA="<uma senha de 8 a 72 caracteres>"
./mvnw spring-boot:run
```
A API sobe em `http://localhost:8080`. Os dados ficam em memória e somem ao reiniciar.

### Variáveis de ambiente

| Variável | Obrigatória | Para quê |
|---|---|---|
| `JWT_SECRET` | Sim | Chave de assinatura dos tokens (mínimo de 32 caracteres) |
| `ADMIN_EMAIL` | Não | E-mail do administrador inicial |
| `ADMIN_SENHA` | Não | Senha do administrador inicial (mínimo de 8 caracteres e no máximo 72 bytes em UTF-8) |
| `APP_CORS_ORIGENS` | Não | Origens do front-end permitidas, separadas por vírgula (padrão: `http://localhost:5500` e `http://127.0.0.1:5500`) |
| `POSTGRES_DB` | Sim, no Docker | Nome do banco criado no PostgreSQL (definido em `.env.example`) |
| `POSTGRES_USER` | Sim, no Docker | Usuário do PostgreSQL (definido em `.env.example`) |
| `POSTGRES_PASSWORD` | Sim, no Docker | Senha do banco do `docker-compose` |
| `AUDITORIA_MAXREGISTROS` | Não | Total máximo de registros de auditoria mantidos (padrão: `10000`); ao ultrapassar, os mais antigos são removidos |

### Front-end
Com a API rodando, em outro terminal:
```bash
cd frontend
python -m http.server 5500
```
Abra `http://localhost:5500`. No VS Code, também funciona com a extensão **Live Server**. O front-end usa a API local quando aberto em `localhost` e a API de produção quando aberto no GitHub Pages (`frontend/js/config.js`).

### Dados de teste (somente ambiente local)
Com a API rodando e `ADMIN_EMAIL` e `ADMIN_SENHA` definidos, em outro terminal:
```powershell
. .\scripts\preparar-teste.ps1
```

| Perfil | E-mail | Senha |
|---|---|---|
| Paciente | `ana@teste.com`, `bruno@teste.com` | `Senha1234` |
| Médico | `carlos@nexamed.local`, `marta@nexamed.local` | `Medico1234` |
| Administrador | o definido em `ADMIN_EMAIL` | o definido em `ADMIN_SENHA` |

Essas senhas são públicas e valem **só para testes locais**. Em produção não há credenciais publicadas.

### Docker (API + PostgreSQL)
Requisitos: Docker Desktop em execução.
```powershell
Copy-Item .env.example .env   # preencha os valores vazios do .env
docker compose up --build -d
```
A API fica em `http://localhost:8080`, o banco **não** é exposto fora do Docker e os dados ficam em um volume.

| Comando | O que faz |
|---|---|
| `docker compose logs api` | Mostra o log da API |
| `docker compose down` | Para tudo, mantendo os dados |
| `docker compose down -v` | Para tudo e apaga os dados |

O arquivo `.env` contém segredos e nunca vai para o Git (está no `.gitignore`).

## Testes e integração contínua

```bash
cd backend
./mvnw test
```
Os testes cobrem as regras de negócio, a segurança de acesso (401 e 403) e a configuração de CORS. A cada Pull Request e a cada push na `main`, o GitHub Actions executa a suíte (Java 21). O que está testado, e o que não está, é descrito em [`docs/testes.md`](docs/testes.md).

## Documentação

| Documento | Conteúdo |
|---|---|
| [`docs/api.md`](docs/api.md) | Todas as rotas, perfis, status e formato dos erros |
| [`docs/seguranca.md`](docs/seguranca.md) | Checklist do OWASP Top 10, LGPD, limitações e modelo de ameaças |
| [SECURITY.md](SECURITY.md) | Como reportar uma vulnerabilidade |
| [`docs/testes.md`](docs/testes.md) | Regras de negócio cobertas pelos testes e limitações |
| [`docs/deploy.md`](docs/deploy.md) | Deploy no Render e no GitHub Pages |

## Estrutura do projeto

```
nexamed/
├── backend/            API Spring Boot (código, testes e Dockerfile)
├── frontend/           Páginas HTML, CSS e JavaScript
├── docs/               Documentação e imagens
├── scripts/            Scripts de apoio (dados de teste locais)
├── .github/            CI, publicação do front-end e Dependabot
└── docker-compose.yml  API + PostgreSQL
```

## O que cada disciplina aplicou no projeto

| Disciplina | No NexaMed |
|---|---|
| Programação Orientada a Objetos II | Camadas, regras de negócio nos serviços e nas entidades, tratamento padronizado de erros |
| Programação Avançada para Web | API REST, front-end em JavaScript puro, CORS, sessão no navegador |
| Teste de Software | Testes unitários com Mockito, testes de integração e de segurança com MockMvc |
| Cloud Computing | Docker, docker-compose, GitHub Actions, deploy no Render e no GitHub Pages |
| Cybersecurity | JWT, BCrypt, controle de acesso, auditoria, LGPD, OWASP Top 10 |
| Laboratório de Engenharia de Software | Issues, quadro Kanban, branches, Pull Requests e documentação |

## Limitações e próximos passos

- Não há troca nem recuperação de senha, verificação de e-mail ou autenticação em dois fatores
- O token JWT não pode ser revogado antes de expirar e fica no `sessionStorage` do navegador
- Pedidos de eliminação de dados (LGPD) ainda não são automatizados
- Não há monitoramento nem alertas; o esquema do banco é criado com `ddl-auto=update` (um sistema real usaria migrações versionadas, como Flyway)
- O front-end é testado manualmente, sem testes automatizados de interface
- Veja a lista completa em [`docs/seguranca.md`](docs/seguranca.md)

## Licença

Distribuído sob a licença MIT. Veja o arquivo [`LICENSE`](LICENSE).
