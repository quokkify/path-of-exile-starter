# Branch release flow for Path of Exile Starter

**Goal:** the project releases through `dev → release/X.Y.Z → main`, pushes the three service images as `vX.Y.Z` from the release run, and pushes them as `dev` after every green `Tests` run for a push to `dev`.

**Spec:** `docs/superpowers/specs/2026-12-07-dev-main-release-flow-design.md` in `quokkify/ci-kit`, section 5.3 "Publish contract for consumers". The consumer reference is the "Releasing" chapter of `docs/ci-kit.md`.

## Constraints

- Repository settings, rulesets and the default branch (`dev`) are already migrated; this change touches files only.
- Rendered files (`.github/workflows/release.yml`, `.ci/modules/release.yml`, `.copier-answers.release.yml`) come from Copier at `v4.6.0`, never from hand edits. Answers: `release_flow: branch`, `release_bump_minor_pre_major: true`, `release_types: [feat, fix, deps, docs, perf, refactor, revert]` (the visible sections of the old Release Please configuration), no version files (the old configuration had none), `release_publish_workflow: .github/workflows/images.yml`, `release_publish_permissions: {contents: read, packages: write}` (the most any job of `images.yml` needs).
- `:dev` pushes never create or move a `vX.Y.Z` image tag, and releases never move `:dev`.

## What changes

1. **Render** the branch flow; `.github/release-please/` is deleted.
2. **`images.yml`** on the contract. A `resolve` job derives `channel`, `version`, `tag`, `image-tag` and `ref`: a release call (detected by `inputs.version`), a manual run with a `vX.Y.Z` tag, or a `workflow_run` of `Tests` that is a green push run of this repository's `dev` whose commit is still the tip of `dev` (anything else ends with a notice and publishes nothing). The `publish` job (one concurrency group per tag and one for `:dev`, never cancelling) checks the identity (tag `v<version>` on the checked-out commit, commit on `main`, the commit has `tools/docker/Dockerfile.migrations`), builds the jars, checks again that a `:dev` commit is still the tip of `dev`, and pushes the three images exactly as before.
3. **Tests:** `tools/scripts/ci/test_images_workflow.sh` runs the shell of the resolve, identity and tip-of-dev steps against a throwaway repository with a stubbed `gh`; the `workflow scripts / Test` job of `Tests` runs it and `Validation pipeline complete` requires it.
4. **Other workflows:** `test.yml` already runs for every pull request and for pushes to `dev` and `main`; `docs.yml` keeps publishing from `main`, so the site shows the released documentation.
5. **Docs:** `docs/guides/deployment.md` (release flow, `:dev`, recovery from a partial publish) and `tools/deploy/.env.example`.

## Verification

- `ci-kit plan --repo .` prints no `CIK-` error; `ci-kit release cut --dry-run` on `dev` continues from `v0.3.0`, not from the legacy `v1.0.0`.
- `tools/scripts/ci/test_images_workflow.sh`, with a mutation check: disabling any guard makes it fail.
- `actionlint` and `shellcheck`.

## After merge

1. Watch the first green `Tests` run on `dev`: `Images` pushes the three `:dev` images.
2. Cut the first release from the Actions tab (`Release`, bump `auto`), merge `Release 0.3.1` (or whatever it computes), and check that `publish` pushes `vX.Y.Z` and the back-merge into `dev` merges.
3. The legacy tag `v1.0.0` stops `cut` only when the computed version reaches it; the owner decides then (spec section 8).
