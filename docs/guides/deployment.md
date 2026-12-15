# Deploying To A VPS

This runbook takes the bot from zero to running on a single Linux VPS behind Caddy, with nightly encrypted off-site backups. It covers the first deploy, routine deploys and rollbacks, restores, the restore drill and secret rotation.

Throughout, `/opt/poe` is the example install directory, `poe.quokkify.dev` is a placeholder for your domain (it appears only in the Caddy block, `TELEGRAM_BOT_WEBHOOK` and the monitoring checks), and `<tag>` is a release tag such as `v1.2.3`.

!!! note "What was tested"
    The deploy, rollback, restore, restore drill, off-site restore, first-start recovery and password rotation steps below were run as written on a local Docker host, against locally built images in a local registry and a local S3 stand-in. Only the server-specific steps marked **Not exercised** (firewall and interactive `rclone config`) were not run; double-check them the first time.

## Prerequisites

- Linux VPS with 4 GB RAM and root or sudo access.
- Docker Engine with the Compose v2 plugin. `up --wait` is used together with a one-shot migrations service, so use Compose v2.20 or newer. (That minimum is a recommendation; the local verification ran on Docker Engine 29.10.1 with Compose 5.8.1.)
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

Create the directory, owned by the deploy user, then copy `tools/deploy/` from a checkout of the release tag on your workstation:

```bash
sudo install -d -o "$USER" -g "$USER" -m 750 /opt/poe     # on the server
git checkout <tag>                                        # on your workstation
rsync -a --exclude test/ --exclude .env tools/deploy/ user@your-server:/opt/poe/
```

Repeat the same `rsync` to update the scripts for a later release. It never touches the server's `.env` or the `.deployed-version*` files.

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

Generate every secret on the server and paste it into `.env`. Run the `openssl` command once per value, so that every password is different:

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
| `TELEGRAM_FEEDBACK_CHAT_ID` | Optional. Numeric id of the chat that receives user feedback; see [Feedback](../quick-start.md#feedback-optional) for how to find it. Empty turns the `Feedback` button off. |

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

Install rclone from your distribution or rclone.org, create the bucket in your provider's console, then create the two remotes interactively as the user that runs the backups:

```bash
rclone config
```

- Create a remote of type `s3` for your provider (for example named `poe-s3`) with the endpoint and keys of a bucket-scoped access key.
- Create a remote of type `crypt` (for example named `poe-crypt`) whose `remote` is `poe-s3:<bucket>`, with file name encryption on, and set both passwords (password and password2).

Then set `BACKUP_RCLONE_REMOTE=poe-crypt` and `BACKUP_RCLONE_PATH=mariadb` in `.env`.

Store both crypt passwords outside the VPS. If they are lost together with the server, every off-site copy is unreadable.

!!! note "Not exercised"
    The interactive `rclone config` dialogue was not run; the verification used an equivalent `rclone.conf` with the same two remote types.

Check the remote before relying on it:

```bash
rclone mkdir "poe-crypt:mariadb"
rclone lsd "poe-crypt:"
```

### GHCR images

The `Images` workflow publishes three images, always as a set with one tag:

```text
ghcr.io/quokkify/path-of-exile-starter/spring-webflux-aggregator:<tag>
ghcr.io/quokkify/path-of-exile-starter/spring-telegram-webhook:<tag>
ghcr.io/quokkify/path-of-exile-starter/migrations:<tag>
```

- **Release tags `vX.Y.Z`.** Work lands on `dev`. A maintainer cuts a release by running the `Release` workflow on `dev` from the Actions tab: it opens the pull request `Release X.Y.Z` from `release/X.Y.Z` into `main`. Merging it tags the merge commit `vX.Y.Z`, creates the GitHub Release and calls `Images`, which builds the tagged commit and pushes the three images as `vX.Y.Z`. Only after all three are pushed does `Release` open the back-merge of `main` into `dev`. [ci-kit onboarding](../ci-kit.md) describes the release flow in full. Deploy only these tags: `deploy.sh` accepts nothing else.
- **`dev`.** After every successful `Tests` run for a push to `dev`, the three images of that commit are pushed as `dev`, so `:dev` follows the tip of `dev` once it has passed the tests. A commit that is no longer the tip of `dev` when its run starts, or right before the first push, is skipped with a notice; the newer commit publishes its own images. `:dev` is unreleased code for trying things out, not for production. A `:dev` push never touches a `vX.Y.Z` tag, and a release never moves `:dev`.

Each image carries the labels `org.opencontainers.image.version` (`vX.Y.Z` or `dev`) and `org.opencontainers.image.revision` (the commit it was built from).

First time only, make the three packages public in GitHub: open each package under the organization's Packages, then Package settings, Change visibility, Public. Alternatively keep them private and run `docker login ghcr.io` on the server with a personal access token that only has `read:packages`.

#### When image publishing fails part-way

The three images are pushed one after the other (`migrations`, then `spring-webflux-aggregator`, then `spring-telegram-webhook`), so a failed run can leave a partial set:

- **Release.** Some images exist as `vX.Y.Z` and the rest do not, so `deploy.sh vX.Y.Z` fails at the pull and leaves the running stack untouched. The tag and the GitHub Release exist, the back-merge into `dev` has not started. Re-run the failed jobs of the `Release` run: `publish` builds the tagged commit again and pushes all three images, and the back-merge follows. When the run can no longer be re-run, run `Images` from the Actions tab with the tag instead; it republishes the three images but starts no back-merge, so create the back-merge branch and its pull request by hand as the `create-release-branch` row of [When a job fails](../ci-kit.md#when-a-job-fails) describes. If publishing can never succeed for that commit, release the next patch through a hotfix. Never move or reuse a release tag. Republishing overwrites the existing `vX.Y.Z` images with a rebuild of the same commit.
- **`dev`.** The `:dev` images briefly come from different commits; compare their `org.opencontainers.image.revision` labels. Re-run the failed `Images` run if the commit is still the tip of `dev` (otherwise it skips), or wait for the next push to `dev`, whose green `Tests` run pushes all three again.

Tags created before this packaging existed are refused by the workflow.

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

On the first run, when `.deployed-version` does not exist yet, `deploy.sh` prints `no .deployed-version and mariadb is not running (first deploy); skipping the backup`, pulls the images, starts the stack with `up -d --wait` and records the tag in `.deployed-version`. The webhook registers itself with Telegram on startup and exits if registration fails, so a successful deploy means the registration worked.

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

### If the first start fails

MariaDB creates its users and passwords from `.env` only when the data volume is empty. If the first start failed and the database keeps the old credentials, the migrations or applications fail with `Access denied for user`:

```bash
cd /opt/poe
export APP_VERSION="$(cat .deployed-version 2>/dev/null || echo <tag>)"
docker compose -f compose.prod.yml --env-file .env logs migrations
```

!!! danger
    `down -v` deletes the database volume and everything in it. Use the steps below only before any real data exists. To change a password on a system that already holds data, use [Rotating secrets](#rotating-secrets) instead.

Before any real data exists, fix `.env`, then delete the database volume and deploy again:

```bash
docker compose -f compose.prod.yml --env-file .env down -v
./deploy.sh <tag>
```

After `down -v`, the next `deploy.sh` still finds `.deployed-version`, so it starts MariaDB on the empty volume (the init scripts create the users from `.env`) and takes a backup of that empty database before deploying.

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
PATH=/usr/local/bin:/usr/bin:/bin
15 3 * * * /opt/poe/backup.sh >> /opt/poe/backup.log 2>&1
```

Cron's default `PATH` is minimal; the `PATH` line keeps `docker`, `rclone` and `flock` findable. `backup.log` grows by a few lines per night: rotate it with a `logrotate` rule for `/opt/poe/backup.log` (weekly, `rotate 8`, `compress`, `missingok`, `copytruncate`).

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

1. Takes a local backup (`backup.sh --local-only`). If MariaDB is not running, it starts it first (`up -d --wait mariadb`). Only the first deploy, when `.deployed-version` does not exist, skips the backup.
2. Pulls the images for the tag.
3. Runs `up -d --wait` and waits for every service to be healthy.
4. Only after success, records the tag in `.deployed-version` (and the old one in `.deployed-version.previous`).

If starting MariaDB or the pre-deploy backup fails, the deploy aborts before anything is pulled or restarted. If it says `backup failed` because a cron backup holds the lock (`another backup is running`), wait a minute and retry. A failed pull leaves the running stack and `.deployed-version` untouched.

Re-deploying the same tag is allowed and keeps the rollback target.

Every release leaves its images on the disk. Prune the ones no container uses from time to time (`docker image prune -a` removes every unused image, including the previous release, so run it only while the deployed release is healthy and a rollback is not pending):

```bash
docker image prune -a --filter "until=720h"
```

A full disk makes the pre-deploy backup refuse to run, which blocks every deploy.

### Roll back

```bash
./deploy.sh "$(cat .deployed-version.previous)"
```

This is the same command with the previous tag. Rollback does not undo database migrations. If the release you are leaving added a migration, use the next section instead.

### Roll back across a migration

Migrations are forward-only, so an older application version may not work against the newer schema. Restore the dump that `deploy.sh` took just before the migrating deploy, then deploy the old tag.

Pick the target tag. It depends on how the bad release ended:

- `deploy.sh` reported `up failed for <tag>`: `.deployed-version` still holds the last good tag, so `TARGET="$(cat .deployed-version)"`.
- The deploy succeeded and the release turned out bad: `TARGET="$(cat .deployed-version.previous)"`.

Then pick the dump. It is the one named in the `backup: wrote ...` line of that deploy's output (the pre-deploy backup); `ls` shows the candidates:

```bash
cd /opt/poe
export APP_VERSION="$(cat .deployed-version)"
TARGET="$(cat .deployed-version.previous)"    # or "$(cat .deployed-version)", see above
echo "$TARGET"
ls -1t /var/backups/poe/mariadb-*.sql.gz | head -3
```

Without the deploy output, it is the newest dump whose UTC timestamp is just before the bad deploy started. Everything written to the database after that dump is lost. Then run:

```bash
DUMP=/var/backups/poe/mariadb-<timestamp>.sql.gz

( cd "$(dirname "$DUMP")" && sha256sum -c "$(basename "$DUMP").sha256" )
gzip -t "$DUMP"
docker compose -f compose.prod.yml --env-file .env stop spring-telegram-webhook spring-webflux-aggregator
{ echo 'DROP DATABASE IF EXISTS `mariadb`;'; gunzip -c "$DUMP"; } | MYSQL_PWD="$(grep '^MARIADB_ROOT_PASSWORD=' .env | cut -d= -f2-)" \
  docker compose -f compose.prod.yml --env-file .env exec -T -e MYSQL_PWD mariadb mariadb -uroot
./deploy.sh "$TARGET"
```

The last command starts the target release against the restored database. Do not redeploy the current tag here. `deploy.sh` first takes another local backup, of the restored state.

## Restore

The dump is a gzip-compressed `mariadb-dump --databases mariadb` file named `mariadb-<UTC timestamp>.sql.gz`, with a `.sha256` file next to it. It contains the schema, the data and the Flyway history, and not the database users: those live in MariaDB's system tables and stay as they are.

The dump does not drop the database, so every restore first runs `DROP DATABASE IF EXISTS` in the same pipeline. Without it, tables added by a newer migration would survive the restore while `flyway_schema_history` goes back to the older state.

Restores run as the MariaDB root user, which is reachable only from inside the container (`MARIADB_ROOT_HOST=localhost`). The password goes through the `MYSQL_PWD` environment variable, never through a command-line argument.

### Restore from a local dump

```bash
cd /opt/poe
export APP_VERSION="$(cat .deployed-version)"
DUMP=/var/backups/poe/mariadb-<timestamp>.sql.gz

# 1. Verify the dump.
( cd "$(dirname "$DUMP")" && sha256sum -c "$(basename "$DUMP").sha256" )
gzip -t "$DUMP"

# 2. Stop the applications so nothing writes during the restore. MariaDB keeps running.
docker compose -f compose.prod.yml --env-file .env stop spring-telegram-webhook spring-webflux-aggregator

# 3. Drop the database and load the dump as root, inside the container.
{ echo 'DROP DATABASE IF EXISTS `mariadb`;'; gunzip -c "$DUMP"; } | MYSQL_PWD="$(grep '^MARIADB_ROOT_PASSWORD=' .env | cut -d= -f2-)" \
  docker compose -f compose.prod.yml --env-file .env exec -T -e MYSQL_PWD mariadb mariadb -uroot

# 4. Start everything again on the current tag.
./deploy.sh "$APP_VERSION"
```

The `sha256sum -c` line must print `OK`. If the checksum or `gzip -t` fails, the dump is corrupt: use the previous one or the off-site copy. To go back to an older release, use [Roll back across a migration](#roll-back-across-a-migration) instead of step 4.

### Restore from off-site

Use this when the VPS or its disk is gone, or every local dump is bad. On a new server, set it up first (Docker, `.env`, rclone remotes with the same crypt passwords, a copy of `tools/deploy/`) and run the [first deploy](#first-deploy), so that MariaDB exists with its users. Then fetch and verify a dump into a private directory:

```bash
cd /opt/poe
export APP_VERSION="$(cat .deployed-version)"
mkdir -m 700 /var/tmp/poe-restore
( cd /var/tmp/poe-restore &&
  rclone ls poe-crypt:mariadb &&
  rclone copy poe-crypt:mariadb . --include "mariadb-<timestamp>.sql.gz*" &&
  sha256sum -c "mariadb-<timestamp>.sql.gz.sha256" &&
  gzip -t "mariadb-<timestamp>.sql.gz" )
```

(`poe-crypt:mariadb` is `BACKUP_RCLONE_REMOTE:BACKUP_RCLONE_PATH` from `.env`.) Then load it exactly as in steps 2 to 4 of [Restore from a local dump](#restore-from-a-local-dump): stop the applications, run the `DROP DATABASE` pipeline with `DUMP=/var/tmp/poe-restore/mariadb-<timestamp>.sql.gz`, and start the stack with `./deploy.sh "$APP_VERSION"`. Finally delete the plaintext dump:

```bash
rm -rf /var/tmp/poe-restore
```

## Restore drill

Prove that a backup can be restored, into a scratch container, never into the production database. Do this once at go-live and repeat it whenever the backup setup changes. Closing issue [#144](https://github.com/quokkify/path-of-exile-starter/issues/144) depends on a recorded go-live drill.

Targets: **RPO 24 h** (a daily backup) and **RTO 30 min** (from a decision to restore to a working bot). Time the whole drill, from fetching the dump to the row counts.

```bash
cd /opt/poe
export APP_VERSION="$(cat .deployed-version)"
MARIADB_IMAGE="$(awk '/image: mariadb/ { print $2 }' compose.prod.yml)"    # the production pin
mkdir -m 700 /var/tmp/poe-drill

# 1. Fetch the latest off-site dump and verify it.
( cd /var/tmp/poe-drill &&
  rclone ls poe-crypt:mariadb &&
  rclone copy poe-crypt:mariadb . --include "mariadb-<latest timestamp>.sql.gz*" &&
  sha256sum -c "mariadb-<latest timestamp>.sql.gz.sha256" &&
  gzip -t "mariadb-<latest timestamp>.sql.gz" )

# 2. Start a scratch MariaDB (a throwaway password, no published ports).
docker run -d --name poe-drill -e MARIADB_ROOT_PASSWORD=drill-only "$MARIADB_IMAGE"
# Wait over TCP: the temporary server of the image's init phase does not listen on TCP.
ready=0
for i in $(seq 60); do
  docker exec -e MYSQL_PWD=drill-only poe-drill mariadb -h 127.0.0.1 -uroot -e 'SELECT 1' >/dev/null 2>&1 && { ready=1; break; }
  sleep 2
done
[ "$ready" -eq 1 ] || { echo "scratch MariaDB did not become ready"; false; }

# 3. Restore.
gunzip -c "/var/tmp/poe-drill/mariadb-<latest timestamp>.sql.gz" | docker exec -i -e MYSQL_PWD=drill-only poe-drill mariadb -uroot

# 4. Check the Flyway version and the row counts.
docker exec -e MYSQL_PWD=drill-only poe-drill mariadb -uroot mariadb -e \
  "SELECT version FROM flyway_schema_history WHERE success = 1 ORDER BY installed_rank DESC LIMIT 1; SELECT COUNT(*) AS users FROM users; SELECT COUNT(*) AS leagues FROM leagues;"

# 5. The same checks against production, as root inside its container.
MYSQL_PWD="$(grep '^MARIADB_ROOT_PASSWORD=' .env | cut -d= -f2-)" \
  docker compose -f compose.prod.yml --env-file .env exec -T -e MYSQL_PWD mariadb mariadb -uroot mariadb -e \
  "SELECT version FROM flyway_schema_history WHERE success = 1 ORDER BY installed_rank DESC LIMIT 1; SELECT COUNT(*) AS users FROM users; SELECT COUNT(*) AS leagues FROM leagues;"

# 6. Clean up, including the plaintext dump.
docker rm -f poe-drill
rm -rf /var/tmp/poe-drill
```

The Flyway version must match production, and the row counts must match to within what changed since the dump was taken.

Run the steps one at a time on the server and stop at the first error: a failed checksum or download means the later steps are meaningless.

Failure cases to see at least once:

- **Corrupt dump.** Damage a copy of a dump (and its checksum file) in a private directory. Both checks must fail, and a dump that fails either one is never loaded:

    ```bash
    mkdir -m 700 /var/tmp/poe-corrupt && cd /var/tmp/poe-corrupt
    cp /var/backups/poe/mariadb-<timestamp>.sql.gz* .
    printf 'x' | dd of=mariadb-<timestamp>.sql.gz bs=1 seek=60 conv=notrunc
    sha256sum -c mariadb-<timestamp>.sql.gz.sha256     # FAILED
    gzip -t mariadb-<timestamp>.sql.gz                 # uncompress failed
    cd /opt/poe && rm -rf /var/tmp/poe-corrupt
    ```

- **Unreachable remote.** Set a wrong remote name for one run:

    ```bash
    BACKUP_RCLONE_REMOTE=nope ./backup.sh
    echo $?
    ```

    The script prints `rclone copy to nope:mariadb failed; local dumps are kept`, exits non-zero, does not update `last-success` and sends no heartbeat, so the monitor alerts after its grace time.

Record each drill here:

| Date | Dump (timestamp) | Dump size | Measured time | Flyway version | Result |
| --- | --- | --- | --- | --- | --- |
| _to be filled in by the owner at go-live_ | | | | | |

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

MariaDB reads the passwords in `.env` only on the first start, so on a running system the password is changed in the database and in `.env`, then the stack is redeployed. The old password stops working immediately: the applications cannot open new database connections until the redeploy has finished, so expect a short outage. The redeploy also recreates the MariaDB container, because its environment changed; the data volume is kept.

Three users have a password in `.env`. Set `USER_KEY` and `PASS_KEY` to the pair you are rotating, and run the block once per pair:

| User | `USER_KEY` | `PASS_KEY` |
| --- | --- | --- |
| Runtime (applications) | `DATABASE_USER` | `DATABASE_PASSWORD` |
| Migrations | `MARIADB_USER` | `MARIADB_PASSWORD` |
| Backup | `BACKUP_DB_USER` | `BACKUP_DB_PASSWORD` |

The generated password contains only letters and digits, which keeps the SQL and `sed` quoting below safe. The commands are chained with `&&`, so a failed step stops the rest. `sed -i` here is the GNU form used on the server.

```bash
cd /opt/poe
export APP_VERSION="$(cat .deployed-version)"
USER_KEY=DATABASE_USER PASS_KEY=DATABASE_PASSWORD     # the pair from the table
cp .env .env.bak
DB_USER="$(grep "^$USER_KEY=" .env | cut -d= -f2-)"
NEW="$(openssl rand -base64 32 | tr -d '/+=')"
printf "ALTER USER '%s'@'%%' IDENTIFIED BY '%s';\n" "$DB_USER" "$NEW" |
  MYSQL_PWD="$(grep '^MARIADB_ROOT_PASSWORD=' .env | cut -d= -f2-)" \
  docker compose -f compose.prod.yml --env-file .env exec -T -e MYSQL_PWD mariadb mariadb -uroot &&
  sed -i "s/^$PASS_KEY=.*/$PASS_KEY=$NEW/" .env &&
  ./deploy.sh "$(cat .deployed-version)"
```

If `sed` fails after the `ALTER USER` succeeded, the database already has the new password: re-run the `sed` line with the same `$NEW` (or restore `.env` from `.env.bak` and re-run the whole block), then deploy.

When the deploy has finished and the services are healthy, delete the old secrets: `rm .env.bak`. If the deploy fails, the old password is already invalid; fix the cause and run `./deploy.sh "$(cat .deployed-version)"` again. Rotating `MARIADB_ROOT_PASSWORD` is not covered here.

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
