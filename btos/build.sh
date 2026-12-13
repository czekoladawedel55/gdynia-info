#!/bin/bash
set -euo pipefail
export DEBIAN_FRONTEND=noninteractive
SRC="$(cd "$(dirname "$0")/.." && pwd)"
OUT="${1:-/out}"
test "$(id -u)" = 0
test "$(dpkg --print-architecture)" = amd64
. /etc/os-release
test "$VERSION_CODENAME" = trixie
mkdir -p "$OUT"
WORK="$(mktemp -d /tmp/btos-live.XXXXXX)"
cd "$WORK"
lb config --mode debian --distribution trixie --architecture amd64 \
 --binary-image iso-hybrid --bootloaders "syslinux grub-efi" \
 --debian-installer live --debian-installer-gui true \
 --archive-areas "main contrib non-free non-free-firmware" \
 --apt-secure true --firmware-binary true --firmware-chroot true \
 --iso-volume "BTOS_01_AMD64" --iso-application "BTOS 0.1 Alpha" \
 --image-name BTOS-0.1-amd64 --checksums sha256 \
 --bootappend-live "boot=live components username=btos hostname=btos"
mkdir -p config/package-lists config/includes.chroot
cp "$SRC/btos/packages.list.chroot" config/package-lists/btos.list.chroot
cp -a "$SRC/btos/overlay/." config/includes.chroot/
root=config/includes.chroot
chmod 0755 "$root/usr/local/bin/btos-launch"
mkdir -p "$root/etc/systemd/user/timers.target.wants" "$root/opt/btos/apps" "$root/opt/btos/electron"
ln -s ../btos-app-updates.timer "$root/etc/systemd/user/timers.target.wants/btos-app-updates.timer"
python3 "$SRC/btos/build_apps.py" --dest "$WORK/app-bundles" --seed "$root/opt/btos/apps"
# Runtime comes only from the official Electron project, never a custom mirror.
VER=45.7.0
FILE="electron-v$VER-linux-x64.zip"
URL="https://github.com/electron/electron/releases/download/v$VER"
curl --fail --location --retry 3 "$URL/SHASUMS256.txt" -o "$WORK/SHASUMS256.txt"
curl --fail --location --retry 3 "$URL/$FILE" -o "$WORK/$FILE"
awk -v name="$FILE" '$2==name || $2=="*"name {print $1"  "name;found=1} END{if(!found)exit 1}' SHASUMS256.txt | sha256sum -c -
unzip -q "$FILE" -d "$root/opt/btos/electron"
test -x "$root/opt/btos/electron/electron"
chown root:root "$root/opt/btos/electron/chrome-sandbox"
chmod 4755 "$root/opt/btos/electron/chrome-sandbox"
mkdir -p "$root/etc/skel/Desktop"
cp "$root/usr/share/applications/btos-internet-explorer.desktop" "$root/etc/skel/Desktop/"
cp "$root/usr/share/applications/btos-store.desktop" "$root/etc/skel/Desktop/"
chmod +x "$root/etc/skel/Desktop/"*.desktop
lb build
ISO="$(find "$WORK" -maxdepth 1 -type f -name '*.iso' -print -quit)"
test -n "$ISO"
xorriso -indev "$ISO" -report_el_torito plain
xorriso -indev "$ISO" -ls /live
cp "$ISO" "$OUT/BTOS-0.1-amd64.iso"
(cd "$OUT" && sha256sum BTOS-0.1-amd64.iso > SHA256SUMS)
chmod a+r "$OUT/BTOS-0.1-amd64.iso" "$OUT/SHA256SUMS"
