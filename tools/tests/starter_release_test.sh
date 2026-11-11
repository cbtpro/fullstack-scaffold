#!/usr/bin/env bash
# Integration test: a generated app switches Starter releases without rewriting source.
set -euo pipefail
root=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd -P)
temp=$(mktemp -d)
trap 'rm -rf -- "$temp"' EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
repo="$temp/repository"
release_base="0.$(date +%s)"
first="$release_base.0"
second="$release_base.1"
app="$temp/consumer"
artifacts=(common auth-starter captcha-starter id-starter storage-starter)

bash "$root/tools/release_starters.sh" "$first" "$repo"
bash "$root/tools/release_starters.sh" "$second" "$repo"
cp -- "$repo/com/scaffold/common/$first/common-$first.jar" "$temp/original.jar"
if bash "$root/tools/release_starters.sh" "$first" "$repo"; then
    echo 'Existing release should not be overwritten' >&2
    exit 1
fi
cmp "$temp/original.jar" "$repo/com/scaffold/common/$first/common-$first.jar"
bash "$root/tools/init_project.sh" --name release-consumer --package org.example.consumer \
    --output "$app" --frontend none --modules auth captcha id storage --starter-version "$first" --starter-repository "file://$repo"

build() {
    mvn -B -ntp -f "$app/backend/pom.xml" clean package
    jar tf "$app/backend/app/target/app.jar" > "$temp/jar.txt"
    for artifact in "${artifacts[@]}"; do
        grep -Fx "BOOT-INF/lib/$artifact-$1.jar" "$temp/jar.txt"
        test ! -d "$app/backend/$artifact"
    done
    if [ -n "${2:-}" ]; then
        for artifact in "${artifacts[@]}"; do
            ! grep -Fxq "BOOT-INF/lib/$artifact-$2.jar" "$temp/jar.txt"
        done
    fi
    bash "$root/tools/tests/smoke_project.sh" "$app" --full
}

build "$first"
cp -R -- "$app/backend/app/src" "$temp/original-source"
pom="$app/backend/app/pom.xml"
awk -v old="$first" -v release="$second" '
    index($0, "<version>" old "</version>") {
        sub(/<version>[^<]+<\/version>/, "<version>" release "</version>")
    }
    {print}' "$pom" > "$temp/new-pom.xml"
mv -- "$temp/new-pom.xml" "$pom"
build "$second" "$first"
diff -qr "$temp/original-source" "$app/backend/app/src"
printf 'PASS fixed-version Maven release, no overwrite, dependency upgrade and unchanged business source\n'
