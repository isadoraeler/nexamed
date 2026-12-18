package com.nexamed.api.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Limitador em memória para tentativas de login.
 *
 * Cada tentativa reserva uma vaga de forma atômica nas chaves IP e IP+e-mail antes
 * da autenticação. Em falha, a vaga vira uma falha contabilizada; em sucesso, a vaga
 * é liberada. Assim, requisições concorrentes não ultrapassam o limite enquanto os
 * contadores ainda não foram atualizados.
 *
 * Cada reserva finaliza cada dimensão no máximo uma vez. Se uma finalização falhar
 * ou não puder ser concluída, {@link #cancelarReserva(Reserva)} libera as dimensões
 * ainda pendentes de forma idempotente.
 *
 * Uma recusa por capacidade temporariamente ocupada (reservas em andamento, sem
 * falhas confirmadas suficientes para bloqueio) não tem tempo de espera definido.
 * Um bloqueio definitivo, com tempo de espera, só existe após as falhas atingirem
 * o limite configurado. Se houver bloqueio definitivo em qualquer uma das duas
 * dimensões (IP ou IP+e-mail), ele tem precedência sobre a classificação de
 * capacidade temporariamente ocupada.
 */
@Service
public class LoginRateLimiter {

    private static final int INTERVALO_LIMPEZA_OPERACOES = 256;
    private static final long ESPERA_MINIMA_SEGUNDOS = 1L;

    private final Clock clock;
    private final int limitePorIpEmail;
    private final int limitePorIp;
    private final Duration janela;
    private final Duration bloqueio;
    private final int maximoEntradas;

    private final ConcurrentHashMap<Chave, Estado> estados = new ConcurrentHashMap<>();
    private final AtomicInteger totalEntradas = new AtomicInteger();
    private final AtomicLong operacoes = new AtomicLong();

    public LoginRateLimiter(
            Clock clock,
            @Value("${app.login-rate-limit.max-falhas-por-ip-email:5}") int limitePorIpEmail,
            @Value("${app.login-rate-limit.max-falhas-por-ip:20}") int limitePorIp,
            @Value("${app.login-rate-limit.janela:PT15M}") Duration janela,
            @Value("${app.login-rate-limit.bloqueio:PT15M}") Duration bloqueio,
            @Value("${app.login-rate-limit.max-entradas:10000}") int maximoEntradas) {
        if (limitePorIpEmail < 1 || limitePorIp < 1) {
            throw new IllegalArgumentException("Os limites de tentativas devem ser maiores que zero");
        }
        if (janela == null || janela.isZero() || janela.isNegative()) {
            throw new IllegalArgumentException("A janela de contagem deve ser positiva");
        }
        if (bloqueio == null || bloqueio.isZero() || bloqueio.isNegative()) {
            throw new IllegalArgumentException("O tempo de bloqueio deve ser positivo");
        }
        if (maximoEntradas < 1) {
            throw new IllegalArgumentException("O máximo de entradas deve ser maior que zero");
        }

        this.clock = clock;
        this.limitePorIpEmail = limitePorIpEmail;
        this.limitePorIp = limitePorIp;
        this.janela = janela;
        this.bloqueio = bloqueio;
        this.maximoEntradas = maximoEntradas;
    }

    public Reserva reservar(String ip, String email) {
        Instant agora = clock.instant();
        executarLimpezaPeriodica(agora);

        String ipNormalizado = ip == null ? "" : ip.strip();
        Chave chaveIp = Chave.deIp(ipNormalizado);
        Chave chaveIpEmail = Chave.deIpEmail(ipNormalizado, normalizarEmail(email));

        Decisao decisaoIp = reservarChave(chaveIp, limitePorIp, agora);
        if (!decisaoIp.permitida()) {
            if (decisaoIp.motivo() == MotivoIndisponibilidade.CAPACIDADE_TEMPORARIAMENTE_OCUPADA) {
                // A capacidade do IP pode estar ocupada mesmo havendo bloqueio definitivo ativo
                // na combinação IP+e-mail; nesse caso o bloqueio definitivo tem precedência.
                Decisao bloqueioDaCombinacao = consultarBloqueioDefinitivo(chaveIpEmail, agora);
                if (bloqueioDaCombinacao != null) {
                    return recusada(bloqueioDaCombinacao);
                }
            }
            return recusada(decisaoIp);
        }

        Decisao decisaoIpEmail;
        try {
            decisaoIpEmail = reservarChave(chaveIpEmail, limitePorIpEmail, agora);
        } catch (RuntimeException ex) {
            liberarReserva(chaveIp, decisaoIp.inicioJanela(), agora);
            throw ex;
        }

        if (!decisaoIpEmail.permitida()) {
            liberarReserva(chaveIp, decisaoIp.inicioJanela(), agora);
            return recusada(decisaoIpEmail);
        }

        return Reserva.permitida(
                chaveIp, chaveIpEmail,
                decisaoIp.inicioJanela(), decisaoIpEmail.inicioJanela());
    }

    private static Reserva recusada(Decisao decisao) {
        if (decisao.motivo() == MotivoIndisponibilidade.BLOQUEIO_DEFINITIVO) {
            return Reserva.bloqueada(decisao.esperaSegundos());
        }
        return Reserva.capacidadeOcupada();
    }

    public void registrarFalha(Reserva reserva) {
        if (reserva == null || !reserva.permitida()) {
            return;
        }

        Instant agora = clock.instant();
        try {
            executarUmaVez(reserva.legIpFinalizada,
                    () -> registrarFalhaNaChaveIp(reserva, agora));
            executarUmaVez(reserva.legIpEmailFinalizada,
                    () -> registrarFalhaNaChaveIpEmail(reserva, agora));
        } catch (RuntimeException | Error ex) {
            cancelarSemMascarar(reserva, ex);
            throw ex;
        }
    }

    public void registrarSucesso(Reserva reserva) {
        if (reserva == null || !reserva.permitida()) {
            return;
        }

        Instant agora = clock.instant();
        try {
            // Libera apenas a vaga do IP, preservando as falhas agregadas de outras tentativas.
            executarUmaVez(reserva.legIpFinalizada,
                    () -> registrarSucessoNaChaveIp(reserva, agora));
            // No sucesso, limpa as falhas (e eventual bloqueio) da combinação IP+e-mail.
            executarUmaVez(reserva.legIpEmailFinalizada,
                    () -> registrarSucessoNaChaveIpEmail(reserva, agora));
        } catch (RuntimeException | Error ex) {
            cancelarSemMascarar(reserva, ex);
            throw ex;
        }
    }

    /**
     * Cancela uma reserva ainda aberta, liberando as dimensões que não foram
     * finalizadas. É idempotente: chamadas repetidas ou posteriores a uma
     * finalização normal não alteram contadores. Uma finalização tardia não afeta
     * uma janela nova porque as operações conferem o início da janela da reserva.
     */
    public void cancelarReserva(Reserva reserva) {
        if (reserva == null || !reserva.permitida()) {
            return;
        }

        Instant agora = clock.instant();
        RuntimeException falha = null;
        try {
            executarUmaVez(reserva.legIpFinalizada,
                    () -> liberarReserva(reserva.chaveIp, reserva.inicioJanelaIp, agora));
        } catch (RuntimeException ex) {
            falha = ex;
        }
        try {
            executarUmaVez(reserva.legIpEmailFinalizada,
                    () -> liberarReserva(reserva.chaveIpEmail, reserva.inicioJanelaIpEmail, agora));
        } catch (RuntimeException ex) {
            if (falha == null) {
                falha = ex;
            } else {
                falha.addSuppressed(ex);
            }
        }
        if (falha != null) {
            throw falha;
        }
    }

    private void cancelarSemMascarar(Reserva reserva, Throwable original) {
        try {
            cancelarReserva(reserva);
        } catch (RuntimeException | Error cancelamento) {
            original.addSuppressed(cancelamento);
        }
    }

    private static void executarUmaVez(AtomicBoolean finalizada, Runnable acao) {
        if (!finalizada.compareAndSet(false, true)) {
            return;
        }
        try {
            acao.run();
        } catch (RuntimeException | Error ex) {
            // A atualização atômica da chave não foi aplicada; permite nova tentativa de finalização.
            finalizada.set(false);
            throw ex;
        }
    }

    void registrarFalhaNaChaveIp(Reserva reserva, Instant agora) {
        registrarFalhaEm(reserva.chaveIp, limitePorIp, reserva.inicioJanelaIp, agora);
    }

    void registrarFalhaNaChaveIpEmail(Reserva reserva, Instant agora) {
        registrarFalhaEm(reserva.chaveIpEmail, limitePorIpEmail, reserva.inicioJanelaIpEmail, agora);
    }

    void registrarSucessoNaChaveIp(Reserva reserva, Instant agora) {
        liberarReserva(reserva.chaveIp, reserva.inicioJanelaIp, agora);
    }

    void registrarSucessoNaChaveIpEmail(Reserva reserva, Instant agora) {
        limparFalhasDaCombinacao(reserva.chaveIpEmail, reserva.inicioJanelaIpEmail);
    }

    private Decisao reservarChave(Chave chave, int limite, Instant agora) {
        Decisao[] decisao = new Decisao[1];

        estados.compute(chave, (ignorada, atual) -> {
            Estado estado = estadoAtualizado(atual, agora);

            if (estado.bloqueioAtivo(agora)) {
                decisao[0] = Decisao.bloqueada(segundosAte(estado.bloqueadoAte(), agora));
                return estado;
            }

            if (estado.falhas() + estado.reservas() >= limite) {
                // Não há bloqueio definitivo aqui: as vagas restantes estão ocupadas
                // por tentativas em andamento, então ainda não existe tempo de espera definido.
                decisao[0] = Decisao.capacidadeTemporariamenteOcupada();
                return estado;
            }

            if (atual == null && totalEntradas.incrementAndGet() > maximoEntradas) {
                totalEntradas.decrementAndGet();
                throw new IllegalStateException("Capacidade máxima de chaves do limitador de login atingida");
            }

            decisao[0] = Decisao.permitida(estado.inicioJanela());
            return estado.comUmaReserva();
        });

        return decisao[0];
    }

    private Decisao consultarBloqueioDefinitivo(Chave chave, Instant agora) {
        Decisao[] decisao = new Decisao[1];
        estados.computeIfPresent(chave, (ignorada, atual) -> {
            if (atual.bloqueioAtivo(agora)) {
                decisao[0] = Decisao.bloqueada(segundosAte(atual.bloqueadoAte(), agora));
            }
            return atual;
        });
        return decisao[0];
    }

    private void registrarFalhaEm(Chave chave, int limite, Instant inicioJanela, Instant agora) {
        estados.computeIfPresent(chave, (ignorada, atual) -> {
            if (!atual.inicioJanela().equals(inicioJanela) || atual.reservas() <= 0) {
                return atual;
            }
            if (atual.bloqueadoAte() != null && !agora.isBefore(atual.bloqueadoAte())) {
                return atual;
            }
            if (!agora.isBefore(atual.inicioJanela().plus(janela))) {
                return atual;
            }

            int falhas = atual.falhas() + 1;
            int reservas = atual.reservas() - 1;
            Instant bloqueadoAte = atual.bloqueadoAte();

            if (falhas >= limite && (bloqueadoAte == null || !agora.isBefore(bloqueadoAte))) {
                bloqueadoAte = agora.plus(bloqueio);
            }

            return new Estado(falhas, reservas, atual.inicioJanela(), bloqueadoAte);
        });
    }

    private void liberarReserva(Chave chave, Instant inicioJanela, Instant agora) {
        estados.computeIfPresent(chave, (ignorada, atual) -> {
            if (!atual.inicioJanela().equals(inicioJanela) || atual.reservas() <= 0) {
                return atual;
            }

            int reservas = atual.reservas() - 1;
            if (reservas == 0 && atual.falhas() == 0 && !atual.bloqueioAtivo(agora)) {
                totalEntradas.decrementAndGet();
                return null;
            }

            return new Estado(atual.falhas(), reservas, atual.inicioJanela(), atual.bloqueadoAte());
        });
    }

    private void limparFalhasDaCombinacao(Chave chave, Instant inicioJanela) {
        estados.computeIfPresent(chave, (ignorada, atual) -> {
            if (!atual.inicioJanela().equals(inicioJanela) || atual.reservas() <= 0) {
                return atual;
            }

            int reservas = atual.reservas() - 1;
            if (reservas == 0) {
                totalEntradas.decrementAndGet();
                return null;
            }

            return new Estado(0, reservas, atual.inicioJanela(), null);
        });
    }

    private Estado estadoAtualizado(Estado atual, Instant agora) {
        if (atual == null) {
            return Estado.novo(agora);
        }
        if (atual.bloqueadoAte() != null) {
            if (atual.bloqueioAtivo(agora)) {
                return atual;
            }
            return Estado.novo(agora);
        }
        if (!agora.isBefore(atual.inicioJanela().plus(janela))) {
            return Estado.novo(agora);
        }
        return atual;
    }

    private void executarLimpezaPeriodica(Instant agora) {
        long numeroOperacao = operacoes.incrementAndGet();
        if (numeroOperacao % INTERVALO_LIMPEZA_OPERACOES == 0) {
            limparExpirados(agora);
        }
    }

    int limparExpirados(Instant agora) {
        int removidas = 0;
        for (Map.Entry<Chave, Estado> entrada : estados.entrySet()) {
            if (expirado(entrada.getValue(), agora)
                    && estados.remove(entrada.getKey(), entrada.getValue())) {
                totalEntradas.decrementAndGet();
                removidas++;
            }
        }
        return removidas;
    }

    private boolean expirado(Estado estado, Instant agora) {
        if (estado.bloqueioAtivo(agora)) {
            return false;
        }
        if (estado.bloqueadoAte() != null) {
            return true;
        }
        return !agora.isBefore(estado.inicioJanela().plus(janela));
    }

    private static long segundosAte(Instant alvo, Instant agora) {
        Duration restante = Duration.between(agora, alvo);
        if (restante.isZero() || restante.isNegative()) {
            return ESPERA_MINIMA_SEGUNDOS;
        }

        long segundos = restante.getSeconds();
        if (restante.getNano() > 0) {
            segundos++;
        }
        return Math.max(ESPERA_MINIMA_SEGUNDOS, segundos);
    }

    private static String normalizarEmail(String email) {
        return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    }

    int quantidadeDeEntradas() {
        return totalEntradas.get();
    }

    public static final class Reserva {

        private final boolean permitida;
        private final MotivoIndisponibilidade motivo;
        private final long esperaSegundos;
        private final Chave chaveIp;
        private final Chave chaveIpEmail;
        private final Instant inicioJanelaIp;
        private final Instant inicioJanelaIpEmail;
        private final AtomicBoolean legIpFinalizada = new AtomicBoolean();
        private final AtomicBoolean legIpEmailFinalizada = new AtomicBoolean();

        private Reserva(boolean permitida, MotivoIndisponibilidade motivo, long esperaSegundos,
                        Chave chaveIp, Chave chaveIpEmail,
                        Instant inicioJanelaIp, Instant inicioJanelaIpEmail) {
            this.permitida = permitida;
            this.motivo = motivo;
            this.esperaSegundos = esperaSegundos;
            this.chaveIp = chaveIp;
            this.chaveIpEmail = chaveIpEmail;
            this.inicioJanelaIp = inicioJanelaIp;
            this.inicioJanelaIpEmail = inicioJanelaIpEmail;
        }

        static Reserva permitida(Chave chaveIp, Chave chaveIpEmail,
                                 Instant inicioJanelaIp, Instant inicioJanelaIpEmail) {
            return new Reserva(true, null, 0, chaveIp, chaveIpEmail,
                    inicioJanelaIp, inicioJanelaIpEmail);
        }

        static Reserva bloqueada(long esperaSegundos) {
            return new Reserva(false, MotivoIndisponibilidade.BLOQUEIO_DEFINITIVO,
                    Math.max(ESPERA_MINIMA_SEGUNDOS, esperaSegundos),
                    null, null, null, null);
        }

        static Reserva capacidadeOcupada() {
            return new Reserva(false,
                    MotivoIndisponibilidade.CAPACIDADE_TEMPORARIAMENTE_OCUPADA,
                    0, null, null, null, null);
        }

        public boolean permitida() {
            return permitida;
        }

        public boolean bloqueioDefinitivo() {
            return motivo == MotivoIndisponibilidade.BLOQUEIO_DEFINITIVO;
        }

        public boolean capacidadeTemporariamenteOcupada() {
            return motivo == MotivoIndisponibilidade.CAPACIDADE_TEMPORARIAMENTE_OCUPADA;
        }

        /**
         * Segundos restantes de um bloqueio definitivo. Vale zero quando a recusa
         * ocorreu apenas por capacidade temporariamente ocupada.
         */
        public long esperaSegundos() {
            return esperaSegundos;
        }
    }

    private enum MotivoIndisponibilidade {
        BLOQUEIO_DEFINITIVO,
        CAPACIDADE_TEMPORARIAMENTE_OCUPADA
    }

    private enum TipoChave {
        IP,
        IP_EMAIL
    }

    private record Chave(TipoChave tipo, String ip, String email) {

        static Chave deIp(String ip) {
            return new Chave(TipoChave.IP, ip, "");
        }

        static Chave deIpEmail(String ip, String email) {
            return new Chave(TipoChave.IP_EMAIL, ip, email);
        }
    }

    private record Estado(int falhas, int reservas, Instant inicioJanela, Instant bloqueadoAte) {

        static Estado novo(Instant agora) {
            return new Estado(0, 0, agora, null);
        }

        boolean bloqueioAtivo(Instant agora) {
            return bloqueadoAte != null && agora.isBefore(bloqueadoAte);
        }

        Estado comUmaReserva() {
            return new Estado(falhas, reservas + 1, inicioJanela, bloqueadoAte);
        }
    }

    private record Decisao(boolean permitida, Instant inicioJanela,
                           MotivoIndisponibilidade motivo, long esperaSegundos) {

        static Decisao permitida(Instant inicioJanela) {
            return new Decisao(true, inicioJanela, null, 0);
        }

        static Decisao bloqueada(long esperaSegundos) {
            return new Decisao(false, null,
                    MotivoIndisponibilidade.BLOQUEIO_DEFINITIVO, esperaSegundos);
        }

        static Decisao capacidadeTemporariamenteOcupada() {
            return new Decisao(false, null,
                    MotivoIndisponibilidade.CAPACIDADE_TEMPORARIAMENTE_OCUPADA, 0);
        }
    }
}
