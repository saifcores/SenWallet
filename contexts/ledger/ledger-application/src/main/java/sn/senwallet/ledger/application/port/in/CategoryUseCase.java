package sn.senwallet.ledger.application.port.in;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import sn.senwallet.ledger.domain.model.account.CategoryCode;
import sn.senwallet.shared.id.AccountId;
import sn.senwallet.shared.id.LedgerId;

/** Categories, their posted totals, and the entries of one account on a business date. */
public interface CategoryUseCase {

    CategoryView ensure(LedgerId ledgerId, CategoryCode code);

    void assign(LedgerId ledgerId, CategoryCode code, AccountId accountId);

    CategoryView posted(LedgerId ledgerId, CategoryCode code);

    AccountId findByReconSource(String reconSource);

    List<PostedEntry> entries(AccountId accountId, LocalDate businessDate);

    record CategoryView(UUID id, LedgerId ledgerId, CategoryCode code, long posted) {
    }

    record PostedEntry(
            String externalId,
            String direction,
            long amount,
            Instant effectiveAt,
            String phone) {
    }
}
