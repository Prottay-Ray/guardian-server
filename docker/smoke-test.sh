#!/bin/sh
# Starts an image the way a careful operator would: without root, without capabilities and with a read-only
# file system. Checks that it becomes healthy, answers, and stops cleanly. Removes everything it started.
set -eu

image=${1:?"Usage: docker/smoke-test.sh <image>"}
name=${SMOKE_TEST_NAME:-guardian-smoke-test}
password=$(openssl rand -hex 16)

clean_up() {
    docker rm --force --volumes "$name-server" "$name-postgres" "$name-redis" >/dev/null 2>&1 || true
    docker network rm "$name" >/dev/null 2>&1 || true
}

fail() {
    echo "$1" >&2
    docker logs "$name-server" 2>&1 | tail -n 50 >&2
    exit 1
}

clean_up
trap clean_up EXIT

docker network create "$name" >/dev/null
docker run --detach --name "$name-postgres" --network "$name" \
    --env POSTGRES_DB=guardian --env POSTGRES_USER=guardian --env POSTGRES_PASSWORD="$password" \
    postgres:17-alpine >/dev/null
docker run --detach --name "$name-redis" --network "$name" redis:7-alpine >/dev/null
# During its first start, PostgreSQL listens on the socket only, so this asks over TCP.
until docker exec "$name-postgres" pg_isready --host 127.0.0.1 --username guardian >/dev/null 2>&1; do sleep 1; done

docker run --detach --name "$name-server" --network "$name" \
    --read-only --tmpfs /tmp --cap-drop ALL --security-opt no-new-privileges --memory 768m \
    --env GUARDIAN_DB_URL="jdbc:postgresql://$name-postgres:5432/guardian" \
    --env GUARDIAN_DB_PASSWORD="$password" \
    --env GUARDIAN_REDIS_HOST="$name-redis" \
    --env GUARDIAN_MASTER_KEY="$(openssl rand -base64 32)" \
    "$image" >/dev/null

for attempt in $(seq 1 90); do
    health=$(docker inspect --format '{{.State.Health.Status}}' "$name-server")
    [ "$health" = healthy ] && break
    [ "$(docker inspect --format '{{.State.Running}}' "$name-server")" = true ] || fail "The server stopped"
    sleep 1
done
[ "$health" = healthy ] || fail "The server did not become healthy"

[ "$(docker exec "$name-server" id -u)" != 0 ] || fail "The server runs as root"
docker exec "$name-server" wget --quiet --output-document=- http://127.0.0.1:8080/actuator/health/liveness |
    grep --quiet UP || fail "The liveness probe does not answer"

docker stop --time 45 "$name-server" >/dev/null
# 143 is 128 + SIGTERM: the JVM ran its shutdown hooks and ended by itself. 137 would mean that it was killed.
exit_code=$(docker inspect --format '{{.State.ExitCode}}' "$name-server")
[ "$exit_code" = 143 ] || fail "The server did not stop cleanly: exit code $exit_code"
docker logs "$name-server" 2>&1 | grep --quiet "Graceful shutdown complete" || fail "The server did not finish its requests"

echo "The image starts, is healthy after $attempt seconds, and stops cleanly"
