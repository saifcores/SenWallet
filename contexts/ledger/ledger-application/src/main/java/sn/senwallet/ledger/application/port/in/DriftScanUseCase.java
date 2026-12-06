package sn.senwallet.ledger.application.port.in;

/** Compares counters with the entries and rebuilds any that drifted. */
public interface DriftScanUseCase {

    /** @return how many accounts were rebuilt */
    int scan();
}
