package sn.senwallet.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import sn.senwallet.events.LedgerEventTypes;
import sn.senwallet.ledger.application.port.in.DriftScanUseCase;
import sn.senwallet.ledger.application.port.in.PostTransactionUseCase;
import sn.senwallet.ledger.domain.model.account.NormalBalance;
import sn.senwallet.ledger.domain.model.transaction.TransactionStatus;
import sn.senwallet.ledger.infrastructure.adapter.out.persistence.BalanceRecomputeQuery;

/** Exercise 9: a counter that no longer matches the entries is detected and rebuilt. */
class DriftScanIT extends LedgerIntegrationTest {

    @Autowired
    PostTransactionUseCase post;

    @Autowired
    DriftScanUseCase driftScan;

    @Autowired
    BalanceRecomputeQuery recompute;

    @Autowired
    JdbcClient jdbc;

    @Test
    void aCorruptedCounterIsRebuiltAndReported() {
        var ledger = newLedger();
        var treasury = openAccount(ledger, "treasury", NormalBalance.DEBIT);
        var wallet = openAccount(ledger, "wallet", NormalBalance.CREDIT);
        post.post(CountersMatchEntriesIT.command(
                ledger, "fund:drift", treasury, wallet, 8_000, TransactionStatus.POSTED, List.of()));

        var already = recompute.compareAll().stream().filter(BalanceRecomputeQuery.Comparison::drifted).count();
        jdbc.sql("UPDATE account_balances SET posted_cr = posted_cr + 1 WHERE account_id = :id")
                .param("id", wallet.value())
                .update();

        assertThat(driftScan.scan()).isEqualTo(already + 1);

        assertThat(recompute.compareAll()).filteredOn(BalanceRecomputeQuery.Comparison::drifted).isEmpty();
        var events = jdbc.sql("SELECT count(*) FROM outbox WHERE event_type = :type")
                .param("type", LedgerEventTypes.BALANCE_DRIFT_DETECTED)
                .query((rs, row) -> rs.getLong(1))
                .single();
        assertThat(events).isEqualTo(1);
        assertThat(driftScan.scan()).isZero();
    }
}
