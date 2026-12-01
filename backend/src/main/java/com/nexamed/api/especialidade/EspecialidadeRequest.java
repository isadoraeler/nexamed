package com.nexamed.api.especialidade;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record EspecialidadeRequest(
        @NotBlank(message = "Nome é obrigatório")
        @Size(max = 100, message = "O nome deve ter até 100 caracteres") String nome,
        @NotNull(message = "Duração é obrigatória")
        @Min(value = 5, message = "A duração mínima é 5 minutos")
        @Max(value = 480, message = "A duração máxima é 480 minutos") Integer duracaoMinutos
) {}