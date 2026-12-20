package com.nexamed.api.especialidade;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EspecialidadeTest {

    @Test
    void criaEspecialidadeComNomeEDuracao() {
        Especialidade especialidade = new Especialidade("Cardiologia", 45);

        assertEquals("Cardiologia", especialidade.getNome());
        assertEquals(45, especialidade.getDuracaoMinutos());
    }

    @Test
    void recusaDuracaoZero() {
        assertThrows(IllegalArgumentException.class, () -> new Especialidade("Cardiologia", 0));
    }

    @Test
    void recusaDuracaoNegativa() {
        assertThrows(IllegalArgumentException.class, () -> new Especialidade("Cardiologia", -10));
    }

    @Test
    void atualizaNomeEDuracao() {
        Especialidade especialidade = new Especialidade("Pediatria", 30);

        especialidade.atualizar("Pediatria Geral", 40);

        assertEquals("Pediatria Geral", especialidade.getNome());
        assertEquals(40, especialidade.getDuracaoMinutos());
    }

    @Test
    void recusaAtualizarComDuracaoInvalidaSemAlterarOsDados() {
        Especialidade especialidade = new Especialidade("Pediatria", 30);

        assertThrows(IllegalArgumentException.class, () -> especialidade.atualizar("Outro nome", 0));

        assertEquals("Pediatria", especialidade.getNome());
        assertEquals(30, especialidade.getDuracaoMinutos());
    }
}