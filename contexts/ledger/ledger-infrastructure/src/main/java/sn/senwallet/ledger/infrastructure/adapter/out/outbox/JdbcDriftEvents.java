package sn.senwallet.ledger.infrastructure.adapter.out.outbox;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import sn.senwallet.events.EventEnvelope;
import sn.senwallet.events.LedgerEventTypes;
import sn.senwallet.ledger.application.port.out.BalanceDriftPort.Drift;
import sn.senwallet.ledger.application.port.out.DriftEventPort;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;

@Repository
public class JdbcDriftEvents implements DriftEventPort {

    private static final JsonMapper JSON = JsonMapper.builder()
            .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
            .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    private final JdbcClient jdbc;

    public JdbcDriftEvents(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void detected(Drift drift, Instant occurredAt) {
        var eventId = UUID.randomUUID();
        var payload = new DriftPayload(
                drift.accountId().value(),
                drift.stored().postedDebits().toMinorUnits(),
                drift.stored().postedCredits().toMinorUnits(),
                drift.stored().pendingDebits().toMinorUnits(),
                drift.stored().pendingCredits().toMinorUnits(),
                drift.recomputed().postedDebits().toMinorUnits(),
                drift.recomputed().postedCredits().toMinorUnits(),
                drift.recomputed().pendingDebits().toMinorUnits(),
                drift.recomputed().pendingCredits().toMinorUnits());
        var envelope = new EventEnvelope<>(
                eventId,
                LedgerEventTypes.BALANCE_DRIFT_DETECTED,
                occurredAt,
                null,
                drift.accountId().value(),
                EventEnvelope.VERSION,
                payload);
        jdbc.sql("""
                INSERT INTO outbox (event_id, aggregate_type, aggregate_id, event_type, payload, created_at)
                VALUES (:eventId, :aggregateType, :aggregateId, :eventType, CAST(:payload AS jsonb), :createdAt)
                """)
                .param("eventId", eventId)
                .param("aggregateType", "ledger_account")
                .param("aggregateId", drift.accountId().value())
                .param("eventType", LedgerEventTypes.BALANCE_DRIFT_DETECTED)
                .param("payload", JSON.writeValueAsString(envelope))
                .param("createdAt", occurredAt.atOffset(ZoneOffset.UTC))
                .update();
    }

    record DriftPayload(
            UUID accountId,
            long storedPostedDr,
            long storedPostedCr,
            long storedPendingDr,
            long storedPendingCr,
            long recomputedPostedDr,
            long recomputedPostedCr,
            long recomputedPendingDr,
            long recomputedPendingCr) {
    }
}
