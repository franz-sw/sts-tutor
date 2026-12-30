#!/bin/sh
# Runs the pinned ktlint CLI (no Gradle plugin exists in this Amper project).
# The jar is downloaded once into build/prism/ktlint/ (gitignored) and reused.
set -u

VERSION="1.7.1"
SHA256="b596a05f09364e1997b644152683af12fef58944f3acf abdf78071f5a490eb98"
DIR="build/prism/ktlint"
JAR="$DIR/ktlint-$VERSION.jar"

if [ ! -f "$JAR" ]; then
    mkdir -p "$DIR" || exit 1
    URL="https://github.com/ktlint/ktlint/releases/download/$VERSION/ktlint"
    TMP="$JAR.tmp.$$"
    if command -v curl >/dev/null 2>&1; then
        curl -fL -o "$TMP" "$URL" || exit 1
    elif command -v wget >/dev/null 2>&1; then
        wget -O "$TMP" "$URL" || exit 1
    else
        printf 'ktlint: need curl or wget to download ktlint %s\n' "$VERSION" >&2
        exit 1
    fi
    if command -v sha256sum >/dev/null 2>&1; then
        expected=$(printf '%s' "$SHA256" | tr -d ' ')
        actual=$(sha256sum "$TMP" | cut -d' ' -f1)
        if [ "$actual" != "$expected" ]; then
            printf 'ktlint: sha256 mismatch for downloaded jar (got %s)\n' "$actual" >&2
            rm -f "$TMP"
            exit 1
        fi
    fi
    mv "$TMP" "$JAR" || exit 1
fi

exec java -jar "$JAR" "$@"
