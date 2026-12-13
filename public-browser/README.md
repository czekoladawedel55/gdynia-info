# Internet Explorer Community Edition
Public preview, separate local profile. Shared region catalog in site/world/region.js (ISO country codes, native language defaults, curated provider links). No sign-in backend, no mail collection. External publishers and operators are not mirrored. Gdynia remains the only integrated GTFS board. Legacy engines are unsupported; do not use for sensitive sign-ins.


## Release policy — three platforms (owner's requirement)
Every requested browser feature or bug fix is evaluated and implemented on Android, Windows and macOS wherever applicable. A shared portal-only change must be checked on all three platforms; it need not rebuild unchanged binaries, but the latest compatible downloads must remain available.
- Use one release version for Android APK, Windows Setup EXE and macOS APP ZIP.
- Preserve the original icon, existing profiles/settings and platform-specific security controls.
- Preserve Android package identity and signing key for in-place upgrades; keep private signing material outside the public repository.
- Build and verify each platform artifact independently, including package integrity, version and signing where applicable. Clearly report any platform that has not been built or tested; never relabel an old APK as a new release.
- The public download page should list only current packages with platform/version and SHA-256. Replace older packages only after the new package for that platform is successfully built; retain the last verified package with its actual version if a build fails. Never advertise an unavailable download as ready.
- Regional portals, language settings, navigation fixes and interface changes should remain consistent across the three platforms when technically possible.

## Android public release
Package ID: pl.bartek.retroexplorer.community (separate from the older private build). The release signing key is stored locally on the owner's Mac, not committed to GitHub. Source is in public-browser/android; copy site/world/catalog.json to assets/catalog.json before building. Build with Android SDK 35/build tools and Java 17, min SDK 26, then sign with the same community key. Verify with apksigner and publish at site/download/InternetExplorer_Public.apk and update android-manifest.json together. The Pages workflow verifies its byte length, hash and ZIP integrity. Android remains manually signed; no automatic signing secret configured in CI.
