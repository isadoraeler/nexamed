package com.nexamed.api.auditoria;

import java.time.LocalDateTime;

public record LogAuditoriaResponse(Long id, String usuario, AcaoAuditoria acao,
                                   String detalhe, LocalDateTime dataHora) {

    public static LogAuditoriaResponse de(LogAuditoria log) {
        return new LogAuditoriaResponse(
                log.getId(), log.getUsuario(), log.getAcao(), log.getDetalhe(), log.getDataHora());
    }
}