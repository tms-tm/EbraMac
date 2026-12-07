#!/bin/sh
# Starts the public demo. Writes config.txt from the example every start: demo data, no AI key (so nobody can spend
# credit through a public page), the host's port and its public domain. Railway sets PORT and RAILWAY_PUBLIC_DOMAIN.
cd /app || exit 1
mkdir -p data
# a mounted volume starts empty: give it the sample data once
[ -f data/users.txt ] || cp -r seed-data/. data/
rm -f data/app.lock
sed -e 's/\r$//' -e "s/^PWA_PORT=.*/PWA_PORT=${PORT:-8080}/" -e 's/^API_KEY=.*/API_KEY=/' -e 's/^FRONTEND=.*/FRONTEND=WEB/' \
    -e 's/^DEMO_DATA=.*/DEMO_DATA=true/' config.example.txt > config.txt
echo "PUBLIC_HOST=${PUBLIC_HOST:-$RAILWAY_PUBLIC_DOMAIN}" >> config.txt
exec java -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -cp bin penreturn.Main --web
