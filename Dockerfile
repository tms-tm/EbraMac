# Public demo build (Railway or any container host). The counter computer does not need this: use run.bat or run.sh.
FROM eclipse-temurin:17-jdk
WORKDIR /app
COPY src ./src
COPY data ./seed-data
COPY imports ./imports
COPY config.example.txt deploy.sh ./
RUN rm -f seed-data/app.lock seed-data/pending.txt \
    && javac -encoding UTF-8 -d bin src/backend/penreturn/*.java \
    && sed -i 's/\r$//' deploy.sh
CMD ["sh", "deploy.sh"]
