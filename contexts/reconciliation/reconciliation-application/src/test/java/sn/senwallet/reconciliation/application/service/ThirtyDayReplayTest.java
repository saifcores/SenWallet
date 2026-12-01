package sn.senwallet.reconciliation.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import sn.senwallet.reconciliation.application.port.in.RunReconciliationUseCase.BreakView;
import sn.senwallet.reconciliation.application.port.in.RunReconciliationUseCase.RunView;
import sn.senwallet.reconciliation.application.port.out.LedgerReadPort;
import sn.senwallet.reconciliation.application.port.out.ReconEventPort;
import sn.senwallet.reconciliation.application.port.out.ReconciliationStore;
import sn.senwallet.reconciliation.application.port.out.StatementPort;
import sn.senwallet.reconciliation.domain.model.Coverage;
import sn.senwallet.reconciliation.domain.model.Disposition;
import sn.senwallet.reconciliation.domain.model.Lines.Broken;
import sn.senwallet.reconciliation.domain.model.Lines.ExternalLine;
import sn.senwallet.reconciliation.domain.model.Lines.LedgerLine;
import sn.senwallet.reconciliation.domain.model.Outcome;
import sn.senwallet.reconciliation.domain.model.Source;

/**
 * Exercise 11, the replay: thirty business dates of aligned bank, PI-SPI and
 * operator lines, plus one approximate pair that stays in review.
 */
class ThirtyDayReplayTest {

    @Test
    void thirtyAlignedDaysLeaveNoBreakOutsideReview() {
        var start = LocalDate.of(2026, 10, 1);
        var books = new Books();
        for (var day = 0; day < 30; day++) {
            var date = start.plusDays(day);
            var at = date.atTime(12, 0).toInstant(ZoneOffset.UTC);
            align(books, Source.BANK_A, date, "bank-" + day, 1_000 + day, at);
            align(books, Source.PISPI, date, "pispi-" + day, 2_000 + day, at);
            align(books, Source.WAVE, date, "wave-" + day, 3_000 + day, at);
        }
        var reviewDay = start.plusDays(14);
        var reviewAt = reviewDay.atTime(15, 0).toInstant(ZoneOffset.UTC);
        books.external(Source.ORANGE, reviewDay).add(new ExternalLine("approx", 500, "+221770000014", reviewAt));
        books.ledger(Source.ORANGE, reviewDay)
                .add(new LedgerLine("cashout:other", 500, "+221770000014", reviewAt.plusSeconds(30)));

        var store = new MemoryStore();
        var service = new ReconciliationService(
                books.statements, books.ledger, store, new ReconEventPort() {
                    @Override
                    public void breaks(UUID runId, Source source, LocalDate date, List<Broken> breaks, Instant at) {
                    }

                    @Override
                    public void floatLow(Source source, long available, Instant at) {
                    }

                    @Override
                    public void coverage(UUID runId, LocalDate date, Coverage coverage, Instant at) {
                    }
                },
                Clock.systemUTC(),
                1_000_000L);

        for (var day = 0; day < 30; day++) {
            var date = start.plusDays(day);
            for (var source : List.of(Source.BANK_A, Source.PISPI, Source.WAVE, Source.ORANGE, Source.COVERAGE)) {
                var view = service.run(source, date);
                assertThat(view.breaks())
                        .as(source + " " + date)
                        .allMatch(broken -> broken.disposition() == Disposition.REVIEW);
            }
        }
        assertThat(store.reviews).isEqualTo(1);
        assertThat(store.unexplained).isZero();
    }

    private static void align(Books books, Source source, LocalDate date, String id, long amount, Instant at) {
        books.external(source, date).add(new ExternalLine(id, amount, null, at));
        books.ledger(source, date).add(new LedgerLine(id, amount, null, at));
    }

    private static final class Books {

        private final Statements statements = new Statements();
        private final Ledgers ledger = new Ledgers();

        List<ExternalLine> external(Source source, LocalDate date) {
            return statements.lines.computeIfAbsent(source, key -> new HashMap<>())
                    .computeIfAbsent(date, key -> new ArrayList<>());
        }

        List<LedgerLine> ledger(Source source, LocalDate date) {
            return ledger.lines.computeIfAbsent(source, key -> new HashMap<>())
                    .computeIfAbsent(date, key -> new ArrayList<>());
        }
    }

    private static final class Statements implements StatementPort {

        private final Map<Source, Map<LocalDate, List<ExternalLine>>> lines = new HashMap<>();

        @Override
        public List<ExternalLine> lines(Source source, LocalDate date) {
            return List.copyOf(lines.getOrDefault(source, Map.of()).getOrDefault(date, List.of()));
        }

        @Override
        public OptionalLong floatAvailable(Source source) {
            return source.mobileMoney() ? OptionalLong.of(50_000_000) : OptionalLong.empty();
        }
    }

    private static final class Ledgers implements LedgerReadPort {

        private final Map<Source, Map<LocalDate, List<LedgerLine>>> lines = new HashMap<>();

        @Override
        public List<LedgerLine> lines(Source source, LocalDate date) {
            return List.copyOf(lines.getOrDefault(source, Map.of()).getOrDefault(date, List.of()));
        }

        @Override
        public Coverage coverage() {
            return new Coverage(10_000, 10_000, 0);
        }
    }

    private static final class MemoryStore implements ReconciliationStore {

        private int reviews;
        private int unexplained;

        @Override
        public RunView replace(UUID id, Source source, LocalDate date, Outcome outcome, Coverage coverage) {
            reviews += (int) outcome.breaks().stream()
                    .filter(broken -> broken.disposition() == Disposition.REVIEW)
                    .count();
            if (outcome.unexplained() || (coverage != null && coverage.breach())) {
                unexplained++;
            }
            var breaks = outcome.breaks().stream()
                    .map(broken -> new BreakView(
                            broken.kind(),
                            broken.disposition(),
                            broken.railId(),
                            broken.externalId(),
                            broken.amount()))
                    .toList();
            return new RunView(id, source, date, outcome.matches().size(), breaks.size(), coverage, breaks);
        }
    }
}
