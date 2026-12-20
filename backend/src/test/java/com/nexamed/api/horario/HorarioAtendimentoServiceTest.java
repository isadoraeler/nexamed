package com.nexamed.api.horario;

import com.nexamed.api.erro.ConflitoException;
import com.nexamed.api.erro.NaoEncontradoException;
import com.nexamed.api.erro.RegraDeNegocioException;
import com.nexamed.api.especialidade.Especialidade;
import com.nexamed.api.medico.Medico;
import com.nexamed.api.medico.MedicoRepository;
import com.nexamed.api.usuario.Perfil;
import com.nexamed.api.usuario.Usuario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class HorarioAtendimentoServiceTest {

    private HorarioAtendimentoRepository repositorio;
    private MedicoRepository medicoRepository;
    private HorarioAtendimentoService service;
    private Medico medico;

    @BeforeEach
    void preparar() {
        repositorio = mock(HorarioAtendimentoRepository.class);
        medicoRepository = mock(MedicoRepository.class);
        service = new HorarioAtendimentoService(repositorio, medicoRepository);

        medico = new Medico(
                new Usuario("Dr. Carlos Teste", "carlos@teste.com", "hash", Perfil.MEDICO),
                "123456/ES",
                new Especialidade("Cardiologia", 45));
        when(medicoRepository.findById(1L)).thenReturn(Optional.of(medico));
        when(repositorio.save(any(HorarioAtendimento.class))).thenAnswer(i -> i.getArgument(0));
    }

    private HorarioAtendimentoRequest pedido(DayOfWeek dia, String inicio, String fim) {
        return new HorarioAtendimentoRequest(dia, LocalTime.parse(inicio), LocalTime.parse(fim));
    }

    private HorarioAtendimento existente(DayOfWeek dia, String inicio, String fim) {
        return new HorarioAtendimento(medico, dia, LocalTime.parse(inicio), LocalTime.parse(fim));
    }

    @Test
    void cadastraHorarioValido() {
        HorarioAtendimento criado = service.cadastrar(1L, pedido(DayOfWeek.MONDAY, "08:00", "12:00"));

        assertEquals(DayOfWeek.MONDAY, criado.getDiaSemana());
        assertEquals(LocalTime.of(8, 0), criado.getHoraInicio());
        assertEquals(LocalTime.of(12, 0), criado.getHoraFim());
    }

    @Test
    void recusaInicioDepoisDoFim() {
        assertThrows(RegraDeNegocioException.class,
                () -> service.cadastrar(1L, pedido(DayOfWeek.MONDAY, "15:00", "09:00")));
        verify(repositorio, never()).save(any());
    }

    @Test
    void recusaInicioIgualAoFim() {
        assertThrows(RegraDeNegocioException.class,
                () -> service.cadastrar(1L, pedido(DayOfWeek.MONDAY, "09:00", "09:00")));
    }

    @Test
    void recusaHorarioQueSobrepoeOutroDoMesmoDia() {
        when(repositorio.findByMedicoIdAndDiaSemana(1L, DayOfWeek.MONDAY))
                .thenReturn(List.of(existente(DayOfWeek.MONDAY, "08:00", "12:00")));

        assertThrows(ConflitoException.class,
                () -> service.cadastrar(1L, pedido(DayOfWeek.MONDAY, "11:00", "13:00")));
        verify(repositorio, never()).save(any());
    }

    @Test
    void aceitaHorarioQueApenasEncostaEmOutro() {
        when(repositorio.findByMedicoIdAndDiaSemana(1L, DayOfWeek.MONDAY))
                .thenReturn(List.of(existente(DayOfWeek.MONDAY, "08:00", "12:00")));

        HorarioAtendimento criado = service.cadastrar(1L, pedido(DayOfWeek.MONDAY, "12:00", "14:00"));

        assertEquals(LocalTime.of(12, 0), criado.getHoraInicio());
    }

    @Test
    void recusaMedicoInexistente() {
        assertThrows(NaoEncontradoException.class,
                () -> service.cadastrar(99L, pedido(DayOfWeek.MONDAY, "08:00", "12:00")));
    }

    @Test
    void listaOrdenadoPorDiaEHorario() {
        when(medicoRepository.existsById(1L)).thenReturn(true);
        when(repositorio.findByMedicoId(1L)).thenReturn(List.of(
                existente(DayOfWeek.TUESDAY, "08:00", "12:00"),
                existente(DayOfWeek.MONDAY, "14:00", "18:00"),
                existente(DayOfWeek.MONDAY, "08:00", "12:00")));

        List<HorarioAtendimento> lista = service.listar(1L);

        assertEquals(DayOfWeek.MONDAY, lista.get(0).getDiaSemana());
        assertEquals(LocalTime.of(8, 0), lista.get(0).getHoraInicio());
        assertEquals(LocalTime.of(14, 0), lista.get(1).getHoraInicio());
        assertEquals(DayOfWeek.TUESDAY, lista.get(2).getDiaSemana());
    }

    @Test
    void recusaListarHorariosDeMedicoInexistente() {
        when(medicoRepository.existsById(99L)).thenReturn(false);

        assertThrows(NaoEncontradoException.class, () -> service.listar(99L));
        verify(repositorio, never()).findByMedicoId(any());
    }
}