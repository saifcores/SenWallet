package sn.senwallet.reconciliation.domain.model;

public enum Disposition {
    /** Held for a human. Reconciliation does not post it. */
    SUSPENSE,
    /** Amount, phone and a ten-minute window agree, but the rail id does not. */
    REVIEW
}
