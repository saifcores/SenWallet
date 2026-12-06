package sn.senwallet.ledger.application.port.out;

import java.util.List;
import sn.senwallet.ledger.domain.model.account.Balances;
import sn.senwallet.shared.id.AccountId;

public interface BalanceDriftPort {

    List<Drift> find();

    void repair(AccountId accountId, Balances recomputed);

    record Drift(AccountId accountId, Balances stored, Balances recomputed) {
    }
}
