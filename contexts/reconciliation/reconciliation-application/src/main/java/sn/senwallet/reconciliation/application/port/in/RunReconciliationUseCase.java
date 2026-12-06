package sn.senwallet.reconciliation.application.port.in;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import sn.senwallet.reconciliation.domain.model.BreakKind;
import sn.senwallet.reconciliation.domain.model.Coverage;
import sn.senwallet.reconciliation.domain.model.Disposition;
import sn.senwallet.reconciliation.domain.model.Source;

public interface RunReconciliationUseCase {

    RunView run(Source source, LocalDate date);

    record RunView(
            UUID id,
            Source source,
            LocalDate date,
            int matchCount,
            int breakCount,
            Coverage coverage,
            List<BreakView> breaks) {
    }

    record BreakView(
            BreakKind kind,
            Disposition disposition,
            String railId,
            String externalId,
            long amount) {
    }
}
