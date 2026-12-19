const form = document.getElementById("form-agendamento");
const mensagem = document.getElementById("mensagem");
const resumo = document.getElementById("resumo");
const confirmacao = document.getElementById("confirmacao");
const grupoHorarios = document.getElementById("grupo-horarios");
const statusHorarios = document.getElementById("status-horarios");
const listaHorarios = document.getElementById("lista-horarios");
const botaoConfirmar = document.getElementById("confirmar");
const selEspecialidade = form.elements.especialidade;
const selMedico = form.elements.medico;
const campoData = form.elements.data;

// Cada escolha ganha um número. Se uma resposta antiga chegar depois de a pessoa
// já ter escolhido outra coisa, ela é ignorada.
let pedidoMedicos = 0;
let pedidoHorarios = 0;
let horarioEscolhido = null; // { inicio: "09:30", fim: "10:15" }

// Extrai um offset no formato ±HH:MM a partir de uma string como "GMT-3" ou "GMT-03:00".
function extrairOffset(str) {
  const match = str.match(/GMT([+-])(\d+)(?::(\d+))?/);
  if (!match) return null;
  const sinal = match[1];
  const horas = parseInt(match[2], 10);
  const minutos = match[3] ? parseInt(match[3], 10) : 0;
  const totalMinutos = horas * 60 + minutos;
  const sinalNum = sinal === "+" ? 1 : -1;
  const totalComSinal = sinalNum * totalMinutos;
  const absTotal = Math.abs(totalComSinal);
  const outSinal = totalComSinal >= 0 ? "+" : "-";
  const outHoras = String(Math.floor(absTotal / 60)).padStart(2, "0");
  const outMinutos = String(absTotal % 60).padStart(2, "0");
  return `${outSinal}${outHoras}:${outMinutos}`;
}

// Coleta os offsets distintos de America/Sao_Paulo observados em instantes
// próximos da data selecionada. Não assume nenhum offset fixo nem variação
// de uma hora: amostra instantes UTC ao redor da data e consulta o fuso
// real observado em cada um.
function coletarOffsetsDistintosProximos(data) {
  const [ano, mes, dia] = data.split("-").map(Number);

  // Ponto de partida: meia-noite UTC da data selecionada.
  // Não assumimos o offset de São Paulo; usamos o calendário UTC apenas
  // como referência neutra para amostrar instantes ao redor.
  const pontoPartida = Date.UTC(ano, mes - 1, dia, 0, 0, 0);

  const offsetsDistintos = new Set();
  const umDia = 24 * 60 * 60 * 1000;
  const umaHora = 60 * 60 * 1000;

  // Amostra de 7 dias antes a 7 dias depois, a cada hora.
  for (let i = -7; i <= 7; i++) {
    const diaInstante = pontoPartida + i * umDia;
    for (let h = 0; h < 24; h++) {
      const instante = diaInstante + h * umaHora;
      const partes = new Intl.DateTimeFormat("en-CA", {
        timeZone: "America/Sao_Paulo",
        timeZoneName: "shortOffset",
      }).formatToParts(new Date(instante));
      const offsetPart = partes.find((p) => p.type === "timeZoneName");
      if (offsetPart) {
        const offset = extrairOffset(offsetPart.value);
        if (offset) offsetsDistintos.add(offset);
      }
    }
  }

  return Array.from(offsetsDistintos);
}

// Valida se um candidato de offset reproduz exatamente a data/hora
// selecionada quando interpretado como horário de America/Sao_Paulo.
function offsetEhValidoPara(data, hora, offset) {
  const instante = new Date(`${data}T${hora}:00${offset}`);
  const partes = new Intl.DateTimeFormat("en-CA", {
    timeZone: "America/Sao_Paulo",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    hour12: false,
  }).formatToParts(instante);

  const anoI = partes.find((p) => p.type === "year").value;
  const mesI = partes.find((p) => p.type === "month").value;
  const diaI = partes.find((p) => p.type === "day").value;
  const horaI = partes.find((p) => p.type === "hour").value;
  const minI = partes.find((p) => p.type === "minute").value;

  return (
    anoI === data.slice(0, 4) &&
    mesI === data.slice(5, 7) &&
    diaI === data.slice(8, 10) &&
    horaI === hora.slice(0, 2) &&
    minI === hora.slice(3, 5)
  );
}

// Computa o offset de America/Sao_Paulo para a data e hora selecionadas,
// usando amostragem de instantes próximos e validação de ida e volta.
// Não assume nenhum offset fixo nem variação de uma hora.
function obterOffsetSaoPaulo(data, hora) {
  const candidatos = coletarOffsetsDistintosProximos(data);

  if (candidatos.length === 0) {
    throw new Error(
      "Não foi possível determinar os fusos horários de America/Sao_Paulo próximos à data selecionada."
    );
  }

  // Para cada candidato, verifica se a conversão de ida e volta reproduz
  // exatamente a data e hora selecionadas pelo usuário.
  const validos = [];

  for (const cand of candidatos) {
    if (offsetEhValidoPara(data, hora, cand)) {
      validos.push(cand);
    }
  }

  if (validos.length === 0) {
    throw new Error(
      "O horário selecionado não existe em America/Sao_Paulo devido a uma transição de fuso horário. Escolha outro horário."
    );
  }

  if (validos.length > 1) {
    throw new Error(
      "O horário selecionado é ambíguo em America/Sao_Paulo (transição de fuso horário). Escolha outro horário."
    );
  }

  return validos[0];
}

function dataDeHoje() {
  // Retorna a data atual no fuso da clínica (America/Sao_Paulo), independente do fuso do navegador.
  const partes = new Intl.DateTimeFormat("en-CA", {
    timeZone: "America/Sao_Paulo",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(new Date());
  const ano = partes.find((p) => p.type === "year").value;
  const mes = partes.find((p) => p.type === "month").value;
  const dia = partes.find((p) => p.type === "day").value;
  return `${ano}-${mes}-${dia}`;
}

// Monta a data pelas partes: new Date("2026-12-14") seria lida como UTC e
// poderia mostrar o dia anterior no horário de Brasília.
function formatarData(texto) {
  const [ano, mes, dia] = texto.split("-").map(Number);
  return new Date(ano, mes - 1, dia).toLocaleDateString("pt-BR", {
    weekday: "long",
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
  });
}

// A API pode devolver "09:30" ou "09:30:00": usamos só HH:mm
function hhmm(hora) {
  return String(hora).slice(0, 5);
}

function preencherSelect(select, textoInicial, itens, criarOpcao) {
  select.replaceChildren(new Option(textoInicial, ""));
  itens.forEach((item) => select.add(criarOpcao(item)));
}

function reiniciarMedicos(texto) {
  selMedico.replaceChildren(new Option(texto, ""));
  selMedico.disabled = true;
}

function atualizarResumo() {
  if (!horarioEscolhido || !selEspecialidade.value || !selMedico.value || !campoData.value) {
    resumo.hidden = true;
    resumo.textContent = "";
    return;
  }

  const especialidade = selEspecialidade.selectedOptions[0];
  const medico = selMedico.selectedOptions[0];

  resumo.textContent =
    "Você vai agendar: " + especialidade.dataset.nome +
    " com " + medico.dataset.nome +
    ", " + formatarData(campoData.value) +
    ", das " + horarioEscolhido.inicio + " às " + horarioEscolhido.fim +
    " (consulta de " + especialidade.dataset.duracao + " minutos).";
  resumo.hidden = false;
}

function limparHorarios() {
  pedidoHorarios++; // invalida qualquer resposta que ainda esteja a caminho
  horarioEscolhido = null;
  listaHorarios.replaceChildren();
  statusHorarios.textContent = "";
  grupoHorarios.hidden = true;
  botaoConfirmar.disabled = true;
  confirmacao.hidden = true;
  confirmacao.textContent = "";
  atualizarResumo();
}

async function carregarHorarios() {
  limparHorarios();

  const medicoId = selMedico.value;
  const data = campoData.value;
  if (!medicoId || !data || data < dataDeHoje()) return;

  const meuPedido = ++pedidoHorarios;
  grupoHorarios.hidden = false;
  statusHorarios.textContent = "Carregando horários...";

  const resposta = await chamarApi(
    "/medicos/" + encodeURIComponent(medicoId) +
    "/horarios-disponiveis?data=" + encodeURIComponent(data)
  );
  if (meuPedido !== pedidoHorarios) return; // a escolha mudou enquanto esperava

  if (!resposta.ok || !resposta.dados || !Array.isArray(resposta.dados.horarios)) {
    statusHorarios.textContent = "Não foi possível carregar os horários.";
    const texto = (resposta.dados && resposta.dados.mensagem) ||
      "Não foi possível carregar os horários.";
    Formulario.mostrarMensagem(mensagem, texto, "erro");
    return;
  }

  const horarios = resposta.dados.horarios;
  if (horarios.length === 0) {
    statusHorarios.textContent = "Não há horários livres nesta data. Tente outro dia.";
    return;
  }

  horarios.forEach((faixa) => {
    const inicio = hhmm(faixa.inicio);
    const fim = hhmm(faixa.fim);

    const rotulo = document.createElement("label");
    rotulo.className = "horario";

    const radio = document.createElement("input");
    radio.type = "radio";
    radio.name = "horario";
    radio.value = inicio;
    radio.addEventListener("change", () => {
      horarioEscolhido = { inicio, fim };
      botaoConfirmar.disabled = false;
      atualizarResumo();
    });

    const texto = document.createElement("span");
    texto.textContent = inicio;

    rotulo.append(radio, texto);
    listaHorarios.append(rotulo);
  });

  statusHorarios.textContent =
    horarios.length + (horarios.length === 1 ? " horário livre" : " horários livres") +
    ". Consultas de " + resposta.dados.duracaoMinutos + " minutos.";
}

async function carregarEspecialidades() {
  const resposta = await chamarApi("/especialidades");

  if (!resposta.ok || !Array.isArray(resposta.dados)) {
    selEspecialidade.replaceChildren(new Option("Indisponível no momento", ""));
    const texto = (resposta.dados && resposta.dados.mensagem) ||
      "Não foi possível carregar as especialidades.";
    Formulario.mostrarMensagem(mensagem, texto, "erro");
    return;
  }

  if (resposta.dados.length === 0) {
    selEspecialidade.replaceChildren(new Option("Nenhuma especialidade cadastrada", ""));
    Formulario.mostrarMensagem(mensagem, "Ainda não há especialidades cadastradas.", "erro");
    return;
  }

  preencherSelect(selEspecialidade, "Selecione...", resposta.dados, (e) => {
    const opcao = new Option(e.nome + " (" + e.duracaoMinutos + " min)", String(e.id));
    opcao.dataset.nome = e.nome;
    opcao.dataset.duracao = String(e.duracaoMinutos);
    return opcao;
  });
  selEspecialidade.disabled = false;
}

selEspecialidade.addEventListener("change", async () => {
  Formulario.limparErros(form);
  Formulario.mostrarMensagem(mensagem, "", "");
  limparHorarios();
  reiniciarMedicos("Escolha a especialidade primeiro");

  const id = selEspecialidade.value;
  if (!id) return;

  const meuPedido = ++pedidoMedicos;
  reiniciarMedicos("Carregando médicos...");

  const resposta = await chamarApi("/medicos?especialidadeId=" + encodeURIComponent(id));
  if (meuPedido !== pedidoMedicos) return; // a pessoa já escolheu outra especialidade

  if (!resposta.ok || !Array.isArray(resposta.dados)) {
    reiniciarMedicos("Indisponível no momento");
    const texto = (resposta.dados && resposta.dados.mensagem) ||
      "Não foi possível carregar os médicos.";
    Formulario.mostrarMensagem(mensagem, texto, "erro");
    return;
  }

  if (resposta.dados.length === 0) {
    reiniciarMedicos("Nenhum médico nesta especialidade");
    return;
  }

  preencherSelect(selMedico, "Selecione...", resposta.dados, (m) => {
    const opcao = new Option(m.nome + " (CRM " + m.crm + ")", String(m.id));
    opcao.dataset.nome = m.nome;
    return opcao;
  });
  selMedico.disabled = false;
});

selMedico.addEventListener("change", () => {
  Formulario.mostrarMensagem(mensagem, "", "");
  carregarHorarios();
});

const erroData = document.getElementById("erro-data");

// Devolve a mensagem de erro da data (ou "" se estiver tudo certo)
function validarData(texto) {
  if (!texto) return "";
  if (Number(texto.slice(0, 4)) < 1000) {
    return "Digite o ano com 4 dígitos, por exemplo 2026.";
  }
  if (texto < dataDeHoje()) {
    return "Escolha uma data a partir de hoje.";
  }
  return "";
}

function mostrarErroDaData(texto) {
  erroData.textContent = texto;
  if (texto) campoData.setAttribute("aria-invalid", "true");
  else campoData.removeAttribute("aria-invalid");
}

campoData.addEventListener("change", () => {
  // Não interfere enquanto o ano está incompleto.
  if (campoData.value && Number(campoData.value.slice(0, 4)) < 1000) return;

  Formulario.mostrarMensagem(mensagem, "", "");
  mostrarErroDaData(validarData(campoData.value));
  carregarHorarios();
});

// Avisa sobre o ano incompleto ao sair do campo.
campoData.addEventListener("blur", () => {
  if (campoData.value) mostrarErroDaData(validarData(campoData.value));
});

form.addEventListener("submit", async (evento) => {
  evento.preventDefault();
  if (!horarioEscolhido || !selMedico.value || !campoData.value) return;

  Formulario.limparErros(form);
  Formulario.mostrarMensagem(mensagem, "", "");
  botaoConfirmar.disabled = true; // evita clique duplo
  botaoConfirmar.textContent = "Agendando...";

  const medicoId = Number(selMedico.value);
  const nomeMedico = selMedico.selectedOptions[0].dataset.nome;
  const nomeEspecialidade = selEspecialidade.selectedOptions[0].dataset.nome;
  const data = campoData.value;
  const inicio = horarioEscolhido.inicio;
  const offset = obterOffsetSaoPaulo(data, inicio);

  // O paciente NÃO vai no corpo: a API descobre quem é pelo token
  // Envia com offset explícito de São Paulo para evitar ambiguidade de fuso.
  const resposta = await chamarApi("/consultas", {
    metodo: "POST",
    corpo: { medicoId, dataHoraInicio: data + "T" + inicio + ":00" + offset },
  });

  botaoConfirmar.textContent = "Confirmar agendamento";

  if (resposta.ok) {
    await carregarHorarios(); // o horário agendado deixa de aparecer na lista
    const dados = resposta.dados || {};
    Formulario.mostrarMensagem(mensagem, "Consulta agendada com sucesso!", "ok");
    confirmacao.textContent =
      (dados.especialidade || nomeEspecialidade) + " com " + (dados.medico || nomeMedico) +
      ", " + formatarData(data) + ", às " + inicio + ".";
    confirmacao.hidden = false;
    return;
  }

  const texto = resposta.status === 403
    ? "Somente pacientes podem agendar consultas."
    : (resposta.dados && resposta.dados.mensagem) || "Não foi possível agendar. Tente novamente.";
  Formulario.mostrarMensagem(mensagem, texto, "erro");
  await carregarHorarios(); // a lista pode estar desatualizada (ex.: alguém pegou o horário)
});

async function iniciar() {
  if (!Sessao.estaLogado()) {
    window.location.replace("login.html");
    return;
  }

  campoData.min = dataDeHoje();

  const eu = await chamarApi("/me");
  if (!eu.ok) {
    form.hidden = true;
    const texto = (eu.dados && eu.dados.mensagem) || "Não foi possível verificar a sua conta.";
    Formulario.mostrarMensagem(mensagem, texto, "erro");
    return;
  }

  if (eu.dados.perfil !== "PACIENTE") {
    form.hidden = true;
    Formulario.mostrarMensagem(mensagem, "Somente pacientes podem agendar consultas.", "erro");
    return;
  }

  await carregarEspecialidades();
}

iniciar();