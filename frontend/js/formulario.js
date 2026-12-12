// Funções comuns aos formulários de login e de cadastro.
const Formulario = {
  limparErros(form) {
    form.querySelectorAll("[data-erro-de]").forEach((aviso) => {
      aviso.textContent = "";
    });
    form.querySelectorAll("[aria-invalid]").forEach((campo) => {
      campo.removeAttribute("aria-invalid");
    });
  },

  // Mostra cada mensagem de erro da API ao lado do campo correspondente.
  mostrarErrosDosCampos(form, erros) {
    if (!erros) return;
    let primeiro = null;
    form.querySelectorAll("[data-erro-de]").forEach((aviso) => {
      const nome = aviso.dataset.erroDe;
      if (Object.prototype.hasOwnProperty.call(erros, nome)) {
        aviso.textContent = String(erros[nome]);
        const campo = form.elements.namedItem(nome);
        if (campo) {
          campo.setAttribute("aria-invalid", "true");
          if (!primeiro) primeiro = campo;
        }
      }
    });
    if (primeiro) primeiro.focus();
  },

  // tipo: "ok", "erro" ou "" (para limpar)
  mostrarMensagem(elemento, texto, tipo) {
    elemento.textContent = texto;
    elemento.className = tipo ? "mensagem " + tipo : "mensagem";
  },
};