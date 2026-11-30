#!/usr/bin/env bash
# Builds extensions of the submodule llm-vaadin-commons-extensions (tests skipped; built clean, so they are always woven by
# AspectJ) and installs their JARs into the extensions folder of a dev server. Works on Linux and macOS.
#
# Usage: ./install-extensions.sh [--all] [extension...]
# Without names it builds the model providers: anthropic, google-genai and grok. --all builds every extension of the
# submodule; names (the folder names, e.g. gemma4toolsfix) build just those.
#
# The folder is $NOMD_EXTENSIONS, else $HOME/.nomd/extensions (the data folder of `mvn jetty:run` and of the
# desktop app; for a dev server started with -Duser.home=<dev-home> set NOMD_EXTENSIONS=<dev-home>/.nomd/extensions).
# Only the older JARs of the built extensions are replaced, the other extensions stay. The server loads extensions when
# it starts: restart it afterwards.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
EXTENSIONS_DIR="llm-vaadin-commons-extensions"
DEST="${NOMD_EXTENSIONS:-$HOME/.nomd/extensions}"
PROVIDERS=(anthropic google-genai grok)

cd "$ROOT"

if [ ! -f "$EXTENSIONS_DIR/pom.xml" ]; then
    echo "The submodule $EXTENSIONS_DIR is not checked out: git submodule update --init" >&2
    exit 1
fi

# The extensions are the modules of the submodule's pom, the version is its own (the children inherit it)
ALL=$(sed -n 's|.*<module>\([^<]*\)</module>.*|\1|p' "$EXTENSIONS_DIR/pom.xml")
VERSION=$(sed -n 's|^  <version>\(.*\)</version>.*|\1|p' "$EXTENSIONS_DIR/pom.xml" | head -n 1)
if [ -z "$ALL" ] || [ -z "$VERSION" ]; then
    echo "Could not read the modules or the version from $EXTENSIONS_DIR/pom.xml" >&2
    exit 1
fi

if [ "$#" -eq 0 ]; then
    SELECTED=("${PROVIDERS[@]}")
elif [ "$1" = "--all" ] && [ "$#" -eq 1 ]; then
    read -r -a SELECTED <<< "$(echo $ALL)"
else
    SELECTED=("$@")
fi
for name in "${SELECTED[@]}"; do
    if ! grep -qx "$name" <<< "$ALL"; then
        echo "Unknown extension '$name', the extensions are:" $ALL >&2
        exit 1
    fi
done

if [ -z "$DEST" ] || [ "$DEST" = "/" ] || [ "$DEST" = "$HOME" ]; then
    echo "Refusing to use '$DEST' as the extensions folder" >&2
    exit 1
fi

# The build needs JDK 25+ (the platform's build-time weaver is compiled for it); Maven may run on an older default JDK
JAVA_MAJOR=$(mvn -v 2>/dev/null | sed -n 's/^Java version: \([0-9]*\).*/\1/p')
if [ -z "$JAVA_MAJOR" ] || [ "$JAVA_MAJOR" -lt 25 ]; then
    echo "Maven runs on Java ${JAVA_MAJOR:-?}, the build needs 25 or newer: set JAVA_HOME to a JDK 25+" >&2
    exit 1
fi

# The extensions compile against the platform in the local repository: install the one of the submodule
echo "Building the platform..."
mvn install -DskipTests -q -pl llm-vaadin-commons

# Always clean: classes left in target/ by a plain javac build (an IDE not set to Ajc) are considered up to date and are
# not woven, so every @Autowired field of the extension would be null at runtime
MODULES=$(printf "$EXTENSIONS_DIR/%s," "${SELECTED[@]}")
echo "Building ${SELECTED[*]} (version $VERSION)..."
mvn clean package -DskipTests -q -pl "${MODULES%,}"

# Collect the JARs first so a failed build never touches the extensions folder
JARS=()
for name in "${SELECTED[@]}"; do
    jar="$ROOT/$EXTENSIONS_DIR/$name/target/$name-$VERSION.jar"
    if [ ! -f "$jar" ]; then
        echo "Missing build output: $jar" >&2
        exit 1
    fi
    JARS+=("$jar")
done

mkdir -p "$DEST"
for name in "${SELECTED[@]}"; do
    # the JARs of the extension of any version (a flag file <jar>.STOPPED of a stopped extension stays)
    find "$DEST" -maxdepth 1 -type f -name "$name-*.jar" -delete
done
cp "${JARS[@]}" "$DEST/"

echo "Installed ${#JARS[@]} extensions into $DEST (restart the server to load them):"
for jar in "${JARS[@]}"; do
    echo "  $(basename "$jar")"
done
