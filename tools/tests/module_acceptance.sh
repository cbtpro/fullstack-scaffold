#!/usr/bin/env bash
# P0 module boundaries; does not deploy or require external middleware.
set -euo pipefail
root=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd -P)
temp=$(mktemp -d)
trap 'rm -rf -- "$temp"' EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

mvn -B -ntp -f "$root/backend/pom.xml" -Pexample \
    -pl demo-service,captcha-starter,id-starter,storage-starter -am test
bash "$root/tools/tests/init_project_test.sh"
bash "$root/tools/init_project.sh" --name acceptance --package org.example.acceptance \
    --frontend none --modules auth captcha id storage --output "$temp/project"
mvn -B -ntp -f "$temp/project/backend/pom.xml" package
bash "$root/tools/tests/smoke_project.sh" "$temp/project" --full
bash "$root/tools/tests/smoke_project.sh" "$temp/project" --full --captcha-disabled
printf 'PASS selected modules, replacements and disabled captcha with authenticated records\n'
