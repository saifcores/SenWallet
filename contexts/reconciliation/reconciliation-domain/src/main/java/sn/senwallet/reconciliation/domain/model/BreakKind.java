package sn.senwallet.reconciliation.domain.model;

public enum BreakKind {
    MISSING_IN_STATEMENT,
    MISSING_IN_LEDGER,
    AMOUNT_MISMATCH,
    APPROXIMATE
}
