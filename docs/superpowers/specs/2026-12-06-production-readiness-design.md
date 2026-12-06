# Production readiness for a single VPS — design

Date: 2026-12-06
Status: approved by owner (2026-12-06); revised the same day after reviewing the issue backlog
(see "Related issues")

## Intent

`path-of-exile-starter` has only ever run on the owner's laptop, exposed to Telegram through
ngrok. The owner now wants it running permanently on their own VPS. This is the first server
deployment: there is no existing production database and no user data to migrate.

The work makes the project safe and operable on that server: nothing reachable from the internet
except the Telegram webhook behind TLS, no default credentials, no silent fake data, a repeatable
way to ship a tagged version, and backups that survive the loss of the VPS.

## Target environment (owner-provided facts)

- One VPS, 4 GB RAM, shared with other services.
- Caddy already runs on the host as a systemd service and terminates TLS.
- Domain `quokkify.dev`; the bot gets a subdomain (placeholder in this doc: `poe.quokkify.dev`).
- Updates are shipped manually: the owner runs a script on the server with a release tag.
- Backups: daily local dumps with rotation plus an off-site copy in S3-compatible storage.

## Goals

1. Only Caddy listens on public interfaces. The webhook binds to `127.0.0.1`; the aggregator and
   MariaDB publish no host ports at all.
2. The webhook accepts updates only from Telegram (secret token check).
3. No credential is hardcoded in code, migrations, or committed config; every secret comes from a
   server-side `.env`.
4. Production never serves MockServer data; a failing upstream is visible as an error, not as fake
   prices.
5. A failure to register the webhook stops the service at startup instead of leaving a "healthy"
   bot that receives nothing.
6. A release tag produces versioned container images in GHCR; the server runs exactly those images.
7. Deploy and rollback are one command each; a database dump is taken before every deploy.
8. Daily backups exist locally and off-site (encrypted, checksummed), and the restore procedure has
   been executed and timed once.
9. The local development loop (`docker compose up` with ngrok and mock-server) keeps working.
10. Migrations run as a schema-owning user; the applications run as a user that can only read and
    write rows.

## Related issues

| Issue | Covered here | Closes? |
| --- | --- | --- |
| #144 MariaDB backup | all of it: schedule, encrypted off-site copy, checksums, safe retention, failure signalling, RPO/RTO, timed restore drill | Yes, after the owner's go-live restore drill |
| #958 VPS hardening | items 1–5 (secrets, split DB users, prod compose, CI images, deploy/rollback, limits, restart, log rotation), timeouts from item 6 | No: retry/backoff/Retry-After, errors masked as empty data, honest readiness, overlapping sync, graceful shutdown stay open. Update its checklist |
| #1064 webhook | items 1–2 (secret token, checked registration with timeout, no token/secret/full update in logs) and the body-size limit from item 5 | No: `update_id` idempotency stays open. Update its checklist |
| #1062 roadmap | stage 1 progress | No (tracker) |

`#1063`, `#1065`, `#1066` are not addressed; the aggregator health change stays inside the existing
endpoint so that #1066 can later align it with Actuator.

Exception to #958's forward-only rule: `V1_1__grant_access.sql` is rewritten (see PR 1). No
production database exists yet, and the original statement resets the `root` password to `root`
on every fresh database, so it cannot be kept.

## Non-goals

- Authentication on the aggregator HTTP API: it becomes internal-only instead.
- Automatic deployment from CI, high availability, more than one server, Kubernetes.
- A metrics/observability stack (Prometheus, Grafana, log shipping).
- Renaming the database (`mariadb`) or restructuring migrations beyond `V1_1`.
- New bot features from `docs/ROADMAP.md`.

## Anti-goals

- Any secret, server IP, or machine path committed to the (public) repository.
- Breaking the existing local ngrok workflow or the CI `Tests` pipeline.
- Editing template-managed files (from `ci-kit` via copier) in ways the next `copier update` would
  overwrite.

## Current state (verified in code)

| Area | Today | Where |
| --- | --- | --- |
| Webhook auth | `POST /` deserializes and handles any payload | `modules/spring-telegram-webhook/.../controller/WebhookController.java:29` |
| Webhook registration | `setWebhook` fired with `.subscribe()`, errors dropped; no `secret_token` | `.../service/WebhookService.java:12-27`, `.../config/AppSpringConfig.java:26` |
| DB credentials | `root`/`root` hardcoded in both `application.yaml`; `GRANT ALL ON *.* TO 'root'@'%'` | `modules/*/src/main/resources/application.yaml`, `tools/environment/migrations/V1_1__grant_access.sql` |
| Ports | override publishes `3306`, `8080`, `5050`, `1080`, `4040` on all interfaces | `tools/docker/docker-compose.override.yml` |
| Dev-only services | `ngrok` in the base compose file without a profile | `tools/docker/docker-compose.yml` |
| Restart policy | only MariaDB has `restart: always` | `tools/docker/docker-compose.yml` |
| Mock fallback | `*_USE_MOCK_SERVER_AS_FALLBACK` defaults to `true` (Java and compose) | `NinjaConfiguration.java`, `PathOfExileConfiguration.java`, override |
| HTTP timeouts | `HttpClient.create()` with no timeouts | `shared/api/.../AbstractWebClientService.java:121` |
| Aggregator health | only the startup flag; `TODO` left in place | `modules/spring-webflux-aggregator/.../HealthCheckController.java:23` |
| Swallowed errors | `catch (...) ignored` | `MessageAnswerService.java:71`, `UserDao.java:95` |
| Image | runs as root, no container-aware heap sizing | `tools/docker/Dockerfile` |
| MariaDB | `11.2.6`, a short-term release that is out of support | `tools/docker/docker-compose.yml` |
| Releases | `release-please` via ci-kit reusable workflow (`release.yml`, template-managed); nothing publishes images | `.github/workflows/release.yml` |

Configuration is read two ways: Spring properties (`application.yaml`) and `owner` interfaces
(`system:env` plus optional `classpath:local_resources/*.properties`). Both must take secrets from
environment variables.

Dependency: branch `feat/q4j-testing-ci` (webhook health endpoint, reactive startup fix, CI image
build from runner jars) is not merged yet. The three PRs target `main` after it merges; PR 1 may
be prepared on top of it, but is rebased onto `main` before review.

Releases: release-please (`release-type: simple`, `include-component-in-tag: false`) produces
tags `vX.Y.Z`; the manifest is at `0.2.0` and `v0.2.0` is the latest release. A stray older tag
`v1.0.0` also exists (2026-09-23) and is ignored by this work. The first production version is
the next release cut after these PRs merge.

Tests: no unit test starts a Spring context, so new required settings affect only the running
services. CI starts them with `docker-compose.yml` + `docker-compose.override.yml` +
`docker-compose.ci.yml` from `.github/workflows/test.yml`, which is project-owned (the copier bot
only bumps ci-kit refs in it). CI runners start with no database volume, so changed migration
checksums and the MariaDB version change only affect developers' local volumes.

## Approaches

| Option | Trade-off | Decision |
| --- | --- | --- |
| **A. One design, three sequential PRs by layer** (code → packaging → operations) | Each PR is small, reviewable, and useful alone; PR 1 also improves local dev. Needs ordering. | **Chosen by the owner.** |
| B. One large PR | Fewer branches, but mixes Java, Docker, CI and shell in one diff; hard to review or revert in part. | Rejected. |
| C. Deployment config in a separate private ops repository | Keeps server details out of the public repo, but nothing secret lives in the config and it adds a second place to maintain. | Rejected. |

Deployment mechanism options considered: manual pull by tag (**chosen by the owner**), CI
auto-deploy over SSH (rejected: an SSH key to the server in a public repo's secrets), building on
the server (rejected: slow, memory-hungry Gradle build on a shared 4 GB host).

## Design

### PR 1 — Application hardening (code)

1. **Webhook secret token.**
   - New required setting `TELEGRAM_BOT_SECRET_TOKEN` in `BotConfiguration`.
   - `WebhookService` sends it as `secret_token` in `setWebhook`.
   - `WebhookController` compares the `X-Telegram-Bot-Api-Secret-Token` header to it in constant
     time (`MessageDigest.isEqual`) before deserializing; mismatch or absence returns `401` and
     logs a warning without the payload.
   - The dev override supplies a fixed development value so the ngrok loop keeps working.
2. **Fail-fast webhook registration.** `setWebhook` runs blocking at startup with a bounded
   timeout, checks the HTTP status and the Telegram `ok` field, logs the Telegram `description`
   on failure (never the token or the URL containing it), and throws so the application does not
   start. Also fixes `AppSpringConfig.setWebhook()` returning `null` as a `Runnable`.
3. **Database credentials from the environment, two users.**
   - Both `application.yaml` files use `${DATABASE_USER}` / `${DATABASE_PASSWORD}` with no
     defaults, so a missing value fails startup.
   - Migration user: created by the MariaDB image from `MARIADB_USER`/`MARIADB_PASSWORD`, with all
     privileges on the `mariadb` database only. Flyway runs as this user.
   - Runtime user: created on first database start by an init script
     `tools/deploy/initdb/10-runtime-user.sh` (mounted into `/docker-entrypoint-initdb.d` by both
     the dev override and the prod compose), from `DATABASE_USER`/`DATABASE_PASSWORD`, with
     `SELECT, INSERT, UPDATE, DELETE` on `mariadb.*` only. Hibernate `ddl-auto: validate` needs
     nothing more. The same script creates the backup user (`BACKUP_DB_USER`/`BACKUP_DB_PASSWORD`,
     grants in PR 3).
   - Init scripts run only on an empty volume; changing a password later is an `ALTER USER` step
     in the runbook.
   - `V1_1__grant_access.sql` is reduced to a no-op statement (kept so the version sequence is
     unchanged). Existing local databases fail Flyway validation on the changed checksum; the
     documented fix is `docker compose down -v`, which also covers the MariaDB 11.2 → 11.4 change
     in PR 2. Acceptable because no production data exists.
   - `MARIADB_ROOT_PASSWORD` stays required by the image but is never used by the application.
4. **Mock fallback off by default.** `@DefaultValue("false")` for both
   `*_USE_MOCK_SERVER_AS_FALLBACK`; the dev override sets them to `true` explicitly. MockServer
   classes stay on the classpath (`shared/api` depends on them) but are inert in production.
5. **Outbound HTTP timeouts.** `AbstractWebClientService` and the Telegram/aggregator clients in
   the webhook module get a connect timeout and a response timeout, configurable via env
   (defaults: connect 5 s, response 30 s).
6. **Aggregator health.** `/health/ping` returns `503` until startup loading finishes (as today)
   and also when a trivial DB query fails. The `TODO` is removed.
7. **Swallowed exceptions.** The two `catch ... ignored` sites log at `warn` with context, keeping
   their current fallback behavior.
8. **Webhook input limits and logging (#1064 item 5, partly).** Request bodies above 256 KB are
   rejected with `413` before deserialization. The controller no longer logs the full `Update`
   (today `log.warn(..., update)`); it logs the update id and type only.
9. **Dev and CI config follow the new required settings.** `docker-compose.override.yml` and the
   CI compose path provide `DATABASE_USER`, `DATABASE_PASSWORD`, `MARIADB_*`, and
   `TELEGRAM_BOT_SECRET_TOKEN` development values.
10. **CI webhook registration goes to MockServer.** With fail-fast registration, the CI webhook
    container (no real bot token) would no longer start. `docker-compose.ci.yml` sets
    `TELEGRAM_BASE_URL` to the mock-server and a dummy token, and a new expectation under
    `tools/environment/mock/expectations/telegram/` answers `setWebhook` with
    `{"ok":true,"result":true}`. The `Tests` workflow already starts mock-server with profile
    `mock`.

Acceptance: unit tests for the secret-token check (valid, wrong, missing header) and for
fail-fast registration (non-2xx, `ok:false`, timeout); the existing `Tests` workflow is green;
local `docker compose up` with ngrok still delivers a message end to end.

### PR 2 — Packaging and image publishing

1. **Dockerfile.**
   - The runtime stage runs as a dedicated non-root user.
   - Default `JAVA_TOOL_OPTIONS` uses `-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError`
     instead of fixed `-Xmx`, so an OOM restarts the container instead of leaving a broken JVM;
     the dev override keeps its existing variable so local behavior can still be tuned.
   - A root `.dockerignore` keeps `.git`, `**/local_resources/` and `*.env` out of the build
     context (#958 item 1). It must not exclude `modules/*/build/libs/app.jar`, which the
     `prebuilt` stage copies.
2. **MariaDB LTS.** Move to the 11.4 LTS line, pinned by digest like the other images (Renovate
   keeps it current).
3. **Migrations image.** A small image `FROM flyway/flyway` with
   `tools/environment/migrations` copied in, so the server needs no repository checkout and the
   migrations are versioned with the application.
4. **Production compose: `tools/deploy/compose.prod.yml`** (standalone, not layered on the dev
   files).
   - Services: `mariadb`, `migrations`, `spring-webflux-aggregator`, `spring-telegram-webhook`.
     No ngrok, no mock-server.
   - Images: `ghcr.io/quokkify/path-of-exile-starter/<service>:${APP_VERSION}`.
   - Ports: only `127.0.0.1:5050:5050` on the webhook.
   - `restart: unless-stopped` on long-running services.
   - Memory limits: aggregator 1 GB, webhook 512 MB, MariaDB 512 MB (with
     `innodb_buffer_pool_size` sized to fit). The limits are env-overridable. PR 2 measures the
     aggregator's peak during the full startup load against real upstreams; if it gets
     OOM-killed or spends heavy time in GC at 1 GB, its limit goes to 1.5 GB and the webhook stays at
     512 MB.
   - MariaDB data in a named volume (`mariadb_data`); dumps go to a host directory, not the volume.
   - Log rotation: `json-file` with `max-size: 10m`, `max-file: 3`.
   - Healthchecks and `depends_on` conditions as in the dev compose.
   - All values from `.env`.
5. **`tools/deploy/.env.example`.** Every variable with a comment, no real values.
6. **Image publishing workflow (project-owned, new file).**
   - Builds the aggregator, webhook and migrations images from runner-built jars (same approach
     as `Tests`), for `linux/amd64` and `linux/arm64`, and pushes them to GHCR tagged with the
     release version.
   - Constraint: `release.yml` is template-managed, and tags created by release-please with
     `GITHUB_TOKEN` do not trigger `push: tags` workflows. The new workflow therefore runs on
     `workflow_run` of `Release Please` and publishes only when a release tag points at that
     run's head commit, plus `workflow_dispatch` with a tag input for re-publishing.
   - GHCR packages start private on first push; the owner makes them public once (runbook step),
     after which the server pulls without credentials.
   - `workflow_dispatch` can also publish from an existing tag (for example `v0.2.0`), which is
     how PR 2 is verified without cutting a new release.

Acceptance: the workflow publishes images for an existing tag via `workflow_dispatch`; with a filled
`.env`, `docker compose -f tools/deploy/compose.prod.yml up -d --wait` on a clean machine comes up
healthy; `docker compose ps` shows only `127.0.0.1:5050` bound; containers run as non-root.

### PR 3 — Operations

1. **`tools/deploy/deploy.sh <tag>`.** Validates the tag format, takes a pre-deploy dump (via the
   backup script, local only), sets `APP_VERSION`, runs `pull` then `up -d --wait`, and prints
   the resulting service status. Rollback is the same command with the previous tag.
   Migrations are forward-only: rolling back across a release that added a migration means
   restoring the pre-deploy dump, which the runbook spells out.
2. **`tools/deploy/backup.sh`** (runs on the host; closes #144).
   - Targets: RPO 24 h (daily run), RTO 30 min, measured in the restore drill. Retention 14 daily
     dumps locally, 30 off-site.
   - Before dumping, check free disk space against the size of the last dump times two; fail if
     short.
   - `mariadb-dump --single-transaction` through `docker compose exec`, run as a dedicated backup
     user created by the same init script (`SELECT, LOCK TABLES, SHOW VIEW, EVENT, TRIGGER` on
     `mariadb.*`). Its password is in `.env` and reaches the client through an option file or
     environment variable, never a command-line argument.
   - gzip into a temporary file, verify with `gzip -t`, write a `.sha256` next to it, then rename
     into the timestamped final name. A partial dump never looks complete.
   - Off-site copy with `rclone` installed on the host, through a `crypt` remote wrapping the S3
     remote, so copies are encrypted outside the VPS. Both remotes and the crypt keys live in the
     host's `rclone.conf`. The runbook tells the owner to store the crypt passwords outside the
     VPS, because losing them makes the off-site copies unreadable. `.env` holds only the remote
     and path names. After upload, `rclone cryptcheck` verifies the copy.
   - Retention prunes only after a new dump has been created, verified and uploaded, and never
     removes the newest verified dump.
   - Any failure exits non-zero with a clear message. On success, the script writes a
     `last-success` timestamp file and, if `BACKUP_HEARTBEAT_URL` is set, pings it (any free
     dead-man's-switch service; optional, nothing paid is set up). Run daily from cron with
     output to a log file.
3. **Caddy snippet.** A ready-to-paste site block in the runbook that proxies only `POST /` and
   `GET /health/ping` to `127.0.0.1:5050` and answers `404` for everything else. The health
   response is `ok`/`starting` and reveals nothing else.
4. **Runbook: `docs/guides/deployment.md`.**
   - First-time server setup: firewall allowing 22/80/443, Docker, directory layout, `.env`
     creation with generated secrets, Caddy block, first deploy, cron entry.
   - Deploy, rollback, restore from a dump (local and off-site), rotating the bot token and the
     secret token.
   - A one-time restore drill.
   - Recommended external uptime check on `https://poe.quokkify.dev/health/ping`.
5. **Project status.** After the first successful production deploy, a follow-up PR updates
   `.github/project-status.yml` (`current_release`, `known_gaps`).
6. **Restore drill in the runbook.** Restore the latest off-site dump into a scratch database
   container (never the production one); check the Flyway schema version and row counts of
   `users` and `leagues` against production; record the measured time and dump size in the
   runbook. Also cover the failure cases: a corrupt dump fails `gzip -t`/checksum, and an
   unreachable remote makes `backup.sh` exit non-zero.
7. **Issue bookkeeping** (after each PR merges, with the owner's go-ahead): tick the covered
   checklist items in #958 and #1064 and link the PRs; close #144 after the go-live restore drill.

Acceptance for merging PR 3 (done by the builder, locally): `deploy.sh` deploys, re-deploys and
rolls back between two published tags on a local Docker host; `backup.sh` produces a dump and
uploads it to a local S3 stand-in (MinIO) through rclone; a restore into a scratch database
succeeds; the runbook commands are the ones that were run.

Go-live (done by the owner on the VPS, after PR 3 merges): follow the runbook end to end; the bot
answers in Telegram through the real subdomain; a backup appears locally and in the remote; the
restore drill succeeds. Then the project-status follow-up PR.

## Calls made by the designer (owner to check)

- Secret token and DB credentials are required with no defaults; the app refuses to start without
  them.
- `V1_1` becomes a no-op instead of being deleted; local databases are recreated once.
- Three DB users: migration (schema owner), runtime (row access only) and backup (read-only dump
  rights), all scoped to the `mariadb` database (owner chose the split).
- RPO 24 h, RTO 30 min, retention 14 local / 30 off-site, encryption with rclone `crypt`.
- Body limit 256 KB on the webhook.
- Images for amd64 and arm64, because the VPS architecture was not stated.
- Memory limits 1 GB / 512 MB / 512 MB, measured in PR 2, with a 1.5 GB fallback for the aggregator.
- Timeouts: connect 5 s, response 30 s.
- Subdomain `poe.quokkify.dev` is a placeholder; the real one is set only in `.env` and Caddy.
- Caddy exposes only `POST /` and `GET /health/ping`.
- Backups run on the host; rclone credentials live in the host's `rclone.conf`.
- PR 3 merges after local verification; the VPS go-live and the project-status update follow.

## Left to the builder

- Exact env variable names for timeouts and backup settings.
- How the release tag is detected in the publishing workflow (tag format comes from the
  release-please config).
- The trivial DB query used by the aggregator health check.
- Test layout for the new unit tests, following the module's existing conventions.
