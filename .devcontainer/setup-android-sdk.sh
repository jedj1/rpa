#!/usr/bin/env bash
# Codespaces bootstrap: installs Android cmdline-tools and accepts licenses.
# AGP auto-downloads platform/build-tools/NDK/cmake during the first build
# once licenses are accepted - no version pinning needed here.
set -euo pipefail

SDK="${ANDROID_HOME:-$HOME/android-sdk}"
mkdir -p "$SDK"

if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
  echo ">> fetching Android cmdline-tools..."
  curl -fsSL -o /tmp/ct.zip https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip
  unzip -q /tmp/ct.zip -d /tmp/ct
  mkdir -p "$SDK/cmdline-tools/latest"
  mv /tmp/ct/cmdline-tools/* "$SDK/cmdline-tools/latest/"
  rm -rf /tmp/ct /tmp/ct.zip
fi

echo ">> accepting SDK licenses..."
yes | "$SDK/cmdline-tools/latest/bin/sdkmanager" --licenses > /dev/null 2>&1 || true

echo ">> Android SDK ready at $SDK"
