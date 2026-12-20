package com.nexamed.api.paciente;

import com.nexamed.api.usuario.Usuario;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "pacientes")
public class Paciente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(optional = false)
    @JoinColumn(name = "usuario_id", nullable = false, unique = true)
    private Usuario usuario;

    @Column(nullable = false, unique = true, length = 11)
    private String cpf;

    @Column(nullable = false)
    private String telefone;

    @Column(nullable = false)
    private LocalDate dataNascimento;

    @Column(nullable = false)
    private boolean consentimentoLgpd;

    @Column(updatable = false)
    private String termoVersao;

    @Column(updatable = false)
    private String termoHash;

    @Column(nullable = false, updatable = false)
    private Instant consentimentoEm;

    protected Paciente() {
        // exigido pelo JPA
    }

    public Paciente(Usuario usuario, String cpf, String telefone,
                    LocalDate dataNascimento, boolean consentimentoLgpd,
                    String termoVersao, String termoHash,
                    Instant consentimentoEm) {
        if (!consentimentoLgpd) {
            throw new IllegalArgumentException("O aceite do termo LGPD é obrigatório");
        }
        if (termoVersao == null || termoVersao.isBlank()) {
            throw new IllegalArgumentException("A versão do termo é obrigatória");
        }
        if (termoHash == null || termoHash.isBlank()) {
            throw new IllegalArgumentException("O hash do termo é obrigatório");
        }
        if (consentimentoEm == null) {
            throw new IllegalArgumentException("O instante do consentimento é obrigatório");
        }
        this.usuario = usuario;
        this.cpf = cpf;
        this.telefone = telefone;
        this.dataNascimento = dataNascimento;
        this.consentimentoLgpd = true;
        this.termoVersao = termoVersao;
        this.termoHash = termoHash;
        this.consentimentoEm = consentimentoEm;
    }

    public Long getId() { return id; }
    public Usuario getUsuario() { return usuario; }
    public String getCpf() { return cpf; }
    public String getTelefone() { return telefone; }
    public LocalDate getDataNascimento() { return dataNascimento; }
    public boolean isConsentimentoLgpd() { return consentimentoLgpd; }
    public String getTermoVersao() { return termoVersao; }
    public String getTermoHash() { return termoHash; }
    public Instant getConsentimentoEm() { return consentimentoEm; }
}
