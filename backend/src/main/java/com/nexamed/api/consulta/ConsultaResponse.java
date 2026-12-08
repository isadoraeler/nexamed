package com.nexamed.api.consulta;

import java.time.LocalDateTime;

public record ConsultaResponse(Long id, Long medicoId, String medico, String especialidade,
                               String paciente, LocalDateTime dataHoraInicio,
                               LocalDateTime dataHoraFim, StatusConsulta status) {

    public static ConsultaResponse de(Consulta consulta) {
        return new ConsultaResponse(
                consulta.getId(),
                consulta.getMedico().getId(),
                consulta.getMedico().getUsuario().getNome(),
                consulta.getMedico().getEspecialidade().getNome(),
                consulta.getPaciente().getUsuario().getNome(),
                consulta.getDataHoraInicio(),
                consulta.getDataHoraFim(),
                consulta.getStatus());
    }
}