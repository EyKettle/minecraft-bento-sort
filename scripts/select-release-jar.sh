#!/usr/bin/env bash
# The exact selection step from .github/workflows/release.yml, runnable locally so
# the rule that picks the release jar can be checked without pushing a tag.
set -euo pipefail

RELEASE_TAG="${1:?usage: select-release-jar.sh <tag> [build-dir]}"
BUILD_DIR="${2:-build}"

mkdir -p release-artifacts
shopt -s nullglob
matches=()
for candidate in "$BUILD_DIR"/libs/bento-sort-*.jar; do
  case "$candidate" in
    *-sources.jar) ;;
    *) matches+=("$candidate") ;;
  esac
done
if (( ${#matches[@]} != 1 )); then
  printf 'Expected one primary jar, found %s: %s\n' \
    "${#matches[@]}" "${matches[*]:-none}" >&2
  exit 1
fi
cp "${matches[0]}" "release-artifacts/bento-sort-${RELEASE_TAG}.jar"
ls -l release-artifacts
