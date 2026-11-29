#!/usr/bin/env bash
# No game data in the repository (it is public): fails when the files a
# change adds or changes include the game's kinds of files (by name, or by
# their first bytes whatever the name), an image outside the allowlist
# (ds/ci/game-data-allow.txt), or a file over 2 MB outside the external
# libraries. Run by CI on every pull request into ds
# (.github/workflows/checks.yml).
#
#   ds/ci/no-game-data.sh BASE [HEAD]   the files changed from BASE to HEAD (default HEAD)
#   ds/ci/no-game-data.sh test          its self-test, on a repository built in the test
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)

# the game's files by name (lower case); .bin is a RAM dump outside external/
game_ext='iso|xiso|xbe|snap|state|sav|iff|xpr|xmv|xwb|xsb'
image_ext='png|jpg|jpeg|gif|webp|bmp|dds|tga'
max_kb=2048

# allowed: a path matching a line of the allowlist (shell globs; # comments)
allowed() {
  local path=$1 pat
  while IFS= read -r pat; do
    pat=${pat%%#*}
    pat=${pat#"${pat%%[![:space:]]*}"}
    pat=${pat%"${pat##*[![:space:]]}"}
    [ -z "$pat" ] && continue
    # shellcheck disable=SC2053
    [[ $path == $pat ]] && return 0
  done < "$allow"
  return 1
}

# why PATH (a file in the work tree) is game data, or nothing
verdict() {
  local path=$1 lower ext magic kb
  lower=$(echo "$path" | tr 'A-Z' 'a-z')
  ext=${lower##*.}
  [ "$ext" = "$lower" ] && ext=
  case $path in external/*) return 0 ;; esac
  if [[ $ext =~ ^($game_ext)$ ]]; then echo "a game file by its name (.$ext)"; return 0; fi
  if [ "$ext" = bin ]; then echo "a RAM dump's name (.bin)"; return 0; fi
  [ -f "$path" ] || return 0
  magic=$(head -c 6 "$path" | tr -d '\0')
  case $magic in
    XBEH*) echo "an XBE by its first bytes (XBEH)"; return 0 ;;
    HXSNAP*) echo "a snapshot by its first bytes (HXSNAP)"; return 0 ;;
  esac
  if [[ $ext =~ ^($image_ext)$ ]] && ! allowed "$path"; then
    echo "an image not in ds/ci/game-data-allow.txt"; return 0
  fi
  kb=$(( ($(wc -c < "$path") + 1023) / 1024 ))
  if [ "$kb" -gt "$max_kb" ] && ! allowed "$path"; then
    echo "over 2 MB ($kb KB) and not in ds/ci/game-data-allow.txt"; return 0
  fi
}

check() {
  local base=$1 head=${2:-HEAD} bad=0 path why
  allow=$here/game-data-allow.txt
  while IFS= read -r -d '' path; do
    why=$(verdict "$path")
    if [ -n "$why" ]; then
      echo "::error file=$path::game data? $path: $why"
      bad=1
    fi
  done < <(git diff -z --name-only --diff-filter=AMR "$base" "$head")
  if [ "$bad" = 1 ]; then
    echo "The repository is public: no game data in it (CLAUDE.md, \"Never commit game data\")." >&2
    echo "If a file is the project's own (an icon, the owner's art), add it to ds/ci/game-data-allow.txt." >&2
    return 1
  fi
  echo "no game data in the changed files"
}

selftest() {
  local t fails=0
  t=$(mktemp -d)
  trap 'rm -rf "$t"' RETURN
  (
    cd "$t"
    git init -q && git config user.email t@t && git config user.name t
    mkdir -p ds/ci android/app/src/main/res/mipmap-hdpi docs external/lib
    printf 'android/app/src/main/res/*\n# the page'"'"'s own\nart/mine.png\n' > ds/ci/game-data-allow.txt
    echo base > README.md
    git add -A && git commit -qm base
  )
  allow=$t/ds/ci/game-data-allow.txt
  # one case: FILE written with CONTENT, expected "ok" or "bad"
  case1() {
    local file=$1 content=$2 want=$3 got
    mkdir -p "$t/$(dirname "$file")"
    printf '%s' "$content" > "$t/$file"
    (cd "$t" && git add -A && git commit -qm case)
    got=$(cd "$t" && verdict "$file")
    if { [ "$want" = ok ] && [ -n "$got" ]; } || { [ "$want" = bad ] && [ -z "$got" ]; }; then
      echo "FAIL $file: wanted $want, got '${got:-ok}'"; fails=$((fails + 1))
    else
      echo "ok   $file ($want${got:+: $got})"
    fi
  }
  case1 "disc/game.iso" "x" bad
  case1 "default.XBE" "x" bad
  case1 "dumps/ram.bin" "x" bad
  case1 "external/lib/firmware.bin" "x" ok
  case1 "renamed.txt" "XBEH....." bad
  case1 "tape/001.dat" "HXSNAP2...." bad
  case1 "savegame.state" "x" bad
  case1 "vc/0.iff" "x" bad
  case1 "docs/screenshot.png" "x" bad
  case1 "android/app/src/main/res/mipmap-hdpi/icon.png" "x" ok
  case1 "art/mine.png" "x" ok
  case1 "src/code.kt" "fun main() {}" ok
  case1 "docs/notes.md" "notes" ok
  # over 2 MB
  head -c $((3 * 1024 * 1024)) /dev/zero > "$t/big.dat"
  if [ -n "$(cd "$t" && verdict big.dat)" ]; then echo "ok   big.dat (bad: over 2 MB)"; else echo "FAIL big.dat: wanted bad"; fails=$((fails + 1)); fi
  # the whole check over a commit: a good change passes, a bad one fails
  rm "$t/big.dat"
  (cd "$t" && echo x > ok.kt && git add -A && git commit -qm good)
  if (cd "$t" && check HEAD~1 HEAD > /dev/null); then echo "ok   check passes a good change"; else echo "FAIL check refused a good change"; fails=$((fails + 1)); fi
  (cd "$t" && echo x > game.xbe && git add -A && git commit -qm bad)
  if (cd "$t" && check HEAD~1 HEAD > /dev/null 2>&1); then echo "FAIL check passed game.xbe"; fails=$((fails + 1)); else echo "ok   check refuses a change adding game.xbe"; fi
  # a file deleted is never refused
  (cd "$t" && git rm -q game.xbe && git commit -qm gone)
  if (cd "$t" && check HEAD~1 HEAD > /dev/null); then echo "ok   a deleted file passes"; else echo "FAIL a deletion was refused"; fails=$((fails + 1)); fi
  [ "$fails" = 0 ] && echo "self-test: all passed" || { echo "self-test: $fails failed"; return 1; }
}

case ${1:-} in
  test) selftest ;;
  "") echo "usage: ds/ci/no-game-data.sh BASE [HEAD] | test" >&2; exit 2 ;;
  *) check "$@" ;;
esac
