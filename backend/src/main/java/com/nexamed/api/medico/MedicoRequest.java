package com.nexamed.api.medico;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record MedicoRequest(
        @NotBlank(message = "Nome é obrigatório") String nome,
        @NotBlank(message = "E-mail é obrigatório") @Email(message = "E-mail inválido") String email,
        @NotBlank(message = "Senha é obrigatória")
        @Size(min = 8, max = 72, message = "A senha deve ter entre 8 e 72 caracteres") String senha,
        @NotBlank(message = "CRM é obrigatório")
        @Pattern(regexp = "\\d{4,7}/[A-Z]{2}",
                message = "O CRM deve seguir o formato 123456/ES") String crm,
        @NotNull(message = "Especialidade é obrigatória") Long especialidadeId
) {}