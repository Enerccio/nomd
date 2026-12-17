#!/bin/sh
# Builds the manual (docs/, ignored by git; the Manual workflow publishes its own build) with the version of the project and the
# commit it was built from in the label next to the title and in the footer. Run from anywhere; passes extra arguments to `retype build`.
# (Marginalia's manual is also built per language; nomd's is English only for now.)
set -e
cd "$(dirname "$0")/.."
version=$(sed -n '/<artifactId>nomd-parent<\/artifactId>/,/<\/version>/s/.*<version>\(.*\)<\/version>.*/\1/p' pom.xml | head -1)
[ -n "$version" ] || version=dev
commit=$(git rev-parse --short HEAD)
override="{\"branding\":{\"label\":\"Manual $version\"},\"footer\":{\"copyright\":\"&copy; Copyright 2026. MIT License. Version $version ($commit).\"}}"
# Retype 4.6 writes pages in parallel into a dictionary that is not thread-safe, so a build fails now and then
# ("Failed to deploy" for random pages): it builds on one processor, and a failed build is tried again.
retype_build() {
    for attempt in 1 2 3; do
        DOTNET_PROCESSOR_COUNT=1 retype build "$@" && return 0
        echo "retype build failed (attempt $attempt of 3)" >&2
    done
    return 1
}

retype_build --override "$override" "$@"
