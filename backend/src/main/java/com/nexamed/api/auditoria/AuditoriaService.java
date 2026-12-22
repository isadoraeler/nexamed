package com.nexamed.api.auditoria;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class AuditoriaService {

    private static final int LIMITE_USUARIO = 255;
    private static final int LIMITE_DETALHE = 255;

    private final LogAuditoriaRepository repositorio;
    private final Clock clock;
    private final int maxRegistros;

    public AuditoriaService(LogAuditoriaRepository repositorio,
                            Clock clock,
                            @Value("${auditoria.max-registros:10000}") int maxRegistros) {
        if (maxRegistros < 1) {
            throw new IllegalArgumentException("O limite de registros de auditoria deve ser maior que zero");
        }
        this.repositorio = repositorio;
        this.clock = clock;
        this.maxRegistros = maxRegistros;
    }

    @Transactional
    public void registrar(String usuario, AcaoAuditoria acao, String detalhe) {
        String usuarioSeguro = truncar(usuario, LIMITE_USUARIO);
        String detalheSeguro = truncar(detalhe, LIMITE_DETALHE);
        repositorio.save(new LogAuditoria(usuarioSeguro, acao, detalheSeguro, LocalDateTime.now(clock)));
        aplicarLimiteDeRegistros();
    }

    private void aplicarLimiteDeRegistros() {
        long total = repositorio.count();
        if (total <= maxRegistros) {
            return;
        }
        int excedente = (int) Math.min(total - maxRegistros, Integer.MAX_VALUE);
        List<Long> maisAntigos = repositorio.buscarIdsMaisAntigos(PageRequest.of(0, excedente));
        if (!maisAntigos.isEmpty()) {
            repositorio.deletarPorIds(maisAntigos);
        }
    }

    private String truncar(String valor, int limite) {
        return valor != null && valor.length() > limite
                ? valor.substring(0, limite)
                : valor;
    }

    @Transactional(readOnly = true)
    public List<LogAuditoria> listar(AcaoAuditoria acao) {
        return acao == null
                ? repositorio.findTop100ByOrderByIdDesc()
                : repositorio.findTop100ByAcaoOrderByIdDesc(acao);
    }
}