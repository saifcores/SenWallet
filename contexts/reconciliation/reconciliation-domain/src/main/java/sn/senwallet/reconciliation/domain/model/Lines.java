package sn.senwallet.reconciliation.domain.model;

import java.time.Instant;

public final class Lines {

    private Lines() {
    }

    public record ExternalLine(String railId, long amount, String phone, Instant effectiveAt) {
    }

    public record LedgerLine(String externalId, long amount, String phone, Instant effectiveAt) {
    }

    public record Matched(String externalId, long amount) {
    }

    public record Broken(
            BreakKind kind,
            Disposition disposition,
            String railId,
            String externalId,
            long amount) {
    }
}
