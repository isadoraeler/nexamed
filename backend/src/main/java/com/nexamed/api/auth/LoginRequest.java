package com.nexamed.api.auth;

import com.nexamed.api.validacao.SenhaBcrypt;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "E-mail é obrigatório")
        @Email(message = "E-mail inválido")
        @Size(max = 255, message = "O e-mail deve ter no máximo 255 caracteres")
        String email,
        @NotBlank(message = "Senha é obrigatória")
        @SenhaBcrypt
        String senha
) {}