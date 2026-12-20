package com.nexamed.api.consulta;

import com.nexamed.api.erro.NaoEncontradoException;
import com.nexamed.api.erro.RegraDeNegocioException;
import com.nexamed.api.especialidade.Especialidade;
import com.nexamed.api.horario.HorarioAtendimento;
import com.nexamed.api.horario.HorarioAtendimentoRepository;
import com.nexamed.api.medico.Medico;
import com.nexamed.api.medico.MedicoRepository;
import com.nexamed.api.paciente.Paciente;
import com.nexamed.api.usuario.Perfil;
import com.nexamed.api.usuario.Usuario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DisponibilidadeServiceTest {

    private static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");
    // Sexta-feira, 04/12/2026, às 10:00 em Brasília
    private static final Clock RELOGIO = Clock.fixed(Instant.parse("2026-12-04T13:00:00Z"), ZONA);

    private static final LocalDate SEGUNDA = LocalDate.of(2026, 12, 7);
    private static final LocalDate SEXTA_HOJE = LocalDate.of(2026, 12, 4);

    private MedicoRepository medicoRepository;
    private HorarioAtendimentoRepository horarioRepository;
    private ConsultaRepository consultaRepository;
    private DisponibilidadeService service;
    private Medico medico;
    private Paciente paciente;

    @BeforeEach
    void preparar() {
        medicoRepository = mock(MedicoRepository.class);
        horarioRepository = mock(HorarioAtendimentoRepository.class);
        consultaRepository = mock(ConsultaRepository.class);
        service = new DisponibilidadeService(medicoRepository, horarioRepository, consultaRepository, RELOGIO);

        medico = new Medico(
                new Usuario("Dr. Carlos Teste", "carlos@teste.com", "hash", Perfil.MEDICO),
                "123456/ES",
                new Especialidade("Cardiologia", 45));
        paciente = new Paciente(
                new Usuario("Ana Teste", "ana@teste.com", "hash", Perfil.PACIENTE),
                "98765432100", "27999990000", LocalDate.of(1998, 3, 10), true,
                "1.0", calcularHash("teste"), RELOGIO.instant());

        when(medicoRepository.findById(1L)).thenReturn(Optional.of(medico));
    }

    private void atende(DayOfWeek dia, String... faixas) {
        List<HorarioAtendimento> lista = new ArrayList<>();
        for (String faixa : faixas) {
            String[] partes = faixa.split("-");
            lista.add(new HorarioAtendimento(medico, dia,
                    LocalTime.parse(partes[0]), LocalTime.parse(partes[1])));
        }
        when(horarioRepository.findByMedicoIdAndDiaSemana(1L, dia)).thenReturn(lista);
    }

    private void comConsultas(LocalDate data, String... faixas) {
        List<Consulta> consultas = new ArrayList<>();
        for (String faixa : faixas) {
            String[] partes = faixa.split("-");
            consultas.add(new Consulta(paciente, medico,
                    data.atTime(LocalTime.parse(partes[0])), data.atTime(LocalTime.parse(partes[1]))));
        }
        when(consultaRepository.buscarAgendadasDoDia(eq(1L), eq(StatusConsulta.AGENDADA), any(), any()))
                .thenReturn(consultas);
    }

    @Test
    void geraHorariosSeguidosComADuracaoDaEspecialidade() {
        atende(DayOfWeek.MONDAY, "08:00-12:00");

        HorariosDisponiveisResponse resposta = service.calcular(1L, SEGUNDA);

        assertEquals(45, resposta.duracaoMinutos());
        assertEquals(5, resposta.horarios().size());
        assertEquals(LocalTime.of(8, 0), resposta.horarios().get(0).inicio());
        assertEquals(LocalTime.of(8, 45), resposta.horarios().get(0).fim());
        assertEquals(LocalTime.of(11, 0), resposta.horarios().get(4).inicio());
        assertEquals(LocalTime.of(11, 45), resposta.horarios().get(4).fim());
    }

    @Test
    void juntaAsFaixasDeAtendimentoDoMesmoDia() {
        atende(DayOfWeek.MONDAY, "14:00-18:00", "08:00-12:00");

        HorariosDisponiveisResponse resposta = service.calcular(1L, SEGUNDA);

        assertEquals(10, resposta.horarios().size());
        assertEquals(LocalTime.of(8, 0), resposta.horarios().get(0).inicio());
        assertEquals(LocalTime.of(17, 0), resposta.horarios().get(9).inicio());
    }

    @Test
    void naoGeraHorarioQueNaoCabeNoPeriodo() {
        atende(DayOfWeek.MONDAY, "08:00-08:30");

        assertTrue(service.calcular(1L, SEGUNDA).horarios().isEmpty());
    }

    @Test
    void disponibilizaUnicoHorarioQuandoPeriodoCabeExatamenteUmaConsulta() {
        atende(DayOfWeek.MONDAY, "08:00-08:45");

        HorariosDisponiveisResponse resposta = service.calcular(1L, SEGUNDA);

        assertEquals(1, resposta.horarios().size());
        assertEquals(LocalTime.of(8, 0), resposta.horarios().get(0).inicio());
        assertEquals(LocalTime.of(8, 45), resposta.horarios().get(0).fim());
    }

    @Test
    void removeHorarioJaOcupadoPorConsultaAgendada() {
        atende(DayOfWeek.MONDAY, "08:00-12:00");
        comConsultas(SEGUNDA, "09:30-10:15");

        HorariosDisponiveisResponse resposta = service.calcular(1L, SEGUNDA);

        assertEquals(4, resposta.horarios().size());
        assertTrue(resposta.horarios().stream()
                .noneMatch(h -> h.inicio().equals(LocalTime.of(9, 30))));
    }

    @Test
    void removeTodosOsHorariosQueSobreponhamUmaConsulta() {
        atende(DayOfWeek.MONDAY, "08:00-12:00");
        comConsultas(SEGUNDA, "08:30-09:00");

        HorariosDisponiveisResponse resposta = service.calcular(1L, SEGUNDA);

        assertEquals(3, resposta.horarios().size());
        assertEquals(LocalTime.of(9, 30), resposta.horarios().get(0).inicio());
    }

    @Test
    void naoConsideraSobreposicaoQuandoConsultaApenasEncostaNoHorario() {
        atende(DayOfWeek.MONDAY, "08:00-12:00");
        comConsultas(SEGUNDA, "08:45-09:30");

        HorariosDisponiveisResponse resposta = service.calcular(1L, SEGUNDA);

        assertEquals(4, resposta.horarios().size());
        assertEquals(List.of(
                        new HorariosDisponiveisResponse.Faixa(LocalTime.of(8, 0), LocalTime.of(8, 45)),
                        new HorariosDisponiveisResponse.Faixa(LocalTime.of(9, 30), LocalTime.of(10, 15)),
                        new HorariosDisponiveisResponse.Faixa(LocalTime.of(10, 15), LocalTime.of(11, 0)),
                        new HorariosDisponiveisResponse.Faixa(LocalTime.of(11, 0), LocalTime.of(11, 45))),
                resposta.horarios());
    }

    @Test
    void diaSemAtendimentoNaoTemHorarios() {
        assertTrue(service.calcular(1L, LocalDate.of(2026, 12, 8)).horarios().isEmpty());
    }

    @Test
    void noDiaDeHojeOcultaHorariosQueJaComecaram() {
        atende(DayOfWeek.FRIDAY, "08:00-12:00");

        HorariosDisponiveisResponse resposta = service.calcular(1L, SEXTA_HOJE);

        assertEquals(2, resposta.horarios().size());
        assertEquals(LocalTime.of(10, 15), resposta.horarios().get(0).inicio());
        assertEquals(LocalTime.of(11, 0), resposta.horarios().get(1).inicio());
    }

    @Test
    void naoDisponibilizaHorarioQueComecaExatamenteAgora() {
        // Relógio fixo: 10:00 em America/Sao_Paulo; slot 10:00-10:45 começa exatamente agora.
        atende(DayOfWeek.FRIDAY, "10:00-12:00");

        HorariosDisponiveisResponse resposta = service.calcular(1L, SEXTA_HOJE);

        assertEquals(1, resposta.horarios().size());
        assertEquals(LocalTime.of(10, 45), resposta.horarios().get(0).inicio());
        assertEquals(LocalTime.of(11, 30), resposta.horarios().get(0).fim());
    }

    @Test
    void recusaDataNoPassado() {
        assertThrows(RegraDeNegocioException.class,
                () -> service.calcular(1L, LocalDate.of(2026, 12, 3)));
    }

    @Test
    void recusaMedicoInexistente() {
        assertThrows(NaoEncontradoException.class,
                () -> service.calcular(99L, SEGUNDA));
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