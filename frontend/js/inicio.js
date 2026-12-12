const botaoTeste = document.getElementById("testar-conexao");
const resultado = document.getElementById("resultado");
const estadoSessao = document.getElementById("estado-sessao");
const acoesVisitante = document.getElementById("acoes-visitante");
const acoesLogado = document.getElementById("acoes-logado");
const botaoSair = document.getElementById("sair");

async function mostrarEstadoDaSessao() {
  const logado = Sessao.estaLogado();
  acoesVisitante.hidden = logado;
  acoesLogado.hidden = !logado;

  if (!logado) {
    estadoSessao.textContent = "Nenhuma sessão ativa.";
    return;
  }

  estadoSessao.textContent = "Sessão ativa neste navegador.";
  const resposta = await chamarApi("/me");
  if (resposta.ok) {
    estadoSessao.textContent =
      "Olá, " + resposta.dados.nome + "! Perfil: " + resposta.dados.perfil + ".";
  }
}

botaoSair.addEventListener("click", () => {
  Sessao.limpar();
  mostrarEstadoDaSessao();
});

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