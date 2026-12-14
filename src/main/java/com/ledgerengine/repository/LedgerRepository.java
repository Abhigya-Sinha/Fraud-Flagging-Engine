package com.ledgerengine.repository;

import com.ledgerengine.model.Account;
import com.ledgerengine.model.FraudAlert;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class LedgerRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public LedgerRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Long createAccount(String accountNumber, String ownerName, String currency, BigDecimal initialBalance) {
        String sql = """
                INSERT INTO accounts (account_number, owner_name, currency, balance, status)
                VALUES (:accountNumber, :ownerName, :currency, :balance, 'ACTIVE')
                RETURNING id
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("accountNumber", accountNumber)
                .addValue("ownerName", ownerName)
                .addValue("currency", currency.toUpperCase())
                .addValue("balance", initialBalance);
        return jdbc.queryForObject(sql, params, Long.class);
    }

    public Optional<Account> findAccountByNumber(String accountNumber) {
        String sql = "SELECT * FROM accounts WHERE account_number = :accountNumber";
        List<Account> rows = jdbc.query(sql, Map.of("accountNumber", accountNumber), (rs, i) -> mapAccount(rs));
        return rows.stream().findFirst();
    }

    public Optional<Account> findAccountForUpdate(String accountNumber) {
        String sql = "SELECT * FROM accounts WHERE account_number = :accountNumber FOR UPDATE";
        List<Account> rows = jdbc.query(sql, Map.of("accountNumber", accountNumber), (rs, i) -> mapAccount(rs));
        return rows.stream().findFirst();
    }

    public List<Account> findAllAccounts() {
        return jdbc.query("SELECT * FROM accounts ORDER BY id ASC", (rs, i) -> mapAccount(rs));
    }

    public void updateAccountBalance(Long accountId, BigDecimal newBalance) {
        String sql = "UPDATE accounts SET balance = :balance WHERE id = :id";
        jdbc.update(sql, Map.of("balance", newBalance, "id", accountId));
    }

    public Long insertJournalTransaction(String referenceId, String description, BigDecimal amount, boolean flagged) {
        String sql = """
                INSERT INTO journal_transactions (reference_id, description, amount, flagged)
                VALUES (:referenceId, :description, :amount, :flagged)
                """;
        KeyHolder keyHolder = new GeneratedKeyHolder();
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("referenceId", referenceId)
                .addValue("description", description)
                .addValue("amount", amount)
                .addValue("flagged", flagged);
        jdbc.update(sql, params, keyHolder, new String[]{"id"});
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("Failed to retrieve generated transaction ID");
        }
        return key.longValue();
    }

    public void markTransactionFlagged(Long transactionId, boolean flagged) {
        jdbc.update("UPDATE journal_transactions SET flagged = :flagged WHERE id = :id",
                Map.of("flagged", flagged, "id", transactionId));
    }

    public void insertJournalEntry(Long transactionId, Long accountId, String entryType, BigDecimal amount) {
        String sql = """
                INSERT INTO journal_entries (transaction_id, account_id, entry_type, amount)
                VALUES (:transactionId, :accountId, :entryType, :amount)
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("transactionId", transactionId)
                .addValue("accountId", accountId)
                .addValue("entryType", entryType)
                .addValue("amount", amount);
        jdbc.update(sql, params);
    }

    public int countRecentDebits(Long accountId, LocalDateTime since) {
        String sql = """
                SELECT COUNT(*) FROM journal_entries
                WHERE account_id = :accountId AND entry_type = 'DEBIT' AND created_at >= :since
                """;
        Integer count = jdbc.queryForObject(sql, Map.of("accountId", accountId, "since", since), Integer.class);
        return count == null ? 0 : count;
    }

    public void insertFraudAlert(Long transactionId, Long accountId, String ruleTriggered, String severity, String details) {
        String sql = """
                INSERT INTO fraud_alerts (transaction_id, account_id, rule_triggered, severity, details)
                VALUES (:transactionId, :accountId, :ruleTriggered, :severity, :details)
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("transactionId", transactionId)
                .addValue("accountId", accountId)
                .addValue("ruleTriggered", ruleTriggered)
                .addValue("severity", severity)
                .addValue("details", details);
        jdbc.update(sql, params);
    }

    public List<FraudAlert> findRecentAlerts() {
        String sql = "SELECT * FROM fraud_alerts ORDER BY created_at DESC, id DESC LIMIT 100";
        return jdbc.query(sql, (rs, i) -> new FraudAlert(
                rs.getLong("id"),
                rs.getLong("transaction_id"),
                rs.getLong("account_id"),
                rs.getString("rule_triggered"),
                rs.getString("severity"),
                rs.getString("details"),
                toLocalDateTime(rs.getTimestamp("created_at"))
        ));
    }

    private Account mapAccount(ResultSet rs) throws SQLException {
        return new Account(
                rs.getLong("id"),
                rs.getString("account_number"),
                rs.getString("owner_name"),
                rs.getString("currency"),
                rs.getBigDecimal("balance"),
                rs.getString("status"),
                toLocalDateTime(rs.getTimestamp("created_at"))
        );
    }

    private LocalDateTime toLocalDateTime(Timestamp ts) {
        return ts == null ? null : ts.toLocalDateTime();
    }
}
