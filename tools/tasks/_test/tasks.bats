#!/usr/bin/env bats
# Tests of the tasks of tools/tasks, run straight from their files the way mise runs them, in a copy of the repository
# with a fake Android SDK under a path with spaces and a fake HOME: no network, and nothing of this clone is touched.
# Each scenario runs under a bound, so that a wait that never ends fails the test instead of hanging it. The scenarios
# run in the order of this file: the dev:setup ones build the .env the dev:doctor ones read.
#
#   bats tools/tasks/_test        (mise tools:test runs it)
# shellcheck disable=SC2154 # bats sets BATS_TEST_DIRNAME, BATS_FILE_TMPDIR and BATS_TEST_TMPDIR.

bats_require_minimum_version 1.5.0

# A copy of what the tasks read: the tasks, the commit hooks installer and .env.example, in a git repository; and a
# fake SDK under a path with spaces, every package of the app in it: an adb with no device, an emulator that fails.
setup_file() {
  local source_root

  source_root=$(cd -- "$BATS_TEST_DIRNAME/../../.." && pwd)
  export REPO="$BATS_FILE_TMPDIR/repo"
  export FAKE_HOME="$BATS_FILE_TMPDIR/home"
  export SDK="$BATS_FILE_TMPDIR/android sdk"

  mkdir -p "$REPO/tools/ci/commits" "$REPO/apps/mobile"
  cp -R "$source_root/tools/tasks" "$REPO/tools/tasks"
  cp "$source_root/tools/ci/commits/install.sh" "$REPO/tools/ci/commits/"
  printf 'JWT_SECRET=\nGOOGLE_CLIENT_ID=\nGOOGLE_CLIENT_SECRET=\n' > "$REPO/.env.example"
  git -C "$REPO" init -q

  mkdir -p "$FAKE_HOME/.android/avd" "$SDK/platform-tools" "$SDK/emulator"
  mkdir -p "$SDK/platforms/android-36.1" "$SDK/build-tools/36.0.0"
  touch "$FAKE_HOME/.android/avd/NovelRealm.ini"
  fake_program "$SDK/platform-tools/adb" << 'EOF'
echo "adb: no devices/emulators found" >&2
exit 1
EOF
  fake_program "$SDK/emulator/emulator" << 'EOF'
echo "PANIC: Unknown AVD name [$2]"
exit 1
EOF
}

# Writes an executable shell script from the body given on stdin.
fake_program() {
  local path=$1

  {
    echo '#!/bin/sh'
    cat
  } > "$path"

  chmod +x "$path"
}

# Runs a task file of the copy the way mise runs it, with the fake HOME and SDK, under a bound in seconds.
task() {
  local bound=$1
  local name=$2

  shift 2
  HOME="$FAKE_HOME" ANDROID_HOME="$SDK" timeout "$bound" bash "$REPO/tools/tasks/$name" "$@"
}

@test "app:emulator ends the wait of an emulator that stops, with its output" {
  usage_timeout=20 run -1 task 30 app/emulator

  [[ $output == *'PANIC: Unknown AVD name [NovelRealm]'* ]]
}

@test "app:emulator says how to create a virtual device that does not exist" {
  AVD=Other run -1 task 10 app/emulator

  [[ $output == *'No virtual device Other: mise dev:setup'* ]]
}

@test "app:run reaches adb under an SDK path with spaces, which finds no device" {
  run -1 task 10 app/run

  [[ $output == *'No device'* ]]
}

@test "app:logs says that the app does not run" {
  run -1 task 20 app/logs

  [[ $output == *'The app does not run'* ]]
}

@test "api:debugger gives up on a debugger that never answers" {
  local port=$(((RANDOM % 10000) + 40000))

  DEBUG_PORT=$port usage_timeout=3 run -1 task 20 api/debugger

  [[ $output == *'does not answer after 3s'* ]]
}

@test "dev:setup without a terminal skips what it would ask for, and writes no .env" {
  run -0 task 60 dev/setup < /dev/null

  [[ $output == *'Skipped: no terminal to ask'* ]]
  [[ ! -f "$REPO/.env" ]]
}

@test "dev:setup --yes takes every step: .env with a random JWT secret, hooks, sdk.dir" {
  usage_yes=true run -0 task 60 dev/setup < /dev/null

  [[ $output == *'core.hooksPath = tools/ci/commits/git-hooks'* ]]
  grep -qE '^JWT_SECRET=.{32,}$' "$REPO/.env"
  grep -qF "sdk.dir=$SDK" "$REPO/apps/mobile/local.properties"
}

@test "dev:doctor fails on an empty Google client, and says why" {
  run -1 task 60 dev/doctor

  [[ $output == *'ok        JWT_SECRET'* ]]
  [[ $output == *'The API stops at startup without them'* ]]
}

# `java -version | grep -q` under pipefail failed when grep stopped reading before java finished writing (SC2337).
@test "dev:doctor recognises a JDK 21 whose version output outlasts the pipe" {
  local bin="$BATS_TEST_TMPDIR/bin"

  mkdir -p "$bin"
  fake_program "$bin/java" << 'EOF'
echo 'openjdk version "21.0.5" 2024-10-15' >&2
yes 'OpenJDK 64-Bit Server VM (build 21.0.5+11-LTS, mixed mode, sharing)' | head -n 20000 >&2
EOF

  PATH="$bin:$PATH" run -1 task 60 dev/doctor

  [[ $output == *'ok        JDK 21'* ]]
}

@test "dev:doctor says to run mise install for a pinned tool that is not installed" {
  local bin="$BATS_TEST_TMPDIR/bin"

  mkdir -p "$bin"
  fake_program "$bin/mise" << 'EOF'
echo 'github:oasdiff/oasdiff  1.42.0 (missing)  ~/novel-realm/mise.toml  1.42.0'
EOF

  PATH="$bin:$PATH" run -1 task 60 dev/doctor

  [[ $output == *'optional  mise tools not installed: github:oasdiff/oasdiff@1.42.0'* ]]
  [[ $output == *'mise install: the tasks and the checks run these versions.'* ]]
}

# `compose ps | grep -qx web` under pipefail failed when grep stopped reading before docker finished writing (SC2337).
@test "web:e2e finds the web service in a long list of running services" {
  local bin="$BATS_TEST_TMPDIR/bin"
  local web="$REPO/apps/web/node_modules/.bin"

  mkdir -p "$bin" "$web"
  fake_program "$web/playwright" < /dev/null
  fake_program "$bin/docker" << 'EOF'
echo web
yes api | head -n 100000
EOF
  fake_program "$bin/npm" << 'EOF'
echo "npm $*"
EOF

  PATH="$bin:$PATH" run -0 task 20 web/e2e --project chromium

  [[ $output == *'npm run --silent e2e -- --project chromium'* ]]
}

@test "web:e2e says that the web client does not run" {
  local bin="$BATS_TEST_TMPDIR/bin"

  mkdir -p "$bin" "$REPO/apps/web/node_modules/.bin"
  fake_program "$REPO/apps/web/node_modules/.bin/playwright" < /dev/null
  fake_program "$bin/docker" << 'EOF'
echo api
EOF

  PATH="$bin:$PATH" run -1 task 20 web/e2e

  [[ $output == *'The web client does not run: mise stack:up first.'* ]]
}

@test "stack:up stops without a .env, which would give the API empty secrets" {
  local bin="$BATS_TEST_TMPDIR/bin"

  mkdir -p "$bin"
  fake_program "$bin/docker" << 'EOF2'
echo "docker $*"
EOF2
  rm -f "$REPO/.env"

  PATH="$bin:$PATH" run -1 task 20 stack/up

  [[ $output == *'No .env at the root'* ]]
  [[ $output != *'docker '* ]]
}

@test "stack:up renews the anonymous node_modules volume of the web service only" {
  local bin="$BATS_TEST_TMPDIR/bin"

  mkdir -p "$bin"
  fake_program "$bin/docker" << 'EOF2'
echo "docker $*"
EOF2
  touch "$REPO/.env"

  PATH="$bin:$PATH" run -0 task 20 stack/up

  [[ $output == *'up --build -d --no-deps --renew-anon-volumes web'* ]]
  [[ $output == *'-f '*'docker-compose.dev.yml up --build -d'$'\n'* ]]
}

@test "db:check-schema asks psql for tuples only, so that its count is the fingerprint rows" {
  local bin="$BATS_TEST_TMPDIR/bin"

  mkdir -p "$bin" "$REPO/db/init" "$REPO/db/migrations"
  touch "$REPO/db/init/01_init.sql" "$REPO/db/schema_snapshot.sql" "$REPO/db/migrations/2026-01-01_01_none.sql"
  fake_program "$bin/docker" << 'EOF2'
case " $* " in
  *" -tA "*) printf 'a\nb\nc\n' ;;
  *) printf 'col\n---\na\nb\nc\n(3 rows)\n\n' ;;
esac
EOF2

  PATH="$bin:$PATH" run -0 task 20 db/check-schema

  [[ $output == *'Identical schemas, 3 objects compared'* ]]
}

# The fake keeps the rows and the executed statements separately, so a replay cannot hide behind a unique name.
fake_database() {
  local bin="$BATS_TEST_TMPDIR/bin"

  mkdir -p "$bin" "$BATS_TEST_TMPDIR/db/migrations"
  cp -R "$REPO/tools" "$BATS_TEST_TMPDIR/tools"
  export REPO=$BATS_TEST_TMPDIR
  export PATH="$bin:$PATH"
  touch "$REPO/history" "$REPO/played"
  echo 'SELECT 1;' > "$REPO/db/migrations/01.sql"

  fake_program "$bin/docker" << 'EOF'
case " $* " in
  *" pg_restore "*" --file=/dev/null "*) grep -qx 'CREATE TABLE old_table (id int);'; exit $? ;;
  *" pg_restore "*" --file=- "*) cat; exit $? ;;
  *" psql "*" ON_ERROR_STOP=1 "*) ;;
  *) exit 2 ;;
esac

while IFS= read -r line; do
  case "$line" in
    'DROP SCHEMA IF EXISTS public CASCADE;') : > "$REPO/history" ;;
    'CREATE TABLE old_table (id int);') touch "$REPO/restored" ;;
    '\set migration '*) name=${line##* } ;;
    '\if :recorded') if grep -Fxq "$name" "$REPO/history"; then skip=no; else skip=yes; fi ;;
    '\else') if [ "$skip" = yes ]; then skip=no; else skip=yes; fi ;;
    '\endif') skip=no ;;
    *) [ "$skip" = yes ] && continue ;;
  esac

  case "$line" in
    '\echo Applying :migration') echo "Applying $name" ;;
    '\echo Skipping :migration') echo "Skipping $name" ;;
    'SELECT '[0-9]*';') echo "$line" >> "$REPO/played" ;;
    'FAIL;') exit 3 ;;
    'INSERT INTO schema_migration '*) echo "$name" >> "$REPO/history" ;;
  esac
done
EOF
}

@test "db:migrate skips recorded files on a second run" {
  fake_database
  run -0 task 10 db/migrate
  [[ $output == *'Applied: 01.sql'* ]]

  run -0 task 10 db/migrate

  [[ $output == *'Applied: none'*'Already applied: 01.sql'* ]]
  [[ $(< "$REPO/played") == 'SELECT 1;' ]]
}

@test "db:migrate stops at the first failure and retries from that file" {
  fake_database
  echo 'FAIL;' > "$REPO/db/migrations/02.sql"
  echo 'SELECT 3;' > "$REPO/db/migrations/03.sql"

  run -1 task 10 db/migrate

  [[ $output == *'02.sql'* ]]
  [[ $(< "$REPO/history") == '01.sql' ]]
  [[ $(< "$REPO/played") == 'SELECT 1;' ]]

  echo 'SELECT 2;' > "$REPO/db/migrations/02.sql"
  run -0 task 10 db/migrate
  [[ $(< "$REPO/played") == $'SELECT 1;\nSELECT 2;\nSELECT 3;' ]]
}

@test "db:migrate plays only a new file" {
  fake_database
  run -0 task 10 db/migrate
  echo 'SELECT 2;' > "$REPO/db/migrations/02.sql"

  run -0 task 10 db/migrate

  [[ $output == *'Applied: 02.sql'*'Already applied: 01.sql'* ]]
  [[ $(< "$REPO/played") == $'SELECT 1;\nSELECT 2;' ]]
}

@test "db:restore removes newer migration history before migrating an older dump" {
  fake_database
  run -0 task 10 db/migrate
  echo 'CREATE TABLE old_table (id int);' > "$REPO/older.dump"

  run -0 task 10 db/restore "$REPO/older.dump" <<< restore

  [[ -f $REPO/restored && ! -s $REPO/history ]]
  run -0 task 10 db/migrate
  [[ $(< "$REPO/played") == $'SELECT 1;\nSELECT 1;' ]]
}

@test "db:restore keeps the schema on cancellation or an unreadable dump" {
  fake_database
  run -0 task 10 db/migrate
  echo 'bad data' > "$REPO/broken.dump"

  run -1 task 10 db/restore "$REPO/broken.dump" <<< no
  [[ $output == *'Cancelled.'* ]]

  run -1 task 10 db/restore "$REPO/broken.dump" <<< restore
  [[ $output == *'Cannot read'* ]]
  [[ $(< "$REPO/history") == '01.sql' ]]
}
