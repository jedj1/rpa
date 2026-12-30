#!/usr/bin/env bash
# One-shot APK build inside a Codespace: submodules -> assemblePure -> GitHub prerelease.
# The APK lands on the repo's Releases page so the phone can download it directly.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

echo ">> submodules..."
git submodule update --init --recursive

echo ">> assemblePure (arm64-v8a, lintVital skipped for speed)..."
./gradlew :app:assemblePure -PpureAbi=arm64-v8a -PskipLintVital --stacktrace

APK=$(ls app/build/outputs/apk/pure/*release*.apk 2>/dev/null | head -1)
if [ -z "${APK:-}" ]; then
  echo "!! no release APK found in app/build/outputs/apk/pure/" >&2
  exit 1
fi
echo ">> built: $APK ($(du -h "$APK" | cut -f1))"

TAG="codespace-build-$(date +%Y%m%d-%H%M%S)"
gh release create "$TAG" "$APK" --prerelease --target "$(git rev-parse HEAD)" \
  --title "$TAG" --notes "Built in Codespace ($(git rev-parse --short HEAD))"
echo ">> uploaded as prerelease '$TAG'"
echo ">> on your phone: https://github.com/jedj1/rpa/releases -> download the .apk"
