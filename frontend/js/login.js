const form = document.getElementById("form-login");
const mensagem = document.getElementById("mensagem");
const botao = document.getElementById("entrar");

// Quem já está logado não precisa ver o login
if (Sessao.estaLogado()) {
  window.location.replace("index.html");
}

// Aviso depois de um cadastro bem-sucedido
if (new URLSearchParams(window.location.search).get("cadastro") === "ok") {
  Formulario.mostrarMensagem(mensagem, "Cadastro realizado! Entre com seu e-mail e senha.", "ok");
}

form.addEventListener("submit", async (evento) => {
  evento.preventDefault();
  Formulario.limparErros(form);
  Formulario.mostrarMensagem(mensagem, "", "");
  botao.disabled = true;

  const resposta = await chamarApi("/login", {
    metodo: "POST",
    corpo: {
      email: form.elements.email.value.trim(),
      senha: form.elements.senha.value,
    },
  });

  botao.disabled = false;

  if (resposta.ok) {
    Sessao.salvar(resposta.dados);
    window.location.href = "index.html";
    return;
  }

  // A senha digitada nunca fica na tela depois de uma tentativa
  form.elements.senha.value = "";

  if (resposta.status === 400) {
    Formulario.mostrarMensagem(mensagem, "Confira os campos destacados.", "erro");
    Formulario.mostrarErrosDosCampos(form, resposta.dados && resposta.dados.erros);
  } else {
    const texto = (resposta.dados && resposta.dados.mensagem) || "Não foi possível entrar. Tente novamente.";
    Formulario.mostrarMensagem(mensagem, texto, "erro");
    form.elements.senha.focus();
  }
});