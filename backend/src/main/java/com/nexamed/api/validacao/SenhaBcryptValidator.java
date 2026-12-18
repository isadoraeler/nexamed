package com.nexamed.api.validacao;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.nio.charset.StandardCharsets;

public class SenhaBcryptValidator implements ConstraintValidator<SenhaBcrypt, String> {

    public static final int LIMITE_BYTES = 72;

    @Override
    public boolean isValid(String senha, ConstraintValidatorContext context) {
        return dentroDoLimite(senha);
    }

    /**
     * Informa se a senha respeita o limite de 72 bytes em UTF-8 do BCrypt.
     * Valores nulos são aceitos para permitir combinar com @NotBlank.
     */
    public static boolean dentroDoLimite(String senha) {
        if (senha == null) {
            return true;
        }
        return senha.getBytes(StandardCharsets.UTF_8).length <= LIMITE_BYTES;
    }
}
