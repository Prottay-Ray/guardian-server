#!/usr/bin/env bash
# Builds the image of a release for amd64 and arm64 and pushes it, for example
#   release-image.sh v1.2.3 ghcr.io/prottay-ray/<name>
# pushes 1.2.3 and 1.2, and v1.2.3-rc.1 pushes only 1.2.3-rc.1. There is no "latest", because nobody should update by
# accident. A version that exists already is refused, because it never changes.
# BUILDX_BUILDER can name a builder to use instead of a new one. In GitHub Actions, the output "digest" names what was
# pushed.
# guardian-server and guardian-console have the same file. test-release-image.sh tests it.
set -euo pipefail

fail() {
  echo "${GITHUB_ACTIONS:+::error::}$1" >&2
  exit 1
}

# "Not found" has to be said clearly. A registry that is down or refuses to answer must not look like it.
exists() {
  local answer
  if answer="$(docker buildx imagetools inspect "$1" 2>&1)"; then
    return 0
  fi
  [[ "$answer" == *": not found" ]] ||
    fail "Nobody knows whether $1 exists already. The registry says: ${answer##*$'\n'}"
  return 1
}

tag="${1:-}"
image="${2:-}"
[[ -n "$image" ]] || fail "Usage: release-image.sh <tag> <image>"
number='(0|[1-9][0-9]*)'
[[ "$tag" =~ ^v($number\.$number)\.$number(-rc\.[1-9][0-9]*)?$ ]] ||
  fail "\"$tag\" is no tag such as v1.0.0 or v1.0.0-rc.1"
version="${tag#v}"
minor="${BASH_REMATCH[1]}"
patch="${BASH_REMATCH[4]}"
candidate="${BASH_REMATCH[5]}"

cd "$(dirname "$0")/../.."
revision="$(git rev-parse HEAD)"
[[ -z "$(git status --porcelain)" ]] || fail "There are changes that are not committed, so nobody could build this again"

if exists "$image:$version"; then
  fail "$image:$version exists already, and a released version never changes. Choose a new version"
fi

tags=(--tag "$image:$version")
if [[ -n "$candidate" ]]; then
  also="It is a release candidate for testing, so \`$minor\` does not lead to it."
elif ! exists "$image:$minor"; then
  tags+=(--tag "$image:$minor")
  also="Also as \`$image:$minor\`."
else
  # A fix for an old version can come after a newer one.
  newest="$(docker buildx imagetools inspect "$image:$minor" --format '{{json .Image}}' |
    jq --raw-output 'first(.. | objects | .Labels? // empty | ."org.opencontainers.image.version" // empty)')"
  [[ "$newest" =~ ^${minor//./\\.}\.$number$ ]] || fail "$image:$minor does not say which version it is, but \"$newest\""
  if ((patch > BASH_REMATCH[1])); then
    tags+=(--tag "$image:$minor")
    also="Also as \`$image:$minor\`, which was $newest before."
  else
    also="\`$image:$minor\` stays at $newest, because that is newer."
  fi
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
  "${tags[@]}" \
  --metadata-file "$work/metadata.json" \
  --push \
  .

digest="$(jq --raw-output '."containerimage.digest"' "$work/metadata.json")"
[[ "$digest" == sha256:* ]] || fail "The image was pushed, but its digest is unknown"
echo "digest=$digest" >>"${GITHUB_OUTPUT:-/dev/null}"
tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}" <<END
### $image:$version

\`\`\`
docker pull $image:$version@$digest
\`\`\`

For linux/amd64 and linux/arm64, from commit $revision. $also
END
