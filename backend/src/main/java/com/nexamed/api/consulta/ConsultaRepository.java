
package com.nexamed.api.consulta;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ConsultaRepository extends JpaRepository<Consulta, Long> {

    @Query("""
            select c from Consulta c
            where c.medico.id = :medicoId
              and c.status = :status
              and c.dataHoraInicio >= :inicio
              and c.dataHoraInicio < :fim
            """)
    List<Consulta> buscarAgendadasDoDia(@Param("medicoId") Long medicoId,
                                        @Param("status") StatusConsulta status,
                                        @Param("inicio") LocalDateTime inicio,
                                        @Param("fim") LocalDateTime fim);

    @Query("""
            select count(c) > 0 from Consulta c
            where c.medico.id = :medicoId
              and c.status = :status
              and c.dataHoraInicio < :fim
              and c.dataHoraFim > :inicio
            """)
    boolean existeConflitoDoMedico(@Param("medicoId") Long medicoId,
                                   @Param("status") StatusConsulta status,
                                   @Param("inicio") LocalDateTime inicio,
                                   @Param("fim") LocalDateTime fim);

    @Query("""
            select count(c) > 0 from Consulta c
            where c.paciente.id = :pacienteId
              and c.status = :status
              and c.dataHoraInicio < :fim
              and c.dataHoraFim > :inicio
            """)
    boolean existeConflitoDoPaciente(@Param("pacienteId") Long pacienteId,
                                     @Param("status") StatusConsulta status,
                                     @Param("inicio") LocalDateTime inicio,
                                     @Param("fim") LocalDateTime fim);

    List<Consulta> findByPacienteUsuarioEmailOrderByDataHoraInicioAsc(String email);

    List<Consulta> findByMedicoUsuarioEmailOrderByDataHoraInicioAsc(String email);

    // Transições de estado (cancelar/concluir) bloqueiam a linha da consulta
    // para impedir que duas requisições simultâneas leiam o mesmo status AGENDADA.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Consulta> findByIdAndPacienteUsuarioEmail(Long id, String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Consulta> findByIdAndMedicoUsuarioEmail(Long id, String email);
}
