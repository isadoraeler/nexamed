package com.nexamed.api.medico;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface MedicoRepository extends JpaRepository<Medico, Long> {
    List<Medico> findByEspecialidadeId(Long especialidadeId);
    List<Medico> findByEspecialidadeIdOrderByUsuarioNomeAsc(Long especialidadeId);
    boolean existsByCrm(String crm);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Medico m where m.id = :id")
    Optional<Medico> buscarParaAgendar(@Param("id") Long id);
}