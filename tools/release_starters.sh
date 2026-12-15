#!/usr/bin/env bash
# Assemble a Maven file repository containing fixed, immutable Starter versions.
set -euo pipefail
root=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd -P)
version=${1:-}
repo=${2:-}
if [ "$#" -ne 2 ] || ! [[ "$version" =~ ^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$ ]]; then
    echo 'Usage: bash tools/release_starters.sh X.Y.Z REPOSITORY_DIR' >&2
    exit 2
fi
mkdir -p -- "$repo"
repo=$(cd -- "$repo" && pwd -P)
lock="$repo/.scaffold-release.lock"
mkdir -- "$lock" || { echo "Release repository is locked: $repo" >&2; exit 1; }
stage=
published=()
committed=false
cleanup() {
    if [ "$committed" = false ]; then
        # Bash 3.2 treats an empty array as unset under nounset.
        for destination in ${published[@]+"${published[@]}"}; do rm -rf -- "$destination"; done
    fi
    [ -z "$stage" ] || rm -rf -- "$stage"
    rm -rf -- "$lock"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

management_artifacts=(dictionary-starter audit-starter account-starter)
artifacts=(fullstack-scaffold-backend common auth-starter captcha-starter id-starter storage-starter "${management_artifacts[@]}")
for artifact in "${artifacts[@]}"; do
    destination="$repo/com/scaffold/$artifact/$version"
    if [ -e "$destination" ] || [ -L "$destination" ]; then
        echo "Version already exists; refusing to overwrite: $artifact:$version" >&2
        exit 1
    fi
done

stage=$(mktemp -d)
bash "$root/tools/init_project.sh" --name starter-release --package org.example.release \
    --output "$stage/source" --frontend none --modules auth captcha id storage >/dev/null
backend="$stage/source/backend"
old=$(sed -n 's/^[[:space:]]*<version>\([^<]*\)<\/version>.*/\1/p' "$backend/pom.xml" | sed -n '1p')
# Replace only the parent version and the internal dependency pins. A downstream
# application's project.version must never become the version of its Starters.
awk -v old="$old" -v release="$version" -v management="${management_artifacts[*]}" '
    BEGIN { count = split(management, modules, " ") }
    /<module>app<\/module>/ {next}
    /<\/modules>/ {
        for (i = 1; i <= count; i++) print "        <module>" modules[i] "</module>"
    }
    /<\/dependencies>/ {
        for (i = 1; i <= count; i++) {
            print "            <dependency>"
            print "                <groupId>com.scaffold</groupId>"
            print "                <artifactId>" modules[i] "</artifactId>"
            print "                <version>" release "</version>"
            print "            </dependency>"
        }
    }
    { if ($0 ~ /<version>\$\{project.version\}<\/version>/ ||
          index($0, "<version>" old "</version>")) {
        sub(/<version>[^<]+<\/version>/, "<version>" release "</version>")
      }
      print
    }' "$backend/pom.xml" > "$stage/parent.xml"
mv -- "$stage/parent.xml" "$backend/pom.xml"
for artifact in "${management_artifacts[@]}"; do
    mkdir -p -- "$backend/$artifact"
    cp -- "$root/backend/$artifact/pom.xml" "$backend/$artifact/pom.xml"
    sources="$root/backend/$artifact/src/main"
    find "$sources" -type f ! -name '._*' ! -name '.DS_Store' -print0 > "$stage/sources"
    while IFS= read -r -d '' file; do
        target="$backend/$artifact/src/main/${file#"$sources/"}"
        mkdir -p -- "$(dirname -- "$target")"
        cp -- "$file" "$target"
    done < "$stage/sources"
done
for artifact in "${artifacts[@]:1}"; do
    awk -v old="$old" -v release="$version" '
        index($0, "<version>" old "</version>") {
            sub(/<version>[^<]+<\/version>/, "<version>" release "</version>")
        }
        {print}' "$backend/$artifact/pom.xml" > "$stage/child.xml"
    mv -- "$stage/child.xml" "$backend/$artifact/pom.xml"
    tests="$root/backend/$artifact/src/test"
    if [ -d "$tests" ]; then
        find "$tests" -type f ! -name '._*' ! -name '.DS_Store' -print0 > "$stage/tests"
        while IFS= read -r -d '' file; do
            target="$backend/$artifact/src/test/${file#"$tests/"}"
            mkdir -p -- "$(dirname -- "$target")"
            cp -- "$file" "$target"
        done < "$stage/tests"
    fi
done

mvn -B -ntp -f "$backend/pom.xml" deploy -Dmaven.install.skip=true \
    "-DaltDeploymentRepository=scaffold-stage::file://$stage/repository"

# Publish only exact-version files; consumers always pin a version and do not
# need Maven metadata for mutable ranges or SNAPSHOT lookups.
for artifact in "${artifacts[@]}"; do
    cp -R -- "$stage/repository/com/scaffold/$artifact/$version" "$lock/$artifact"
done
for artifact in "${artifacts[@]}"; do
    destination="$repo/com/scaffold/$artifact/$version"
    mkdir -p -- "$(dirname -- "$destination")"
    mv -- "$lock/$artifact" "$destination"
    published+=("$destination")
done
committed=true
printf 'Published %s to %s\n' "$version" "$repo"
