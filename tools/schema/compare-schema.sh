#!/usr/bin/env bash
# Job CI "schema-equivalence": skema hasil Alembic head (repo Python) harus sama dengan
# db/migration/postgresql/V1__baseline.sql. Dijalankan di runner dengan service PostgreSQL; bukan di mesin lokal.
#
# Variabel:
#   PGHOST, PGPORT, PGUSER, PGPASSWORD  koneksi ke service postgres CI
#   PYTHON_REPO_DIR                     checkout repo Python fin-studio (mirror internal), default ../fin-studio
set -euo pipefail

PYTHON_REPO_DIR="${PYTHON_REPO_DIR:-../fin-studio}"
WORK="$(mktemp -d)"

psql -v ON_ERROR_STOP=1 -c "DROP DATABASE IF EXISTS schema_alembic" -c "CREATE DATABASE schema_alembic" postgres
psql -v ON_ERROR_STOP=1 -c "DROP DATABASE IF EXISTS schema_flyway" -c "CREATE DATABASE schema_flyway" postgres

# A: Alembic head dari repo Python
(
  cd "$PYTHON_REPO_DIR"
  export SQLALCHEMY_CONFIG__default__engine_url="postgresql+asyncpg://${PGUSER}:${PGPASSWORD}@${PGHOST}:${PGPORT:-5432}/schema_alembic"
  PYTHONPATH=src uv run alembic upgrade head
)

# B: baseline Flyway
psql -v ON_ERROR_STOP=1 -d schema_flyway -f src/main/resources/db/migration/postgresql/V1__baseline.sql

dump() {
  pg_dump --schema-only --no-owner --no-privileges --no-comments -d "$1" \
    --exclude-table='alembic_*' --exclude-table='flyway_schema_history' \
    | grep -v -E '^(--|SET |SELECT pg_catalog|$)' | sort
}

dump schema_alembic > "$WORK/alembic.sql"
dump schema_flyway > "$WORK/flyway.sql"

if diff -u "$WORK/alembic.sql" "$WORK/flyway.sql"; then
  echo "Skema identik."
else
  echo "Skema BERBEDA: perbarui db/migration/postgresql/V1__baseline.sql (dan versi oracle) atau catat alasannya." >&2
  exit 1
fi
