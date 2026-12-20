const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { createContext, runInContext } = require('node:vm');

// ============================================================================
// TESTES DO CADASTRO LGPD — A-03
// Executam os arquivos reais do frontend em um contexto vm do Node, com fetch
// simulado para controlar GET /termo-lgpd e POST /pacientes.
// ============================================================================

const RAIZ = path.resolve(__dirname, '..');
const ARQUIVOS = ['config.js', 'sessao.js', 'api.js', 'formulario.js', 'cadastro.js'];

const HASH_OFICIAL = '0123456789abcdef'.repeat(4);
const TERMO = {
  versao: '1.0',
  titulo: 'Termo de consentimento para tratamento de dados pessoais',
  texto: 'Texto oficial do termo de consentimento para tratamento de dados pessoais.',
  atualizadoEm: '2026-12-19',
  hash: HASH_OFICIAL,
};

function respostaHttp(status, corpo) {
  return {
    ok: status >= 200 && status < 300,
    status,
    text: async () => (corpo === undefined ? '' : JSON.stringify(corpo)),
  };
}

function criarDeferred() {
  let resolver;
  let rejeitar;
  const promise = new Promise((resolve, reject) => {
    resolver = resolve;
    rejeitar = reject;
  });
  return { promise, resolve: resolver, reject: rejeitar };
}

function criarElemento(id) {
  return {
    id,
    textContent: '',
    value: '',
    disabled: false,
    checked: false,
    max: '',
    dataset: {},
    className: '',
    attributes: {},
    listeners: {},
    addEventListener(tipo, funcao) {
      if (!this.listeners[tipo]) this.listeners[tipo] = [];
      this.listeners[tipo].push(funcao);
    },
    disparar(tipo, evento = {}) {
      const ouvintes = this.listeners[tipo] || [];
      return ouvintes.map((funcao) => funcao.call(this, evento));
    },
    setAttribute(nome, valor) {
      this.attributes[nome] = String(valor);
    },
    removeAttribute(nome) {
      delete this.attributes[nome];
    },
    focus() {
      this.focado = true;
    },
  };
}

function criarElementosCadastro() {
  const form = criarElemento('form-cadastro');
  const campos = {};
  const nomesCampos = [
    'nome',
    'email',
    'senha',
    'cpf',
    'telefone',
    'dataNascimento',
    'consentimentoLgpd',
  ];

  for (const nome of nomesCampos) {
    const campo = criarElemento(nome);
    campo.name = nome;
    campos[nome] = campo;
  }

  campos.nome.value = 'Ana Teste';
  campos.email.value = 'ana@teste.com';
  campos.senha.value = 'Senha1234';
  campos.cpf.value = '987.654.321-00';
  campos.telefone.value = '27999990000';
  campos.dataNascimento.value = '1998-03-10';
  campos.consentimentoLgpd.type = 'checkbox';
  campos.consentimentoLgpd.disabled = true; // igual ao HTML inicial

  const elements = {};
  for (const nome of nomesCampos) {
    elements[nome] = campos[nome];
  }
  elements.namedItem = (nome) => campos[nome] || null;
  form.elements = elements;

  const avisos = {};
  for (const nome of nomesCampos) {
    const aviso = criarElemento('erro-' + nome);
    aviso.dataset = { erroDe: nome };
    avisos[nome] = aviso;
  }

  form.querySelectorAll = (seletor) => {
    if (seletor === '[data-erro-de]') return Object.values(avisos);
    if (seletor === '[aria-invalid]') {
      return Object.values(campos).filter((campo) =>
        Object.prototype.hasOwnProperty.call(campo.attributes, 'aria-invalid'));
    }
    return [];
  };

  const elementos = {
    'form-cadastro': form,
    'mensagem': criarElemento('mensagem'),
    'cadastrar': criarElemento('cadastrar'),
    'titulo-termo': criarElemento('titulo-termo'),
    'texto-termo': criarElemento('texto-termo'),
  };
  elementos['cadastrar'].disabled = true; // igual ao HTML inicial

  return { elementos, form, campos, avisos };
}

function executarCadastro(responderFetch) {
  const { elementos, form, campos, avisos } = criarElementosCadastro();
  const chamadas = [];
  const janela = { location: { href: '' } };

  const contexto = createContext({
    window: janela,
    document: {
      getElementById(id) {
        if (!(id in elementos)) elementos[id] = criarElemento(id);
        return elementos[id];
      },
    },
    fetch: (url, opcoes = {}) => {
      chamadas.push({
        url,
        method: opcoes.method || 'GET',
        headers: { ...(opcoes.headers || {}) },
        body: opcoes.body,
      });
      return Promise.resolve().then(() => responderFetch(url, opcoes));
    },
    sessionStorage: {
      getItem: () => null,
      setItem: () => {},
      removeItem: () => {},
    },
    console,
  });

  for (const arquivo of ARQUIVOS) {
    const codigo = fs.readFileSync(path.join(RAIZ, 'js', arquivo), 'utf8');
    runInContext(codigo, contexto);
  }

  return { contexto, elementos, form, campos, avisos, chamadas, janela };
}

function aguardar() {
  return new Promise((resolve) => setImmediate(resolve));
}

function marcarAceite(campos, marcado) {
  campos.consentimentoLgpd.checked = marcado;
  campos.consentimentoLgpd.disparar('change', {});
}

function dispararSubmit(form) {
  const evento = {
    preventDefault() {
      this.preventDefaultChamado = true;
    },
  };
  const retornos = form.disparar('submit', evento);
  return { evento, retornos };
}

async function submeter(form) {
  const { evento, retornos } = dispararSubmit(form);
  await Promise.all(retornos);
  return evento;
}

const chamadasPost = (env) => env.chamadas.filter((c) => c.url.endsWith('/pacientes'));

// ============================================================================
// TESTES
// ============================================================================

async function testeGetSucessoExibeTermo() {
  const env = executarCadastro((url) => {
    if (url.endsWith('/termo-lgpd')) return respostaHttp(200, TERMO);
    throw new Error('URL inesperada: ' + url);
  });
  await aguardar();

  assert.strictEqual(env.chamadas.length, 1);
  assert.strictEqual(env.chamadas[0].method, 'GET');
  assert.ok(env.chamadas[0].url.endsWith('/termo-lgpd'));
  assert.strictEqual(
    env.elementos['titulo-termo'].textContent,
    TERMO.titulo + ' (versão ' + TERMO.versao + ')'
  );
  assert.strictEqual(env.elementos['texto-termo'].textContent, TERMO.texto);
  assert.strictEqual(env.campos.consentimentoLgpd.checked, false);
  assert.strictEqual(env.campos.consentimentoLgpd.disabled, false);
  assert.strictEqual(env.elementos['cadastrar'].disabled, true);
}

async function testeGetComFalhaHttpBloqueiaCadastro() {
  const env = executarCadastro((url) => {
    if (url.endsWith('/termo-lgpd')) return respostaHttp(503, { mensagem: 'indisponível' });
    throw new Error('Não deveria chamar ' + url);
  });
  await aguardar();

  assert.strictEqual(env.elementos['cadastrar'].disabled, true);
  assert.strictEqual(env.campos.consentimentoLgpd.disabled, true);
  assert.match(env.elementos['texto-termo'].textContent, /não foi possível carregar o termo/i);
  assert.match(env.elementos['mensagem'].textContent, /não foi possível carregar o termo/i);
  assert.strictEqual(env.elementos['mensagem'].className, 'mensagem erro');

  env.campos.consentimentoLgpd.checked = true;
  env.campos.consentimentoLgpd.disparar('change', {});
  assert.strictEqual(env.elementos['cadastrar'].disabled, true);

  const evento = await submeter(env.form);
  assert.strictEqual(evento.preventDefaultChamado, true);
  assert.strictEqual(env.chamadas.length, 1);
  assert.strictEqual(env.janela.location.href, '');
  assert.strictEqual(env.campos.nome.value, 'Ana Teste');
}

async function testeGetComFalhaDeRedeBloqueiaCadastro() {
  const env = executarCadastro((url) => {
    if (url.endsWith('/termo-lgpd')) throw new Error('offline');
    throw new Error('Não deveria chamar ' + url);
  });
  await aguardar();

  assert.strictEqual(env.elementos['cadastrar'].disabled, true);
  assert.strictEqual(env.campos.consentimentoLgpd.disabled, true);
  assert.match(env.elementos['texto-termo'].textContent, /não foi possível carregar o termo/i);

  const evento = await submeter(env.form);
  assert.strictEqual(evento.preventDefaultChamado, true);
  assert.strictEqual(env.chamadas.length, 1);
  assert.strictEqual(env.janela.location.href, '');
}

async function testeBotaoDesabilitadoAntesDoCarregamento() {
  const respostaTermo = criarDeferred();
  const env = executarCadastro((url) => {
    if (url.endsWith('/termo-lgpd')) return respostaTermo.promise;
    throw new Error('URL inesperada: ' + url);
  });
  await aguardar();

  assert.strictEqual(env.elementos['cadastrar'].disabled, true);
  assert.strictEqual(env.campos.consentimentoLgpd.disabled, true);
  assert.strictEqual(env.elementos['texto-termo'].textContent, 'Carregando o termo...');
  assert.strictEqual(env.chamadas.length, 1);

  marcarAceite(env.campos, true);
  const evento = await submeter(env.form);
  assert.strictEqual(evento.preventDefaultChamado, true);
  assert.strictEqual(env.chamadas.length, 1);
  assert.strictEqual(env.elementos['cadastrar'].disabled, true);

  respostaTermo.resolve(respostaHttp(200, TERMO));
  await aguardar();
  assert.strictEqual(env.elementos['texto-termo'].textContent, TERMO.texto);
}

async function testeBotaoContinuaDesabilitadoSemAceite() {
  const env = executarCadastro((url) => {
    if (url.endsWith('/termo-lgpd')) return respostaHttp(200, TERMO);
    throw new Error('URL inesperada: ' + url);
  });
  await aguardar();

  assert.strictEqual(env.campos.consentimentoLgpd.checked, false);
  assert.strictEqual(env.elementos['cadastrar'].disabled, true);

  const evento = await submeter(env.form);
  assert.strictEqual(evento.preventDefaultChamado, true);
  assert.strictEqual(env.chamadas.length, 1);
  assert.strictEqual(env.janela.location.href, '');
}

async function testeAceiteHabilitaBotaoSomenteAposCarregamento() {
  const respostaTermo = criarDeferred();
  const env = executarCadastro((url) => {
    if (url.endsWith('/termo-lgpd')) return respostaTermo.promise;
    throw new Error('URL inesperada: ' + url);
  });
  await aguardar();

  marcarAceite(env.campos, true);
  assert.strictEqual(env.elementos['cadastrar'].disabled, true);

  respostaTermo.resolve(respostaHttp(200, TERMO));
  await aguardar();

  assert.strictEqual(env.campos.consentimentoLgpd.checked, true);
  assert.strictEqual(env.elementos['cadastrar'].disabled, false);
}

async function testeDesmarcarAceiteDesabilitaBotaoNovamente() {
  const env = executarCadastro((url) => {
    if (url.endsWith('/termo-lgpd')) return respostaHttp(200, TERMO);
    throw new Error('URL inesperada: ' + url);
  });
  await aguardar();

  marcarAceite(env.campos, true);
  assert.strictEqual(env.elementos['cadastrar'].disabled, false);

  marcarAceite(env.campos, false);
  assert.strictEqual(env.elementos['cadastrar'].disabled, true);

  const evento = await submeter(env.form);
  assert.strictEqual(evento.preventDefaultChamado, true);
  assert.strictEqual(env.chamadas.length, 1);
}

async function testeCadastroEnviaVersaoEHashExatos() {
  const termoEspecifico = {
    ...TERMO,
    versao: '2026.12-exato',
    hash: 'fedcba9876543210'.repeat(4),
  };

  const env = executarCadastro((url) => {
    if (url.endsWith('/termo-lgpd')) return respostaHttp(200, termoEspecifico);
    if (url.endsWith('/pacientes')) {
      return respostaHttp(201, {
        id: 1,
        nome: 'Ana Teste',
        email: 'ana@teste.com',
        cpf: '***.654.321-**',
      });
    }
    throw new Error('URL inesperada: ' + url);
  });
  await aguardar();
  marcarAceite(env.campos, true);
  await submeter(env.form);

  const posts = chamadasPost(env);
  assert.strictEqual(posts.length, 1);
  assert.strictEqual(posts[0].method, 'POST');
  assert.strictEqual(posts[0].headers['Content-Type'], 'application/json');

  const corpo = JSON.parse(posts[0].body);
  assert.strictEqual(corpo.termoVersao, termoEspecifico.versao);
  assert.strictEqual(corpo.termoHash, termoEspecifico.hash);
  assert.strictEqual(corpo.consentimentoLgpd, true);
  assert.strictEqual(corpo.nome, 'Ana Teste');
  assert.strictEqual(corpo.email, 'ana@teste.com');
  assert.strictEqual(corpo.senha, 'Senha1234');
  assert.strictEqual(corpo.cpf, '98765432100');
  assert.strictEqual(corpo.telefone, '27999990000');
  assert.strictEqual(corpo.dataNascimento, '1998-03-10');
  assert.strictEqual(env.janela.location.href, 'login.html?cadastro=ok');
}

async function testeDadosAusentesOuInvalidosDoTermoNaoPermitemEnvio() {
  const termosInvalidos = [
    { ...TERMO, hash: undefined },
    { ...TERMO, hash: '' },
    { ...TERMO, hash: '   ' },
    { ...TERMO, versao: null },
    { ...TERMO, versao: '' },
    { ...TERMO, texto: '' },
    { ...TERMO, titulo: '' },
  ];

  for (const termoInvalido of termosInvalidos) {
    const env = executarCadastro((url) => {
      if (url.endsWith('/termo-lgpd')) return respostaHttp(200, termoInvalido);
      throw new Error('Não deveria chamar ' + url);
    });
    await aguardar();

    assert.strictEqual(env.elementos['cadastrar'].disabled, true);
    assert.strictEqual(env.campos.consentimentoLgpd.disabled, true);
    assert.match(env.elementos['texto-termo'].textContent, /não foi possível carregar o termo/i);

    marcarAceite(env.campos, true);
    await submeter(env.form);
    assert.strictEqual(env.chamadas.length, 1);
    assert.strictEqual(env.janela.location.href, '');
  }
}

async function testeDadosAlteradosRejeitadosPeloBackendNaoConcluemCadastro() {
  const env = executarCadastro((url) => {
    if (url.endsWith('/termo-lgpd')) return respostaHttp(200, TERMO);
    if (url.endsWith('/pacientes')) {
      return respostaHttp(400, {
        mensagem:
          'Versão ou hash do termo não corresponde ao termo vigente. Informe o hash do termo vigente.',
      });
    }
    throw new Error('URL inesperada: ' + url);
  });
  await aguardar();
  marcarAceite(env.campos, true);
  await submeter(env.form);

  assert.strictEqual(chamadasPost(env).length, 1);
  assert.strictEqual(env.janela.location.href, '');
  assert.match(env.elementos['mensagem'].textContent, /não corresponde ao termo vigente/i);
  assert.strictEqual(env.elementos['mensagem'].className, 'mensagem erro');
  assert.strictEqual(env.campos.consentimentoLgpd.checked, true);
  assert.strictEqual(env.elementos['cadastrar'].disabled, false);
}

async function testeFalhaNoPostPreservaDadosPreenchidos() {
  const env = executarCadastro((url) => {
    if (url.endsWith('/termo-lgpd')) return respostaHttp(200, TERMO);
    if (url.endsWith('/pacientes')) {
      return respostaHttp(500, { mensagem: 'Falha temporária no servidor' });
    }
    throw new Error('URL inesperada: ' + url);
  });
  await aguardar();

  env.campos.nome.value = '  Maria da Silva  ';
  env.campos.email.value = '  maria@teste.com  ';
  env.campos.senha.value = 'SenhaSegura123';
  env.campos.cpf.value = '123.456.789-09';
  env.campos.telefone.value = ' 11988887777 ';
  env.campos.dataNascimento.value = '1990-05-20';
  marcarAceite(env.campos, true);

  await submeter(env.form);

  assert.strictEqual(env.campos.nome.value, '  Maria da Silva  ');
  assert.strictEqual(env.campos.email.value, '  maria@teste.com  ');
  assert.strictEqual(env.campos.senha.value, 'SenhaSegura123');
  assert.strictEqual(env.campos.cpf.value, '123.456.789-09');
  assert.strictEqual(env.campos.telefone.value, ' 11988887777 ');
  assert.strictEqual(env.campos.dataNascimento.value, '1990-05-20');
  assert.strictEqual(env.campos.consentimentoLgpd.checked, true);
  assert.strictEqual(env.elementos['mensagem'].textContent, 'Falha temporária no servidor');
  assert.strictEqual(env.elementos['mensagem'].className, 'mensagem erro');
  assert.strictEqual(env.elementos['cadastrar'].disabled, false);
  assert.strictEqual(env.janela.location.href, '');

  const corpo = JSON.parse(chamadasPost(env)[0].body);
  assert.strictEqual(corpo.cpf, '12345678909');
  assert.strictEqual(env.chamadas.length, 2);
}

async function testeFalha400DeValidacaoMostraErrosEPreservaDados() {
  const env = executarCadastro((url) => {
    if (url.endsWith('/termo-lgpd')) return respostaHttp(200, TERMO);
    if (url.endsWith('/pacientes')) {
      return respostaHttp(400, {
        mensagem: 'Dados inválidos',
        erros: {
          email: 'E-mail inválido',
          senha: 'A senha deve ter no mínimo 8 caracteres',
        },
      });
    }
    throw new Error('URL inesperada: ' + url);
  });
  await aguardar();

  env.campos.email.value = 'email-invalido';
  env.campos.senha.value = '123';
  marcarAceite(env.campos, true);
  await submeter(env.form);

  assert.strictEqual(env.elementos['mensagem'].textContent, 'Confira os campos destacados.');
  assert.strictEqual(env.avisos.email.textContent, 'E-mail inválido');
  assert.strictEqual(env.avisos.senha.textContent, 'A senha deve ter no mínimo 8 caracteres');
  assert.strictEqual(env.campos.email.attributes['aria-invalid'], 'true');
  assert.strictEqual(env.campos.senha.attributes['aria-invalid'], 'true');
  assert.strictEqual(env.campos.email.value, 'email-invalido');
  assert.strictEqual(env.campos.senha.value, '123');
  assert.strictEqual(env.campos.consentimentoLgpd.checked, true);
  assert.strictEqual(env.elementos['cadastrar'].disabled, false);
  assert.strictEqual(env.janela.location.href, '');
}

async function testeDuploEnvioEhImpedido() {
  const respostaPost = criarDeferred();
  let posts = 0;

  const env = executarCadastro((url) => {
    if (url.endsWith('/termo-lgpd')) return respostaHttp(200, TERMO);
    if (url.endsWith('/pacientes')) {
      posts++;
      return respostaPost.promise.then(() =>
        respostaHttp(201, {
          id: 1,
          nome: 'Ana Teste',
          email: 'ana@teste.com',
          cpf: '***.654.321-**',
        })
      );
    }
    throw new Error('URL inesperada: ' + url);
  });
  await aguardar();
  marcarAceite(env.campos, true);

  const primeiro = dispararSubmit(env.form);
  const segundo = dispararSubmit(env.form);
  await aguardar();

  assert.strictEqual(posts, 1);
  assert.strictEqual(chamadasPost(env).length, 1);
  assert.strictEqual(segundo.evento.preventDefaultChamado, true);
  assert.strictEqual(env.elementos['cadastrar'].disabled, true);

  respostaPost.resolve();
  await Promise.all([...primeiro.retornos, ...segundo.retornos]);

  assert.strictEqual(posts, 1);
  assert.strictEqual(env.janela.location.href, 'login.html?cadastro=ok');
}

// ============================================================================
// EXECUÇÃO
// ============================================================================

let totalPassou = 0;
let totalFalhou = 0;

async function testar(nome, fn) {
  try {
    await fn();
    totalPassou++;
    console.log(`  ✓ ${nome}`);
  } catch (erro) {
    totalFalhou++;
    console.log(`  ✗ ${nome}: ${erro.stack || erro.message}`);
  }
}

async function principal() {
  console.log('\n=== Cadastro LGPD (frontend real em vm) ===');
  await testar('GET bem-sucedido exibe título, versão e texto do termo', testeGetSucessoExibeTermo);
  await testar('GET com falha HTTP bloqueia o cadastro', testeGetComFalhaHttpBloqueiaCadastro);
  await testar('GET com falha de rede bloqueia o cadastro', testeGetComFalhaDeRedeBloqueiaCadastro);
  await testar('Botão permanece desabilitado antes do carregamento', testeBotaoDesabilitadoAntesDoCarregamento);
  await testar('Botão continua desabilitado sem aceite', testeBotaoContinuaDesabilitadoSemAceite);
  await testar('Aceite habilita o botão somente após o carregamento', testeAceiteHabilitaBotaoSomenteAposCarregamento);
  await testar('Desmarcar o aceite desabilita o botão novamente', testeDesmarcarAceiteDesabilitaBotaoNovamente);
  await testar('Cadastro envia versão e hash exatos recebidos do backend', testeCadastroEnviaVersaoEHashExatos);
  await testar('Dados ausentes ou inválidos do termo não permitem envio', testeDadosAusentesOuInvalidosDoTermoNaoPermitemEnvio);
  await testar('Dados alterados rejeitados pelo backend não concluem o cadastro', testeDadosAlteradosRejeitadosPeloBackendNaoConcluemCadastro);
  await testar('Falha no POST preserva os dados preenchidos', testeFalhaNoPostPreservaDadosPreenchidos);
  await testar('Falha 400 de validação mostra erros e preserva dados', testeFalha400DeValidacaoMostraErrosEPreservaDados);
  await testar('Duplo envio é impedido enquanto a requisição está em andamento', testeDuploEnvioEhImpedido);

  console.log('\n========================================');
  console.log(`Resultados: ${totalPassou} passou, ${totalFalhou} falhou`);
  console.log('========================================');

  if (totalFalhou > 0) {
    process.exit(1);
  }
}

principal();
