const mensagem = document.getElementById("mensagem");
const carregando = document.getElementById("carregando");
const conteudo = document.getElementById("conteudo");
const vazio = document.getElementById("vazio");
const listaProximas = document.getElementById("proximas");
const listaHistorico = document.getElementById("historico");

const UM_DIA = 24 * 60 * 60 * 1000;
const NOMES_STATUS = { AGENDADA: "Agendada", CANCELADA: "Cancelada", CONCLUIDA: "Concluída" };

// Cada carregamento da lista ganha um número: respostas antigas são ignoradas
let pedidoLista = 0;

// "2026-12-21T09:30:00" -> data local, montada pelas partes
function dataDaConsulta(texto) {
  const [data, hora] = texto.split("T");
  const [ano, mes, dia] = data.split("-").map(Number);
  const [h, m] = hora.split(":").map(Number);
  return new Date(ano, mes - 1, dia, h, m);
}

function formatarDia(data) {
  return data.toLocaleDateString("pt-BR", {
    weekday: "long", day: "2-digit", month: "2-digit", year: "numeric",
  });
}

function formatarHora(data) {
  return data.toLocaleTimeString("pt-BR", { hour: "2-digit", minute: "2-digit" });
}

function criarCartao(consulta, aberta) {
  const inicio = dataDaConsulta(consulta.dataHoraInicio);
  const fim = dataDaConsulta(consulta.dataHoraFim);

  const cartao = document.createElement("article");
  cartao.className = "cartao-consulta";

  const titulo = document.createElement("h4");
  titulo.textContent = consulta.especialidade + " com " + consulta.medico;
  if (/<\/?[a-z][^>]*>/i.test(consulta.medico)) {
    titulo.classList.add("titulo-normal");
  }

  const quando = document.createElement("p");
  quando.textContent =
    formatarDia(inicio) + ", das " + formatarHora(inicio) + " às " + formatarHora(fim);

  const linhaStatus = document.createElement("p");
  const selo = document.createElement("span");
  selo.className = "status status-" + String(consulta.status).toLowerCase();
  selo.textContent = NOMES_STATUS[consulta.status] || consulta.status;
  linhaStatus.append(selo);

  cartao.append(titulo, quando, linhaStatus);

  if (aberta) {
    const botao = document.createElement("button");
    botao.type = "button";
    botao.className = "secundario";
    botao.textContent = "Cancelar consulta";
    botao.setAttribute(
      "aria-label",
      "Cancelar a consulta de " + titulo.textContent + " em " + formatarDia(inicio)
    );

    if (inicio.getTime() - Date.now() < UM_DIA) {
      botao.disabled = true;
      const dica = document.createElement("p");
      dica.className = "dica";
      dica.textContent = "O cancelamento só é permitido com pelo menos 24 horas de antecedência.";
      cartao.append(botao, dica);
    } else {
      botao.addEventListener("click", () => cancelar(consulta, botao));
      cartao.append(botao);
    }
  }

  return cartao;
}

function preencherLista(destino, consultas, textoVazio, aberta) {
  destino.replaceChildren();
  if (consultas.length === 0) {
    const aviso = document.createElement("p");
    aviso.className = "dica";
    aviso.textContent = textoVazio;
    destino.append(aviso);
    return;
  }
  consultas.forEach((consulta) => destino.append(criarCartao(consulta, aberta)));
}

function desenhar(consultas) {
  const agora = Date.now();
  const proximas = [];
  const historico = [];

  consultas.forEach((consulta) => {
    const fim = dataDaConsulta(consulta.dataHoraFim).getTime();
    if (consulta.status === "AGENDADA" && fim > agora) proximas.push(consulta);
    else historico.push(consulta);
  });

  // As datas ISO podem ser comparadas como texto
  proximas.sort((a, b) => a.dataHoraInicio.localeCompare(b.dataHoraInicio));
  historico.sort((a, b) => b.dataHoraInicio.localeCompare(a.dataHoraInicio));

  preencherLista(listaProximas, proximas, "Nenhuma consulta agendada.", true);
  preencherLista(listaHistorico, historico, "Nada no histórico ainda.", false);
}

async function carregar() {
  const meuPedido = ++pedidoLista;
  const resposta = await chamarApi("/consultas");
  if (meuPedido !== pedidoLista) return;

  carregando.hidden = true;

  if (!resposta.ok || !Array.isArray(resposta.dados)) {
    const texto = (resposta.dados && resposta.dados.mensagem) ||
      "Não foi possível carregar as suas consultas.";
    Formulario.mostrarMensagem(mensagem, texto, "erro");
    return;
  }

  if (resposta.dados.length === 0) {
    conteudo.hidden = true;
    vazio.hidden = false;
    return;
  }

  vazio.hidden = true;
  conteudo.hidden = false;
  desenhar(resposta.dados);
}

async function cancelar(consulta, botao) {
  const inicio = dataDaConsulta(consulta.dataHoraInicio);
  const confirmou = window.confirm(
    "Cancelar a consulta de " + consulta.especialidade + " com " + consulta.medico +
    ", " + formatarDia(inicio) + ", às " + formatarHora(inicio) + "?"
  );
  if (!confirmou) return;

  Formulario.mostrarMensagem(mensagem, "", "");
  botao.disabled = true; // evita clique duplo
  botao.textContent = "Cancelando...";

  const resposta = await chamarApi(
    "/consultas/" + encodeURIComponent(consulta.id) + "/cancelar",
    { metodo: "PATCH" }
  );

  if (resposta.ok) {
    Formulario.mostrarMensagem(mensagem, "Consulta cancelada com sucesso.", "ok");
  } else {
    botao.disabled = false;
    botao.textContent = "Cancelar consulta";
    const texto = (resposta.dados && resposta.dados.mensagem) ||
      "Não foi possível cancelar a consulta. Tente novamente.";
    Formulario.mostrarMensagem(mensagem, texto, "erro");
  }

  // Em qualquer caso, a lista é recarregada: ela pode estar desatualizada
  await carregar();
}

async function iniciar() {
  if (!Sessao.estaLogado()) {
    window.location.replace("login.html");
    return;
  }

  const eu = await chamarApi("/me");
  if (!eu.ok) {
    carregando.hidden = true;
    const texto = (eu.dados && eu.dados.mensagem) || "Não foi possível verificar a sua conta.";
    Formulario.mostrarMensagem(mensagem, texto, "erro");
    return;
  }

  if (eu.dados.perfil === "MEDICO") {
    window.location.replace("agenda.html");
    return;
  }

  if (eu.dados.perfil !== "PACIENTE") {
    carregando.hidden = true;
    Formulario.mostrarMensagem(mensagem, "Esta página é para pacientes.", "erro");
    return;
  }

  await carregar();
}

iniciar();
