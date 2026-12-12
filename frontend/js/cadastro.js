const form = document.getElementById("form-cadastro");
const mensagem = document.getElementById("mensagem");
const botao = document.getElementById("cadastrar");

// A data de nascimento não pode ser de hoje nem do futuro
(function limitarDataDeNascimento() {
  const ontem = new Date();
  ontem.setDate(ontem.getDate() - 1);
  const mes = String(ontem.getMonth() + 1).padStart(2, "0");
  const dia = String(ontem.getDate()).padStart(2, "0");
  form.elements.dataNascimento.max = ontem.getFullYear() + "-" + mes + "-" + dia;
})();

// O termo vem da API: assim o texto exibido é o mesmo que o servidor registra
async function carregarTermo() {
  const area = document.getElementById("texto-termo");
  const titulo = document.getElementById("titulo-termo");
  const resposta = await chamarApi("/termo-lgpd");

  if (resposta.ok) {
    titulo.textContent = resposta.dados.titulo + " (versão " + resposta.dados.versao + ")";
    area.textContent = resposta.dados.texto;
  } else {
    area.textContent = "Não foi possível carregar o termo agora. Recarregue a página.";
  }
}

form.addEventListener("submit", async (evento) => {
  evento.preventDefault();
  Formulario.limparErros(form);
  Formulario.mostrarMensagem(mensagem, "", "");
  botao.disabled = true;

  const resposta = await chamarApi("/pacientes", {
    metodo: "POST",
    corpo: {
      nome: form.elements.nome.value.trim(),
      email: form.elements.email.value.trim(),
      senha: form.elements.senha.value,
      cpf: form.elements.cpf.value.replace(/\D/g, ""),
      telefone: form.elements.telefone.value.trim(),
      dataNascimento: form.elements.dataNascimento.value || null,
      consentimentoLgpd: form.elements.consentimentoLgpd.checked,
    },
  });

  botao.disabled = false;

  if (resposta.ok) {
    window.location.href = "login.html?cadastro=ok";
    return;
  }

  if (resposta.status === 400) {
    Formulario.mostrarMensagem(mensagem, "Confira os campos destacados.", "erro");
    Formulario.mostrarErrosDosCampos(form, resposta.dados && resposta.dados.erros);
  } else {
    const texto = (resposta.dados && resposta.dados.mensagem) || "Não foi possível criar a conta. Tente novamente.";
    Formulario.mostrarMensagem(mensagem, texto, "erro");
  }
});

carregarTermo();