#!/usr/bin/env bash
# Tests release-image.sh with a small image and a registry on this computer. Nothing leaves it.
# guardian-server and guardian-console have the same file.
set -euo pipefail

script="$(cd "$(dirname "$0")" && pwd)/release-image.sh"
work="$(mktemp -d)"
name="release-image-test-$$"
clean_up() {
  docker buildx rm --force "$name" >/dev/null 2>&1 || true
  docker rm --force --volumes "$name" >/dev/null 2>&1 || true
  rm -rf "$work"
}
trap clean_up EXIT

fail() {
  echo "$1" >&2
  [[ ! -f "$work/output" ]] || tail -n 30 "$work/output" >&2
  exit 1
}

# The errors look the same everywhere, and the summary of a run in CI shows nothing of this test.
unset GITHUB_ACTIONS GITHUB_OUTPUT GITHUB_STEP_SUMMARY
export BUILDX_BUILDER="$name"

# The registry and the builder share a network, so "localhost" is the registry for both, and for this computer.
port="$(python3 -c 'import socket; s = socket.socket(); s.bind(("127.0.0.1", 0)); print(s.getsockname()[1])')"
image="localhost:$port/test"
docker run --detach --name "$name" --publish "127.0.0.1:$port:$port" --env REGISTRY_HTTP_ADDR=":$port" registry:3 >/dev/null
docker buildx create --name "$name" --driver docker-container --driver-opt "network=container:$name" >/dev/null
for _ in $(seq 1 30); do
  curl --silent --fail "http://localhost:$port/v2/" >/dev/null && break
  sleep 1
done

mkdir -p "$work/source/.github/scripts"
cd "$work/source"
cp "$script" .github/scripts/
# shellcheck disable=SC2016 # Docker replaces the variable, and not this script.
printf 'FROM scratch\nARG VERSION\nCOPY Dockerfile /version-$VERSION\n' >Dockerfile
git init --quiet
commit() {
  git add --all
  git -c user.name=test -c user.email=test@example.test -c commit.gpgsign=false commit --quiet --message test
}
commit

release() {
  .github/scripts/release-image.sh "$@" >"$work/output" 2>&1
}
accept() {
  release "$1" "$image" || fail "$1 is refused"
  grep --quiet --fixed-strings "$2" "$work/output" || fail "$1 does not say: $2"
  echo "ok: $1 is published. $2"
}
refuse() {
  if release "$1" "${3-$image}"; then
    fail "\"$1\" is accepted"
  fi
  grep --quiet --fixed-strings "$2" "$work/output" || fail "\"$1\" does not say: $2"
  echo "ok: \"$1\" is refused. $2"
}
digest_of() {
  docker buildx imagetools inspect "$image:$1" --format '{{json .Manifest.Digest}}'
}
expect_same() {
  [[ "$(digest_of "$1")" == "$(digest_of "$2")" ]] || fail "$1 should be $2"
}
expect_missing() {
  if digest_of "$1" >/dev/null 2>&1; then
    fail "$1 should not exist"
  fi
}

for wrong in "" 1.0.0 v1.0 v01.0.0 v1.0.0-rc v1.0.0-rc.0 v1.0.0-beta.1 "v1.0.0;ls"; do
  refuse "$wrong" "is no tag such as v1.0.0"
done
refuse v1.0.0 "Usage" ""

accept v1.2.0-rc.1 "It is a release candidate"
expect_missing 1.2
export GITHUB_OUTPUT="$work/github-output"
accept v1.2.0 "Also as \`$image:1.2\`"
expect_same 1.2 1.2.0
first="$(digest_of 1.2.0)"
refuse v1.2.0 "exists already"
[[ "$(<"$GITHUB_OUTPUT")" == "digest=${first//\"/}" ]] || fail "The output is not the digest of 1.2.0"
unset GITHUB_OUTPUT
refuse v1.2.0-rc.1 "exists already"

# 10 is more than 9, although it comes before it in the alphabet.
accept v1.2.9 "which was 1.2.0 before"
accept v1.2.10 "which was 1.2.9 before"
accept v1.2.3 "stays at 1.2.10"
accept v1.2.11-rc.1 "It is a release candidate"
expect_same 1.2 1.2.10
accept v1.3.0 "Also as \`$image:1.3\`"
accept v1.2.11 "which was 1.2.10 before"
expect_same 1.2 1.2.11
expect_same 1.3 1.3.0
[[ "$(digest_of 1.2.0)" == "$first" ]] || fail "1.2.0 has changed"
expect_missing latest

pushed="$(docker buildx imagetools inspect "$image:1.2.11")"
for platform in linux/amd64 linux/arm64; do
  grep --quiet "Platform: *$platform" <<<"$pushed" || fail "There is no image for $platform"
  for kind in SBOM Provenance; do
    [[ "$(docker buildx imagetools inspect "$image:1.2.11" --format "{{json (index .$kind \"$platform\")}}")" == "{"* ]] ||
      fail "The image for $platform has no $kind"
  done
done
echo "ok: both architectures, each with SBOM and provenance"

touch new
refuse v1.4.0 "not committed"
rm new
docker stop --time 5 "$name" >/dev/null
refuse v1.4.0 "Nobody knows whether"
echo "release-image.sh does what it should"
