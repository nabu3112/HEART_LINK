#!/usr/bin/env bash
# Usage: scripts/export-patches.sh <branch> <out-dir>
# Writes one patch per commit of <branch> that is not in `base`, in task order.
# The base commit itself is exported once with: scripts/export-patches.sh --base <out-dir>
set -euo pipefail
if [ "${1:?branch or --base}" = "--base" ]; then
  out="${2:?out dir}"; mkdir -p "$out"
  git format-patch --no-stat -1 -o "$out" base
  echo "Exported the base commit to $out"; exit 0
fi
branch="$1"; out="${2:?out dir}"
mkdir -p "$out"
git format-patch --no-stat -o "$out" "base..$branch"
echo "Exported $(ls "$out"/*.patch | wc -l) patches to $out"
