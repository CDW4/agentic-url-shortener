#!/usr/bin/env bash
# Copies the latest run of each scenario from ~/.agentic-sdlc/runs (or $AGENTIC_RUNS) into examples/ so reviewers can read the
# results without running anything. Run `gradle e2eTest` first.
set -euo pipefail
RUNS="${AGENTIC_RUNS:-$HOME/.agentic-sdlc/runs}"
cd "$(dirname "$0")/.."
rm -rf examples/runs && mkdir -p examples/runs
# latest run of a mode whose audit log contains a marker ("!" = has no replan and no rollback)
latest() {
  ls -dt "$RUNS/$1"-* 2>/dev/null | while read -r d; do
    if [ "$2" = "!" ]; then grep -qE 'replan_requested|"event":"rollback"' "$d/audit.jsonl" || { echo "$d"; break; }
    else grep -q "$2" "$d/audit.jsonl" && { echo "$d"; break; }; fi
  done
}
for spec in "greenfield:greenfield:!" "brownfield:brownfield:bot_filtering" "refactor:brownfield:refactor_link_service" "tests-docs:brownfield:alias_rules_docs" \
            "ambiguous:greenfield:replan_requested" "rollback:greenfield:\"event\":\"rollback\""; do
  IFS=: read -r name mode marker <<<"$spec"
  d=$(latest "$mode" "$marker")
  [ -n "$d" ] || { echo "no $name run found"; continue; }
  mkdir -p "examples/runs/$name"
  cp "$d"/report.md "$d"/metrics.json "$d"/audit.jsonl "examples/runs/$name/"
  git -C "$d/workspace" log --oneline --decorate > "examples/runs/$name/workspace-git-log.txt"
  echo "$name <- $d"
done
