#!/usr/bin/env bash
# Deploys a released image tag, or rolls back to an earlier one.
#
# Usage: deploy.sh vX.Y.Z
#   deploy:   ./deploy.sh v1.2.3
#   rollback: ./deploy.sh "$(cat .deployed-version.previous)"
#
# Run from the directory that holds this script, compose.prod.yml and a filled .env.
# Steps: local backup (skipped on the first deploy) -> pull -> up -d --wait -> record the tag.
#
# State files next to the script:
#   .deployed-version           the tag that last came up healthy; written only after
#                               `up -d --wait` succeeded, so a failed deploy leaves it untouched.
#   .deployed-version.previous  the tag that was deployed before it; updated only when the tag
#                               actually changes, so re-deploying the same tag keeps the rollback target.
#
# A failed backup aborts the deploy before anything is pulled or restarted.
# If `up -d --wait` fails, the stack may be partly on the new tag: re-run with the tag in
# .deployed-version to roll back. Rolling back does not undo database migrations.
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")"

log() { echo "deploy: $*"; }
die() {
  echo "deploy: ERROR: $*" >&2
  exit 1
}

usage="usage: deploy.sh vX.Y.Z (for example v1.2.3); rollback: ./deploy.sh \"\$(cat .deployed-version.previous)\""

[ "$#" -eq 1 ] || die "$usage"
tag="$1"
[[ "$tag" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]] || die "invalid tag '$tag'; $usage"

[ -f .env ] || die ".env not found next to the script"
command -v docker >/dev/null || die "docker not found"

# APP_VERSION goes into every compose call explicitly, so it never depends on .env or the caller's environment.
compose() { APP_VERSION="$tag" docker compose -f compose.prod.yml --env-file .env "$@"; }

current=""
if [ -f .deployed-version ]; then
  current="$(cat .deployed-version)"
fi

running="$(compose ps --status running --services)" || die "cannot query the compose project"
if grep -qx mariadb <<<"$running"; then
  log "taking a local backup before the deploy"
  APP_VERSION="${current:-$tag}" ./backup.sh --local-only || die "backup failed; aborting the deploy, nothing was pulled or restarted"
else
  log "mariadb is not running (first deploy); skipping the backup"
fi

log "pulling images for $tag"
compose pull || die "pull failed for $tag; nothing was restarted and .deployed-version is unchanged"

log "starting $tag"
if ! compose up -d --wait; then
  compose ps || true
  die "up failed for $tag; .deployed-version is unchanged (${current:-none}). Roll back with: ./deploy.sh \"${current:-<previous tag>}\""
fi

if [ -n "$current" ] && [ "$current" != "$tag" ]; then
  printf '%s\n' "$current" >.deployed-version.previous
fi
printf '%s\n' "$tag" >.deployed-version

log "deployed $tag"
compose ps
