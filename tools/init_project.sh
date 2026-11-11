#!/usr/bin/env bash
# Bash 3.2+; no package installation or network access.
set -euo pipefail
root=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd -P)
templates="$root/tools/templates"
name= package= output= starter_version= starter_repository= frontend=react selected=' '
usage() {
    echo '用法: bash tools/init_project.sh --name NAME --package JAVA.PACKAGE --output NEW_DIR [--frontend react|vue|none] [--modules auth captcha id storage] [--starter-version X.Y.Z] [--starter-repository URL]'
}
fail() { printf '初始化失败：%s\n' "$*" >&2; exit 1; }

while [ "$#" -gt 0 ]; do
    case "$1" in
        --name|--package|--output|--frontend|--starter-version|--starter-repository)
            [ "$#" -ge 2 ] && [[ "$2" != --* ]] || fail "$1 缺少参数"
            case "$1" in
                --name) name=$2;; --package) package=$2;; --output) output=$2;; --frontend) frontend=$2;; --starter-version) starter_version=$2;; --starter-repository) starter_repository=$2;;
            esac
            shift 2;;
        --modules)
            shift
            while [ "$#" -gt 0 ] && [[ "$1" != --* ]]; do
                case "$1" in auth|captcha|id|storage) selected="$selected$1 ";; *) fail "未知模块：$1";; esac
                shift
            done;;
        --help|-h) usage; exit 0;;
        *) fail "未知参数：$1";;
    esac
done

[[ "$name" =~ ^[a-z][a-z0-9]*(-[a-z0-9]+)*$ ]] && [ "${#name}" -le 60 ] || fail '项目名须为小写 kebab-case（最多 60 字符）'
[[ "$package" =~ ^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+$ ]] || fail '请输入合法的 Java 包名'
case "$package" in com.scaffold|com.scaffold.*|java.*|javax.*) fail 'Java 包名使用了保留前缀';; esac
keywords='abstract assert boolean break byte case catch char class const continue default do double else enum extends final finally float for goto if implements import instanceof int interface long native new package private protected public return short static strictfp super switch synchronized this throw throws transient try void volatile while true false null'
IFS=. read -r -a parts <<< "$package"
for part in "${parts[@]}"; do
    [[ " $keywords " != *" $part "* ]] || fail "Java 包名使用了关键字：$part"
done
case "$frontend" in react|vue) selected="${selected}frontend ";; none);; *) fail "未知前端：$frontend";; esac
[ -n "$output" ] || fail '请指定输出目录'
case "$output" in "~/"*) output="$HOME/${output#~/}";; esac
parent=$(cd -- "$(dirname -- "$output")" && pwd -P) || fail '输出目录的父目录不存在'
dest="${parent%/}/$(basename -- "$output")"
case "$dest/" in "$root/"*) fail '输出目录必须在脚手架仓库之外';; esac
version=$(sed -n 's/^[[:space:]]*<version>\([^<]*\)<\/version>.*/\1/p' "$root/backend/pom.xml" | sed -n '1p')
[[ "$version" =~ ^[A-Za-z0-9._-]+$ ]] || fail '无法读取父 POM 版本'
if [ -n "$starter_version" ]; then
    [[ "$starter_version" =~ ^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$ ]] || fail "Starter 版本须为 X.Y.Z 正式版本"
    version=$starter_version
    selected="${selected}versioned "
fi
if [ -n "$starter_repository" ]; then
    [ -n "$starter_version" ] || fail "制品库参数需要指定 Starter 版本"
    [[ "$starter_repository" =~ ^(https://|file:///)[A-Za-z0-9._~:/%+-]+$ ]] || fail "制品库须为 HTTPS 或 file URL（空格用 %20）"
    selected="${selected}repository "
fi
mkdir -- "$dest" || fail '输出目录已存在或无法创建'
trap 'rm -rf -- "$dest"' EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

enabled() { [[ "$selected" == *" $1 "* ]]; }
render() {
    local source=$1 target=$2 line neg feature
    mkdir -p -- "$(dirname -- "$target")"
    while IFS= read -r line || [ -n "$line" ]; do
        line=${line%$'\r'}
        if [[ "$line" =~ ^@(!?)(auth|captcha|id|storage|frontend|versioned|repository)@(.*)$ ]]; then
            neg=${BASH_REMATCH[1]} feature=${BASH_REMATCH[2]} line=${BASH_REMATCH[3]}
            if enabled "$feature"; then [ -z "$neg" ] || continue
            else [ -n "$neg" ] || continue
            fi
        fi
        line=${line//__NAME__/$name}
        line=${line//__PACKAGE__/$package}
        line=${line//__VERSION__/$version}
        line=${line//__FRONTEND__/$frontend}
        line=${line//__REPOSITORY__/$starter_repository}
        printf '%s\n' "$line"
    done < "$templates/$source" > "$target"
}

if enabled versioned; then render reactor.xml "$dest/backend/pom.xml"; else render parent.xml "$dest/backend/pom.xml"; fi
render app.xml "$dest/backend/app/pom.xml"
java="$dest/backend/app/src/main/java/${package//.//}"
render Application.java.template "$java/Application.java"
render RecordsController.java.template "$java/RecordsController.java"
render application.yml.template "$dest/backend/app/src/main/resources/application.yml"
if enabled captcha; then render CaptchaController.java.template "$java/CaptchaController.java"; fi

copy_module() {
    local module=$1 source file target
    source="$root/backend/$module"
    mkdir -p -- "$dest/backend/$module"
    cp -- "$source/pom.xml" "$dest/backend/$module/pom.xml"
    # List first so a failed traversal cannot silently produce an incomplete module.
    find "$source/src/main" -type f ! -name '._*' ! -name '.DS_Store' -print0 > "$dest/.source-list"
    while IFS= read -r -d '' file; do
        target="$dest/backend/$module/${file#"$source/"}"
        mkdir -p -- "$(dirname -- "$target")"
        cp -- "$file" "$target"
    done < "$dest/.source-list"
    rm -- "$dest/.source-list"
}

if ! enabled versioned; then
    copy_module common
    for module in auth captcha id storage; do
        if enabled "$module"; then copy_module "$module-starter"; fi
    done
fi
if enabled frontend; then
    web="$dest/frontend"
    render "$frontend-package.json" "$web/package.json"
    # Names occur only in the root lockfile and its root importer.
    sed "s/\"starter-$frontend\"/\"$name-web\"/g" "$templates/$frontend-package-lock.json" > "$web/package-lock.json"
    render "$frontend-index.html" "$web/index.html"
    cp -- "$templates/$frontend-vite.js" "$web/vite.config.js"
    render records.js.template "$web/src/records.js"
    case "$frontend" in
        react) cp -- "$templates/react.jsx" "$web/src/main.jsx";;
        vue) cp -- "$templates/vue.vue" "$web/src/App.vue"; cp -- "$templates/vue-main.js" "$web/src/main.js";;
    esac
fi
render README.template "$dest/README.md"
cp -- "$root/LICENSE" "$dest/LICENSE"
printf '%s\n' '**/target/' '**/node_modules/' '**/dist/' '.env' '.env.*' > "$dest/.gitignore"
trap - EXIT INT TERM
printf '%s\n' "$dest"
