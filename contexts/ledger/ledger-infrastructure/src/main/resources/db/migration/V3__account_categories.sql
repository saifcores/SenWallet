-- Account categories for coverage (M8, ADR-27). Codes are closed so a
-- typo cannot create a fourth bucket that the coverage job would ignore.

CREATE TABLE account_categories (
    id         uuid PRIMARY KEY,
    ledger_id  uuid NOT NULL REFERENCES ledgers (id),
    code       text NOT NULL CHECK (code IN ('E_MONEY', 'COVERAGE_SIGHT', 'COVERAGE_OTHER')),
    UNIQUE (ledger_id, code)
);

CREATE TABLE category_members (
    category_id uuid NOT NULL REFERENCES account_categories (id),
    account_id  uuid NOT NULL REFERENCES ledger_accounts (id),
    PRIMARY KEY (category_id, account_id)
);

CREATE INDEX category_members_account ON category_members (account_id);

GRANT SELECT, INSERT ON account_categories, category_members TO ${app_role};
