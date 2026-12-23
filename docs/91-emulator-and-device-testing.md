# 91 — Emulator and device testing (current guide)

**Status:** current runbook for the 2.7.x tree. It replaces the dated 18 Nov 2026 host report in
[docs/07-test-environment-emulator.md](07-test-environment-emulator.md), which is kept as a historical record
of one Windows machine and its disk cleanup. Do not copy commands from docs/07 onto another machine.

**What this page is:** how to set up an Android emulator or phone that can run Sirrak, how to run the
screenshot regression gate, and how to run the instrumentation tests under `app/src/androidTest` including
which model files each suite expects. **What it is not:** a performance benchmark on a phone and not a
TalkBack or hardware accessibility check. No model performance number, TalkBack pass or physical-phone
claim should cite an emulator run as proof (see §6).

Every command is PowerShell 7 (`pwsh`) and works on Windows, Linux and macOS; substitute `./gradlew` for
`.\gradlew` on Linux/macOS. An emulator needs hardware acceleration (WHPX/Hyper-V on Windows, KVM on Linux,
Hypervisor.framework on macOS); GitHub-hosted runners do not provide it, which is why these steps run
locally.

## 1. Check the machine first

```powershell
pwsh -File scripts/doctor.ps1          # human report; exit 0 = every required item present
pwsh -File scripts/doctor.ps1 -Json    # the same report as JSON
```

`doctor.ps1` checks PowerShell 7, JDK 21, the Android SDK location and the packages
`platforms;android-36`, `build-tools;36.0.0`, `platform-tools`, `ndk;27.2.12479018`, `cmake;3.22.1`.
It also reports, without failing, whether an emulator, an API 36 x86_64 system image, an AVD, a connected
device and `keystore.properties` are present, and names the exact `sdkmanager` package and document for
anything missing. Set `JAVA_HOME` to JDK 21 and `ANDROID_HOME` (or `ANDROID_SDK_ROOT`, or `sdk.dir` in
`local.properties`) to your SDK before running it.

## 2. Install the emulator packages

The build packages are in [CONTRIBUTING.md](../CONTRIBUTING.md). For an emulator, add the emulator and an
API 36 x86_64 system image:

```powershell
sdkmanager "platform-tools" "platforms;android-36" "build-tools;36.0.0" `
  "ndk;27.2.12479018" "cmake;3.22.1" `
  "emulator" "system-images;android-36;default;x86_64"
```

Use `default;x86_64` or `aosp_atd;x86_64` (the lighter automated-test image); list what your SDK offers with
`sdkmanager --list` and pick the API 36 x86_64 image you want. Create an AVD with the command-line tools:

```powershell
avdmanager create avd --name sirrak36 --package "system-images;android-36;default;x86_64" --device "pixel_6"
emulator -list-avds        # should list sirrak36
```

If `avdmanager` is not on your SDK (some installs only have `emulator` and `platform-tools`), create the AVD
in Android Studio's Device Manager or copy an existing AVD's `config.ini` and edit it. The screenshot
baselines were captured at **1080x2400, 420 dpi**; set these in
`~/.android/avd/sirrak36.avd/config.ini` (Windows: `%USERPROFILE%\.android\avd\sirrak36.avd\config.ini`):

```ini
hw.lcd.width = 1080
hw.lcd.height = 2400
hw.lcd.density = 420
hw.ramSize = 4096
hw.keyboard = yes
disk.dataPartition.size = 8G
```

## 3. Boot, build and install

```powershell
# terminal 1: keep the emulator in the foreground (add -no-window for headless CI/automation)
emulator -avd sirrak36 -no-snapshot -no-boot-anim

# terminal 2: wait for the device, then build and install the emulator APK
adb wait-for-device
adb shell getprop sys.boot_completed     # wait until this prints 1
.\gradlew :app:assembleLibreDebug
adb install -r app/build/outputs/apk/libre/debug/app-libre-debug.apk
```

The debug APK is **x86_64-only by default** (the emulator ABI). For a physical phone, build the same debug
variant with the arm64 flag so the chat engine is included:

```powershell
.\gradlew :app:assembleLibreDebug -PsirrakArm64Debug=true
```

With more than one device/emulator attached, pass `-s <serial>` to `adb` (for example the
`emulator-5554` serial shown by `adb devices`). The app can be driven by hand on the emulator; there is no
bundled chat model, so open Library → Models and download a catalogue model or import a GGUF file first.

## 4. Screenshot regression gate

```powershell
pwsh -File scripts/ui-regression.ps1 -Serial emulator-5554
pwsh -File scripts/ui-regression.ps1 -Serial emulator-5554 -FontScale 1.3
pwsh -File scripts/ui-regression.ps1 -Serial emulator-5554 -FontScale 2.0
```

The gate launches the app from a clean state on a **1080x2400 / 420 dpi** emulator and captures the five
screens whose baselines are committed in `scripts/ui-baseline/`: `home`, `library-models`,
`library-media`, `lab-tasks` and `settings-top`, at the default scale and at font scales 1.3 and 2.0
(`ui-baseline/font-130/` and `ui-baseline/font-200/`). It computes a 64-bit perceptual dHash on each cropped
capture and fails if a distance exceeds the tolerance (8). Current captures go to `ui-current/` (git-ignored)
so a failing run can be compared with the baseline. `-UpdateBaseline` rewrites the baseline set for the
selected scale and must be committed together with an intended UI change and a fresh capture from the
signed release build (see `scripts/README.md` for the provenance rule).

Without an emulator, `pwsh -File scripts/ui-regression.ps1 -SelfCheck` re-decodes the committed baseline PNGs
with the same pure-.NET hash implementation and checks the hashes recorded in each `baseline.json` (and
reports the distances). It proves the hash code and baseline files are consistent; it **cannot** prove the
live UI still matches, because no screen is captured. The CI matrix runs `-SelfCheck` on Ubuntu and macOS.

`scripts/release-check.ps1` runs this gate when a device is online. Passing `-SkipEmulator` leaves the UI
gate unexecuted: the release gate reports the run as incomplete (exit 2), never as a pass. A release
candidate therefore needs a booted emulator (or an attached device at the baseline geometry) for the
screenshot gate.

## 5. Instrumentation tests

```powershell
# all connected tests of the libre debug variant against the running emulator/phone
.\gradlew :app:connectedLibreDebugAndroidTest

# one class
.\gradlew :app:connectedLibreDebugAndroidTest `
  -Pandroid.testInstrumentationRunnerArguments.class=app.sirrak.HourglassDeviceTest
```

Device tests run through `AndroidJUnitRunner` (`app/src/androidTest`). Many of them copy a model file from
`/sdcard/Download/` into the app's own external files directory on first use, so a Gradle uninstall does not
force a re-push; when a required file is absent the test is **skipped** with a message naming the file, not
failed and not passed. Skips are not evidence: read the test report and confirm the classes you needed
actually ran.

Push the files a suite needs once with `adb push <file> /sdcard/Download/`:

| Test class | Staged under `/sdcard/Download/` (or as noted) |
| --- | --- |
| `HourglassDeviceTest` | `arabic-char-chat-28m-q8_0-guard.gguf` |
| `ModelManagerDeviceTest` | `qwen2.5-0.5b-instruct-q4_k_m.gguf` |
| `EngineIsolationDeviceTest` | `qwen2.5-0.5b-instruct-q4_k_m.gguf` |
| `VisionDeviceTest` | `SmolVLM-500M-Instruct-Q8_0.gguf`, `mmproj-SmolVLM-500M-Instruct-Q8_0.gguf`; the text-model check uses `qwen2.5-0.5b-instruct-q4_k_m.gguf` |
| `DictationDeviceTest` | `small-encoder.int8.onnx`, `small-decoder.int8.onnx`, `small-tokens.txt`; optional fixtures in `sirrak-whisper-en/` and `sirrak-h3/replay/h3-01..20.wav` + `sirrak-h3/refs.tsv` |
| `RagDeviceEvaluationTest` | `qwen2.5-1.5b-instruct-q4_k_m.gguf` under `/sdcard/Download/`; `embeddinggemma-2-text-270m.litertlm` under `/sdcard/Android/data/app.sirrak/files/models/` |
| `NanoOcrDeviceTest`, `OcrNanoInstallDeviceTest` | `det.onnx`, `rec.onnx`, `vocab.json` in the OCR Nano model directory (default: the app's external files `ocr-nano/`; `NanoOcrDeviceTest` accepts the `ocrModelDir` instrumentation argument) |
| `OnnxDeviceTest`, `LabAudioDeviceTest` | checks of on-device ONNX/speech paths; read the class header for the fixture it stages and whether it skips without one |
| `TessOcrDeviceTest`, `PdfBoxExtractorDeviceTest` | bundled OCR data / generated fixtures; no external model |
| `HistoryBackDeviceTest`, `LibraryDialogDismissalDeviceTest`, `UnsavedChatDeviceTest`, `PrivacyDeviceTest`, `UpdateNotificationDeviceTest`, `VoiceSettingsRecoveryDeviceTest`, `LabResultDirectionDeviceTest`, `LabOcrScreenDeviceTest`, `LabAudioAvailabilityDeviceTest` | no external model staged; these exercise UI and behaviour |

The model files are not in the repository (licence and size); obtain each from its upstream repository named
in `app/src/main/assets/catalog/models_catalogue.json` or the relevant doc (for example docs/37 for the
hourglass model, docs/84 for Nano OCR). `EngineIsolationDeviceTest` exercises the isolated-engine
protocol of [docs/90](90-isolated-engine-protocol.md) and its skip messages name the expected model.

## 6. Honest limits

- **Emulator results are emulator results.** An API 36 x86_64 emulator validates UI behaviour, file wiring
  and that tests run, but its RAM, CPU and GPU are not a phone's. Do not quote emulator tokens/second, load
  times or thermal behaviour as phone performance. The arm64-v8a build for a phone is produced with
  `-PsirrakArm64Debug=true` and needs a physical device to run.
- **No TalkBack or hardware claim.** These checks do not drive TalkBack, a real screen reader, vibration,
  a camera, a microphone or a physical keyboard. Accessibility evidence is the token/contrast gates, the
  48 dp target tests and a manual TalkBack pass on a device — an emulator run is not a substitute.
- **Skips are silent passes if you do not read them.** `assumeTrue` turns a missing model into a skipped
  test; check the HTML/XML report and treat "skipped because model absent" as not run.
- **Screenshot baselines are geometry- and state-specific.** They were captured on `sirrak36` at
  1080x2400 / 420 dpi in Arabic from a fresh install with no chat model installed. A different density,
  font scale, theme or leftover state makes the gate fail for a reason unrelated to the code under test;
  use the documented geometry and state.
- **No device farm.** Hosted CI has no emulator acceleration; device and screenshot gates run locally (or on
  a self-hosted runner with KVM). The CI matrix only runs the emulator-free parts (`-SelfCheck` and the
  script parse checks).

## 7. Related

- [CONTRIBUTING.md](../CONTRIBUTING.md) — toolchain setup and build/test commands
- [scripts/README.md](../scripts/README.md) — `ui-regression.ps1`, `release-check.ps1`, `doctor.ps1`
- [docs/07-test-environment-emulator.md](07-test-environment-emulator.md) — historical 18 Nov 2026 host report
- [docs/90-isolated-engine-protocol.md](90-isolated-engine-protocol.md) — isolated engine contract
- [docs/92-adding-a-model.md](92-adding-a-model.md) — adding a catalogue model
- [docs/93-example-plugin.md](93-example-plugin.md) — complete plugin example
