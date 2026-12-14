#!/usr/bin/env bash
# A release from its tag (.github/workflows/release.yml, #41): checks, then
# publishes CI's own APK for the tagged commit as the pre-release dev-N.
# Refuses unless the tag is dev-N, DS_RELEASE at the commit is N (else the
# updater would keep offering the release to builds that have it), the
# commit is on ds, N is above every earlier release's and dev-N isn't
# published yet; the APK must be CI's successful build of that commit,
# signed with the fork's key, of the fork's package: the non-debug APK
# (io.github.iosue_iulianus.retrodx, the owner, Dec 14, 2026), not the debug
# build CI also makes for checks.
#
#   ds/ci/release.sh TAG COMMIT [--dry-run]   (in a checkout of COMMIT; GH_TOKEN)
#   ds/ci/release.sh test                     its self-test (no network)
set -euo pipefail
repo=${GITHUB_REPOSITORY:-iosue-iulianus/hakux-ds}
key_sha256=38ca1a23c8c1a6aced6f2df78cfcb2d5f75cc4e6367a6c0f12a6a32dd9f651fa
package=io.github.iosue_iulianus.retrodx
# the last release of hakuX DS, the app before RetroDX (#77): a new package, so
# its players install the next release by hand, once
last_hakux_ds=4

# N of dev-N, or nothing
tag_number() { [[ $1 =~ ^dev-([0-9]+)$ ]] && echo "${BASH_REMATCH[1]}" || true; }

# DS_RELEASE in a build file: its one value (val dsRelease = N, #94, which
# also sets the version code), or, before #94, the literal in buildConfigField
ds_release() {
  sed -n -e 's/^ *val dsRelease = \([0-9]*\) *$/\1/p' \
    -e 's/.*buildConfigField("int", "DS_RELEASE", "\([0-9]*\)").*/\1/p' "$1" | head -n 1
}

# the highest dev-M below N among the tags given on stdin
previous_tag() {
  local n=$1 t m best=-1
  while read -r t; do
    m=$(tag_number "$t")
    [ -n "$m" ] && [ "$m" -lt "$n" ] && [ "$m" -gt "$best" ] && best=$m
  done
  [ "$best" -ge 0 ] && echo "dev-$best" || true
}

# what the notes say before GitHub's list of merged pull requests
preface() {
  local tag=$1 prev=$2
  echo "A dev build of RetroDX: test builds, expect rough edges. It installs beside hakuX as its own app (\"RetroDX\"). The builds GitHub Actions makes between releases are \"RetroDX Debug\", another app beside it, which this release doesn't update: install this one separately."
  echo
  if [ -n "$prev" ] && [ "$(tag_number "$prev")" -le "$last_hakux_ds" ]; then
    echo "**Coming from hakuX DS?** hakuX DS is now RetroDX, a new app beside it with nothing carried over: install RetroDX by hand, once (download \`retrodx-$tag.apk\` below; hakuX DS's own updater can't install it), set it up (its first start asks for the games folder and the graphics driver), then remove hakuX DS. From then on, RetroDX tells you about new releases itself (Settings, Updates)."
    echo
  fi
}

fail() { echo "::error::$*" >&2; exit 1; }

release() {
  local tag=$1 sha=$2 dry=${3:-} n file have prev run apk sdk signer pkg dir notes
  n=$(tag_number "$tag")
  [ -n "$n" ] || fail "$tag isn't dev-N"
  sha=$(git rev-parse "$sha^{commit}")
  file=android/app/build.gradle.kts
  have=$(ds_release "$file")
  [ "$have" = "$n" ] || fail "DS_RELEASE at $sha is ${have:-missing}, not $n: raise it in a pull request first (ds: release $tag)"
  case $(gh api "repos/$repo/compare/$sha...ds" --jq .status) in
    ahead|identical) ;;
    *) fail "$sha isn't on ds" ;;
  esac
  ! gh release view "$tag" -R "$repo" > /dev/null 2>&1 || fail "$tag is published already"
  prev=$(gh release list -R "$repo" --limit 100 --json tagName --jq '.[].tagName' | previous_tag 1000000)
  [ -z "$prev" ] || [ "$(tag_number "$prev")" -lt "$n" ] || fail "$tag isn't above the latest release, $prev"
  echo "checks: $tag = DS_RELEASE $have, on ds, above ${prev:-no release}"

  # CI's build of the commit (a push to ds): waited for, up to 40 minutes
  for _ in $(seq 80); do
    run=$(gh run list -R "$repo" --workflow ds-android.yml --commit "$sha" --event push --limit 5 \
      --json databaseId,status,conclusion --jq '[.[] | select(.status == "completed" and .conclusion == "success")][0].databaseId // empty')
    [ -n "$run" ] && break
    if [ -z "$(gh run list -R "$repo" --workflow ds-android.yml --commit "$sha" --event push --limit 5 \
      --json status --jq '.[] | select(.status != "completed") | .status')" ]; then
      fail "no successful CI build of $sha on ds (its build failed, or was skipped: tag the release pull request's merge commit)"
    fi
    echo "waiting for CI's build of $sha"
    sleep 30
  done
  [ -n "$run" ] || fail "CI's build of $sha didn't finish in 40 minutes"
  dir=$(mktemp -d)
  gh run download "$run" -R "$repo" -p '*-release-apk' -D "$dir" || fail "run $run has no non-debug APK (its build was skipped, or came before CI made one?)"
  apk=$(find "$dir" -name '*.apk' | head -n 1)
  [ -n "$apk" ] || fail "run $run has no APK"

  # the fork's key and package
  sdk=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -n 1)
  signer=$("$sdk/apksigner" verify --print-certs "$apk" | sed -n 's/.*SHA-256 digest: //p' | head -n 1)
  [ "$signer" = "$key_sha256" ] || fail "the APK is signed with $signer, not the fork's key"
  pkg=$("$sdk/aapt2" dump badging "$apk" | sed -n "s/^package: name='\([^']*\)'.*/\1/p")
  [ "$pkg" = "$package" ] || fail "the APK is $pkg, not $package"
  echo "the APK: CI run $run, signed with the fork's key, $pkg"

  notes=$(mktemp)
  {
    preface "$tag" "$prev"
    gh api "repos/$repo/releases/generate-notes" -f tag_name="$tag" -f target_commitish="$sha" \
      ${prev:+-f previous_tag_name="$prev"} --jq .body
  } > "$notes"
  cp "$apk" "$dir/retrodx-$tag.apk"
  if [ "$dry" = --dry-run ]; then
    echo "a dry run: $tag would be published as a pre-release with retrodx-$tag.apk, these notes:"
    echo "-----"
    cat "$notes"
    return
  fi
  gh release create "$tag" "$dir/retrodx-$tag.apk" -R "$repo" --verify-tag --prerelease \
    --title "RetroDX $tag" --notes-file "$notes"
  echo "::notice title=Release::$tag published"
}

selftest() {
  local fails=0 t
  t=$(mktemp -d)
  trap 'rm -rf "$t"' RETURN
  check() { if [ "$2" = "$3" ]; then echo "ok   $1"; else echo "FAIL $1: got '$2', wanted '$3'"; fails=$((fails + 1)); fi; }
  check "dev-2's number" "$(tag_number dev-2)" 2
  check "dev-12's number" "$(tag_number dev-12)" 12
  check "v1.3.0 isn't dev-N" "$(tag_number v1.3.0)" ""
  check "dev-2b isn't dev-N" "$(tag_number dev-2b)" ""
  printf '    versionCode = 9\n    buildConfigField("int", "DS_RELEASE", "3")\n' > "$t/build.gradle.kts"
  check "DS_RELEASE read" "$(ds_release "$t/build.gradle.kts")" 3
  printf '    val dsRelease = 8\n    versionCode = 100 + dsRelease\n    buildConfigField("int", "DS_RELEASE", "$dsRelease")\n' > "$t/one.gradle.kts"
  check "DS_RELEASE read from its one value (#94)" "$(ds_release "$t/one.gradle.kts")" 8
  printf '    versionCode = 9\n' > "$t/none.gradle.kts"
  check "DS_RELEASE missing" "$(ds_release "$t/none.gradle.kts")" ""
  check "the tag before dev-3" "$(printf 'dev-1\nv1.3.0\ndev-2\ndev-10\n' | previous_tag 3)" dev-2
  check "the tag before dev-11" "$(printf 'dev-1\ndev-2\ndev-10\n' | previous_tag 11)" dev-10
  check "none before dev-1" "$(printf 'dev-1\nv1.3.0\n' | previous_tag 1)" ""
  check "hakuX DS's players told after dev-4" "$(preface dev-5 dev-4 | grep -c 'install RetroDX by hand')" 1
  check "and after dev-1" "$(preface dev-5 dev-1 | grep -c 'install RetroDX by hand')" 1
  check "not after RetroDX's first" "$(preface dev-6 dev-5 | grep -c 'by hand')" 0
  check "not for the first release" "$(preface dev-1 '' | grep -c 'by hand')" 0
  check "the app named" "$(preface dev-6 dev-5 | grep -c '(\"RetroDX\")')" 1
  check "Actions' builds are RetroDX Debug" "$(preface dev-6 dev-5 | grep -c 'RetroDX Debug')" 1
  [ "$fails" = 0 ] && echo "self-test: all passed" || { echo "self-test: $fails failed"; return 1; }
}

case ${1:-} in
  test) selftest ;;
  "") echo "usage: ds/ci/release.sh TAG COMMIT [--dry-run] | test" >&2; exit 2 ;;
  *) release "$@" ;;
esac
