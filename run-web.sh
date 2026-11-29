#!/usr/bin/env bash
# Starts the REST backend (plus the built React app, if present) without Maven or JavaFX.
# Needs a JDK 11+ and ./lib/sqlite-jdbc-*.jar + ./lib/slf4j-api-*.jar.
# Usage: ./run-web.sh [--port 8080]
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p out
CP=$(ls lib/*.jar | tr '\n' ':')
find src/main/java -name '*.java' ! -path '*/ui/*' ! -name Main.java > out/web-sources.txt
javac -cp "$CP" -d out @out/web-sources.txt
if [ -d frontend/node_modules ] && [ ! -d frontend/dist ]; then (cd frontend && npm run build); fi
exec java -cp "out:$CP" coderev.web.WebServer "$@"
