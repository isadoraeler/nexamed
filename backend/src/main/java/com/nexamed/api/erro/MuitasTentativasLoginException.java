package com.nexamed.api.erro;

public class MuitasTentativasLoginException extends RuntimeException {

    private final Long retryAfterSegundos;

    private MuitasTentativasLoginException(String mensagem, Long retryAfterSegundos) {
        super(mensagem);
        this.retryAfterSegundos = retryAfterSegundos;
    }

    public static MuitasTentativasLoginException bloqueioDefinitivo(long retryAfterSegundos) {
        long segundos = Math.max(1L, retryAfterSegundos);
        String unidade = segundos == 1L ? "segundo" : "segundos";
        return new MuitasTentativasLoginException(
                "Muitas tentativas de login. Tente novamente em " + segundos + " " + unidade + ".",
                segundos);
    }

    public static MuitasTentativasLoginException capacidadeTemporariamenteOcupada() {
        return new MuitasTentativasLoginException(
                "Muitas tentativas de login em andamento. Tente novamente em instantes.",
                null);
    }

    public boolean temRetryAfter() {
        return retryAfterSegundos != null;
    }

    public long getRetryAfterSegundos() {
        if (retryAfterSegundos == null) {
            throw new IllegalStateException("Esta exceção não possui tempo de espera definido");
        }
        return retryAfterSegundos;
    }
}
