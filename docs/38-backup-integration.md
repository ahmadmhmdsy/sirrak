# 38 — Backup integration: release signing material and the Nawa research archive

**Status (2026-11-26):** operational record, complete. Two archives in `resources/` from the
2026-11-26 porting handoff were inspected; the release signing material and the Nawa "Step Zero"
research/evidence were extracted and integrated, and a signed minified release build was verified on the
emulator. This document says what was taken, what was deliberately left, and how both archives were
deleted — after an encrypted offline copy of the signing material was made and verified (§6).

Related: [39 — Nawa research digest](39-nawa-step-zero-research-archive.md) and the raw evidence under
[docs/research/nawa-step-zero/](research/nawa-step-zero/README.md).

---

## 1. The two archives

| archive | size | entries | contents |
|---|---|---|---|
| `resources/sirrak-app-full-2026-11-26.zip` | 375,024,565 B (357.6 MiB) | 12,009 | `sirrak/` repository snapshot (HEAD `387419f`, `versionCode 13`, `versionName "1.0.0-rc2"`), its `.git` (96.4 MB), `third_party/` (177 MB, llama.cpp trees), backup build evidence (57 MB) — **including the signing material** |
| `resources/sirrak-complete-2026-11-26.zip` | 5,961,218,932 B (5.55 GiB) | 16,388 | the same `sirrak/` snapshot, plus six Nawa projects: `nawa-assist` 133.8 MB, `nawa-baseline` 283.9 MB (PocketPal 1.24.0 APK 281.5 MB), `nawa-litert` 70.3 MB, `nawa-models` 2,796.8 MB, `nawa-spike` 352 MB (incl. a 143 MB `cmdline-tools.zip`), `nawa-voice` 3,036.8 MB (incl. 2,753 MB of voice models), and a root `PORTING-NOTES.md` |

Both are the archive described by `PORTING-NOTES.md` (the porting owner's note, preserved verbatim in
[research/nawa-step-zero/PORTING-NOTES.md](research/nawa-step-zero/PORTING-NOTES.md)). The `sirrak/`
snapshot inside them is the **1.0.0-rc2 tree at commit `387419f`** — an ancestor of this working tree
(HEAD `5ff987d` before this work, plus the uncommitted 1.1.1 UX fixes). Comparing the snapshot against
the current tree found **no source file missing from the current repository**: the only backup-only files
were gitignored build evidence/logs and an rc2-era `build/rc1-notes.md`. The snapshot's git history is
already present in this repository, so nothing historical is lost by deleting the archives.

---

## 2. What was extracted and added

### 2.1 Release signing material (from the `sirrak/` snapshot)

| item | where it went | detail |
|---|---|---|
| `keystore.properties` (201 B) | repository root | `storeFile=keystore/sirrak-release.jks`, `keyAlias=sirrak`, store/key passwords in the file. Gitignored by `.gitignore:16` |
| `keystore/sirrak-release.jks` (4,360 B) | repository root | SHA-256 file hash `ECEBB0030D39CCDEF574F70C7212F1118EA49EE5340D785F2FCA25821B82B4D9`. Gitignored by `.gitignore:17` |

The keystore was inspected with `keytool`:

- alias `sirrak`, entry type `PrivateKeyEntry`, key algorithm **4096-bit RSA**, signature
  algorithm **SHA384withRSA**;
- owner and issuer: `CN=Sirrak, OU=Release, O=Sirrak, L=Baghdad, C=IQ`;
- created **Sun Nov 22 16:20:04 AST 2026**, valid until **Thu Apr 09 16:20:04 AST 2054**;
- certificate fingerprints: SHA-1 `2B:72:D8:9D:82:46:95:CD:A3:FC:B2:97:AF:26:74:5F:D4:93:B5:C2`,
  SHA-256 `45:37:EC:EB:99:52:AC:90:20:EF:FC:EB:8B:50:CB:10:AE:B7:95:77:27:92:D6:32:CF:C3:D0:B9:F7:10:68:06`.

That SHA-256 is the same certificate fingerprint recorded in the rc2 build notes and in
`PORTING-NOTES.md` step 9, so this is the key those notes describe — the release identity is preserved,
not replaced. The same certificate now signs the verified release build (§4.1).

Not copied: the backup's `local.properties`. The working tree keeps its own `local.properties` with
`sdk.dir=C:\Android\Sdk` (gitignored), which is correct for this machine. The backup copy had no other
useful content.

### 2.2 Nawa research and evidence → `docs/research/nawa-step-zero/`

50 files, 4,037,695 B, copied **verbatim** (no editing of historical artifacts):

- `h1-native-pipeline/` — H1 llama.cpp JNI spike README, two result CSVs, three run logs, Arabic prompt files;
- `h2-litert-lm/` — H2 LiteRT-LM spike README, six H2/H3 run CSVs, the per-query EmbeddingGemma RAG dump;
- `h3-voice-roundtrip/` — H3b README, four WER result files, per-sentence CSV, rating sheet/template, `refs.tsv`, the 20 replay WAVs (`replay/`);
- `h3c-assist-loop/` — H3c assistant-loop README and three stage-timing/RSS dumps;
- `PORTING-NOTES.md` verbatim;
- a new `README.md` that states provenance and the historical-machine caveat (paths in the files point at
  the source machine).

The digest — what each spike measured, what it decided in the product, and what was deliberately dropped —
is [docs/39](39-nawa-step-zero-research-archive.md).

---

## 3. What was deliberately not copied

- the ~5.5 GB of model binaries (`nawa-models/` 2,796.8 MB, `nawa-voice/models/` 2,753 MB): inputs, not
  deliverables; the product downloads models through its own manager and the curated rows/hashes live in the
  app assets and docs/29;
- PocketPal 1.24.0 APK (281.5 MB) and its UI dumps: third-party material, and docs/39 keeps the measured
  baseline numbers;
- the spike Gradle projects and their sources/APKs/build outputs, the `third_party/llama.cpp` trees, the
  LiteRT-LM / sherpa-onnx / piper-phonemize AARs, and `nawa-spike/_tools/cmdline-tools.zip` (143 MB):
  disposable build machinery, documented by each spike README;
- `sirrak/.git` (96.4 MB) and the backup's build evidence/`third_party` trees: historical copies, and the
  current repository already holds the full history;
- the backup's `local.properties` (§2.1).

---

## 4. Verification that the signing material actually works

### 4.1 Signed minified release build

Command (JDK 21, Gradle cache warm, offline):

`
gradlew.bat :app:assembleLibreRelease --console=plain --offline
`

Result: **BUILD SUCCESSFUL in 9m 38s**, 533 actionable tasks (304 executed). Produced:

| artifact | value |
|---|---|
| APK | `app/build/outputs/apk/libre/release/app-libre-release.apk` |
| APK size | **146,214,081 B (139.44 MiB)** |
| APK SHA-256 | `140AC2F28DDE3D2B8612E8CADEC0FAE997B145073AF38295BEC8903A67187B32` |
| version | `versionCode 14` / `versionName "1.1.0"` (from `output-metadata.json`) |
| R8 mapping | `app/build/outputs/mapping/libreRelease/mapping.txt`, 54,383,712 B |
| R8 note | `WARNING: R8: An error occurred when parsing kotlin metadata ...` (a known tool-version warning; the build succeeded and the app runs) |

`apksigner` (build-tools 36.0.0) `verify --print-certs` reports a single signer:

`
Signer #1 certificate DN: CN=Sirrak, OU=Release, O=Sirrak, L=Baghdad, C=IQ
Signer #1 certificate SHA-256 digest: 4537eceb9952ac9020effceb8b50cb10aeb795772792d632cfc3d0b9f7106806
`

which is exactly the keystore certificate in §2.1. **The restored key signs release builds.**

### 4.2 Install and smoke test of the signed release (emulator-5556, fresh user)

The debug app and its test APK were uninstalled (different signature), the release APK installed
(`versionName 1.1.0` / `versionCode 14`), and the first-run journey walked:

1. onboarding: 3 pages (privacy → interface language → model). Chose «لاحقًا — سأحتاج نموذجًا أولًا» so no
   model download was needed; chat empty state appeared.
2. **Import of the 28M hourglass model**: Library → استيراد ملف GGUF → system picker → Downloads →
   `arabic-char-chat-28m-q8_0-guard.gguf`. This is the only route in a release build (it is not
   debuggable, so `run-as`/`adb push` into app storage is unavailable — useful to know for future
   release verification). Import succeeded: «جاهز على الجهاز», 36 MB.
3. logcat after import:
   `I SirrakEngine: hourglass loaded: guard=true defaults=Sampling(maxNew=200, temperature=0.8, topP=0.9, noRepeat=12, cfg=0.5, ...)`
   — **the guard metadata is parsed and the hourglass runtime is kept by R8**; this closes the
   open item in [docs/37 §5.4 and §8](37-arabic-char-chat-28m.md).
4. generation: typed a Latin greeting («hello»; Arabic cannot be injected with `adb shell input text`),
   sent; the model streamed a 200-character Arabic reply; copy / regenerate / share / report actions
   appeared. Engine stats: `prompt=11 chars, prefill=1077 ms, gen=200 chars in 44243 ms (221.2 ms/char)`.
5. stop: a second message was stopped mid-stream; UI showed «أوقفت الإجابة. أعد المحاولة إن شئت.» with
   «إعادة المحاولة», and the app stayed responsive.
6. no `FATAL EXCEPTION`, no ANR, no crash for the whole session.

**Honest note on the release speed figure.** Three identical 200-char generations on this emulator took
44.2 s, 52.3 s and 82.7 s in the same session, and earlier instrumentation (docs/37 §3.1) measured
83–86 ms/char on a quieter emulator. The host was finishing a 9m38s build with two emulators attached, so
the number is not comparable: treat **221 ms/char as shape-only**, and use [docs/37 §4](37-arabic-char-chat-28m.md)
for the speed table with its provenance. The conclusions that matter are structural: the signed R8 build
loads the model, parses the guard, generates, streams and stops.

After the smoke test emulator-5556 keeps the **signed release** installed with the model imported. Restore a
debug build (uninstall first, or install the arm64 debug for a phone) when instrumentation tests are needed.
The UI dumps and screenshots of this run are in `build/backup/release-ui/` (`*.xml`, `*.png`; gitignored,
ephemeral evidence) with the driver scripts in `build/backup/*.ps1`.

---

## 5. Is the working tree still correct?

- no project source file was taken from the archives (none was needed);
- `keystore.properties` and `keystore/sirrak-release.jks` sit in their expected paths, both gitignored —
  `git check-ignore` confirms `.gitignore` rules `keystore.properties` (line 16) and `keystore/`
  (line 17); release builds now sign automatically on this machine;
- `local.properties` untouched (`sdk.dir` unchanged);
- the archives' `sirrak/` snapshot was not merged: the working tree is newer.

## 6. Deletion — performed 2026-11-26

**Verdict: both archives were redundant and were deleted on the founder's explicit instruction.** Everything
needed was already extracted (signing material §2.1, research/evidence §2.2 with the digest in docs/39), and
the `sirrak/` snapshot inside them is an older commit already present in this repository's history.

### 6.1 Encrypted offline copy of the signing material (made and verified first)

| item | value |
|---|---|
| container | `E:\sirrak-offline-backup\sirrak-release-keystore-2026-11-26.enc` |
| size / hash | 4,712 B / SHA-256 `360556480D6EB309C43F456BA4782B7875851D36E665C591E72D6C9D067CE8BC` |
| contents | a zip of `keystore.properties` (201 B) + `keystore/sirrak-release.jks` (4,360 B) |
| format | magic `SIRRAKKS` + salt[16] + iv[16] + AES-256-CBC/PKCS7 ciphertext; PBKDF2-HMAC-SHA256, 210,000 iterations, 32-byte key |
| restore steps | `E:\sirrak-offline-backup\HOW-TO-RESTORE.txt` (plaintext, contains no passphrase) |
| verification | the container was decrypted in place and both SHA-256 hashes matched the originals (keystore.properties `78B55700…3367E`, jks `ECEBB003…B4D9`) — the backup is readable, not just written |
| passphrase | generated randomly (six groups of four characters) and shown to the founder in the session; it is **not** written in this repository or in the backup folder. Store it in a password manager — without it the container cannot be opened. |

The `.enc` file is on the local E: disk, outside the repository: it is only truly "offline" once it is copied
to a USB drive or attached to the founder's password manager. The working-tree keystore stays the primary
copy for builds (gitignored, as before).

### 6.2 Archives deleted

Hashes recorded immediately before deletion (so any copy found elsewhere can be identified):

| archive | size | SHA-256 |
|---|---|---|
| `resources/sirrak-app-full-2026-11-26.zip` | 375,024,565 B | `19C6A95E185CBA75CAD2E01FF8172199D63C0A99502FFD2FA061D5344BE3995D` |
| `resources/sirrak-complete-2026-11-26.zip` | 5,961,218,932 B | `06E92EFB5B30382B33527652C749D26B7203AD76CFB57A7B655EFC885C2ADF88` |

After deletion the `resources/` folder is empty, and free space on E: went from 18.23 GB to 24.13 GB
(+5.90 GB). Remaining copies of the signing material: the working tree (§5), this encrypted backup, and any
copy the founder keeps outside this machine. Before the working tree is ever reset or the machine reimaged,
make another copy — the gitignore rules mean the repository does not carry the key.

Derived leftovers that are **not** part of the repository: `build/backup/` holds this work's scripts, the
release-UI evidence and a staging extraction of the deleted archives (including the snapshot `.git`, ~100 MB;
gitignored). It is safe to remove when the evidence is no longer needed.

## 7. State after this work

| item | state |
|---|---|
| signing material | restored, gitignored, proven by a signed R8 release install (§4); encrypted offline copy in `E:\sirrak-offline-backup\` (§6.1) |
| Nawa research archive | `docs/research/nawa-step-zero/` (50 files, 4,037,695 B) + digest docs/39 |
| release build | `app-libre-release.apk` 139.44 MiB, signed with the archived key, installed and smoke-tested on emulator-5556 |
| emulator-5556 | signed 1.1.0 release + imported hourglass GGUF (debug must be reinstalled for instrumentation) |
| backups | both archives deleted 2026-11-26 (§6.2); `resources/` is empty |
| docs updated | [37 §4/§5/§8](37-arabic-char-chat-28m.md) (release gap closed), [36 §9](36-ux-audit-1.1.0-fix-record.md), this record, docs/39, docs index |
| version decision | **decided 2026-11-26:** 1.1.1 for the UX fixes (next versionCode 15), 1.2.0 when the 28M feature ships (docs/37 §5.5) |
| commits | none by the agents |
