package sn.senwallet.reconciliation.domain.model;

import java.util.Locale;

public enum Source {
    BANK_A,
    BANK_B,
    PISPI,
    WAVE,
    ORANGE,
    COVERAGE;

    public String label() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    public static Source parse(String label) {
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("source is required");
        }
        var normalized = label.trim().toUpperCase(Locale.ROOT).replace('-', '_');
        try {
            return Source.valueOf(normalized);
        } catch (IllegalArgumentException failure) {
            throw new IllegalArgumentException("unknown source: " + label);
        }
    }

    public boolean mobileMoney() {
        return this == WAVE || this == ORANGE;
    }
}
