package com.nexamed.api.medico;

import com.nexamed.api.validacao.SenhaBcrypt;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record MedicoRequest(
        @NotBlank(message = "Nome é obrigatório")
        @Size(max = 255, message = "O nome deve ter no máximo 255 caracteres") String nome,
        @NotBlank(message = "E-mail é obrigatório") @Email(message = "E-mail inválido")
        @Size(max = 255, message = "O e-mail deve ter no máximo 255 caracteres") String email,
        @NotBlank(message = "Senha é obrigatória")
        @Size(min = 8, message = "A senha deve ter no mínimo 8 caracteres")
        @SenhaBcrypt String senha,
        @NotBlank(message = "CRM é obrigatório")
        @Pattern(regexp = "\\d{4,7}/[A-Z]{2}",
                message = "O CRM deve seguir o formato 123456/ES") String crm,
        @NotNull(message = "Especialidade é obrigatória") Long especialidadeId
) {}