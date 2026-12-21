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
node test/cadastro-lgpd.test.js
node test/timezone.test.js
```

Esses scripts de front-end são executados manualmente e não fazem parte do workflow Maven do backend.

## Tabela de regras de negócio e classes de teste

| Área | Regra ou comportamento coberto | Classes de teste |
|---|---|---|
| Erros padronizados da API | Conflito retorna 409 com a mensagem da exceção; recurso não encontrado retorna 404; regra de negócio retorna 400; falha de autenticação retorna 401 com mensagem genérica sem expor e-mail ou detalhes da exceção; corpo inválido retorna 400 com mensagem genérica sem expor detalhes do parser; parâmetro obrigatório ausente retorna 400 informando o nome do parâmetro. Também cobre consentimento LGPD inválido com 400 e sem vazar detalhes internos. | `ApiExceptionHandlerTest`, `ConsentimentoLgpdInvalidoExceptionTest` |
| Cadastro de paciente e LGPD | Entidade exige aceite LGPD verdadeiro e registra versão, hash e instante do consentimento. Cadastro usa perfil `PACIENTE`, senha em hash BCrypt, valida versão/hash do termo vigente e recusa consentimento falso, versão/hash ausentes, vazios ou incorretos, e-mail ou CPF duplicado. Usuário é salvo antes do paciente e nada é persistido em erro. O mesmo instante de consentimento é gerado com relógios em fusos diferentes. | `PacienteTest`, `PacienteServiceTest`, `CadastroPacienteRequestTest`, `PacienteResponseTest` |
| Termo LGPD | `GET /termo-lgpd` devolve versão, título, texto, hash oficial e data de publicação fixa (`2026-12-19`), estável entre chamadas. O fluxo integrado obtém o termo oficial, cadastra paciente com consentimento válido e persiste os dados, rejeitando consentimento falso, versão/hash incorretos, ausentes ou vazios. | `TermoLgpdControllerTest`, `CadastroPacienteControllerIntegracaoTest` |
| Persistência do consentimento | Persistência e recuperação de versão, hash e `Instant` após `flush` e `clear`; leitura de paciente legado com versão/hash nulos; round-trip do instante preserva o mesmo momento. | `PacientePersistenciaIntegracaoTest` |
| Validação de cadastro | Limites de tamanho de nome, e-mail e telefone; CPF e consentimento LGPD; senha entre 8 caracteres e 72 bytes UTF-8; versão e hash do termo obrigatórios e não vazios. Validações de login e médico também respeitam os limites de e-mail e senha. | `CadastroPacienteRequestTest`, `LoginRequestTest`, `MedicoRequestTest` |
| Autenticação, JWT e bloqueio por tentativas | Login válido retorna token; e-mail/senha inválidos retornam 401 genérico; limite de 5 falhas por combinação IP + e-mail e 20 falhas por IP em 15 minutos, com bloqueio de 15 minutos, `Retry-After` em 429, expiração do bloqueio, limpeza e isolamento de chaves, concorrência de reservas no limitador e comportamento fail-open em falhas do limitador. JWT válido autentica o usuário; token adulterado, expirado ou ausente não autentica; segredo curto é rejeitado. Usuário inexistente gera falha ao carregar credenciais. | `AuthControllerRateLimitTest`, `LoginRateLimiterTest`, `LoginRequestTest`, `JwtServiceTest`, `JwtAuthenticationFilterTest`, `UsuarioDetailsServiceTest` |
| Inicialização e CORS | Admin inicial só é criado com variáveis presentes e senha válida (8 caracteres a 72 bytes UTF-8); não duplica admin existente. CORS aceita apenas origens configuradas, recusa origem desconhecida ou mesma origem em outra porta, não usa `*`, não permite credenciais e restringe métodos e cabeçalhos necessários. | `AdminInicialInitializerTest`, `CorsConfigTest` |
| Especialidades | Criação com nome normalizado (espaços removidos); nome único na criação e atualização; atualização de especialidade existente; recusa de especialidade inexistente na atualização; duração entre 5 e 480 minutos na entidade. | `EspecialidadeServiceTest`, `EspecialidadeTest` |
| Médicos | Cadastro com perfil `MEDICO` e senha em hash BCrypt; recusa e-mail ou CRM duplicado e especialidade inexistente; listagem por especialidade inexistente retorna não encontrado. Validação de senha mínima/máxima ocorre antes de chamar o serviço. | `MedicoServiceTest`, `MedicoRequestTest`, `MedicoControllerValidationTest` |
| Horários de atendimento | Início deve ser anterior ao fim; horários do mesmo médico no mesmo dia não podem se sobrepor; intervalos que apenas encostam são permitidos; listagem ordenada por dia da semana e horário; médico inexistente é recusado no cadastro e na listagem. | `HorarioAtendimentoTest`, `HorarioAtendimentoServiceTest` |
| Disponibilidade | Gera horários seguidos com a duração da especialidade, une faixas do mesmo dia, só inclui horários que cabem inteiros no período, remove horários que sobrepõem consultas agendadas, permite encosto entre consulta e horário, retorna vazio em dia sem atendimento, oculta horários que já começaram no dia de hoje (incluindo o que começa exatamente agora) no fuso de São Paulo, recusa data passada e médico inexistente. | `DisponibilidadeServiceTest` |
| Consulta (entidade) | Consulta nasce `AGENDADA`; início deve ser anterior ao fim; cancelar altera o status para `CANCELADA`; concluir altera o status para `CONCLUIDA`. | `ConsultaTest` |
| Agendamento de consultas | Agenda horário livre com duração da especialidade; aceita offset de São Paulo e recusa outros offsets, data/hora sem offset, formato inválido ou data impossível; recusa horário no passado e exatamente no instante atual; recusa conflito com consulta do médico ou do paciente; recusa horário fora do atendimento ou da grade; recusa médico ou paciente inexistente; não persiste em erro. | `AgendamentoServiceTest`, `ConsultaControllerIntegracaoTest` |
| Cancelamento e conclusão | Cancelamento permitido com mais de 24 horas e exatamente 24 horas de antecedência; recusado com menos de 24 horas, consulta já cancelada ou concluída, e consulta de outra pessoa/inexistente; conclusão permitida após o início e exatamente no minuto de início, recusada antes do início, em consulta já concluída ou cancelada e em consulta de outro médico. | `ConsultaStatusServiceTest` |
| Listagem de consultas | Lista consultas do paciente e do médico, filtra por status e devolve datas com offset de São Paulo. | `ConsultaServiceTest` |
| Auditoria | Registra usuário, ação, detalhe e data/hora; aceita detalhe nulo e trunca detalhe muito longo; lista todos os registros sem filtro e filtra por ação. | `AuditoriaServiceTest` |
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

## Limitações conhecidas

- **Segurança por perfil e respostas 401/403:** a matriz de autenticação e autorização com MockMvc, H2 em memória e tokens reais foi adicionada em `SegurancaAutenticacaoTest` e `SegurancaAutorizacaoTest`, descrita na seção "Testes de segurança de acesso". Permanecem as limitações indicadas nessa seção.
- **Concorrência:** o limitador de tentativas de login possui testes de concorrência, mas o agendamento de consultas não tem teste de concorrência real. Os cenários de conflito de horário e bloqueio do registro do médico são testados com repositórios simulados, sem duas requisições simultâneas disputando o mesmo horário no banco.
- **Transações e banco:** os testes de integração usam Spring Boot com banco H2 em memória. Não há testes contra PostgreSQL nem cenários de isolamento, bloqueio ou rollback sob concorrência real; parte dos serviços de consulta usa repositórios mockados e verifica o comportamento sem transação real.
- **Front-end:** existem apenas os scripts de teste em Node com DOM e `fetch` simulados para cadastro LGPD e fusos horários. Não há testes de interface em navegador real (E2E) nem execução desses scripts no workflow Maven/CI do backend nesta etapa.
