const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { createContext, runInContext } = require('node:vm');

// ============================================================================
// TESTES DO CLIENTE DA API — A-04
// Executam os arquivos reais config.js, sessao.js e api.js em um contexto vm,
// com fetch, relógio, DOM e sessionStorage simulados.
// ============================================================================

const RAIZ = path.resolve(__dirname, '..');
const API_PRODUCAO = 'https://nexamed-api.onrender.com';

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

async function aguardarMicrotarefas() {
  for (let i = 0; i < 10; i++) await Promise.resolve();
}

function criarRelogioFalso() {
  let agora = 1_000_000;
  let sequencia = 0;
  let timers = [];

  class DataFalsa extends Date {
    constructor(...args) {
      super(...(args.length ? args : [agora]));
    }
    static now() {
      return agora;
    }
  }

  return {
    Date: DataFalsa,
    setTimeout(fn, ms) {
      const id = ++sequencia;
      timers.push({ id, fn, em: agora + Math.max(0, Number(ms) || 0) });
      return id;
    },
    clearTimeout(id) {
      timers = timers.filter((timer) => timer.id !== id);
    },
    async avancar(ms) {
      const alvo = agora + ms;
      while (true) {
        await aguardarMicrotarefas();
        timers.sort((a, b) => a.em - b.em);
        const proximo = timers[0];
        if (!proximo || proximo.em > alvo) break;
        timers.shift();
        agora = Math.max(agora, proximo.em);
        proximo.fn();
      }
      agora = alvo;
      await aguardarMicrotarefas();
    },
    pendentes() {
      return timers.length;
    },
  };
}

function criarDocumento() {
  const elementos = {};
  const corpo = {
    children: [],
    get firstChild() {
      return this.children[0] || null;
    },
    appendChild(elemento) {
      this.children.push(elemento);
      elementos[elemento.id] = elemento;
      return elemento;
    },
    insertBefore(elemento, referencia) {
      const indice = this.children.indexOf(referencia);
      if (indice === -1) this.children.push(elemento);
      else this.children.splice(indice, 0, elemento);
      elementos[elemento.id] = elemento;
      return elemento;
    },
  };

  return {
    body: corpo,
    getElementById(id) {
      return elementos[id] || null;
    },
    createElement(tag) {
      return {
        tag,
        id: '',
        className: '',
        textContent: '',
        hidden: false,
        attributes: {},
        setAttribute(nome, valor) {
          this.attributes[nome] = String(valor);
        },
      };
    },
  };
}

function executarApi({ responderFetch, hostname = 'isadoraeler.github.io', token = null } = {}) {
  const relogio = criarRelogioFalso();
  const documento = criarDocumento();
  const janela = { location: { hostname, href: '' } };
  const chamadas = [];
  const armazenamento = new Map();

  if (token) {
    armazenamento.set(
      'nexamed.sessao',
      JSON.stringify({ token, expiraEm: relogio.Date.now() + 60 * 60 * 1000 })
    );
  }

  const contexto = createContext({
    window: janela,
    document: documento,
    fetch: (url, opcoes = {}) => {
      const chamada = {
        url,
        method: opcoes.method || 'GET',
        headers: { ...(opcoes.headers || {}) },
        body: opcoes.body,
      };
      chamadas.push(chamada);
      return Promise.resolve().then(() => responderFetch(url, chamada));
    },
    sessionStorage: {
      getItem: (chave) => (armazenamento.has(chave) ? armazenamento.get(chave) : null),
      setItem: (chave, valor) => armazenamento.set(chave, String(valor)),
      removeItem: (chave) => armazenamento.delete(chave),
    },
    Date: relogio.Date,
    setTimeout: relogio.setTimeout,
    clearTimeout: relogio.clearTimeout,
    console,
  });

  for (const arquivo of ['config.js', 'sessao.js', 'api.js']) {
    const codigo = fs.readFileSync(path.join(RAIZ, 'js', arquivo), 'utf8');
    runInContext(codigo, contexto);
  }

  return {
    contexto,
    documento,
    janela,
    chamadas,
    armazenamento,
    relogio,
    chamarApi: (caminho, opcoes) =>
      runInContext(
        `chamarApi(${JSON.stringify(caminho)}, ${JSON.stringify(opcoes || {})})`,
        contexto
      ),
  };
}

function chamadasPara(env, sufixo, metodo) {
  return env.chamadas.filter(
    (chamada) =>
      chamada.url.endsWith(sufixo) && (!metodo || chamada.method === metodo)
  );
}

// ============================================================================
// TESTES
// ============================================================================

function testeConfigLocal() {
  for (const hostname of ['localhost', '127.0.0.1']) {
    const contexto = createContext({ window: { location: { hostname } } });
    runInContext(fs.readFileSync(path.join(RAIZ, 'js', 'config.js'), 'utf8'), contexto);
    const config = runInContext('({ API_URL: CONFIG.API_URL, DORME: CONFIG.DORME })', contexto);

    assert.strictEqual(config.API_URL, 'http://localhost:8080');
    assert.strictEqual(config.DORME, false);
  }
}

function testeConfigProducao() {
  for (const hostname of ['isadoraeler.github.io', 'exemplo.com']) {
    const contexto = createContext({ window: { location: { hostname } } });
    runInContext(fs.readFileSync(path.join(RAIZ, 'js', 'config.js'), 'utf8'), contexto);
    const config = runInContext('({ API_URL: CONFIG.API_URL, DORME: CONFIG.DORME })', contexto);

    assert.strictEqual(config.API_URL, API_PRODUCAO);
    assert.strictEqual(config.DORME, true);
  }
}

async function testeGetDisponivelNaoTentaDespertar() {
  const env = executarApi({
    responderFetch: (url) => {
      if (url === API_PRODUCAO + '/me') {
        return respostaHttp(200, { nome: 'Ana', perfil: 'PACIENTE' });
      }
      throw new Error('URL inesperada: ' + url);
    },
  });

  const resposta = await env.chamarApi('/me');

  assert.strictEqual(resposta.ok, true);
  assert.strictEqual(resposta.status, 200);
  assert.strictEqual(resposta.dados.perfil, 'PACIENTE');
  assert.strictEqual(env.chamadas.length, 1);
  assert.strictEqual(env.chamadas[0].url, API_PRODUCAO + '/me');
  assert.strictEqual(env.chamadas[0].method, 'GET');
  assert.strictEqual(env.documento.body.children.length, 0);
}

async function testeGetRecuperaApósHibernaçãoEExibeAviso() {
  let tentativasMe = 0;
  let tentativasTermo = 0;
  const env = executarApi({
    token: 'token-de-teste',
    responderFetch: (url, chamada) => {
      if (url === API_PRODUCAO + '/me') {
        tentativasMe++;
        if (tentativasMe === 1) throw new Error('rede indisponível');
        return respostaHttp(200, { nome: 'Ana', perfil: 'PACIENTE' });
      }
      if (url === API_PRODUCAO + '/termo-lgpd') {
        tentativasTermo++;
        if (tentativasTermo === 1) return respostaHttp(503, { mensagem: 'iniciando' });
        return respostaHttp(200, { versao: '1.0' });
      }
      throw new Error('URL inesperada: ' + url);
    },
  });

  const promessa = env.chamarApi('/me');
  await aguardarMicrotarefas();

  const aviso = env.documento.getElementById('aviso-api');
  assert.ok(aviso, 'aviso visual deve existir');
  assert.strictEqual(aviso.attributes.role, 'status');
  assert.strictEqual(aviso.attributes['aria-live'], 'polite');
  assert.strictEqual(aviso.className, 'aviso-api');
  assert.strictEqual(aviso.hidden, false);
  assert.match(aviso.textContent, /90 segundos/);

  assert.strictEqual(env.relogio.pendentes(), 1, 'deve aguardar o intervalo de 4 s');
  await env.relogio.avancar(4000);

  const resposta = await promessa;
  assert.strictEqual(resposta.ok, true);
  assert.strictEqual(resposta.status, 200);
  assert.strictEqual(resposta.dados.nome, 'Ana');
  assert.strictEqual(aviso.hidden, true);
  assert.strictEqual(tentativasMe, 2);
  assert.strictEqual(tentativasTermo, 2);

  const chamadasMe = chamadasPara(env, '/me', 'GET');
  assert.strictEqual(chamadasMe.length, 2);
  assert.strictEqual(chamadasMe[0].headers.Authorization, 'Bearer token-de-teste');
  assert.strictEqual(chamadasMe[1].headers.Authorization, 'Bearer token-de-teste');

  const chamadasTermo = chamadasPara(env, '/termo-lgpd', 'GET');
  assert.strictEqual(chamadasTermo.length, 2);
  assert.strictEqual(chamadasTermo[0].headers.Authorization, undefined);
}

async function testeGetRecuperaCom502503504() {
  for (const status of [502, 503, 504]) {
    let tentativasMe = 0;
    const env = executarApi({
      responderFetch: (url) => {
        if (url === API_PRODUCAO + '/me') {
          tentativasMe++;
          if (tentativasMe === 1) return respostaHttp(status, { mensagem: 'indisponível' });
          return respostaHttp(200, { nome: 'Ana', perfil: 'PACIENTE' });
        }
        if (url === API_PRODUCAO + '/termo-lgpd') return respostaHttp(200, { versao: '1.0' });
        throw new Error('URL inesperada: ' + url);
      },
    });

    const resposta = await env.chamarApi('/me');
    assert.strictEqual(resposta.ok, true, `status ${status} deve recuperar com GET`);
    assert.strictEqual(chamadasPara(env, '/me', 'GET').length, 2);
    assert.strictEqual(chamadasPara(env, '/termo-lgpd', 'GET').length, 1);
  }
}

async function testeErrosLegitimosNaoTentamDespertar() {
  for (const status of [400, 403, 500]) {
    const env = executarApi({
      responderFetch: (url) => {
        if (url === API_PRODUCAO + '/me') {
          return respostaHttp(status, { mensagem: 'erro legítimo ' + status });
        }
        throw new Error('Não deveria chamar ' + url);
      },
    });

    const resposta = await env.chamarApi('/me');
    assert.strictEqual(resposta.ok, false);
    assert.strictEqual(resposta.status, status);
    assert.strictEqual(resposta.dados.mensagem, 'erro legítimo ' + status);
    assert.strictEqual(env.chamadas.length, 1);
  }
}

async function testeEscritaNaoRepeteEDepoisInformaParaReenviar() {
  for (const metodo of ['POST', 'PUT', 'PATCH', 'DELETE']) {
    let chamadasDoMetodo = 0;
    const env = executarApi({
      responderFetch: (url, chamada) => {
        if (url === API_PRODUCAO + '/login' && chamada.method === metodo) {
          chamadasDoMetodo++;
          if (metodo === 'POST') return respostaHttp(503, { mensagem: 'acordando' });
          throw new Error('rede indisponível');
        }
        if (url === API_PRODUCAO + '/termo-lgpd') return respostaHttp(200, { versao: '1.0' });
        throw new Error('URL inesperada: ' + url + ' ' + chamada.method);
      },
    });

    const opcoes = { metodo };
    if (metodo !== 'DELETE') opcoes.corpo = { exemplo: true };
    const resposta = await env.chamarApi('/login', opcoes);

    assert.strictEqual(resposta.ok, false);
    assert.strictEqual(resposta.dados.mensagem, 'A API acabou de acordar. Envie novamente.');
    if (metodo === 'POST') assert.strictEqual(resposta.status, 503);
    else assert.strictEqual(resposta.status, 0);
    assert.strictEqual(chamadasDoMetodo, 1, `${metodo} não pode ser repetido`);
    assert.strictEqual(chamadasPara(env, '/login', metodo).length, 1);
    assert.strictEqual(chamadasPara(env, '/termo-lgpd', 'GET').length, 1);
  }
}

async function testeEscritaSemDespertarMantemFalhaOriginal() {
  let respostaOriginal = null;
  const env = executarApi({
    responderFetch: (url) => {
      if (url === API_PRODUCAO + '/login') return respostaHttp(502, { mensagem: 'gateway' });
      if (url === API_PRODUCAO + '/termo-lgpd') return respostaHttp(503, { mensagem: 'dormindo' });
      throw new Error('URL inesperada: ' + url);
    },
  });

  // Aqui o despertar nunca terá sucesso; usa o relógio falso para esgotar os 90 s.
  const promessa = env.chamarApi('/login', { metodo: 'POST', corpo: { email: 'a@b.c' } });
  await aguardarMicrotarefas();
  await env.relogio.avancar(90000);
  respostaOriginal = await promessa;

  assert.strictEqual(respostaOriginal.ok, false);
  assert.strictEqual(respostaOriginal.status, 502);
  assert.strictEqual(respostaOriginal.dados.mensagem, 'gateway');
  assert.strictEqual(chamadasPara(env, '/login', 'POST').length, 1);
  assert.ok(chamadasPara(env, '/termo-lgpd', 'GET').length >= 1);
  assert.strictEqual(env.relogio.pendentes(), 0);
}

async function testeDespertarCompartilhadoEntreChamadasConcorrentes() {
  const probe = criarDeferred();
  const tentativas = new Map();
  const env = executarApi({
    responderFetch: (url, chamada) => {
      if (url === API_PRODUCAO + '/termo-lgpd') return probe.promise;
      const chave = chamada.method + ' ' + url;
      const contagem = (tentativas.get(chave) || 0) + 1;
      tentativas.set(chave, contagem);
      if (contagem === 1) return respostaHttp(503, { mensagem: 'dormindo' });
      if (url === API_PRODUCAO + '/me') return respostaHttp(200, { nome: 'Ana', perfil: 'PACIENTE' });
      if (url === API_PRODUCAO + '/consultas') return respostaHttp(200, []);
      throw new Error('URL inesperada: ' + url + ' ' + chamada.method);
    },
  });

  const pMe = env.chamarApi('/me');
  const pConsultas = env.chamarApi('/consultas');
  const pLogin = env.chamarApi('/login', { metodo: 'POST', corpo: { email: 'a@b.c', senha: 'x' } });
  await aguardarMicrotarefas();

  assert.strictEqual(chamadasPara(env, '/termo-lgpd', 'GET').length, 1);
  const aviso = env.documento.getElementById('aviso-api');
  assert.ok(aviso);
  assert.strictEqual(aviso.hidden, false);

  probe.resolve(respostaHttp(200, { versao: '1.0' }));
  const [rMe, rConsultas, rLogin] = await Promise.all([pMe, pConsultas, pLogin]);

  assert.strictEqual(rMe.ok, true);
  assert.strictEqual(rConsultas.ok, true);
  assert.strictEqual(rLogin.ok, false);
  assert.strictEqual(rLogin.dados.mensagem, 'A API acabou de acordar. Envie novamente.');
  assert.strictEqual(chamadasPara(env, '/termo-lgpd', 'GET').length, 1);
  assert.strictEqual(chamadasPara(env, '/me', 'GET').length, 2);
  assert.strictEqual(chamadasPara(env, '/consultas', 'GET').length, 2);
  assert.strictEqual(chamadasPara(env, '/login', 'POST').length, 1);
  assert.strictEqual(aviso.hidden, true);
}

async function teste401LimpaSessaoERedirecionaSemDespertar() {
  const env = executarApi({
    token: 'token-expirado',
    responderFetch: (url) => {
      if (url === API_PRODUCAO + '/me') return respostaHttp(401, { mensagem: 'Não autorizado' });
      throw new Error('Não deveria chamar ' + url);
    },
  });

  const resposta = await env.chamarApi('/me');

  assert.strictEqual(resposta.ok, false);
  assert.strictEqual(resposta.status, 401);
  assert.strictEqual(resposta.dados.mensagem, 'Não autorizado');
  assert.strictEqual(env.armazenamento.has('nexamed.sessao'), false);
  assert.strictEqual(env.janela.location.href, 'login.html');
  assert.strictEqual(env.chamadas.length, 1);
}

async function teste401NoLoginNaoRedireciona() {
  const env = executarApi({
    token: 'token-valido',
    responderFetch: (url) => {
      if (url === API_PRODUCAO + '/login') return respostaHttp(401, { mensagem: 'Credenciais inválidas' });
      throw new Error('Não deveria chamar ' + url);
    },
  });

  const resposta = await env.chamarApi('/login', { metodo: 'POST', corpo: { email: 'a@b.c', senha: 'x' } });

  assert.strictEqual(resposta.ok, false);
  assert.strictEqual(resposta.status, 401);
  assert.strictEqual(env.armazenamento.has('nexamed.sessao'), true);
  assert.strictEqual(env.janela.location.href, '');
  assert.strictEqual(env.chamadas.length, 1);
}

async function testeDespertarSemSucessoRespeitaLimiteDe90s() {
  const env = executarApi({
    responderFetch: (url) => {
      if (url === API_PRODUCAO + '/me') throw new Error('rede indisponível');
      if (url === API_PRODUCAO + '/termo-lgpd') throw new Error('ainda dormindo');
      throw new Error('URL inesperada: ' + url);
    },
  });

  const promessa = env.chamarApi('/me');
  await aguardarMicrotarefas();
  await env.relogio.avancar(90000);
  const resposta = await promessa;

  assert.strictEqual(resposta.ok, false);
  assert.strictEqual(resposta.status, 0);
  assert.match(resposta.dados.mensagem, /Não foi possível conectar à API/);
  assert.strictEqual(chamadasPara(env, '/me', 'GET').length, 1);
  assert.strictEqual(chamadasPara(env, '/termo-lgpd', 'GET').length, 23);
  assert.strictEqual(env.relogio.pendentes(), 0);
  assert.strictEqual(env.documento.getElementById('aviso-api').hidden, true);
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
  console.log('\n=== Cliente da API (frontend real em vm) ===');
  await testar('config.js usa API local em localhost e 127.0.0.1 com DORME=false', testeConfigLocal);
  await testar('config.js usa API do Render fora de localhost com DORME=true', testeConfigProducao);
  await testar('GET disponível não tenta despertar a API', testeGetDisponivelNaoTentaDespertar);
  await testar('GET recupera após hibernação, compartilha aviso e preserva Bearer', testeGetRecuperaApósHibernaçãoEExibeAviso);
  await testar('GET recupera após 502, 503 e 504', testeGetRecuperaCom502503504);
  await testar('400, 403 e 500 legítimos não disparam despertar', testeErrosLegitimosNaoTentamDespertar);
  await testar('POST, PUT, PATCH e DELETE não repetem e informam para reenviar', testeEscritaNaoRepeteEDepoisInformaParaReenviar);
  await testar('escrita sem despertar preserva a falha original e não entra em loop', testeEscritaSemDespertarMantemFalhaOriginal);
  await testar('chamadas concorrentes compartilham uma única tentativa de despertar', testeDespertarCompartilhadoEntreChamadasConcorrentes);
  await testar('401 limpa sessão e redireciona para login sem despertar', teste401LimpaSessaoERedirecionaSemDespertar);
  await testar('401 no login não redireciona nem limpa a sessão', teste401NoLoginNaoRedireciona);
  await testar('despertar sem sucesso respeita o limite de 90 s e não repete GET', testeDespertarSemSucessoRespeitaLimiteDe90s);

  console.log('\n========================================');
  console.log(`Resultados: ${totalPassou} passou, ${totalFalhou} falhou`);
  console.log('========================================');

  if (totalFalhou > 0) {
    process.exit(1);
  }
}

principal();
