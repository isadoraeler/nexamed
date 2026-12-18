package com.nexamed.api.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginRateLimiterTest {

    private static final Instant AGORA = Instant.parse("2026-01-15T12:00:00Z");
    private static final String IP_A = "203.0.113.10";
    private static final String IP_B = "203.0.113.20";
    private static final String EMAIL = "ana@teste.com";
    private static final Duration QUINZE_MINUTOS = Duration.ofMinutes(15);

    private RelogioMutavel relogio;
    private LoginRateLimiter limitador;

    @BeforeEach
    void criarLimitador() {
        relogio = new RelogioMutavel(AGORA);
        limitador = novoLimitador(5, 20, QUINZE_MINUTOS, QUINZE_MINUTOS, 10_000);
    }

    private LoginRateLimiter novoLimitador(int limiteIpEmail, int limiteIp,
                                           Duration janela, Duration bloqueio, int maximoEntradas) {
        return new LoginRateLimiter(relogio, limiteIpEmail, limiteIp, janela, bloqueio, maximoEntradas);
    }

    private void falhar(String ip, String email) {
        LoginRateLimiter.Reserva reserva = limitador.reservar(ip, email);
        assertTrue(reserva.permitida(), "A tentativa deveria ter sido permitida");
        limitador.registrarFalha(reserva);
    }

    private void sucesso(String ip, String email) {
        LoginRateLimiter.Reserva reserva = limitador.reservar(ip, email);
        assertTrue(reserva.permitida(), "A tentativa deveria ter sido permitida");
        limitador.registrarSucesso(reserva);
    }

    private void executarConcorrente(int threads, Runnable acao) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch prontas = new CountDownLatch(threads);
        CountDownLatch iniciar = new CountDownLatch(1);
        List<Future<?>> futuros = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                futuros.add(executor.submit(() -> {
                    prontas.countDown();
                    try {
                        iniciar.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(ex);
                    }
                    acao.run();
                    return null;
                }));
            }
            assertTrue(prontas.await(5, TimeUnit.SECONDS));
            iniciar.countDown();
            for (Future<?> futuro : futuros) {
                futuro.get(5, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void bloqueiaCombinacaoIpEmailAposCincoFalhas() {
        for (int i = 0; i < 5; i++) {
            falhar(IP_A, EMAIL);
        }

        LoginRateLimiter.Reserva bloqueada = limitador.reservar(IP_A, EMAIL);

        assertFalse(bloqueada.permitida());
        assertEquals(900, bloqueada.esperaSegundos());
    }

    @Test
    void bloqueiaIpAgregadoAposVinteFalhasSemAfetarOutroIp() {
        for (int i = 0; i < 20; i++) {
            falhar(IP_A, "usuario" + i + "@teste.com");
        }

        LoginRateLimiter.Reserva bloqueada = limitador.reservar(IP_A, "novo@teste.com");
        assertFalse(bloqueada.permitida());
        assertEquals(900, bloqueada.esperaSegundos());

        LoginRateLimiter.Reserva outroIp = limitador.reservar(IP_B, "usuario0@teste.com");
        assertTrue(outroIp.permitida());
    }

    @Test
    void isolaFalhasEntreIpsParaOMesmoEmail() {
        for (int i = 0; i < 5; i++) {
            falhar(IP_A, EMAIL);
        }

        assertFalse(limitador.reservar(IP_A, EMAIL).permitida());
        assertTrue(limitador.reservar(IP_B, EMAIL).permitida());
    }

    @Test
    void normalizaEmailApenasParaAChaveDoLimitador() {
        for (int i = 0; i < 4; i++) {
            falhar(IP_A, " Ana@Teste.com ");
        }
        falhar(IP_A, "ana@teste.com");

        LoginRateLimiter.Reserva bloqueada = limitador.reservar(IP_A, "ANA@TESTE.COM");

        assertFalse(bloqueada.permitida());
        assertEquals(900, bloqueada.esperaSegundos());
    }

    @Test
    void expiraAJanelaDeContagemSemBloqueio() {
        for (int i = 0; i < 4; i++) {
            falhar(IP_A, EMAIL);
        }

        relogio.avancar(QUINZE_MINUTOS);

        // A janela expirou: a próxima falha inicia uma nova contagem.
        for (int i = 0; i < 5; i++) {
            falhar(IP_A, EMAIL);
        }
        assertFalse(limitador.reservar(IP_A, EMAIL).permitida());
    }

    @Test
    void bloqueiaQuandoAQuintaFalhaOcorreDentroDaJanela() {
        for (int i = 0; i < 4; i++) {
            falhar(IP_A, EMAIL);
        }
        relogio.avancar(QUINZE_MINUTOS.minusMillis(1));
        falhar(IP_A, EMAIL);

        LoginRateLimiter.Reserva bloqueada = limitador.reservar(IP_A, EMAIL);
        assertFalse(bloqueada.permitida());
        assertEquals(900, bloqueada.esperaSegundos());
    }

    @Test
    void expiraOBloqueioERecuperaAContagem() {
        for (int i = 0; i < 5; i++) {
            falhar(IP_A, EMAIL);
        }

        relogio.avancar(QUINZE_MINUTOS.minusMillis(500));
        LoginRateLimiter.Reserva aindaBloqueada = limitador.reservar(IP_A, EMAIL);
        assertFalse(aindaBloqueada.permitida());
        assertEquals(1, aindaBloqueada.esperaSegundos());

        relogio.avancar(Duration.ofMillis(500));

        for (int i = 0; i < 5; i++) {
            falhar(IP_A, EMAIL);
        }
        assertFalse(limitador.reservar(IP_A, EMAIL).permitida());
    }

    @Test
    void retryAfterArredondaSegundosParaCima() {
        for (int i = 0; i < 5; i++) {
            falhar(IP_A, EMAIL);
        }

        relogio.avancar(Duration.ofMinutes(14).plusSeconds(58).plusMillis(100));
        LoginRateLimiter.Reserva bloqueada = limitador.reservar(IP_A, EMAIL);

        assertFalse(bloqueada.permitida());
        assertEquals(2, bloqueada.esperaSegundos());

        relogio.avancar(Duration.ofMillis(900));
        assertEquals(1, limitador.reservar(IP_A, EMAIL).esperaSegundos());
    }

    @Test
    void sucessoLimpaFalhasDaCombinacao() {
        for (int i = 0; i < 4; i++) {
            falhar(IP_A, EMAIL);
        }
        sucesso(IP_A, EMAIL);

        for (int i = 0; i < 5; i++) {
            falhar(IP_A, EMAIL);
        }

        assertFalse(limitador.reservar(IP_A, EMAIL).permitida());
    }

    @Test
    void sucessoNaoZeraContadorAgregadoDoIp() {
        for (int i = 0; i < 4; i++) {
            falhar(IP_A, EMAIL);
        }
        for (int i = 0; i < 15; i++) {
            falhar(IP_A, "outro" + i + "@teste.com");
        }

        // 19 falhas agregadas no IP; sucesso libera a vaga sem apagar esse total.
        sucesso(IP_A, EMAIL);

        falhar(IP_A, "nova@teste.com");

        LoginRateLimiter.Reserva bloqueada = limitador.reservar(IP_A, "outra@teste.com");
        assertFalse(bloqueada.permitida());
        assertEquals(900, bloqueada.esperaSegundos());
    }

    @Test
    void limpezaRemoveEntradasExpiradas() {
        falhar(IP_A, EMAIL);
        assertEquals(2, limitador.quantidadeDeEntradas());

        relogio.avancar(QUINZE_MINUTOS);

        assertEquals(2, limitador.limparExpirados(relogio.instant()));
        assertEquals(0, limitador.quantidadeDeEntradas());
    }

    @Test
    void limpezaMantemEntradaComBloqueioAtivo() {
        LoginRateLimiter limitadorCurto = novoLimitador(
                1, 20, Duration.ofMinutes(1), Duration.ofMinutes(5), 100);

        LoginRateLimiter.Reserva reserva = limitadorCurto.reservar(IP_A, EMAIL);
        limitadorCurto.registrarFalha(reserva);
        assertEquals(2, limitadorCurto.quantidadeDeEntradas());

        relogio.avancar(Duration.ofMinutes(2));

        // A janela de 1 minuto expirou, mas a combinação ainda está bloqueada por 3 minutos.
        assertEquals(1, limitadorCurto.limparExpirados(relogio.instant()));
        assertEquals(1, limitadorCurto.quantidadeDeEntradas());

        LoginRateLimiter.Reserva bloqueada = limitadorCurto.reservar(IP_A, EMAIL);
        assertFalse(bloqueada.permitida());
        assertEquals(180, bloqueada.esperaSegundos());
        assertEquals(1, limitadorCurto.quantidadeDeEntradas());

        relogio.avancar(Duration.ofMinutes(3));
        assertEquals(1, limitadorCurto.limparExpirados(relogio.instant()));
        assertEquals(0, limitadorCurto.quantidadeDeEntradas());
    }

    @Test
    void protegeContraCrescimentoIlimitadoDeEntradas() {
        LoginRateLimiter limitadorPequeno = novoLimitador(
                5, 20, QUINZE_MINUTOS, QUINZE_MINUTOS, 2);

        LoginRateLimiter.Reserva primeira = limitadorPequeno.reservar(IP_A, "a@teste.com");
        assertTrue(primeira.permitida());
        limitadorPequeno.registrarFalha(primeira);
        assertEquals(2, limitadorPequeno.quantidadeDeEntradas());

        assertThrows(IllegalStateException.class,
                () -> limitadorPequeno.reservar(IP_B, "b@teste.com"));
        assertEquals(2, limitadorPequeno.quantidadeDeEntradas());

        relogio.avancar(QUINZE_MINUTOS);
        limitadorPequeno.limparExpirados(relogio.instant());
        assertEquals(0, limitadorPequeno.quantidadeDeEntradas());

        assertTrue(limitadorPequeno.reservar(IP_B, "b@teste.com").permitida());
    }

    @Test
    void concorrenciaRespeitaLimiteDeReservasEFalhas() throws Exception {
        int threads = 20;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch prontas = new CountDownLatch(threads);
        CountDownLatch iniciar = new CountDownLatch(1);
        List<Future<LoginRateLimiter.Reserva>> futuros = new ArrayList<>();

        try {
            for (int i = 0; i < threads; i++) {
                futuros.add(executor.submit(() -> {
                    prontas.countDown();
                    iniciar.await(5, TimeUnit.SECONDS);
                    return limitador.reservar(IP_A, EMAIL);
                }));
            }

            assertTrue(prontas.await(5, TimeUnit.SECONDS));
            iniciar.countDown();

            List<LoginRateLimiter.Reserva> reservas = new ArrayList<>();
            for (Future<LoginRateLimiter.Reserva> futuro : futuros) {
                reservas.add(futuro.get(5, TimeUnit.SECONDS));
            }

            List<LoginRateLimiter.Reserva> permitidas = reservas.stream()
                    .filter(LoginRateLimiter.Reserva::permitida)
                    .toList();
            assertEquals(5, permitidas.size());

            List<LoginRateLimiter.Reserva> recusadas = reservas.stream()
                    .filter(reserva -> !reserva.permitida())
                    .toList();
            assertEquals(threads - 5, recusadas.size());
            assertTrue(recusadas.stream()
                    .allMatch(LoginRateLimiter.Reserva::capacidadeTemporariamenteOcupada));
            assertTrue(recusadas.stream()
                    .noneMatch(LoginRateLimiter.Reserva::bloqueioDefinitivo));
            assertTrue(recusadas.stream()
                    .allMatch(reserva -> reserva.esperaSegundos() == 0));

            CountDownLatch falhasProntas = new CountDownLatch(permitidas.size());
            CountDownLatch registrar = new CountDownLatch(1);
            List<Future<?>> confirmacoes = new ArrayList<>();
            for (LoginRateLimiter.Reserva reserva : permitidas) {
                confirmacoes.add(executor.submit(() -> {
                    falhasProntas.countDown();
                    registrar.await(5, TimeUnit.SECONDS);
                    limitador.registrarFalha(reserva);
                    return null;
                }));
            }

            assertTrue(falhasProntas.await(5, TimeUnit.SECONDS));
            registrar.countDown();
            for (Future<?> confirmacao : confirmacoes) {
                confirmacao.get(5, TimeUnit.SECONDS);
            }

            LoginRateLimiter.Reserva bloqueada = limitador.reservar(IP_A, EMAIL);
            assertFalse(bloqueada.permitida());
            assertTrue(bloqueada.bloqueioDefinitivo());
            assertFalse(bloqueada.capacidadeTemporariamenteOcupada());
            assertEquals(900, bloqueada.esperaSegundos());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void cancelarReservaIdempotenteLiberaVagasNasDuasDimensoes() {
        LoginRateLimiter.Reserva[] reservas = new LoginRateLimiter.Reserva[5];
        for (int i = 0; i < 5; i++) {
            reservas[i] = limitador.reservar(IP_A, EMAIL);
            assertTrue(reservas[i].permitida());
        }
        LoginRateLimiter.Reserva semVagaInicial = limitador.reservar(IP_A, EMAIL);
        assertFalse(semVagaInicial.permitida());
        assertTrue(semVagaInicial.capacidadeTemporariamenteOcupada());
        assertFalse(semVagaInicial.bloqueioDefinitivo());
        assertEquals(0, semVagaInicial.esperaSegundos());
        assertEquals(2, limitador.quantidadeDeEntradas());

        limitador.cancelarReserva(reservas[0]);
        limitador.cancelarReserva(reservas[0]);
        limitador.cancelarReserva(reservas[0]);

        LoginRateLimiter.Reserva reposicao = limitador.reservar(IP_A, EMAIL);
        assertTrue(reposicao.permitida());
        LoginRateLimiter.Reserva recusada = limitador.reservar(IP_A, EMAIL);
        assertFalse(recusada.permitida());
        assertTrue(recusada.capacidadeTemporariamenteOcupada());
        assertFalse(recusada.bloqueioDefinitivo());
        assertEquals(0, recusada.esperaSegundos());
        assertEquals(2, limitador.quantidadeDeEntradas());
    }

    @Test
    void cancelarReservaIdempotenteRespeitaLimiteAgregadoDoIp() {
        LoginRateLimiter.Reserva primeira = null;
        for (int i = 0; i < 20; i++) {
            LoginRateLimiter.Reserva reserva = limitador.reservar(IP_A, "user" + i + "@teste.com");
            assertTrue(reserva.permitida());
            if (i == 0) {
                primeira = reserva;
            }
        }
        LoginRateLimiter.Reserva semVaga = limitador.reservar(IP_A, "novo@teste.com");
        assertFalse(semVaga.permitida());
        assertTrue(semVaga.capacidadeTemporariamenteOcupada());
        assertFalse(semVaga.bloqueioDefinitivo());
        assertEquals(0, semVaga.esperaSegundos());

        limitador.cancelarReserva(primeira);
        limitador.cancelarReserva(primeira);

        assertTrue(limitador.reservar(IP_A, "novo@teste.com").permitida());
        LoginRateLimiter.Reserva semVagaNovamente = limitador.reservar(IP_A, "outro@teste.com");
        assertFalse(semVagaNovamente.permitida());
        assertTrue(semVagaNovamente.capacidadeTemporariamenteOcupada());
        assertEquals(0, semVagaNovamente.esperaSegundos());
    }

    @Test
    void cancelarReservaNaoContabilizaFalha() {
        LoginRateLimiter.Reserva reserva = limitador.reservar(IP_A, EMAIL);
        assertTrue(reserva.permitida());

        limitador.cancelarReserva(reserva);

        assertEquals(0, limitador.quantidadeDeEntradas());
        for (int i = 0; i < 5; i++) {
            falhar(IP_A, EMAIL);
        }
        assertFalse(limitador.reservar(IP_A, EMAIL).permitida());
    }

    @Test
    void cancelarReservaAposFinalizacaoNaoAlteraContadores() {
        LoginRateLimiter.Reserva falha = limitador.reservar(IP_A, EMAIL);
        assertTrue(falha.permitida());
        limitador.registrarFalha(falha);
        limitador.cancelarReserva(falha);
        limitador.cancelarReserva(falha);

        for (int i = 0; i < 3; i++) {
            falhar(IP_A, EMAIL);
        }
        LoginRateLimiter.Reserva quinta = limitador.reservar(IP_A, EMAIL);
        assertTrue(quinta.permitida());
        limitador.registrarFalha(quinta);
        assertFalse(limitador.reservar(IP_A, EMAIL).permitida());

        LoginRateLimiter.Reserva sucesso = limitador.reservar(IP_B, EMAIL);
        assertTrue(sucesso.permitida());
        limitador.registrarSucesso(sucesso);
        limitador.cancelarReserva(sucesso);
        limitador.cancelarReserva(sucesso);

        for (int i = 0; i < 5; i++) {
            falhar(IP_B, EMAIL);
        }
        assertFalse(limitador.reservar(IP_B, EMAIL).permitida());
    }

    @Test
    void cancelarReservaTardiaNaoAlteraNovaJanela() {
        LoginRateLimiter.Reserva antiga = limitador.reservar(IP_A, EMAIL);
        assertTrue(antiga.permitida());

        relogio.avancar(QUINZE_MINUTOS);

        LoginRateLimiter.Reserva nova = limitador.reservar(IP_A, EMAIL);
        assertTrue(nova.permitida());

        limitador.cancelarReserva(antiga);

        for (int i = 0; i < 4; i++) {
            LoginRateLimiter.Reserva atual = limitador.reservar(IP_A, EMAIL);
            assertTrue(atual.permitida(), "Reserva " + i);
        }
        LoginRateLimiter.Reserva recusada = limitador.reservar(IP_A, EMAIL);
        assertFalse(recusada.permitida());
        assertTrue(recusada.capacidadeTemporariamenteOcupada());
        assertFalse(recusada.bloqueioDefinitivo());
        assertEquals(0, recusada.esperaSegundos());
    }

    @Test
    void cancelarReservaAposLimpezaNaoAlteraEntradas() {
        LoginRateLimiter.Reserva reserva = limitador.reservar(IP_A, EMAIL);
        assertTrue(reserva.permitida());
        assertEquals(2, limitador.quantidadeDeEntradas());

        relogio.avancar(QUINZE_MINUTOS);
        assertEquals(2, limitador.limparExpirados(relogio.instant()));
        assertEquals(0, limitador.quantidadeDeEntradas());

        limitador.cancelarReserva(reserva);

        assertEquals(0, limitador.quantidadeDeEntradas());
        assertTrue(limitador.reservar(IP_B, EMAIL).permitida());
    }

    @Test
    void reservaEmAndamentoOcupaVagaSemBloqueioDefinitivoEFalhaGeraBloqueio() {
        for (int i = 0; i < 4; i++) {
            falhar(IP_A, EMAIL);
        }

        LoginRateLimiter.Reserva emAndamento = limitador.reservar(IP_A, EMAIL);
        assertTrue(emAndamento.permitida());

        LoginRateLimiter.Reserva recusada = limitador.reservar(IP_A, EMAIL);
        assertFalse(recusada.permitida());
        assertTrue(recusada.capacidadeTemporariamenteOcupada());
        assertFalse(recusada.bloqueioDefinitivo());
        assertEquals(0, recusada.esperaSegundos());

        limitador.registrarFalha(emAndamento);

        LoginRateLimiter.Reserva bloqueada = limitador.reservar(IP_A, EMAIL);
        assertFalse(bloqueada.permitida());
        assertTrue(bloqueada.bloqueioDefinitivo());
        assertFalse(bloqueada.capacidadeTemporariamenteOcupada());
        assertEquals(900, bloqueada.esperaSegundos());
    }

    @Test
    void bloqueioDefinitivoDaCombinacaoTemPrecedenciaSobreCapacidadeTemporariaDoIp() {
        for (int i = 0; i < 5; i++) {
            falhar(IP_A, EMAIL);
        }

        List<LoginRateLimiter.Reserva> reservasOutrosEmails = new ArrayList<>();
        for (int i = 0; i < 15; i++) {
            LoginRateLimiter.Reserva reserva = limitador.reservar(IP_A, "outro" + i + "@teste.com");
            assertTrue(reserva.permitida());
            reservasOutrosEmails.add(reserva);
        }

        LoginRateLimiter.Reserva bloqueada = limitador.reservar(IP_A, EMAIL);
        assertFalse(bloqueada.permitida());
        assertTrue(bloqueada.bloqueioDefinitivo());
        assertFalse(bloqueada.capacidadeTemporariamenteOcupada());
        assertEquals(900, bloqueada.esperaSegundos());

        LoginRateLimiter.Reserva outraCombinacao = limitador.reservar(IP_A, "novo@teste.com");
        assertFalse(outraCombinacao.permitida());
        assertTrue(outraCombinacao.capacidadeTemporariamenteOcupada());
        assertFalse(outraCombinacao.bloqueioDefinitivo());
        assertEquals(0, outraCombinacao.esperaSegundos());

        relogio.avancar(Duration.ofMinutes(5));
        LoginRateLimiter.Reserva aindaBloqueada = limitador.reservar(IP_A, EMAIL);
        assertFalse(aindaBloqueada.permitida());
        assertTrue(aindaBloqueada.bloqueioDefinitivo());
        assertEquals(600, aindaBloqueada.esperaSegundos());

        limitador.cancelarReserva(reservasOutrosEmails.get(0));
        LoginRateLimiter.Reserva aposLiberacao = limitador.reservar(IP_A, EMAIL);
        assertFalse(aposLiberacao.permitida());
        assertTrue(aposLiberacao.bloqueioDefinitivo());
        assertEquals(600, aposLiberacao.esperaSegundos());
    }

    @Test
    void liberarReservaEmAndamentoPermiteNovaTentativaSemTempoDeEspera() {
        LoginRateLimiter.Reserva primeira = null;
        for (int i = 0; i < 5; i++) {
            LoginRateLimiter.Reserva reserva = limitador.reservar(IP_A, EMAIL);
            assertTrue(reserva.permitida());
            if (i == 0) {
                primeira = reserva;
            }
        }

        LoginRateLimiter.Reserva recusada = limitador.reservar(IP_A, EMAIL);
        assertFalse(recusada.permitida());
        assertTrue(recusada.capacidadeTemporariamenteOcupada());
        assertEquals(0, recusada.esperaSegundos());

        limitador.cancelarReserva(primeira);

        LoginRateLimiter.Reserva nova = limitador.reservar(IP_A, EMAIL);
        assertTrue(nova.permitida());
        LoginRateLimiter.Reserva recusadaNovamente = limitador.reservar(IP_A, EMAIL);
        assertFalse(recusadaNovamente.permitida());
        assertTrue(recusadaNovamente.capacidadeTemporariamenteOcupada());
        assertEquals(0, recusadaNovamente.esperaSegundos());
        assertEquals(2, limitador.quantidadeDeEntradas());
    }

    @Test
    void falhaParcialNaFalhaLiberaDimensaoPendenteSemPerderFalhaAplicada() {
        LoginRateLimiter parcial = new LimitadorComFalhaParcialNaFalha(relogio);
        LoginRateLimiter.Reserva reserva = parcial.reservar(IP_A, EMAIL);
        assertTrue(reserva.permitida());

        IllegalStateException erro = assertThrows(IllegalStateException.class,
                () -> parcial.registrarFalha(reserva));
        assertEquals("falha ao atualizar IP+e-mail", erro.getMessage());

        assertEquals(1, parcial.quantidadeDeEntradas());
        parcial.cancelarReserva(reserva);
        assertEquals(1, parcial.quantidadeDeEntradas());

        for (int i = 0; i < 5; i++) {
            LoginRateLimiter.Reserva nova = parcial.reservar(IP_A, EMAIL);
            assertTrue(nova.permitida(), "Iteração " + i);
            parcial.registrarFalha(nova);
        }
        LoginRateLimiter.Reserva bloqueada = parcial.reservar(IP_A, EMAIL);
        assertFalse(bloqueada.permitida());
        assertEquals(900, bloqueada.esperaSegundos());
        assertEquals(2, parcial.quantidadeDeEntradas());
    }

    @Test
    void falhaParcialNoSucessoLiberaReservaSemApagarFalhasExistentes() {
        LoginRateLimiter parcial = new LimitadorComFalhaParcialNoSucesso(relogio);
        for (int i = 0; i < 4; i++) {
            LoginRateLimiter.Reserva falha = parcial.reservar(IP_A, EMAIL);
            assertTrue(falha.permitida());
            parcial.registrarFalha(falha);
        }
        LoginRateLimiter.Reserva reserva = parcial.reservar(IP_A, EMAIL);
        assertTrue(reserva.permitida());

        IllegalStateException erro = assertThrows(IllegalStateException.class,
                () -> parcial.registrarSucesso(reserva));
        assertEquals("falha ao limpar IP+e-mail", erro.getMessage());

        assertEquals(2, parcial.quantidadeDeEntradas());
        parcial.cancelarReserva(reserva);
        assertEquals(2, parcial.quantidadeDeEntradas());

        LoginRateLimiter.Reserva quinta = parcial.reservar(IP_A, EMAIL);
        assertTrue(quinta.permitida());
        parcial.registrarFalha(quinta);
        LoginRateLimiter.Reserva bloqueada = parcial.reservar(IP_A, EMAIL);
        assertFalse(bloqueada.permitida());
        assertEquals(900, bloqueada.esperaSegundos());
    }

    @Test
    void finalizacaoDuplicadaConcorrenteContaUmaUnicaFalha() throws Exception {
        LoginRateLimiter.Reserva reserva = limitador.reservar(IP_A, EMAIL);
        assertTrue(reserva.permitida());

        executarConcorrente(20, () -> limitador.registrarFalha(reserva));

        assertEquals(2, limitador.quantidadeDeEntradas());
        for (int i = 0; i < 3; i++) {
            falhar(IP_A, EMAIL);
        }
        LoginRateLimiter.Reserva quinta = limitador.reservar(IP_A, EMAIL);
        assertTrue(quinta.permitida());
        limitador.registrarFalha(quinta);
        LoginRateLimiter.Reserva bloqueada = limitador.reservar(IP_A, EMAIL);
        assertFalse(bloqueada.permitida());
        assertEquals(900, bloqueada.esperaSegundos());
    }

    @Test
    void finalizacaoDuplicadaConcorrenteRespeitaLimiteAgregadoDoIp() throws Exception {
        LoginRateLimiter.Reserva reserva = limitador.reservar(IP_A, EMAIL);
        assertTrue(reserva.permitida());

        executarConcorrente(20, () -> limitador.registrarFalha(reserva));

        for (int i = 0; i < 18; i++) {
            falhar(IP_A, "outro" + i + "@teste.com");
        }
        LoginRateLimiter.Reserva vigesima = limitador.reservar(IP_A, "ultimo@teste.com");
        assertTrue(vigesima.permitida());
        limitador.registrarFalha(vigesima);
        LoginRateLimiter.Reserva bloqueada = limitador.reservar(IP_A, "depois@teste.com");
        assertFalse(bloqueada.permitida());
        assertEquals(900, bloqueada.esperaSegundos());
    }

    @Test
    void cancelamentoDuplicadoConcorrenteLiberaUmaUnicaVaga() throws Exception {
        LoginRateLimiter.Reserva primeira = null;
        for (int i = 0; i < 5; i++) {
            LoginRateLimiter.Reserva reserva = limitador.reservar(IP_A, EMAIL);
            assertTrue(reserva.permitida());
            if (i == 0) {
                primeira = reserva;
            }
        }

        LoginRateLimiter.Reserva alvo = primeira;
        executarConcorrente(20, () -> limitador.cancelarReserva(alvo));

        assertTrue(limitador.reservar(IP_A, EMAIL).permitida());
        LoginRateLimiter.Reserva recusada = limitador.reservar(IP_A, EMAIL);
        assertFalse(recusada.permitida());
        assertTrue(recusada.capacidadeTemporariamenteOcupada());
        assertFalse(recusada.bloqueioDefinitivo());
        assertEquals(0, recusada.esperaSegundos());
        assertEquals(2, limitador.quantidadeDeEntradas());
    }

    @Test
    void sucessoDuplicadoConcorrenteLimpaUmaUnicaVez() throws Exception {
        LoginRateLimiter.Reserva reserva = limitador.reservar(IP_A, EMAIL);
        assertTrue(reserva.permitida());

        executarConcorrente(20, () -> limitador.registrarSucesso(reserva));

        assertEquals(0, limitador.quantidadeDeEntradas());
        for (int i = 0; i < 5; i++) {
            falhar(IP_A, EMAIL);
        }
        assertFalse(limitador.reservar(IP_A, EMAIL).permitida());
    }

    private static final class LimitadorComFalhaParcialNaFalha extends LoginRateLimiter {

        LimitadorComFalhaParcialNaFalha(Clock relogio) {
            super(relogio, 5, 20, QUINZE_MINUTOS, QUINZE_MINUTOS, 10_000);
        }

        @Override
        void registrarFalhaNaChaveIpEmail(LoginRateLimiter.Reserva reserva, Instant agora) {
            if (falhar) {
                falhar = false;
                throw new IllegalStateException("falha ao atualizar IP+e-mail");
            }
            super.registrarFalhaNaChaveIpEmail(reserva, agora);
        }

        private boolean falhar = true;
    }

    private static final class LimitadorComFalhaParcialNoSucesso extends LoginRateLimiter {

        LimitadorComFalhaParcialNoSucesso(Clock relogio) {
            super(relogio, 5, 20, QUINZE_MINUTOS, QUINZE_MINUTOS, 10_000);
        }

        @Override
        void registrarSucessoNaChaveIpEmail(LoginRateLimiter.Reserva reserva, Instant agora) {
            if (falhar) {
                falhar = false;
                throw new IllegalStateException("falha ao limpar IP+e-mail");
            }
            super.registrarSucessoNaChaveIpEmail(reserva, agora);
        }

        private boolean falhar = true;
    }
}
