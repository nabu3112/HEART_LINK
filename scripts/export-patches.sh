#!/usr/bin/env bash
# Usage: scripts/export-patches.sh <branch> <out-dir>
# Writes one patch per commit of <branch> that is not in `base`, in task order.
set -euo pipefail
branch="${1:?branch}"; out="${2:?out dir}"
mkdir -p "$out"
git format-patch --no-stat -o "$out" "base..$branch"
echo "Exported $(ls "$out"/*.patch | wc -l) patches to $out"
