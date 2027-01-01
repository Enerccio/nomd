#!/bin/bash
# Step 06-users -> 07-language (only for the guide of the iPhone app, bin/guide.sh): the language of the user, of the meals and of the
# food databases. SHOT_NAMES: the folder of the translated names (dataset/language.py).
. "$(dirname "$0")/../bin/env.sh"
"$SHOT_ROOT/bin/stop-app.sh"
python3 "$SHOT_ROOT/dataset/language.py" "$NOMD_DATA" "$SHOT_LANG" ${SHOT_NAMES:+"$SHOT_NAMES"} || exit 1
