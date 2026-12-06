package sn.senwallet.ledger.infrastructure.adapter.out.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import sn.senwallet.ledger.application.port.in.CategoryUseCase.PostedEntry;
import sn.senwallet.ledger.application.port.out.CategoryStore;
import sn.senwallet.ledger.domain.model.account.CategoryCode;
import sn.senwallet.shared.id.LedgerId;

@Repository
public class JdbcCategoryStore implements CategoryStore {

    private final JdbcClient jdbc;

    public JdbcCategoryStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public UUID ensure(LedgerId ledgerId, CategoryCode code) {
        var id = UUID.randomUUID();
        var inserted = jdbc.sql("""
                INSERT INTO account_categories (id, ledger_id, code)
                VALUES (:id, :ledgerId, :code)
                ON CONFLICT (ledger_id, code) DO NOTHING
                RETURNING id
                """)
                .param("id", id)
                .param("ledgerId", ledgerId.value())
                .param("code", code.name())
                .query((rs, row) -> rs.getObject("id", UUID.class))
                .optional();
        return inserted.orElseGet(() -> find(ledgerId, code).orElseThrow());
    }

    @Override
    public Optional<UUID> find(LedgerId ledgerId, CategoryCode code) {
        return jdbc.sql("""
                SELECT id FROM account_categories
                WHERE ledger_id = :ledgerId AND code = :code
                """)
                .param("ledgerId", ledgerId.value())
                .param("code", code.name())
                .query((rs, row) -> rs.getObject("id", UUID.class))
                .optional();
    }

    @Override
    public void addMember(UUID categoryId, UUID accountId) {
        jdbc.sql("""
                INSERT INTO category_members (category_id, account_id)
                VALUES (:categoryId, :accountId)
                ON CONFLICT DO NOTHING
                """)
                .param("categoryId", categoryId)
                .param("accountId", accountId)
                .update();
    }

    @Override
    public long posted(UUID categoryId) {
        return jdbc.sql("""
                SELECT coalesce(sum(
                    CASE a.normal_balance
                        WHEN 'credit' THEN b.posted_cr - b.posted_dr
                        ELSE b.posted_dr - b.posted_cr
                    END
                ), 0) AS posted
                FROM category_members m
                JOIN ledger_accounts a ON a.id = m.account_id
                JOIN account_balances b ON b.account_id = a.id
                WHERE m.category_id = :categoryId
                """)
                .param("categoryId", categoryId)
                .query((rs, row) -> rs.getLong("posted"))
                .single();
    }

    @Override
    public Optional<UUID> findAccountByReconSource(String reconSource) {
        return jdbc.sql("""
                SELECT id FROM ledger_accounts
                WHERE metadata ->> 'recon_source' = :source
                ORDER BY id
                LIMIT 1
                """)
                .param("source", reconSource)
                .query((rs, row) -> rs.getObject("id", UUID.class))
                .optional();
    }

    @Override
    public List<PostedEntry> postedEntries(UUID accountId, Instant fromInclusive, Instant toExclusive) {
        return jdbc.sql("""
                SELECT t.external_id, e.direction, e.amount, t.effective_at,
                       t.metadata ->> 'phone' AS phone
                FROM ledger_entries e
                JOIN ledger_transactions t ON t.id = e.transaction_id
                WHERE e.account_id = :accountId
                  AND t.status = 'posted'
                  AND t.effective_at >= :fromInclusive
                  AND t.effective_at < :toExclusive
                ORDER BY t.effective_at, t.external_id
                """)
                .param("accountId", accountId)
                .param("fromInclusive", OffsetDateTime.ofInstant(fromInclusive, ZoneOffset.UTC))
                .param("toExclusive", OffsetDateTime.ofInstant(toExclusive, ZoneOffset.UTC))
                .query((rs, row) -> new PostedEntry(
                        rs.getString("external_id"),
                        rs.getString("direction"),
                        rs.getLong("amount"),
                        rs.getObject("effective_at", OffsetDateTime.class).toInstant(),
                        rs.getString("phone")))
                .list();
    }
}
