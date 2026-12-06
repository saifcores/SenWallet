package sn.senwallet.reconciliation.infrastructure.adapter.out.persistence;

import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import sn.senwallet.reconciliation.application.port.in.RunReconciliationUseCase.BreakView;
import sn.senwallet.reconciliation.application.port.in.RunReconciliationUseCase.RunView;
import sn.senwallet.reconciliation.application.port.out.ReconciliationStore;
import sn.senwallet.reconciliation.domain.model.Coverage;
import sn.senwallet.reconciliation.domain.model.Outcome;
import sn.senwallet.reconciliation.domain.model.Source;

@Repository
public class JdbcReconciliationStore implements ReconciliationStore {

    private final JdbcClient jdbc;

    public JdbcReconciliationStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public RunView replace(UUID id, Source source, java.time.LocalDate date, Outcome outcome, Coverage coverage) {
        jdbc.sql("DELETE FROM reconciliation_runs WHERE source = :source AND business_date = :date")
                .param("source", source.label())
                .param("date", date)
                .update();
        jdbc.sql("""
                INSERT INTO reconciliation_runs
                    (id, source, business_date, match_count, break_count, created_at)
                VALUES (:id, :source, :date, :matches, :breaks, now())
                """)
                .param("id", id)
                .param("source", source.label())
                .param("date", date)
                .param("matches", outcome.matches().size())
                .param("breaks", outcome.breaks().size())
                .update();
        for (var match : outcome.matches()) {
            jdbc.sql("""
                    INSERT INTO recon_matches (id, run_id, external_id, amount)
                    VALUES (:id, :runId, :externalId, :amount)
                    """)
                    .param("id", UUID.randomUUID())
                    .param("runId", id)
                    .param("externalId", match.externalId())
                    .param("amount", match.amount())
                    .update();
        }
        var breaks = outcome.breaks().stream().map(broken -> {
            jdbc.sql("""
                    INSERT INTO recon_breaks
                        (id, run_id, kind, disposition, rail_id, external_id, amount)
                    VALUES (:id, :runId, :kind, :disposition, :railId, :externalId, :amount)
                    """)
                    .param("id", UUID.randomUUID())
                    .param("runId", id)
                    .param("kind", broken.kind().name().toLowerCase(java.util.Locale.ROOT))
                    .param("disposition", broken.disposition().name().toLowerCase(java.util.Locale.ROOT))
                    .param("railId", broken.railId())
                    .param("externalId", broken.externalId())
                    .param("amount", broken.amount())
                    .update();
            return new BreakView(
                    broken.kind(), broken.disposition(), broken.railId(), broken.externalId(), broken.amount());
        }).toList();
        if (coverage != null) {
            jdbc.sql("""
                    INSERT INTO coverage_reports (run_id, outstanding, sight, other_cover, breach)
                    VALUES (:runId, :outstanding, :sight, :other, :breach)
                    """)
                    .param("runId", id)
                    .param("outstanding", coverage.outstanding())
                    .param("sight", coverage.sight())
                    .param("other", coverage.other())
                    .param("breach", coverage.breach())
                    .update();
        }
        return new RunView(id, source, date, outcome.matches().size(), breaks.size(), coverage, breaks);
    }
}
