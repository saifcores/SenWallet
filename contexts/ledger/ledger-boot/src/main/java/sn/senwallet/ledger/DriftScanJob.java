package sn.senwallet.ledger;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import sn.senwallet.ledger.application.port.in.DriftScanUseCase;

/** Nightly full scan plus a sample, both overridable (M8). */
@Component
@ConditionalOnProperty(name = "ledger.drift.enabled", havingValue = "true", matchIfMissing = true)
class DriftScanJob {

    private final DriftScanUseCase scan;

    DriftScanJob(DriftScanUseCase scan) {
        this.scan = scan;
    }

    @Scheduled(cron = "${ledger.drift.nightly-cron:0 0 2 * * *}", zone = "Africa/Dakar")
    void nightly() {
        scan.scan();
    }

    @Scheduled(fixedDelayString = "${ledger.drift.sample-delay:PT5M}")
    void sample() {
        scan.scan();
    }
}
