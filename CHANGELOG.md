# Changelog

All notable changes to TugaSync will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.1.0] - 2026-05-17

### Added
- Initial release as part of the Tuga ecosystem v0.2.0 utility bundle for Geely Tugella head unit (Android 5.1, API 22).
- Two sync profiles: **Music** (audio library) and **Reports** (diagnostic exports from TugaStore).
- Bidirectional sync buttons: USB → Device and Device → USB.
- File transfer runs on `AsyncTask` with skip-if-same-size optimisation to avoid redundant copies.
- Progress display showing file count during sync.
- Landscape-locked UI matching head unit hardware.
- Shared design tokens (colours, typography, drawables) consumed from `tuga-design` workspace library (added in Phase 1).
- Package: `com.miktuga.sync` (renamed from `com.example.tugastore.sync` in Phase 1).
- Signed with the shared `_signing/tuga-release.jks` keystore (v1+v2+v3) so it installs as a sibling alongside TugaStore without signature conflicts.
