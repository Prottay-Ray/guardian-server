#!/usr/bin/env bash
# Builds the image of a release for amd64 and arm64 and pushes it, for example
#   release-image.sh v1.0.0 ghcr.io/prottay-ray/guardian-server
# pushes 1.0.0 and 1.0. There is no "latest", because nobody should update by accident. A version that exists
# already is refused, because it never changes. BUILDX_BUILDER can name a builder to use instead of a new one.
# FIRST_RELEASE=true is for an image that has never been published.
set -euo pipefail

fail() {
  echo "${GITHUB_ACTIONS:+::error::}$1" >&2
  exit 1
}

tag="${1:-}"
image="${2:-}"
[[ -n "$image" ]] || fail "Usage: release-image.sh <tag> <image>"
[[ "$tag" =~ ^v([0-9]+\.[0-9]+)\.[0-9]+$ ]] || fail "\"$tag\" is no tag such as v1.0.0"
version="${tag#v}"
minor="${BASH_REMATCH[1]}"

cd "$(dirname "$0")/../.."
revision="$(git rev-parse HEAD)"
[[ -z "$(git status --porcelain)" ]] || fail "There are changes that are not committed, so nobody could build this again"

# "Not found" has to be said clearly. A registry that is down or refuses to answer must not look like it.
if answer="$(docker buildx imagetools inspect "$image:$version" 2>&1)"; then
  fail "$image:$version exists already, and a released version never changes. Choose a new version"
elif [[ "$answer" == *"403 Forbidden"* ]]; then
  # ghcr.io says this about an image that was never published, but also when it only refuses to answer.
  [[ "${FIRST_RELEASE:-false}" == true ]] ||
    fail "The registry does not let anybody look for $image:$version. If the image has never been published, start again with first_release"
elif [[ "$answer" != *": not found" ]]; then
  fail "Nobody knows whether $image:$version exists already. The registry says: ${answer##*$'\n'}"
fi

work="$(mktemp -d)"
builder="${BUILDX_BUILDER:-}"
clean_up() {
  rm -rf "$work"
  [[ -n "${BUILDX_BUILDER:-}" || -z "$builder" ]] || docker buildx rm "$builder" >/dev/null || true
}
trap clean_up EXIT
# The usual builder of Docker can build only for one platform, and adds no SBOM.
[[ -n "$builder" ]] || builder="$(docker buildx create --driver docker-container)"

docker buildx build \
  --builder "$builder" \
  --platform linux/amd64,linux/arm64 \
  --build-arg VERSION="$version" \
  --label org.opencontainers.image.version="$version" \
  --label org.opencontainers.image.revision="$revision" \
  --sbom=true \
  --provenance=mode=max \
  --tag "$image:$version" \
  --tag "$image:$minor" \
  --metadata-file "$work/metadata.json" \
  --push \
  .

digest="$(jq --raw-output '."containerimage.digest"' "$work/metadata.json")"
[[ "$digest" == sha256:* ]] || fail "The image was pushed, but its digest is unknown"
tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}" <<END
### $image:$version

Also as \`$image:$minor\`, for linux/amd64 and linux/arm64, from commit $revision.

\`\`\`
$image:$version@$digest
\`\`\`
END
