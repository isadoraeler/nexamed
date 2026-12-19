package com.nexamed.api.erro;

public class FusoHorarioInvalidoException extends RuntimeException {

    public FusoHorarioInvalidoException(String mensagem) {
        super(mensagem);
    }
}
