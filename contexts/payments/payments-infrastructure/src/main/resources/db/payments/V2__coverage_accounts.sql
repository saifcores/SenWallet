-- Cover accounts opened by M8, and the issuance freeze set by coverage.breach.

ALTER TABLE platform_accounts
    ADD COLUMN bank_a_sight_id uuid,
    ADD COLUMN bank_b_sight_id uuid,
    ADD COLUMN coverage_other_id uuid;

CREATE TABLE platform_controls (
    singleton        boolean PRIMARY KEY DEFAULT true CHECK (singleton),
    issuance_frozen  boolean NOT NULL DEFAULT false,
    updated_at       timestamptz NOT NULL
);

INSERT INTO platform_controls (singleton, issuance_frozen, updated_at)
VALUES (true, false, now());

GRANT SELECT, UPDATE ON platform_controls TO ${app_role};
