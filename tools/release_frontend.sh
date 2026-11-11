#!/usr/bin/env bash
# Pack the public Vite/TypeScript libraries without changing the workspace.
set -euo pipefail
root=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd -P)
version=${1:-}
if [ "$#" -ne 2 ] || ! [[ "$version" =~ ^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$ ]]; then
    echo 'Usage: bash tools/release_frontend.sh X.Y.Z RELEASE_DIRECTORY' >&2
    exit 2
fi
mkdir -p -- "$2"
output=$(cd -- "$2" && pwd -P)
destination="$output/$version"
# Reserve the version before packaging; never overwrite or merge releases.
mkdir -- "$destination" || { echo "Release already exists or cannot be created: $destination" >&2; exit 1; }
stage=
committed=false
cleanup() {
    [ -z "$stage" ] || rm -rf -- "$stage"
    [ "$committed" = true ] || rm -rf -- "$destination"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
stage=$(mktemp -d)
for module in types auth request locales utils; do
    source="$root/frontend/packages/$module"
    package="$stage/$module"
    mkdir -p -- "$package"
    cp -- "$source/package.json" "$package/package.json"
    cp -- "$root/LICENSE" "$package/LICENSE"
    find "$source/src" -type f ! -name '._*' ! -name '.DS_Store' -print0 > "$stage/files"
    while IFS= read -r -d '' file; do
        target="$package/${file#"$source/"}"
        mkdir -p -- "$(dirname -- "$target")"
        cp -- "$file" "$target"
    done < "$stage/files"

    (
        cd -- "$package"
        export npm_config_cache="$stage/npm-cache"
        npm pkg delete private devDependencies scripts
        npm pkg set "version=$version" 'files[0]=src'
        case "$module" in
            auth) npm pkg set "dependencies.@fs/types=$version";;
            request) npm pkg set "dependencies.@fs/types=$version" "dependencies.@fs/auth=$version";;
        esac
        # Refuse to package unhandled workspace links if a package gains new dependencies.
        if grep -q 'workspace:' package.json; then
            echo "Unhandled workspace dependency in @fs/$module" >&2
            exit 1
        fi
        npm pack --ignore-scripts --pack-destination "$destination"
    )
done
committed=true
printf 'Packed @fs packages %s in %s\n' "$version" "$destination"
