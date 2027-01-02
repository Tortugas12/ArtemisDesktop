#!/usr/bin/env bash
# Every check, the same locally and in CI: the rule guard's tests, then this project's own checks.
set -euo pipefail
cd "$(dirname "$0")/.."
python3 -m unittest discover -q -s scripts/guard
version="$(tr -d '[:space:]' < VERSION)"
./gradlew :app:testNonRoot_gameDebugUnitTest :app:lintNonRoot_gameDebug -Drobolectric.dependency.repo.url=https://maven-central.storage-download.googleapis.com/maven2 --stacktrace
./gradlew :app:assembleNonRoot_gameDebug --stacktrace
echo "All checks passed."
