package com.nexamed.api.horario;

import com.nexamed.api.medico.Medico;
import jakarta.persistence.*;

import java.time.DayOfWeek;
import java.time.LocalTime;

@Entity
@Table(name = "horarios_atendimento")
public class HorarioAtendimento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "medico_id", nullable = false)
    private Medico medico;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DayOfWeek diaSemana;

    @Column(nullable = false)
    private LocalTime horaInicio;

    @Column(nullable = false)
    private LocalTime horaFim;

    protected HorarioAtendimento() {
        // exigido pelo JPA
    }

    public HorarioAtendimento(Medico medico, DayOfWeek diaSemana,
                              LocalTime horaInicio, LocalTime horaFim) {
        if (!horaInicio.isBefore(horaFim)) {
            throw new IllegalArgumentException("A hora de início deve ser anterior à hora de fim");
        }
        this.medico = medico;
        this.diaSemana = diaSemana;
        this.horaInicio = horaInicio;
        this.horaFim = horaFim;
    }

    public boolean sobrepoe(LocalTime outroInicio, LocalTime outroFim) {
        return horaInicio.isBefore(outroFim) && outroInicio.isBefore(horaFim);
    }

    public Long getId() { return id; }
    public Medico getMedico() { return medico; }
    public DayOfWeek getDiaSemana() { return diaSemana; }
    public LocalTime getHoraInicio() { return horaInicio; }
    public LocalTime getHoraFim() { return horaFim; }
}