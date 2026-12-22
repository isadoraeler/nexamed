package com.nexamed.api.auditoria;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "logs_auditoria")
public class LogAuditoria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 255)
    private String usuario;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AcaoAuditoria acao;

    @Column(length = 255)
    private String detalhe;

    @Column(nullable = false, updatable = false)
    private LocalDateTime dataHora;

    protected LogAuditoria() {
        // exigido pelo JPA
    }

    public LogAuditoria(String usuario, AcaoAuditoria acao, String detalhe, LocalDateTime dataHora) {
        this.usuario = usuario;
        this.acao = acao;
        this.detalhe = detalhe;
        this.dataHora = dataHora;
    }

    public Long getId() { return id; }
    public String getUsuario() { return usuario; }
    public AcaoAuditoria getAcao() { return acao; }
    public String getDetalhe() { return detalhe; }
    public LocalDateTime getDataHora() { return dataHora; }
}