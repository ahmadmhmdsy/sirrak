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
`sirrak:kind`, `sirrak:bundled` and `sirrak:licenceClass` properties (bundled → `scope: required`, runtime-downloaded →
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

## Artifacts (2.10.1 signed build, 24 Dec 2026)

The signing key is present on the release machine (`keystore.properties` + `keystore/sirrak-release.jks`,
both git-ignored), so each release below is a real signed, minified R8 build.

| Version | Artifact | Path | Size | SHA-256 |
| --- | --- | --- | --- | --- |
| **2.10.1** (current) | Signed release APK (libre) | `app/build/outputs/apk/libre/release/app-libre-release.apk` | 165,446,147 B (157.78 MiB) | `E687D1ADF68250767FE55205A3C8C2EC0E3B81A98BD240A2761D38085154D06A` |
| **2.10.1** (current) | Signed Play AAB (play) | `app/build/outputs/bundle/playRelease/app-play-release.aab` | 74,228,247 B (70.79 MiB) | `F38A7465E962A543259E1A5028F1F89DAD13FA93AD65F747A825281D744A50C3` |
| 2.10.0 | Signed release APK (libre) | same path at that build | 165,446,959 B (157.78 MiB) | `2F92DDA9F23F813E98AB7E83F972038833A6D539E62E0B1179E6E7F754419988` |
| 2.10.0 | Signed Play AAB (play) | same path at that build | 74,222,019 B (70.78 MiB) | `22EA8CA93B39C23CCDF0A6699847A2390419E208C116EB00379631486C3F7734` |
| 2.7.0 | Signed release APK (libre) | same path at that build | 165,263,683 B (157.61 MiB) | `BDBC6C72871E5BD1E9841478AB1A879EA5A31708D46E97BA76D1C5A9C4CFBD6D` |
| 2.7.0 | Signed Play AAB (play) | same path at that build | 74,034,258 B (70.60 MiB) | `1F6B4943A20177E9A30A7D6169697E2BC11311ECBEDD9A93259728D72805495E` |
| 2.6.0 | Signed release APK (libre) | same path at that build | 165,259,503 B (157.60 MiB) | `8EE33671C85279DC9E89AE299A97D5605A842E1860669490FD0ECC49FA981D35` |
| 2.6.0 | Signed Play AAB (play) | same path at that build | 74,017,783 B (70.59 MiB) | `23ACDB642A64D799FDDC23EF8E08A9A5ED851C087F786616C985703FA6CCB0AB` |
| 2.5.0 | Signed release APK (libre) | same path at that build | 165,244,601 B (157.59 MiB) | `66CA171E5590FF4D5BFA13779D8D8363E9C036329634CC437A7FDB2DEB405348` |
| 2.5.0 | Signed Play AAB (play) | same path at that build | 74,018,757 B (70.59 MiB) | `1AE376A45F7D68563E00D5610F6BBEE712A6B93B3FAB027B7DF2EF42CDC98E02` |
| 2.4.0 | Signed release APK (libre) | same path at that build | 165,214,913 B (157.56 MiB) | `B0187BB1E8B5040E57C42C585900121B9E8DF6BC5315114AD5DBB4192AED4A9E` |
| 2.4.0 | Signed Play AAB (play) | same path at that build | 73,983,580 B (70.56 MiB) | `1070CA9C8852CFBB926D3B9CA354A0DF8FDB66A96047E46CB55A117107CA7426` |
| 2.3.0 | Signed release APK (libre) | same path at that build | 165,183,133 B (157.53 MiB) | `515A4473E250631F95B48B35429177F988A52CD2C86DADE673BA59277FEB7598` |
| 2.3.0 | Signed Play AAB (play) | same path at that build | 73,959,039 B (70.53 MiB) | `A95590A9C83C4B146A26FB98ABF63DEF1BF8EC7AA95AC775F6E4C525DCDCC9F2` |
| 2.2.9 | Signed release APK (libre) | same path at that build | 163,288,538 B (155.72 MiB) | `4A86ACB6AFD3EC3AF2651B37AC014A807130A8D3973B632C2C9BD5AE11CD6190` |
| 2.2.9 | Signed Play AAB (play) | same path at that build | 73,392,281 B (69.99 MiB) | `B3E601D502953BCB39228231912CD1E2EE43E7F1172DE8B7622AB3914AE1116C` |
| 2.2.8 | Signed release APK (libre) | `app/build/outputs/apk/libre/release/app-libre-release.apk` | 163,288,606 B (155.72 MiB) | `7C19125C093C5587B72C0E0F2486FF0C93D61A2588537EE81083F25707E3B3D3` |
| 2.2.8 | Signed Play AAB (play) | `app/build/outputs/bundle/playRelease/app-play-release.aab` | 73,390,466 B (69.99 MiB) | `53FAFAAF6522FD77D5A703275EB7CF27D464FA1976E2313A79BF9BD2995DEDA5` |
| 2.2.7 | Signed release APK (libre) | `app/build/outputs/apk/libre/release/app-libre-release.apk` | 163,287,706 B (155.72 MiB) | `32AA07423698C2ABA90BD5B76E3156005B102CA30D2A6A16AD3DF9ABCC779C49` |
| 2.2.7 | Signed Play AAB (play) | `app/build/outputs/bundle/playRelease/app-play-release.aab` | 73,384,316 B (69.99 MiB) | `3EF1B63E86C2CB42ED443A7D6A8933AC6847F1D5074E2A6E37C9F2029A4A0FB9` |
| 2.2.6 | Signed release APK (libre) | same path at that build | 163,285,642 B (155.72 MiB) | `F027B3902551A628A5DEC8B6E8C5C44971C7ECC4CEC0CE82EBDF936FA3A84928` |
| 2.2.6 | Signed Play AAB (play) | same path at that build | 73,377,838 B (69.98 MiB) | `4DCCD53B4F1FF1A2F4D754B90B982025BE50AB3E43288E3658D6ED5DAB42B508` |
| 2.2.5 | Signed release APK (libre) | `app/build/outputs/apk/libre/release/app-libre-release.apk` | 163,285,642 B (155.72 MiB) | `35D236D4F094DEDB14FA549717E5F9B1C1C58FB3BF7B9F0D51A2C926EC442752` |
| 2.2.5 | Signed Play AAB (play) | `app/build/outputs/bundle/playRelease/app-play-release.aab` | 73,376,323 B (69.98 MiB) | `E85641AAADE2163D30257B08ED891726B3F5F938D1D180F0B7D6D41B771BF490` |
| 2.2.4 | Signed release APK (libre) | same path at that build | 163,240,594 B (155.68 MiB) | `85F8516311E6BEBC9C197D5AAE31AC65263AE6019FC09887DDAED82726BAF287` |
| 2.2.4 | Signed Play AAB (play) | same path at that build | 73,343,904 B (69.95 MiB) | `E4FFBC02A3B7CAAA032A0ACE1031766F98B93C7CF3DA0B35EB11C9E8B6A3C69D` |
| 2.2.3 | Signed release APK (libre) | same path at that build | 163,238,642 B (155.68 MiB) | `6C084B5ABB24509537C772D25B540EB4C9355824A923E009BB9981A4617A8BED` |
| 2.2.3 | Signed Play AAB (play) | same path at that build | 73,342,553 B (69.94 MiB) | `773B596ED8C4E8DC26176521E569003C4314B6E29E0B3E97C9D998F6AB5263C4` |
| 2.2.2 | Signed release APK (libre) | same path at that build | 163,236,282 B (155.67 MiB) | `83DEE8069537460AE67EDEBB1A4DB13C43E062B7ED2DAFDBCC6D9AE45F0A0870` |
| 2.2.2 | Signed Play AAB (play) | same path at that build | 73,345,751 B (69.95 MiB) | `30F73A5435EB312194D08AF42DEE3EE41BE977486822DD8C2E7A6AB5E49E7434` |
| 2.2.1 | Signed release APK (libre) | same path at that build | 163,234,846 B (155.67 MiB) | `0330BA60FE95EF844538AC42FC60E9192AC8C26E1B17D15B87652E64791387B5` |
| 2.2.1 | Signed Play AAB (play) | same path at that build | 73,341,299 B (69.94 MiB) | `F4C7BE95D1EE68C1D0652A690AE2DA5696C90E23C83BA1F3D4B9E2ECCC9D7372` |
| 2.2.0 | Signed release APK (libre) | same path at that build | 163,209,418 B (155.65 MiB) | `BA2E5C0932D16892C2D2BA75E743128B8CC1A54CF594F3590BAD8874226D16AD` |
| 2.2.0 | Signed Play AAB (play) | same path at that build | 73,329,666 B (69.93 MiB) | `F2D4674C2F11F901F8FB62EA88A8266AED333073EB79AD86A11574F7DE2D9064` |
| 2.1.0 | Signed release APK (libre) | same path at that build | 146,838,133 B (140.04 MiB) | `02D8E27BE048834E809C7F03C4B55EACD87E400DF5C1AF2ECA0171CEB1B82402` |
| 2.1.0 | Signed Play AAB (play) | same path at that build | 65,936,594 B (62.88 MiB) | `D68792AF27E2E611F343740C8832B2B0407CCA66ED9F08CF8933897E25E715E7` |
| 1.4.0 | Signed release APK (libre) | `app/build/outputs/apk/libre/release/app-libre-release.apk` | 146,364,629 B (139.58 MiB) | `8CAD4031D43D379B1B3FF058294B5FAA2FB7E52864EB870AF7820FBCB00A93FA` |
| 1.4.0 | Signed Play AAB (play) | `app/build/outputs/bundle/playRelease/app-play-release.aab` | 65,529,965 B (62.49 MiB) | `3AD05ECB562D77F17A687BE94A57B3F378851BD15D26C673E2CC777E41F05A6A` |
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

The GitHub release [`v2.10.0`](https://github.com/ahmadmhmdsy/sirrak/releases/tag/v2.10.0) attaches both artifacts plus `SHA256SUMS`; the emulator-verified artifact is
the libre APK (FD-16), and the play flavour differs only in its `BuildConfig.STORE` value. The screenshots in
`screenshots/` are the **2.10.0 set**, captured on 23 Dec 2026 from that signed build on the 1080×2400 emulator,
with `06` recaptured from the signed 2.10.1 build:
the two-line model chip with its ready status, the Lab's readiness pills (Ready / Needs a model), the
32-component licences sheet with the 2.10.1 version row, the English Language page and the microphone
permission rationale are the shipped UI. Provenance, acquisition notes and digests live in `screenshots/README.md`.

## Still needed before publishing

- Confirm the published `PRIVACY.md` / `SECURITY.md` links still open in both languages — they are
  already filled in `app/src/main/assets/config/app.json` and shown live in Settings → Privacy.
- Choose the source repository URL and fill every `TODO-` in `fdroid/metadata/app.sirrak.yml`.
- Google Play is not pursued this cycle: no account exists (owner decision, 2026-12-13). The `play` AAB,
  the listing copy and the eight screenshots stay prepared for a later decision; do not start closed
  testing.
- Walk `docs/27-sirrak-launch-checklist.md` in the workspace docs.
