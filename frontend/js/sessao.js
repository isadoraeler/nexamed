// Guarda o token da sessão em sessionStorage: some ao fechar a aba.
// (localStorage persistiria e ficaria mais exposto a ataques XSS.)
const Sessao = {
  CHAVE: "nexamed.sessao",

  salvar(login) {
    const expiraEm = Date.now() + login.expiraEmMinutos * 60 * 1000;
    try {
      sessionStorage.setItem(this.CHAVE, JSON.stringify({ token: login.token, expiraEm }));
    } catch (erro) {
      // armazenamento indisponível: a pessoa precisará entrar de novo
    }
  },

  ler() {
    try {
      const bruto = sessionStorage.getItem(this.CHAVE);
      return bruto ? JSON.parse(bruto) : null;
    } catch (erro) {
      return null;
    }
  },

  obterToken() {
    const sessao = this.ler();
    if (!sessao) return null;
    if (Date.now() >= sessao.expiraEm) {
      this.limpar();
      return null;
    }
    return sessao.token;
  },

  estaLogado() {
    return this.obterToken() !== null;
  },

  limpar() {
    try {
      sessionStorage.removeItem(this.CHAVE);
    } catch (erro) {
      // nada a fazer
    }
  },
};