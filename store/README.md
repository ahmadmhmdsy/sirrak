# Store listing assets (P3.5–P3.7)

One source of truth for the launch listing, split by channel. The Arabic files are the primary
listing (Arabic-first product); the English files are the translation. Copy the fields into the
console of the channel you are publishing to and keep them in sync here — `scripts/validate-store.ps1`
checks the platform limits before upload.

| Folder / file | For | Notes |
| --- | --- | --- |
| `listing/ar/` | Google Play (Arabic), F-Droid `Name:ar` | primary |
| `listing/en/` | Google Play (English), F-Droid | translation |
| `play/data-safety.md` | Play Console → App content → Data safety | answers match the shipped code, not aspirations |
| `screenshots/` | Play, F-Droid, README | captured on the API 36 emulator, see `screenshots/README.md` |
| `graphics/` | Play feature graphic (1024×500) + app icon (512×512) | generated from `graphics/brand.json`; sizes/hashes in `graphics/manifest.json`; see `graphics/README.md` |
| `store-spec.json` | machine-readable launch rules | Play limits, locales, required files, screenshot rules, release artifacts, signing fingerprint — read by both validators |
| `../fdroid/` | F-Droid submission | metadata + build recipe |
| `../sbom.cdx.json` | CycloneDX 1.5 SBOM | generated from the licence registry, drift-tested (see below) |

## SBOM (`sbom.cdx.json`)

The SBOM is generated from the same `LicenceRegistry` that feeds Settings → About and `NOTICE`, so the
four consumers cannot disagree: `core/runtime/.../Sbom.kt` renders CycloneDX 1.5 JSON, the app entry
becomes the metadata subject, every other registry entry becomes a component with its SPDX id (or the
licence name for non-SPDX models such as Llama-3.2-Community), a `pkg:generic/...` purl, and
`sirrak:kind` + `sirrak:bundled` properties (bundled → `scope: required`, runtime-downloaded →
`excluded`). `LicenceRegistryAssetTest` fails when the committed SBOM drifts from the registry or misses
an entry, and rewrites `app/build/reports/sbom-expected.json` to make the fix mechanical.

Scope, stated honestly: the SBOM lists the **top-level components in the licence registry** (what the
about screen can name and what the notices cover), not the full transitive Maven/Gradle graph. A
dependency-graph SBOM is a separate build-time generator and a future increment.

## Validation

```powershell
pwsh -File scripts/validate-store.ps1    # listing limits, screenshots, graphics hashes, launch docs
pwsh -File scripts/release-check.ps1     # gradle gates + artifacts + signatures + store + screenshots
```

`validate-store.ps1` currently runs **79 checks** (character limits for name/short/full description/
What's new in both locales, shipped-name consistency, current version present in What's new, 2–8
portrait screenshots with Play's 320–3840 px side bounds, graphics dimensions + SHA-256 against the
manifest, and every launch document). Fixing it found and fixed two real launch blockers: the Arabic
and English short descriptions were 84/89 characters (limit 80) and the English What's new was 545
(limit 500).

## Artifacts (1.4.0 release, 30 Nov 2026)

The signing key is present on the release machine (`keystore.properties` + `keystore/sirrak-release.jks`,
both git-ignored), so each release below is a real signed, minified R8 build.

| Version | Artifact | Path | Size | SHA-256 |
| --- | --- | --- | --- | --- |
| **1.4.0** (current) | Signed release APK (libre) | `app/build/outputs/apk/libre/release/app-libre-release.apk` | 146,364,629 B (139.58 MiB) | `8CAD4031D43D379B1B3FF058294B5FAA2FB7E52864EB870AF7820FBCB00A93FA` |
| **1.4.0** (current) | Signed Play AAB (play) | `app/build/outputs/bundle/playRelease/app-play-release.aab` | 65,529,965 B (62.49 MiB) | `3AD05ECB562D77F17A687BE94A57B3F378851BD15D26C673E2CC777E41F05A6A` |
| 1.3.1 | Signed release APK (libre) | same path at that build | 146,298,577 B (139.52 MiB) | `B4372BF69CD2A50AADDB7462EC508CFF92D55F97C4B51C03BD122007AEE84E03` |
| 1.3.1 | Signed Play AAB (play) | same path at that build | 65,470,914 B (62.44 MiB) | `D871E5F1F4763416C7701C2B9481F3BC7D09A51F138FE7E629DDF62F96A27F90` |
| 1.3.0 | Signed release APK (libre) | same path at that build | 146,298,577 B (139.52 MiB) | `3CAB5E6559B680E1A90E76F00B8A7F73ABA7FDD47488B2E641025D84D3BEB490` |
| 1.3.0 | Signed Play AAB (play) | same path at that build | 65,468,032 B (62.44 MiB) | `AA89447153B03223A07BA99186B354B33AFC3ABFC0CF968EA6C48504E6F31C6E` |
| 1.2.0 | Signed release APK (libre) | same path at that build | 146,253,005 B (139.48 MiB) | `06F22124CDBCE4BB3E068D08BF0A170FC91C2C8273F4C26EFA38D4B57D21265A` |
| 1.1.2 | Signed release APK (libre) | same path at that build | 146,215,949 B (139.44 MiB) | `B45E210C6F73097CE831A9F5222EC484996B348CA1B15AC925169067A5738D23` |
| 1.0.0-rc2 (legacy) | Signed release AAB (play), as attached to that release | same path at that build | 64,938,759 B (61.93 MiB) | `BCB25473BEFF23E2EE3AC5E45C570A6C97C92B4A8331FAC70DF5A266C9997FCC` |

Signing certificate (local release key, not F-Droid's): certificate SHA-256
`4537ECEB9952AC9020EFFCEB8B50CB10AEB795772792D632CFC3D0B9F7106806`, 4,096-bit RSA, valid
10,000 days, alias `sirrak`. A checkout without the key builds an unsigned release, which is what
F-Droid wants. **Every rebuild changes these hashes** — `scripts/release-check.ps1` prints and records
fresh ones, re-record them here before attaching a release to a store or F-Droid MR.

The GitHub release `v1.4.0` attaches both artifacts plus `SHA256SUMS`; the emulator-verified artifact is
the libre APK (FD-16), and the play flavour differs only in its `BuildConfig.STORE` value. Screenshots in
`screenshots/` are refreshed from the signed releases: 01–05 and 07 from 1.3.0, and the two
version-bearing frames 06 and 08 recaptured from 1.4.0; the UI baseline in `../scripts/ui-baseline/`
predates all three. Provenance notes live in `screenshots/README.md`.

## Still needed before publishing

- Confirm the published `PRIVACY.md` / `SECURITY.md` links still open in both languages — they are
  already filled in `app/src/main/assets/config/app.json` and shown live in Settings → Privacy.
- Choose the source repository URL and fill every `TODO-` in `fdroid/metadata/app.sirrak.yml`.
- Register the Play upload key and run closed testing; upload `store/graphics/*.png` and the eight
  screenshots from `store/screenshots/` with the listing copy.
- Walk `docs/27-sirrak-launch-checklist.md` in the workspace docs.
