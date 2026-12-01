package sn.senwallet.reconciliation.domain.model;

import java.util.List;
import sn.senwallet.reconciliation.domain.model.Lines.Broken;
import sn.senwallet.reconciliation.domain.model.Lines.Matched;

public record Outcome(List<Matched> matches, List<Broken> breaks) {

    public Outcome {
        matches = List.copyOf(matches);
        breaks = List.copyOf(breaks);
    }

    public static Outcome empty() {
        return new Outcome(List.of(), List.of());
    }

    public boolean unexplained() {
        return breaks.stream().anyMatch(broken -> broken.disposition() != Disposition.REVIEW);
    }
}
