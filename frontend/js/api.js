// Função única para falar com a API: já envia o token e trata erros comuns.
const INTERVALO_DESPERTAR_MS = 4000;
const LIMITE_DESPERTAR_MS = 90000;
const MENSAGEM_API_INDISPONIVEL = "Não foi possível conectar à API. Ela está rodando?";
const MENSAGEM_API_ACORDOU = "A API acabou de acordar. Envie novamente.";

// Uma única tentativa de despertar é compartilhada por todas as chamadas.
let promessaDespertar = null;

function apiIndisponivel(status) {
  return status === 502 || status === 503 || status === 504;
}

function obterAvisoApi() {
  if (typeof document === "undefined" || !document.body) return null;

  let aviso = document.getElementById ? document.getElementById("aviso-api") : null;
  if (aviso) return aviso;

  aviso = document.createElement("div");
  aviso.id = "aviso-api";
  aviso.className = "aviso-api";
  aviso.setAttribute("role", "status");
  aviso.setAttribute("aria-live", "polite");
  aviso.hidden = true;

  if (document.body.firstChild) {
    document.body.insertBefore(aviso, document.body.firstChild);
  } else {
    document.body.appendChild(aviso);
  }
  return aviso;
}

function mostrarAvisoDespertar() {
  const aviso = obterAvisoApi();
  if (!aviso) return;
  aviso.textContent = "A API está acordando. Aguarde até 90 segundos...";
  aviso.hidden = false;
}

function esconderAvisoDespertar() {
  if (typeof document === "undefined" || !document.getElementById) return;
  const aviso = document.getElementById("aviso-api");
  if (!aviso) return;
  aviso.hidden = true;
  aviso.textContent = "";
}

function esperar(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

async function acordarApi() {
  if (promessaDespertar) return promessaDespertar;

  promessaDespertar = (async () => {
    mostrarAvisoDespertar();
    const limite = Date.now() + LIMITE_DESPERTAR_MS;

    try {
      while (Date.now() < limite) {
        try {
          const resposta = await fetch(CONFIG.API_URL + "/termo-lgpd", { method: "GET" });
          if (resposta.ok) return true;
        } catch (erro) {
          // Ainda hibernando ou sem rede: tenta novamente até o limite.
        }

        const restante = limite - Date.now();
        if (restante <= 0) break;
        await esperar(Math.min(INTERVALO_DESPERTAR_MS, restante));
      }
      return false;
    } finally {
      esconderAvisoDespertar();
      promessaDespertar = null;
    }
  })();

  return promessaDespertar;
}

async function finalizarResposta(resposta, caminho, token) {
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

function falhaDeConexao() {
  return {
    ok: false,
    status: 0,
    dados: { mensagem: MENSAGEM_API_INDISPONIVEL },
  };
}

async function tratarIndisponibilidade(caminho, metodo, opcoes, token, respostaOriginal) {
  if (!CONFIG.DORME) {
    if (respostaOriginal) return finalizarResposta(respostaOriginal, caminho, token);
    return falhaDeConexao();
  }

  const acordou = await acordarApi();
  const ehGet = String(metodo).toUpperCase() === "GET";

  if (ehGet && acordou) {
    // Somente GET é repetido, uma única vez, depois que a API acorda.
    try {
      const resposta = await fetch(CONFIG.API_URL + caminho, opcoes);
      return finalizarResposta(resposta, caminho, token);
    } catch (erro) {
      return falhaDeConexao();
    }
  }

  if (!ehGet && acordou) {
    return {
      ok: false,
      status: respostaOriginal ? respostaOriginal.status : 0,
      dados: { mensagem: MENSAGEM_API_ACORDOU },
    };
  }

  if (respostaOriginal) return finalizarResposta(respostaOriginal, caminho, token);
  return falhaDeConexao();
}

async function chamarApi(caminho, { metodo = "GET", corpo = null } = {}) {
  const cabecalhos = {};
  const token = Sessao.obterToken();
  if (token) cabecalhos["Authorization"] = "Bearer " + token;
  if (corpo !== null) cabecalhos["Content-Type"] = "application/json";

  const opcoes = {
    method: metodo,
    headers: cabecalhos,
    body: corpo !== null ? JSON.stringify(corpo) : undefined,
  };

  let resposta;
  try {
    resposta = await fetch(CONFIG.API_URL + caminho, opcoes);
  } catch (erro) {
    return tratarIndisponibilidade(caminho, metodo, opcoes, token, null);
  }

  if (apiIndisponivel(resposta.status)) {
    return tratarIndisponibilidade(caminho, metodo, opcoes, token, resposta);
  }

  return finalizarResposta(resposta, caminho, token);
}
