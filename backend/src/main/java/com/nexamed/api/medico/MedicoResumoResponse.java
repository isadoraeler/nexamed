package com.nexamed.api.medico;

public record MedicoResumoResponse(Long id, String nome, String crm, String especialidade) {

    public static MedicoResumoResponse de(Medico medico) {
        return new MedicoResumoResponse(
                medico.getId(),
                medico.getUsuario().getNome(),
                medico.getCrm(),
                medico.getEspecialidade().getNome());
    }
}