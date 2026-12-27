#!/usr/bin/env bash
# Tests and builds the plugin into target/ (in Docker, so Java isn't needed).
set -euo pipefail

ROOT=$(cd "$(dirname "$0")" && pwd)
VERSION=$(sed -n 's:^    <version>\(.*\)</version>$:\1:p' "$ROOT/pom.xml")

docker run --rm -v "$ROOT:/src" -v small-blocks-maven:/root/.m2 -w /src \
    maven:3.9.11-eclipse-temurin-25 sh -c "mvn -q -B clean package; code=\$?; chown -R $(id -u):$(id -g) target; exit \$code"
echo "Built target/SmallBlocks-$VERSION.jar"
