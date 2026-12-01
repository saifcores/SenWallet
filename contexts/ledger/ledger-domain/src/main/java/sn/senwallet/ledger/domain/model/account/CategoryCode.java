package sn.senwallet.ledger.domain.model.account;

/**
 * Closed set of categories the coverage job reads (ADR-27).
 * {@code E_MONEY} is outstanding electronic money.
 * {@code COVERAGE_SIGHT} is demand deposits. {@code COVERAGE_OTHER} is the rest
 * of the safeguarding book.
 */
public enum CategoryCode {
    E_MONEY,
    COVERAGE_SIGHT,
    COVERAGE_OTHER
}
