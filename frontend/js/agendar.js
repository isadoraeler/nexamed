const form = document.getElementById("form-agendamento");
const mensagem = document.getElementById("mensagem");
const resumo = document.getElementById("resumo");
const selEspecialidade = form.elements.especialidade;
const selMedico = form.elements.medico;
const campoData = form.elements.data;

// Cada escolha de especialidade ganha um número. Se uma resposta antiga chegar
// depois de a pessoa já ter escolhido outra especialidade, ela é ignorada.
let pedidoMedicos = 0;

function paraISO(data) {
  const mes = String(data.getMonth() + 1).padStart(2, "0");
  const dia = String(data.getDate()).padStart(2, "0");
  return data.getFullYear() + "-" + mes + "-" + dia;
}

function dataDeHoje() {
  return paraISO(new Date());
}

// Limite para agendar: 1 ano a partir de hoje (inclusive).
function dataMaxima() {
  const limite = new Date();
  limite.setFullYear(limite.getFullYear() + 1);
  return paraISO(limite);
}

// Usa a validade nativa do campo (min/max), que compara datas de verdade
// e não texto. Assim anos com 5 ou 6 dígitos também são classificados certo.
// Retorna: "vazia", "incompleta", "passada", "alem" ou "ok".
function estadoData() {
  if (campoData.validity.badInput) return "incompleta";
  if (!campoData.value) return "vazia";
  if (campoData.validity.rangeUnderflow) return "passada";
  if (campoData.validity.rangeOverflow) return "alem";
  return "ok";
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

function preencherSelect(select, textoInicial, itens, criarOpcao) {
  select.replaceChildren(new Option(textoInicial, ""));
  itens.forEach((item) => select.add(criarOpcao(item)));
}

function reiniciarMedicos(texto) {
  selMedico.replaceChildren(new Option(texto, ""));
  selMedico.disabled = true;
}

function atualizarResumo() {
  const especialidade = selEspecialidade.selectedOptions[0];
  const medico = selMedico.selectedOptions[0];
  const completo =
    selEspecialidade.value && selMedico.value && estadoData() === "ok";

  if (!completo) {
    resumo.hidden = true;
    resumo.textContent = "";
    return;
  }

  resumo.textContent =
    "Você escolheu: " + especialidade.dataset.nome +
    " com " + medico.dataset.nome +
    ", " + formatarData(campoData.value) +
    " (consulta de " + especialidade.dataset.duracao + " minutos).";
  resumo.hidden = false;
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
  reiniciarMedicos("Escolha a especialidade primeiro");
  atualizarResumo();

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

selMedico.addEventListener("change", atualizarResumo);

// Monta a mensagem de erro a partir do estado atual do campo. Como depende só
// do estado, o resultado é o mesmo qualquer que seja a ordem de "change" e "blur".
function textoErroData() {
  const estado = estadoData();
  if (estado === "incompleta") return "Preencha dia, mês e ano.";
  if (estado === "passada") return "Escolha uma data a partir de hoje.";
  if (estado === "alem") {
    return "Escolha uma data até " + dataMaxima().split("-").reverse().join("/") + ".";
  }
  return "";
}

// Idempotente: só mexe no elemento quando a mensagem muda, para não reescrever
// o aria-live (o que poderia repetir ou perder o anúncio no leitor de tela).
function atualizarErroData() {
  const aviso = document.getElementById("erro-data");
  const texto = textoErroData();
  if (aviso.textContent === texto) return;

  if (texto) {
    // false = não devolver o foco ao campo, para a pessoa conseguir sair dele
    Formulario.mostrarErrosDosCampos(form, { data: texto }, false);
  } else {
    aviso.textContent = "";
    campoData.removeAttribute("aria-invalid");
  }
}

// Durante a digitação o Chrome dispara "change" a cada data parcial válida
// (ano 0002, 0020, 0202...). Por isso o "change" não cria erros novos: só
// reavalia um erro que já está na tela e atualiza o resumo.
campoData.addEventListener("change", () => {
  if (document.getElementById("erro-data").textContent) atualizarErroData();
  atualizarResumo();
});

// A mensagem de erro aparece quando a pessoa sai do campo.
campoData.addEventListener("blur", atualizarErroData);

// Enter dentro do formulário não deve recarregar a página
form.addEventListener("submit", (evento) => evento.preventDefault());

async function iniciar() {
  if (!Sessao.estaLogado()) {
    window.location.replace("login.html");
    return;
  }

  campoData.min = dataDeHoje();
  campoData.max = dataMaxima();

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