#!/usr/bin/env bash
# Deletes the Toolchain caches a newer save on the same ref superseded, and any its newest save left unread.
#   prune.sh select <stale-seconds> < caches.json   prints "<id> <key>" for each cache to delete
#   prune.sh delete <repo> <ref> <stale-days>       lists the ref's caches with gh and deletes those select picks
# caches.json is `gh api --paginate --slurp .../actions/caches`: an array of pages, each with actions_caches.
set -euo pipefail

# A family is the key minus what changes from save to save: kotlin-toolchain-setup's kotlin- and konan- keys end in a
# build-file hash, kotlin-toolchain-build-cache-restore's ktc-build- keys in the wrapper hash and the day.
select_caches() {
  jq -r --argjson stale "$1" '
    (now - $stale | todate) as $cutoff
    | [.[].actions_caches[]]
    | map(select(.key | test("^(kotlin|konan|ktc-build)-")))
    | map(. + {family: (.key | if startswith("ktc-build-")
        then sub("-[0-9a-f]+-[0-9]{4}-[0-9]{2}-[0-9]{2}$"; "") else sub("-[0-9a-f]+$"; "") end)})
    | group_by(.family)
    | map(sort_by(.created_at) | (.[:-1][]), (.[-1] | select(.last_accessed_at < $cutoff)))
    | .[] | "\(.id) \(.key)"'
}

case "${1:-}" in
  select)
    select_caches "$2"
    ;;
  delete)
    repo=$2 ref=$3 days=$4
    gh api --paginate --slurp "repos/$repo/actions/caches?ref=$ref&per_page=100" \
      | select_caches "$((days * 86400))" \
      | while read -r id key; do
          echo "Deleting $key"
          gh api -X DELETE "repos/$repo/actions/caches/$id" || echo "::warning::Could not delete $key"
        done
    ;;
  *)
    echo "usage: prune.sh select <stale-seconds> | delete <repo> <ref> <stale-days>" >&2
    exit 2
    ;;
esac
