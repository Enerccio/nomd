#!/bin/bash
# Step 04-seed -> 05-reference: a few public reference databases and the Compendium of Physical Activities, copied as the server keeps
# them (reference/*.sqlite, reference/activities.json) from a nomd data folder that imported them (NOMD_REFERENCE, default
# ~/.nomd/reference: only these public files, nothing of that folder's diary). The snapshot after the step restarts the server.
. "$(dirname "$0")/../bin/env.sh"
src="${NOMD_REFERENCE:-$HOME/.nomd/reference}"
mkdir -p "$NOMD_DATA/reference"
for f in usda-sr-legacy.sqlite usda-foundation.sqlite bls.sqlite ciqual.sqlite activities.json; do
  [ -f "$src/$f" ] || { echo "missing $src/$f: import that database once in a nomd (Admin -> Food databases)"; exit 1; }
  cp "$src/$f" "$NOMD_DATA/reference/$f"
done
echo "copied the reference databases"
