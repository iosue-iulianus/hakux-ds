#!/usr/bin/env bash
# Everything to check before a pull request (#42), run from its branch's
# checkout: the unit tests, the C host tests, every self-test, no game data
# in the branch, and the regression suite on real snapshots when the
# fixtures and the disc are here (CI can't: they're game data). Prints the
# pull request template's "Host:" line, counts included; fails when
# anything failed.
#
#   ds/tools/pr-check.sh [--disc ISO] [--deps DIR] [--no-regression]
#     --disc ISO       the player's disc, for the regression suite's goldens ($DS_DISC)
#     --deps DIR       NC_DEPS for the C host tests (default: ../deps beside the checkout)
#     --no-regression  skip the regression suite (say why in the pull request)
#   ds/tools/pr-check.sh test   its self-test (the counts read from outputs built in the test)
#
# Needs JAVA_HOME (JDK 21) and android/local.properties, as the unit tests do.
set -uo pipefail
root=$(git rev-parse --show-toplevel)

# the unit tests' counts from Gradle's XML reports: "tests failed skipped"
junit_counts() {
  local dir=$1 t=0 f=0 s=0 x line
  for x in "$dir"/*.xml; do
    [ -f "$x" ] || continue
    line=$(head -c 1000 "$x" | grep -o '<testsuite [^>]*>' | head -n 1)
    t=$((t + $(echo "$line" | sed -n 's/.* tests="\([0-9]*\)".*/\1/p')))
    f=$((f + $(echo "$line" | sed -n 's/.* failures="\([0-9]*\)".*/\1/p') + $(echo "$line" | sed -n 's/.* errors="\([0-9]*\)".*/\1/p')))
    s=$((s + $(echo "$line" | sed -n 's/.* skipped="\([0-9]*\)".*/\1/p')))
  done
  echo "$t $f $s"
}

# ctest's summary line: "passed total"
ctest_counts() { sed -n 's/.*tests passed, \([0-9]*\) tests* failed out of \([0-9]*\).*/\1 \2/p' | tail -n 1 | awk '{print $2 - $1, $2}'; }

# the regression suite's summary: "passed cases"
regress_counts() { awk '/^cases /{c=$2} /^passed /{p=$2} END{if (c != "") print p, c}'; }

selftest() {
  local t fails=0
  t=$(mktemp -d)
  trap 'rm -rf "$t"' RETURN
  check() { if [ "$2" = "$3" ]; then echo "ok   $1"; else echo "FAIL $1: got '$2', wanted '$3'"; fails=$((fails + 1)); fi; }
  printf '<?xml version="1.0"?>\n<testsuite name="A" tests="10" skipped="1" failures="0" errors="0" time="1">\n' > "$t/A.xml"
  printf '<?xml version="1.0"?>\n<testsuite name="B" tests="5" skipped="0" failures="1" errors="1" time="1">\n' > "$t/B.xml"
  check "unit test counts" "$(junit_counts "$t")" "15 2 1"
  check "no reports" "$(junit_counts "$t/none")" "0 0 0"
  check "ctest all passed" "$(printf 'x\n100%% tests passed, 0 tests failed out of 17\n' | ctest_counts)" "17 17"
  check "ctest one failed" "$(printf '94%% tests passed, 1 tests failed out of 17\n' | ctest_counts)" "16 17"
  check "regression summary" "$(printf 'cases 25\npassed 24\nfailed 1\n' | regress_counts)" "24 25"
  check "no regression summary" "$(printf 'build failed\n' | regress_counts)" ""
  [ "$fails" = 0 ] && echo "self-test: all passed" || { echo "self-test: $fails failed"; return 1; }
}

[ "${1:-}" = test ] && { selftest; exit; }

disc=${DS_DISC:-}
deps=$(cd "$root/.." && pwd)/deps
regression=1
while [ $# -gt 0 ]; do
  case $1 in
    --disc) disc=${2:?--disc needs the disc image}; shift 2 ;;
    --deps) deps=${2:?--deps needs a folder}; shift 2 ;;
    --no-regression) regression=0; shift ;;
    *) echo "pr-check: unknown option $1" >&2; exit 2 ;;
  esac
done
[ -n "${JAVA_HOME:-}" ] || { echo "pr-check: JAVA_HOME (JDK 21) isn't set" >&2; exit 2; }
log=$(mktemp -d)
failed=()
parts=()
cd "$root"

echo "== unit tests"
(cd android && ./gradlew --no-daemon -q -Dorg.gradle.java.home="$JAVA_HOME" testDebugUnitTest) > "$log/unit.log" 2>&1
unit_ok=$?
read -r ut uf us < <(junit_counts android/app/build/test-results/testDebugUnitTest)
if [ "$unit_ok" = 0 ] && [ "$uf" = 0 ] && [ "$ut" -gt 0 ]; then
  parts+=("unit tests: $ut passed${us:+ ($us skipped)}")
else
  failed+=("unit tests ($uf of $ut failed; $log/unit.log)"); parts+=("unit tests: $uf of $ut FAILED")
fi

echo "== C host tests"
if [ -d "$deps" ]; then
  { cmake -S tests/hle -B build/hle -G Ninja -DNC_DEPS="$deps" && ninja -C build/hle && ctest --test-dir build/hle --output-on-failure; } > "$log/hle.log" 2>&1
  hle_ok=$?
  read -r hp ht < <(ctest_counts < "$log/hle.log")
  if [ "$hle_ok" = 0 ] && [ -n "${ht:-}" ] && [ "$hp" = "$ht" ]; then parts+=("C host tests: $hp of $ht")
  else failed+=("C host tests ($log/hle.log)"); parts+=("C host tests: FAILED (${hp:-?} of ${ht:-?})"); fi
else
  failed+=("C host tests: no NC_DEPS at $deps (--deps DIR)"); parts+=("C host tests: not run (no NC_DEPS)")
fi

echo "== self-tests"
st=()
for t in "python3 ds/tools/snapdiff.py test" "python3 ds/mods/nfl2k5_widescreen.py test" \
  "bash ds/ci/no-game-data.sh test" "bash ds/ci/build-needed.sh test" "bash ds/ci/core-key.sh test" \
  "bash ds/ci/release.sh test" "bash ds/tools/pr-check.sh test"; do
  name=$(echo "$t" | awk '{print $2}' | xargs basename | sed 's/\.[a-z]*$//')
  if $t > "$log/self-$name.log" 2>&1; then st+=("$name"); else failed+=("self-test $name ($log/self-$name.log)"); st+=("$name FAILED"); fi
done
parts+=("self-tests: $(IFS=,; echo "${st[*]}" | sed 's/,/, /g')")

echo "== no game data in the branch"
base=$(git merge-base origin/ds HEAD)
if bash ds/ci/no-game-data.sh "$base" HEAD > "$log/game-data.log" 2>&1; then parts+=("no game data in the branch")
else failed+=("game data in the branch ($log/game-data.log)"); parts+=("GAME DATA in the branch"); fi

echo "== regression suite"
fixtures=${DS_FIXTURES:-$root/../ds-test-data/nfl2k5}
if [ "$regression" = 0 ]; then
  parts+=("regression suite: not run (--no-regression)")
elif [ ! -d "$fixtures" ] || [ -z "$disc" ]; then
  parts+=("regression suite: not run (no fixtures or no disc: --disc ISO)")
else
  ds/tools/check-nfl2k5.sh --fixtures "$fixtures" --disc "$disc" > "$log/regress.log" 2>&1
  reg_ok=$?
  read -r rp rc < <(regress_counts < "$log/regress.log")
  if [ "$reg_ok" = 0 ]; then parts+=("regression suite: $rp of $rc")
  else failed+=("regression suite ($log/regress.log)"); parts+=("regression suite: FAILED (${rp:-?} of ${rc:-?})"); fi
fi

echo "== CI"
ci=$(bash ds/ci/build-needed.sh "$base" HEAD 2>/dev/null)
[ "$ci" = build=false ] && parts+=("CI: no build needed (nothing that can affect the APK)")

echo
echo "For the pull request's \"How it was tested\":"
echo
echo "- **Host:** $(IFS=';'; echo "${parts[*]}" | sed 's/;/; /g')."
echo
if [ ${#failed[@]} -gt 0 ]; then
  echo "FAILED:"
  printf '  %s\n' "${failed[@]}"
  exit 1
fi
echo "all passed (logs: $log)"
