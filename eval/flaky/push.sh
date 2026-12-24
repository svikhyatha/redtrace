#!/usr/bin/env bash
# Pushes the flaky-test cases of manifest.csv to redtrace-setb (D-074), one branch per case, each from main.
# Usage: bash eval/flaky/push.sh <redtrace-setb clone> [case ...]   (no case = all except h4's second commit)
#        bash eval/flaky/push.sh <redtrace-setb clone> h4-fix          (h4's fixing commit, after run 1 finished)
# The helper workflow rerun-flaky.yml on redtrace-setb main starts the re-runs; nothing here re-runs anything.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
repo="$1"; shift
cd "$repo"
[ "$(git rev-parse --abbrev-ref HEAD)" = main ] || { echo "repo must be on main"; exit 1; }
[ -z "$(git status --porcelain)" ] || { echo "repo has uncommitted changes"; exit 1; }

copy() {  # copy every file under $1 into the repo and stage it
  (cd "$1" && find . -type f) | while read -r p; do
    mkdir -p "$(dirname "$p")"
    cp "$1/$p" "$p"
    git add -- "$p"
  done
}

if [ "${1:-}" = h4-fix ]; then
  git checkout -q case/fixed-h4
  copy "$here/faults/h4/commit2"
  git commit -q -m "flaky case h4: fix the rounding"
  git push -q origin case/fixed-h4
  git checkout -q main
  echo "pushed case/fixed-h4 (fix)"
  exit 0
fi

cases=("$@")
if [ ${#cases[@]} -eq 0 ]; then
  mapfile -t cases < <(tail -n +2 "$here/manifest.csv" | cut -d, -f1)
fi
for c in "${cases[@]}"; do
  branch=$(grep "^$c," "$here/manifest.csv" | cut -d, -f3)
  [ -n "$branch" ] || { echo "unknown case $c"; exit 1; }
  src="$here/faults/$c"
  [ "$c" = h4 ] && src="$here/faults/h4/commit1"
  git checkout -q -B "$branch" main
  copy "$src"
  git commit -q -m "flaky case $c"
  git push -q origin "$branch"
  git checkout -q main
  echo "pushed $branch"
done
