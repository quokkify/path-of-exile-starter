#!/usr/bin/env bash
# Runs once from /docker-entrypoint-initdb.d on first start of an empty MariaDB data directory.
# Creates the least-privilege runtime and backup users; the migration user comes from
# MARIADB_USER/MARIADB_PASSWORD. See docs/superpowers/specs/2026-12-06-production-readiness-design.md.
set -euo pipefail

for var in MARIADB_ROOT_PASSWORD MARIADB_DATABASE DATABASE_USER DATABASE_PASSWORD BACKUP_DB_USER BACKUP_DB_PASSWORD; do
  if [ -z "${!var:-}" ]; then
    echo "10-runtime-user.sh: $var must be set and non-empty" >&2
    exit 1
  fi
done

# Escapes a value for a single-quoted SQL string literal.
sql_string() {
  printf '%s' "$1" | sed -e 's/\\/\\\\/g' -e "s/'/''/g"
}

# Escapes a value for a backtick-quoted SQL identifier.
sql_identifier() {
  # shellcheck disable=SC2016 # backticks are literal SQL identifier quotes
  printf '%s' "$1" | sed -e 's/`/``/g'
}

db="\`$(sql_identifier "$MARIADB_DATABASE")\`.*"
app_user="'$(sql_string "$DATABASE_USER")'@'%'"
backup_user="'$(sql_string "$BACKUP_DB_USER")'@'%'"

MYSQL_PWD="$MARIADB_ROOT_PASSWORD" mariadb -uroot <<SQL
CREATE USER ${app_user} IDENTIFIED BY '$(sql_string "$DATABASE_PASSWORD")';
GRANT SELECT, INSERT, UPDATE, DELETE ON ${db} TO ${app_user};
CREATE USER ${backup_user} IDENTIFIED BY '$(sql_string "$BACKUP_DB_PASSWORD")';
GRANT SELECT, LOCK TABLES, SHOW VIEW, EVENT, TRIGGER ON ${db} TO ${backup_user};
FLUSH PRIVILEGES;
SQL
