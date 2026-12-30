#!/usr/bin/env bash
# Publishes $OUT to the throwaway results branch under runs/<run id>/<suite>.
set -uo pipefail
OUT=${OUT:-/tmp/audit-out}; B=claude/eloquent-cannon-cgi2a4-results
D=$(mktemp -d); cd "$D"; git init -q
git config user.name "audit-ci"; git config user.email "audit-ci@users.noreply.github.com"
git remote add origin "https://x-access-token:${GITHUB_TOKEN}@github.com/${GITHUB_REPOSITORY}"
for i in 1 2 3 4 5 6; do
  if git fetch -q --depth 1 origin "$B" 2>/dev/null; then git checkout -q -B r FETCH_HEAD; else git checkout -q --orphan r; fi
  P=runs/$GITHUB_RUN_NUMBER/$1; mkdir -p "$P"; cp -r "$OUT"/. "$P"/
  find "$P" -type f -size +8M ! -name '*.gz' -exec gzip -f {} \;
  find "$P" -type f -size +45M -delete
  git add -A; git commit -q -m "audit results: run $GITHUB_RUN_NUMBER $1"
  git push -q origin r:"$B" && { echo "results pushed: $P"; exit 0; }
  sleep $((RANDOM % 15 + 3))
done
echo "could not push results"; exit 0
