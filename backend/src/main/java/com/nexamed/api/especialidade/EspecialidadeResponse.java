package com.nexamed.api.especialidade;

public record EspecialidadeResponse(Long id, String nome, int duracaoMinutos) {

    public static EspecialidadeResponse de(Especialidade especialidade) {
        return new EspecialidadeResponse(
                especialidade.getId(),
                especialidade.getNome(),
                especialidade.getDuracaoMinutos());
    }
}