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
import java.time.ZoneOffset;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ConsultaServiceTest {

    private ConsultaRepository repositorio;
    private ConsultaService service;
    private Medico medico;
    private Paciente paciente;

    @BeforeEach
    void preparar() {
        repositorio = mock(ConsultaRepository.class);
        service = new ConsultaService(repositorio);
        medico = new Medico(
                new Usuario("Dr. Carlos Teste", "carlos@teste.com", "hash", Perfil.MEDICO),
                "123456/ES",
                new Especialidade("Cardiologia", 45));
        paciente = new Paciente(
                new Usuario("Ana Teste", "ana@teste.com", "hash", Perfil.PACIENTE),
                "98765432100", "27999990000", LocalDate.of(1998, 3, 10), true,
                "1.0", calcularHash("teste"), Instant.parse("2026-12-05T13:00:00Z"));
    }

    private Consulta consulta(String inicio) {
        LocalDateTime i = LocalDateTime.parse(inicio);
        return new Consulta(paciente, medico, i, i.plusMinutes(45));
    }

    @Test
    void listaAsConsultasDoPaciente() {
        when(repositorio.findByPacienteUsuarioEmailOrderByDataHoraInicioAsc("ana@teste.com"))
                .thenReturn(List.of(consulta("2026-12-14T09:30:00"), consulta("2026-12-14T14:00:00")));

        List<ConsultaResponse> lista = service.listarDoPaciente("ana@teste.com", null);

        assertEquals(2, lista.size());
        assertEquals("Dr. Carlos Teste", lista.get(0).medico());
        assertEquals("Ana Teste", lista.get(0).paciente());
        assertEquals("Cardiologia", lista.get(0).especialidade());
        assertEquals(StatusConsulta.AGENDADA, lista.get(0).status());
    }

    @Test
    void listaAsConsultasDoMedico() {
        when(repositorio.findByMedicoUsuarioEmailOrderByDataHoraInicioAsc("carlos@teste.com"))
                .thenReturn(List.of(consulta("2026-12-14T09:30:00")));

        List<ConsultaResponse> lista = service.listarDoMedico("carlos@teste.com", null);

        assertEquals(1, lista.size());
        assertEquals("Ana Teste", lista.get(0).paciente());
    }

    @Test
    void filtraPorStatus() {
        when(repositorio.findByPacienteUsuarioEmailOrderByDataHoraInicioAsc("ana@teste.com"))
                .thenReturn(List.of(consulta("2026-12-14T09:30:00")));

        assertEquals(1, service.listarDoPaciente("ana@teste.com", StatusConsulta.AGENDADA).size());
        assertTrue(service.listarDoPaciente("ana@teste.com", StatusConsulta.CANCELADA).isEmpty());
    }

    @Test
    void respostaContemOffsetDeSaoPaulo() {
        when(repositorio.findByPacienteUsuarioEmailOrderByDataHoraInicioAsc("ana@teste.com"))
                .thenReturn(List.of(consulta("2026-12-14T09:30:00")));

        List<ConsultaResponse> lista = service.listarDoPaciente("ana@teste.com", null);

        assertEquals(1, lista.size());
        assertEquals(ZoneOffset.of("-03:00"), lista.get(0).dataHoraInicio().getOffset());
        assertEquals(ZoneOffset.of("-03:00"), lista.get(0).dataHoraFim().getOffset());
    }

    private String calcularHash(String texto) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(texto.getBytes(StandardCharsets.UTF_8));
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) {
                    hexString.append('0');
                }
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }
}