const form = document.getElementById("form-cadastro");
const mensagem = document.getElementById("mensagem");
const botao = document.getElementById("cadastrar");
const tituloTermo = document.getElementById("titulo-termo");
const textoTermo = document.getElementById("texto-termo");
const aceite = form.elements.consentimentoLgpd;

const MENSAGEM_ERRO_TERMO =
  "Não foi possível carregar o termo de consentimento. Recarregue a página para tentar novamente.";

let termoAtual = null;
let enviando = false;

// A data de nascimento não pode ser de hoje nem do futuro
(function limitarDataDeNascimento() {
  const ontem = new Date();
  ontem.setDate(ontem.getDate() - 1);
  const mes = String(ontem.getMonth() + 1).padStart(2, "0");
  const dia = String(ontem.getDate()).padStart(2, "0");
  form.elements.dataNascimento.max = ontem.getFullYear() + "-" + mes + "-" + dia;
})();

function termoValido(termo) {
  return Boolean(
    termo &&
      typeof termo.versao === "string" && termo.versao.trim() !== "" &&
      typeof termo.titulo === "string" && termo.titulo.trim() !== "" &&
      typeof termo.texto === "string" && termo.texto.trim() !== "" &&
      typeof termo.hash === "string" && termo.hash.trim() !== ""
  );
}

function atualizarBotao() {
  botao.disabled = !termoValido(termoAtual) || !aceite.checked || enviando;
}

function mostrarErroDoTermo() {
  termoAtual = null;
  tituloTermo.textContent = "Termo de consentimento";
  textoTermo.textContent = MENSAGEM_ERRO_TERMO;
  aceite.checked = false;
  aceite.disabled = true;
  atualizarBotao();
  Formulario.mostrarMensagem(mensagem, MENSAGEM_ERRO_TERMO, "erro");
}

// O termo vem da API: assim o texto exibido é o mesmo que o servidor registra
async function carregarTermo() {
  termoAtual = null;
  aceite.disabled = true;
  atualizarBotao();

  tituloTermo.textContent = "Termo de consentimento";
  textoTermo.textContent = "Carregando o termo...";

  let resposta;
  try {
    resposta = await chamarApi("/termo-lgpd");
  } catch (erro) {
    resposta = null;
  }

  if (!resposta || !resposta.ok || !termoValido(resposta.dados)) {
    mostrarErroDoTermo();
    return;
  }

  const dados = resposta.dados;
  tituloTermo.textContent = dados.titulo + " (versão " + dados.versao + ")";
  textoTermo.textContent = dados.texto;
  termoAtual = {
    versao: dados.versao,
    titulo: dados.titulo,
    texto: dados.texto,
    hash: dados.hash,
  };
  aceite.disabled = false;
  atualizarBotao();
}

aceite.addEventListener("change", atualizarBotao);

form.addEventListener("submit", async (evento) => {
  evento.preventDefault();

  if (!termoValido(termoAtual) || !aceite.checked || enviando) {
    atualizarBotao();
    return;
  }

  enviando = true;
  atualizarBotao();
  Formulario.limparErros(form);
  Formulario.mostrarMensagem(mensagem, "", "");

  const corpo = {
    nome: form.elements.nome.value.trim(),
    email: form.elements.email.value.trim(),
    senha: form.elements.senha.value,
    cpf: form.elements.cpf.value.replace(/\D/g, ""),
    telefone: form.elements.telefone.value.trim(),
    dataNascimento: form.elements.dataNascimento.value || null,
    consentimentoLgpd: true,
    termoVersao: termoAtual.versao,
    termoHash: termoAtual.hash,
  };

  let resposta;
  try {
    resposta = await chamarApi("/pacientes", {
      metodo: "POST",
      corpo,
    });
  } catch (erro) {
    resposta = { ok: false, status: 0, dados: null };
  }

  if (resposta.ok) {
    window.location.href = "login.html?cadastro=ok";
    return;
  }

  enviando = false;
  atualizarBotao();

  if (resposta.status === 400 && resposta.dados && resposta.dados.erros) {
    Formulario.mostrarMensagem(mensagem, "Confira os campos destacados.", "erro");
    Formulario.mostrarErrosDosCampos(form, resposta.dados.erros);
  } else {
    const texto =
      (resposta.dados && resposta.dados.mensagem) ||
      "Não foi possível criar a conta. Tente novamente.";
    Formulario.mostrarMensagem(mensagem, texto, "erro");
  }
});

aceite.checked = false;
carregarTermo();
