package sn.senwallet.reconciliation.application.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;
import sn.senwallet.reconciliation.application.port.in.RunReconciliationUseCase;
import sn.senwallet.reconciliation.application.port.out.LedgerReadPort;
import sn.senwallet.reconciliation.application.port.out.ReconEventPort;
import sn.senwallet.reconciliation.application.port.out.ReconciliationStore;
import sn.senwallet.reconciliation.application.port.out.StatementPort;
import sn.senwallet.reconciliation.domain.model.Outcome;
import sn.senwallet.reconciliation.domain.model.Source;
import sn.senwallet.reconciliation.domain.service.Matcher;

public class ReconciliationService implements RunReconciliationUseCase {

    private final StatementPort statements;
    private final LedgerReadPort ledger;
    private final ReconciliationStore store;
    private final ReconEventPort events;
    private final Clock clock;
    private final long floatMinimum;

    public ReconciliationService(
            StatementPort statements,
            LedgerReadPort ledger,
            ReconciliationStore store,
            ReconEventPort events,
            Clock clock,
            long floatMinimum) {
        this.statements = statements;
        this.ledger = ledger;
        this.store = store;
        this.events = events;
        this.clock = clock;
        this.floatMinimum = floatMinimum;
    }

    @Override
    @Transactional
    public RunView run(Source source, LocalDate date) {
        var now = clock.instant();
        if (source == Source.COVERAGE) {
            var coverage = ledger.coverage();
            var view = store.replace(UUID.randomUUID(), source, date, Outcome.empty(), coverage);
            events.coverage(view.id(), date, coverage, now);
            return view;
        }
        var outcome = Matcher.match(statements.lines(source, date), ledger.lines(source, date));
        var view = store.replace(UUID.randomUUID(), source, date, outcome, null);
        if (!outcome.breaks().isEmpty()) {
            events.breaks(view.id(), source, date, outcome.breaks(), now);
        }
        if (source.mobileMoney()) {
            var available = statements.floatAvailable(source);
            if (available.isPresent() && available.getAsLong() < floatMinimum) {
                events.floatLow(source, available.getAsLong(), now);
            }
        }
        return view;
    }
}
