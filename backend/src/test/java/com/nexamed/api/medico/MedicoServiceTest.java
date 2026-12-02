package com.nexamed.api.medico;

import com.nexamed.api.erro.ConflitoException;
import com.nexamed.api.erro.NaoEncontradoException;
import com.nexamed.api.especialidade.Especialidade;
import com.nexamed.api.especialidade.EspecialidadeRepository;
import com.nexamed.api.usuario.Perfil;
import com.nexamed.api.usuario.Usuario;
import com.nexamed.api.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MedicoServiceTest {

    private MedicoRepository medicoRepository;
    private UsuarioRepository usuarioRepository;
    private EspecialidadeRepository especialidadeRepository;
    private PasswordEncoder encoder;
    private MedicoService service;

    private final MedicoRequest dados =
            new MedicoRequest("Dr. Carlos Teste", "carlos@teste.com", "Medico1234", "123456/ES", 1L);

    @BeforeEach
    void preparar() {
        medicoRepository = mock(MedicoRepository.class);
        usuarioRepository = mock(UsuarioRepository.class);
        especialidadeRepository = mock(EspecialidadeRepository.class);
        encoder = new BCryptPasswordEncoder();
        service = new MedicoService(medicoRepository, usuarioRepository, especialidadeRepository, encoder);
    }

    @Test
    void cadastraMedicoComPerfilMedicoESenhaEmHash() {
        Especialidade cardiologia = new Especialidade("Cardiologia", 45);
        when(especialidadeRepository.findById(1L)).thenReturn(Optional.of(cardiologia));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(i -> i.getArgument(0));
        when(medicoRepository.save(any(Medico.class))).thenAnswer(i -> i.getArgument(0));

        Medico medico = service.cadastrar(dados);

        assertEquals(Perfil.MEDICO, medico.getUsuario().getPerfil());
        assertEquals("123456/ES", medico.getCrm());
        assertEquals(cardiologia, medico.getEspecialidade());
        assertNotEquals("Medico1234", medico.getUsuario().getSenhaHash());
        assertTrue(encoder.matches("Medico1234", medico.getUsuario().getSenhaHash()));
    }

    @Test
    void recusaEmailJaCadastrado() {
        when(usuarioRepository.existsByEmail("carlos@teste.com")).thenReturn(true);

        assertThrows(ConflitoException.class, () -> service.cadastrar(dados));
        verify(usuarioRepository, never()).save(any());
        verify(medicoRepository, never()).save(any());
    }

    @Test
    void recusaCrmJaCadastrado() {
        when(medicoRepository.existsByCrm("123456/ES")).thenReturn(true);

        assertThrows(ConflitoException.class, () -> service.cadastrar(dados));
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void recusaEspecialidadeInexistente() {
        when(especialidadeRepository.findById(1L)).thenReturn(Optional.empty());

        assertThrows(NaoEncontradoException.class, () -> service.cadastrar(dados));
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void listarPorEspecialidadeInexistenteLancaNaoEncontrado() {
        when(especialidadeRepository.existsById(99L)).thenReturn(false);

        assertThrows(NaoEncontradoException.class, () -> service.listar(99L));
    }
}