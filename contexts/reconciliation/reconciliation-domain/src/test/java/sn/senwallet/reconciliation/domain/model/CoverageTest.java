package sn.senwallet.reconciliation.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CoverageTest {

    @Test
    void zeroOutstandingWithNoCoverIsNotABreach() {
        assertThat(new Coverage(0, 0, 0).breach()).isFalse();
    }

    @Test
    void coverUnderOutstandingOrSightUnderSixtyFivePercentBreaches() {
        assertThat(new Coverage(10_000, 9_999, 0).breach()).isTrue();
        assertThat(new Coverage(10_000, 6_000, 4_000).breach()).isTrue();
        assertThat(new Coverage(10_000, 6_500, 3_500).breach()).isFalse();
        assertThat(new Coverage(10_000, 10_000, 0).breach()).isFalse();
    }
}
