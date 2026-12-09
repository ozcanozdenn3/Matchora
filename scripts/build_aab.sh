#!/bin/bash
# Google Play upload bundle. Signs with Matchora's upload key; never hands over an unsigned or debug-signed bundle.
set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SIGNING="${MATCHORA_ANDROID_SIGNING:-$HOME/matchora-keys/android-signing.properties}"
if [ ! -f "$SIGNING" ]; then
  echo "Signing settings not found: $SIGNING" >&2
  exit 1
fi

# Only the four signing settings are taken from the file; they reach Gradle as environment variables and are never printed.
while IFS='=' read -r key value; do
  case "$key" in
    MATCHORA_RELEASE_STORE_FILE|MATCHORA_RELEASE_STORE_PASSWORD|MATCHORA_RELEASE_KEY_ALIAS|MATCHORA_RELEASE_KEY_PASSWORD)
      export "$key=$value" ;;
  esac
done < "$SIGNING"
if [ ! -f "${MATCHORA_RELEASE_STORE_FILE:-}" ]; then
  echo 'The upload key named in the signing settings does not exist.' >&2
  exit 1
fi

cd "$PROJECT_ROOT"
./gradlew :composeApp:bundleRelease

BUNDLE="$PROJECT_ROOT/composeApp/build/outputs/bundle/release/composeApp-release.aab"
if [ ! -f "$BUNDLE" ]; then
  echo 'The release bundle was not produced.' >&2
  exit 1
fi
if ! jarsigner -verify "$BUNDLE" 2>/dev/null | grep -q 'jar verified'; then
  echo 'The release bundle is not signed; Google Play would refuse it.' >&2
  exit 1
fi
printf 'Google Play bundle: %s\n' "$BUNDLE"
