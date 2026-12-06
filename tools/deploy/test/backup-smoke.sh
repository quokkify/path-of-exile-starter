#!/usr/bin/env bash
# Smoke test for backup.sh against the production compose stack and a throwaway MinIO.
#
# Needs docker compose, rclone, sha256sum and a filled .env in DEPLOY_DIR (BACKUP_DB_* and
# MARIADB_* values). Brings up mariadb and applies the migrations; leaves that stack running.
#
# Environment:
#   DEPLOY_DIR            directory with compose.prod.yml, .env and backup.sh (default: tools/deploy)
#   MINIO_ENDPOINT        S3 endpoint as seen by rclone (default: http://127.0.0.1:9000)
#   SMOKE_APP_VERSION     image tag used to start the stack (.env may leave APP_VERSION empty)
#   SMOKE_MINIO_PORT      host port published by test/minio-compose.yml (default: 9000)
set -euo pipefail

TEST_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DEPLOY_DIR="${DEPLOY_DIR:-$(dirname "$TEST_DIR")}"
export SMOKE_MINIO_PORT="${SMOKE_MINIO_PORT:-9000}"
MINIO_ENDPOINT="${MINIO_ENDPOINT:-http://127.0.0.1:${SMOKE_MINIO_PORT}}"
MINIO_BUCKET="poe-backup-smoke"
MINIO_ACCESS_KEY="smoke-test-only"
MINIO_SECRET_KEY="smoke-test-only-password"

WORK="$(mktemp -d "${TMPDIR:-/tmp}/backup-smoke.XXXXXX")"
export RCLONE_CONFIG="$WORK/rclone.conf"
export BACKUP_RCLONE_REMOTE="poecrypt"
export BACKUP_RCLONE_PATH="mariadb"

minio() { docker compose -f "$TEST_DIR/minio-compose.yml" "$@"; }
prod() { docker compose -f "$DEPLOY_DIR/compose.prod.yml" --env-file "$DEPLOY_DIR/.env" "$@"; }
# .env may leave APP_VERSION empty (backup.sh must cope); starting the stack needs an image tag.
prod_up() { APP_VERSION="${SMOKE_APP_VERSION:?set SMOKE_APP_VERSION to a locally available image tag}" prod "$@"; }

cleanup() {
  minio down -v >/dev/null 2>&1 || true
  rm -r -f -- "${WORK:?}"
}
trap cleanup EXIT

failures=0
pass() { echo "PASS $1"; }
fail() {
  echo "FAIL $1: $2" >&2
  failures=$((failures + 1))
}

count_dumps() { find "$1" -maxdepth 1 -name 'mariadb-*.sql.gz' | wc -l | tr -d ' '; }

wait_for_minio() {
  for _ in $(seq 1 60); do
    if rclone lsd poes3: >/dev/null 2>&1; then return 0; fi
    sleep 1
  done
  echo "MinIO did not become ready" >&2
  return 1
}

write_rclone_config() {
  cat >"$RCLONE_CONFIG" <<CONF
[poes3]
type = s3
provider = Minio
access_key_id = $MINIO_ACCESS_KEY
secret_access_key = $MINIO_SECRET_KEY
endpoint = $MINIO_ENDPOINT
region = us-east-1

[poecrypt]
type = crypt
remote = poes3:$MINIO_BUCKET
password = $(rclone obscure smoke-test-password)
password2 = $(rclone obscure smoke-test-salt)
CONF
}

# run_backup <backup dir> [backup.sh args]; other settings come from the environment.
run_backup() { BACKUP_DIR="$1" "$DEPLOY_DIR/backup.sh" "${@:2}"; }

happyPath() {
  local dir="$WORK/happy" out rc=0 sidecar raw_files obj
  mkdir -p "$dir"
  out="$(run_backup "$dir" 2>&1)" || rc=$?
  if [ "$rc" -ne 0 ]; then
    fail happyPath "backup.sh exited $rc: $out"
    return
  fi
  if [ "$(count_dumps "$dir")" != 1 ]; then
    fail happyPath "expected 1 dump, found $(count_dumps "$dir")"
    return
  fi
  sidecar="$(find "$dir" -maxdepth 1 -name 'mariadb-*.sql.gz.sha256')"
  if [ -z "$sidecar" ] || ! (cd "$dir" && sha256sum -c "$(basename "$sidecar")" >/dev/null); then
    fail happyPath "missing or invalid .sha256"
    return
  fi
  if [ ! -f "$dir/last-success" ]; then
    fail happyPath "last-success not written"
    return
  fi
  if ! gzip -dc "$dir"/mariadb-*.sql.gz | grep -q 'CREATE TABLE'; then
    fail happyPath "local dump has no CREATE TABLE (nothing was dumped)"
    return
  fi
  raw_files="$(rclone lsf -R "poes3:$MINIO_BUCKET" 2>/dev/null | grep -v '/$' || true)"
  if [ -z "$raw_files" ]; then
    fail happyPath "no object in MinIO"
    return
  fi
  while IFS= read -r obj; do
    if rclone cat "poes3:$MINIO_BUCKET/$obj" | grep -aq 'CREATE TABLE'; then
      fail happyPath "object $obj contains plaintext"
      return
    fi
  done <<<"$raw_files"
  pass happyPath
}

remoteDown() {
  local dir="$WORK/down" before after rc=0 first_dump
  mkdir -p "$dir"
  if ! run_backup "$dir" >"$WORK/down.out" 2>&1; then # one good dump first
    fail remoteDown "initial backup failed: $(cat "$WORK/down.out")"
    return
  fi
  first_dump="$(find "$dir" -maxdepth 1 -name 'mariadb-*.sql.gz' | head -n 1)"
  sleep 1 # timestamps have one-second resolution
  before="$(count_dumps "$dir")"
  minio stop >/dev/null
  BACKUP_LOCAL_RETENTION_DAYS=0 run_backup "$dir" >"$WORK/down.out" 2>&1 || rc=$?
  after="$(count_dumps "$dir")"
  minio start >/dev/null
  wait_for_minio
  if [ "$rc" -eq 0 ]; then
    fail remoteDown "backup.sh succeeded with the remote down"
    return
  fi
  # Retention 0 would prune the old dump if it ran before the failed upload; the new local dump stays.
  if [ ! -e "$first_dump" ] || [ "$after" -ne $((before + 1)) ]; then
    fail remoteDown "expected $first_dump to survive and one new local dump (had $before, now $after)"
    return
  fi
  pass remoteDown
}

retentionKeepsNewest() {
  local dir="$WORK/retention" rc=0 left ts
  mkdir -p "$dir"
  for ts in 20200101T000000Z 20200102T000000Z; do
    echo old >"$dir/mariadb-$ts.sql.gz"
    echo old >"$dir/mariadb-$ts.sql.gz.sha256"
    touch -t 202001010000 "$dir/mariadb-$ts.sql.gz" "$dir/mariadb-$ts.sql.gz.sha256"
  done
  BACKUP_LOCAL_RETENTION_DAYS=0 run_backup "$dir" >"$WORK/ret.out" 2>&1 || rc=$?
  if [ "$rc" -ne 0 ]; then
    fail retentionKeepsNewest "backup.sh exited $rc: $(cat "$WORK/ret.out")"
    return
  fi
  left="$(find "$dir" -maxdepth 1 -name 'mariadb-*.sql.gz')"
  if [ "$(count_dumps "$dir")" != 1 ] || [[ "$left" == *2020* ]]; then
    fail retentionKeepsNewest "expected only the new dump, found: $left"
    return
  fi
  if [ -n "$(find "$dir" -maxdepth 1 -name '*2020*')" ]; then
    fail retentionKeepsNewest "old .sha256 sidecars were not pruned"
    return
  fi
  if ! gzip -t "$left"; then
    fail retentionKeepsNewest "surviving dump is not valid"
    return
  fi
  pass retentionKeepsNewest
}

localOnly() {
  local dir="$WORK/local" before_objects after_objects before_success rc=0
  mkdir -p "$dir"
  if ! run_backup "$dir" >"$WORK/local.out" 2>&1; then
    fail localOnly "initial backup failed: $(cat "$WORK/local.out")"
    return
  fi
  sleep 1
  before_objects="$(rclone lsf -R "poes3:$MINIO_BUCKET" | wc -l | tr -d ' ')"
  before_success="$(cat "$dir/last-success")"
  run_backup "$dir" --local-only >"$WORK/local.out" 2>&1 || rc=$?
  after_objects="$(rclone lsf -R "poes3:$MINIO_BUCKET" | wc -l | tr -d ' ')"
  if [ "$rc" -ne 0 ]; then
    fail localOnly "backup.sh --local-only exited $rc: $(cat "$WORK/local.out")"
    return
  fi
  if [ "$after_objects" != "$before_objects" ]; then
    fail localOnly "remote objects changed from $before_objects to $after_objects"
    return
  fi
  if [ "$(cat "$dir/last-success")" != "$before_success" ]; then
    fail localOnly "last-success was modified"
    return
  fi
  if [ ! -f "$dir/last-local-success" ]; then
    fail localOnly "last-local-success not written"
    return
  fi
  pass localOnly
}

failedDump() {
  local dir="$WORK/faildump" rc=0
  mkdir -p "$dir"
  BACKUP_DB_PASSWORD=wrong-password run_backup "$dir" >"$WORK/fail.out" 2>&1 || rc=$?
  if [ "$rc" -eq 0 ]; then
    fail failedDump "backup.sh succeeded with a wrong password"
    return
  fi
  if [ -n "$(find "$dir" -maxdepth 1 \( -name '*.partial' -o -name 'mariadb-*.sql.gz*' \))" ]; then
    fail failedDump "dump or partial left behind: $(ls "$dir")"
    return
  fi
  pass failedDump
}

corruptDumpDetected() {
  local dump size
  dump="$(find "$WORK/happy" -maxdepth 1 -name 'mariadb-*.sql.gz' | head -n 1)"
  if [ -z "$dump" ]; then
    fail corruptDumpDetected "no dump to corrupt (happyPath failed?)"
    return
  fi
  size="$(wc -c <"$dump" | tr -d ' ')"
  head -c "$((size / 2))" "$dump" >"$WORK/truncated.sql.gz"
  if gzip -t "$WORK/truncated.sql.gz" 2>/dev/null; then
    fail corruptDumpDetected "gzip -t accepted a truncated dump"
    return
  fi
  pass corruptDumpDetected
}

prod_up up -d --wait mariadb >/dev/null
prod_up run --rm migrations >/dev/null
write_rclone_config
minio up -d >/dev/null 2>&1
wait_for_minio
rclone mkdir "poes3:$MINIO_BUCKET"

happyPath
remoteDown
retentionKeepsNewest
localOnly
failedDump
corruptDumpDetected

if [ "$failures" -ne 0 ]; then
  echo "$failures case(s) failed" >&2
  exit 1
fi
echo "all cases passed"
