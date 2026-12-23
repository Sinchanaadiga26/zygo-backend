package com.zygo.wallet.repository;

import com.zygo.wallet.domain.WalletAccount;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface WalletAccountRepository extends JpaRepository<WalletAccount, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM WalletAccount a WHERE a.userId = :userId")
    Optional<WalletAccount> findByIdForUpdate(@Param("userId") UUID userId);

    @Modifying
    @Query(value = """
        INSERT INTO wallet_accounts (user_id, available_paise, held_paise, updated_at)
        VALUES (:userId, 0, 0, :updatedAt)
        ON CONFLICT (user_id) DO NOTHING
        """, nativeQuery = true)
    int insertIfAbsent(@Param("userId") UUID userId, @Param("updatedAt") Instant updatedAt);
}