package com.nexamed.api.consulta;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.OffsetDateTime;
import java.time.ZoneId;

public record ConsultaResponse(Long id, Long medicoId, String medico, String especialidade,
                               String paciente, OffsetDateTime dataHoraInicio,
                               OffsetDateTime dataHoraFim, StatusConsulta status) {

    private static final ZoneId ZONA_CLINICA = ZoneId.of("America/Sao_Paulo");

    public static ConsultaResponse de(Consulta consulta) {
        return new ConsultaResponse(
                consulta.getId(),
                consulta.getMedico().getId(),
                consulta.getMedico().getUsuario().getNome(),
                consulta.getMedico().getEspecialidade().getNome(),
                consulta.getPaciente().getUsuario().getNome(),
                consulta.getDataHoraInicio().atZone(ZONA_CLINICA).toOffsetDateTime(),
                consulta.getDataHoraFim().atZone(ZONA_CLINICA).toOffsetDateTime(),
                consulta.getStatus());
    }
}
