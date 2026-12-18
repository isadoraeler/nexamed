const botaoTeste = document.getElementById("testar-conexao");
const resultado = document.getElementById("resultado");
const estadoSessao = document.getElementById("estado-sessao");
const acoesVisitante = document.getElementById("acoes-visitante");
const acoesLogado = document.getElementById("acoes-logado");
const botaoSair = document.getElementById("sair");
const linkAgendar = document.getElementById("link-agendar");
const linkConsultas = document.getElementById("link-consultas");
const linkAgenda = document.getElementById("link-agenda");
const linkAdmin = document.getElementById("link-admin");

async function mostrarEstadoDaSessao() {
  const logado = Sessao.estaLogado();
  acoesVisitante.hidden = logado;
  acoesLogado.hidden = !logado;
  linkAgendar.hidden = true;
  linkConsultas.hidden = true;
  linkAgenda.hidden = true;
  linkAdmin.hidden = true;

  if (!logado) {
    estadoSessao.textContent = "Nenhuma sessão ativa.";
    return;
  }

  estadoSessao.textContent = "Sessão ativa neste navegador.";
  const resposta = await chamarApi("/me");
  if (resposta.ok) {
    estadoSessao.textContent =
      "Olá, " + resposta.dados.nome + "! Perfil: " + resposta.dados.perfil + ".";

    // Os links são só uma ajuda de navegação: quem protege as rotas é a API
    const perfil = resposta.dados.perfil;
    linkAgendar.hidden = perfil !== "PACIENTE";
    linkConsultas.hidden = perfil !== "PACIENTE";
    linkAgenda.hidden = perfil !== "MEDICO";
    linkAdmin.hidden = perfil !== "ADMIN";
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