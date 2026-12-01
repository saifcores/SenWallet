package sn.senwallet.reconciliation.application.port.out;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import sn.senwallet.reconciliation.domain.model.Coverage;
import sn.senwallet.reconciliation.domain.model.Lines.Broken;
import sn.senwallet.reconciliation.domain.model.Source;

public interface ReconEventPort {

    void breaks(UUID runId, Source source, LocalDate date, java.util.List<Broken> breaks, Instant at);

    void floatLow(Source source, long available, Instant at);

    void coverage(UUID runId, LocalDate date, Coverage coverage, Instant at);
}
