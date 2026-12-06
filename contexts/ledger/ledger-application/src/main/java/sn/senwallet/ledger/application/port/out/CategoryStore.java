package sn.senwallet.ledger.application.port.out;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import sn.senwallet.ledger.application.port.in.CategoryUseCase.PostedEntry;
import sn.senwallet.ledger.domain.model.account.CategoryCode;
import sn.senwallet.shared.id.LedgerId;

public interface CategoryStore {

    /** Inserts the category or returns the existing id. */
    UUID ensure(LedgerId ledgerId, CategoryCode code);

    Optional<UUID> find(LedgerId ledgerId, CategoryCode code);

    void addMember(UUID categoryId, UUID accountId);

    /** Posted balance in minor units, using each member's normal balance. */
    long posted(UUID categoryId);

    Optional<UUID> findAccountByReconSource(String reconSource);

    List<PostedEntry> postedEntries(UUID accountId, Instant fromInclusive, Instant toExclusive);
}
