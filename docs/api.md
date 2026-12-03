# Desenho da API

| Método | Rota | Quem acessa | Sucesso | Erros |
|---|---|---|---|---|
| POST | /pacientes | público | 201 | 400, 409 |
| POST | /login | público | 200 | 400, 401 |
| GET | /especialidades | logado | 200 | 401 |
| POST | /medicos | ADMIN | 201 | 400, 401, 403, 404, 409 |
| GET | /medicos?especialidadeId= | logado | 200 | 401, 404 |
| POST | /medicos/{id}/horarios | ADMIN | 201 | 400, 401, 403, 404, 409 |
| GET | /medicos/{id}/horarios | logado | 200 | 401, 404 |
| GET | /medicos/{id}/horarios-disponiveis?data= | logado | 200 | 401, 404 |
| POST | /consultas | PACIENTE | 201 | 400, 403, 409 |
| GET | /consultas | logado (só as suas) | 200 | 401 |
| PATCH | /consultas/{id}/cancelar | PACIENTE | 200 | 403, 409 |
| PATCH | /consultas/{id}/concluir | MEDICO | 200 | 403, 404 |
| GET | /me | logado | 200 | 401 |
| GET | /admin/ping | ADMIN | 200 | 401, 403 |
| POST | /especialidades | ADMIN | 201 | 400, 401, 403, 409 |
| PUT | /especialidades/{id} | ADMIN | 200 | 400, 401, 403, 404, 409 |

## Legenda dos status
- 200 OK, 201 criado
- 400 dados inválidos, 401 sem login, 403 sem permissão
- 404 não encontrado, 409 conflito (ex.: horário já ocupado)

## Horários de atendimento

Os horários são cadastrados e consultados dentro do recurso do médico. Cada horário pertence a um médico e a um dia da semana.

### POST /medicos/{id}/horarios

Somente ADMIN. Cadastra um horário de atendimento para o médico informado na rota.

**Requisição**

```json
{
  "diaSemana": "MONDAY",
  "horaInicio": "08:00",
  "horaFim": "12:00"
}
```

**Regras de validação**
- `diaSemana`: obrigatório; utiliza os nomes em inglês do padrão Java (`MONDAY`, `TUESDAY`, `WEDNESDAY`, `THURSDAY`, `FRIDAY`, `SATURDAY`, `SUNDAY`).
- `horaInicio`: obrigatório.
- `horaFim`: obrigatório e deve ser posterior à hora de início.
- O médico informado na rota precisa existir.
- Não são permitidos horários que se sobreponham a outros horários do mesmo médico no mesmo dia.
- Horários consecutivos são permitidos. Por exemplo, 08:00–12:00 e 12:00–14:00 podem coexistir.
- O mesmo intervalo pode ser cadastrado em dias diferentes.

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

**Erros**

| Status | Quando |
|---|---|
| 400 | Dados inválidos, dia da semana inválido ou hora de início igual ou posterior à hora de fim |
| 401 | Token ausente, inválido ou expirado |
| 403 | Usuário sem perfil ADMIN |
| 404 | Médico inexistente |
| 409 | Horário se sobrepõe a outro horário do mesmo médico no mesmo dia |

### GET /medicos/{id}/horarios

Rota protegida (qualquer usuário logado). Lista os horários de atendimento do médico informado.

**Resposta 200**

```json
[
  {
    "id": 2,
    "medicoId": 1,
    "diaSemana": "MONDAY",
    "horaInicio": "11:00:00",
    "horaFim": "13:00:00"
  },
  {
    "id": 1,
    "medicoId": 1,
    "diaSemana": "MONDAY",
    "horaInicio": "14:00:00",
    "horaFim": "18:00:00"
  }
]
```

Os horários são apresentados em ordem crescente de dia da semana (segunda a domingo) e, dentro de cada dia, por hora de início.

**Erros**

| Status | Quando |
|---|---|
| 401 | Token ausente, inválido ou expirado |
| 404 | Médico inexistente |

---

