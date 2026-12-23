package com.zygo.payout;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PayoutRepository extends JpaRepository<Payout, UUID> {

    Optional<Payout> findByIdempotencyKey(String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payout p WHERE p.id = :id")
    Optional<Payout> findByIdForUpdate(@Param("id") UUID id);

    @Query("""
        SELECT p FROM Payout p
        WHERE p.status = com.zygo.payout.PayoutStatus.FAILED
          AND p.nextRetryAt IS NOT NULL
          AND p.nextRetryAt <= :now
          AND p.attemptCount < :maxAttempts
        ORDER BY p.nextRetryAt ASC
        """)
    List<Payout> findRetryable(@Param("now") Instant now, @Param("maxAttempts") int maxAttempts);
}