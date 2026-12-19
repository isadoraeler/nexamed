package com.nexamed.api.consulta;

import jakarta.validation.constraints.NotNull;

public record ConsultaRequest(
        @NotNull(message = "Médico é obrigatório") Long medicoId,
        @NotNull(message = "Data e hora de início são obrigatórias") String dataHoraInicio
) {}
