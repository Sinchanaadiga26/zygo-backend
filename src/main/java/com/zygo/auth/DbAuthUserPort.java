package com.zygo.auth;

import java.sql.ResultSet;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
@Profile("!dev & !test")
public class DbAuthUserPort implements AuthUserPort {

    private final JdbcClient jdbc;

    public DbAuthUserPort(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public UUID findOrCreateUserIdByTarget(String normalizedTarget) {
        UUID existing = jdbc.sql("""
                SELECT id FROM users WHERE contact_target = :target
                """)
            .param("target", normalizedTarget)
            .query(UUID.class)
            .optional()
            .orElse(null);

        if (existing != null) {
            return existing;
        }

        UUID newId = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO users (id, contact_target, token_version)
                VALUES (:id, :target, 0)
                ON CONFLICT (contact_target) DO NOTHING
                """)
            .param("id", newId)
            .param("target", normalizedTarget)
            .update();

        return jdbc.sql("""
                SELECT id FROM users WHERE contact_target = :target
                """)
            .param("target", normalizedTarget)
            .query((ResultSet rs, int rowNum) -> UUID.fromString(rs.getString("id")))
            .single();
    }

    @Override
    public int currentTokenVersion(UUID userId) {
        return jdbc.sql("""
                SELECT token_version FROM users WHERE id = :id
                """)
            .param("id", userId)
            .query(Integer.class)
            .optional()
            .orElse(0);
    }

    @Override
    public void incrementTokenVersion(UUID userId) {
        jdbc.sql("""
                UPDATE users
                SET token_version = token_version + 1
                WHERE id = :id
                """)
            .param("id", userId)
            .update();
    }
}