package sn.senwallet.ledger.infrastructure.adapter.in.web;

import java.time.LocalDate;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.senwallet.ledger.application.port.in.CategoryUseCase;
import sn.senwallet.ledger.domain.model.account.CategoryCode;
import sn.senwallet.ledger.infrastructure.adapter.in.web.LedgerDtos.AssignMemberRequest;
import sn.senwallet.ledger.infrastructure.adapter.in.web.LedgerDtos.CategoryResponse;
import sn.senwallet.ledger.infrastructure.adapter.in.web.LedgerDtos.PostedEntryResponse;
import sn.senwallet.shared.id.AccountId;
import sn.senwallet.shared.id.LedgerId;

@RestController
@RequestMapping("/ledgers/{ledgerId}/categories/{code}")
public class CategoryController {

    private final CategoryUseCase categories;

    public CategoryController(CategoryUseCase categories) {
        this.categories = categories;
    }

    @PostMapping
    public CategoryResponse ensure(@PathVariable UUID ledgerId, @PathVariable String code) {
        return toResponse(categories.ensure(new LedgerId(ledgerId), categoryCode(code)));
    }

    @PostMapping("/members")
    public void assign(
            @PathVariable UUID ledgerId,
            @PathVariable String code,
            @RequestBody(required = false) AssignMemberRequest body) {
        if (body == null || body.accountId() == null) {
            throw new InvalidRequestException("account_id", "is required");
        }
        categories.assign(new LedgerId(ledgerId), categoryCode(code), new AccountId(body.accountId()));
    }

    @GetMapping
    public CategoryResponse posted(@PathVariable UUID ledgerId, @PathVariable String code) {
        return toResponse(categories.posted(new LedgerId(ledgerId), categoryCode(code)));
    }

    static CategoryCode categoryCode(String code) {
        try {
            return CategoryCode.valueOf(code);
        } catch (IllegalArgumentException failure) {
            throw new InvalidRequestException("code", "must be E_MONEY, COVERAGE_SIGHT or COVERAGE_OTHER");
        }
    }

    private static CategoryResponse toResponse(CategoryUseCase.CategoryView view) {
        return new CategoryResponse(view.id(), view.ledgerId().value(), view.code().name(), view.posted());
    }

    /** Exposed for the account entries endpoint, which shares the date rule. */
    static LocalDate businessDate(String date) {
        if (date == null || date.isBlank()) {
            throw new InvalidRequestException("date", "is required");
        }
        try {
            return LocalDate.parse(date);
        } catch (RuntimeException failure) {
            throw new InvalidRequestException("date", "must be a date");
        }
    }

    static PostedEntryResponse toEntry(CategoryUseCase.PostedEntry entry) {
        return new PostedEntryResponse(
                entry.externalId(), entry.direction(), entry.amount(), entry.effectiveAt(), entry.phone());
    }
}
