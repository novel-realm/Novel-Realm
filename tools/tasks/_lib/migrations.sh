# shellcheck shell=bash

# A session lock spans the commits and concurrent index builds in the files. Take it before creating the table.
migration_input() {
  local directory=$1
  local file name
  local LC_ALL=C

  cat << 'SQL' || return 1
SET client_min_messages = warning;
SELECT pg_advisory_lock(hashtext('novelrealm.schema_migration')) AS locked \gset
CREATE TABLE IF NOT EXISTS schema_migration (
    name text PRIMARY KEY,
    applied_at timestamptz NOT NULL DEFAULT now()
);
SQL

  for file in "$directory"/*.sql; do
    name=${file##*/}
    [[ $name =~ ^[a-zA-Z0-9_.-]+$ ]] || fail "Invalid migration filename: $name"

    printf '\\set migration %s\n' "$name" || return 1
    cat << 'SQL' || return 1
SELECT EXISTS (SELECT FROM schema_migration WHERE name = :'migration') AS recorded \gset
\if :recorded
\echo Skipping :migration
\else
\echo Applying :migration
SQL
    cat -- "$file" || return 1
    cat << 'SQL' || return 1

INSERT INTO schema_migration (name) VALUES (:'migration');
\endif
SQL
  done
}

run_migrations() {
  local database=$1
  local directory=$2
  local input output

  input=$(migration_input "$directory") || fail "Could not read the migrations."
  output=$(compose exec -T postgres psql -X -U novelrealm -d "$database" -v ON_ERROR_STOP=1 -q <<< "$input") \
    || fail "Migration failed. Last step: ${output##*$'\n'}"

  awk '
    /^Applying / { played = played " " $2 }
    /^Skipping / { skipped = skipped " " $2 }
    END { print "Applied:" (played ? played : " none")
          print "Already applied:" (skipped ? skipped : " none") }
  ' <<< "$output"
}
