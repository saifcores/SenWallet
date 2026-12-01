package sn.senwallet.ledger.application.exception;

import sn.senwallet.ledger.domain.model.account.CategoryCode;
import sn.senwallet.shared.id.LedgerId;

public final class CategoryNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public CategoryNotFoundException(LedgerId ledgerId, CategoryCode code) {
        super("category " + code + " does not exist on ledger " + ledgerId);
    }
}
