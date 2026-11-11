#!/usr/bin/env bash
set -euo pipefail
root=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd -P)
temp=$(mktemp -d)
trap 'rm -rf -- "$temp"' EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
first=1.0.0
second=1.0.1
releases="$temp/releases"
bash "$root/tools/release_frontend.sh" "$first" "$releases"
bash "$root/tools/release_frontend.sh" "$second" "$releases"
cp -- "$releases/$first/fs-types-$first.tgz" "$temp/original.tgz"
if bash "$root/tools/release_frontend.sh" "$first" "$releases"; then
    echo 'Existing release should not be overwritten' >&2
    exit 1
fi
cmp "$temp/original.tgz" "$releases/$first/fs-types-$first.tgz"

bash "$root/tools/init_project.sh" --name release-web --package org.example.release \
    --frontend vue --output "$temp/consumer"
cd "$temp/consumer/frontend"
cat >> src/main.js <<'JS'

import { createRequest } from '@fs/request';
import { getProfile, updateProfile } from '@fs/request/profile';
import { SUCCESS_CODE } from '@fs/types';
import { hasPermission } from '@fs/auth';
import { formatFileSize } from '@fs/utils';
import { createVueI18n, createReactI18n } from '@fs/locales';

window.starterSmoke = {
  request: createRequest({ baseURL: '/api' }),
  successCode: SUCCESS_CODE,
  allowed: hasPermission(['record:list'], 'record:list'),
  display: formatFileSize(1024),
  createVueI18n,
  createReactI18n,
  getProfile,
  updateProfile,
};
JS
cp -- src/main.js "$temp/main.js"

build() {
    local version=$1 module installed
    local archives=()
    for module in types auth request locales utils; do
        archives+=("$releases/$version/fs-$module-$version.tgz")
    done
    npm install --save-exact --ignore-scripts --no-audit --no-fund "${archives[@]}"
    for module in types auth request locales utils; do
        installed=$(cd "node_modules/@fs/$module" && npm pkg get version)
        [ "$installed" = "\"$version\"" ]
        ! grep -q 'workspace:' "node_modules/@fs/$module/package.json"
    done
    npm ls @fs/types @fs/auth @fs/request @fs/locales @fs/utils
    npm ci --ignore-scripts --no-audit --no-fund
    npm run build
}

build "$first"
build "$second"
cmp src/main.js "$temp/main.js"
printf 'PASS frontend package install, locked rebuild, upgrade and unchanged application source\n'
