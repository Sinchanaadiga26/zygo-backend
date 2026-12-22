package com.zygo.auth.repository;

import com.zygo.auth.domain.RefreshTokenEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository extends JpaRepository<RefreshTokenEntity, UUID> {
    /*
     * Spring Data derives a SELECT ... WHERE token_hash = ? query.
     * AuthService first hashes the raw refresh token supplied by the client,
     * then calls this method with that hash.
     */
    Optional<RefreshTokenEntity> findByTokenHash(String tokenHash);
}
