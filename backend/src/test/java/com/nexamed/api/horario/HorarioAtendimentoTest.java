package com.nexamed.api.horario;

import com.nexamed.api.especialidade.Especialidade;
import com.nexamed.api.medico.Medico;
import com.nexamed.api.usuario.Perfil;
import com.nexamed.api.usuario.Usuario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

class HorarioAtendimentoTest {

    private Medico medico;
    private HorarioAtendimento manha; // 08:00 às 12:00

    @BeforeEach
    void preparar() {
        medico = new Medico(
                new Usuario("Dr. Carlos Teste", "carlos@teste.com", "hash", Perfil.MEDICO),
                "123456/ES",
                new Especialidade("Cardiologia", 45));
        manha = new HorarioAtendimento(medico, DayOfWeek.MONDAY,
                LocalTime.of(8, 0), LocalTime.of(12, 0));
    }

    private boolean sobrepoe(String inicio, String fim) {
        return manha.sobrepoe(LocalTime.parse(inicio), LocalTime.parse(fim));
    }

    @Test
    void sobrepoeQuandoInvadeOFimDoHorario() {
        assertTrue(sobrepoe("11:00", "13:00"));
    }

    @Test
    void sobrepoeQuandoInvadeOInicioDoHorario() {
        assertTrue(sobrepoe("07:00", "09:00"));
    }

    @Test
    void sobrepoeQuandoEstaDentroDoHorario() {
        assertTrue(sobrepoe("09:00", "10:00"));
    }

    @Test
    void sobrepoeQuandoEnvolveOHorarioInteiro() {
        assertTrue(sobrepoe("07:00", "13:00"));
    }

    @Test
    void naoSobrepoeQuandoApenasEncostaNoFim() {
        assertFalse(sobrepoe("12:00", "14:00"));
    }

    @Test
    void naoSobrepoeQuandoApenasEncostaNoInicio() {
        assertFalse(sobrepoe("06:00", "08:00"));
    }

    @Test
    void naoSobrepoeQuandoEstaDepois() {
        assertFalse(sobrepoe("13:00", "14:00"));
    }

    @Test
    void recusaInicioDepoisDoFim() {
        assertThrows(IllegalArgumentException.class, () ->
                new HorarioAtendimento(medico, DayOfWeek.MONDAY,
                        LocalTime.of(15, 0), LocalTime.of(9, 0)));
    }

    @Test
    void recusaInicioIgualAoFim() {
        assertThrows(IllegalArgumentException.class, () ->
                new HorarioAtendimento(medico, DayOfWeek.MONDAY,
                        LocalTime.of(9, 0), LocalTime.of(9, 0)));
    }
}