package com.nexamed.api.paciente;

import com.nexamed.api.validacao.SenhaBcrypt;
import jakarta.validation.constraints.*;
import java.time.LocalDate;

public record CadastroPacienteRequest(
        @NotBlank(message = "Nome é obrigatório")
        @Size(max = 255, message = "O nome deve ter no máximo 255 caracteres") String nome,
        @NotBlank(message = "E-mail é obrigatório") @Email(message = "E-mail inválido")
        @Size(max = 255, message = "O e-mail deve ter no máximo 255 caracteres") String email,
        @NotBlank(message = "Senha é obrigatória")
        @Size(min = 8, message = "A senha deve ter no mínimo 8 caracteres")
        @SenhaBcrypt String senha,
        @NotBlank(message = "CPF é obrigatório")
        @Pattern(regexp = "\\d{11}", message = "O CPF deve ter 11 dígitos, só números") String cpf,
        @NotBlank(message = "Telefone é obrigatório")
        @Size(max = 255, message = "O telefone deve ter no máximo 255 caracteres") String telefone,
        @NotNull(message = "Data de nascimento é obrigatória")
        @Past(message = "A data de nascimento deve estar no passado") LocalDate dataNascimento,
        @AssertTrue(message = "É obrigatório aceitar o termo LGPD") boolean consentimentoLgpd,
        @NotBlank(message = "Versão do termo é obrigatória") String termoVersao,
        @NotBlank(message = "Hash do termo é obrigatório") String termoHash
) {}
