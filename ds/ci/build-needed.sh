#!/usr/bin/env bash
# Whether a change needs the build (ds-android.yml's `apk` job): no when
# every file it changes is one that can't affect the APK (documentation,
# the issue and pull request templates, ds/docs/, the workflows and scripts
# that only check or report). Prints `build=true` or `build=false` (for
# $GITHUB_OUTPUT), the reason on stderr. A skipped `apk` job counts as
# passing for ds's required checks, so such pull requests finish in seconds.
#
#   ds/ci/build-needed.sh BASE [HEAD]   the files changed from BASE to HEAD
#   ds/ci/build-needed.sh test          its self-test
set -euo pipefail

# never in the APK; anything else (ds-android.yml itself included) builds
no_build='^(.*\.md|\.github/ISSUE_TEMPLATE/.*|\.github/dependabot\.yml|\.github/workflows/(upstream|checks|release)\.yml|ds/ci/(upstream|no-game-data|build-needed|release)\.sh|ds/ci/game-data-allow\.txt|ds/tools/pr-check\.sh|ds/docs/.*|LICENSE|COPYING)$'

# the verdict for a list of paths, one a line
decide() {
  local path n=0
  while IFS= read -r path; do
    [ -z "$path" ] && continue
    n=$((n + 1))
    if ! [[ $path =~ $no_build ]]; then
      echo "build: $path can affect the APK" >&2
      echo build=true
      return
    fi
  done
  if [ "$n" = 0 ]; then
    echo "build: no files changed" >&2
  else
    echo "no build: $n files changed, none of them can affect the APK" >&2
  fi
  echo build=false
}

selftest() {
  local fails=0 got
  want() {
    local expect=$1; shift
    got=$(printf '%s\n' "$@" | decide 2>/dev/null)
    if [ "$got" = "build=$expect" ]; then echo "ok   $expect: $*"; else echo "FAIL wanted $expect: $*"; fails=$((fails + 1)); fi
  }
  want false "README.md"
  want false "CLAUDE.md" "ds/docs/nfl2k5.md"
  want false ".github/ISSUE_TEMPLATE/bug_report.yml" ".github/ISSUE_TEMPLATE/config.yml"
  want false ".github/pull_request_template.md"
  want false ".github/workflows/upstream.yml" "ds/ci/upstream.sh"
  want false ".github/workflows/checks.yml" "ds/ci/no-game-data.sh" "ds/ci/game-data-allow.txt"
  want false ".github/workflows/release.yml" "ds/ci/release.sh" ".github/dependabot.yml" "ds/tools/pr-check.sh"
  want true "ds/ci/core-key.sh"
  want true ".github/workflows/ds-android.yml"
  want true "README.md" "android/app/src/main/java/com/rfandango/haku_x/ds/Pad.kt"
  want true "native/ds/ds.c"
  want true "ds/ci/deps.sh"
  want true "ds/mods/nfl2k5_widescreen.py"
  want true "android/app/build.gradle.kts"
  want true "docs.md.kt"
  want false
  [ "$fails" = 0 ] && echo "self-test: all passed" || { echo "self-test: $fails failed"; return 1; }
}

case ${1:-} in
  test) selftest ;;
  "") echo "usage: ds/ci/build-needed.sh BASE [HEAD] | test" >&2; exit 2 ;;
  *) git diff --name-only "$1" "${2:-HEAD}" | decide ;;
esac
