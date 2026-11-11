#!/usr/bin/env bash
set -euo pipefail
root=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd -P)
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
generate() { bash "$root/tools/init_project.sh" --name test-project --package org.example.project "$@"; }

generate --output "$tmp/with spaces" --frontend react
mini="$tmp/with spaces"
[ -f "$mini/frontend/src/main.jsx" ]
[ ! -e "$mini/frontend/src/App.vue" ]
[ -d "$mini/backend/common" ]
[ -f "$mini/backend/app/src/main/java/org/example/project/Application.java" ]
[ ! -e "$mini/backend/auth-starter" ]
[ ! -e "$mini/backend/storage-starter" ]
! grep -Eq '<profiles>|<module>gateway-service|auth-starter' "$mini/backend/pom.xml"
! grep -q 'private/tmp' "$mini/frontend/package-lock.json"

generate --output "$tmp/full" --frontend vue --modules id captcha auth storage
[ -f "$tmp/full/frontend/src/App.vue" ]
[ ! -e "$tmp/full/frontend/src/main.jsx" ]
for module in auth captcha id storage; do
    [ -d "$tmp/full/backend/$module-starter/src/main" ]
    [ ! -e "$tmp/full/backend/$module-starter/src/test" ]
done
grep -Fq '${AUTH_JWT_SECRET:}' "$tmp/full/backend/app/src/main/resources/application.yml"
grep -Fq 'cache-mode: memory' "$tmp/full/backend/app/src/main/resources/application.yml"
grep -Fq 'scaffold.storage.enabled: ${STORAGE_ENABLED:false}' "$tmp/full/backend/app/src/main/resources/application.yml"

generate --output "$tmp/backend" --frontend none
[ ! -e "$tmp/backend/frontend" ]
generate --output "$tmp/versioned" --frontend none --modules auth \
    --starter-version 1.2.3 --starter-repository 'file:///tmp/starter%20repo'
test ! -d "$tmp/versioned/backend/auth-starter"
test ! -d "$tmp/versioned/backend/common"
grep -Fq '<version>1.2.3</version>' "$tmp/versioned/backend/app/pom.xml"
grep -Fq '<url>file:///tmp/starter%20repo</url>' "$tmp/versioned/backend/app/pom.xml"
if generate --output "$tmp/bad-url" --starter-version 1.2.3 --starter-repository 'https://example.org/<bad>'; then exit 1; fi
test ! -e "$tmp/bad-url"
mkdir "$tmp/existing"
printf 'keep\n' > "$tmp/existing/sentinel"
if generate --output "$tmp/existing"; then exit 1; fi
[ "$(cat "$tmp/existing/sentinel")" = keep ]
if generate --output "$tmp/invalid" --package example.class; then exit 1; fi
[ ! -e "$tmp/invalid" ]
if generate --output "$tmp/invalid" --modules unknown; then exit 1; fi
[ ! -e "$tmp/invalid" ]
printf 'PASS initializer selection, paths, validation and no overwrite\n'
