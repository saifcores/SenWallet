-- Reconciliation (M8, ADR-26). Flyway runs as recon_owner.

CREATE TABLE reconciliation_runs (
    id             uuid PRIMARY KEY,
    source         text NOT NULL CHECK (source IN (
                       'bank-a', 'bank-b', 'pispi', 'wave', 'orange', 'coverage')),
    business_date  date NOT NULL,
    match_count    int NOT NULL CHECK (match_count >= 0),
    break_count    int NOT NULL CHECK (break_count >= 0),
    created_at     timestamptz NOT NULL,
    UNIQUE (source, business_date)
);

CREATE TABLE recon_matches (
    id           uuid PRIMARY KEY,
    run_id       uuid NOT NULL REFERENCES reconciliation_runs (id) ON DELETE CASCADE,
    external_id  text NOT NULL,
    amount       bigint NOT NULL CHECK (amount > 0)
);

CREATE TABLE recon_breaks (
    id           uuid PRIMARY KEY,
    run_id       uuid NOT NULL REFERENCES reconciliation_runs (id) ON DELETE CASCADE,
    kind         text NOT NULL CHECK (kind IN (
                     'missing_in_statement', 'missing_in_ledger', 'amount_mismatch', 'approximate')),
    disposition  text NOT NULL CHECK (disposition IN ('suspense', 'review')),
    rail_id      text,
    external_id  text,
    amount       bigint NOT NULL CHECK (amount > 0)
);

CREATE TABLE coverage_reports (
    run_id       uuid PRIMARY KEY REFERENCES reconciliation_runs (id) ON DELETE CASCADE,
    outstanding  bigint NOT NULL CHECK (outstanding >= 0),
    sight        bigint NOT NULL CHECK (sight >= 0),
    other_cover  bigint NOT NULL CHECK (other_cover >= 0),
    breach       boolean NOT NULL
);

CREATE TABLE outbox (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_id       uuid NOT NULL UNIQUE,
    aggregate_type text NOT NULL,
    aggregate_id   uuid NOT NULL,
    event_type     text NOT NULL,
    payload        jsonb NOT NULL,
    created_at     timestamptz NOT NULL,
    published_at   timestamptz
);

CREATE INDEX outbox_unpublished ON outbox (id) WHERE published_at IS NULL;

GRANT SELECT, INSERT, DELETE ON reconciliation_runs, recon_matches, recon_breaks,
    coverage_reports TO ${app_role};
GRANT SELECT, INSERT ON outbox TO ${app_role};
GRANT UPDATE (published_at) ON outbox TO ${app_role};
GRANT USAGE, SELECT ON SEQUENCE outbox_id_seq TO ${app_role};
