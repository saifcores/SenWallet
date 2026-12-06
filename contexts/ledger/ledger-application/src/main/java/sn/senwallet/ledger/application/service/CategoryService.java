package sn.senwallet.ledger.application.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import sn.senwallet.ledger.application.exception.AccountNotFoundException;
import sn.senwallet.ledger.application.exception.CategoryNotFoundException;
import sn.senwallet.ledger.application.exception.LedgerNotFoundException;
import sn.senwallet.ledger.application.exception.ReconSourceNotFoundException;
import sn.senwallet.ledger.application.port.in.CategoryUseCase;
import sn.senwallet.ledger.application.port.out.CategoryStore;
import sn.senwallet.ledger.domain.model.account.CategoryCode;
import sn.senwallet.ledger.domain.repository.LedgerAccountRepository;
import sn.senwallet.ledger.domain.repository.LedgerRepository;
import sn.senwallet.shared.id.AccountId;
import sn.senwallet.shared.id.LedgerId;

public class CategoryService implements CategoryUseCase {

    /** Business dates for statements and coverage (BCEAO, Dakar). */
    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Africa/Dakar");

    private final LedgerRepository ledgers;
    private final LedgerAccountRepository accounts;
    private final CategoryStore store;

    public CategoryService(
            LedgerRepository ledgers,
            LedgerAccountRepository accounts,
            CategoryStore store) {
        this.ledgers = ledgers;
        this.accounts = accounts;
        this.store = store;
    }

    @Override
    @Transactional
    public CategoryView ensure(LedgerId ledgerId, CategoryCode code) {
        requireLedger(ledgerId);
        var id = store.ensure(ledgerId, code);
        return new CategoryView(id, ledgerId, code, store.posted(id));
    }

    @Override
    @Transactional
    public void assign(LedgerId ledgerId, CategoryCode code, AccountId accountId) {
        var account = accounts.findById(accountId).orElseThrow(() -> new AccountNotFoundException(accountId));
        if (!account.ledgerId().equals(ledgerId)) {
            throw new IllegalArgumentException("account " + accountId + " is not on ledger " + ledgerId);
        }
        var categoryId = store.find(ledgerId, code)
                .orElseThrow(() -> new CategoryNotFoundException(ledgerId, code));
        store.addMember(categoryId, accountId.value());
    }

    @Override
    @Transactional(readOnly = true)
    public CategoryView posted(LedgerId ledgerId, CategoryCode code) {
        requireLedger(ledgerId);
        var id = store.find(ledgerId, code).orElseThrow(() -> new CategoryNotFoundException(ledgerId, code));
        return new CategoryView(id, ledgerId, code, store.posted(id));
    }

    @Override
    @Transactional(readOnly = true)
    public AccountId findByReconSource(String reconSource) {
        if (reconSource == null || reconSource.isBlank()) {
            throw new IllegalArgumentException("recon_source is required");
        }
        var id = store.findAccountByReconSource(reconSource)
                .orElseThrow(() -> new ReconSourceNotFoundException(reconSource));
        return new AccountId(id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PostedEntry> entries(AccountId accountId, LocalDate businessDate) {
        if (accounts.findById(accountId).isEmpty()) {
            throw new AccountNotFoundException(accountId);
        }
        if (businessDate == null) {
            throw new IllegalArgumentException("date is required");
        }
        var start = businessDate.atStartOfDay(BUSINESS_ZONE).toInstant();
        var end = businessDate.plusDays(1).atStartOfDay(BUSINESS_ZONE).toInstant();
        return store.postedEntries(accountId.value(), start, end);
    }

    private void requireLedger(LedgerId ledgerId) {
        if (ledgers.findById(ledgerId).isEmpty()) {
            throw new LedgerNotFoundException(ledgerId);
        }
    }
}
