#!/usr/bin/env bats
# Tests of the scripts of a server, tools/server/deploy.sh and tools/server/setup.sh, in a fake deployment: a folder
# with the scripts and fake tasks, and fake docker, git, curl, crontab, id and sudo first on the PATH. Each fake
# writes what it is asked to a log, so that a test reads the steps in their order. No network, no container.
#
#   bats tools/tasks/_test        (mise tools:test runs it)
# shellcheck disable=SC2154 # bats sets BATS_TEST_DIRNAME, BATS_TEST_TMPDIR, output and status.

bats_require_minimum_version 1.5.0

setup() {
  export DEPLOYMENT="$BATS_TEST_TMPDIR/novel realm"
  export BIN="$BATS_TEST_TMPDIR/bin"
  export LOG="$BATS_TEST_TMPDIR/log"
  export NOVELREALM_HOME=$DEPLOYMENT
  export RUNNER_DIR="$BATS_TEST_TMPDIR/runner"
  export PATH="$BIN:$PATH"

  fake_deployment
  fake_docker
  fake_git_and_curl
}

# The scripts of the server in a clone with a short .env.example, and tasks that log their name.
fake_deployment() {
  local source_root

  source_root=$(cd -- "$BATS_TEST_DIRNAME/../../.." && pwd)
  mkdir -p "$DEPLOYMENT/tools/server" "$DEPLOYMENT/tools/tasks/db" "$BIN"
  cp "$source_root"/tools/server/*.sh "$DEPLOYMENT/tools/server/"
  printf 'JWT_SECRET=\nDB_PASSWORD=\n# WEB_PUBLISH=80\n# API_PUBLISH=127.0.0.1:8080\n# DB_PUBLISH=127.0.0.1:5433\n' \
    > "$DEPLOYMENT/.env.example"
  touch "$LOG"

  fake_program "$DEPLOYMENT/tools/tasks/db/backup" << 'EOF'
echo "backup" >> "$LOG"
[ -z "$BACKUP_FAILS" ] || exit 1
mkdir -p "$NOVELREALM_HOME/db/backups"
touch "$NOVELREALM_HOME/db/backups/novelrealm_2026-01-01_120000.dump"
EOF
  fake_program "$DEPLOYMENT/tools/tasks/db/restore" << 'EOF'
read -r word
echo "$word ${1##*/}" >> "$LOG"
[ -z "$RESTORE_FAILS" ]
EOF
  fake_program "$DEPLOYMENT/tools/tasks/db/migrate" << 'EOF'
echo "migrate" >> "$LOG"
[ -z "$INTERRUPTED" ] || kill -TERM "$PPID"
[ -z "$MIGRATE_FAILS" ]
EOF
  fake_program "$DEPLOYMENT/tools/tasks/db/upgrade" << 'EOF'
echo "upgrade" >> "$LOG"
[ -z "$UPGRADE_FAILS" ]
EOF
}

# docker: a stack whose services all run, each container named after its service; `stop`, `up`, `run` and `pull`
# logged, the last three with the version of the release, `run` failing when HAND_OVER_FAILS is set.
fake_docker() {
  fake_program "$BIN/docker" << 'EOF'
case $1 in
  ps) for last; do :; done; echo "${last##*=}" ;;
  stop) echo "stop $2" >> "$LOG" ;;
  pull) echo "pull $3" >> "$LOG"; [ "$3" != "$MISSING_IMAGE" ] ;;
  image)
    case "$5" in
      *:1.6.2) echo 1.6.0 ;;
      *) ;;
    esac
    ;;
  compose)
    echo "$NOVELREALM_VERSION $NOVELREALM_APP_VERSION" >> "$LOG.versions"
    case " $* " in
      *" version "*) ;;
      *" port web 80 "*) echo '0.0.0.0:80' ;;
      *" port api 8080 "*) echo '127.0.0.1:8080' ;;
      *" up "*)
        for last; do :; done
        echo "up $NOVELREALM_VERSION $last" >> "$LOG"
        echo "$NOVELREALM_VERSION" > "$LOG.running"
        ;;
      *" run "*) for last; do :; done; echo "run $NOVELREALM_VERSION $last" >> "$LOG"; [ -z "$HAND_OVER_FAILS" ] ;;
      *) ;;
    esac
    ;;
  *) ;;
esac
EOF
}

# git logs the checkouts, and reaches no remote when OFFLINE is set; the API answers 401 on the port of each service,
# unless the release that runs is SILENT_RELEASE, or the port SILENT_PORT for that release. The home page of the web
# site answers, unless the release that runs is HOMELESS_RELEASE.
fake_git_and_curl() {
  fake_program "$BIN/git" << 'EOF'
case $3 in
  fetch) [ -z "$OFFLINE" ] ;;
  checkout) echo "checkout $6" >> "$LOG" ;;
  *) ;;
esac
EOF
  fake_program "$BIN/curl" << 'EOF'
case " $* " in
  *"/api/users/me "*) ;;
  *) [ "$(cat "$LOG.running")" != "$HOMELESS_RELEASE" ]; exit ;;
esac
status=401
if [ "$(cat "$LOG.running")" = "$SILENT_RELEASE" ]; then
  case " $* " in
    *":$SILENT_PORT"*"/api/users/me "*) status=502 ;;
    *) ;;
  esac
fi
printf '%s' "$status"
EOF
}

fake_program() {
  local path=$1

  {
    echo '#!/bin/sh'
    cat
  } > "$path"

  chmod +x "$path"
}

deploy() {
  timeout 20 bash "$DEPLOYMENT/tools/server/deploy.sh" "$@"
}

setup_server() {
  timeout 20 bash "$DEPLOYMENT/tools/server/setup.sh" "$@"
}

# The fakes setup.sh meets besides docker: the user in the docker group, a crontab kept in a file, and sudo.
fake_server_tools() {
  fake_program "$BIN/id" << 'EOF'
echo "zestones adm docker"
EOF
  fake_program "$BIN/crontab" << 'EOF'
if [ "$1" = "-l" ]; then cat "$LOG.cron" 2>/dev/null; else cat > "$LOG.cron"; fi
EOF
  fake_program "$BIN/sudo" << 'EOF'
echo "sudo $*" >> "$LOG"
EOF
}

@test "deploy.sh refuses a tag that is not a release, as wrong usage" {
  run -2 deploy 1.3.0

  [[ $output == *'Usage: bash tools/server/deploy.sh <tag>'* ]]
}

@test "deploy.sh refuses a deployment without .env, and says how to set the server up" {
  run -1 deploy v1.3.0

  [[ $output == *'mise server:install'* ]]
}

@test "deploy.sh closes the site before its backup, and opens it once the API of the release answers" {
  touch "$DEPLOYMENT/.env"

  run -0 deploy v1.3.0

  run -0 cat "$LOG"
  [[ $output == "pull ghcr.io/novel-realm/novel-realm-api:1.3.0
pull ghcr.io/novel-realm/novel-realm-web:1.3.0
checkout v1.3.0
stop cloudflared
stop web
stop api
backup
upgrade
up 1.3.0 postgres
migrate
run 1.3.0 /app/uploads
up 1.3.0 api
up 1.3.0 web
up 1.3.0 --no-build" ]]
  [[ $(< "$DEPLOYMENT/.deployed") == v1.3.0 ]]
}

@test "deploy.sh puts the backup back before the previous release starts, whatever fails after the migrations started" {
  touch "$DEPLOYMENT/.env"

  local failure

  for failure in MIGRATE_FAILS=1 HAND_OVER_FAILS=1 SILENT_RELEASE=1.3.0 'SILENT_RELEASE=1.3.0 SILENT_PORT=80' \
    HOMELESS_RELEASE=1.3.0 INTERRUPTED=1; do
    echo v1.2.0 > "$DEPLOYMENT/.deployed"

    # shellcheck disable=SC2086 # the failures that take two variables are split on purpose.
    PROBE_SECONDS=0 run -1 env $failure bash "$DEPLOYMENT/tools/server/deploy.sh" v1.3.0

    [[ $output == *'Starting v1.2.0 again.'* ]]
    run -0 tail -n 6 "$LOG"
    [[ $output == "stop cloudflared
stop web
stop api
restore novelrealm_2026-01-01_120000.dump
checkout v1.2.0
up 1.2.0 --no-build" ]]
    [[ $(< "$DEPLOYMENT/.deployed") == v1.2.0 ]]
  done
}

@test "deploy.sh leaves the site closed when the backup cannot be put back, and says what to run" {
  touch "$DEPLOYMENT/.env"
  echo v1.2.0 > "$DEPLOYMENT/.deployed"

  MIGRATE_FAILS=1 RESTORE_FAILS=1 run -1 deploy v1.3.0

  [[ $output == *'the site stays closed'*'restore-a-backup.md#after-a-failed-deployment'* ]]
  run -0 tail -n 4 "$LOG"
  [[ $output == "restore novelrealm_2026-01-01_120000.dump
stop cloudflared
stop web
stop api" ]]
}

@test "deploy.sh starts the previous release again on the database it left when no migration ran" {
  touch "$DEPLOYMENT/.env"

  local failure

  for failure in BACKUP_FAILS=1 UPGRADE_FAILS=1; do
    echo v1.2.0 > "$DEPLOYMENT/.deployed"

    run -1 env "$failure" bash "$DEPLOYMENT/tools/server/deploy.sh" v1.3.0

    [[ $output == *'nothing was deployed'* ]]
    run -0 tail -n 2 "$LOG"
    [[ $output == "checkout v1.2.0
up 1.2.0 --no-build" ]]
    run ! grep -q restore "$LOG"
  done
}

@test "deploy.sh starts the previous release again when it cannot keep the log of the one that failed" {
  touch "$DEPLOYMENT/.env"
  echo v1.2.0 > "$DEPLOYMENT/.deployed"
  mkdir -p "$DEPLOYMENT/db"
  touch "$DEPLOYMENT/db/backups"

  BACKUP_FAILS=1 run -1 deploy v1.3.0

  [[ $output == *'The log of the API could not be kept'*'Starting v1.2.0 again.'* ]]
  run -0 tail -n 1 "$LOG"
  [[ $output == 'up 1.2.0 --no-build' ]]
}

@test "deploy.sh goes back to a release the clone already holds while GitHub does not answer" {
  touch "$DEPLOYMENT/.env"
  echo v1.2.0 > "$DEPLOYMENT/.deployed"

  OFFLINE=1 MIGRATE_FAILS=1 run -1 deploy v1.3.0

  run -0 tail -n 1 "$LOG"
  [[ $output == 'up 1.2.0 --no-build' ]]
}

@test "deploy.sh leaves the clone where it is when an image of the release is missing" {
  touch "$DEPLOYMENT/.env"

  MISSING_IMAGE=ghcr.io/novel-realm/novel-realm-web:1.3.0 run -1 deploy v1.3.0

  [[ $output == *'No image ghcr.io/novel-realm/novel-realm-web:1.3.0'* ]]
  run -0 cat "$LOG"
  [[ $output != *checkout* ]]
}

@test "deploy.sh uses the published app version on deploy, manual redeploy and rollback" {
  touch "$DEPLOYMENT/.env"

  run -0 deploy v1.6.1 1.6.0
  run -0 tail -n 1 "$LOG.versions"
  [[ $output == '1.6.1 1.6.0' ]]

  run -0 deploy v1.6.2
  run -0 tail -n 1 "$LOG.versions"
  [[ $output == '1.6.2 1.6.0' ]]

  UPGRADE_FAILS=1 run -1 deploy v1.7.0 1.7.0
  run -0 tail -n 1 "$LOG.versions"
  [[ $output == '1.6.2 1.6.0' ]]

  run -0 deploy v1.3.0
  run -0 tail -n 1 "$LOG.versions"
  [[ $output == '1.3.0 1.3.0' ]]
}

@test "setup.sh writes a server .env with random secrets, then keeps it and adds the keys it lacks" {
  fake_server_tools
  mkdir -p "$RUNNER_DIR"
  touch "$RUNNER_DIR/.runner"

  run -0 setup_server

  run -0 cat "$DEPLOYMENT/.env"
  [[ $output =~ JWT_SECRET=[0-9a-f]{64} ]]
  [[ $output == *$'\nWEB_PUBLISH=80\nAPI_PUBLISH=127.0.0.1:8080\nDB_PUBLISH=127.0.0.1:5433'* ]]
  echo 'ADMIN_EMAILS=' >> "$DEPLOYMENT/.env.example"

  run -0 setup_server

  [[ $output == *'.env: kept'* && $output == *'.env: added ADMIN_EMAILS'* ]]
}

@test "setup.sh tells the registered runner where the deployment lies, once, and schedules one backup" {
  fake_server_tools
  mkdir -p "$RUNNER_DIR"
  touch "$RUNNER_DIR/.runner" "$DEPLOYMENT/.env"

  run -0 setup_server
  run -0 setup_server

  [[ $(< "$RUNNER_DIR/.env") == "NOVELREALM_HOME=$DEPLOYMENT" ]]
  run -0 grep -c 'sudo ./svc.sh start' "$LOG"
  [[ $output == 1 ]]
  run -0 grep -c 'novelrealm-backup' "$LOG.cron"
  [[ $output == 1 ]]
}

@test "setup.sh refuses to register a runner without a token, and says where one comes from" {
  fake_server_tools
  touch "$DEPLOYMENT/.env"

  run -1 setup_server

  [[ $output == *'mise server:install <host> fetches one'* ]]
}
