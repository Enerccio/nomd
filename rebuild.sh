#!/bin/bash

# Usage: ./rebuild.sh [--force]
# --force rebuilds and restarts even when there are no new commits.
FORCE=0
if [ "$1" = "--force" ]; then
    FORCE=1
elif [ -n "$1" ]; then
    echo "Usage: $0 [--force]"
    exit 1
fi

# Fetch the latest commit info from the remote repository
git fetch origin

# Compare current local commit with remote upstream commit
LOCAL=$(git rev-parse HEAD)
REMOTE=$(git rev-parse @{u})

if [ "$LOCAL" = "$REMOTE" ] && [ "$FORCE" = "0" ]; then
    echo "No updates found in Git repository. Containers remain running."
    exit 0
fi

if [ "$FORCE" = "1" ]; then
    echo "Forced rebuild. Updating services..."
else
    echo "New changes detected. Updating services..."
fi

# Bring down existing containers
docker compose down

# Pull the new code
# The pull may change this script; bash would go on reading the old one, so a changed script starts again
OLD_SCRIPT=$(git rev-parse HEAD:rebuild.sh)
git pull || { echo "Git pull failed"; exit 1; }
if [ "$(git rev-parse HEAD:rebuild.sh)" != "$OLD_SCRIPT" ]; then
    echo "rebuild.sh changed, restarting it"
    exec bash "$0" --force
fi
# the platform and the extensions are submodules, the image is built from them
git submodule update --init || { echo "Git submodule update failed"; exit 1; }

# Rebuild and start containers in detached mode
docker compose up -d --build