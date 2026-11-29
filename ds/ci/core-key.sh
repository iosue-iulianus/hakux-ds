#!/usr/bin/env bash
# The native core's cache key (ds-android.yml): CI reuses a built core only
# when this key matches exactly, so it must change whenever anything the
# core is built from changes. It covers the commit's whole tree except the
# parts that never feed the core (android/, ds/, tests/, mods/, .github/,
# licenses, docs), and adds back what does from those: ds/ci/deps.sh (the
# third-party sources), the CI workflow (the core's build flags) and the
# NDK version ($NDK_VERSION). When in doubt it changes: a rebuild is only
# minutes, a stale core is a wrong APK.
#
#   ds/ci/core-key.sh [COMMIT]   prints core-<sha256> (default HEAD)
#   ds/ci/core-key.sh test       its self-test, on a repository built in the test
set -euo pipefail

key() {
  local commit=${1:-HEAD} paths
  paths=$(git ls-tree "$commit" | awk -F'\t' '{print $2}' |
    grep -vE '^(android|ds|tests|mods|licenses|\.github)$|\.md$|^(LICENSE|COPYING)$' || true)
  {
    echo "ndk ${NDK_VERSION:-}"
    # the core's own sources: every file's blob and every submodule's commit
    [ -n "$paths" ] && git ls-tree -r "$commit" -- $paths
    # what feeds it from the excluded parts (absent ones say so)
    for f in ds/ci/deps.sh .github/workflows/ds-android.yml; do
      echo "$f $(git rev-parse -q --verify "$commit:$f" || echo absent)"
    done
  } | sha256sum | cut -c1-40 | sed 's/^/core-/'
}

selftest() {
  local t fails=0 base now
  t=$(mktemp -d)
  trap 'rm -rf "$t"' RETURN
  cd "$t"
  git init -q && git config user.email t@t && git config user.name t
  mkdir -p native hw external/fex tools/native android/app ds/ci ds/docs .github/workflows tests mods
  for f in native/vm.c hw/split.c external/fex/core.cpp tools/native/app-libs.sh android/app/Pad.kt \
    ds/ci/deps.sh ds/ci/upstream.sh ds/docs/nfl2k5.md .github/workflows/ds-android.yml \
    .github/workflows/checks.yml tests/test.c mods/mod.txt README.md CLAUDE.md .gitignore; do
    echo "# $f" > "$f"
  done
  git add -A && git commit -qm base
  base=$(NDK_VERSION=29 key)
  # one case: FILE changed (committed), the key expected to change or stay
  case1() {
    local file=$1 want=$2 got
    echo "changed $RANDOM" >> "$file"
    git add -A && git commit -qm "$file"
    now=$(NDK_VERSION=29 key)
    if [ "$now" != "$base" ]; then got=changes; else got=stays; fi
    if [ "$got" = "$want" ]; then echo "ok   $file: key $got"; else echo "FAIL $file: key $got, wanted $want"; fails=$((fails + 1)); fi
    base=$now
  }
  case1 native/vm.c changes
  case1 hw/split.c changes
  case1 external/fex/core.cpp changes
  case1 tools/native/app-libs.sh changes
  case1 ds/ci/deps.sh changes
  case1 .github/workflows/ds-android.yml changes
  case1 .gitignore changes
  case1 android/app/Pad.kt stays
  case1 ds/ci/upstream.sh stays
  case1 ds/docs/nfl2k5.md stays
  case1 .github/workflows/checks.yml stays
  case1 tests/test.c stays
  case1 mods/mod.txt stays
  case1 README.md stays
  case1 CLAUDE.md stays
  # a new file in the core's sources
  echo new > native/new.c && git add -A && git commit -qm new
  now=$(NDK_VERSION=29 key)
  if [ "$now" != "$base" ]; then echo "ok   a new native/new.c: key changes"; else echo "FAIL a new file left the key"; fails=$((fails + 1)); fi
  base=$now
  # another NDK
  if [ "$(NDK_VERSION=30 key)" != "$base" ]; then echo "ok   another NDK: key changes"; else echo "FAIL another NDK left the key"; fails=$((fails + 1)); fi
  # the same tree, the same key (a commit touching nothing of the core)
  if [ "$(NDK_VERSION=29 key HEAD)" = "$(NDK_VERSION=29 key HEAD)" ]; then echo "ok   the same tree: the same key"; else echo "FAIL the key isn't stable"; fails=$((fails + 1)); fi
  [ "$fails" = 0 ] && echo "self-test: all passed" || { echo "self-test: $fails failed"; return 1; }
}

case ${1:-} in
  test) selftest ;;
  *) key "${1:-HEAD}" ;;
esac
