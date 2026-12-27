#!/usr/bin/env bash
# Prints the changelog's entry for a release tag, after checking that the tag matches the version in pom.xml.
#   bash release-notes.sh v1.1.3
set -euo pipefail

cd "$(dirname "$0")"
version=$(sed -n 's:^    <version>\(.*\)</version>$:\1:p' pom.xml)
if [[ "${1:-}" != "v$version" ]]; then
    echo "The tag is '${1:-}', but pom.xml has version $version, so the tag should be v$version." >&2
    exit 1
fi
notes=$(awk -v heading="## $version" '$0 == heading { on = 1; next } /^## / { on = 0 } on' CHANGELOG.md)
if [[ -z "${notes//[[:space:]]/}" ]]; then
    echo "CHANGELOG.md has nothing under '## $version'." >&2
    exit 1
fi
printf '%s\n' "$notes" | sed '/./,$!d'
