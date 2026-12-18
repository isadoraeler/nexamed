package com.nexamed.api.validacao;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Valida que a senha tem no máximo 72 bytes em UTF-8, limite do BCrypt.
 * Valores nulos são aceitos para permitir combinar com @NotBlank.
 */
@Documented
@Constraint(validatedBy = SenhaBcryptValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface SenhaBcrypt {

    String message() default "A senha deve ter no máximo 72 bytes (UTF-8)";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
