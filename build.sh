#!/usr/bin/env bash
# Builds and tests the SmallBlocks plugin (in Docker, so Java isn't needed).
#   bash small-blocks/build.sh           puts the jar in server/vendor and its sha256 in plugins.json
#   bash small-blocks/build.sh --check   only checks that the committed jar matches the source (CI)
set -euo pipefail

ROOT=$(cd "$(dirname "$0")/.." && pwd)
JAR=SmallBlocks.jar
VERSION=$(sed -n 's:^    <version>\(.*\)</version>$:\1:p' "$ROOT/small-blocks/pom.xml")

docker run --rm -v "$ROOT/small-blocks:/src" -v small-blocks-maven:/root/.m2 -w /src \
    maven:3.9.11-eclipse-temurin-25 sh -c "mvn -q -B clean package; code=\$?; chown -R $(id -u):$(id -g) target; exit \$code"
built=$ROOT/small-blocks/target/SmallBlocks-$VERSION.jar

if [[ "${1:-}" == --check ]]; then
    cmp "$built" "$ROOT/server/vendor/$JAR" || {
        echo "server/vendor/$JAR isn't built from this source: run bash small-blocks/build.sh and commit it." >&2
        exit 1
    }
    echo "server/vendor/$JAR matches the source."
    exit
fi

cp "$built" "$ROOT/server/vendor/$JAR"
sum=$(openssl dgst -sha256 -r "$built" | cut -d' ' -f1)
manifest=$ROOT/server/plugins.json
jq --indent 2 --arg version "$VERSION" --arg file "$JAR" --arg sum "$sum" '
    {name: "SmallBlocks", source: {type: "vendor"}, version: $version, file: $file, sha256: $sum} as $entry
    | if any(.plugins[]; .name == "SmallBlocks")
      then .plugins |= map(if .name == "SmallBlocks" then $entry else . end)
      else .plugins += [$entry] end' "$manifest" > "$manifest.new"
mv "$manifest.new" "$manifest"
echo "SmallBlocks $VERSION: server/vendor/$JAR and plugins.json updated."
