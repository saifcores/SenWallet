package sn.senwallet.reconciliation.application.port.out;

import java.time.LocalDate;
import java.util.List;
import sn.senwallet.reconciliation.domain.model.Coverage;
import sn.senwallet.reconciliation.domain.model.Lines.LedgerLine;
import sn.senwallet.reconciliation.domain.model.Source;

public interface LedgerReadPort {

    List<LedgerLine> lines(Source source, LocalDate date);

    Coverage coverage();
}
