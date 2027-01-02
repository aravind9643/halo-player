# VX Player: notes for agents

Start with the shared rules in [android-core's AGENTS.md](https://github.com/aravind9643/android-core/blob/main/AGENTS.md)
(locally `../android-core/AGENTS.md`). This file only adds what is specific to VX Player.

- Package and application ID: `io.aravind9643.vxplayer`. Release files: `VX-Player-<version>-<abi>.apk`.
- Build and test: `mise x java@21.0.13.1+2.0.LTS -- ./gradlew.bat assembleRelease testDebugUnitTest`
  (add `--max-workers=2 "-Dorg.gradle.jvmargs=-Xmx2g"` when other builds are running).

## Specific to VX Player

- The product was once called Halo. Code names are VX now, but these stored names stay: `halo_prefs`, `halo_vault`,
  `halo_opensubtitles`, `halo_network`, the `halonet://` scheme, `halo_playback_channel`. Signing secrets are
  `HALO_KEYSTORE_BASE64`, `HALO_KEYSTORE_PASSWORD`, `HALO_KEY_ALIAS`, `HALO_KEY_PASSWORD` (alias default `halo`).
- FFmpeg decoders come from `app/libs/nextlib-vx.aar`, built by `.github/workflows/codecs.yml` from `codecs/`. It
  must contain all four ABIs. Don't edit the AAR by hand.
- Theme choices live in the app's own `AppSettings` (mapped to `ThemeSettings`), not in `ThemeStore`, so backups
  keep them. Keep it that way unless migrating carefully.
- The vault has its own PIN, separate from the optional app lock. Never weaken or bypass either.
- The release workflow's `tests` job starts a Samba share for network tests (`VX_SMB_*`). Keep it when editing CI.
- Known follow-up: `MainViewModel` (~950 lines) and `PlayerController` (~1,340) still need splitting.
