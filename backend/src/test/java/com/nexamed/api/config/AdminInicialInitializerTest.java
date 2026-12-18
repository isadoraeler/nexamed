package com.nexamed.api.config;

import com.nexamed.api.usuario.Perfil;
import com.nexamed.api.usuario.Usuario;
import com.nexamed.api.usuario.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminInicialInitializerTest {

    private final UsuarioRepository repositorio = mock(UsuarioRepository.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder();

    @Test
    void criaAdminQuandoAsVariaveisExistem() {
        when(repositorio.existsByEmail("admin@teste.com")).thenReturn(false);

        new AdminInicialInitializer(repositorio, encoder, "admin@teste.com", "SenhaForte123").run(null);

        ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);
        verify(repositorio).save(captor.capture());
        Usuario salvo = captor.getValue();
        assertEquals(Perfil.ADMIN, salvo.getPerfil());
        assertNotEquals("SenhaForte123", salvo.getSenhaHash());
        assertTrue(encoder.matches("SenhaForte123", salvo.getSenhaHash()));
    }

    @Test
    void naoCriaAdminQuandoAsVariaveisEstaoVazias() {
        new AdminInicialInitializer(repositorio, encoder, "", "").run(null);

        verify(repositorio, never()).save(any());
    }

    @Test
    void naoCriaAdminComSenhaCurta() {
        new AdminInicialInitializer(repositorio, encoder, "admin@teste.com", "curta").run(null);

        verify(repositorio, never()).save(any());
    }

    @Test
    void naoCriaAdminComSenhaAcimaDe72Bytes() {
        String senha = "é".repeat(37); // 37 caracteres = 74 bytes UTF-8

        assertDoesNotThrow(() ->
                new AdminInicialInitializer(repositorio, encoder, "admin@teste.com", senha).run(null));

        verify(repositorio, never()).save(any());
    }

    @Test
    void criaAdminComSenhaDe72BytesUtf8() {
        String senha = "é".repeat(36); // 36 caracteres = 72 bytes UTF-8
        when(repositorio.existsByEmail("admin@teste.com")).thenReturn(false);

        new AdminInicialInitializer(repositorio, encoder, "admin@teste.com", senha).run(null);

        ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);
        verify(repositorio).save(captor.capture());
        assertTrue(encoder.matches(senha, captor.getValue().getSenhaHash()));
    }

    @Test
    void naoDuplicaAdminJaExistente() {
        when(repositorio.existsByEmail("admin@teste.com")).thenReturn(true);

        new AdminInicialInitializer(repositorio, encoder, "admin@teste.com", "SenhaForte123").run(null);

        verify(repositorio, never()).save(any());
    }
}