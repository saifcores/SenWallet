package sn.senwallet.reconciliation.domain.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import sn.senwallet.reconciliation.domain.model.BreakKind;
import sn.senwallet.reconciliation.domain.model.Disposition;
import sn.senwallet.reconciliation.domain.model.Lines.Broken;
import sn.senwallet.reconciliation.domain.model.Lines.ExternalLine;
import sn.senwallet.reconciliation.domain.model.Lines.LedgerLine;
import sn.senwallet.reconciliation.domain.model.Lines.Matched;
import sn.senwallet.reconciliation.domain.model.Outcome;

/**
 * Rail id, then the same id behind a prefix, then amount plus phone plus a
 * ten-minute window. Only the first two clear a line. The third is a review.
 */
public final class Matcher {

    public static final Duration WINDOW = Duration.ofMinutes(10);

    private Matcher() {
    }

    public static Outcome match(List<ExternalLine> external, List<LedgerLine> ledger) {
        var unused = new ArrayList<>(ledger);
        var matches = new ArrayList<Matched>();
        var breaks = new ArrayList<Broken>();
        for (var line : external) {
            var identity = take(unused, candidate -> sameRail(line.railId(), candidate.externalId()));
            if (identity != null) {
                if (identity.amount() == line.amount()) {
                    matches.add(new Matched(identity.externalId(), line.amount()));
                } else {
                    breaks.add(new Broken(
                            BreakKind.AMOUNT_MISMATCH,
                            Disposition.SUSPENSE,
                            line.railId(),
                            identity.externalId(),
                            line.amount()));
                }
                continue;
            }
            var approximate = takeClosest(unused, line);
            if (approximate != null) {
                breaks.add(new Broken(
                        BreakKind.APPROXIMATE,
                        Disposition.REVIEW,
                        line.railId(),
                        approximate.externalId(),
                        line.amount()));
                continue;
            }
            breaks.add(new Broken(
                    BreakKind.MISSING_IN_LEDGER,
                    Disposition.SUSPENSE,
                    line.railId(),
                    null,
                    line.amount()));
        }
        for (var left : unused) {
            breaks.add(new Broken(
                    BreakKind.MISSING_IN_STATEMENT,
                    Disposition.SUSPENSE,
                    null,
                    left.externalId(),
                    left.amount()));
        }
        return new Outcome(matches, breaks);
    }

    static boolean sameRail(String railId, String externalId) {
        if (railId == null || railId.isBlank() || externalId == null) {
            return false;
        }
        if (railId.equals(externalId)) {
            return true;
        }
        var colon = externalId.indexOf(':');
        return colon > 0 && railId.equals(externalId.substring(colon + 1));
    }

    private static boolean close(ExternalLine external, LedgerLine ledger) {
        if (external.amount() != ledger.amount() || !within(external.effectiveAt(), ledger.effectiveAt())) {
            return false;
        }
        var externalPhone = blank(external.phone());
        var ledgerPhone = blank(ledger.phone());
        return externalPhone.isEmpty() || ledgerPhone.isEmpty() || externalPhone.equals(ledgerPhone);
    }

    private static boolean within(Instant left, Instant right) {
        if (left == null || right == null) {
            return false;
        }
        return Duration.between(left, right).abs().compareTo(WINDOW) <= 0;
    }

    private static String blank(String value) {
        return value == null ? "" : value;
    }

    private static LedgerLine takeClosest(List<LedgerLine> unused, ExternalLine line) {
        LedgerLine best = null;
        var bestGap = WINDOW.plusSeconds(1);
        var index = -1;
        for (var i = 0; i < unused.size(); i++) {
            var candidate = unused.get(i);
            if (!close(line, candidate)) {
                continue;
            }
            var gap = Duration.between(line.effectiveAt(), candidate.effectiveAt()).abs();
            if (gap.compareTo(bestGap) < 0) {
                best = candidate;
                bestGap = gap;
                index = i;
            }
        }
        if (index >= 0) {
            unused.remove(index);
        }
        return best;
    }

    private static LedgerLine take(List<LedgerLine> unused, java.util.function.Predicate<LedgerLine> test) {
        for (var i = 0; i < unused.size(); i++) {
            if (test.test(unused.get(i))) {
                return unused.remove(i);
            }
        }
        return null;
    }
}
