package com.nexamed.api.auditoria;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class AuditoriaService {

    private static final int LIMITE_DETALHE = 255;

    private final LogAuditoriaRepository repositorio;
    private final Clock clock;

    public AuditoriaService(LogAuditoriaRepository repositorio, Clock clock) {
        this.repositorio = repositorio;
        this.clock = clock;
    }

    @Transactional
    public void registrar(String usuario, AcaoAuditoria acao, String detalhe) {
        String detalheSeguro = detalhe != null && detalhe.length() > LIMITE_DETALHE
                ? detalhe.substring(0, LIMITE_DETALHE)
                : detalhe;
        repositorio.save(new LogAuditoria(usuario, acao, detalheSeguro, LocalDateTime.now(clock)));
    }

    @Transactional(readOnly = true)
    public List<LogAuditoria> listar(AcaoAuditoria acao) {
        return acao == null
                ? repositorio.findTop100ByOrderByIdDesc()
                : repositorio.findTop100ByAcaoOrderByIdDesc(acao);
    }
}