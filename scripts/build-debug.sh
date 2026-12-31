#!/bin/sh
# Build the debug APK in the Polydev sandbox.
#   ./scripts/build-debug.sh                 -> assembleNoAnalyticsDebug
#   ./scripts/build-debug.sh :data:testDebugUnitTest
set -e

cd "$(dirname "$0")/.."
. ./scripts/setup-env.sh

[ $# -eq 0 ] && set -- :presentation:assembleNoAnalyticsDebug

exec ./gradlew "$@" \
    -Pandroid.aapt2FromMavenOverride="$AAPT2_OVERRIDE" \
    --console=plain
