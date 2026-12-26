#!/bin/bash
# shoot-all.sh   Retakes all screenshots that are not taken by the setup chain itself (bin/chain.txt takes those on the way).
#   Needs the chain to be done (bin/rebuild.sh) and the drawn photos (node dataset/pictures.mjs). Pictures go to screenshots/out/;
#   bin/publish.sh copies them to manual/images.
# A flow that only looks may run on the last step of the chain; a flow that changes data runs on a fresh copy of its step (`on`).
. "$(dirname "$0")/env.sh"
cd "$SHOT_ROOT"
"$SHOT_ROOT/bin/start-llm.sh" >/dev/null
node dataset/pictures.mjs   # drawn again each time: the receipt has today's date
run() { echo "=== $*"; node "flows/$@" 2>&1 | grep -v "^  saved\|dismissed"; }
on() { "$SHOT_ROOT/bin/restore.sh" "$1" >/dev/null; curl -s -X POST "localhost:$SHOT_LLM_PORT/v1/_reset" >/dev/null; }

# the flows that only look, on the last step of the chain
on 06-users
run shoot-diary.mjs
run shoot-foods.mjs
run shoot-inventory.mjs
run shoot-settings.mjs
run shoot-phone.mjs

# the language model's features (the fake model): they keep an evaluation and create foods, so on a fresh copy
on 06-users
run shoot-llm.mjs
on 06-users
run shoot-receipts.mjs
on 06-users
run shoot-suggestions.mjs
on 06-users
run shoot-cooking.mjs
on 06-users
run shoot-shopping.mjs
on 06-users
run shoot-planner.mjs
echo done
