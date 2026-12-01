package sn.senwallet.reconciliation.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import sn.senwallet.reconciliation.domain.model.BreakKind;
import sn.senwallet.reconciliation.domain.model.Disposition;
import sn.senwallet.reconciliation.domain.model.Lines.ExternalLine;
import sn.senwallet.reconciliation.domain.model.Lines.LedgerLine;

class MatcherTest {

    private static final Instant NOON = Instant.parse("2026-11-18T12:00:00Z");

    @Test
    void railIdThenPrefixedExternalIdClearTheLine() {
        var outcome = Matcher.match(
                List.of(external("ref-1", 5_000, NOON), external("order-9", 2_000, NOON)),
                List.of(ledger("ref-1", 5_000, NOON), ledger("topup:order-9", 2_000, NOON)));

        assertThat(outcome.breaks()).isEmpty();
        assertThat(outcome.matches()).extracting(match -> match.externalId())
                .containsExactly("ref-1", "topup:order-9");
    }

    @Test
    void aDifferentAmountOnTheSameRailIdIsASuspenseBreak() {
        var outcome = Matcher.match(
                List.of(external("bad", 7_001, NOON)),
                List.of(ledger("bad", 7_000, NOON)));

        assertThat(outcome.matches()).isEmpty();
        assertThat(outcome.breaks()).singleElement().satisfies(broken -> {
            assertThat(broken.kind()).isEqualTo(BreakKind.AMOUNT_MISMATCH);
            assertThat(broken.disposition()).isEqualTo(Disposition.SUSPENSE);
        });
    }

    @Test
    void aMissingStatementLineAndAnUnknownRailLineAreSuspense() {
        var outcome = Matcher.match(
                List.of(external("only-rail", 1_000, NOON)),
                List.of(ledger("only-ledger", 4_000, NOON)));

        assertThat(outcome.breaks()).extracting(broken -> broken.kind())
                .containsExactly(BreakKind.MISSING_IN_LEDGER, BreakKind.MISSING_IN_STATEMENT);
        assertThat(outcome.unexplained()).isTrue();
    }

    @Test
    void amountPhoneAndTenMinutesGoToReviewAndDoNotClear() {
        var outcome = Matcher.match(
                List.of(external("rail-x", 3_000, "+221770000001", NOON)),
                List.of(ledger("other", 3_000, "+221770000001", NOON.plusSeconds(120))));

        assertThat(outcome.matches()).isEmpty();
        assertThat(outcome.breaks()).singleElement().satisfies(broken -> {
            assertThat(broken.kind()).isEqualTo(BreakKind.APPROXIMATE);
            assertThat(broken.disposition()).isEqualTo(Disposition.REVIEW);
        });
        assertThat(outcome.unexplained()).isFalse();
    }

    private static ExternalLine external(String railId, long amount, Instant at) {
        return external(railId, amount, null, at);
    }

    private static ExternalLine external(String railId, long amount, String phone, Instant at) {
        return new ExternalLine(railId, amount, phone, at);
    }

    private static LedgerLine ledger(String externalId, long amount, Instant at) {
        return ledger(externalId, amount, null, at);
    }

    private static LedgerLine ledger(String externalId, long amount, String phone, Instant at) {
        return new LedgerLine(externalId, amount, phone, at);
    }
}
