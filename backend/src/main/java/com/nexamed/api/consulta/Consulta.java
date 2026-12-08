
package com.nexamed.api.consulta;

import com.nexamed.api.medico.Medico;
import com.nexamed.api.paciente.Paciente;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "consultas")
public class Consulta {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "paciente_id", nullable = false)
    private Paciente paciente;

    @ManyToOne(optional = false)
    @JoinColumn(name = "medico_id", nullable = false)
    private Medico medico;

    @Column(nullable = false)
    private LocalDateTime dataHoraInicio;

    @Column(nullable = false)
    private LocalDateTime dataHoraFim;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatusConsulta status;

    protected Consulta() {
        // exigido pelo JPA
    }

    public Consulta(Paciente paciente, Medico medico,
                    LocalDateTime dataHoraInicio, LocalDateTime dataHoraFim) {
        if (!dataHoraInicio.isBefore(dataHoraFim)) {
            throw new IllegalArgumentException("O início da consulta deve ser anterior ao fim");
        }
        this.paciente = paciente;
        this.medico = medico;
        this.dataHoraInicio = dataHoraInicio;
        this.dataHoraFim = dataHoraFim;
        this.status = StatusConsulta.AGENDADA;
    }

    public void cancelar() {
        this.status = StatusConsulta.CANCELADA;
    }

    public void concluir() {
        this.status = StatusConsulta.CONCLUIDA;
    }

    public Long getId() { return id; }
    public Paciente getPaciente() { return paciente; }
    public Medico getMedico() { return medico; }
    public LocalDateTime getDataHoraInicio() { return dataHoraInicio; }
    public LocalDateTime getDataHoraFim() { return dataHoraFim; }
    public StatusConsulta getStatus() { return status; }
}
