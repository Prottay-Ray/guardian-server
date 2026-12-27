#!/bin/sh
# During an update, the previous release runs on the new schema. This runs its own tests on it.
# Docker has to be running. Usage: scripts/test-previous-release.sh [<commit or tag of the previous release>]
set -eu

cd "$(git rev-parse --show-toplevel)"
migrations=src/main/resources/db/migration
# Not a release candidate, because nobody uses one in production. HEAD^, because a release has its own tag already.
previous=${1:-$(git describe --tags --abbrev=0 --match 'v*' --exclude '*-rc.*' HEAD^ 2>/dev/null || true)}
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

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
git archive "$previous" | tar -x -C "$work"
cp "$migrations"/*.sql "$work/$migrations/"
# These two migrate data of the past to the newest schema. The new release does that, and has its own tests for it.
rm -f "$work"/src/test/java/io/github/prottayray/guardian/server/integration/DataMigrationTest.java \
    "$work"/src/test/java/io/github/prottayray/guardian/server/integration/StartMigrationTest.java
echo "Testing $previous with $(git diff --name-only "$previous" -- "$migrations" | xargs -n1 basename | xargs)"
cd "$work"
./gradlew test --tests '*.integration.*'
echo "The previous release works on the newest schema"
