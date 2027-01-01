# Shared settings of the screenshot environment. Source it: `. screenshots/bin/env.sh`
SHOT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]:-$0}")/.." && pwd)"
REPO_ROOT="$(cd "$SHOT_ROOT/.." && pwd)"
export SHOT_ROOT REPO_ROOT
export SHOT_LANG="${SHOT_LANG:-en}"            # the language of the made-up data: en, or sk (lib/tr.mjs), with a data folder and steps of its own
suffix=""; [ "$SHOT_LANG" = en ] || suffix="-$SHOT_LANG"
export SHOT_HOME="$SHOT_ROOT/.data$suffix"     # the folder that holds the data folder
export SHOT_STEPS="$SHOT_ROOT/steps$suffix"    # the snapshots of the setup chain
export NOMD_DATA="$SHOT_HOME/nomd"             # the server's data folder (-Dnomd.data): database, secret.key, files; never ~/.nomd
export SHOT_PORT=${SHOT_PORT:-8189}                       # the server (the development server is on 8080; 8099 is often taken by another tool)
export SHOT_LLM_PORT=${SHOT_LLM_PORT:-8188}     # the fake inference server; another port when a second checkout's runs already (from step 03-model on: it is in the data)
export SHOT_URL="http://127.0.0.1:$SHOT_PORT"  # 127.0.0.1, not localhost: cookies ignore ports, two localhost servers log each other out
# Maven needs JDK 25+; the machine's default java may be older (CLAUDE.md)
export JAVA_HOME="${NOMD_JAVA_HOME:-$HOME/Library/Java/JavaVirtualMachines/corretto-26.0.2.1/Contents/Home}"
