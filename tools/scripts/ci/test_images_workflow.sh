#!/usr/bin/env bash
# Runs the shell of the resolve, identity and tip-of-dev steps of .github/workflows/images.yml
# against a throwaway repository and a stubbed gh. Needs bash, git and awk only.
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
WORKFLOW="$ROOT/.github/workflows/images.yml"
WORK="$(mktemp -d "${TMPDIR:-/tmp}/images-workflow.XXXXXX")" || exit 1
trap 'rm -rf "$WORK"' EXIT HUP INT TERM
fails=0

# Prints the body of the `run: |` block of the step with the given name.
step_script() {
  awk -v name="$1" '
    $0 ~ "^ *- name: " name "$" { found = 1; next }
    found && !body && /^ *- name: / { exit }
    found && !body && /^ *run: \|$/ { body = 1; indent = index($0, "r") + 1; next }
    body {
      if ($0 ~ /^ *$/) { print ""; next }
      if (index($0, substr("                                        ", 1, indent)) != 1) { exit }
      print substr($0, indent + 1)
    }
  ' "$WORKFLOW"
}

step_script 'Resolve channel, version and commit' >"$WORK/resolve.sh"
step_script 'Verify publication identity' >"$WORK/identity.sh"
step_script 'Check that the commit is still the tip of dev' >"$WORK/gate.sh"
for script in resolve.sh identity.sh gate.sh; do
  if [[ ! -s "$WORK/$script" ]]; then
    echo "FAIL: cannot extract $script from $WORKFLOW" >&2
    exit 1
  fi
done

expect() {
  local name="$1" want="$2" got="$3"
  if [[ "$want" != "$got" ]]; then
    echo "FAIL: $name (want exit $want, got $got)" >&2
    sed 's/^/  /' "$WORK/log" >&2
    fails=$((fails + 1))
  else
    echo "ok: $name"
  fi
}

expect_output() {
  local name="$1" want="$2"
  if ! grep -Fxq "$want" "$WORK/output"; then
    echo "FAIL: $name (no line '$want' in the step output)" >&2
    sed 's/^/  /' "$WORK/output" >&2
    fails=$((fails + 1))
  else
    echo "ok: $name"
  fi
}

# The throwaway repository: an old tag from before image publishing, main with the tagged release and
# one untagged commit after it, dev one commit ahead of the release, and a feature commit that never
# reached main carrying a stray tag.
REPO="$WORK/repo"
mkdir -p "$REPO" "$WORK/bin"
cd "$REPO" || exit 1
git init -q -b main . || exit 1
git config user.email ci@example.com
git config user.name ci
git config commit.gpgsign false
git config tag.gpgsign false
echo old >README.md
git add README.md && git commit -q -m "feat: before images"
git tag v1.0.0
old_sha="$(git rev-parse HEAD)"
mkdir -p tools/docker
echo "FROM scratch" >tools/docker/Dockerfile.migrations
git add tools && git commit -q -m "chore(release): 0.4.0"
git tag v0.4.0
release_sha="$(git rev-parse HEAD)"
git tag v0.4.1
git switch -q -c dev
echo work >dev.txt
git add dev.txt && git commit -q -m "feat: work on dev"
dev_sha="$(git rev-parse HEAD)"
git switch -q -c feature main
echo stray >stray.txt
git add stray.txt && git commit -q -m "chore: stray"
git tag v9.9.9
stray_sha="$(git rev-parse HEAD)"
git switch -q main
echo next >next.txt
git add next.txt && git commit -q -m "fix: after the release"
main_next_sha="$(git rev-parse HEAD)"
git update-ref refs/remotes/origin/main "$main_next_sha"

# gh answers the tip of dev, or GH_TIP when set.
cat >"$WORK/bin/gh" <<EOF
#!/bin/sh
echo "\${GH_TIP:-$dev_sha}"
EOF
chmod +x "$WORK/bin/gh"

# Arguments are NAME=value overrides of the step environment.
resolve() {
  : >"$WORK/output"
  env PATH="$WORK/bin:$PATH" GITHUB_OUTPUT="$WORK/output" GITHUB_REPOSITORY=quokkify/path-of-exile-starter \
    EVENT_NAME=push INPUT_VERSION= INPUT_TAG= INPUT_SHA= \
    RUN_CONCLUSION= RUN_EVENT= RUN_BRANCH= RUN_REPOSITORY= RUN_SHA= GH_TIP= \
    "$@" bash "$WORK/resolve.sh" >"$WORK/log" 2>&1
}

# Arguments: commit to check out, channel, version, tag, image tag, ref.
identity() {
  : >"$WORK/output"
  git -C "$REPO" checkout -q --detach "$1" || return 99
  (cd "$REPO" && env GITHUB_OUTPUT="$WORK/output" CHANNEL="$2" VERSION="$3" TAG="$4" IMAGE_TAG="$5" REF="$6" \
    bash "$WORK/identity.sh" >"$WORK/log" 2>&1)
}

# Arguments are NAME=value overrides of the step environment.
gate() {
  : >"$WORK/output"
  env PATH="$WORK/bin:$PATH" GITHUB_OUTPUT="$WORK/output" GITHUB_REPOSITORY=quokkify/path-of-exile-starter \
    GH_TIP= "$@" bash "$WORK/gate.sh" >"$WORK/log" 2>&1
}

# resolve: release call from the Release workflow
resolve INPUT_VERSION=0.4.0 INPUT_TAG=v0.4.0 INPUT_SHA="$release_sha"; expect "release call resolves" 0 $?
expect_output "release call is the release channel" "channel=release"
expect_output "release call pushes the vX.Y.Z image tag" "image-tag=v0.4.0"
expect_output "release call checks out the given commit" "ref=$release_sha"
resolve INPUT_VERSION=0.4.0 INPUT_TAG=v0.4.1 INPUT_SHA="$release_sha"; expect "release call with a tag for another version fails" 1 $?
for version in 0.4 01.4.0 0.4.0-rc.1 v0.4.0; do
  resolve INPUT_VERSION="$version" INPUT_TAG="v$version" INPUT_SHA="$release_sha"
  expect "release call with malformed version '$version' fails" 1 $?
done
resolve INPUT_VERSION=0.4.0 INPUT_TAG=v0.4.0 INPUT_SHA=main; expect "release call without a full SHA fails" 1 $?

# resolve: manual run
resolve EVENT_NAME=workflow_dispatch INPUT_TAG=v0.4.0; expect "dispatch with a release tag resolves" 0 $?
expect_output "dispatch is the release channel" "channel=release"
expect_output "dispatch checks out the tag" "ref=refs/tags/v0.4.0"
expect_output "dispatch pushes the vX.Y.Z image tag" "image-tag=v0.4.0"
for tag in 0.4.0 v0.4 v0.4.0-rc.1 v01.4.0 dev ''; do
  resolve EVENT_NAME=workflow_dispatch INPUT_TAG="$tag"; expect "dispatch with malformed tag '$tag' fails" 1 $?
done

# resolve: :dev after Tests
dev_run() {
  resolve EVENT_NAME=workflow_run RUN_CONCLUSION=success RUN_EVENT=push RUN_BRANCH=dev \
    RUN_REPOSITORY=quokkify/path-of-exile-starter RUN_SHA="$dev_sha" "$@"
}
dev_run; expect "green push run of Tests on the dev tip resolves" 0 $?
expect_output ":dev channel" "channel=dev"
expect_output ":dev image tag" "image-tag=dev"
expect_output ":dev has no release tag" "tag="
expect_output ":dev commit" "ref=$dev_sha"
for case in "RUN_BRANCH=main:a run on another branch" "RUN_CONCLUSION=failure:a failed run" \
  "RUN_CONCLUSION=cancelled:a cancelled run" "RUN_EVENT=pull_request:a pull request run" \
  "RUN_EVENT=workflow_dispatch:a manual run" "RUN_REPOSITORY=someone/path-of-exile-starter:a run of a fork" \
  "GH_TIP=$release_sha:a run of a stale dev commit"; do
  dev_run "${case%%:*}"; expect "${case#*:} exits cleanly" 0 $?
  expect_output "${case#*:} publishes nothing" "channel="
  if grep -q '^::notice::No :dev images published' "$WORK/log"; then
    echo "ok: ${case#*:} says why"
  else
    echo "FAIL: ${case#*:} printed no notice" >&2
    fails=$((fails + 1))
  fi
done
resolve EVENT_NAME=schedule; expect "unexpected event fails" 1 $?

# identity
identity "$release_sha" release 0.4.0 v0.4.0 v0.4.0 "$release_sha"; expect "release on main passes" 0 $?
expect_output "release revision is the tagged commit" "revision=$release_sha"
identity v0.4.0 release 0.4.0 v0.4.0 v0.4.0 refs/tags/v0.4.0; expect "dispatch of a tag on main passes" 0 $?
identity "$release_sha" release 0.4.0 v0.4.1 v0.4.1 "$release_sha"; expect "tag that does not match the version fails" 1 $?
identity "$release_sha" release 0.4.0 v0.4.0 dev "$release_sha"; expect "release that would move :dev fails" 1 $?
identity "$release_sha" release 0.4 v0.4 v0.4 "$release_sha"; expect "malformed release version fails" 1 $?
identity "$main_next_sha" release 0.4.0 v0.4.0 v0.4.0 "$main_next_sha"; expect "tag on another commit of main fails" 1 $?
identity "$stray_sha" release 9.9.9 v9.9.9 v9.9.9 "$stray_sha"; expect "tag on a commit that is not on main fails" 1 $?
identity "$old_sha" release 1.0.0 v1.0.0 v1.0.0 "$old_sha"; expect "tag older than image publishing fails" 1 $?
identity "$release_sha" release 0.4.2 v0.4.2 v0.4.2 "$release_sha"; expect "missing tag fails" 1 $?
identity "$release_sha" release 0.4.0 v0.4.0 v0.4.0 "$dev_sha"; expect "checkout that is not the requested commit fails" 1 $?
identity "$dev_sha" dev dev "" dev "$dev_sha"; expect ":dev passes" 0 $?
expect_output ":dev revision is the dev commit" "revision=$dev_sha"
identity "$dev_sha" dev dev "" v0.4.0 "$dev_sha"; expect ":dev that would move a release tag fails" 1 $?
identity "$dev_sha" dev dev v0.4.0 dev "$dev_sha"; expect ":dev with a release tag fails" 1 $?
identity "$dev_sha" dev 0.4.0 "" dev "$dev_sha"; expect ":dev with a release version fails" 1 $?
identity "$dev_sha" other dev "" dev "$dev_sha"; expect "unknown channel fails" 1 $?

# tip of dev right before the first push
gate CHANNEL=dev REVISION="$dev_sha"; expect ":dev of the dev tip passes the gate" 0 $?
expect_output ":dev of the dev tip pushes" "push=true"
gate CHANNEL=dev REVISION="$dev_sha" GH_TIP="$stray_sha"; expect ":dev overtaken while queued exits cleanly" 0 $?
expect_output ":dev overtaken while queued pushes nothing" "push=false"
gate CHANNEL=release REVISION="$release_sha" GH_TIP="$stray_sha"; expect "release ignores the tip of dev" 0 $?
expect_output "release always pushes" "push=true"

if [[ "$fails" -ne 0 ]]; then
  echo "$fails check(s) failed" >&2
  exit 1
fi
echo "all checks passed"
