const mensagemGeral = document.getElementById("mensagem-geral");
const carregando = document.getElementById("carregando");
const painel = document.getElementById("painel");

const formEspecialidade = document.getElementById("form-especialidade");
const formMedico = document.getElementById("form-medico");
const formHorario = document.getElementById("form-horario");

const msgEspecialidade = document.getElementById("msg-especialidade");
const msgMedico = document.getElementById("msg-medico");
const msgHorario = document.getElementById("msg-horario");

const selMedicoEspecialidade = document.getElementById("med-especialidade");
const selHorarioMedico = document.getElementById("hor-medico");
const statusHorarios = document.getElementById("status-horarios");
const listaHorarios = document.getElementById("lista-horarios");

const NOMES_DIAS = {
  MONDAY: "Segunda-feira", TUESDAY: "Terça-feira", WEDNESDAY: "Quarta-feira",
  THURSDAY: "Quinta-feira", FRIDAY: "Sexta-feira", SATURDAY: "Sábado", SUNDAY: "Domingo",
};
const ORDEM_DIAS = Object.keys(NOMES_DIAS);

// Cada carregamento da lista de horários ganha um número: respostas antigas são ignoradas
let pedidoHorarios = 0;

function hhmm(hora) {
  return String(hora).slice(0, 5);
}

function preencherSelect(select, textoInicial, itens, criarOpcao) {
  const anterior = select.value;
  select.replaceChildren(new Option(textoInicial, ""));
  itens.forEach((item) => select.add(criarOpcao(item)));
  // mantém a escolha anterior, se ela ainda existir
  if ([...select.options].some((o) => o.value === anterior)) select.value = anterior;
}

// Mostra o erro de uma chamada: erros por campo (400) ou a mensagem da API
function mostrarErroDaApi(form, elementoMensagem, resposta, textoPadrao) {
  if (resposta.status === 400 && resposta.dados && resposta.dados.erros) {
    Formulario.mostrarMensagem(elementoMensagem, "Confira os campos destacados.", "erro");
    Formulario.mostrarErrosDosCampos(form, resposta.dados.erros);
    return;
  }
  const texto = (resposta.dados && resposta.dados.mensagem) || textoPadrao;
  Formulario.mostrarMensagem(elementoMensagem, texto, "erro");
}

async function carregarEspecialidades() {
  const resposta = await chamarApi("/especialidades");
  if (!resposta.ok || !Array.isArray(resposta.dados)) {
    selMedicoEspecialidade.replaceChildren(new Option("Indisponível no momento", ""));
    return;
  }
  preencherSelect(selMedicoEspecialidade, "Selecione...", resposta.dados, (e) =>
    new Option(e.nome + " (" + e.duracaoMinutos + " min)", String(e.id)));
}

async function carregarMedicos() {
  const resposta = await chamarApi("/medicos");
  if (!resposta.ok || !Array.isArray(resposta.dados)) {
    selHorarioMedico.replaceChildren(new Option("Indisponível no momento", ""));
    return;
  }
  if (resposta.dados.length === 0) {
    selHorarioMedico.replaceChildren(new Option("Nenhum médico cadastrado", ""));
    return;
  }
  preencherSelect(selHorarioMedico, "Selecione...", resposta.dados, (m) =>
    new Option(m.nome + " (CRM " + m.crm + ") - " + m.especialidade, String(m.id)));
}

async function carregarHorarios() {
  const meuPedido = ++pedidoHorarios;
  listaHorarios.replaceChildren();
  statusHorarios.textContent = "";

  const medicoId = selHorarioMedico.value;
  if (!medicoId) return;

  statusHorarios.textContent = "Carregando horários...";
  const resposta = await chamarApi("/medicos/" + encodeURIComponent(medicoId) + "/horarios");
  if (meuPedido !== pedidoHorarios) return; // a escolha mudou enquanto esperava

  if (!resposta.ok || !Array.isArray(resposta.dados)) {
    statusHorarios.textContent = "Não foi possível carregar os horários.";
    return;
  }
  if (resposta.dados.length === 0) {
    statusHorarios.textContent = "Este médico ainda não tem horários de atendimento.";
    return;
  }

  statusHorarios.textContent = "";
  const horarios = [...resposta.dados].sort((a, b) =>
    ORDEM_DIAS.indexOf(a.diaSemana) - ORDEM_DIAS.indexOf(b.diaSemana) ||
    hhmm(a.horaInicio).localeCompare(hhmm(b.horaInicio)));

  horarios.forEach((h) => {
    const item = document.createElement("li");
    item.textContent = (NOMES_DIAS[h.diaSemana] || h.diaSemana) + ": " +
      hhmm(h.horaInicio) + " às " + hhmm(h.horaFim);
    listaHorarios.append(item);
  });
}

formEspecialidade.addEventListener("submit", async (evento) => {
  evento.preventDefault();
  Formulario.limparErros(formEspecialidade);
  Formulario.mostrarMensagem(msgEspecialidade, "", "");
  const botao = document.getElementById("btn-especialidade");
  botao.disabled = true;

  const duracao = formEspecialidade.elements.duracaoMinutos.value;
  const resposta = await chamarApi("/especialidades", {
    metodo: "POST",
    corpo: {
      nome: formEspecialidade.elements.nome.value.trim(),
      duracaoMinutos: duracao === "" ? null : Number(duracao),
    },
  });

  botao.disabled = false;

  if (resposta.ok) {
    formEspecialidade.reset();
    Formulario.mostrarMensagem(msgEspecialidade, "Especialidade cadastrada com sucesso.", "ok");
    await carregarEspecialidades();
    return;
  }
  mostrarErroDaApi(formEspecialidade, msgEspecialidade, resposta,
    "Não foi possível cadastrar a especialidade.");
});

formMedico.addEventListener("submit", async (evento) => {
  evento.preventDefault();
  Formulario.limparErros(formMedico);
  Formulario.mostrarMensagem(msgMedico, "", "");
  const botao = document.getElementById("btn-medico");
  botao.disabled = true;

  const especialidade = formMedico.elements.especialidadeId.value;
  const resposta = await chamarApi("/medicos", {
    metodo: "POST",
    corpo: {
      nome: formMedico.elements.nome.value.trim(),
      email: formMedico.elements.email.value.trim(),
      senha: formMedico.elements.senha.value,
      crm: formMedico.elements.crm.value.trim().toUpperCase(),
      especialidadeId: especialidade === "" ? null : Number(especialidade),
    },
  });

  botao.disabled = false;
  formMedico.elements.senha.value = ""; // a senha nunca fica na tela, com sucesso ou erro

  if (resposta.ok) {
    formMedico.reset();
    Formulario.mostrarMensagem(msgMedico, "Médico cadastrado com sucesso.", "ok");
    await carregarMedicos();
    return;
  }
  mostrarErroDaApi(formMedico, msgMedico, resposta, "Não foi possível cadastrar o médico.");
});

formHorario.addEventListener("submit", async (evento) => {
  evento.preventDefault();
  Formulario.limparErros(formHorario);
  Formulario.mostrarMensagem(msgHorario, "", "");

  const medicoId = formHorario.elements.medicoId.value;
  if (!medicoId) {
    Formulario.mostrarMensagem(msgHorario, "Escolha um médico.", "erro");
    formHorario.elements.medicoId.focus();
    return;
  }

  const botao = document.getElementById("btn-horario");
  botao.disabled = true;

  const resposta = await chamarApi("/medicos/" + encodeURIComponent(medicoId) + "/horarios", {
    metodo: "POST",
    corpo: {
      diaSemana: formHorario.elements.diaSemana.value,
      horaInicio: formHorario.elements.horaInicio.value || null,
      horaFim: formHorario.elements.horaFim.value || null,
    },
  });

  botao.disabled = false;

  if (resposta.ok) {
    formHorario.elements.horaInicio.value = "";
    formHorario.elements.horaFim.value = "";
    Formulario.mostrarMensagem(msgHorario, "Horário cadastrado com sucesso.", "ok");
    await carregarHorarios();
    return;
  }
  mostrarErroDaApi(formHorario, msgHorario, resposta, "Não foi possível cadastrar o horário.");
});

selHorarioMedico.addEventListener("change", () => {
  Formulario.mostrarMensagem(msgHorario, "", "");
  carregarHorarios();
});

async function iniciar() {
  if (!Sessao.estaLogado()) {
    window.location.replace("login.html");
    return;
  }

  const eu = await chamarApi("/me");
  carregando.hidden = true;

  if (!eu.ok) {
    const texto = (eu.dados && eu.dados.mensagem) || "Não foi possível verificar a sua conta.";
    Formulario.mostrarMensagem(mensagemGeral, texto, "erro");
    return;
  }

  // Esconder a tela não protege nada: quem protege é a API (403). Isto só evita confusão.
  if (eu.dados.perfil !== "ADMIN") {
    Formulario.mostrarMensagem(
      mensagemGeral, "Somente administradores podem acessar esta página.", "erro");
    return;
  }

  painel.hidden = false;
  await Promise.all([carregarEspecialidades(), carregarMedicos()]);
}

iniciar();