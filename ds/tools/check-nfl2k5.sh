#!/usr/bin/env bash
# NFL 2K5's regression suite on real memory snapshots: every case of
# ds/tests/nfl2k5-cases.json read by the fork's own PlayCall, its fields
# asserted, its page drawn and compared with the approved golden
# (HarnessCheckTest.casesHold). The snapshots, game pictures and goldens are
# the game's: they live in a fixtures folder outside the repository.
#
#   ds/tools/check-nfl2k5.sh [--only ID,GLOB,...] [--update ID,GLOB,...]
#                            [--fixtures DIR] [--snapshots DIR] [--disc ISO]
#
#   --fixtures DIR   snapshots and goldens (default: $DS_FIXTURES, else
#                    ds-test-data/nfl2k5 beside the repository)
#   --snapshots DIR  fresh captures to read cases' snapshots from first (the
#                    PC harness's); cases missing there come from --fixtures
#   --disc ISO       the player's disc: the game's art, needed to compare
#                    goldens (default: $DS_DISC)
#   --only LIST      run only these cases (comma-separated ids or globs)
#   --update LIST    approve these cases' renders as their goldens (look at
#                    them first); never all unless asked with '*'
#
# Exit codes: 0 all cases hold; 1 a case failed (the report's path printed);
# 2 usage, or no fixtures; 3 the build or the test run broke.
set -uo pipefail
here=$(cd "$(dirname "$0")/../.." && pwd)
fixtures=${DS_FIXTURES:-$here/../ds-test-data/nfl2k5}
snapshots=""
disc=${DS_DISC:-}
only=""
update=""

usage() { sed -n '2,23p' "$0" | sed 's/^# \{0,1\}//'; exit 2; }
while [ $# -gt 0 ]; do
  case $1 in
    --only) only=${2:?--only needs a list}; shift 2 ;;
    --update) update=${2:?--update needs a list}; shift 2 ;;
    --fixtures) fixtures=${2:?--fixtures needs a folder}; shift 2 ;;
    --snapshots) snapshots=${2:?--snapshots needs a folder}; shift 2 ;;
    --disc) disc=${2:?--disc needs the disc image}; shift 2 ;;
    -h|--help) usage ;;
    *) echo "check-nfl2k5: unknown option $1" >&2; usage ;;
  esac
done

if [ ! -d "$fixtures" ] && [ -z "$snapshots" ]; then
  echo "check-nfl2k5: no fixtures at $fixtures (--fixtures DIR or DS_FIXTURES)" >&2
  exit 2
fi
abs() { (cd "$1" && pwd); }
args=(-Dds.report="$here/android/app/build/ds-regress")
[ -d "$fixtures" ] && args+=(-Dds.fixtures="$(abs "$fixtures")")
if [ -n "$snapshots" ]; then
  [ -d "$snapshots" ] || { echo "check-nfl2k5: no folder $snapshots" >&2; exit 2; }
  args+=(-Dds.snapshots="$(abs "$snapshots")")
fi
if [ -n "$disc" ]; then
  [ -f "$disc" ] || { echo "check-nfl2k5: no disc image $disc" >&2; exit 2; }
  args+=(-Dds.disc="$(cd "$(dirname "$disc")" && pwd)/$(basename "$disc")")
else
  echo "check-nfl2k5: no --disc: fields are checked, goldens are not (they are drawn with the game's art)"
fi
[ -n "$only" ] && args+=(-Dds.only="$only")
[ -n "$update" ] && args+=(-Dds.updateGolden="$update")
if [ -z "${JAVA_HOME:-}" ] && [ -d "$here/../toolchain/jdk-21" ]; then
  export JAVA_HOME=$here/../toolchain/jdk-21
fi
[ -n "${JAVA_HOME:-}" ] && args+=(-Dorg.gradle.java.home="$JAVA_HOME")

report=$here/android/app/build/ds-regress
rm -f "$report/summary.txt"
log=$(mktemp)
(cd "$here/android" && ./gradlew --no-daemon -q "${args[@]}" testDebugUnitTest \
  --tests '*HarnessCheckTest.casesHold' --rerun) > "$log" 2>&1
status=$?
if [ ! -f "$report/summary.txt" ]; then
  tail -n 40 "$log" >&2
  echo "check-nfl2k5: the test run broke before a report (log: $log)" >&2
  exit 3
fi
rm -f "$log"
cat "$report/summary.txt"
if grep -q '^failed [1-9]' "$report/summary.txt"; then
  echo "report: $report/index.html"
  exit 1
fi
[ $status -eq 0 ] || { echo "check-nfl2k5: gradle exited $status with every case passing" >&2; exit 3; }
echo "report: $report/index.html"
exit 0
