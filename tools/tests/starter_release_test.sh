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
for version in "$first" "$second"; do
    jar tf "$repo/com/scaffold/dictionary-starter/$version/dictionary-starter-$version.jar" > "$temp/dictionary-jar.txt"
    grep -Fx 'db/scaffold/dictionary/V4__dict.sql' "$temp/dictionary-jar.txt"
    grep -Fx 'META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports' "$temp/dictionary-jar.txt"
    jar tf "$repo/com/scaffold/audit-starter/$version/audit-starter-$version.jar" > "$temp/audit-jar.txt"
    grep -Fx 'db/scaffold/audit/V2__operation_log.sql' "$temp/audit-jar.txt"
    grep -Fx 'db/scaffold/audit/V3__login_log.sql' "$temp/audit-jar.txt"
    grep -Fx 'META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports' "$temp/audit-jar.txt"
    jar tf "$repo/com/scaffold/account-starter/$version/account-starter-$version.jar" > "$temp/account-jar.txt"
    grep -Fx 'db/scaffold/account/V1__accounts.sql' "$temp/account-jar.txt"
    grep -Fx 'META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports' "$temp/account-jar.txt"
done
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
    if grep -Eq 'BOOT-INF/lib/(dictionary|audit|account)-starter-' "$temp/jar.txt"; then
        echo 'The generated application unexpectedly includes a management starter' >&2
        exit 1
    fi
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

awk '
    /<\/dependencies>/ {
        print "        <dependency>"
        print "            <groupId>com.scaffold</groupId>"
        print "            <artifactId>dictionary-starter</artifactId>"
        print "        </dependency>"
        print "        <dependency>"
        print "            <groupId>com.scaffold</groupId>"
        print "            <artifactId>audit-starter</artifactId>"
        print "        </dependency>"
        print "        <dependency>"
        print "            <groupId>com.scaffold</groupId>"
        print "            <artifactId>account-starter</artifactId>"
        print "        </dependency>"
    }
    {print}' "$pom" > "$temp/management-pom.xml"
mv -- "$temp/management-pom.xml" "$pom"
mvn -B -ntp -f "$app/backend/pom.xml" package
jar tf "$app/backend/app/target/app.jar" > "$temp/jar.txt"
grep -Fx "BOOT-INF/lib/dictionary-starter-$second.jar" "$temp/jar.txt"
grep -Fx "BOOT-INF/lib/audit-starter-$second.jar" "$temp/jar.txt"
grep -Fx "BOOT-INF/lib/account-starter-$second.jar" "$temp/jar.txt"
printf 'PASS fixed-version Maven release, no overwrite, dependency upgrade and management opt-in\n'
