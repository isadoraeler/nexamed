// Função única para falar com a API: já envia o token e trata erros comuns.
async function chamarApi(caminho, { metodo = "GET", corpo = null } = {}) {
  const cabecalhos = {};
  const token = Sessao.obterToken();
  if (token) cabecalhos["Authorization"] = "Bearer " + token;
  if (corpo !== null) cabecalhos["Content-Type"] = "application/json";

  let resposta;
  try {
    resposta = await fetch(CONFIG.API_URL + caminho, {
      method: metodo,
      headers: cabecalhos,
      body: corpo !== null ? JSON.stringify(corpo) : undefined,
    });
  } catch (erro) {
    return {
      ok: false,
      status: 0,
      dados: { mensagem: "Não foi possível conectar à API. Ela está rodando?" },
    };
  }

  let dados = null;
  const texto = await resposta.text();
  if (texto) {
    try {
      dados = JSON.parse(texto);
    } catch (erro) {
      dados = { mensagem: "Resposta inesperada da API." };
    }
  }

  // Token vencido ou inválido: limpa a sessão e volta para o login
  if (resposta.status === 401 && token && caminho !== "/login") {
    Sessao.limpar();
    window.location.href = "login.html";
  }

  return { ok: resposta.ok, status: resposta.status, dados };
}