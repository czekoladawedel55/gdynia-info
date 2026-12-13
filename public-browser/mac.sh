#!/bin/bash
set -euo pipefail
APP_DIR="$(cd "$(dirname "$0")/../Resources/app" && pwd)"
BASE="$HOME/Library/Application Support/Internet Explorer Public"
mkdir -p "$BASE"
notify(){ /usr/bin/osascript - "$1" <<'APPLESCRIPT'
on run argv
 display dialog (item 1 of argv) with title "Internet Explorer" buttons {"OK"} default button 1
end run
APPLESCRIPT
}
confirm(){ /usr/bin/osascript - "$1" <<'APPLESCRIPT'
on run argv
 display dialog (item 1 of argv) with title "Internet Explorer" buttons {"Cancel", "Download"} default button "Download" cancel button "Cancel"
end run
APPLESCRIPT
}
OS="$(/usr/bin/sw_vers -productVersion)"
MAJOR="${OS%%.*}"; REST="${OS#*.}"; MINOR="${REST%%.*}"
if [ "$MAJOR" -lt 10 ] || { [ "$MAJOR" -eq 10 ] && [ "$MINOR" -lt 11 ]; }; then notify "OS X 10.11 or later required."; exit 1; fi
ARCH=x64
if [ "$(/usr/bin/uname -m)" = arm64 ] || [ "$(/usr/sbin/sysctl -n hw.optional.arm64 2>/dev/null || true)" = 1 ]; then ARCH=arm64; fi
if [ "$MAJOR" -ge 13 ]; then VER=45.7.0
elif [ "$MAJOR" -eq 12 ]; then VER=43.9.2
elif [ "$MAJOR" -eq 11 ]; then VER=32.3.3
elif [ "$MINOR" -ge 15 ]; then VER=32.3.3
elif [ "$MINOR" -ge 13 ]; then VER=26.6.10
else VER=19.1.9; fi
RUNTIME="$BASE/runtime-$VER-$ARCH"
EXE="$RUNTIME/Electron.app/Contents/MacOS/Electron"
if [ ! -x "$EXE" ]; then
 confirm "Download official Electron $VER ($ARCH)? Internet access and approximately 500 MB free space required. Older engines are unsupported. Do not use them for sensitive logins." >/dev/null || exit 0
 TMP="$(/usr/bin/mktemp -d "$BASE/install.XXXXXX")"
 trap 'rm -rf "$TMP"' EXIT
 NAME="electron-v$VER-darwin-$ARCH.zip"; URL="https://github.com/electron/electron/releases/download/v$VER"
 if ! /usr/bin/curl --fail --location --silent --show-error --retry 2 --connect-timeout 20 --max-time 1200 "$URL/SHASUMS256.txt" -o "$TMP/sums.txt" || ! /usr/bin/curl --fail --location --silent --show-error --retry 2 --connect-timeout 20 --max-time 1200 "$URL/$NAME" -o "$TMP/$NAME"; then notify "Download failed. Check connection and system certificates."; exit 1; fi
 EXPECTED="$(/usr/bin/awk -v name="$NAME" '$2==name || $2=="*"name {print $1; exit}' "$TMP/sums.txt")"
 ACTUAL="$(/usr/bin/shasum -a 256 "$TMP/$NAME" | /usr/bin/awk '{print $1}')"
 if [ -z "$EXPECTED" ] || [ "$EXPECTED" != "$ACTUAL" ]; then notify "SHA-256 mismatch. Installation stopped."; exit 1; fi
 /usr/bin/ditto -x -k "$TMP/$NAME" "$TMP/unpacked"
 if [ ! -x "$TMP/unpacked/Electron.app/Contents/MacOS/Electron" ]; then notify "Invalid engine archive."; exit 1; fi
 if [ -d "$RUNTIME" ]; then rm -rf "$RUNTIME"; fi
 mv "$TMP/unpacked" "$RUNTIME"
 rm -rf "$TMP"; trap - EXIT
fi
exec "$EXE" "$APP_DIR"
