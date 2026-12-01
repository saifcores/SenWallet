#!/usr/bin/env bash
# recon_owner owns the schema and runs Flyway; recon_app is what the
# service connects as (same split as payments, ADR-26).
set -euo pipefail

owner_password="${RECON_OWNER_PASSWORD:-recon_owner}"
app_password="${RECON_DB_PASSWORD:-recon_app}"

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
    -v owner_password="$owner_password" \
    -v app_password="$app_password" <<'SQL'
CREATE ROLE recon_owner LOGIN PASSWORD :'owner_password';
CREATE ROLE recon_app LOGIN PASSWORD :'app_password';
CREATE DATABASE recon OWNER recon_owner;
REVOKE ALL ON DATABASE recon FROM PUBLIC;
GRANT CONNECT ON DATABASE recon TO recon_app;
SQL

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname recon <<'SQL'
ALTER SCHEMA public OWNER TO recon_owner;
REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT USAGE ON SCHEMA public TO recon_app;
SQL
