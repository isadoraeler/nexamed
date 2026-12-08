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
    "STATUS: " + [int]$_.Exception.Response.StatusCode
    if ($_.ErrorDetails.Message) { $_.ErrorDetails.Message }
  }
}

function NovoPaciente($nome, $email, $cpf, $telefone) {
  @{ nome = $nome; email = $email; senha = "Senha1234"; cpf = $cpf; telefone = $telefone
     dataNascimento = "1998-03-10"; consentimentoLgpd = $true }
}

$tokenAdmin = (Chamar Post "$api/login" @{ email = $env:ADMIN_EMAIL; senha = $env:ADMIN_SENHA }).token
if (-not $tokenAdmin) {
  Write-Host "Login do admin falhou: confira ADMIN_EMAIL e ADMIN_SENHA e se a API esta rodando."
  return
}

Chamar Post "$api/pacientes" (NovoPaciente "Ana Teste" "ana@teste.com" "98765432100" "27999990000") | Out-Null
Chamar Post "$api/pacientes" (NovoPaciente "Bruno Teste" "bruno@teste.com" "11122233344" "27999991111") | Out-Null
Chamar Post "$api/especialidades" @{ nome = "Cardiologia"; duracaoMinutos = 45 } $tokenAdmin | Out-Null
Chamar Post "$api/medicos" @{ nome = "Dr. Carlos Teste"; email = "carlos@nexamed.local"; senha = "Medico1234"; crm = "123456/ES"; especialidadeId = 1 } $tokenAdmin | Out-Null
Chamar Post "$api/medicos" @{ nome = "Dra. Marta Teste"; email = "marta@nexamed.local"; senha = "Medico1234"; crm = "654321/ES"; especialidadeId = 1 } $tokenAdmin | Out-Null
Chamar Post "$api/medicos/1/horarios" @{ diaSemana = "MONDAY"; horaInicio = "08:00"; horaFim = "12:00" } $tokenAdmin | Out-Null
Chamar Post "$api/medicos/1/horarios" @{ diaSemana = "MONDAY"; horaInicio = "14:00"; horaFim = "18:00" } $tokenAdmin | Out-Null
Chamar Post "$api/medicos/2/horarios" @{ diaSemana = "MONDAY"; horaInicio = "08:00"; horaFim = "12:00" } $tokenAdmin | Out-Null

$tokenAna = (Chamar Post "$api/login" @{ email = "ana@teste.com"; senha = "Senha1234" }).token
$tokenBruno = (Chamar Post "$api/login" @{ email = "bruno@teste.com"; senha = "Senha1234" }).token
$tokenCarlos = (Chamar Post "$api/login" @{ email = "carlos@nexamed.local"; senha = "Medico1234" }).token
$tokenMarta = (Chamar Post "$api/login" @{ email = "marta@nexamed.local"; senha = "Medico1234" }).token

Write-Host "Pronto! Variaveis: `$api, `$tokenAdmin, `$tokenAna, `$tokenBruno, `$tokenCarlos, `$tokenMarta e a funcao Chamar."