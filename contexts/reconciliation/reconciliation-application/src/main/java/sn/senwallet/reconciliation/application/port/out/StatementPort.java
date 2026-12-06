package sn.senwallet.reconciliation.application.port.out;

import java.time.LocalDate;
import java.util.List;
import sn.senwallet.reconciliation.domain.model.Lines.ExternalLine;
import sn.senwallet.reconciliation.domain.model.Source;

public interface StatementPort {

    List<ExternalLine> lines(Source source, LocalDate date);

    /** Operator float. Empty for sources that have none. */
    java.util.OptionalLong floatAvailable(Source source);
}
