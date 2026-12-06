#!/usr/bin/env bash
# Downloads the MySQL JDBC driver (once), waits for MySQL, compiles and runs the app.
# Usage: bash run.sh [--setup-only]
set -euo pipefail
cd "$(dirname "$0")"

DRIVER_VERSION="8.4.0"
DRIVER_JAR="lib/mysql-connector-j-${DRIVER_VERSION}.jar"
DRIVER_URL="https://repo1.maven.org/maven2/com/mysql/mysql-connector-j/${DRIVER_VERSION}/mysql-connector-j-${DRIVER_VERSION}.jar"

if [ ! -f "$DRIVER_JAR" ]; then
  echo ">> Downloading MySQL JDBC driver ${DRIVER_VERSION} ..."
  mkdir -p lib
  curl -fsSL "$DRIVER_URL" -o "$DRIVER_JAR"
fi

echo ">> Compiling ..."
rm -rf out && mkdir -p out
javac -cp "$DRIVER_JAR" -d out *.java

[ "${1:-}" = "--setup-only" ] && { echo ">> Setup done."; exit 0; }

# In a Codespace MySQL runs in a sibling container on localhost:3306.
# Skipped automatically if DB_URL points somewhere else.
if [ -z "${DB_URL:-}" ]; then
  echo ">> Waiting for MySQL on localhost:3306 ..."
  for i in $(seq 1 90); do
    if (exec 3<>/dev/tcp/127.0.0.1/3306) 2>/dev/null; then
      # Port is open; give the init script (schema.sql) a moment on first start.
      sleep 3
      break
    fi
    sleep 2
  done
fi

echo ">> Starting Hotel Management System"
exec java -cp "out:$DRIVER_JAR" HotelManagementSystem
