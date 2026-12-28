#!/usr/bin/env bash
# Verify that a release tag points at the exact commit being built.
#
# Usage: verify-release-tag.sh <tag> <expected-commit-sha> [require-existing]
#
# - If the tag already exists on the remote, it must resolve (after peeling
#   annotated tags) to <expected-commit-sha>; otherwise the run fails before
#   anything is published under that tag.
# - If the tag does not exist yet, the run may continue only when
#   [require-existing] is not "true" (manual dispatch creating a new tag);
#   the release step then creates the tag at the build commit via
#   `gh release create --target "$GITHUB_SHA"`.
set -euo pipefail

tag="${1:-}"
expected_sha="${2:-}"
require_existing="${3:-false}"

if [ -z "$tag" ] || [ -z "$expected_sha" ]; then
  echo "::error::verify-release-tag.sh requires a tag and an expected commit SHA."
  exit 1
fi

# Ask the remote directly so a tag moved after checkout is still caught.
# The "^{}" line, when present, is the commit an annotated tag peels to.
remote_refs="$(git ls-remote origin "refs/tags/${tag}" "refs/tags/${tag}^{}")"

tag_sha="$(printf '%s\n' "$remote_refs" | TAG="$tag" awk '
  $2 == "refs/tags/" ENVIRON["TAG"]        { direct = $1 }
  $2 == "refs/tags/" ENVIRON["TAG"] "^{}"  { peeled = $1 }
  END { print (peeled != "" ? peeled : direct) }
')"

if [ -z "$tag_sha" ]; then
  if [ "$require_existing" = "true" ]; then
    echo "::error::Release tag '${tag}' was not found on the remote, but this run was triggered by pushing that tag."
    exit 1
  fi
  echo "Tag '${tag}' does not exist yet; it will be created at build commit ${expected_sha}."
  exit 0
fi

if [ "$tag_sha" != "$expected_sha" ]; then
  echo "::error::Release tag '${tag}' points at ${tag_sha}, but this run is building ${expected_sha}. Refusing to publish artifacts built from a different commit under '${tag}'."
  echo "Fix: dispatch the workflow from the tagged commit, or use a new version tag for the current commit. Do not move a published tag."
  exit 1
fi

echo "Verified: tag '${tag}' points at build commit ${expected_sha}."
if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
  echo "Release tag \`${tag}\` verified against build commit \`${expected_sha}\`." >> "$GITHUB_STEP_SUMMARY"
fi
