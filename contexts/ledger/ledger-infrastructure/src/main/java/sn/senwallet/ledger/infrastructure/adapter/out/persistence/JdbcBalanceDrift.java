package sn.senwallet.ledger.infrastructure.adapter.out.persistence;

import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import sn.senwallet.ledger.application.port.out.BalanceDriftPort;
import sn.senwallet.ledger.domain.model.account.Balances;

@Repository
public class JdbcBalanceDrift implements BalanceDriftPort {

    private final JdbcClient jdbc;
    private final BalanceRecomputeQuery recompute;

    public JdbcBalanceDrift(JdbcClient jdbc, BalanceRecomputeQuery recompute) {
        this.jdbc = jdbc;
        this.recompute = recompute;
    }

    @Override
    public List<Drift> find() {
        var drifted = new ArrayList<Drift>();
        for (var comparison : recompute.compareAll()) {
            if (comparison.drifted()) {
                drifted.add(new Drift(comparison.accountId(), comparison.stored(), comparison.recomputed()));
            }
        }
        return List.copyOf(drifted);
    }

    @Override
    public void repair(sn.senwallet.shared.id.AccountId accountId, Balances recomputed) {
        jdbc.sql("""
                UPDATE account_balances
                SET posted_dr = :postedDr,
                    posted_cr = :postedCr,
                    pending_dr = :pendingDr,
                    pending_cr = :pendingCr,
                    updated_at = now()
                WHERE account_id = :accountId
                """)
                .param("postedDr", recomputed.postedDebits().toMinorUnits())
                .param("postedCr", recomputed.postedCredits().toMinorUnits())
                .param("pendingDr", recomputed.pendingDebits().toMinorUnits())
                .param("pendingCr", recomputed.pendingCredits().toMinorUnits())
                .param("accountId", accountId.value())
                .update();
    }
}
