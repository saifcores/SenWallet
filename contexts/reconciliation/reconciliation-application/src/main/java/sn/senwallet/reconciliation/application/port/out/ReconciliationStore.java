package sn.senwallet.reconciliation.application.port.out;

import java.time.LocalDate;
import java.util.UUID;
import sn.senwallet.reconciliation.application.port.in.RunReconciliationUseCase.RunView;
import sn.senwallet.reconciliation.domain.model.Coverage;
import sn.senwallet.reconciliation.domain.model.Outcome;
import sn.senwallet.reconciliation.domain.model.Source;

public interface ReconciliationStore {

    /** Replaces any previous run for the same source and date. */
    RunView replace(UUID id, Source source, LocalDate date, Outcome outcome, Coverage coverage);
}
