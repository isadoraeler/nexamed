package com.nexamed.api.config;

import com.nexamed.api.usuario.Perfil;
import com.nexamed.api.usuario.Usuario;
import com.nexamed.api.usuario.UsuarioRepository;
import com.nexamed.api.validacao.SenhaBcryptValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class AdminInicialInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminInicialInitializer.class);

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String senha;

    public AdminInicialInitializer(UsuarioRepository usuarioRepository,
                                   PasswordEncoder passwordEncoder,
                                   @Value("${admin.email:}") String email,
                                   @Value("${admin.senha:}") String senha) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.senha = senha;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isBlank() || senha.isBlank()) {
            log.info("Admin inicial não criado: defina ADMIN_EMAIL e ADMIN_SENHA para criá-lo");
            return;
        }
        if (senha.length() < 8) {
            log.warn("Admin inicial não criado: a senha deve ter pelo menos 8 caracteres");
            return;
        }
        if (!SenhaBcryptValidator.dentroDoLimite(senha)) {
            log.warn("Admin inicial não criado: a senha deve ter no máximo 72 bytes (UTF-8)");
            return;
        }
        if (usuarioRepository.existsByEmail(email)) {
            log.info("Admin inicial já existe");
            return;
        }
        usuarioRepository.save(new Usuario("Administrador", email,
                passwordEncoder.encode(senha), Perfil.ADMIN));
        log.info("Admin inicial criado");
    }
}