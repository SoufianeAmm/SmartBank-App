package com.smartbank.transfer.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransferRepository extends JpaRepository<Transfer, String> {

    Optional<Transfer> findByInitiatorIdAndIdempotencyKey(String initiatorId, String idempotencyKey);

    Page<Transfer> findByInitiatorId(String initiatorId, Pageable pageable);

    Page<Transfer> findByStatus(TransferStatus status, Pageable pageable);

    /**
     * Total déjà engagé aujourd'hui depuis un compte (plafond journalier).
     * On compte tout ce qui n'a pas échoué : un virement en cours bloque aussi le plafond.
     */
    @Query("""
            select coalesce(sum(t.amount), 0) from Transfer t
            where t.sourceIban = :sourceIban
              and t.createdAt >= :since
              and t.status not in :excluded
            """)
    BigDecimal sumAmountSince(@Param("sourceIban") String sourceIban, @Param("since") Instant since,
            @Param("excluded") Collection<TransferStatus> excluded);
}
