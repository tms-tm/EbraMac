#!/bin/sh
# macOS and Linux version of build.bat: compiles the Java backend into bin/.
cd "$(dirname "$0")" || exit 1
mkdir -p bin
if javac -encoding UTF-8 -d bin src/backend/penreturn/*.java; then
    echo "[SUCCESS] Compilation completed without errors."
else
    echo "[ERROR] Compilation failed."
    exit 1
fi
