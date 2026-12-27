#!/usr/bin/env bash
# Deploys a release on the server. The self-hosted runner of the Release workflow runs it from its checkout of the
# release; the owner runs it by hand to deploy again or to go back to an earlier release
# (docs/operations/deployment.md). The deployment is the clone NOVELREALM_HOME (~/novelrealm by default) that
# tools/server/setup.sh set up: its .env, its backups and the record of the deployed release stay there from one
# release to the next.
set -euo pipefail

readonly HOME_DIR=${NOVELREALM_HOME:-$HOME/novelrealm}
readonly IMAGES=${NOVELREALM_IMAGES:-ghcr.io/novel-realm/novel-realm}
readonly PROBE_SECONDS=${PROBE_SECONDS:-180}
readonly DEPLOYED=$HOME_DIR/.deployed
readonly BACKUPS=$HOME_DIR/db/backups
# The log of the API of a failed release, which going back removes with its container. It may name members, so it stays
# on the server, in the folder of the backups, and never reaches the public log of the workflow.
readonly FAILED_LOG=$BACKUPS/failed-deployment.log

# What a failure puts back, set by main and by the steps as they go: the release deployed before, the dump of the
# database taken once the site was closed, and whether the migrations may have changed that database.
previous=''
backup=''
migrating=false

usage() {
  cat << 'EOF'
Usage: bash tools/server/deploy.sh <tag> [app-version], such as v1.3.0

1. Pulls the images of the release from GHCR, then moves the clone to the tag. The site still answers.
2. Closes the site: stops the tunnel, the web site and the API, so that nobody writes any more.
3. Backs up the database and the uploads, when the stack runs.
4. Moves the database to the PostgreSQL major of the release when it is still on the former one, into a new volume
   (docs/runbooks/upgrade-postgresql.md).
5. Runs the migrations of db/migrations, hands the uploads over to the user the API image runs as, then starts the API.
6. Opens the site once the API answers: the web site first, then the tunnel.

When a step fails, the backup of step 3 is put back if the migrations had started, the previous release starts again,
and the script fails. When the backup cannot be put back, the site stays closed: the previous release would run on a
database it does not know (docs/runbooks/restore-a-backup.md).
EOF
}

fail() {
  echo "$*" >&2
  exit 1
}

# docker compose on the stack of a release, with the tunnel when the .env holds its token.
release_compose() {
  local version=$1
  local profiles=()

  shift
  if grep -qs '^CLOUDFLARE_TUNNEL_TOKEN=.' "$HOME_DIR/.env"; then
    profiles=(--profile tunnel)
  fi

  NOVELREALM_VERSION=$version NOVELREALM_IMAGES=$IMAGES docker compose -p novelrealm \
    --project-directory "$HOME_DIR" -f "$HOME_DIR/docker-compose.yml" -f "$HOME_DIR/docker-compose.release.yml" \
    "${profiles[@]}" "$@"
}

# The container of a service of the stack, when it runs.
running() {
  local service=$1

  docker ps -q --filter label=com.docker.compose.project=novelrealm \
    --filter "label=com.docker.compose.service=$service"
}

# Stops all that lets a member write, the way in first. The database keeps running, for the backup.
close_site() {
  local service container

  for service in cloudflared web api; do
    container=$(running "$service") || return 1
    if [[ -n $container ]]; then
      docker stop "$container" > /dev/null || return 1
    fi
  done
}

back_up_if_running() {
  local container
  local dumps

  container=$(running postgres) || return 1
  if [[ -z $container ]]; then
    echo "No database runs: nothing to back up."
    return 0
  fi

  bash "$HOME_DIR/tools/tasks/db/backup" || return 1

  # The date in their names sorts the dumps, the one just written last.
  dumps=("$BACKUPS"/novelrealm_*.dump)
  backup=${dumps[-1]}
}

pull_images() {
  local version=$1

  local image

  for image in "$IMAGES-api:$version" "$IMAGES-web:$version"; do
    docker pull --quiet "$image" > /dev/null \
      || fail "No image $image on GHCR (or docker is not logged in to ghcr.io): nothing was deployed."
  done
}

# Manual redeploys and rollbacks use the app version recorded when this image was built.
# Before the label existed, every release carried its own APK.
image_app_version() {
  local version=$1
  local label

  label=$(docker image inspect --format '{{with index .Config.Labels "com.novelrealm.app-version"}}{{.}}{{end}}' \
    "$IMAGES-api:$version") || return 1
  echo "${label:-$version}"
}

# Moves the clone to the tag; returns 1 when it cannot. A tag the clone already holds needs no network, so that going
# back works while GitHub does not answer.
check_out() {
  local tag=$1
  local changes

  git -C "$HOME_DIR" fetch --quiet --tags --force origin \
    || git -C "$HOME_DIR" rev-parse --quiet --verify "refs/tags/$tag" > /dev/null || return 1
  changes=$(git -C "$HOME_DIR" status --porcelain --untracked-files=no) || return 1
  if [[ -n $changes ]]; then
    echo "The clone $HOME_DIR has local changes, which a release would overwrite: git -C $HOME_DIR status." >&2
    return 1
  fi

  git -C "$HOME_DIR" checkout --quiet --detach "$tag"
}

# The API image runs as the user novelrealm, who owns the uploads folder of the image, and a new volume takes that
# owner. A volume that an image running as root filled keeps root as the owner of its folders, where the API could not
# add a file: the image hands them over as root before the API starts, at every deployment, which changes nothing on a
# volume already handed over.
hand_over_uploads() {
  local version=$1

  release_compose "$version" run --rm --no-deps -T --user root --entrypoint chown api -R novelrealm:novelrealm \
    /app/uploads
}

# The database, the migrations, the uploads and the API behind closed doors, then the site, and the tunnel last: until
# the API answers, nobody can write into a database that a failure would take back. Returns 1 at the first step that
# fails.
start_release() {
  local version=$1

  release_compose "$version" up -d --no-build --wait postgres || return 1
  migrating=true
  bash "$HOME_DIR/tools/tasks/db/migrate" || return 1
  hand_over_uploads "$version" || return 1
  release_compose "$version" up -d --no-build api || return 1
  wait_until_answers "$version" api 8080 || return 1
  release_compose "$version" up -d --no-build web || return 1
  wait_until_answers "$version" web 80 || return 1
  release_compose "$version" up -d --no-build
}

# Answers yes once a service answers for the API, and the web site with its home page too: /api/users/me without a
# session is 401 from a running API, and 502 from the nginx of the web site while the API starts.
answers() {
  local version=$1
  local service=$2
  local port=$3
  local published status

  published=$(release_compose "$version" port "$service" "$port") || return 1
  if [[ $service == web ]]; then
    curl --silent --fail --output /dev/null "http://127.0.0.1:${published##*:}/" || return 1
  fi

  status=$(curl --silent --output /dev/null --write-out '%{http_code}' \
    "http://127.0.0.1:${published##*:}/api/users/me")
  [[ $status == 401 ]]
}

wait_until_answers() {
  local version=$1
  local service=$2
  local port=$3
  local deadline=$((SECONDS + PROBE_SECONDS))

  until answers "$version" "$service" "$port"; do
    if ((SECONDS >= deadline)); then
      echo "The service $service of $version does not answer after ${PROBE_SECONDS}s." >&2
      return 1
    fi

    sleep 5
  done
}

# The clone is still on the release that failed, whose task knows how to take back all its migrations added.
restore_backup() {
  if [[ -z $backup ]]; then
    echo "No backup was taken: the database did not run before this deployment." >&2
    return 1
  fi

  close_site || return 1
  echo "Putting $backup back." >&2
  echo restore | bash "$HOME_DIR/tools/tasks/db/restore" "$backup"
}

roll_back() {
  if [[ $migrating == true ]] && ! restore_backup; then
    close_site || true
    echo "The database holds changes of the release that failed, so the site stays closed:" \
      "docs/runbooks/restore-a-backup.md#after-a-failed-deployment says what to run." >&2
    return 0
  fi

  if [[ -z $previous ]]; then
    echo "No previous release recorded in $DEPLOYED: start the former stack by hand" \
      "(docs/runbooks/publish-a-release.md)." >&2
    return 0
  fi

  echo "Starting $previous again." >&2
  if ! NOVELREALM_APP_VERSION=$(image_app_version "${previous#v}") || ! check_out "$previous" \
    || ! release_compose "${previous#v}" up -d --no-build || ! wait_until_answers "${previous#v}" web 80; then
    echo "$previous did not start either: docs/runbooks/publish-a-release.md says how to start it by hand." >&2
  fi
}

# Ends a deployment that closed the site. A second signal no longer interrupts it: it would leave the site closed.
abandon() {
  trap '' INT TERM
  if ! mkdir -p "$BACKUPS" || ! docker logs novelrealm-api > "$FAILED_LOG" 2>&1; then
    echo "The log of the API could not be kept in $FAILED_LOG." >&2
  fi

  roll_back
  fail "$*"
}

main() {
  local tag=${1:-}
  local app_version=${2:-}

  case $tag in
    -h | --help)
      usage
      return 0
      ;;
    *) ;;
  esac

  if [[ ! $tag =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
    usage >&2
    exit 2
  fi

  [[ -f $HOME_DIR/.env ]] \
    || fail "No $HOME_DIR/.env: set the server up first, with mise server:install" \
      "(docs/runbooks/set-up-the-deployment.md)."
  if [[ -f $DEPLOYED ]]; then
    previous=$(< "$DEPLOYED")
  fi

  pull_images "${tag#v}"
  if [[ -z $app_version ]]; then
    app_version=$(image_app_version "${tag#v}") || fail "Could not read the app version from the API image."
  fi

  [[ $app_version =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || fail "Invalid app version: $app_version."
  export NOVELREALM_APP_VERSION=$app_version
  check_out "$tag" || fail "The clone $HOME_DIR cannot move to $tag: nothing was deployed."

  trap 'abandon "The deployment of $tag was interrupted."' INT TERM
  close_site || abandon "The site could not be closed: nothing was deployed."
  back_up_if_running || abandon "The backup failed: nothing was deployed."
  bash "$HOME_DIR/tools/tasks/db/upgrade" \
    || abandon "The database did not move to the PostgreSQL of the release: nothing was deployed" \
      "(docs/runbooks/upgrade-postgresql.md)."
  start_release "${tag#v}" \
    || abandon "The deployment of $tag failed: $FAILED_LOG holds the log of the API."
  trap - INT TERM

  echo "$tag" > "$DEPLOYED"
  echo "Deployed $tag."
}

main "$@"
