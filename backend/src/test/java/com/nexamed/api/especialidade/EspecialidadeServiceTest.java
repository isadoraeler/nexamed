package com.nexamed.api.especialidade;

import com.nexamed.api.erro.ConflitoException;
import com.nexamed.api.erro.NaoEncontradoException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EspecialidadeServiceTest {

    @Mock
    private EspecialidadeRepository repositorio;

    @InjectMocks
    private EspecialidadeService service;

    @Test
    void criaEspecialidadeNovaRemovendoEspacosDoNome() {
        when(repositorio.existsByNomeIgnoreCase("Cardiologia")).thenReturn(false);
        when(repositorio.save(any(Especialidade.class))).thenAnswer(i -> i.getArgument(0));

        Especialidade criada = service.criar(new EspecialidadeRequest("  Cardiologia  ", 45));

        assertEquals("Cardiologia", criada.getNome());
        assertEquals(45, criada.getDuracaoMinutos());
    }

    @Test
    void recusaNomeRepetidoNaCriacao() {
        when(repositorio.existsByNomeIgnoreCase("Cardiologia")).thenReturn(true);

        assertThrows(ConflitoException.class,
                () -> service.criar(new EspecialidadeRequest("Cardiologia", 45)));
        verify(repositorio, never()).save(any());
    }

    @Test
    void atualizaEspecialidadeExistente() {
        Especialidade existente = new Especialidade("Pediatria", 30);
        when(repositorio.findById(1L)).thenReturn(Optional.of(existente));
        when(repositorio.existsByNomeIgnoreCaseAndIdNot("Pediatria Geral", 1L)).thenReturn(false);

        Especialidade atualizada = service.atualizar(1L, new EspecialidadeRequest("Pediatria Geral", 40));

        assertEquals("Pediatria Geral", atualizada.getNome());
        assertEquals(40, atualizada.getDuracaoMinutos());
    }

    @Test
    void recusaAtualizarEspecialidadeInexistente() {
        when(repositorio.findById(99L)).thenReturn(Optional.empty());

        assertThrows(NaoEncontradoException.class,
                () -> service.atualizar(99L, new EspecialidadeRequest("Qualquer", 30)));
    }

    @Test
    void recusaNomeDeOutraEspecialidadeNaAtualizacao() {
        when(repositorio.findById(1L)).thenReturn(Optional.of(new Especialidade("Pediatria", 30)));
        when(repositorio.existsByNomeIgnoreCaseAndIdNot("Cardiologia", 1L)).thenReturn(true);

        assertThrows(ConflitoException.class,
                () -> service.atualizar(1L, new EspecialidadeRequest("Cardiologia", 30)));
    }
}