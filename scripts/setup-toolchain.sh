#!/usr/bin/env bash
# Portable Android toolchain for a no-root sandbox.
# Installs JDK 21, Gradle and the Android SDK under $HOME/toolchain.
set -euo pipefail

ROOT="$HOME/toolchain"
mkdir -p "$ROOT"

log() { echo "[$(date +%H:%M:%S)] $*"; }

# ---------- JDK ----------
if [ ! -d "$ROOT/jdk" ]; then
  log "fetching Temurin 21 JDK"
  mkdir -p "$ROOT/jdk-tmp"
  curl -fsSL -o "$ROOT/jdk.tar.gz" \
    "https://api.adoptium.net/v3/binary/latest/21/ga/linux/x64/jdk/hotspot/normal/eclipse"
  tar xzf "$ROOT/jdk.tar.gz" -C "$ROOT/jdk-tmp"
  mv "$ROOT"/jdk-tmp/jdk-* "$ROOT/jdk"
  rm -rf "$ROOT/jdk-tmp" "$ROOT/jdk.tar.gz"
fi
export JAVA_HOME="$ROOT/jdk"
export PATH="$JAVA_HOME/bin:$PATH"
log "java: $(java -version 2>&1 | head -1)"

# ---------- Gradle ----------
if [ ! -d "$ROOT/gradle" ]; then
  log "fetching Gradle"
  curl -fsSL -o "$ROOT/gradle.zip" "https://services.gradle.org/distributions/gradle-9.9.3-bin.zip"
  unzip -q "$ROOT/gradle.zip" -d "$ROOT/gradle-tmp"
  mv "$ROOT"/gradle-tmp/gradle-* "$ROOT/gradle"
  rm -rf "$ROOT/gradle-tmp" "$ROOT/gradle.zip"
fi
export PATH="$ROOT/gradle/bin:$PATH"
log "gradle: $(gradle --version 2>&1 | grep Gradle | head -1)"

# ---------- Android SDK ----------
export ANDROID_HOME="$ROOT/android-sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
mkdir -p "$ANDROID_HOME/cmdline-tools"

if [ ! -d "$ANDROID_HOME/cmdline-tools/latest" ]; then
  log "fetching cmdline-tools"
  curl -fsSL -o "$ROOT/cmdtools.zip" \
    "https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip"
  unzip -q "$ROOT/cmdtools.zip" -d "$ANDROID_HOME/cmdline-tools"
  mv "$ANDROID_HOME/cmdline-tools/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
  rm -f "$ROOT/cmdtools.zip"
fi

export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"

yes 2>/dev/null | sdkmanager --sdk_root="$ANDROID_HOME" --licenses >/dev/null 2>&1 || true
log "installing platform + build-tools"
sdkmanager --sdk_root="$ANDROID_HOME" "platform-tools" "platforms;android-36" "build-tools;36.0.0" >/dev/null

log "DONE"
sdkmanager --sdk_root="$ANDROID_HOME" --list_installed 2>/dev/null | head -20
