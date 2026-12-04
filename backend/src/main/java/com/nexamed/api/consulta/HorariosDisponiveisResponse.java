package com.nexamed.api.consulta;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record HorariosDisponiveisResponse(Long medicoId, LocalDate data,
                                          int duracaoMinutos, List<Faixa> horarios) {

    public record Faixa(LocalTime inicio, LocalTime fim) {}
}