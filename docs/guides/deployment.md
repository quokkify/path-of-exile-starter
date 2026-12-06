# Deploying To A VPS

This runbook takes the bot from zero to running on a single Linux VPS behind Caddy, with nightly encrypted off-site backups. It covers the first deploy, routine deploys and rollbacks, restores, the restore drill and secret rotation.

Throughout, `/opt/poe` is the example install directory, `poe.quokkify.dev` is a placeholder for your domain (it appears only in the Caddy block, `TELEGRAM_BOT_WEBHOOK` and the monitoring checks), and `<tag>` is a release tag such as `v1.2.3`.

!!! note "What was tested"
    `compose.prod.yml`, `deploy.sh` and `backup.sh` were exercised on a local Docker host (deploy, redeploy, rollback, backup with upload through rclone to a local S3 stand-in, `cryptcheck`). Steps marked **Not exercised** below use standard documented commands that were not run as part of this repository's verification; double-check them the first time.

## Prerequisites

- Linux VPS with 4 GB RAM and root or sudo access.
- Docker Engine with the Compose v2 plugin. `up --wait` is used together with a one-shot migrations service, so use Compose v2.20 or newer. (This is a recommendation: the repository's verification did not record the Compose version it ran on.)
- Caddy already installed and managed by systemd.
- `flock` (util-linux), `curl`, `sha256sum` and `gzip` on the host. These are present on common distributions.
- `rclone` on the host (see [rclone remotes](#rclone-remotes)).
- A DNS `A`/`AAAA` record for your domain pointing at the VPS.
- A Telegram bot token from @BotFather.
- An S3-compatible bucket for off-site backups, and somewhere outside the VPS (password manager) to keep the rclone crypt passwords.

The user that runs deploys and the backup cron job must be able to run `docker` (member of the `docker` group, or root) and must own the rclone configuration used by the backups.

## Directory layout

Copy `tools/deploy/` at the release tag to the server. Everything is run from that directory:

```text
/opt/poe/
├── compose.prod.yml
├── deploy.sh
├── backup.sh
├── initdb/                      MariaDB init scripts (run only on an empty volume)
├── .env                         your secrets, chmod 600 (created in first-time setup)
├── .deployed-version            created by deploy.sh: the tag that is running
├── .deployed-version.previous   created by deploy.sh: the rollback target
└── backup.log                   created by cron
```

Do not delete `.deployed-version` or `.deployed-version.previous`: they are the rollback state.

Backups are written to `BACKUP_DIR`, a separate host directory outside the database volume (this runbook uses `/var/backups/poe`).

!!! note "Not exercised"
    Copying the directory. From a checkout of the release tag on your workstation:

    ```bash
    git checkout <tag>
    rsync -a --exclude test/ tools/deploy/ user@your-server:/opt/poe/
    ```

    Repeat the same command to update the scripts for a later release. It never touches `.env` or the `.deployed-version*` files, because they do not exist in the source directory.

## First-time setup

### Firewall

Allow only SSH, HTTP and HTTPS. The webhook is published on `127.0.0.1:5050` only, and MariaDB and the aggregator publish no host ports.

!!! note "Not exercised"
    With `ufw` (adapt to your firewall of choice):

    ```bash
    sudo ufw default deny incoming
    sudo ufw default allow outgoing
    sudo ufw allow 22/tcp
    sudo ufw allow 80/tcp
    sudo ufw allow 443/tcp
    sudo ufw enable
    ```

    Docker publishes ports by editing iptables directly, bypassing `ufw` rules. That is why the compose file binds the webhook to loopback instead of relying on the firewall.

### Docker

Install Docker Engine and the Compose plugin from Docker's official instructions for your distribution, then check:

```bash
docker --version
docker compose version
```

### The `.env` file

```bash
cd /opt/poe
cp .env.example .env
chmod 600 .env
```

Generate every secret on the server and paste it into `.env`:

```bash
openssl rand -base64 32 | tr -d '/+='   # passwords: DATABASE_PASSWORD, MARIADB_ROOT_PASSWORD, MARIADB_PASSWORD, BACKUP_DB_PASSWORD
openssl rand -hex 32                    # TELEGRAM_BOT_SECRET_TOKEN
```

Fill in at least:

| Variable | Value |
| --- | --- |
| `TELEGRAM_BOT_TOKEN` | Token from @BotFather. |
| `TELEGRAM_BOT_WEBHOOK` | `https://poe.quokkify.dev/` (the webhook controller listens on `/`). |
| `TELEGRAM_BOT_SECRET_TOKEN` | A fresh `openssl rand -hex 32` value. Never reuse the development default `local-dev-secret`. |
| `DATABASE_PASSWORD`, `MARIADB_ROOT_PASSWORD`, `MARIADB_PASSWORD`, `BACKUP_DB_PASSWORD` | Four different generated passwords. |
| `BACKUP_DIR` | `/var/backups/poe` (create it, see below). |
| `BACKUP_RCLONE_REMOTE`, `BACKUP_RCLONE_PATH` | The crypt remote name and a path on it (see [rclone remotes](#rclone-remotes)). |
| `BACKUP_HEARTBEAT_URL` | Ping URL of a dead-man's-switch monitor, for example from healthchecks.io (optional but recommended). |

Rules for `.env` values, because `backup.sh` reads the file without a shell:

- One `KEY=VALUE` per line, plain values only. No inline `# comments` after a value, no `$` interpolation or variable references, no quoting needed.
- Leave `APP_VERSION` empty. `deploy.sh` passes the tag to Docker Compose itself.
- Leave `DATABASE_HOST`, `DATABASE_PORT` and `MARIADB_DATABASE` at their defaults.

Create the backup directory:

```bash
sudo install -d -o "$USER" -m 700 /var/backups/poe
```

!!! warning
    MariaDB creates its users from `.env` only when the data volume is empty (the first start). Changing a password in `.env` later does not change it in the database; see [Rotating secrets](#rotating-secrets).

### rclone remotes

Backups are encrypted on the VPS before upload: an S3 remote holds the bucket, and a `crypt` remote wraps it. `BACKUP_RCLONE_REMOTE` is the name of the crypt remote.

!!! note "Not exercised"
    Install rclone from your distribution or rclone.org, then create the two remotes interactively as the user that runs the backups:

    ```bash
    rclone config
    ```

    - Create a remote of type `s3` for your provider (for example named `poe-s3`) with the endpoint and keys of a bucket-scoped access key.
    - Create a remote of type `crypt` (for example named `poe-crypt`) whose `remote` is `poe-s3:<bucket>`, with file name encryption on, and set both passwords (password and password2).

    Then set `BACKUP_RCLONE_REMOTE=poe-crypt` and `BACKUP_RCLONE_PATH=mariadb` in `.env`.

    Store both crypt passwords outside the VPS. If they are lost together with the server, every off-site copy is unreadable. `rclone config show` prints the obscured passwords; `rclone reveal` turns them back into the plain ones if you need to record them.

    Check the remote before relying on it:

    ```bash
    rclone mkdir "poe-crypt:mariadb"
    rclone lsd "poe-crypt:"
    ```

### GHCR images

The three images are published by the `Images` workflow after a release tag (it can also be dispatched from the Actions tab with a tag):

```text
ghcr.io/quokkify/path-of-exile-starter/spring-webflux-aggregator:<tag>
ghcr.io/quokkify/path-of-exile-starter/spring-telegram-webhook:<tag>
ghcr.io/quokkify/path-of-exile-starter/migrations:<tag>
```

First time only, make the three packages public in GitHub: open each package under the organization's Packages, then Package settings, Change visibility, Public. Alternatively keep them private and run `docker login ghcr.io` on the server with a personal access token that only has `read:packages`.

Tags created before this packaging existed are refused by the workflow. If a publish run fails midway, re-run it or dispatch it again for the same tag: it republishes all three images.

### Caddy

Add this block to the Caddyfile (usually `/etc/caddy/Caddyfile`), replacing the placeholder domain with yours. It forwards only `POST /` (Telegram) and `GET /health/ping` to the webhook and answers `404` to everything else:

```caddyfile
poe.quokkify.dev {
    @telegram {
        method POST
        path /
    }
    @health {
        method GET
        path /health/ping
    }
    handle @telegram {
        reverse_proxy 127.0.0.1:5050
    }
    handle @health {
        reverse_proxy 127.0.0.1:5050
    }
    handle {
        respond 404
    }
}
```

Validate and reload:

```bash
caddy validate --adapter caddyfile --config /etc/caddy/Caddyfile
sudo systemctl reload caddy
```

Caddy obtains the TLS certificate automatically once DNS points at the VPS and ports 80 and 443 are open.

## First deploy

```bash
cd /opt/poe
./deploy.sh <tag>
```

On the first run `deploy.sh` prints `mariadb is not running (first deploy); skipping the backup`, pulls the images, starts the stack with `up -d --wait` and records the tag in `.deployed-version`. The webhook registers itself with Telegram on startup and exits if registration fails, so a successful deploy means the registration worked.

All `docker compose` commands in this runbook need `APP_VERSION` in the environment, because `compose.prod.yml` requires it for the whole file. Export it once per shell session:

```bash
cd /opt/poe
export APP_VERSION="$(cat .deployed-version)"
```

Check from the server and from outside:

```bash
docker compose -f compose.prod.yml --env-file .env ps
curl -fsS https://poe.quokkify.dev/health/ping                                  # expect: ok
curl -s -o /dev/null -w '%{http_code}\n' https://poe.quokkify.dev/anything     # expect: 404
```

Then send the bot a message in Telegram.

### Nightly backup and monitoring

Run one backup by hand first and check the result:

```bash
./backup.sh
ls -l /var/backups/poe
cat /var/backups/poe/last-success
```

A full run dumps the database, verifies the dump (`gzip -t`, checksum), uploads it and its `.sha256` file through the crypt remote, runs `rclone cryptcheck`, prunes local dumps older than 14 days and remote dumps older than 30 days, writes `last-success` and pings `BACKUP_HEARTBEAT_URL`.

Add the cron entry (`crontab -e` as the deploy user):

```cron
15 3 * * * /opt/poe/backup.sh >> /opt/poe/backup.log 2>&1
```

Monitoring has two parts. Set up both:

1. **Dead-man's switch.** Create a check at a service such as healthchecks.io with a 24 h period and a short grace time, and put its ping URL in `BACKUP_HEARTBEAT_URL`. A backup that fails, hangs or never starts does not ping, so the service alerts you.
2. **Uptime check.** Point an external monitor at `https://poe.quokkify.dev/health/ping`. It returns `ok` once startup loading is finished, `starting` before that, and a `503` when the database check fails.

Concurrent runs are refused (`another backup is running`).

## Deploy and rollback

### Deploy a release

Copy the new `tools/deploy/` files if the release changed them (see [Directory layout](#directory-layout)), then:

```bash
cd /opt/poe
./deploy.sh <tag>
```

`deploy.sh` accepts only `vX.Y.Z` tags and then:

1. Takes a local backup (`backup.sh --local-only`) when MariaDB is running. It skips this on the first deploy.
2. Pulls the images for the tag.
3. Runs `up -d --wait` and waits for every service to be healthy.
4. Only after success, records the tag in `.deployed-version` (and the old one in `.deployed-version.previous`).

If the pre-deploy backup fails, the deploy aborts before anything is pulled or restarted. If it says `backup failed` because a cron backup holds the lock (`another backup is running`), wait a minute and retry. A failed pull leaves the running stack and `.deployed-version` untouched.

Re-deploying the same tag is allowed and keeps the rollback target.

### Roll back

```bash
./deploy.sh "$(cat .deployed-version.previous)"
```

This is the same command with the previous tag. Rollback does not undo database migrations. If the release you are leaving added a migration, use the next section instead.

### Roll back across a migration

Migrations are forward-only, so an older application version may not work against the newer schema. Restore the dump that `deploy.sh` took just before the migrating deploy, then deploy the old tag:

```bash
cd /opt/poe
export APP_VERSION="$(cat .deployed-version)"
ls -1t /var/backups/poe/mariadb-*.sql.gz    # find the dump taken right before the bad deploy
```

Then follow [Restore from a local dump](#restore-from-a-local-dump), stopping the application containers first as described there, and finish with:

```bash
./deploy.sh "$(cat .deployed-version.previous)"
```

Everything written to the database after that dump (new users, settings) is lost. Check the dump's timestamp against the time of the deploy before you restore.

## Restore

The dump is a gzip-compressed `mariadb-dump --databases mariadb` file named `mariadb-<UTC timestamp>.sql.gz`, with a `.sha256` file next to it. It contains the schema, the data and the Flyway history, and not the database users: those live in MariaDB's system tables and stay as they are. The dump drops and recreates the tables it contains.

Restores run as the MariaDB root user, which is reachable only from inside the container (`MARIADB_ROOT_HOST=localhost`). The password goes through the `MYSQL_PWD` environment variable, never through a command-line argument.

### Restore from a local dump

```bash
cd /opt/poe
export APP_VERSION="$(cat .deployed-version)"
DUMP=/var/backups/poe/mariadb-<timestamp>.sql.gz

# 1. Verify the dump.
( cd /var/backups/poe && sha256sum -c "$(basename "$DUMP").sha256" )
gzip -t "$DUMP"

# 2. Stop the applications so nothing writes during the restore. MariaDB keeps running.
docker compose -f compose.prod.yml --env-file .env stop spring-telegram-webhook spring-webflux-aggregator

# 3. Load the dump as root, inside the container.
gunzip -c "$DUMP" | MYSQL_PWD="$(grep '^MARIADB_ROOT_PASSWORD=' .env | cut -d= -f2-)" \
  docker compose -f compose.prod.yml --env-file .env exec -T -e MYSQL_PWD mariadb mariadb -uroot

# 4. Start everything again on the current tag.
./deploy.sh "$APP_VERSION"
```

The `sha256sum -c` line must print `OK`. If the checksum or `gzip -t` fails, the dump is corrupt: use the previous one or the off-site copy.

### Restore from off-site

Use this when the VPS or its disk is gone, or every local dump is bad. Set up the server first (Docker, `.env`, rclone remotes with the same crypt passwords, copy of `tools/deploy/`), then fetch a dump:

!!! note "Not exercised"
    Restoring from the remote was not run in this repository's verification; the commands below are standard rclone usage, and the restore drill below is how you confirm them.

```bash
mkdir -p /var/tmp/poe-restore && cd /var/tmp/poe-restore
rclone ls "poe-crypt:mariadb"                                  # your BACKUP_RCLONE_REMOTE:BACKUP_RCLONE_PATH
rclone copy "poe-crypt:mariadb" . --include "mariadb-<timestamp>.sql.gz*"
sha256sum -c "mariadb-<timestamp>.sql.gz.sha256"
gzip -t "mariadb-<timestamp>.sql.gz"
```

On a new server, do the [first deploy](#first-deploy) first so that MariaDB exists with its users, then load the dump with step 3 of [Restore from a local dump](#restore-from-a-local-dump), using this directory as `DUMP`. Redeploy with `./deploy.sh <tag>` afterwards.

## Restore drill

Prove that a backup can be restored, into a scratch container, never into the production database. Do this once at go-live and repeat it whenever the backup setup changes. Closing issue [#144](https://github.com/quokkify/path-of-exile-starter/issues/144) depends on a recorded go-live drill.

Targets: **RPO 24 h** (a daily backup) and **RTO 30 min** (from a decision to restore to a working bot). Time the whole drill, from fetching the dump to the row counts.

```bash
cd /opt/poe
export APP_VERSION="$(cat .deployed-version)"
mkdir -p /var/tmp/poe-drill && cd /var/tmp/poe-drill

# 1. Fetch the latest off-site dump and verify it.
rclone ls "poe-crypt:mariadb"
rclone copy "poe-crypt:mariadb" . --include "mariadb-<latest timestamp>.sql.gz*"
sha256sum -c "mariadb-<latest timestamp>.sql.gz.sha256"
gzip -t "mariadb-<latest timestamp>.sql.gz"

# 2. Start a scratch MariaDB (a throwaway password, no published ports).
docker run -d --name poe-drill -e MARIADB_ROOT_PASSWORD=drill-only mariadb:11.4
until docker exec -e MYSQL_PWD=drill-only poe-drill mariadb -uroot -e 'SELECT 1' >/dev/null 2>&1; do sleep 2; done

# 3. Restore.
gunzip -c "mariadb-<latest timestamp>.sql.gz" | docker exec -i -e MYSQL_PWD=drill-only poe-drill mariadb -uroot

# 4. Check the Flyway version and the row counts.
docker exec -e MYSQL_PWD=drill-only poe-drill mariadb -uroot mariadb -e \
  "SELECT version FROM flyway_schema_history WHERE success = 1 ORDER BY installed_rank DESC LIMIT 1; SELECT COUNT(*) AS users FROM users; SELECT COUNT(*) AS leagues FROM leagues;"

# 5. The same checks against production, as root inside its container.
cd /opt/poe
MYSQL_PWD="$(grep '^MARIADB_ROOT_PASSWORD=' .env | cut -d= -f2-)" \
  docker compose -f compose.prod.yml --env-file .env exec -T -e MYSQL_PWD mariadb mariadb -uroot mariadb -e \
  "SELECT version FROM flyway_schema_history WHERE success = 1 ORDER BY installed_rank DESC LIMIT 1; SELECT COUNT(*) AS users FROM users; SELECT COUNT(*) AS leagues FROM leagues;"

# 6. Clean up.
docker rm -f poe-drill
rm -rf /var/tmp/poe-drill
```

The Flyway version must match production, and the row counts must match to within what changed since the dump was taken.

Failure cases the drill should cover at least once:

- **Corrupt dump.** Damage a copy (`cp dump.sql.gz bad.sql.gz && printf x >> bad.sql.gz`): `gzip -t` and `sha256sum -c` must fail. Never load a dump that does not pass both.
- **Unreachable remote.** Set a wrong `BACKUP_RCLONE_REMOTE` for one run (`BACKUP_RCLONE_REMOTE=nope ./backup.sh`): the script must exit non-zero with `rclone copy ... failed; local dumps are kept`, and no heartbeat is sent, so the monitor alerts after its grace time.

!!! note "Not exercised"
    The off-site drill itself, and the failure cases against a real remote, were not run in this repository's verification. `backup.sh` was tested against a local S3 stand-in.

Record each drill here:

| Date | Dump (timestamp) | Dump size | Measured time | Flyway version | Result |
| --- | --- | --- | --- | --- | --- |
| _go-live drill, to be recorded by the owner_ | | | | | |

## Rotating secrets

### Telegram secret token

Generate a new value, put it in `.env` as `TELEGRAM_BOT_SECRET_TOKEN`, and redeploy the same tag. Startup re-registers the webhook with the new secret.

```bash
openssl rand -hex 32
./deploy.sh "$(cat .deployed-version)"
```

### Bot token

Revoke the token in @BotFather (`/revoke`), put the new token in `.env` as `TELEGRAM_BOT_TOKEN`, then redeploy the same tag as above.

### Database passwords

The new password must be set in the database first and then in `.env`, because MariaDB reads `.env` only on the first start. Example for the application user:

```bash
cd /opt/poe
export APP_VERSION="$(cat .deployed-version)"
DB_USER="$(grep '^DATABASE_USER=' .env | cut -d= -f2-)"
NEW="$(openssl rand -base64 32 | tr -d '/+=')"
printf "ALTER USER '%s'@'%%' IDENTIFIED BY '%s';\n" "$DB_USER" "$NEW" |
  MYSQL_PWD="$(grep '^MARIADB_ROOT_PASSWORD=' .env | cut -d= -f2-)" \
  docker compose -f compose.prod.yml --env-file .env exec -T -e MYSQL_PWD mariadb mariadb -uroot
echo "$NEW"    # put this value into .env as DATABASE_PASSWORD
./deploy.sh "$(cat .deployed-version)"
```

For the migrations user, read `MARIADB_USER` and update `MARIADB_PASSWORD`; for the backup user, read `BACKUP_DB_USER` and update `BACKUP_DB_PASSWORD`. The passwords generated with `tr -d '/+='` contain only letters and digits, which keeps the SQL quoting above safe.

!!! note "Not exercised"
    The password rotation command was not run in this repository's verification. Check it on a scratch container first if you are unsure. To rotate `MARIADB_ROOT_PASSWORD`, run `ALTER USER 'root'@'localhost' ...` the same way and then update `.env`.

## Memory

Container limits, set in `.env`:

| Variable | Default | Service |
| --- | --- | --- |
| `A8R_MEM_LIMIT` | `1g` | aggregator |
| `WEBHOOK_MEM_LIMIT` | `512m` | webhook |
| `MARIADB_MEM_LIMIT` | `512m` | MariaDB |

Measured peaks on a local Docker host: webhook about 330 MiB, aggregator about 404 MiB. The aggregator figure was taken while poe.ninja's `currencyoverview` endpoint returned 404, so the startup load ran on empty data and the number is a lower bound. After go-live, measure again against the real upstream:

```bash
docker stats --no-stream
```

If the aggregator's peak (watch it during startup loading, which is the heaviest phase) exceeds 90 % of its limit, set `A8R_MEM_LIMIT=1536m` in `.env` and redeploy the same tag.

## Security notes

- Only the webhook is published, on `127.0.0.1:5050`. Caddy forwards only `POST /` and `GET /health/ping`; the firewall allows 22, 80 and 443.
- The webhook rejects updates that do not carry the secret token, so `TELEGRAM_BOT_SECRET_TOKEN` must be generated and never shared or committed.
- `.env` is `chmod 600`. Do not copy it anywhere that is not secret.
- Root in MariaDB is reachable only from inside the container.

## Known gaps

- [#958](https://github.com/quokkify/path-of-exile-starter/issues/958) (VPS hardening) stays open: retry with backoff and `Retry-After` handling, upstream errors masked as empty data, honest readiness, overlapping sync and graceful shutdown are not done.
- [#1064](https://github.com/quokkify/path-of-exile-starter/issues/1064) (webhook) stays open: `update_id` idempotency is not implemented.
- Rolling back across a migration needs a manual restore (above); there are no down migrations.
- `deploy.sh` does not guard against two concurrent runs, and the `up --wait` failure path is covered by code review only.
