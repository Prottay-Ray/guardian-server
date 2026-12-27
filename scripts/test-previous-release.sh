#!/bin/sh
# During an update, the previous release runs on the new schema. This runs its own tests on it.
# Docker has to be running. Usage: scripts/test-previous-release.sh [<commit or tag of the previous release>]
set -eu

cd "$(git rev-parse --show-toplevel)"
migrations=src/main/resources/db/migration
previous=${1:-$(git describe --tags --abbrev=0 --match 'v*' 2>/dev/null || true)}
# Until the first release, the state before the newest migration takes its place.
[ -n "$previous" ] || previous="$(git log -1 --format=%H --diff-filter=A -- "$migrations")^"

changed=$(git diff --name-status "$previous" -- "$migrations" | grep -v '^A' || true)
if [ -n "$changed" ]; then
    echo "Migrations of $previous are different now, but a migration never changes:" >&2
    echo "$changed" >&2
    exit 1
fi
if git diff --quiet "$previous" -- "$migrations"; then
    echo "There is no new migration since $previous"
    exit 0
fi

# V24 takes away names that no release ever had, so what came before it cannot run on it. This exception ends with the
# first release, or with the next migration.
if [ -z "${1:-}" ] && [ -z "$(git tag --list 'v*')" ] \
    && [ "$(git diff --name-only "$previous" -- "$migrations")" = "$migrations/V24__remove_leftovers.sql" ]; then
    echo "Skipped: V24 is only for the time before the first release, so there is no previous release to test"
    exit 0
fi

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
git archive "$previous" | tar -x -C "$work"
cp "$migrations"/*.sql "$work/$migrations/"
echo "Testing $previous with $(git diff --name-only "$previous" -- "$migrations" | xargs -n1 basename | xargs)"
cd "$work"
./gradlew test --tests '*.integration.*'
echo "The previous release works on the newest schema"
