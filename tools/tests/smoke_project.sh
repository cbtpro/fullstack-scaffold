#!/usr/bin/env bash
# Exercise a generated application using only shell, curl and OpenSSL.
set -euo pipefail
project=${1:?Usage: smoke_project.sh PROJECT [--full] [--captcha-disabled]}
mode=${2:-minimal}
case "$mode" in minimal|--full);; *) exit 2;; esac
captcha_enabled=true
case "${3:-}" in '') ;; --captcha-disabled) captcha_enabled=false;; *) exit 2;; esac
tmp=$(mktemp -d)
pid=
cleanup() {
    if [ -n "$pid" ]; then kill "$pid" 2>/dev/null || :; wait "$pid" 2>/dev/null || :; fi
    rm -rf -- "$tmp"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

secret=$(openssl rand -hex 32)
AUTH_JWT_SECRET="$secret" java -jar "$project/backend/app/target/app.jar" \
    --server.port=0 --server.address=127.0.0.1 "--captcha.enabled=$captcha_enabled" > "$tmp/server.log" 2>&1 &
pid=$!
port=
for ((i=0; i<100; i++)); do
    port=$(sed -n 's/.*Tomcat started on port \([0-9][0-9]*\).*/\1/p' "$tmp/server.log")
    if [ -n "$port" ]; then break; fi
    kill -0 "$pid" 2>/dev/null || break
    sleep .2
done
if [ -z "$port" ]; then cat "$tmp/server.log" >&2; exit 1; fi
base="http://127.0.0.1:$port"
body="$tmp/body.json"
request() {
    local path=$1 token=${2-}
    if [ -n "$token" ]; then
        curl --noproxy '*' --max-time 5 -sS -o "$body" -w '%{http_code}' -H "Authorization: Bearer $token" "$base$path"
    else
        curl --noproxy '*' --max-time 5 -sS -o "$body" -w '%{http_code}' "$base$path"
    fi
}
assert_body() {
    grep -Eq "$1" "$body" || { printf 'Unexpected response (pattern %s):\n' "$1" >&2; cat "$body" >&2; exit 1; }
}
base64url() {
    local value
    value=$(openssl base64 -A)
    value=${value//+/-}
    value=${value//\//_}
    printf '%s' "${value//=}"
}
issue_token() {
    local header payload signing signature
    header=$(printf '%s' '{"alg":"HS256"}' | base64url)
    payload=$(printf '{"sub":"42","id":42,"username":"test","roles":[],"permissions":["%s"],"exp":%s}' \
        "$1" "$(( $(date +%s) + 120 ))" | base64url)
    signing="$header.$payload"
    signature=$(printf '%s' "$signing" | openssl dgst -sha256 -hmac "$secret" -binary | base64url)
    printf '%s.%s' "$signing" "$signature"
}

path='/api/records?page=2&size=2'
if [ "$mode" = --full ]; then
    [ "$(request "$path")" = 401 ]
    [ "$(request "$path" "$(issue_token other)")" = 200 ]
    assert_body '"code":[[:space:]]*40003'
    [ "$(request "$path" "$(issue_token record:list)")" = 200 ]
    assert_body '"id":[[:space:]]*"[0-9]{11,}"'
else
    [ "$(request "$path")" = 200 ]
    assert_body '"id":[[:space:]]*"3"'
fi
assert_body '"code":[[:space:]]*0'
assert_body '"pageNum":[[:space:]]*2'
assert_body '"name":[[:space:]]*"Record 4"'
if [ "$mode" = --full ]; then
    if [ "$captcha_enabled" = true ]; then
        [ "$(request '/api/auth/captcha')" = 200 ]
        assert_body '"captchaId":[[:space:]]*"[^"]+"'
        assert_body 'data:image/png;base64,'
    else
        [ "$(request '/api/auth/captcha')" = 404 ]
    fi
fi
printf 'PASS generated %s application\n' "$mode"
