# ci-kit onboarding

This repository is managed by [`quokkify/ci-kit`](https://github.com/quokkify/ci-kit) at `v4.5.2`. This file is toolkit-owned: `ci-kit update` rewrites it, so keep project notes elsewhere.

## Modules

ci-kit is installed as a set of modules. Every module has its own Copier answers file, `.copier-answers.<module>.yml`, and a declaration, `.ci/modules/<module>.yml`. A module owns the files it renders: they are replaced on every update, so change them in ci-kit, not here. Starter files (`README.md`, `.github/pull_request_template.md`, and the starters of other modules) are written once and then belong to the project.

`core` is always installed. It owns the `Validate` workflow, the template update workflow `.github/workflows/copier-update.yml`, the `PR contract` check `.github/workflows/pr-contract.yml`, and this guide. The other modules, the files each one renders, and their questions are listed in [`docs/modules.md`](https://github.com/quokkify/ci-kit/blob/v4.5.2/docs/modules.md).

## Pull request titles and release notes

Release notes are built from merged pull requests: their title, their labels and three body sections. Nothing else in a PR is published.

- The type decides who sees the change. `feat`, `fix`, `perf` and `revert` are listed for users; every other type (`deps`, `chore`, `ci`, `test`, `build`, `docs`, `style`, `refactor`) goes under a collapsed "Internal changes" list. The label `release-notes: internal` moves a `feat` or `fix` that only maintainers notice there too.
- The title is the headline: `type(scope): summary`, at most 72 characters. Describe what the user notices, not the files or functions you changed.
- `## Release note` is one paragraph of at most 300 characters for someone who only reads release notes: what they can do now, or what was broken and how it showed, plus the input, flag or step to use. It is required for `feat`, `perf` and breaking PRs and encouraged for `fix`. When the title already says everything, add the label `release-notes: title-only`.
- `## Usage example` (optional, `feat`) is one short fenced snippet users can copy.
- A breaking change (`!` in the title) needs `## Migration` with the numbered steps users must take. It is shown first, in a warning box, and is not repeated elsewhere.
- Everything else in the body (`## Description`, test plans, tables) is for reviewers.
- To change a published note, edit the merged PR's title, body or labels; the open release PR is regenerated on the next push to the default branch. Do not edit the release PR body. With `release_flow: branch`, the notes of an open release are regenerated as [Fix before release](#fix-before-release) describes.

Projects created before v4.3.0 still have the old pull request template (`## Description`, `## Release notes`, `## Highlight`, ...), because `.github/pull_request_template.md` is written once and never updated. Their PRs keep working: the release-notes helper and the `PR contract` check accept `## Release notes` and `## Highlight` in place of `## Release note`. To switch to the current sections, replace `.github/pull_request_template.md` with the template from the latest release: `gh api -H 'Accept: application/vnd.github.raw' "repos/quokkify/ci-kit/contents/modules/core/template/.github/pull_request_template.md.jinja?ref=$TOOLKIT_REF" > .github/pull_request_template.md` (`TOOLKIT_REF` is set in the update steps below), then re-apply any local edits.

The `PR contract` check reads only the PR event: it re-runs when the title, body or labels change, skips PRs opened by bots (GitHub Apps), and prints the exact section to add. It reports problems as warnings until the toolkit switches it to `enforce`.

## Releasing

This chapter applies when the `release` module answers `release_flow: branch`. With `release-please` (the default), releases are Release Please pull requests on the default branch.

Work lands on `dev`. A release is a branch `release/X.Y.Z` cut from `dev` and merged into `main` with a merge commit; `main` always holds the last release. One release is cut from `dev` at a time.

### One-time setup

Before the release answers say `release_flow: branch`, the repository needs these: the branches `dev` and `main` exist and `dev` is the default branch; merge commits, squash merges and auto-merge are allowed, rebase merges are not, and merged branches are deleted; the rulesets `ci-kit/flow/dev`, `ci-kit/flow/main`, `ci-kit/flow/release` and `ci-kit/flow/tags` are active, with `Release guard / verify` a required check on `main`; the directory `.github/release-please/` is removed, because Copier does not delete it. ci-kit's maintainers run `scripts/migrate_release_flow.py` from a ci-kit checkout: it creates `dev`, writes the rulesets and the merge settings, makes `dev` the default branch and retargets open pull requests to it. Removing `.github/release-please/` and merging the flow pull request are the maintainer's own steps; the script reports them as pending. `ci-kit release doctor --repository OWNER/REPOSITORY`, installed as in [Check the installation](#check-the-installation), reports what is still missing. It reads GitHub with your `gh` login, which must be able to edit the repository's rulesets (an administrator); otherwise the ruleset checks read `unknown`.

`create-release-branch`, `refresh-release-branch`, `tag-release` and `back-merge` act as a GitHub App, so that their pushes and pull requests start workflows. Install the App on this repository with `Contents`, `Pull requests` and `Workflows` read and write, then store its Client ID (shown on the App's settings page) as the organization variable `RELEASE_APP_CLIENT_ID` and its private key as the organization secret `RELEASE_APP_PRIVATE_KEY`, both granted to this repository.

### Normal release

1. Run the `Release` workflow from `dev`; only a run from `dev` cuts a release. Its inputs: `bump` (`auto`, `patch`, `minor` or `major`; `auto` derives the bump from the commit types), `version` (an exact `X.Y.Z` that overrides `bump`) and `dry-run`. On a new repository, start with `dry-run: true`: the run writes the version, the commit list and the notes to the job summary and changes nothing.

   ```bash
   gh workflow run release.yml --ref dev -f bump=auto -f dry-run=true
   ```

2. The `create-release-branch` job pushes `release/X.Y.Z` with the commit `chore(release): X.Y.Z` (the new `CHANGELOG.md` section and the version files) and opens the pull request `Release X.Y.Z` into `main`, with the notes in its body.
3. Review the notes. When `Release guard` and the required checks are green, merge the pull request with a merge commit.
4. The push to `main` does the rest. `tag-release` tags the merge commit `vX.Y.Z` and creates the GitHub Release `vX.Y.Z` from the `CHANGELOG.md` section. `publish` runs the repository's own publish workflow when the `release` module names one in `release_publish_workflow`. `back-merge` opens `Back-merge release X.Y.Z` from `back-merge/vX.Y.Z` into `dev` and merges it with a merge commit, automatically: it arms auto-merge, or, when the repository has auto-merge switched off, merges the pull request itself once its checks pass. The job waits up to 45 minutes for the merge. With auto-merge off, nothing merges the pull request after the job ends: when its checks take longer than the wait, re-run the back-merge job once they are green.

The next release can be cut once the back-merge has merged.

### Fix before release

The version of an open release never changes. To ship a fix in it, squash-merge the fix pull request into `dev` first, then cherry-pick its squash commit (`<sha>`) onto the release branch and push:

```bash
git fetch origin
git switch release/1.3.0
git cherry-pick -x <sha>
git push origin release/1.3.0
```

The push starts `refresh-release-branch`, which re-renders the notes, commits them as `chore(release): refresh X.Y.Z` and updates the notes block of the release pull request; ticked checklist items stay ticked. A cherry-picked `feat` does not raise the version.

The subject prefix `chore(release):` is reserved on release branches: a push whose newest commit starts with it starts no refresh, so `Release guard` then fails until the `Release` workflow is run on the branch. Give your own commits another subject.

To fix a notes entry, edit the source pull request's title or body, then run the `Release` workflow on the release branch; on a release branch the run refreshes the notes and ignores the `bump` and `version` inputs. A dry run (`dry-run: true`) on a release branch runs nothing:

```bash
gh workflow run release.yml --ref release/1.3.0
```

### Cancel

Close the release pull request and delete `release/X.Y.Z`. The next cut computes the same version.

```bash
gh pr close <number> --delete-branch
```

### Hotfix

A hotfix releases the next patch version straight from `main`:

1. Create the branch `release/X.Y.(Z+1)` from `main`, for example after `v1.2.0`:

   ```bash
   git fetch origin
   git switch -c release/1.2.1 origin/main
   ```

2. Commit the fix on it with a conventional subject (`fix: ...`) and push. `refresh-release-branch` writes the notes and opens the pull request `Release 1.2.1`.
3. Merge it with a merge commit, as in a normal release.

With a release already open, release the hotfix first. Then merge `origin/main` into the open `release/X.Y.Z` and push: GitHub shows the release pull request as out of date until the branch contains `main`, and `Release guard` checks the same at the next push to the release branch. On a `CHANGELOG.md` conflict keep both sections; the refresh puts the open release's section back on top and renders it against the new last release.

```bash
git switch release/1.3.0
git merge origin/main
git push origin release/1.3.0
```

### Roll forward

Never move or delete a release tag: `vX.Y.Z` names one released commit for every consumer. To undo a change, release a hotfix that reverts it (`git revert <sha>` on the hotfix branch).

### Pull request bodies

A merged pull request's body stays a release input until its release is merged; after the cut it no longer changes the version. A `BEGIN_COMMIT_OVERRIDE` block in it replaces the message of the commit that pull request merged, also when the block is added after the merge; the block is read only when `BEGIN_COMMIT_OVERRIDE` and `END_COMMIT_OVERRIDE` each stand alone on a line. The override decides the version bump, but the notes entry still comes from the pull request's title and body, so a patch release can list an entry under New after an override. Every applied override prints a `::notice::` line in the job log naming the commit and the pull request. A `BEGIN_NESTED_COMMIT` marker inside the block, or a begin line without its end line, added late stops the cut, and the refresh of an open release, until the body is edited.

### When a job fails

The toolkit's jobs are safe to re-run. The message names the cause; a re-run fixes only a transient failure (a GitHub API error, a cancelled run).

<!-- prettier-ignore -->
| Job | Failure leaves | Recovery | Code |
|---|---|---|---|
| `create-release-branch` | nothing: the run was not started from `dev` | Run the `Release` workflow from `dev`. | [`CIK-REL-001`](https://github.com/quokkify/ci-kit/blob/v4.5.2/docs/errors/CIK-REL-001.md) |
| `create-release-branch` | nothing: another `release/*` branch is open, or a released one was not deleted | Finish or cancel that release, or delete the released branch, then run again. | [`CIK-REL-002`](https://github.com/quokkify/ci-kit/blob/v4.5.2/docs/errors/CIK-REL-002.md) |
| `create-release-branch` | nothing: `main` is not an ancestor of `dev`, the last back-merge is pending | Merge the back-merge pull request the message links to, or re-run the back-merge job of the last release, or else create `back-merge/vX.Y.Z` at `origin/main`, add an empty commit `chore(release): back-merge X.Y.Z` (a branch at the release commit inherits the green checks of the push to `main`, so its pull request would merge before its own checks ran), push, and open the pull request from the branch; then run again. | [`CIK-REL-003`](https://github.com/quokkify/ci-kit/blob/v4.5.2/docs/errors/CIK-REL-003.md) |
| `create-release-branch` | nothing: the computed or given version is already tagged | Run again with `version` set to an untagged version greater than the last release. | [`CIK-REL-004`](https://github.com/quokkify/ci-kit/blob/v4.5.2/docs/errors/CIK-REL-004.md) |
| `create-release-branch` | nothing: no commit since the last release is breaking or of a release type; the run exits with code 3 and is red | Nothing needs releasing. To release anyway, run again with `bump` set to `patch`, `minor` or `major`. | none |
| any job that mints the App token | the job's work: `Mint release token` failed because the organization variable `RELEASE_APP_CLIENT_ID` is empty or not granted to this repository | Store the App's Client ID in `RELEASE_APP_CLIENT_ID`, grant it to this repository (see One-time setup), then re-run the job. | none |
| `create-release-branch` after the push | `release/X.Y.Z` with its release commit, no pull request | Re-run the job; it resumes at the pull request step. Or delete the branch to cancel. | none |
| `refresh-release-branch` | stale notes on the branch; `Release guard` blocks the merge | Re-run the job, or run the `Release` workflow on the release branch. | none |
| `refresh-release-branch` | nothing: the branch is not `release/X.Y.Z`, or its version is not greater than the last release | Move the work to a branch `release/X.Y.Z` with an unreleased version and delete the wrong one; when the last release already has this version or a later one, close the pull request and delete the branch. | [`CIK-REL-005`](https://github.com/quokkify/ci-kit/blob/v4.5.2/docs/errors/CIK-REL-005.md) |
| `refresh-release-branch` | nothing: the branch names a released version | Close its pull request, delete the branch, and release the changes under an unreleased version. | [`CIK-REL-004`](https://github.com/quokkify/ci-kit/blob/v4.5.2/docs/errors/CIK-REL-004.md) |
| `Release guard` | pull request not mergeable: its head is not a `release/X.Y.Z` branch of this repository | Change the pull request's base to `dev`. | [`CIK-REL-006`](https://github.com/quokkify/ci-kit/blob/v4.5.2/docs/errors/CIK-REL-006.md) |
| `Release guard` | pull request not mergeable: its version is not greater than the last release | Close the pull request and delete the branch, or move the work to a branch with an unreleased version. | [`CIK-REL-005`](https://github.com/quokkify/ci-kit/blob/v4.5.2/docs/errors/CIK-REL-005.md) |
| `Release guard` | pull request not mergeable: its version is already tagged | Close the pull request, delete the branch, and release the changes under an unreleased version. | [`CIK-REL-004`](https://github.com/quokkify/ci-kit/blob/v4.5.2/docs/errors/CIK-REL-004.md) |
| `Release guard` | pull request not mergeable: the branch does not contain `main` | Merge `origin/main` into the branch and push. | [`CIK-REL-007`](https://github.com/quokkify/ci-kit/blob/v4.5.2/docs/errors/CIK-REL-007.md) |
| `Release guard` | pull request not mergeable: notes or version files are out of date | Run the `Release` workflow on `<head_ref>`, the release branch the message names; fix an unreadable version file on the branch first. | [`CIK-REL-008`](https://github.com/quokkify/ci-kit/blob/v4.5.2/docs/errors/CIK-REL-008.md) |
| `tag-release` | merged, untagged, or tagged without a GitHub Release | Re-run the job; a tag already at the merge commit is accepted. | none |
| `tag-release` | merged, untagged: the merge brings in a release commit, but no merged pull request into `main` from this repository has it as its merge commit | Re-run the job when GitHub's pull request list lagged behind the merge. Otherwise release the merged state as the next patch through a hotfix. | none |
| `tag-release` | merged, untagged: `vX.Y.Z` already points at another commit | Do not move the tag. Release the merged changes as the next patch through a hotfix. | [`CIK-REL-009`](https://github.com/quokkify/ci-kit/blob/v4.5.2/docs/errors/CIK-REL-009.md) |
| `tag-release` | merged, untagged: `CHANGELOG.md` has no section of the version on top | Release the merged changes as the next patch through a hotfix, and make `Release guard / verify` a required check on `main`. | [`CIK-REL-010`](https://github.com/quokkify/ci-kit/blob/v4.5.2/docs/errors/CIK-REL-010.md) |
| `tag-release` | merged, untagged: the merge commit's tree differs from the reviewed branch | Compare the merge commit with the release branch, then release the merged state as the next patch through a hotfix. | [`CIK-REL-011`](https://github.com/quokkify/ci-kit/blob/v4.5.2/docs/errors/CIK-REL-011.md) |
| `publish` | tag and GitHub Release, artifact missing; back-merge not started | Re-run the failed job; the back-merge follows. If it can never succeed, release the next patch through a hotfix. Never move or reuse the tag. | none |
| `back-merge` | released; `dev` lacks the release, and the next cut stops with `CIK-REL-003` | Re-run the job. | none |
| `back-merge` | as above: `back-merge/vX.Y.Z` exists without the release commit | Check what the branch holds, keep any commits that matter elsewhere, delete it and re-run the job. | [`CIK-REL-012`](https://github.com/quokkify/ci-kit/blob/v4.5.2/docs/errors/CIK-REL-012.md) |
| `back-merge` | as above: the back-merge pull request conflicts with `dev` | Merge `origin/dev` into `back-merge/vX.Y.Z`, resolve, push; the pull request carries the steps. With `auto-merge stays armed` it then merges itself; with `auto-merge is not armed`, re-run the job after the push. | [`CIK-REL-013`](https://github.com/quokkify/ci-kit/blob/v4.5.2/docs/errors/CIK-REL-013.md) |
| `back-merge` | as above: the pull request was not merged within the wait, or was closed | Open: fix its red checks by pushing to `back-merge/vX.Y.Z`, or wait; with `auto-merge stays armed` it merges itself, with `auto-merge is not armed` remove the cause the message names and re-run the job. Closed: reopen it, or re-run the job. | [`CIK-REL-014`](https://github.com/quokkify/ci-kit/blob/v4.5.2/docs/errors/CIK-REL-014.md) |
| `back-merge` | as above: the pull request was squash- or rebase-merged | Re-run the job; it opens a new pull request that merges with a merge commit. | [`CIK-REL-015`](https://github.com/quokkify/ci-kit/blob/v4.5.2/docs/errors/CIK-REL-015.md) |

## Check the installation

```bash
pip install "git+https://github.com/quokkify/ci-kit@v4.5.2"
ci-kit doctor --repo .
```

`ci-kit doctor` reports missing or conflicting answers files, invalid module declarations, and files that differ from the template render. Each finding names an error code with a runbook in [`docs/errors/`](https://github.com/quokkify/ci-kit/tree/v4.5.2/docs/errors).

## Update to a newer toolkit release

Run the `Update project template` workflow; it updates every module to the latest release and pushes a branch for review. GitHub does not let the workflow's own token push changes to `.github/workflows/`, and most updates change them, so add a `TEMPLATE_UPDATE_TOKEN` repository secret: a fine-grained personal access token with an expiry date, for this repository only, with `Contents` and `Workflows` read and write. Only the workflow's `push` job, which runs no template code, receives it. Setting the token has a trade-off. Unlike a push with the workflow's own token, a push with it starts `on: push` workflows on the update branch before review ([GitHub docs](https://docs.github.com/en/actions/how-tos/write-workflows/choose-when-workflows-run/trigger-a-workflow#triggering-a-workflow-from-a-workflow)). Keep workflows that use secrets behind `branches: [<default branch>]` filters or protected environments, or leave the token unset and update by hand when workflow files change. Without it, an update that changes workflow files stops with [`CIK-CORE-031`](https://github.com/quokkify/ci-kit/blob/v4.5.2/docs/errors/CIK-CORE-031.md) before pushing. Public Quokkify repositories also receive updates from the ci-kit fleet automation and do not need the secret. To update by hand:

```bash
git switch "$(gh repo view --json defaultBranchRef --jq .defaultBranchRef.name)" && git pull --ff-only
export TOOLKIT_REF="$(gh release view --repo quokkify/ci-kit --json tagName --jq .tagName)"
git switch -c "chore/update-ci-kit-${TOOLKIT_REF}"
pip install "git+https://github.com/quokkify/ci-kit@${TOOLKIT_REF}"
ci-kit update --repo . --to "$TOOLKIT_REF"
git push -u origin HEAD
gh pr create --fill
```

`ci-kit update` commits one update per module and stops on the first Copier conflict.

## Add a module

```bash
copier copy --trust --vcs-ref v4.5.2 -a .copier-answers.<module>.yml -d module=<module> gh:quokkify/ci-kit .
```

Change a module's answers by re-running `copier update -a .copier-answers.<module>.yml --data <question>=<value>`. Question names and allowed values are defined in [`copier.yml`](https://github.com/quokkify/ci-kit/blob/v4.5.2/copier.yml).
