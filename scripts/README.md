# Scripts

Quality and packaging tools. Most are cross-platform PowerShell 7 (`pwsh`) and run on Windows, Linux and
macOS; the handful that need a booted emulator, a local signing key or a headless browser still run
locally (CI runs the offline, emulator-free parts). Data (limits, paths, hashes, layout) lives in
`store/store-spec.json` or `store/graphics/brand.json`, not in the scripts, so changing a rule is a data edit.

Run `pwsh -File scripts/doctor.ps1` first on a new machine: it names any missing JDK/SDK package and the
document to read.

| Script | Needs | What it proves |
| --- | --- | --- |
| `ui-regression.ps1` | booted emulator (or none for `-SelfCheck`) | 5 shell screens match the committed dHash baseline; `-SelfCheck` re-hashes the committed baselines with the same pure-.NET code |
| `validate-store.ps1` | files only | listing copy obeys Play limits; screenshots, graphics and launch docs are complete and current |
| `doctor.ps1` | files only | this machine has the required JDK, Android SDK and packages (names what is missing and the exact install command) |
| `release-check.ps1` | JDK/SDK (+ emulator for the UI gate; keystore for signatures) | the whole pre-release gate: Gradle build/lint/tests, signed artifacts + certificate, store assets, screenshots; `-SkipEmulator` reports INCOMPLETE (exit 2), not pass |
| `store-graphics.ps1` | Chrome or Edge | regenerates the 512×512 icon and 1024×500 feature graphic from `store/graphics/brand.json` |
| `refresh-site-screenshots.ps1` | Windows + .NET GDI+ | regenerates the committed 720x1280 site captures in `website/assets/screenshots/` from the 1080x2400 originals in `store/screenshots/` |
| `build-site.ps1` | files only | regenerates the committed bilingual site (`website/dist/`) from `website/site.json`, `website/content/`, `store/graphics/brand.json` and the committed site captures; the screenshot step is a byte copy, so CI runs it on Linux |
| `validate-site.ps1` | files only | 225 structural checks over the generated site: pages, copy parity, SEO (canonical/hreflang/JSON-LD/sitemap/robots/llms.txt), a11y, brand and committed-output drift |
| `check-copy.ps1` | files only | Android UI copy: no unused resources, no absolute network/privacy claim, AR/EN name parity |
| `claims.ps1 -Check` | files only | the declared endpoint set in the public claims agrees with `app.json` |
| `validate-repo.ps1` | authenticated `gh` + network (admin scope for branch protection/Pages) | the published GitHub facts: description/topics/homepage/license, Pages, secret scanning, branch protection, release assets and digests, live URLs |

## `ui-regression.ps1` — screenshot regression smoke test

Captures a fixed set of screens from a clean launch, crops the status bar and the navigation bar,
computes a 64-bit perceptual dHash (8x8 difference hash) for each screen and compares it with the
baseline in `ui-baseline/`. Anti-aliasing, the system clock and battery icon are either cropped out or
absorbed by the hash; a real layout, colour or content change moves the hash further than the default
tolerance (Hamming distance 8) and fails the run with a non-zero exit code.

```powershell
pwsh -File scripts/ui-regression.ps1                  # compare against the baseline
pwsh -File scripts/ui-regression.ps1 -UpdateBaseline  # accept the current screens as baseline
pwsh -File scripts/ui-regression.ps1 -Serial emulator-5556
```

Screens covered (current set): `home` (no-model conversation, the persona chip row, the labelled action
and the engine chip),
`library-models` (Library tab, models segment: the no-model chip is the shopping trip itself and opens
this page rather than a sheet), `library-media` (Library tab, media segment: C10 format note on the empty
shelf), `lab-tasks` (Lab tab, the two implemented task cards) and `settings-top` (Settings root, first
doors). Current captures are written to `ui-current/` (git-ignored) so a failing run can be reviewed next
to `ui-baseline/`.

**State the run needs:** the installed app must already be past onboarding. On a fresh install the
first launch shows onboarding, so the five captures are onboarding screens and all five compare as
mismatches; the run advances onboarding, so a second run on the same install passes. A Gradle
`connected*` test uninstalls the app when it ends, so expect this after any device-test run: launch
the app once, finish onboarding, then run the capture again (2026-12-23: 5/5 FAIL on a fresh
install, then 5/5 PASS at distances 3/3/0/2/2).

Navigation taps by accessibility text (`Tap-Text`): the Library, Lab and Settings tab labels and the
Library media segment. A screen fraction is only the fallback, because the bar and the segmented control
move at large font scales (`A11Y-P1-03`); the fraction fallbacks remain 0.625 / 0.375 / 0.125 at
`y = 0.91` and 0.17 / 0.133 for the media segment, with the four tab centres at 0.125 / 0.375 / 0.625 /
0.875 of the width in RTL order (Chat, Library, Lab, Settings). No chip tap and no Back are used, so a
root-tab Back can never leave the app mid-run.

Font scales: `-FontScale 1.3` and `-FontScale 2.0` capture the same five screens at a system font scale,
write to their own checked-in baseline (`ui-baseline/font-130/`, `font-200/`) and their own throwaway
capture directory, and restore the device's previous `font_scale` when they finish. The design-scale
baseline is never overwritten by a scale run. These baselines are regression evidence, not a fix: at
200 % the bottom-navigation label «الإعدادات» ellipsizes, and that artifact is expected in the committed
image.

Baseline provenance: refreshed on `emulator-5558` (`sirrak36`, API 36, 1080x2400 at 420 dpi through the
runtime display override) on 23 Dec 2026 from the signed 2.10.0 release build (versionCode 44), from a clean
install with onboarding skipped, no chat model installed and the app in Arabic (a fresh install, so the Lab's
recent-work list is empty and the baseline holds no test run). All three baselines (1.0, 1.3, 2.0) were
captured from that state and the 1.0-scale verification run matched at distance 0. Before that refresh the
2026-12-23 compatibility run against the 2.7.0 baseline showed 5/5 FAIL on a fresh install and then 5/5 PASS
at distances 3/3/0/2/2. The 2.10.0 refresh replaced the 2.7.0 set (captured 14 Dec 2026 from the signed
2.7.0 build) because the version row on `settings-top`, the Lab list (readiness pills) and the Settings root
(Diagnostics row) changed. The 2.7.0 refresh had replaced the 2.5.0 set for its UI changes; the 2.5.0 refresh
replaced the 2.4.0 set for the version row and the two text-task Lab cards; the 2.4.0 refresh replaced the
2.3.0 set for the version row and the Settings Updates row; the 2.3.0 refresh replaced the 2.2.9 set for the
version row and the Library's sixth catalogue card. Refresh a baseline only together with an intended UI
change, and commit the new PNGs in the same change as the code; the version row on `settings-top` changes
when `versionName` changes, so refresh once more at the release bump.

## `validate-store.ps1` — Play/F-Droid listing validator

Data-driven launch gate for `store/`. It reads `store/store-spec.json` and checks:

- name ≤ 30, short description ≤ 80, full description ≤ 4000, What's new ≤ 500 characters, per locale;
- no leading/trailing whitespace, tabs or empty fields;
- the listing name equals the shipped `app_name` (Arabic) / the frozen Latin name (English);
- What's new mentions the current `versionName` read from `app/build.gradle.kts`;
- 2–8 phone screenshots, PNG, 320–3840 px sides, portrait;
- icon 512×512 and feature graphic 1024×500 with SHA-256 matching `store/graphics/manifest.json`
  (a stale manifest fails, so the PNGs cannot silently drift from `brand.json`);
- every launch document exists (`NOTICE`, `PRIVACY.md`, `SECURITY.md`, SBOM, F-Droid metadata, data
  safety answers, graphics README).

```powershell
pwsh -File scripts/validate-store.ps1          # human summary, exit 1 on failure
pwsh -File scripts/validate-store.ps1 -Json    # machine-readable result
```

## `release-check.ps1` — one-command pre-release gate

Runs the local half of `docs/27-sirrak-launch-checklist.md` in order and writes
`build/release-check.json`:

1. Gradle: `assembleLibreRelease`, `bundlePlayRelease`, `lintLibreDebug`, the full JVM suite;
2. JVM test results summed per module from `build/test-results/` (flavoured `app` uses
   `testLibreDebugUnitTest`, plain modules use `testDebugUnitTest`) against the minimum in the spec;
3. lint XML: 0 errors, warnings reported;
4. artifacts: size/SHA-256 compared with the digests recorded in the spec (drift fails the gate),
   `apksigner verify --print-certs` + certificate fingerprint for the APK, `jarsigner -verify` for the AAB;
5. `validate-store.ps1`;
6. `build-site.ps1` + `validate-site.ps1` (the generated site must be complete and match the data);
7. `ui-regression.ps1` when the serial is online (skip with `-SkipEmulator`);
8. summary and exit code: 0 every gate passed, 1 a gate failed, 2 INCOMPLETE because a gate was skipped.
   `-SkipBuild` re-verifies existing artifacts without rebuilding; that run is not release evidence.

```powershell
pwsh -File scripts/release-check.ps1
pwsh -File scripts/release-check.ps1 -SkipBuild -SkipEmulator
```

## `store-graphics.ps1` — store graphics renderer

Generates the Play icon and feature graphic from data: palette roles and copy keys come from the
shipped theme pack and strings, the mark paths are imported from `ic_launcher_foreground.xml`, the
TTFs are embedded from `core/design`, and headless Chrome shapes the Arabic with HarfBuzz before
screenshotting exact 512×512 / 1024×500 PNGs. `store/graphics/manifest.json` records the renderer
version, brand source hash and each output's size + SHA-256; `StoreGraphicsBrandTest` fails when any
of those drift. Details and limits: `store/graphics/README.md`.

```powershell
pwsh -File scripts/store-graphics.ps1
```

## `build-site.ps1` and `validate-site.ps1` — the bilingual public site

The site is generated, never hand-written: `website/site.json` holds URLs, release facts and palette
roles; `website/content/en.json` and `ar.json` hold the copy; `website/content/policies.json` holds
the privacy/security pages that `PRIVACY.md` and `SECURITY.md` also render from; `store/graphics/brand.json`
supplies the mark. The build writes the committed `website/dist/` (six pages plus the bilingual 404,
sitemap, robots, llms.txt, manifest, icons and OG image) with LF endings, so CI can prove the committed
output matches the sources via `git diff --exit-code -- website/dist`.

```powershell
pwsh -File scripts/build-site.ps1
pwsh -File scripts/validate-site.ps1
```

The eight 720x1280 captures are committed source assets in `website/assets/screenshots/`, refreshed from
the 1080x2400 store originals with `scripts/refresh-site-screenshots.ps1` (Windows-only because it uses
GDI+). The build itself only copies those bytes, so the same inputs produce the same committed output on
the Windows dev machine and on the Linux CI runner, and CI needs no graphics stack.

Live address: <https://ahmadmhmdsy.github.io/sirrak/>. The `WebsiteContentTest` JVM suite independently
checks the same contract app-side (data sources, EN/AR parity, brand tokens, URLs, no local paths), so a
drift fails both the Gradle suite and the PowerShell gate. Raster assets are rendered once by
`site-assets.ps1` from the brand data and committed.

## `validate-repo.ps1` — published repository and release validator

`validate-site.ps1` is offline and structural; `validate-repo.ps1` checks the account-side facts that
only exist on GitHub and on the web. Expected values are data too (`store/repo-spec.json`), so a rename
or a new required CI job is a spec edit: risk visibility, default branch, license, homepage, description
keywords and topics; Pages build type + HTTPS; secret scanning, push protection and Dependabot alerts;
branch protection (strict required checks = the four CI jobs, linear history, no force pushes/deletions);
the published release's required assets with GitHub-computed SHA-256 digests matching `store/store-spec.json`;
and every live URL returning 200. Read-only; needs an authenticated `gh` CLI.

```powershell
pwsh -File scripts/validate-repo.ps1              # includes the live Pages URLs
pwsh -File scripts/validate-repo.ps1 -SkipLive    # repository + release only
```

## `check-copy.ps1` — Android copy lint

Three checks over the Android UI copy (`src/main/res/values*/**/*.xml`), all offline and
dependency-free:

1. **Unused resources** — every `<string>`, `<plurals>` and `<string-array>` must be referenced
   from Kotlin/Java (`R.string.*`), from an XML layout/manifest (`@string/...`), or from a JSON data
   contract that names a resource (the catalogue's `descriptionKey`).
2. **Absolute network/privacy claims** — the banned phrases (`zero-network`, `no network`,
   `without a byte leaving`, `never phones home`, `only network request`, «الطلب الشبكي الوحيد»,
   «دون إرسال») fail unless the same resource carries the honest three-endpoint wording or the
   factual "No network calls are recorded" empty state. The allowlist and the reason for each entry
   live at the top of the script.
3. **AR/EN name parity** — every module with a `values-en/` directory must declare exactly the same
   resource names in `values/` (Arabic default) and `values-en/`.

Scope is Android UI copy only: the store listing, public documents and the website are covered by
`validate-store.ps1`, `validate-site.ps1` and the C7 docs pass. Deliberately not wired into Gradle
(C5-O1), like the other pre-release commands here.

```powershell
pwsh -File scripts/check-copy.ps1          # human summary, exit 1 on failure
pwsh -File scripts/check-copy.ps1 -Json    # machine-readable result
```

## `doctor.ps1` — setup check

```powershell
pwsh -File scripts/doctor.ps1          # human report, exit 0 when every required item is present, 1 otherwise
pwsh -File scripts/doctor.ps1 -Json    # the same report as one JSON object
```

Checks PowerShell 7, JDK 21, the Android SDK location and the required packages (`platforms;android-36`,
`build-tools;36.0.0`, `platform-tools`, `ndk;27.2.12479018`, `cmake;3.22.1`), and reports without failing
whether an emulator, an API 36 x86_64 system image, an AVD, a connected device and `keystore.properties`
are present. Every missing item names the cause, the exact `sdkmanager` package when one exists, and the
document to read. It never downloads anything, never edits files and never starts an emulator.

## CI and local gates

`.github/workflows/ci.yml` has two groups of jobs:

- **Required** (branch protection, pinned in `store/repo-spec.json` and verified by `validate-repo.ps1`):
  JVM unit tests (libre debug), Arabic eval, Android lint (libre debug), public site (build, validate,
  committed output). These four are the only required contexts; do not add a non-required job to that list.
- **Non-required / advisory** (run on every push and PR and turn red on failure, but do not gate a merge):
  copy lint (`check-copy.ps1`), claim set (`claims.ps1 -Check`), store assets (`validate-store.ps1`),
  repository metadata (`validate-repo.ps1`, `continue-on-error` because branch-protection/Pages checks need
  an admin-scoped token — set the `REPO_AUDIT_TOKEN` secret for a full run), a libre debug APK build with
  NDK/CMake (x86_64 only, so a broken JNI change turns red), and a `ubuntu-latest`/`macos-latest` matrix
  that runs the portability checks, rebuilds/validates the site, runs `ui-regression.ps1 -SelfCheck` and
  parse-checks `release-check.ps1`, `ui-regression.ps1` and `doctor.ps1`.

**Not a CI job: `context/scripts/validate-context.ps1`.** The context pack (context/, AGENTS.md, SOUL.md,
CLAUDE.md, ...) is untracked and not published, so the validator would fail on a clean checkout; it joins CI
only when that pack is published.

**Still local (or a self-hosted KVM runner):** the full `release-check.ps1` run, a real `ui-regression.ps1`
screenshot capture, and the instrumentation tests. GitHub-hosted runners have no hardware acceleration for
an Android emulator, no signing key and no release artifacts pinned in `store/store-spec.json`; this project
also rules out paid device farms. The emulator/device procedure, model staging table and limits are in
[docs/91-emulator-and-device-testing.md](../docs/91-emulator-and-device-testing.md).