#!/usr/bin/env sh
set -eu

SCRIPT_DIR="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
cd "$SCRIPT_DIR"

if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ]; then
    :
elif command -v javac >/dev/null 2>&1; then
    unset JAVA_HOME || true
else
    echo "Set JAVA_HOME to a JDK 21 installation or add JDK 21 to PATH." >&2
    exit 1
fi

exec "$SCRIPT_DIR/mvnw" -q javafx:run "$@"
