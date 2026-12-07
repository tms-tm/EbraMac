#!/bin/sh
# macOS and Linux version of run.bat. Pass --web, --console or --gui as with run.bat.
cd "$(dirname "$0")" || exit 1
[ -f config.txt ] || cp config.example.txt config.txt
[ -f bin/penreturn/Main.class ] || sh build.sh || exit 1
echo "Starting PenReturn (FRONTEND in config.txt: WEB or CONSOLE)..."
exec java -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -cp bin penreturn.Main "$@"
