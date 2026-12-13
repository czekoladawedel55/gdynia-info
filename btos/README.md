# BTOS 0.1 Alpha

BTOS is an independent Debian 13 (trixie) remix for x86-64 PCs, with XFCE, the original project Internet Explorer, and a native BT Store for Linux. It is not a new kernel and is not affiliated with Microsoft or Debian.

- Hybrid Live ISO with BIOS/UEFI boot and graphical Debian Installer; no unattended disk partitioning. Test in a VM first. Back up files before physical installation.
- Linux amd64 kernel, Mesa, NetworkManager, PipeWire, selected redistributable firmware for Intel/AMD/Realtek/Atheros/Broadcom/MediaTek. Exact hardware and Secure Boot compatibility need testing.
- Internet Explorer: existing Electron source, icon and regional portal; official Electron Linux runtime is fetched and checked against its upstream SHA-256 list. The runtime itself is fixed for this ISO; browser engine security updates require a new runtime/image. Never disable Chromium's sandbox.
- BT Store: native GTK interface, direct PackageKit installs of real Debian packages from configured authenticated repositories. Standard PolicyKit approval is retained. GNOME Software provides a full repository catalog. A status log shows real transactions.
- Our two apps: built-in offline copies. User-level application updates are enabled by an explicit first-run choice in BT Store and then checked by a documented systemd user timer. Updates only from this project's fixed HTTPS origin, with size, SHA-256 and archive member checks; no root, no downgrade, atomic current-release pointer. The project HTTPS manifest is not a separately signed repository; trust in this repository is required. OS updates use Debian's signed apt repositories. The separate Electron engine is not covered by the application updater.
- BTBlocks remains listed as a Windows/Android project; native Linux build not yet available. EXE/APK do not run natively.

## Build
The workflow .github/workflows/btos.yml runs a Debian 13 container with live-build on a disposable GitHub runner. It checks the ISO boot metadata and uploads ISO plus SHA256SUMS as a workflow artifact. No device or disk installation is performed by CI. The initial image is an alpha until VM boot and installation are tested.

The separate Pages workflow publishes Linux application bundles from their actual source. A release must have a higher numeric version in public-browser/app/package.json or btos/store/version.json to be applied. Never put signing keys or private data in this repository.

## Development
Local syntax and archive tests: python3 btos/test_apps.py. Run the build only on a disposable Debian amd64 build host or in the supplied CI container. The build script refuses paths outside its dedicated temporary directory.
