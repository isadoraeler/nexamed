package com.nexamed.api.consulta;

import com.nexamed.api.auditoria.AcaoAuditoria;
import com.nexamed.api.auditoria.AuditoriaService;
import com.nexamed.api.erro.ConflitoException;
import com.nexamed.api.erro.FusoHorarioInvalidoException;
import com.nexamed.api.erro.NaoEncontradoException;
import com.nexamed.api.erro.RegraDeNegocioException;
import com.nexamed.api.especialidade.Especialidade;
import com.nexamed.api.medico.Medico;
import com.nexamed.api.medico.MedicoRepository;
import com.nexamed.api.paciente.Paciente;
import com.nexamed.api.paciente.PacienteRepository;
import com.nexamed.api.usuario.Perfil;
import com.nexamed.api.usuario.Usuario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AgendamentoServiceTest {

    private static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");
    private static final Clock RELOGIO = Clock.fixed(Instant.parse("2026-12-05T13:00:00Z"), ZONA);
    private static final LocalDate SEGUNDA = LocalDate.of(2026, 12, 7);

    private PacienteRepository pacienteRepository;
    private MedicoRepository medicoRepository;
    private ConsultaRepository consultaRepository;
    private DisponibilidadeService disponibilidadeService;
    private AuditoriaService auditoriaService;
    private AgendamentoService service;
    private Medico medico;
    private Paciente paciente;

    @BeforeEach
    void preparar() {
        pacienteRepository = mock(PacienteRepository.class);
        medicoRepository = mock(MedicoRepository.class);
        consultaRepository = mock(ConsultaRepository.class);
        disponibilidadeService = mock(DisponibilidadeService.class);
        auditoriaService = mock(AuditoriaService.class);
        service = new AgendamentoService(pacienteRepository, medicoRepository,
                consultaRepository, disponibilidadeService, auditoriaService, RELOGIO);

        medico = new Medico(
                new Usuario("Dr. Carlos Teste", "carlos@teste.com", "hash", Perfil.MEDICO),
                "123456/ES",
                new Especialidade("Cardiologia", 45));
        paciente = new Paciente(
                new Usuario("Ana Teste", "ana@teste.com", "hash", Perfil.PACIENTE),
                "98765432100", "27999990000", LocalDate.of(1998, 3, 10), true,
                "1.0", calcularHash("teste"), RELOGIO.instant());

        when(pacienteRepository.findByUsuarioEmail("ana@teste.com")).thenReturn(Optional.of(paciente));
        when(pacienteRepository.buscarParaAgendar(any())).thenReturn(Optional.of(paciente));
        when(medicoRepository.buscarParaAgendar(1L)).thenReturn(Optional.of(medico));
        when(consultaRepository.save(any(Consulta.class))).thenAnswer(i -> {
            Consulta consulta = i.getArgument(0);
            ReflectionTestUtils.setField(consulta, "id", 42L);
            return consulta;
        });
    }

    private void horariosLivresNaSegunda(String... inicios) {
        List<HorariosDisponiveisResponse.Faixa> faixas = java.util.Arrays.stream(inicios)
                .map(i -> new HorariosDisponiveisResponse.Faixa(
                        LocalTime.parse(i), LocalTime.parse(i).plusMinutes(45)))
                .toList();
        when(disponibilidadeService.calcular(1L, SEGUNDA))
                .thenReturn(new HorariosDisponiveisResponse(1L, SEGUNDA, 45, faixas));
    }

    private ConsultaRequest pedido(String dataHora) {
        return new ConsultaRequest(1L, dataHora);
    }

    @Test
    void agendaHorarioLivreComDuracaoDaEspecialidade() {
        horariosLivresNaSegunda("08:00", "09:30");

        Consulta consulta = service.agendar("ana@teste.com", pedido("2026-12-07T09:30:00-03:00"));

        assertEquals(StatusConsulta.AGENDADA, consulta.getStatus());
        assertEquals(LocalDateTime.parse("2026-12-07T09:30:00"), consulta.getDataHoraInicio());
        assertEquals(LocalDateTime.parse("2026-12-07T10:15:00"), consulta.getDataHoraFim());
        assertSame(paciente, consulta.getPaciente());
        assertSame(medico, consulta.getMedico());
        verify(auditoriaService).registrar(
                "ana@teste.com", AcaoAuditoria.CONSULTA_AGENDADA, "consultaId=42");
    }

    @Test
    void registraAuditoriaSomenteDepoisDeSalvarAConsulta() {
        horariosLivresNaSegunda("09:30");

        service.agendar("ana@teste.com", pedido("2026-12-07T09:30:00-03:00"));

        org.mockito.InOrder ordem = inOrder(consultaRepository, auditoriaService);
        ordem.verify(consultaRepository).save(any(Consulta.class));
        ordem.verify(auditoriaService).registrar(
                "ana@teste.com", AcaoAuditoria.CONSULTA_AGENDADA, "consultaId=42");
    }

    @Test
    void aceitaOffsetDeSaoPaulo() {
        horariosLivresNaSegunda("09:30");

        Consulta consulta = service.agendar("ana@teste.com", pedido("2026-12-07T09:30:00-03:00"));

        assertEquals(StatusConsulta.AGENDADA, consulta.getStatus());
        assertEquals(LocalDateTime.parse("2026-12-07T09:30:00"), consulta.getDataHoraInicio());
    }

    @Test
    void recusaOffsetDeNovaYork() {
        horariosLivresNaSegunda("09:30");

        assertThrows(FusoHorarioInvalidoException.class,
                () -> service.agendar("ana@teste.com", pedido("2026-12-07T09:30:00-05:00")));
        verify(consultaRepository, never()).save(any());
        verifyNoInteractions(auditoriaService);
    }

    @Test
    void recusaHorarioJaOcupadoPorOutraConsulta() {
        horariosLivresNaSegunda("08:00");
        when(consultaRepository.existeConflitoDoMedico(eq(1L), eq(StatusConsulta.AGENDADA), any(), any()))
                .thenReturn(true);

        assertThrows(ConflitoException.class,
                () -> service.agendar("ana@teste.com", pedido("2026-12-07T09:30:00-03:00")));
        verify(consultaRepository, never()).save(any());
        verifyNoInteractions(auditoriaService);
    }

    @Test
    void recusaHorarioForaDoAtendimento() {
        horariosLivresNaSegunda("08:00");

        assertThrows(RegraDeNegocioException.class,
                () -> service.agendar("ana@teste.com", pedido("2026-12-07T07:00:00-03:00")));
        verify(consultaRepository, never()).save(any());
    }

    @Test
    void recusaHorarioForaDaGrade() {
        horariosLivresNaSegunda("08:00", "08:45", "09:30");

        assertThrows(RegraDeNegocioException.class,
                () -> service.agendar("ana@teste.com", pedido("2026-12-07T09:40:00-03:00")));
    }

    @Test
    void recusaHorarioNoPassado() {
        assertThrows(RegraDeNegocioException.class,
                () -> service.agendar("ana@teste.com", pedido("2026-12-05T09:00:00-03:00")));
        verifyNoInteractions(disponibilidadeService);
        verify(consultaRepository, never()).save(any());
    }

    @Test
    void recusaHorarioExatamenteNoInstanteAtual() {
        // Relógio fixo: 2026-12-05T13:00:00Z = 2026-12-05T10:00:00-03:00 em America/Sao_Paulo
        assertThrows(RegraDeNegocioException.class,
                () -> service.agendar("ana@teste.com", pedido("2026-12-05T10:00:00-03:00")));
        verifyNoInteractions(disponibilidadeService);
        verify(consultaRepository, never()).save(any());
    }

    @Test
    void recusaMedicoInexistente() {
        when(medicoRepository.buscarParaAgendar(99L)).thenReturn(Optional.empty());

        assertThrows(NaoEncontradoException.class,
                () -> service.agendar("ana@teste.com",
                        new ConsultaRequest(99L, "2026-12-07T09:30:00-03:00")));
    }

    @Test
    void recusaPacienteInexistente() {
        when(pacienteRepository.findByUsuarioEmail("fantasma@teste.com")).thenReturn(Optional.empty());

        assertThrows(NaoEncontradoException.class,
                () -> service.agendar("fantasma@teste.com", pedido("2026-12-07T09:30:00-03:00")));
    }

    @Test
    void recusaQuandoOPacienteJaTemConsultaNoMesmoHorario() {
        horariosLivresNaSegunda("09:30");
        when(consultaRepository.existeConflitoDoPaciente(any(), eq(StatusConsulta.AGENDADA), any(), any()))
                .thenReturn(true);

        assertThrows(ConflitoException.class,
                () -> service.agendar("ana@teste.com", pedido("2026-12-07T09:30:00-03:00")));
        verify(consultaRepository, never()).save(any());
    }

    @Test
    void agendaQuandoOPacienteNaoTemConflito() {
        horariosLivresNaSegunda("09:30");
        when(consultaRepository.existeConflitoDoPaciente(any(), eq(StatusConsulta.AGENDADA), any(), any()))
                .thenReturn(false);

        assertNotNull(service.agendar("ana@teste.com", pedido("2026-12-07T09:30:00-03:00")));
    }

    @Test
    void recusaDataHoraSemOffset() {
        horariosLivresNaSegunda("09:30");

        assertThrows(FusoHorarioInvalidoException.class,
                () -> service.agendar("ana@teste.com", pedido("2026-12-07T09:30:00")));
        verify(consultaRepository, never()).save(any());
    }

    @Test
    void recusaDataHoraFormatoInvalido() {
        horariosLivresNaSegunda("09:30");

        assertThrows(FusoHorarioInvalidoException.class,
                () -> service.agendar("ana@teste.com", pedido("data-invalida")));
        verify(consultaRepository, never()).save(any());
    }

    @Test
    void recusaDataHoraImpossivel() {
        horariosLivresNaSegunda("09:30");

        assertThrows(FusoHorarioInvalidoException.class,
                () -> service.agendar("ana@teste.com", pedido("2026-13-45T99:99:00-03:00")));
        verify(consultaRepository, never()).save(any());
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
