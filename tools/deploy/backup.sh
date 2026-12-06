#!/usr/bin/env bash
# Nightly MariaDB backup: dump, verify, upload encrypted off-site, prune, record success.
#
# Usage: backup.sh [--local-only]
#   --local-only   skip the off-site upload and remote retention (used by deploy.sh).
#
# Reads .env next to this script; variables already set in the environment win over .env.
# See docs/superpowers/specs/2026-12-06-production-readiness-design.md (PR 3, item 2).
set -euo pipefail
umask 077

cd "$(dirname "${BASH_SOURCE[0]}")"

log() { echo "$(date -u +%FT%TZ) backup: $*"; }
die() {
  echo "$(date -u +%FT%TZ) backup: ERROR: $*" >&2
  exit 1
}

local_only=0
for arg in "$@"; do
  case "$arg" in
    --local-only) local_only=1 ;;
    *) die "unknown argument: $arg (usage: backup.sh [--local-only])" ;;
  esac
done

[ -f .env ] || die ".env not found next to the script"

# Loads KEY=VALUE lines without executing them; the environment takes precedence.
while IFS= read -r line || [ -n "$line" ]; do
  case "$line" in '' | '#'*) continue ;; esac
  key="${line%%=*}"
  value="${line#*=}"
  [[ "$key" =~ ^[A-Za-z_][A-Za-z0-9_]*$ ]] || continue
  case "$value" in
    \"*\") value="${value#\"}"; value="${value%\"}" ;;
    \'*\') value="${value#\'}"; value="${value%\'}" ;;
  esac
  if [ -z "${!key+x}" ]; then export "$key=$value"; fi
done <.env

BACKUP_LOCAL_RETENTION_DAYS="${BACKUP_LOCAL_RETENTION_DAYS:-14}"
BACKUP_REMOTE_RETENTION_DAYS="${BACKUP_REMOTE_RETENTION_DAYS:-30}"
MARIADB_DATABASE="${MARIADB_DATABASE:-mariadb}"

required="BACKUP_DB_USER BACKUP_DB_PASSWORD BACKUP_DIR"
if [ "$local_only" -eq 0 ]; then
  required="$required BACKUP_RCLONE_REMOTE BACKUP_RCLONE_PATH"
fi
for var in $required; do
  [ -n "${!var:-}" ] || die "$var must be set and non-empty (.env)"
done
for var in BACKUP_LOCAL_RETENTION_DAYS BACKUP_REMOTE_RETENTION_DAYS; do
  [[ "${!var}" =~ ^[0-9]+$ ]] || die "$var must be a non-negative integer"
done

command -v docker >/dev/null || die "docker not found"
command -v sha256sum >/dev/null || die "sha256sum not found"
if [ "$local_only" -eq 0 ]; then
  command -v rclone >/dev/null || die "rclone not found (install it on the host, or use --local-only)"
fi

# Bounded retries keep an unreachable remote from stalling the run for tens of minutes.
rclone_opts=(--retries 2 --low-level-retries 3 --contimeout 30s)

# compose.prod.yml requires APP_VERSION for the whole file, but exec does not depend on the tag.
if [ -z "${APP_VERSION:-}" ]; then
  APP_VERSION="$(cat .deployed-version 2>/dev/null || true)"
fi
export APP_VERSION="${APP_VERSION:-unset}"

compose() { docker compose -f compose.prod.yml --env-file .env "$@"; }

mkdir -p "$BACKUP_DIR"

command -v flock >/dev/null || die "flock not found"
exec 9>"$BACKUP_DIR/.backup.lock"
flock -n 9 || die "another backup is running"

timestamp="$(date -u +%Y%m%dT%H%M%SZ)"
name="mariadb-${timestamp}.sql.gz"
final="$BACKUP_DIR/$name"
partial="$final.partial"
sidecar_partial="$final.sha256.partial"

cleanup_partials() { rm -f -- "$partial" "$sidecar_partial"; }
trap cleanup_partials EXIT

[ ! -e "$final" ] || die "$name already exists; wait a second and retry"
# noclobber: never write into a partial that another run created.
(set -C; : >"$partial") || die "$name.partial already exists"

# Stale partials from a crashed run; recent ones may belong to a run still in progress.
find "$BACKUP_DIR" -maxdepth 1 -name 'mariadb-*.partial' -mmin +1440 -exec rm -f -- {} +

# 1. Disk check: free space must cover twice the size of the last dump.
last_dump=""
for candidate in "$BACKUP_DIR"/mariadb-*.sql.gz; do
  [ -e "$candidate" ] && last_dump="$candidate"
done
if [ -n "$last_dump" ]; then
  needed_kb=$(($(wc -c <"$last_dump") * 2 / 1024 + 1))
  available_kb="$(df -Pk "$BACKUP_DIR" | awk 'NR == 2 { print $4 }')"
  [[ "$available_kb" =~ ^[0-9]+$ ]] || die "cannot read free disk space of $BACKUP_DIR"
  if [ "$available_kb" -lt "$needed_kb" ]; then
    die "not enough free disk space in $BACKUP_DIR: ${available_kb} KB free, ${needed_kb} KB needed (twice the last dump)"
  fi
fi

# 2. Dump as the backup user. The password travels through the environment of the docker client
# (-e MYSQL_PWD without a value), never through a command-line argument.
# --routines is left out on purpose: it needs privileges on mysql.proc that the backup user lacks.
log "dumping database $MARIADB_DATABASE"
MYSQL_PWD="$BACKUP_DB_PASSWORD" compose exec -T -e MYSQL_PWD mariadb \
  mariadb-dump --user="$BACKUP_DB_USER" --single-transaction --events --hex-blob \
  --default-character-set=utf8mb4 --databases "$MARIADB_DATABASE" |
  gzip >"$partial" || die "mariadb-dump failed (is the mariadb container up, and are the backup credentials right?)"

# 3. Verify, checksum, then publish under the final name (sidecar first, so a dump never lacks one).
gzip -t "$partial" || die "dump failed gzip verification"
gzip -dc "$partial" | tail -n 1 | grep -q '^-- Dump completed' || die "dump has no completion trailer"
checksum="$(sha256sum "$partial" | awk '{ print $1 }')"
printf '%s  %s\n' "$checksum" "$name" >"$sidecar_partial"
mv -- "$sidecar_partial" "$final.sha256"
mv -- "$partial" "$final"
log "wrote $final"

# 4. Off-site copy through the crypt remote, then verify it.
if [ "$local_only" -eq 0 ]; then
  remote="${BACKUP_RCLONE_REMOTE}:${BACKUP_RCLONE_PATH}"
  log "uploading to $remote"
  rclone copy "${rclone_opts[@]}" "$BACKUP_DIR" "$remote" --include "$name" --include "$name.sha256" ||
    die "rclone copy to $remote failed; local dumps are kept"
  rclone cryptcheck "${rclone_opts[@]}" "$BACKUP_DIR" "$remote" --include "$name" --include "$name.sha256" ||
    die "rclone cryptcheck against $remote failed; local dumps are kept"
fi

# 5. Retention, only after the new dump is verified (and uploaded). The new dump is never pruned.
log "pruning local dumps older than $BACKUP_LOCAL_RETENTION_DAYS days"
find "$BACKUP_DIR" -maxdepth 1 -name 'mariadb-*.sql.gz' ! -name "$name" \
  -mmin +"$((BACKUP_LOCAL_RETENTION_DAYS * 1440))" -print |
  while IFS= read -r old; do
    rm -f -- "$old" "$old.sha256"
  done
if [ "$local_only" -eq 0 ]; then
  rclone delete "${rclone_opts[@]}" "$remote" --min-age "${BACKUP_REMOTE_RETENTION_DAYS}d" \
    --include 'mariadb-*.sql.gz' --include 'mariadb-*.sql.gz.sha256' ||
    die "remote retention on $remote failed"
fi

# 6. Record success. Local-only runs (pre-deploy) must not reset the off-site dead-man's switch.
if [ "$local_only" -eq 1 ]; then
  date -u +%Y-%m-%dT%H:%M:%SZ >"$BACKUP_DIR/last-local-success"
else
  date -u +%Y-%m-%dT%H:%M:%SZ >"$BACKUP_DIR/last-success"
  if [ -n "${BACKUP_HEARTBEAT_URL:-}" ]; then
    # Not fatal: the backup itself succeeded, and a missed ping makes the monitor alert anyway.
    # The URL goes through stdin (-K -), not argv, because it often embeds a secret ping key.
    curl -fsS --max-time 30 -o /dev/null -K - <<<"url = \"$BACKUP_HEARTBEAT_URL\"" || log "WARNING: heartbeat ping failed"
  fi
fi
log "done"
