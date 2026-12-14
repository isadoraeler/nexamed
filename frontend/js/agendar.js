const form = document.getElementById("form-agendamento");
const mensagem = document.getElementById("mensagem");
const resumo = document.getElementById("resumo");
const selEspecialidade = form.elements.especialidade;
const selMedico = form.elements.medico;
const campoData = form.elements.data;

// Cada escolha de especialidade ganha um número. Se uma resposta antiga chegar
// depois de a pessoa já ter escolhido outra especialidade, ela é ignorada.
let pedidoMedicos = 0;

function dataDeHoje() {
  const hoje = new Date();
  const mes = String(hoje.getMonth() + 1).padStart(2, "0");
  const dia = String(hoje.getDate()).padStart(2, "0");
  return hoje.getFullYear() + "-" + mes + "-" + dia;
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
  const data = campoData.value;
  const completo =
    selEspecialidade.value && selMedico.value && data && data >= dataDeHoje();

  if (!completo) {
    resumo.hidden = true;
    resumo.textContent = "";
    return;
  }

  resumo.textContent =
    "Você escolheu: " + especialidade.dataset.nome +
    " com " + medico.dataset.nome +
    ", " + formatarData(data) +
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

campoData.addEventListener("change", () => {
  Formulario.limparErros(form);
  if (campoData.value && campoData.value < dataDeHoje()) {
    Formulario.mostrarErrosDosCampos(form, { data: "Escolha uma data a partir de hoje." });
  }
  atualizarResumo();
});

// Enter dentro do formulário não deve recarregar a página
form.addEventListener("submit", (evento) => evento.preventDefault());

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