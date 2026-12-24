package com.zygo.wallet;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class WalletJournalQueryService implements WalletJournalQueryPort {

    private final JdbcTemplate jdbcTemplate;

    public WalletJournalQueryService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Optional<JournalSummary> findJournalSummary(UUID journalId) {
        // Confirm table/column names against your Flyway migrations if different.
        String sql = """
                SELECT account_id,
                       COALESCE(SUM(amount_paise), 0) AS net_amount_paise,
                       COUNT(*) AS entry_count
                FROM wallet_ledger_entries
                WHERE journal_id = ?
                GROUP BY account_id
                """;

        List<JournalSummary> rows = jdbcTemplate.query(
                sql,
                (rs, rowNum) -> new JournalSummary(
                        journalId,
                        rs.getObject("account_id", UUID.class),
                        rs.getLong("net_amount_paise"),
                        rs.getInt("entry_count")
                ),
                journalId
        );

        return rows.stream().findFirst();
    }
}