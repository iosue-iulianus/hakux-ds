#!/usr/bin/env bash
# Upstream hakuX's master against the fork's ds (the weekly check,
# .github/workflows/upstream.yml): when upstream has commits ds doesn't,
# one open issue labelled `upstream` lists them (made, or its description
# brought up to date, and a comment with the commits new since the last
# check, at most one a week: an edit alone notifies no one); when ds has them all, that issue
# is closed. Reads upstream through GitHub's compare API (no checkout) and
# writes nothing but that issue.
#
#   ds/ci/upstream.sh [--dry-run] [--base REF]
#     --dry-run   print what the issue would say, change nothing
#     --base REF  compare from REF instead of ds (a tag, to try it: v1.2.0)
set -euo pipefail
repo=${GITHUB_REPOSITORY:-iosue-iulianus/hakux-ds}
upstream=rfandango/hakuX
base=ds
dry=0
while [ $# -gt 0 ]; do
  case $1 in
    --dry-run) dry=1; shift ;;
    --base) base=${2:?--base needs a ref}; shift 2 ;;
    *) echo "upstream.sh: unknown option $1" >&2; exit 2 ;;
  esac
done

cmp=$(gh api "repos/$repo/compare/$base...${upstream%%/*}:${upstream##*/}:master")
ahead=$(jq -r .ahead_by <<<"$cmp")
head=$(gh api "repos/$upstream/commits/master" --jq .sha)
# a commit as a line: the newest first, its subject cut at 150 characters
lines='reverse | .[] | "- [`\(.sha[0:10])`](\(.html_url)) \(.commit.committer.date[0:10]) \(.commit.message | split("\n")[0] | if length > 150 then .[0:150] + "..." else . end)"'
open=$( [ "$dry" = 1 ] && echo "" || gh issue list -R "$repo" --label upstream --state open --json number --jq '.[0].number // empty')

if [ "$ahead" = 0 ]; then
  echo "$base has all of $upstream's master"
  if [ -n "$open" ]; then
    gh issue close "$open" -R "$repo" --comment "\`$base\` has all of $upstream's \`master\` now."
    echo "closed #$open"
  fi
  exit 0
fi

link="https://github.com/$repo/compare/$base...${upstream%%/*}:${upstream##*/}:master"
release=$(gh release view -R "$upstream" --json tagName,publishedAt --jq '"\(.tagName) (\(.publishedAt[0:10]))"' 2>/dev/null || echo "none")
body=$(
  echo "Upstream hakuX's \`master\` has **$ahead commits** that \`$base\` doesn't ([compare]($link)). Its latest release: $release."
  echo
  echo "## The commits"
  echo
  # the newest 100 (the compare API lists at most 250; an issue holds 65536 characters)
  jq -r ".commits | .[-100:] | $lines" <<<"$cmp"
  [ "$ahead" -gt 100 ] && echo "- ... and $((ahead - 100)) older ones: see the compare link"
  echo
  echo "## Upstream's open pull requests"
  echo
  gh pr list -R "$upstream" --state open --limit 20 --json number,title,updatedAt \
    --jq '.[] | "- [\(.title)](https://github.com/'"$upstream"'/pull/\(.number)) (\(.updatedAt[0:10]))"' 2>/dev/null || true
  echo
  echo "## Taking them"
  echo
  echo "Ordinary work on this issue: a branch from \`ds\`, \`git merge upstream/master\` in it (resolving the fork's changes), built and tested, checked on the Duo, a pull request (\`Fixes #N\`). Then \`gh repo sync $repo -b master\` brings the fork's \`master\` mirror up to date. This description is rewritten by the weekly check (\`ds/ci/upstream.sh\`); comment below instead of editing it."
  echo
  echo "<!-- upstream-head: $head -->"
)

if [ "$dry" = 1 ]; then
  echo "$body"
  exit 0
fi
gh label create upstream -R "$repo" --color 5319e7 --description "Upstream hakuX has changes to look at" 2>/dev/null || true
if [ -n "$open" ]; then
  was=$(gh issue view "$open" -R "$repo" --json body --jq .body | sed -n 's/.*<!-- upstream-head: \([0-9a-f]*\) -->.*/\1/p')
  if [ "$was" = "$head" ]; then
    echo "#$open is up to date ($ahead commits)"
    exit 0
  fi
  gh issue edit "$open" -R "$repo" --title "Upstream hakuX: $ahead new commits on master" --body "$body" > /dev/null
  # the comment is what notifies: the commits since the last check
  since=$( [ -n "$was" ] && gh api "repos/$repo/compare/$was...${upstream%%/*}:${upstream##*/}:master" 2>/dev/null || echo "$cmp")
  new=$(jq -r .ahead_by <<<"$since")
  gh issue comment "$open" -R "$repo" --body "$(
    echo "**$new new commits** on upstream's \`master\` since the last check ($ahead in all that \`$base\` doesn't have):"
    echo
    jq -r ".commits | .[-50:] | $lines" <<<"$since"
  )" > /dev/null
  echo "updated #$open ($ahead commits, $new new)"
else
  gh issue create -R "$repo" --label upstream --title "Upstream hakuX: $ahead new commits on master" --body "$body"
fi
