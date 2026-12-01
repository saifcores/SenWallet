package sn.senwallet.ledger.application.service;

import org.springframework.transaction.annotation.Transactional;
import sn.senwallet.ledger.application.port.in.DriftScanUseCase;
import sn.senwallet.ledger.application.port.out.BalanceDriftPort;
import sn.senwallet.ledger.application.port.out.ClockPort;
import sn.senwallet.ledger.application.port.out.DriftEventPort;

public class DriftScanService implements DriftScanUseCase {

    private final BalanceDriftPort drifts;
    private final DriftEventPort events;
    private final ClockPort clock;

    public DriftScanService(BalanceDriftPort drifts, DriftEventPort events, ClockPort clock) {
        this.drifts = drifts;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public int scan() {
        var found = drifts.find();
        var now = clock.now();
        for (var drift : found) {
            drifts.repair(drift.accountId(), drift.recomputed());
            events.detected(drift, now);
        }
        return found.size();
    }
}
