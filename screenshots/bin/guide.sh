#!/bin/bash
# guide.sh [--from-users]   The data of the printed guide to the iPhone app (guide/README.md) in SHOT_LANG: the setup chain, then the language and
# what only the guide shows (blood tests, sharing, plans, a receipt, the model's answers). Ends with the server running on the step 08-guide.
. "$(dirname "$0")/env.sh"
cd "$SHOT_ROOT"
export SHOT_GUIDE=1   # the model's answers of the guide (llm/rules.mjs)
if [ "$1" = "--from-users" ]; then
  "$SHOT_ROOT/bin/start-llm.sh" >/dev/null; "$SHOT_ROOT/bin/restore.sh" 06-users --no-start
else
  node dataset/pictures.mjs >/dev/null && "$SHOT_ROOT/bin/rebuild.sh" || exit 1
fi
bash flows/06-language.sh && "$SHOT_ROOT/bin/start-app.sh" && node flows/07-guide.mjs && "$SHOT_ROOT/bin/snapshot.sh" 08-guide
