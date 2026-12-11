const botaoTeste = document.getElementById("testar-conexao");
const resultado = document.getElementById("resultado");
const estadoSessao = document.getElementById("estado-sessao");

function mostrarEstadoDaSessao() {
  estadoSessao.textContent = Sessao.estaLogado()
    ? "Sessão ativa neste navegador."
    : "Nenhuma sessão ativa.";
}

botaoTeste.addEventListener("click", async () => {
  resultado.className = "";
  resultado.textContent = "Testando...";

  const resposta = await chamarApi("/termo-lgpd");

  if (resposta.ok) {
    resultado.textContent = "API conectada! Termo LGPD, versão " + resposta.dados.versao + ".";
    resultado.className = "ok";
  } else {
    resultado.textContent =
      (resposta.dados && resposta.dados.mensagem) ||
      "A API respondeu com o status " + resposta.status + ".";
    resultado.className = "erro";
  }
});

mostrarEstadoDaSessao();