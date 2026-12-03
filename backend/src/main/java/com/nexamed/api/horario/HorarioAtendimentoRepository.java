package com.nexamed.api.horario;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.DayOfWeek;
import java.util.List;

public interface HorarioAtendimentoRepository extends JpaRepository<HorarioAtendimento, Long> {
    List<HorarioAtendimento> findByMedicoId(Long medicoId);
    List<HorarioAtendimento> findByMedicoIdAndDiaSemana(Long medicoId, DayOfWeek diaSemana);
}