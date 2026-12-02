package com.nexamed.api.medico;

public record MedicoResponse(Long id, String nome, String email, String crm, String especialidade) {

    public static MedicoResponse de(Medico medico) {
        return new MedicoResponse(
                medico.getId(),
                medico.getUsuario().getNome(),
                medico.getUsuario().getEmail(),
                medico.getCrm(),
                medico.getEspecialidade().getNome());
    }
}