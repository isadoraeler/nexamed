package com.nexamed.api.auditoria;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LogAuditoriaRepository extends JpaRepository<LogAuditoria, Long> {
    List<LogAuditoria> findTop100ByOrderByIdDesc();
    List<LogAuditoria> findTop100ByAcaoOrderByIdDesc(AcaoAuditoria acao);
}