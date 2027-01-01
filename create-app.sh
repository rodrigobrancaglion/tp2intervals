#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BOOT_DIR="$ROOT_DIR/boot"
ELECTRON_DIR="$ROOT_DIR/electron"
JDK_TOOL="$ROOT_DIR/jdktool/jdkutil.py"
TRIM_TOOL="$ROOT_DIR/jdktool/trim_playwright_driver.py"

detect_target() {
  local system machine
  system="$(uname -s)"
  machine="$(uname -m)"

  case "$system" in
    Darwin)
      TARGET_OS=mac
      # Under Rosetta, uname reports x86_64. Build for the physical Mac by default.
      if [[ "$machine" == x86_64 ]] && /usr/sbin/sysctl -n hw.optional.arm64 2>/dev/null | grep -q '^1$'; then
        TARGET_ARCH=arm64
      elif [[ "$machine" == arm64 || "$machine" == aarch64 ]]; then
        TARGET_ARCH=arm64
      else
        TARGET_ARCH=x64
      fi
      ;;
    Linux)
      TARGET_OS=linux
      ;;
    MINGW*|MSYS*|CYGWIN*)
      TARGET_OS=win
      ;;
    *)
      echo "Unsupported build operating system: $system" >&2
      exit 1
      ;;
  esac

  if [[ "$TARGET_OS" != mac ]]; then
    case "$machine" in
      x86_64|amd64) TARGET_ARCH=x64 ;;
      arm64|aarch64) TARGET_ARCH=arm64 ;;
      *) echo "Unsupported CPU architecture: $machine" >&2; exit 1 ;;
    esac
  fi

  if [[ "$TARGET_OS" == win && "$TARGET_ARCH" != x64 ]]; then
    echo "The project currently provides a Windows JRE for x64 only." >&2
    exit 1
  fi
  if [[ "$TARGET_OS" == linux && "$TARGET_ARCH" == arm64 ]]; then
    echo "The JDK inventory does not currently include a Linux arm64 JRE." >&2
    exit 1
  fi
}

run_jdk_tool() {
  if command -v python3 >/dev/null 2>&1; then
    python3 "$JDK_TOOL" "$@"
  elif command -v python >/dev/null 2>&1; then
    python "$JDK_TOOL" "$@"
  else
    echo "Python 3 is required to prepare the bundled JRE." >&2
    exit 1
  fi
}

detect_target
echo "Building TP2 Intervals for $TARGET_OS/$TARGET_ARCH"

JDK_DIR="$ROOT_DIR/jdktool/jdks/$TARGET_OS/$TARGET_ARCH/jdk"
if ! find "$JDK_DIR" -type f \( -name java -o -name java.exe \) -print -quit 2>/dev/null | grep -q .; then
  run_jdk_tool download unzip -o "$TARGET_OS" -a "$TARGET_ARCH"
fi

echo "Building Spring Boot backend"
(
  cd "$BOOT_DIR"
  ./gradlew clean bootJar
)

RAW_JAR="$BOOT_DIR/build/libs/tp2intervals.jar"
ARTIFACT_JAR="$ELECTRON_DIR/artifact/boot.jar"
mkdir -p "$ELECTRON_DIR/artifact"
if command -v python3 >/dev/null 2>&1; then
  python3 "$TRIM_TOOL" --os "$TARGET_OS" --arch "$TARGET_ARCH" --input "$RAW_JAR" --output "$ARTIFACT_JAR"
elif command -v python >/dev/null 2>&1; then
  python "$TRIM_TOOL" --os "$TARGET_OS" --arch "$TARGET_ARCH" --input "$RAW_JAR" --output "$ARTIFACT_JAR"
else
  echo "Python 3 is required to trim the Playwright driver bundle." >&2
  exit 1
fi

echo "Building Angular interface"
npm run build --prefix "$ROOT_DIR/ui" -- --base-href=./

echo "Building Electron desktop package"
(
  cd "$ELECTRON_DIR"
  npx electron-vite build
  if [[ "${TP2_SKIP_CODE_SIGNING:-0}" == 1 ]]; then
    CSC_IDENTITY_AUTO_DISCOVERY=false npx electron-builder --dir "--$TARGET_OS" "--$TARGET_ARCH"
  else
    npx electron-builder --dir "--$TARGET_OS" "--$TARGET_ARCH"
  fi
)

case "$TARGET_OS" in
  mac) OUTPUT="$ELECTRON_DIR/dist/mac-$TARGET_ARCH/tp2intervals.app" ;;
  linux) OUTPUT="$ELECTRON_DIR/dist/linux-unpacked" ;;
  win) OUTPUT="$ELECTRON_DIR/dist/win-unpacked" ;;
esac

echo "Desktop package created at $OUTPUT"
