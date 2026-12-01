package sn.senwallet.reconciliation.infrastructure.adapter.out.ledger;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import sn.senwallet.clients.ledger.LedgerClient;
import sn.senwallet.clients.ledger.LedgerRejectedException;
import sn.senwallet.reconciliation.application.port.out.LedgerReadPort;
import sn.senwallet.reconciliation.domain.model.Coverage;
import sn.senwallet.reconciliation.domain.model.Lines.LedgerLine;
import sn.senwallet.reconciliation.domain.model.Source;

@Component
public class HttpLedgerRead implements LedgerReadPort {

    private final LedgerClient ledger;

    public HttpLedgerRead(LedgerClient ledger) {
        this.ledger = ledger;
    }

    @Override
    public List<LedgerLine> lines(Source source, LocalDate date) {
        var lines = new ArrayList<LedgerLine>();
        for (var tag : tags(source)) {
            lines.addAll(entries(tag, date));
        }
        return lines;
    }

    @Override
    public Coverage coverage() {
        var account = find("bank-a");
        if (account == null) {
            return new Coverage(0, 0, 0);
        }
        var ledgerId = ledger.ledgerOfAccount(account);
        return new Coverage(
                posted(ledgerId, "E_MONEY"),
                posted(ledgerId, "COVERAGE_SIGHT"),
                posted(ledgerId, "COVERAGE_OTHER"));
    }

    private List<LedgerLine> entries(String tag, LocalDate date) {
        var account = find(tag);
        if (account == null) {
            return List.of();
        }
        return ledger.entries(account, date).stream()
                .map(entry -> new LedgerLine(
                        entry.externalId(), entry.amount(), entry.phone(), entry.effectiveAt()))
                .toList();
    }

    private long posted(java.util.UUID ledgerId, String code) {
        try {
            return ledger.categoryPosted(ledgerId, code);
        } catch (LedgerRejectedException rejected) {
            if (rejected.status() == 404) {
                return 0;
            }
            throw rejected;
        }
    }

    private java.util.UUID find(String tag) {
        try {
            return ledger.findByReconSource(tag);
        } catch (LedgerRejectedException rejected) {
            if (rejected.status() == 404) {
                return null;
            }
            throw rejected;
        }
    }

    private static List<String> tags(Source source) {
        return switch (source) {
            case BANK_A -> List.of("bank-a");
            case BANK_B -> List.of("bank-b");
            case PISPI -> List.of("pispi");
            case WAVE -> List.of("wave-float", "wave-receivable");
            case ORANGE -> List.of("orange-float", "orange-receivable");
            case COVERAGE -> List.of();
        };
    }
}
