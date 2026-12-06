package sn.senwallet.reconciliation.infrastructure.adapter.out.outbox;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import sn.senwallet.events.EventEnvelope;
import sn.senwallet.events.ReconciliationEventTypes;
import sn.senwallet.reconciliation.application.port.out.ReconEventPort;
import sn.senwallet.reconciliation.domain.model.Coverage;
import sn.senwallet.reconciliation.domain.model.Lines.Broken;
import sn.senwallet.reconciliation.domain.model.Source;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;

@Repository
public class JdbcReconEvents implements ReconEventPort {

    private static final JsonMapper JSON = JsonMapper.builder()
            .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
            .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    private final JdbcClient jdbc;

    public JdbcReconEvents(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void breaks(UUID runId, Source source, LocalDate date, List<Broken> breaks, Instant at) {
        append(runId, ReconciliationEventTypes.BREAK_DETECTED, at,
                new BreakPayload(source.label(), date.toString(), breaks.size()));
    }

    @Override
    public void floatLow(Source source, long available, Instant at) {
        append(UUID.randomUUID(), ReconciliationEventTypes.FLOAT_LOW, at,
                new FloatPayload(source.label(), available));
    }

    @Override
    public void coverage(UUID runId, LocalDate date, Coverage coverage, Instant at) {
        var type = coverage.breach()
                ? ReconciliationEventTypes.COVERAGE_BREACH
                : ReconciliationEventTypes.COVERAGE_RESTORED;
        append(runId, type, at, new CoveragePayload(
                date.toString(), coverage.outstanding(), coverage.sight(), coverage.other(), coverage.breach()));
    }

    private void append(UUID aggregateId, String eventType, Instant at, Object payload) {
        var eventId = UUID.randomUUID();
        var envelope = new EventEnvelope<>(eventId, eventType, at, null, aggregateId, EventEnvelope.VERSION, payload);
        jdbc.sql("""
                INSERT INTO outbox (event_id, aggregate_type, aggregate_id, event_type, payload, created_at)
                VALUES (:eventId, 'reconciliation', :aggregateId, :eventType, CAST(:payload AS jsonb), :createdAt)
                """)
                .param("eventId", eventId)
                .param("aggregateId", aggregateId)
                .param("eventType", eventType)
                .param("payload", JSON.writeValueAsString(envelope))
                .param("createdAt", at.atOffset(ZoneOffset.UTC))
                .update();
    }

    record BreakPayload(String source, String businessDate, int breakCount) {
    }

    record FloatPayload(String source, long available) {
    }

    record CoveragePayload(String businessDate, long outstanding, long sight, long other, boolean breach) {
    }
}
