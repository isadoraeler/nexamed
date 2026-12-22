package com.nexamed.api.auditoria;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface LogAuditoriaRepository extends JpaRepository<LogAuditoria, Long> {
    List<LogAuditoria> findTop100ByOrderByIdDesc();
    List<LogAuditoria> findTop100ByAcaoOrderByIdDesc(AcaoAuditoria acao);

    @Query("select l.id from LogAuditoria l order by l.id asc")
    List<Long> buscarIdsMaisAntigos(Pageable pagina);

    @Modifying
    @Query("delete from LogAuditoria l where l.id in :ids")
    void deletarPorIds(@Param("ids") List<Long> ids);
}