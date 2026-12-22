package com.nexamed.api.consulta;

import com.nexamed.api.auditoria.AcaoAuditoria;
import com.nexamed.api.auditoria.AuditoriaService;
import com.nexamed.api.erro.ConflitoException;
import com.nexamed.api.erro.NaoEncontradoException;
import com.nexamed.api.especialidade.Especialidade;
import com.nexamed.api.medico.Medico;
import com.nexamed.api.paciente.Paciente;
import com.nexamed.api.usuario.Perfil;
import com.nexamed.api.usuario.Usuario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ConsultaStatusServiceTest {

    private static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");
    // Terça-feira, 08/12/2026, às 10:00 em Brasília
    private static final Clock RELOGIO = Clock.fixed(Instant.parse("2026-12-08T13:00:00Z"), ZONA);

    private ConsultaRepository repositorio;
    private AuditoriaService auditoriaService;
    private ConsultaStatusService service;
    private Medico medico;
    private Paciente paciente;

    @BeforeEach
    void preparar() {
        repositorio = mock(ConsultaRepository.class);
        auditoriaService = mock(AuditoriaService.class);
        service = new ConsultaStatusService(repositorio, auditoriaService, RELOGIO);
        medico = new Medico(
                new Usuario("Dr. Carlos Teste", "carlos@teste.com", "hash", Perfil.MEDICO),
                "123456/ES",
                new Especialidade("Cardiologia", 45));
        paciente = new Paciente(
                new Usuario("Ana Teste", "ana@teste.com", "hash", Perfil.PACIENTE),
                "98765432100", "27999990000", LocalDate.of(1998, 3, 10), true,
                "1.0", calcularHash("teste"), RELOGIO.instant());
    }

    private Consulta consulta(String inicio) {
        LocalDateTime i = LocalDateTime.parse(inicio);
        Consulta consulta = new Consulta(paciente, medico, i, i.plusMinutes(45));
        ReflectionTestUtils.setField(consulta, "id", 1L);
        return consulta;
    }

    private Consulta consultaDoPaciente(String inicio) {
        Consulta consulta = consulta(inicio);
        when(repositorio.findByIdAndPacienteUsuarioEmail(1L, "ana@teste.com"))
                .thenReturn(Optional.of(consulta));
        return consulta;
    }

    private Consulta consultaDoMedico(String inicio) {
        Consulta consulta = consulta(inicio);
        when(repositorio.findByIdAndMedicoUsuarioEmail(1L, "carlos@teste.com"))
                .thenReturn(Optional.of(consulta));
        return consulta;
    }

    @Test
    void cancelaComMaisDe24HorasDeAntecedencia() {
        consultaDoPaciente("2026-12-10T09:00:00");

        Consulta cancelada = service.cancelar(1L, "ana@teste.com");

        assertEquals(StatusConsulta.CANCELADA, cancelada.getStatus());
        verify(auditoriaService).registrar(
                "ana@teste.com", AcaoAuditoria.CONSULTA_CANCELADA, "consultaId=1");
    }

    @Test
    void cancelaComExatamente24HorasDeAntecedencia() {
        consultaDoPaciente("2026-12-09T10:00:00");

        assertEquals(StatusConsulta.CANCELADA, service.cancelar(1L, "ana@teste.com").getStatus());
    }

    @Test
    void recusaCancelarComMenosDe24Horas() {
        Consulta consulta = consultaDoPaciente("2026-12-09T09:59:00");

        assertThrows(ConflitoException.class, () -> service.cancelar(1L, "ana@teste.com"));
        assertEquals(StatusConsulta.AGENDADA, consulta.getStatus());
        verifyNoInteractions(auditoriaService);
    }

    @Test
    void recusaCancelarConsultaJaCancelada() {
        Consulta consulta = consultaDoPaciente("2026-12-10T09:00:00");
        consulta.cancelar();

        assertThrows(ConflitoException.class, () -> service.cancelar(1L, "ana@teste.com"));
        verifyNoInteractions(auditoriaService);
    }

    @Test
    void recusaCancelarConsultaJaConcluida() {
        Consulta consulta = consultaDoPaciente("2026-12-10T09:00:00");
        consulta.concluir();

        assertThrows(ConflitoException.class, () -> service.cancelar(1L, "ana@teste.com"));
        assertEquals(StatusConsulta.CONCLUIDA, consulta.getStatus());
        // O serviço não chama save; a persistência ocorre por dirty checking no @Transactional.
        verify(repositorio, never()).save(any());
        verifyNoInteractions(auditoriaService);
    }

    @Test
    void recusaCancelarConsultaDeOutraPessoaOuInexistente() {
        when(repositorio.findByIdAndPacienteUsuarioEmail(1L, "bruno@teste.com"))
                .thenReturn(Optional.empty());

        assertThrows(NaoEncontradoException.class, () -> service.cancelar(1L, "bruno@teste.com"));
        verifyNoInteractions(auditoriaService);
    }

    @Test
    void concluiConsultaQueJaComecou() {
        consultaDoMedico("2026-12-08T09:00:00");

        assertEquals(StatusConsulta.CONCLUIDA, service.concluir(1L, "carlos@teste.com").getStatus());
        verify(auditoriaService).registrar(
                "carlos@teste.com", AcaoAuditoria.CONSULTA_CONCLUIDA, "consultaId=1");
    }

    @Test
    void recusaConcluirConsultaQueAindaNaoComecou() {
        Consulta consulta = consultaDoMedico("2026-12-08T11:00:00");

        assertThrows(ConflitoException.class, () -> service.concluir(1L, "carlos@teste.com"));
        assertEquals(StatusConsulta.AGENDADA, consulta.getStatus());
        verifyNoInteractions(auditoriaService);
    }

    @Test
    void concluiConsultaExatamenteNoMinutoDeInicio() {
        // Relógio fixo às 10:00 em Brasília; início exatamente no mesmo minuto.
        Consulta consulta = consultaDoMedico("2026-12-08T10:00:00");

        Consulta concluida = service.concluir(1L, "carlos@teste.com");

        assertEquals(StatusConsulta.CONCLUIDA, concluida.getStatus());
        // O serviço não chama save; a persistência ocorre por dirty checking no @Transactional.
        verify(repositorio, never()).save(any());
    }

    @Test
    void recusaConcluirConsultaJaConcluida() {
        Consulta consulta = consultaDoMedico("2026-12-08T09:00:00");
        consulta.concluir();

        assertThrows(ConflitoException.class, () -> service.concluir(1L, "carlos@teste.com"));
        verifyNoInteractions(auditoriaService);
    }

    @Test
    void recusaConcluirConsultaCancelada() {
        Consulta consulta = consultaDoMedico("2026-12-08T09:00:00");
        consulta.cancelar();

        assertThrows(ConflitoException.class, () -> service.concluir(1L, "carlos@teste.com"));
        verifyNoInteractions(auditoriaService);
    }

    @Test
    void recusaConcluirConsultaDeOutroMedico() {
        when(repositorio.findByIdAndMedicoUsuarioEmail(1L, "marta@teste.com"))
                .thenReturn(Optional.empty());

        assertThrows(NaoEncontradoException.class, () -> service.concluir(1L, "marta@teste.com"));
        verifyNoInteractions(auditoriaService);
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