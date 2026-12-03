package com.nexamed.api.horario;

import java.time.DayOfWeek;
import java.time.LocalTime;

public record HorarioAtendimentoResponse(Long id, Long medicoId, DayOfWeek diaSemana,
                                         LocalTime horaInicio, LocalTime horaFim) {

    public static HorarioAtendimentoResponse de(HorarioAtendimento horario) {
        return new HorarioAtendimentoResponse(
                horario.getId(),
                horario.getMedico().getId(),
                horario.getDiaSemana(),
                horario.getHoraInicio(),
                horario.getHoraFim());
    }
}