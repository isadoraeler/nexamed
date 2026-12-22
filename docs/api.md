# Documentação da API

Base local: `http://localhost:8080`. Todas as rotas, exceto as marcadas como públicas, exigem o cabeçalho `Authorization: Bearer <token>`.

| Método | Rota | Quem acessa | Sucesso | Erros |
|---|---|---|---|---|
| POST | /pacientes | público | 201 | 400, 409 |
| POST | /login | público | 200 | 400, 401, 429 |
| GET | /termo-lgpd | público | 200 | |
| GET | /termo-lgpd/{versao} | público | 200 | 404 |
| GET | /me | logado | 200 | 401 |
| GET | /especialidades | logado | 200 | 401 |
| POST | /especialidades | ADMIN | 201 | 400, 401, 403, 409 |
| PUT | /especialidades/{id} | ADMIN | 200 | 400, 401, 403, 404, 409 |
| POST | /medicos | ADMIN | 201 | 400, 401, 403, 404, 409 |
| GET | /medicos?especialidadeId= | logado | 200 | 401, 404 |
| POST | /medicos/{id}/horarios | ADMIN | 201 | 400, 401, 403, 404, 409 |
| GET | /medicos/{id}/horarios | logado | 200 | 401, 404 |
| GET | /medicos/{id}/horarios-disponiveis?data= | logado | 200 | 400, 401, 404 |
| POST | /consultas | PACIENTE | 201 | 400, 401, 403, 404, 409 |
| GET | /consultas?status= | PACIENTE, MEDICO | 200 | 400, 401, 403 |
| PATCH | /consultas/{id}/cancelar | PACIENTE | 200 | 401, 403, 404, 409 |
| PATCH | /consultas/{id}/concluir | MEDICO | 200 | 401, 403, 404, 409 |
| GET | /auditoria?acao= | ADMIN | 200 | 400, 401, 403 |

## Legenda dos status

- 200 OK, 201 criado
- 400 dados inválidos, 401 sem login, 403 sem permissão
- 404 não encontrado, 409 conflito (ex.: horário já ocupado), 429 tentativas de login em excesso

## Autenticação

### POST /login

Rota pública. Autentica o usuário com e-mail e senha e devolve um token JWT.

**Requisição**

```json
{
  "email": "ana@teste.com",
  "senha": "Senha1234"
}
```

**Resposta 200**

```json
{
  "token": "<token JWT>",
  "tipo": "Bearer",
  "expiraEmMinutos": 60
}
```

**Erros**

| Status | Quando | Mensagem |
|---|---|---|
| 400 | E-mail inválido ou acima de 255 caracteres, campo em branco ou senha acima de 72 bytes (UTF-8) | Lista de erros por campo |
| 401 | E-mail inexistente ou senha errada | `Credenciais inválidas` (a mesma nos dois casos) |
| 429 | Bloqueio definitivo por falhas confirmadas | `Muitas tentativas de login. Tente novamente em X segundos.` (ou `1 segundo`) e cabeçalho `Retry-After` com os segundos inteiros de espera, arredondados para cima |
| 429 | Capacidade temporariamente ocupada por logins em andamento | `Muitas tentativas de login em andamento. Tente novamente em instantes.`, sem cabeçalho `Retry-After` |

O limite de tentativas é aplicado por combinação de IP e e-mail normalizado (5 falhas em 15 minutos) e também por IP (20 falhas em 15 minutos). Ao atingir o limite, a combinação ou o IP fica bloqueado por 15 minutos. Se houver bloqueio definitivo em qualquer uma das duas dimensões (IP ou IP + e-mail), a resposta é a de bloqueio definitivo com `Retry-After`, mesmo que a outra dimensão esteja temporariamente ocupada. Enquanto as vagas de um limite estiverem apenas ocupadas por reservas de login em andamento, sem falhas confirmadas suficientes para o bloqueio e sem bloqueio definitivo na outra dimensão, a resposta é 429 sem `Retry-After`, pois ainda não existe um tempo de espera definido; quando uma reserva é liberada, a próxima tentativa pode prosseguir. Um login bem-sucedido limpa as falhas da combinação de IP e e-mail, mas não zera o contador agregado do IP. Requisições bloqueadas com 429 não chegam à autenticação nem geram novos registros de auditoria.

### Como usar o token

Envie o token no cabeçalho de cada requisição às rotas protegidas:

```text
Authorization: Bearer <token>
```

Exemplo no PowerShell:

```powershell
$resposta = Invoke-RestMethod -Method Post -Uri http://localhost:8080/login `
  -ContentType "application/json" `
  -Body '{"email":"ana@teste.com","senha":"Senha1234"}'

$cabecalho = @{ Authorization = "Bearer $($resposta.token)" }
```

### Detalhes de segurança

- O token expira em 60 minutos; depois disso, é preciso fazer login de novo.
- O token carrega apenas o e-mail e o perfil. Nunca há senha ou CPF dentro dele.
- A resposta 401 é a mesma para e-mail inexistente e para senha errada, para não revelar quais e-mails estão cadastrados.
- A validação do token nas demais rotas será documentada junto com o filtro JWT.

## Cadastro de pacientes

### POST /pacientes

Rota pública. Cadastra um novo paciente (usuário com perfil PACIENTE). A senha é salva apenas como hash BCrypt. O aceite explícito do termo LGPD é obrigatório, junto com a versão e o hash oficiais obtidos em `GET /termo-lgpd`.

**Requisição**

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

**Regras de validação**

- `nome`, `email`, `telefone` e `dataNascimento` são obrigatórios; o e-mail deve ser válido
- `nome`, `email` e `telefone` têm no máximo 255 caracteres; e-mails acima desse limite recebem 400 com erro no campo, sem chegar ao serviço
- `senha`: mínimo de 8 caracteres e no máximo 72 bytes em UTF-8 (limite do BCrypt)
- `cpf`: 11 dígitos, somente números
- `dataNascimento`: data no passado
- `consentimentoLgpd`: precisa ser `true`
- `termoVersao` e `termoHash`: obrigatórios e precisam corresponder ao termo vigente; devem ser copiados exatamente de `GET /termo-lgpd`

**Resposta 201**

```json
{
  "id": 1,
  "nome": "Ana Teste",
  "email": "ana@teste.com",
  "cpf": "***.654.321-**",
  "termoVersao": "1.0",
  "termoHash": "c9e04ffe4c615e6ae40827792aa69ec9b647a0040dddd4912608ab70e93b6dea",
  "consentimentoEm": "2026-12-05T13:00:00Z"
}
```

O CPF é devolvido mascarado, e a senha nunca é devolvida. A resposta também devolve a prova do consentimento: versão e hash do termo aceitos e o instante (`Instant`, em UTC) em que o aceite foi registrado.

O cadastro, o paciente e o registro de auditoria `CONSENTIMENTO_LGPD_REGISTRADO` (com versão, hash e instante do consentimento no detalhe) são gravados na mesma transação. Se a auditoria falhar, o cadastro é desfeito por completo.

**Erros**

| Status | Quando | Mensagem |
|---|---|---|
| 400 | Dados inválidos, incluindo `consentimentoLgpd` falso ou `termoVersao`/`termoHash` ausentes ou vazios | `Dados inválidos`, com a lista de erros por campo |
| 400 | Versão ou hash informado não corresponde ao termo vigente | `Versão ou hash do termo não corresponde ao termo vigente. Informe o hash do termo vigente.` |
| 409 | E-mail ou CPF já cadastrado | `Já existe um cadastro com este e-mail` ou `Já existe um cadastro com este CPF` |

### GET /me

Rota protegida (qualquer usuário logado). Devolve os dados de quem está autenticado.

**Requisição**

```text
GET /me
Authorization: Bearer <token>
```

**Resposta 200**

```json
{
  "nome": "Ana Teste",
  "email": "ana@teste.com",
  "perfil": "PACIENTE"
}
```

**Erros**

| Status | Quando |
|---|---|
| 401 | Token ausente, inválido, adulterado ou expirado |

### Como a API valida o token

- Um filtro lê o cabeçalho `Authorization: Bearer <token>` em toda requisição
- Confere a assinatura e a validade do token e busca o usuário no banco
- O perfil usado nas permissões vem do banco, não do token
- Sem token válido, as rotas protegidas respondem 401; apenas `POST /pacientes` e `POST /login` são públicas

### Perfis e permissões

- `PACIENTE`, `MEDICO` e `ADMIN`: o perfil vem do banco a cada requisição
- **401**: token ausente, inválido ou expirado (a API não sabe quem é)
- **403**: usuário autenticado, mas sem permissão para a rota
- O primeiro ADMIN é criado na inicialização, só se `ADMIN_EMAIL` e `ADMIN_SENHA` estiverem definidas (senha com pelo menos 8 caracteres e no máximo 72 bytes em UTF-8)

## Especialidades

### GET /especialidades

Rota protegida (qualquer usuário logado). Lista as especialidades em ordem alfabética.

**Resposta 200**

```json
[
  { "id": 1, "nome": "Cardiologia", "duracaoMinutos": 50 },
  { "id": 2, "nome": "Clinico Geral", "duracaoMinutos": 30 }
]
```

### POST /especialidades

Somente ADMIN. Cria uma especialidade.

**Requisição**

```json
{ "nome": "Cardiologia", "duracaoMinutos": 45 }
```

**Resposta 201**: a especialidade criada, com `id`.

### PUT /especialidades/{id}

Somente ADMIN. Altera nome e duração da especialidade.

**Regras**

- `nome`: obrigatório, até 100 caracteres; único sem diferenciar maiúsculas
- `duracaoMinutos`: entre 5 e 480
- Não existe exclusão de especialidade, para preservar os vínculos com médicos e consultas

**Erros**

| Status | Quando |
|---|---|
| 400 | Dados inválidos |
| 401 | Token ausente, inválido ou expirado |
| 403 | Usuário sem perfil ADMIN |
| 404 | Especialidade inexistente (PUT) |
| 409 | Já existe uma especialidade com este nome |

## Médicos

### POST /medicos

Somente ADMIN. Cadastra um médico: cria o usuário (perfil MEDICO, senha em hash BCrypt) e o médico, vinculado a uma especialidade. Se algo falhar, nada é salvo.

**Requisição**

```json
{
  "nome": "Dr. Carlos Teste",
  "email": "carlos@nexamed.local",
  "senha": "Medico1234",
  "crm": "123456/ES",
  "especialidadeId": 1
}
```

**Regras**

- `crm` no formato `123456/ES` (de 4 a 7 dígitos, barra e a sigla do estado)
- `senha`: mínimo de 8 caracteres e no máximo 72 bytes em UTF-8 (limite do BCrypt)
- E-mail e CRM únicos

**Resposta 201**

```json
{
  "id": 1,
  "nome": "Dr. Carlos Teste",
  "email": "carlos@nexamed.local",
  "crm": "123456/ES",
  "especialidade": "Cardiologia"
}
```

### GET /medicos?especialidadeId=

Qualquer usuário logado. Lista os médicos em ordem alfabética; o filtro `especialidadeId` é opcional. Por privacidade, a resposta **não** traz o e-mail.

**Resposta 200**

```json
[
  { "id": 1, "nome": "Dr. Carlos Teste", "crm": "123456/ES", "especialidade": "Cardiologia" }
]
```

**Erros**

| Status | Quando |
|---|---|
| 400 | Dados inválidos (POST) |
| 401 | Token ausente, inválido ou expirado |
| 403 | Usuário sem perfil ADMIN (POST) |
| 404 | Especialidade inexistente |
| 409 | E-mail ou CRM já cadastrado (POST) |

## Horários de atendimento

### POST /medicos/{id}/horarios

Somente ADMIN. Cadastra um horário em que o médico atende em um dia da semana.

**Requisição**

```json
{
  "diaSemana": "MONDAY",
  "horaInicio": "08:00",
  "horaFim": "12:00"
}
```

**Regras**

- `diaSemana`: `MONDAY`, `TUESDAY`, `WEDNESDAY`, `THURSDAY`, `FRIDAY`, `SATURDAY` ou `SUNDAY`
- `horaInicio` deve ser anterior a `horaFim`
- Não pode sobrepor outro horário do mesmo médico no mesmo dia; horários que apenas encostam (08:00–12:00 e 12:00–14:00) são permitidos

**Resposta 201**

```json
{
  "id": 4,
  "medicoId": 1,
  "diaSemana": "THURSDAY",
  "horaInicio": "08:00:00",
  "horaFim": "12:00:00"
}
```

### GET /medicos/{id}/horarios

Qualquer usuário logado. Lista os horários do médico, ordenados de segunda a domingo e por hora de início.

**Erros**

| Status | Quando |
|---|---|
| 400 | Dados inválidos, dia inexistente ou hora de início não anterior à de fim |
| 401 | Token ausente, inválido ou expirado |
| 403 | Usuário sem perfil ADMIN (POST) |
| 404 | Médico inexistente |
| 409 | O horário se sobrepõe a outro do mesmo médico no mesmo dia |

## Horários disponíveis

### GET /medicos/{id}/horarios-disponiveis?data=AAAA-MM-DD

Qualquer usuário logado. Lista os horários livres do médico em uma data.

**Como é calculado**

1. Usa os horários de atendimento do médico no dia da semana da data
2. Divide cada período em consultas seguidas, com a duração da especialidade; só entram os horários que cabem inteiros no período
3. Remove os horários que conflitam com consultas AGENDADAS (consultas canceladas liberam o horário)
4. Se a data for hoje, remove os horários que já começaram (fuso de Brasília)

**Exemplo de resposta 200** (especialidade de 45 minutos, atendimento das 08:00 às 12:00)

```json
{
  "medicoId": 1,
  "data": "2026-12-07",
  "duracaoMinutos": 45,
  "horarios": [
    { "inicio": "08:00", "fim": "08:45" },
    { "inicio": "08:45", "fim": "09:30" },
    { "inicio": "09:30", "fim": "10:15" },
    { "inicio": "10:15", "fim": "11:00" },
    { "inicio": "11:00", "fim": "11:45" }
  ]
}
```

Dia sem atendimento devolve `horarios` vazio.

**Erros**

| Status | Quando |
|---|---|
| 400 | Data ausente, em formato inválido ou no passado |
| 401 | Token ausente, inválido ou expirado |
| 404 | Médico inexistente |

## Consultas

### POST /consultas

Somente PACIENTE. Agenda uma consulta com um médico. O paciente é identificado pelo token (não é enviado no corpo) e a duração vem da especialidade do médico.

**Requisição**

```json
{
  "medicoId": 1,
  "dataHoraInicio": "2026-12-07T09:30:00-03:00"
}
```

**Regras**

- `dataHoraInicio` deve ser ISO 8601 com offset correspondente a `America/Sao_Paulo` (por exemplo, `-03:00`); ausência, formato inválido ou outro offset retornam 400
- O horário deve ser futuro e coincidir com um dos horários livres do médico (`GET /medicos/{id}/horarios-disponiveis`)
- Não pode sobrepor outra consulta AGENDADA do médico; consultas que apenas encostam são permitidas
- O paciente não pode ter duas consultas AGENDADAS que se sobreponham (409), mesmo com médicos diferentes
- Para evitar que dois pacientes marquem o mesmo horário ao mesmo tempo, o agendamento bloqueia os registros do paciente e do médico durante a operação
- O agendamento e o registro de auditoria `CONSULTA_AGENDADA` são gravados na mesma transação: se a auditoria falhar, nenhuma consulta é persistida

**Resposta 201**

```json
{
  "id": 1,
  "medicoId": 1,
  "medico": "Dr. Carlos Teste",
  "especialidade": "Cardiologia",
  "paciente": "Ana Teste",
  "dataHoraInicio": "2026-12-07T09:30:00-03:00",
  "dataHoraFim": "2026-12-07T10:15:00-03:00",
  "status": "AGENDADA"
}
```

**Erros**

| Status | Quando |
|---|---|
| 400 | Campos ausentes ou inválidos, horário no passado, fora do atendimento ou fora da grade de horários |
| 401 | Token ausente, inválido ou expirado |
| 403 | Usuário sem perfil PACIENTE |
| 404 | Médico inexistente |
| 409 | O horário conflita com outra consulta do médico ou com outra consulta AGENDADA do paciente |

### GET /consultas?status=

Somente PACIENTE e MEDICO. O paciente vê apenas as próprias consultas e o médico apenas as dele; o administrador recebe 403. Ordenadas por data e hora de início. O filtro `status` é opcional (`AGENDADA`, `CANCELADA` ou `CONCLUIDA`).

**Resposta 200**

```json
[
  {
    "id": 1,
    "medicoId": 1,
    "medico": "Dr. Carlos Teste",
    "especialidade": "Cardiologia",
    "paciente": "Ana Teste",
    "dataHoraInicio": "2026-12-14T09:30:00-03:00",
    "dataHoraFim": "2026-12-14T10:15:00-03:00",
    "status": "AGENDADA"
  }
]
```

Por privacidade, a resposta traz o nome do paciente, mas nunca o CPF.

| Status | Quando |
|---|---|
| 400 | Valor inválido em `status` |
| 401 | Token ausente, inválido ou expirado |
| 403 | Usuário sem perfil PACIENTE ou MEDICO |


### PATCH /consultas/{id}/cancelar
Somente PACIENTE, e apenas para as próprias consultas. Muda o status para `CANCELADA` (a consulta não é apagada) e libera o horário para novos agendamentos.

**Regras**
- Só consultas `AGENDADA` podem ser canceladas
- O cancelamento exige no mínimo 24 horas de antecedência (exatamente 24 horas ainda é permitido)
- Consulta de outra pessoa ou inexistente responde 404, sem revelar que ela existe
- A linha da consulta é bloqueada durante a transição; requisições simultâneas de cancelamento resultam em uma única mudança de estado e um único registro de auditoria (as demais recebem 409)
- O cancelamento e o registro de auditoria `CONSULTA_CANCELADA` ocorrem na mesma transação; se a auditoria falhar, o status volta a `AGENDADA`

### PATCH /consultas/{id}/concluir
Somente MEDICO, e apenas para as consultas dele. Muda o status para `CONCLUIDA`.

**Regras**
- Só consultas `AGENDADA` podem ser concluídas
- Só é possível concluir depois do horário de início
- A linha da consulta é bloqueada durante a transição; conclusões simultâneas resultam em uma única mudança de estado e um único registro de auditoria (as demais recebem 409)
- A conclusão e o registro de auditoria `CONSULTA_CONCLUIDA` ocorrem na mesma transação; se a auditoria falhar, o status volta a `AGENDADA`

**Resposta 200** (nos dois casos): a consulta atualizada, no mesmo formato do `GET /consultas`.

| Status | Quando |
|---|---|
| 401 | Token ausente, inválido ou expirado |
| 403 | Perfil sem permissão para a ação |
| 404 | Consulta inexistente ou de outra pessoa |
| 409 | Consulta que não está agendada (inclusive em transição simultânea), cancelamento com menos de 24h ou conclusão antes do início |

## Auditoria

### GET /auditoria?acao=
Somente ADMIN. Lista os últimos 100 registros de auditoria, do mais recente para o mais antigo. O filtro `acao` é opcional.

**Ações registradas**
| Ação | Quando |
|---|---|
| `LOGIN_SUCESSO` | Login válido |
| `LOGIN_FALHA` | Login com e-mail ou senha inválidos (registra o e-mail informado, nunca a senha) |
| `CONSULTA_AGENDADA` | Paciente agenda uma consulta |
| `CONSULTA_CANCELADA` | Paciente cancela uma consulta |
| `CONSULTA_CONCLUIDA` | Médico conclui uma consulta |
| `CONSENTIMENTO_LGPD_REGISTRADO` | Paciente aceita o termo LGPD no cadastro (o detalhe guarda a versão, o hash e o instante do consentimento) |

Ações que falham (por exemplo, um conflito de horário) não são registradas, exceto o login. Agendamento, cancelamento, conclusão e consentimento LGPD gravam a auditoria na mesma transação da operação de negócio: se o registro de auditoria falhar, a operação é desfeita.

**Resposta 200**
```json
[
  {
    "id": 7,
    "usuario": "ana@teste.com",
    "acao": "CONSULTA_AGENDADA",
    "detalhe": "consultaId=1",
    "dataHora": "2026-12-09T10:15:00"
  }
]
```

**Privacidade e integridade**
- O log guarda apenas o e-mail, a ação, o identificador da consulta (ou versão/hash/instante do termo no consentimento) e a data/hora: nunca senha, token ou CPF
- Os campos `usuario` e `detalhe` são limitados a 255 caracteres e truncados defensivamente antes de persistir
- Os registros são somente de acréscimo: não há rota para editar ou apagar
- Retenção: a propriedade `auditoria.max-registros` (padrão `10000`) limita o total de registros; ao ultrapassar o limite, os mais antigos são removidos na mesma transação do novo registro

| Status | Quando |
|---|---|
| 400 | Valor inválido em `acao` |
| 401 | Token ausente, inválido ou expirado |
| 403 | Usuário sem perfil ADMIN |


## Formato dos erros

Erros devolvem um JSON com a chave `mensagem`:

```json
{ "mensagem": "Já existe um cadastro com este e-mail" }
```

Erros de validação de campos (400) trazem também a lista por campo:

```json
{
  "mensagem": "Dados inválidos",
  "erros": { "senha": "A senha deve ter no máximo 72 bytes (UTF-8)" }
}
```

| Status | Significado |
|---|---|
| 400 | Dados inválidos: campos, formato de data, corpo da requisição, parâmetro ausente ou valor fora do esperado |
| 401 | Não autenticado: token ausente, inválido, adulterado ou expirado, ou credenciais inválidas no login |
| 403 | Autenticado, mas sem permissão para a rota |
| 404 | Recurso inexistente (ou de outra pessoa, quando revelar a existência seria um vazamento) |
| 409 | Conflito: dado já cadastrado, horário ocupado ou estado que não permite a ação |

## Termo LGPD

### GET /termo-lgpd

Rota pública. Devolve o termo de consentimento vigente que o paciente deve aceitar no cadastro, com a versão, o texto oficial e o hash SHA-256 usados para validar o aceite.

```json
{
  "versao": "1.0",
  "titulo": "Termo de consentimento para tratamento de dados pessoais",
  "texto": "...",
  "atualizadoEm": "2026-12-19",
  "hash": "c9e04ffe4c615e6ae40827792aa69ec9b647a0040dddd4912608ab70e93b6dea"
}
```

No `POST /pacientes`, envie `consentimentoLgpd: true`, `termoVersao` com o valor de `versao` e `termoHash` com o valor de `hash`, exatamente como retornados por esta rota.

`atualizadoEm` é a data de publicação da versão do termo. Para a versão `1.0`, essa data é `2026-12-19`; ela não varia com a data atual do servidor nem entre chamadas e só muda quando uma nova versão do termo for publicada. `hash` é o SHA-256 do `texto` oficial.

O sistema persiste o aceite explícito no paciente (`termoVersao`, `termoHash` e `consentimentoEm`), devolve esses dados na resposta `201` do cadastro e registra o evento `CONSENTIMENTO_LGPD_REGISTRADO` na auditoria, na mesma transação. O texto do termo é de portfólio e deve ser revisado por um profissional de direito antes de qualquer uso real.

### GET /termo-lgpd/{versao}

Rota pública. Devolve uma versão específica do termo no mesmo formato de `GET /termo-lgpd`. Hoje existe a versão `1.0`; versões desconhecidas respondem 404 com `Versão do termo não encontrada`.

O histórico de termos é append-only: quando uma nova versão for publicada, o texto e o hash anteriores continuam disponíveis para comprovar a integridade do consentimento registrado no paciente contra a versão efetivamente aceita. O cadastro sempre exige a versão vigente.


## CORS

A API aceita chamadas de navegador apenas das origens configuradas em `app.cors.origens` (variável de ambiente `APP_CORS_ORIGENS`). Por padrão: `http://localhost:5500` e `http://127.0.0.1:5500`.

- Métodos permitidos: `GET`, `POST`, `PUT`, `PATCH` e `OPTIONS`
- Cabeçalhos permitidos: `Authorization` e `Content-Type`
- Não há uso de cookies: a autenticação é feita pelo cabeçalho `Authorization`
- Origens não listadas recebem 403 na verificação prévia (*preflight*)
- Nunca é usado o coringa `*`


## Painel do administrador (front-end)

A página `admin.html` usa as rotas já documentadas, apenas para o perfil ADMIN: `POST /especialidades`, `POST /medicos` e `POST /medicos/{id}/horarios`, além de `GET /especialidades`, `GET /medicos` e `GET /medicos/{id}/horarios` para preencher as listas.

A restrição de acesso é garantida pela API (403 para quem não é ADMIN); a página apenas esconde os formulários de quem não tem o perfil.