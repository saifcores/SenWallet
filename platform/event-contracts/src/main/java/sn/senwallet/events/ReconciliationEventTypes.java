package sn.senwallet.events;

/** Routing keys published by the reconciliation service. */
public final class ReconciliationEventTypes {

    public static final String EXCHANGE = "reconciliation";
    public static final String BREAK_DETECTED = "recon.break_detected";
    public static final String FLOAT_LOW = "recon.float_low";
    public static final String COVERAGE_BREACH = "coverage.breach";
    public static final String COVERAGE_RESTORED = "coverage.restored";

    private ReconciliationEventTypes() {
    }
}
