package com.nexamed.api.consulta;

import com.nexamed.api.especialidade.Especialidade;
import com.nexamed.api.medico.Medico;
import com.nexamed.api.paciente.Paciente;
import com.nexamed.api.usuario.Perfil;
import com.nexamed.api.usuario.Usuario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class ConsultaTest {

    private Medico medico;
    private Paciente paciente;

    @BeforeEach
    void preparar() {
        medico = new Medico(
                new Usuario("Dr. Carlos Teste", "carlos@teste.com", "hash", Perfil.MEDICO),
                "123456/ES",
                new Especialidade("Cardiologia", 45));
        paciente = new Paciente(
                new Usuario("Ana Teste", "ana@teste.com", "hash", Perfil.PACIENTE),
                "98765432100", "27999990000", LocalDate.of(1998, 3, 10), true,
                "1.0", "hash-ficticio", Instant.parse("2026-12-05T13:00:00Z"));
    }

    private Consulta consulta() {
        LocalDateTime inicio = LocalDateTime.parse("2026-12-21T09:30:00");
        return new Consulta(paciente, medico, inicio, inicio.plusMinutes(45));
    }

    @Test
    void novaConsultaNasceAgendada() {
        assertEquals(StatusConsulta.AGENDADA, consulta().getStatus());
    }

    @Test
    void recusaInicioDepoisDoFim() {
        LocalDateTime inicio = LocalDateTime.parse("2026-12-21T10:00:00");

        assertThrows(IllegalArgumentException.class,
                () -> new Consulta(paciente, medico, inicio, inicio.minusMinutes(5)));
    }

    @Test
    void recusaInicioIgualAoFim() {
        LocalDateTime inicio = LocalDateTime.parse("2026-12-21T10:00:00");

        assertThrows(IllegalArgumentException.class,
                () -> new Consulta(paciente, medico, inicio, inicio));
    }

    @Test
    void cancelarMudaOStatusParaCancelada() {
        Consulta consulta = consulta();

        consulta.cancelar();

        assertEquals(StatusConsulta.CANCELADA, consulta.getStatus());
    }

    @Test
    void concluirMudaOStatusParaConcluida() {
        Consulta consulta = consulta();

        consulta.concluir();

        assertEquals(StatusConsulta.CONCLUIDA, consulta.getStatus());
    }
}