#!/usr/bin/env bash
set -euo pipefail
adb install -r "${RUNNER_TEMP:?}/demo.apk"
appium --address 127.0.0.1 --port 4723 --log-level warn &
server=$!
trap 'kill "$server" 2>/dev/null || true' EXIT
curl -fsS --retry 15 --retry-delay 2 --retry-connrefused http://127.0.0.1:4723/status
mvn -B -Dgroups=mobile test
