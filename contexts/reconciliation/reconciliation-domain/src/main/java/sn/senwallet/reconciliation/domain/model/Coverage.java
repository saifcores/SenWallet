package sn.senwallet.reconciliation.domain.model;

import java.math.BigInteger;

/**
 * Outstanding electronic money against the safeguarding book (ADR-27).
 * A breach is cover under 100 percent of outstanding, or sight deposits under
 * 65 percent of the cover.
 */
public record Coverage(long outstanding, long sight, long other) {

    public Coverage {
        if (outstanding < 0 || sight < 0 || other < 0) {
            throw new IllegalArgumentException("coverage amounts must be >= 0");
        }
    }

    public long cover() {
        return sight + other;
    }

    public boolean breach() {
        if (outstanding > 0 && cover() < outstanding) {
            return true;
        }
        return cover() > 0 && BigInteger.valueOf(sight).multiply(BigInteger.valueOf(100))
                .compareTo(BigInteger.valueOf(cover()).multiply(BigInteger.valueOf(65))) < 0;
    }
}
