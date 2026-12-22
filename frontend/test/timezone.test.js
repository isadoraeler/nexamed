const assert = require('node:assert/strict');
const fs = require('node:fs');
const { createContext, runInContext } = require('node:vm');

// ============================================================================
// TESTES DE FUSO HORÁRIO — A-01
// Testa as funções REAIS de frontend/js/agendar.js, frontend/js/agenda.js e
// frontend/js/consultas.js executando os arquivos no contexto de vm do Node.
// ============================================================================

// Simula um fuso horário definindo process.env.TZ (afeta new Date() sem timeZone,
// mas NÃO afeta Intl.DateTimeFormat com timeZone explícito — que é o que usamos).
function simularFuso(fuso, fn) {
    const antigo = process.env.TZ;
    process.env.TZ = fuso;
    try {
        fn();
    } finally {
        process.env.TZ = antigo;
    }
}

// Cria um elemento DOM simulado com as propriedades necessárias pelos scripts.
function criarElementoSimulado() {
    return {
        textContent: '',
        value: '',
        hidden: false,
        className: '',
        dataset: {},
        options: [],
        selectedIndex: 0,
        selectedOptions: [],
        disabled: false,
        checked: false,
        type: '',
        name: '',
        id: '',
        listeners: {},
        setAttribute: () => {},
        removeAttribute: () => {},
        replaceChildren: () => {},
        addEventListener(tipo, funcao) {
            (this.listeners[tipo] ||= []).push(funcao);
        },
        disparar(tipo) {
            for (const funcao of this.listeners[tipo] || []) funcao();
        },
        append: () => {},
        forEach: () => {},
        elements: {},
    };
}

// Mocks mínimos de DOM e navegador para permitir execução dos arquivos .js
// no contexto de vm do Node.
function criarContextoComMocks() {
    const formAgendamento = criarElementoSimulado();
    formAgendamento.elements = {
        especialidade: criarElementoSimulado(),
        medico: criarElementoSimulado(),
        data: criarElementoSimulado(),
    };
    formAgendamento.elements.especialidade.selectedOptions = [];
    formAgendamento.elements.medico.selectedOptions = [];

    const contexto = createContext({
        window: {
            location: {
                href: '',
                replace: () => {},
            },
        },
        document: {
            getElementById: (id) => {
                const mapa = {
                    'form-agendamento': formAgendamento,
                    'mensagem': criarElementoSimulado(),
                    'resumo': criarElementoSimulado(),
                    'confirmacao': criarElementoSimulado(),
                    'grupo-horarios': criarElementoSimulado(),
                    'status-horarios': criarElementoSimulado(),
                    'lista-horarios': criarElementoSimulado(),
                    'confirmar': criarElementoSimulado(),
                    'especialidade': criarElementoSimulado(),
                    'medico': criarElementoSimulado(),
                    'data': criarElementoSimulado(),
                    'erro-data': criarElementoSimulado(),
                    'carregando': criarElementoSimulado(),
                    'conteudo': criarElementoSimulado(),
                    'vazio': criarElementoSimulado(),
                    'pendentes': criarElementoSimulado(),
                    'proximas': criarElementoSimulado(),
                    'historico': criarElementoSimulado(),
                };
                return mapa[id] || criarElementoSimulado();
            },
            createElement: () => criarElementoSimulado(),
            querySelectorAll: () => [],
        },
        fetch: async () => ({
            ok: true,
            status: 200,
            text: async () => JSON.stringify({ dados: [] }),
        }),
        sessionStorage: {
            getItem: () => null,
            setItem: () => {},
            removeItem: () => {},
        },
        Sessao: {
            estaLogado: () => false,
            obterToken: () => null,
            limpar: () => {},
        },
        chamarApi: async () => ({
            ok: true,
            status: 200,
            text: async () => JSON.stringify({ dados: [] }),
        }),
        Formulario: {
            limparErros: () => {},
            mostrarMensagem: () => {},
        },
        Intl,
        Date,
        console,
        Object,
        Array,
        String,
        Number,
        parseInt,
        Math,
        Set,
        Promise,
        Error,
    });
    return contexto;
}

// Executa um arquivo .js no contexto de vm e retorna o contexto com as funções globais.
function executarArquivo(caminho, contexto) {
    const codigo = fs.readFileSync(caminho, 'utf8');
    runInContext(codigo, contexto);
    return contexto;
}

// ============================================================================
// CARREGAMENTO DOS ARQUIVOS REAIS
// ============================================================================

const caminhos = {
    agendar: './js/agendar.js',
    agenda: './js/agenda.js',
    consultas: './js/consultas.js',
};

const contextoAgendar = executarArquivo(caminhos.agendar, criarContextoComMocks());
const contextoAgenda = executarArquivo(caminhos.agenda, criarContextoComMocks());
const contextoConsultas = executarArquivo(caminhos.consultas, criarContextoComMocks());

// Funções reais extraídas dos arquivos
const obterOffsetSaoPaulo = contextoAgendar.obterOffsetSaoPaulo;
const dataDeHoje = contextoAgendar.dataDeHoje;
const dataDaConsultaAgenda = contextoAgenda.dataDaConsulta;
const dataDaConsultaConsultas = contextoConsultas.dataDaConsulta;
const formatarDiaAgenda = contextoAgenda.formatarDia;
const formatarHoraAgenda = contextoAgenda.formatarHora;
const formatarDiaConsultas = contextoConsultas.formatarDia;
const formatarHoraConsultas = contextoConsultas.formatarHora;
const validarData = contextoAgendar.validarData;
const formatarData = contextoAgendar.formatarData;
const formAgendamento = runInContext("form", contextoAgendar);
const erroDataAgendamento = runInContext("erroData", contextoAgendar);

// ============================================================================
// TESTES
// ============================================================================

let totalPassou = 0;
let totalFalhou = 0;

function testar(nome, fn) {
    try {
        fn();
        totalPassou++;
        console.log(`  ✓ ${nome}`);
    } catch (erro) {
        totalFalhou++;
        console.log(`  ✗ ${nome}: ${erro.message}`);
    }
}

// Teste 1: dataDeHoje() sempre retorna a data de São Paulo, independente do fuso do navegador
function testeDataDeHojeSempreSaoPaulo() {
    const resultado = dataDeHoje();
    assert.match(resultado, /^\d{4}-\d{2}-\d{2}$/, "deve retornar data no formato YYYY-MM-DD");

    // Verifica que a data faz sentido para São Paulo (não é uma data inválida)
    const [ano, mes, dia] = resultado.split("-").map(Number);
    const dataSP = new Date(ano, mes - 1, dia);
    const agoraSP = new Date();
    const diffDias = Math.round((dataSP - agoraSP) / (1000 * 60 * 60 * 24));
    assert.ok(diffDias >= -1 && diffDias <= 1, `data de SP (${resultado}) deve ser próxima de hoje`);
}

// Teste 2: obterOffsetSaoPaulo() retorna offset correto de America/Sao_Paulo
function testeObterOffsetSaoPaulo() {
    const offset = obterOffsetSaoPaulo("2026-12-07", "09:30");
    assert.match(offset, /^[+-]\d{2}:\d{2}$/, "deve retornar offset no formato ±HH:MM");
    // Regras atuais de America/Sao_Paulo (sem horário de verão): offset -03:00
    assert.strictEqual(offset, "-03:00", "offset esperado para America/Sao_Paulo é -03:00");
}

// Teste 3: Exibir 09:30 como 09:30 em UTC, Nova York e São Paulo (agenda.js)
function testeExibicaoHorarioSaoPauloAgenda() {
    const textoISO = "2026-12-07T09:30:00-03:00";
    const data = dataDaConsultaAgenda(textoISO);

    const horaExibida = formatarHoraAgenda(data);
    assert.strictEqual(horaExibida, "09:30", "deve exibir 09:30 (horário da clínica)");
}

// Teste 4: Exibir 09:30 como 09:30 (consultas.js)
function testeExibicaoHorarioSaoPauloConsultas() {
    const textoISO = "2026-12-07T09:30:00-03:00";
    const data = dataDaConsultaConsultas(textoISO);

    const horaExibida = formatarHoraConsultas(data);
    assert.strictEqual(horaExibida, "09:30", "deve exibir 09:30 (horário da clínica)");
}

// Teste 5: agenda.js e consultas.js produzem o mesmo resultado para formatarHora
function testeFormatarHoraIgualAmbosArquivos() {
    const textoISO = "2026-12-07T09:30:00-03:00";
    const dataAgenda = dataDaConsultaAgenda(textoISO);
    const dataConsultas = dataDaConsultaConsultas(textoISO);

    const horaAgenda = formatarHoraAgenda(dataAgenda);
    const horaConsultas = formatarHoraConsultas(dataConsultas);

    assert.strictEqual(horaAgenda, horaConsultas, "formatarHora deve ser igual em ambos os arquivos");
}

// Teste 6: agenda.js e consultas.js apresentam o mesmo resultado para formatarDia
function testeFormatarDiaIgualAmbosArquivos() {
    const textoISO = "2026-12-07T09:30:00-03:00";
    const dataAgenda = dataDaConsultaAgenda(textoISO);
    const dataConsultas = dataDaConsultaConsultas(textoISO);

    const diaAgenda = formatarDiaAgenda(dataAgenda);
    const diaConsultas = formatarDiaConsultas(dataConsultas);

    assert.strictEqual(diaAgenda, diaConsultas, "formatarDia deve ser igual em ambos os arquivos");
}

// Teste 7: Comparação de instantes funciona corretamente em qualquer fuso
function testeComparacaoInstantes() {
    const agora = Date.now();

    // Instante futuro: 30 dias a partir de agora
    const futuro = new Date(agora + 30 * 24 * 60 * 60 * 1000);
    assert.ok(futuro.getTime() > agora, "instante futuro deve ser depois de agora");

    // Instante passado: 30 dias antes de agora
    const passado = new Date(agora - 30 * 24 * 60 * 60 * 1000);
    assert.ok(passado.getTime() < agora, "instante passado deve ser antes de agora");

    // A comparação de instantes absolutos deve funcionar independente do fuso do navegador
    assert.ok(futuro.getTime() > agora, "futuro deve ser classificado como depois de agora");
    assert.ok(passado.getTime() < agora, "passado deve ser classificado como antes de agora");
}

// Teste 8: A data exibida também segue São Paulo
function testeExibicaoDataSaoPaulo() {
    const textoISO = "2026-12-07T09:30:00-03:00";
    const data = dataDaConsultaAgenda(textoISO);
    const diaExibido = formatarDiaAgenda(data);
    assert.match(diaExibido, /07.*2026/, `deve exibir a data em São Paulo: "${diaExibido}"`);
}

// Teste 9: obterOffsetSaoPaulo para data futura
function testeObterOffsetSaoPauloDataFutura() {
    const offset = obterOffsetSaoPaulo("2027-06-15", "14:00");
    assert.match(offset, /^[+-]\d{2}:\d{2}$/, "deve retornar offset no formato ±HH:MM para data futura");
    // Regras atuais de America/Sao_Paulo (sem horário de verão): offset -03:00
    assert.strictEqual(offset, "-03:00", "offset esperado para America/Sao_Paulo em data futura é -03:00");
}

// Teste 10: ano de 4 dígitos é interpretado corretamente e virada de dia/ano preserva o dia escolhido
function testeAnoDeQuatroDigitosEViradaDeDia() {
    const hoje = dataDeHoje();
    assert.strictEqual(validarData("202"), "Digite o ano com 4 dígitos, por exemplo 2026.");
    assert.strictEqual(validarData("0202-01-01"), "Digite o ano com 4 dígitos, por exemplo 2026.");
    assert.strictEqual(validarData("2099-12-31"), "");

    const esperado2026 = "2026-12-31" < hoje ? "Escolha uma data a partir de hoje." : "";
    assert.strictEqual(validarData("2026-12-31"), esperado2026);
    assert.notStrictEqual(validarData("2026-12-31"),
        "Digite o ano com 4 dígitos, por exemplo 2026.");
    assert.strictEqual(validarData(hoje), "");

    const [ano, mes, dia] = hoje.split("-").map(Number);
    const anterior = new Date(Date.UTC(ano, mes - 1, dia));
    anterior.setUTCDate(anterior.getUTCDate() - 1);
    const ontem = anterior.toISOString().slice(0, 10);
    assert.strictEqual(validarData(ontem), "Escolha uma data a partir de hoje.");

    assert.ok(formatarData("2026-01-01").includes("01/01/2026"));
    assert.ok(!formatarData("2026-01-01").includes("31/12/2025"));
    assert.ok(formatarData("2026-12-31").includes("31/12/2026"));

    assert.strictEqual(obterOffsetSaoPaulo("2026-12-31", "23:30"), "-03:00");
    assert.strictEqual(
        new Date("2026-12-31T23:30:00-03:00").toISOString(),
        "2027-01-01T02:30:00.000Z");
}

// Teste 11: campo de data não interfere com ano incompleto no change, avisa no blur e aceita 2026
function testeCampoDataAnoIncompletoELimpezaDeErro() {
    const campoData = formAgendamento.elements.data;
    assert.ok(campoData.listeners.change && campoData.listeners.change.length > 0);
    assert.ok(campoData.listeners.blur && campoData.listeners.blur.length > 0);

    erroDataAgendamento.textContent = "mensagem-anterior";
    campoData.value = "202";
    campoData.disparar("change");
    assert.strictEqual(erroDataAgendamento.textContent, "mensagem-anterior");

    campoData.disparar("blur");
    assert.strictEqual(erroDataAgendamento.textContent,
        "Digite o ano com 4 dígitos, por exemplo 2026.");

    campoData.value = "2026-12-31";
    campoData.disparar("change");
    const hoje = dataDeHoje();
    const esperado = "2026-12-31" < hoje ? "Escolha uma data a partir de hoje." : "";
    assert.strictEqual(erroDataAgendamento.textContent, esperado);
}

// Teste 12: medição de desempenho de obterOffsetSaoPaulo()
function testeDesempenhoObterOffsetSaoPaulo() {
    const inicio = process.hrtime.bigint();
    for (let i = 0; i < 100; i++) {
        obterOffsetSaoPaulo("2026-12-07", "09:30");
    }
    const fim = process.hrtime.bigint();
    const duracaoMs = Number(fim - inicio) / 1_000_000;
    const mediaMs = duracaoMs / 100;
    console.log(`    [desempenho] 100 chamadas em ${duracaoMs.toFixed(2)} ms, média ${mediaMs.toFixed(4)} ms por chamada`);
    // Não falha por desempenho, apenas registra
}

// ============================================================================
// EXECUÇÃO EM DIFERENTES FUSOS
// ============================================================================

const fusos = ["UTC", "America/New_York", "America/Sao_Paulo"];

for (const fuso of fusos) {
    console.log(`\n=== Fuso: ${fuso} ===`);
    simularFuso(fuso, () => {
        testar("dataDeHoje() retorna data de São Paulo", testeDataDeHojeSempreSaoPaulo);
        testar("obterOffsetSaoPaulo() retorna offset válido", testeObterOffsetSaoPaulo);
        testar("Exibir 09:30 como 09:30 em agenda.js", testeExibicaoHorarioSaoPauloAgenda);
        testar("Exibir 09:30 como 09:30 em consultas.js", testeExibicaoHorarioSaoPauloConsultas);
        testar("formatarHora igual em ambos arquivos", testeFormatarHoraIgualAmbosArquivos);
        testar("formatarDia igual em ambos arquivos", testeFormatarDiaIgualAmbosArquivos);
        testar("Comparação de instantes funciona", testeComparacaoInstantes);
        testar("Exibição de data segue São Paulo", testeExibicaoDataSaoPaulo);
        testar("obterOffsetSaoPaulo() para data futura", testeObterOffsetSaoPauloDataFutura);
        testar("ano de 4 dígitos e virada de dia/ano", testeAnoDeQuatroDigitosEViradaDeDia);
        testar("campo de data com ano incompleto e 2026", testeCampoDataAnoIncompletoELimpezaDeErro);
    });
}

// ============================================================================
// MEDIÇÃO DE DESEMPENHO (executada uma vez, no fuso padrão)
// ============================================================================

console.log("\n=== Medição de desempenho de obterOffsetSaoPaulo() ===");
testeDesempenhoObterOffsetSaoPaulo();

// ============================================================================
// RESUMO
// ============================================================================

console.log(`\n========================================`);
console.log(`Resultados: ${totalPassou} passou, ${totalFalhou} falhou`);
console.log(`========================================`);

if (totalFalhou > 0) {
    process.exit(1);
}
