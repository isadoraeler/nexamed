# Prepara dados FICTICIOS para testar a API local do NexaMed.
# Uso (com a API rodando, em OUTRO terminal, na raiz do projeto):
#   $env:ADMIN_EMAIL = "<o mesmo e-mail usado na API>"
#   $env:ADMIN_SENHA = "<a mesma senha usada na API>"
#   . .\scripts\preparar-teste.ps1

if (-not $env:ADMIN_EMAIL -or -not $env:ADMIN_SENHA) {
  Write-Host "Defina ADMIN_EMAIL e ADMIN_SENHA neste terminal (os mesmos valores da API)."
  return
}

$api = "http://localhost:8080"

function Chamar($metodo, $uri, $dados, $token) {
  $cabecalhos = @{}
  if ($token) { $cabecalhos["Authorization"] = "Bearer $token" }
  try {
    if ($dados) {
      Invoke-RestMethod -Method $metodo -Uri $uri -Headers $cabecalhos `
        -ContentType "application/json" -Body ($dados | ConvertTo-Json)
    } else {
      Invoke-RestMethod -Method $metodo -Uri $uri -Headers $cabecalhos
    }
  } catch {
    $status = if ($_.Exception.Response) { [int]$_.Exception.Response.StatusCode } else { 0 }
    Write-Host ("Falha em {0} {1}: HTTP {2}." -f $metodo, $uri, $status)
    if ($_.ErrorDetails.Message) {
      try {
        $detalhe = $_.ErrorDetails.Message | ConvertFrom-Json
        if ($detalhe.mensagem) {
          Write-Host ("Mensagem da API: {0}" -f $detalhe.mensagem)
        }
      } catch {
        Write-Host "A API respondeu com um erro sem detalhes legiveis."
      }
    }
    return $null
  }
}

function NovoPaciente($nome, $email, $cpf, $telefone, $termo) {
  @{ nome = $nome; email = $email; senha = "Senha1234"; cpf = $cpf; telefone = $telefone
     dataNascimento = "1998-03-10"; consentimentoLgpd = $true
     termoVersao = $termo.versao; termoHash = $termo.hash }
}

$loginAdmin = Chamar Post "$api/login" @{ email = $env:ADMIN_EMAIL; senha = $env:ADMIN_SENHA }
if (-not $loginAdmin -or -not $loginAdmin.token) {
  Write-Host "Login do admin falhou: confira ADMIN_EMAIL e ADMIN_SENHA e se a API esta rodando."
  return
}
$tokenAdmin = $loginAdmin.token

$termo = Chamar Get "$api/termo-lgpd"
if (-not $termo -or
    [string]::IsNullOrWhiteSpace([string]$termo.versao) -or
    [string]::IsNullOrWhiteSpace([string]$termo.hash) -or
    ([string]$termo.hash -notmatch '^[0-9a-fA-F]{64}$')) {
  Write-Host "Termo LGPD indisponivel ou invalido (versao/hash oficiais ausentes). Preparacao interrompida."
  return
}

$cadastroAna = Chamar Post "$api/pacientes" (NovoPaciente "Ana Teste" "ana@teste.com" "98765432100" "27999990000" $termo)
if (-not $cadastroAna) {
  Write-Host "Cadastro de Ana Teste falhou. Preparacao interrompida."
  return
}

$cadastroBruno = Chamar Post "$api/pacientes" (NovoPaciente "Bruno Teste" "bruno@teste.com" "11122233344" "27999991111" $termo)
if (-not $cadastroBruno) {
  Write-Host "Cadastro de Bruno Teste falhou. Preparacao interrompida."
  return
}
Write-Host "Pacientes Ana Teste e Bruno Teste cadastrados."

$especialidade = Chamar Post "$api/especialidades" @{ nome = "Cardiologia"; duracaoMinutos = 45 } $tokenAdmin
if (-not $especialidade) {
  Write-Host "Cadastro da especialidade Cardiologia falhou. Preparacao interrompida."
  return
}

$medicoCarlos = Chamar Post "$api/medicos" @{ nome = "Dr. Carlos Teste"; email = "carlos@nexamed.local"; senha = "Medico1234"; crm = "123456/ES"; especialidadeId = 1 } $tokenAdmin
if (-not $medicoCarlos) {
  Write-Host "Cadastro do Dr. Carlos Teste falhou. Preparacao interrompida."
  return
}

$medicoMarta = Chamar Post "$api/medicos" @{ nome = "Dra. Marta Teste"; email = "marta@nexamed.local"; senha = "Medico1234"; crm = "654321/ES"; especialidadeId = 1 } $tokenAdmin
if (-not $medicoMarta) {
  Write-Host "Cadastro da Dra. Marta Teste falhou. Preparacao interrompida."
  return
}

$horarios = @(
  @{ descricao = "Horario de segunda manha do Dr. Carlos Teste"; uri = "$api/medicos/1/horarios"; dados = @{ diaSemana = "MONDAY"; horaInicio = "08:00"; horaFim = "12:00" } },
  @{ descricao = "Horario de segunda tarde do Dr. Carlos Teste"; uri = "$api/medicos/1/horarios"; dados = @{ diaSemana = "MONDAY"; horaInicio = "14:00"; horaFim = "18:00" } },
  @{ descricao = "Horario de segunda manha da Dra. Marta Teste"; uri = "$api/medicos/2/horarios"; dados = @{ diaSemana = "MONDAY"; horaInicio = "08:00"; horaFim = "12:00" } }
)
foreach ($horario in $horarios) {
  $horarioCriado = Chamar Post $horario.uri $horario.dados $tokenAdmin
  if (-not $horarioCriado) {
    Write-Host ("{0} falhou. Preparacao interrompida." -f $horario.descricao)
    return
  }
}

$loginAna = Chamar Post "$api/login" @{ email = "ana@teste.com"; senha = "Senha1234" }
if (-not $loginAna -or -not $loginAna.token) {
  Write-Host "Login de Ana Teste falhou. Preparacao interrompida."
  return
}
$tokenAna = $loginAna.token

$loginBruno = Chamar Post "$api/login" @{ email = "bruno@teste.com"; senha = "Senha1234" }
if (-not $loginBruno -or -not $loginBruno.token) {
  Write-Host "Login de Bruno Teste falhou. Preparacao interrompida."
  return
}
$tokenBruno = $loginBruno.token

$loginCarlos = Chamar Post "$api/login" @{ email = "carlos@nexamed.local"; senha = "Medico1234" }
if (-not $loginCarlos -or -not $loginCarlos.token) {
  Write-Host "Login do Dr. Carlos Teste falhou. Preparacao interrompida."
  return
}
$tokenCarlos = $loginCarlos.token

$loginMarta = Chamar Post "$api/login" @{ email = "marta@nexamed.local"; senha = "Medico1234" }
if (-not $loginMarta -or -not $loginMarta.token) {
  Write-Host "Login da Dra. Marta Teste falhou. Preparacao interrompida."
  return
}
$tokenMarta = $loginMarta.token

Write-Host "Pronto! Variaveis: `$api, `$tokenAdmin, `$tokenAna, `$tokenBruno, `$tokenCarlos, `$tokenMarta e a funcao Chamar."
