const mensagem = document.getElementById("mensagem");
const carregando = document.getElementById("carregando");
const conteudo = document.getElementById("conteudo");
const vazio = document.getElementById("vazio");
const listaPendentes = document.getElementById("pendentes");
const listaProximas = document.getElementById("proximas");
const listaHistorico = document.getElementById("historico");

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

// tipo: "pendente" (já começou, pode concluir), "proxima" (ainda não começou) ou "historico"
function criarCartao(consulta, tipo) {
  const inicio = dataDaConsulta(consulta.dataHoraInicio);
  const fim = dataDaConsulta(consulta.dataHoraFim);

  const cartao = document.createElement("article");
  cartao.className = "cartao-consulta";

  const titulo = document.createElement("h4");
  titulo.textContent = "Paciente: " + consulta.paciente;

  const quando = document.createElement("p");
  quando.textContent = consulta.especialidade + " | " + formatarDia(inicio) +
    ", das " + formatarHora(inicio) + " às " + formatarHora(fim);

  const linhaStatus = document.createElement("p");
  const selo = document.createElement("span");
  selo.className = "status status-" + String(consulta.status).toLowerCase();
  selo.textContent = NOMES_STATUS[consulta.status] || consulta.status;
  linhaStatus.append(selo);

  cartao.append(titulo, quando, linhaStatus);

  if (tipo === "pendente") {
    const botao = document.createElement("button");
    botao.type = "button";
    botao.textContent = "Marcar como concluída";
    botao.setAttribute(
      "aria-label",
      "Marcar como concluída a consulta de " + consulta.paciente + " em " + formatarDia(inicio)
    );
    botao.addEventListener("click", () => concluir(consulta, botao));
    cartao.append(botao);
  } else if (tipo === "proxima") {
    const dica = document.createElement("p");
    dica.className = "dica";
    dica.textContent = "Poderá ser concluída a partir do horário de início.";
    cartao.append(dica);
  }

  return cartao;
}

function preencherLista(destino, consultas, textoVazio, tipo) {
  destino.replaceChildren();
  if (consultas.length === 0) {
    const aviso = document.createElement("p");
    aviso.className = "dica";
    aviso.textContent = textoVazio;
    destino.append(aviso);
    return;
  }
  consultas.forEach((consulta) => destino.append(criarCartao(consulta, tipo)));
}

function desenhar(consultas) {
  const agora = Date.now();
  const pendentes = [];
  const proximas = [];
  const historico = [];

  consultas.forEach((consulta) => {
    if (consulta.status !== "AGENDADA") {
      historico.push(consulta);
    } else if (dataDaConsulta(consulta.dataHoraInicio).getTime() <= agora) {
      pendentes.push(consulta);
    } else {
      proximas.push(consulta);
    }
  });

  // As datas ISO podem ser comparadas como texto
  pendentes.sort((a, b) => a.dataHoraInicio.localeCompare(b.dataHoraInicio));
  proximas.sort((a, b) => a.dataHoraInicio.localeCompare(b.dataHoraInicio));
  historico.sort((a, b) => b.dataHoraInicio.localeCompare(a.dataHoraInicio));

  preencherLista(listaPendentes, pendentes, "Nenhuma consulta aguardando conclusão.", "pendente");
  preencherLista(listaProximas, proximas, "Nenhuma consulta agendada.", "proxima");
  preencherLista(listaHistorico, historico, "Nada no histórico ainda.", "historico");
}

async function carregar() {
  const meuPedido = ++pedidoLista;
  const resposta = await chamarApi("/consultas");
  if (meuPedido !== pedidoLista) return;

  carregando.hidden = true;

  if (!resposta.ok || !Array.isArray(resposta.dados)) {
    const texto = (resposta.dados && resposta.dados.mensagem) ||
      "Não foi possível carregar a sua agenda.";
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

async function concluir(consulta, botao) {
  const inicio = dataDaConsulta(consulta.dataHoraInicio);
  const confirmou = window.confirm(
    "Marcar como concluída a consulta de " + consulta.paciente +
    ", " + formatarDia(inicio) + ", às " + formatarHora(inicio) + "?"
  );
  if (!confirmou) return;

  Formulario.mostrarMensagem(mensagem, "", "");
  botao.disabled = true; // evita clique duplo
  botao.textContent = "Concluindo...";

  const resposta = await chamarApi(
    "/consultas/" + encodeURIComponent(consulta.id) + "/concluir",
    { metodo: "PATCH" }
  );

  if (resposta.ok) {
    Formulario.mostrarMensagem(mensagem, "Consulta concluída com sucesso.", "ok");
  } else {
    botao.disabled = false;
    botao.textContent = "Marcar como concluída";
    const texto = (resposta.dados && resposta.dados.mensagem) ||
      "Não foi possível concluir a consulta. Tente novamente.";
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

  if (eu.dados.perfil === "PACIENTE") {
    window.location.replace("consultas.html");
    return;
  }

  // Esconder a tela não protege nada: quem protege é a API (403). Isto só evita confusão.
  if (eu.dados.perfil !== "MEDICO") {
    carregando.hidden = true;
    Formulario.mostrarMensagem(mensagem, "Esta página é para médicos.", "erro");
    return;
  }

  await carregar();
}

iniciar();