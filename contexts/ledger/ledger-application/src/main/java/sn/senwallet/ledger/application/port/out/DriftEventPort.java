package sn.senwallet.ledger.application.port.out;

import java.time.Instant;
import sn.senwallet.ledger.application.port.out.BalanceDriftPort.Drift;

/** Appends {@code ledger.balance.drift_detected} in the caller's transaction. */
public interface DriftEventPort {

    void detected(Drift drift, Instant occurredAt);
}
