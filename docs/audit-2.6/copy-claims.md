# Copy and public-claims audit — 2.6.0 target, 2.5.0 truth

Task: **task-59 — copy and public-claims audit**. Auditor: `copy-claims-auditor`. Date: 2026-12-13 (Asia/Baghdad).
Timebox: one read-only pass. Repository: `E:\android_apps\sirrak`, HEAD `0729320` ("Refresh the 2.5.0 store and site screenshots").
The only write is this file. No app code, Gradle, release-check, git, app data or emulator state was changed.

**Working-tree note.** At audit start the tracked tree was clean at HEAD `0729320`; during the pass another task's
uncommitted edits appeared (licence registry/NOTICE/SBOM/catalogue and their tests). They are unrelated to this
copy audit. Every line anchor and count below is anchored to **HEAD `0729320` / the 2.5.0 release**, not to those
uncommitted files: `licences.json` has 30 entries at HEAD (33 in the worktree at read time), so re-derive the count
for the build actually being described before editing CP-13.

**Evidence labels used below:** **[file]** = committed source/doc read at HEAD; **[git]** = git history/HEAD;
**[emulator]** = emulator-5554 capture/provenance, never a physical-phone claim; **[Lead-supplied]** = the
2026-12-13 owner decision relayed by the Lead, for which no committed decision record was found.

## 0. Verdict

**No P0 finding.** No public surface claims a 2.6.0 build, a physical-phone result, a security property or a
network endpoint that the 2.5.0 build does not support. The defects are stale truth: one wrong artifact size,
stale test/licence counts, a 1.0.0-rc2 checklist still presented as the current gate, and an owner decision
(Play not pursued) that has not reached the public copy or any decision record.

| Severity | Count | Ids |
|---|---|---|
| P0 | 0 | — |
| P1 | 12 | CP-01 … CP-12 |
| P2 | 4 | CP-13 … CP-16 |

**2.6.0 reality check.** There is no 2.6.0 project version in the tree. `app/build.gradle.kts:27-28` is
`versionCode = 41`, `versionName = "2.5.0"`; a repo-wide search for `2.6.0` finds only the vendored
llama.cpp requirements (`third_party/llama.cpp/requirements/requirements-convert_hf_to_gguf.txt:4`, `pyproject.toml:16`). The audit therefore
judges the public copy against the only shipped build, **2.5.0 / 41**; nothing should be labelled 2.6.0 until
that build exists. Full 2.5.0 truth: `docs/86-2.5.0-release-record.md`.

**Owner-decision prerequisite.** No file under `context/docs/09-decisions/` mentions Play (the directory has
only `0001-context-pack-adopted.md`). The public edits in CP-03/CP-04/CP-05/CP-06 need a citable decision
record first; otherwise the replacement text would cite a conversation rather than repository truth.
Recommended: add `context/docs/09-decisions/0002-play-not-pursued.md` with the date, the no-account scope,
"device tests/testers later", and the owner as source.

## 1. Truth anchor used by this audit

- Version: `2.5.0`, versionCode `41` — `app/build.gradle.kts:27-28` [file].
- Release: `2026-12-13`, tag `v2.5.0`, release commit `2cc94b7`, publication `d73b15c`,
  screenshots refresh `0729320` — `docs/86-2.5.0-release-record.md:146-151,158-163`; handoff
  `context/docs/03-handoff.md:68,80` [git/file].
- Artifacts: APK `165,244,601 B (157.59 MiB)`, AAB `74,018,757 B (70.59 MiB)` —
  `store/README.md:54-55`, `docs/86-2.5.0-release-record.md:142` [file].
- Gates: `1,431` JVM tests, lint `0 errors / 61 warnings`, `5/5` screenshot screens, store `79/79`,
  site `282`, release gate PASS — `docs/86-2.5.0-release-record.md:132-142` [file].
- Screenshots: eight frames from the **signed 2.5.0** build on emulator `emulator-5554`, 1080×2400,
  captured 2026-12-13; frame `06-licences-ar.png` carries version 2.5.0 and 30 components —
  `store/screenshots/README.md:1-7,41-42,58` [emulator].
- Lab: four offline tasks; OCR (one image, no PDF path), one audio file (≤10 min, 100 MB), two text tasks
  with 400-character inputs and 768-token output ceiling; results editable, copy/share only —
  `README.md:92`, `README.ar.md:90`, `store/listing/en/full_description.txt:15`,
  `store/listing/ar/full_description.txt:15`, `docs/86-2.5.0-release-record.md:178` [file].
- Play: signed AAB exists at `store/README.md:55`; the owner decision supplied by the Lead on 2026-12-13 is
  **no Google Play account, Play not pursued this cycle, device/tests later** [Lead-supplied].

## 2. P1 findings

### CP-01 [P1] The public Install step still gives the 2.2.1 APK size, not 2.5.0

- Evidence: `README.md:102` [file]; 2.2.1 size at `store/README.md:76`; 2.5.0 size at
  `store/README.md:54`, `docs/86-2.5.0-release-record.md:142`.
- Current: `(155.67 MiB / 163,234,846 B, universal arm64-v8a + x86_64). GitHub Releases is the only download path; the Play build is a`
- Replace: `(157.59 MiB / 165,244,601 B, universal arm64-v8a + x86_64). GitHub Releases is the only download path; the Play build is a`
- Why now false: `163,234,846 B` is the 2.2.1 libre APK; the current download is `165,244,601 B`.
  `README.ar.md:100` already has the correct 2.5.0 size, so the two READMEs disagree.

### CP-02 [P1] Test badges and the build comment still say 1,332 / 1,306, while the gate says 1,431

- Evidence: `README.md:17,195`; `README.ar.md:17`; contradiction visible in the same file at
  `README.md:248` / `README.ar.md:190`; truth `docs/86-2.5.0-release-record.md:134` [file].
- Current / replace:
  - `README.md:17`: `JVM%20tests-1%2C332%20green` → `JVM%20tests-1%2C431%20green`; alt
    `1,332 green JVM tests` → `1,431 green JVM tests`.
  - `README.md:195`: `# 1,306 JVM tests (the same selection CI runs)` → `# 1,431 JVM tests (the same selection CI runs)`.
  - `README.ar.md:17`: `JVM%20tests-1%2C332%20green` → `JVM%20tests-1%2C431%20green`; alt
    `1,332 اختبار JVM ناجح` → `1,431 اختبار JVM ناجح`.
- Why now false: the 2.5.0 gate records **1,431 tests, 0 failures**; the badges and build comment are
  pre-2.5 counts. The Arabic quality table already says 1,431, so the file contradicts itself.

### CP-03 [P1] Play is still described as "closed testing has not started" / "prepared" — owner says not pursued

- Evidence: `README.md:61-62,103,115-116,269-270`; `README.ar.md:60-61,100-101,112,210-211`;
  `SUPPORT.md:21-22` [file]; owner decision [Lead-supplied].
- Current → replace (English):
  - `README.md:61-62`: `but has no store listing. F-Droid and Play are prepared but have no listing yet — see [Limits](#limits-honest).`
    → `but has no store listing. F-Droid is prepared; Play is not pursued this cycle (no Google Play account) — see [Limits](#limits-honest).`
  - `README.md:103`: `separate signed bundle whose closed testing has not started.` →
    `separate signed bundle; Play is not pursued this cycle (no Google Play account).`
  - `README.md:115-116`: `**Google Play:** the signed bundle is built and verified; closed testing has not started, so there is no Play listing yet.`
    → `**Google Play:** the signed bundle is built and verified, but Play is not pursued this cycle — there is no Google Play account (owner decision 2026-12-13) — so there is no Play listing; the bundle stays prepared for a later decision.`
  - `README.md:269-270`: `**F-Droid is not published** — the prebuilt sherpa-onnx AAR needs a source build first. **Play is not published** — closed testing has not started.`
    → `**F-Droid is not published** — the prebuilt sherpa-onnx AAR needs a source build first. **Play is not published and is not pursued this cycle** — there is no Google Play account (owner decision 2026-12-13); device tests and testers come later.`
  - `README.ar.md:60-61`: `... لكن بلا قائمة متجر. F-Droid وGoogle Play مُهيَّآن ولا قائمة متجر لأيّ` / `منهما بعد — انظر قسم الحدود الصريحة أدناه.`
    → `... لكن بلا قائمة متجر. F-Droid مُهيَّأ ولا قائمة متجر له؛ Play غير متبعة في هذه الدورة لعدم وجود حساب Google Play — انظر قسم الحدود الصريحة أدناه.`
  - `README.ar.md:100-101`: `أما نسخة Play فهي حزمة موقَّعة منفصلة لم يبدأ اختبارها المغلق بعد.` →
    `أما نسخة Play فهي حزمة موقَّعة منفصلة، وPlay غير متبعة في هذه الدورة لعدم وجود حساب Google Play.`
  - `README.ar.md:112`: `**Google Play:** الحزمة الموقَّعة مبنية ومتحقَّق منها؛ لم يبدأ الاختبار المغلق بعد، فلا قائمة Play حتى الآن.`
    → `**Google Play:** الحزمة الموقَّعة مبنية ومتحقَّق منها، لكن Play غير متبعة في هذه الدورة — لا يوجد حساب Google Play (قرار المالك 2026-12-13) — فلا قائمة Play، وتبقى الحزمة مُهيَّأة لقرار لاحق.`
  - `README.ar.md:210-211`: `**F-Droid غير منشور** — يحتاج AAR المضمَّن لـsherpa-onnx إلى بناء من المصدر أولًا. و**Play غير منشور** — لم يبدأ الاختبار المغلق.`
    → `**F-Droid غير منشور** — يحتاج AAR المضمَّن لـsherpa-onnx إلى بناء من المصدر أولًا. و**Play غير منشور وغير متبعة في هذه الدورة** — لا يوجد حساب Google Play (قرار المالك 2026-12-13)؛ والاختبار على الجهاز والمختبِرون لاحقًا.`
  - `SUPPORT.md:21-22`: `Store availability is not claimed: F-Droid submission is planned and not done, and Play closed testing has not happened.`
    → `Store availability is not claimed: F-Droid submission is planned and not done; Play is not pursued this cycle — there is no Google Play account (owner decision 2026-12-13).`
- Why now false: "not started" reads as a pending step, but the owner decision removes the Play step and the
  account. The signed AAB remains an artifact; it is not a planned store listing.

### CP-04 [P1] PRODUCT still lists Play closed testing as "still open"

- Evidence: `PRODUCT.md:66-67` [file]; owner decision [Lead-supplied].
- Current: `cannot drift apart on palette, mark or copy. Still open: Play closed testing and the F-Droid submission (the prebuilt sherpa-onnx AAR needs a source build first).`
- Replace: `cannot drift apart on palette, mark or copy. Still open: the F-Droid submission (the prebuilt sherpa-onnx AAR needs a source build first). Play is not pursued this cycle — there is no Google Play account (owner decision 2026-12-13), and device tests/testers come later.`
- Why now false: "Still open" asserts an active work item; the owner closed the Play path for this cycle.

### CP-05 [P1] The public site still says Google Play is "closed testing next"

- Evidence (source): `website/content/en.json:337-339` and `website/content/ar.json:337-339` [file].
- Evidence (generated): `website/dist/index.html:374-375` and `website/dist/ar/index.html:374-375`
  [file/generated]. Do **not** hand-edit `website/dist`; regenerate with `scripts/build-site.ps1`.
- Current → replace:
  - EN state: `"state": "closed testing next"` → `"state": "not pursued this cycle"`.
  - EN note: `"the Play bundle exists and is signed; the listing waits for closed testing"` →
    `"the Play bundle exists and is signed, but there is no Google Play account; Play is not pursued this cycle (owner decision 2026-12-13)"`.
  - AR state: `"state": "اختبار مغلق قريبًا"` → `"state": "غير متبعة هذه الدورة"`.
  - AR note: `"حزمة Play موجودة وموقَّعة؛ والقائمة تنتظر الاختبار المغلق"` →
    `"حزمة Play موجودة وموقَّعة، لكن لا يوجد حساب Google Play؛ وPlay غير متبعة هذه الدورة (قرار المالك 2026-12-13)"`.
- Why now false: the site promises a next step that the owner has removed. The state class may still render
  as `state-next` from the build script's text mapping; that is cosmetic, but the words must change.
  `website/site.json:6` and `dist/...:69,344` are already correct at 2.5.0 and need no change.

### CP-06 [P1] store/README still instructs a Play upload and closed testing

- Evidence: `store/README.md:104-111` [file]; owner decision [Lead-supplied].
- Current (109-111):
  `- Register the Play upload key and run closed testing; upload store/graphics/*.png and the eight screenshots from store/screenshots/ with the listing copy.`
  `- Walk docs/27-sirrak-launch-checklist.md in the workspace docs.`
- Replace:
  `- Play is not pursued this cycle — there is no Google Play account (owner decision 2026-12-13); keep the signed AAB, store/graphics/*.png and the eight screenshots prepared for a later decision.`
  `- Use docs/86-2.5.0-release-record.md for the current gate; docs/27 is the historical P3.7 record.`
- Why now false: a "still needed before publishing" checklist that starts with an impossible step misleads
  the next operator and contradicts the public README after CP-03 is applied.

### CP-07 [P1] store/play/console-answers is a 1.7.0 transcription and still says every request is a tap

- Evidence: `store/play/console-answers.md:7,19,29,32`; endpoint truth `app/src/main/assets/config/app.json:47-88`;
  five-feature statement `store/play/data-safety.md:8-11`; `docs/86-2.5.0-release-record.md:181` [file].
- Current → replace:
  - Line 7: `Transcribed on **2026-12-07** for the 1.7.0 submission (first transcribed for 1.6.0 on 2026-12-06; the answers are unchanged).`
    → `Prepared on **2026-12-13** against the 2.5.0 claim set; no Play submission has been made — there is no Google Play account, and Play is not pursued this cycle.`
  - Line 19: `| Is this data optional? | Yes — every request is started by a user tap; nothing is sent in the background |`
    → `| Is this data optional? | Yes — four requests start with a user tap; the optional update check may run when the app opens while it is enabled, sends no user data and is off by default |`
  - Line 29: `| INTERNET, ACCESS_NETWORK_STATE | Core functionality: user-started model download, Hugging Face search, GGUF header probe |` → `| INTERNET, ACCESS_NETWORK_STATE | Core functionality: user-started model download, Hugging Face search, GGUF header probe, and the optional update check (api.github.com) when enabled |`.
  - Line 32: `| POST_NOTIFICATIONS | Show download progress and a cancel action (Android 13+) |` → `| POST_NOTIFICATIONS | Show download progress and a cancel action (Android 13+); and a release notice when the optional update check finds one |`.
- Why now false: 2.4.0 added the optional update check, which is not user-started; the 2.5.0 data-safety
  source already says five features. The old date and "submission" also imply a Play process that does not exist.
  Keep line 46's claim-set pin only if `scripts/claims.ps1 -Check` still passes; the pin is the gate's, not a copy edit.

### CP-08 [P1] context/docs/01 still calls 2.1.0/16 modules/1,235 tests "current"

- Evidence: `context/docs/01-project.md:96,104-108,128` [file]; truth `app/build.gradle.kts:27-28`,
  `settings.gradle.kts:28-46` (19 includes), `docs/86-2.5.0-release-record.md:132-151` [file].
- Current → replace (outer double backticks make the inner file citations literal):
  - Line 96: ``The current graph is 16 modules (`settings.gradle.kts:23-38`)`` →
    ``The current graph is 19 modules (`settings.gradle.kts:28-46`)``.
  - Line 104: ``| Version | 2.1.0 (versionCode 28) | `app/build.gradle.kts:27-28` |`` →
    ``| Version | 2.5.0 (versionCode 41) | `app/build.gradle.kts:27-28` |``.
  - Line 105: ``| Released | 2026-12-10; tag `v2.1.0` at the release commit `343a27d` | `docs/67-2.1.0-release-record.md:8-19` |``
    → ``| Released | 2026-12-13; tag `v2.5.0` at the release commit `2cc94b7` | `docs/86-2.5.0-release-record.md:3,146-151` |``.
  - Line 106: ``| Repository HEAD | a moving target: read `git log -1` in your session and never quote a commit from a document; the release commit is `343a27d` | `docs/67-2.1.0-release-record.md:8-19`, `git log` |``
    → ``| Repository HEAD | a moving target: read `git log -1` in your session and never quote a commit from a document; the release commit is `2cc94b7` | `docs/86-2.5.0-release-record.md:146-151`, `git log` |``.
  - Line 107: ``| Local gate at 2.1.0 | 12/12 PASS; 1,235 JVM tests; lint 0 errors, 60 warnings | `docs/67-2.1.0-release-record.md:132`, `docs/67-2.1.0-release-record.md:136-147` |``
    → ``| Local gate at 2.5.0 | 12/12 PASS; 1,431 JVM tests; lint 0 errors, 61 warnings | `docs/86-2.5.0-release-record.md:132-142` |``.
  - Line 108: ``| Publication state | GitHub release only; Play closed testing not started; F-Droid not submitted | `README.md:249-250`, `docs/67-2.1.0-release-record.md:166-175` |``
    → ``| Publication state | GitHub release only; Play is not pursued this cycle (no Google Play account; owner decision 2026-12-13); F-Droid not submitted | `README.md:49-63,112-116,269-270`, `docs/86-2.5.0-release-record.md:144-167` |``.
  - Line 128: replace the Play/F-Droid open question with:
    `- [ ] F-Droid submission: not started; waits on the owner's feature-completeness confirmation and a source build of the pinned sherpa-onnx AAR. Play is out of scope this cycle: no Google Play account (owner decision 2026-12-13); device tests and testers come later.`
- Why now false: the table is labelled current milestone state but is four minor releases behind; `README.md:249-250`
  now points at the quality gate, not publication, and `docs/67` is the 2.1.0 record. `context/docs/01-project.md:120`
  (R4) and `:110` will also need a one-line refresh after these edits.

### CP-09 [P1] T-007 still records the 2.2.9 screenshot set as the latest evidence

- Evidence: `context/docs/04-tasks.md:52`; truth `store/README.md:100-101` and
  `context/docs/03-handoff.md:68` ("2.5.0 set since `0729320`"); provenance
  `store/screenshots/README.md:1-7,41-42,58` [emulator] [file].
- Current title: `Store screenshots still show the 1.4.0-era UI (no Lab tab); refresh alongside the 2.2.1 Play listing`
  → `Store screenshots refreshed for the signed 2.5.0 build; no Play listing (Play not pursued this cycle)`.
- Current gate: `a 1080x2400 capture path plus validate-store on the replaced graphics; the current emulator is 720x1280`
  → `a 1080x2400 capture path plus validate-store on the replaced graphics` (the 720×1280 clause is false for
  the committed 1080×2400 set).
- Current evidence: `8 frames captured from the final signed 2.2.9 APK on emulator-5554 (1080x2400), provenance in store/screenshots/README.md, 720x1280 site copies regenerated; validate-store 79/79 PASS (2.2.9)`
  → `8 frames captured from the signed 2.5.0 APK on emulator-5554 (1080x2400), provenance and 2.5.0/30-component rows in store/screenshots/README.md, 720x1280 site copies regenerated; validate-store 79/79 PASS (2.5.0)`.
- Why now false: the frames are from 2.5.0 and were refreshed in `0729320`; `06-licences-ar.png` shows
  version 2.5.0 and 30 components [emulator]. Only the task row lags the store provenance.

### CP-10 [P1] docs/27 is still a 1.0.0-rc2 checklist and points "current release" at docs/71 (2.2.0)

- Evidence: `docs/27-sirrak-launch-checklist.md:1-9,87,104,111,121`; truth `docs/86` and
  `docs/README.md:87` [file]. `AGENTS.md` calls docs/27 "the ordered pre-release gate", so readers reach it
  as if current.
- Current line 1: `# 27 — Sirrak launch checklist (P3.7)`
- Replace line 1: `# 27 — Sirrak launch checklist (P3.7, historical)`.
- Current line 3: `> **Historical gate records through 1.1.0.** Current release record: [docs/71-2.2.0-release-record.md](71-2.2.0-release-record.md) (§7 unproven items, §8 gate log).`
- Replace line 3: `> **Historical P3.7 gate record (through 1.1.0).** Current release record: [docs/86-2.5.0-release-record.md](86-2.5.0-release-record.md) (§5 gates, §7 limits). This file is not the 2.5.0 gate; do not use §1–§7 as current.`
- If the file is kept as the current ordered gate, these are also false and need exact replacements:
  `13-14` 567 → 1,431 tests; `:17` 36 warnings → 61; `:19` 4/4 screens → 5/5; `:87`
  `About shows 1.0.0-rc2 ... 23 licensed components` → `About shows 2.5.0 ... 30 licensed components`;
  `:104` `~145.7 MB` → `157.59 MiB`; `:111` 23 entries → 30; `:121` `Cut 1.0.0` → `Cut 2.5.0`.
  Recommended instead: keep it historical and make the banner/pointers the whole fix, so the P3.7 record is
  not rewritten into a false 2.5.0 history.
- Why now false: the banner points at the 2.2.0 record, not the current 2.5.0 record, and the body still
  presents a 1.0.0-rc2 go/no-go. No 1.0.0 build is the current release.

### CP-11 [P1] README's Arabic summary says the Lab has two offline tasks; 2.5.0 has four

- Evidence: `README.md:163-164` (Arabic paragraph inside the English README); contrast `README.md:52,92`,
  `README.ar.md:90`, `docs/86-2.5.0-release-record.md:62-64` [file].
- Current: `... والمختبر` / `بمهمتين دون اتصال: قراءة نص عربي مطبوع من صورة، وتحويل ملف صوتي إلى نص بعد تنزيل نموذج إملاء مرة واحدة؛ ومكتبة واحدة`
- Replace: `... والمختبر` / `بأربع مهام دون اتصال: قراءة نص عربي مطبوع من صورة، وتحويل ملف صوتي إلى نص بعد تنزيل نموذج إملاء مرة واحدة، وإضافة التشكيل إلى نص عربي، وترجمة الإنجليزية إلى العربية؛ ومكتبة واحدة`
- Why now false: 2.5.0 added tashkeel and English→Arabic translation; the same README's feature table
  already says four tasks, so the Arabic blurb is a direct internal contradiction.

### CP-12 [P1] context/docs/02 says "four request kinds" and still lists the owner's Play Console account

- Evidence: `context/docs/02-environment.md:68,70`; endpoint truth `app/src/main/assets/config/app.json:47-88`
  (five objects, last is `update_check`); owner decision [Lead-supplied].
- Current → replace:
  - Line 68: `| Play Console account | the owner's | closed testing, listing and the data-safety form | owner action only; there is no tool for it here |`
    → `| Play Console account | none — no account exists | Play is not pursued this cycle (owner decision 2026-12-13); store/play answers stay prepared for later | owner action only; there is no tool for it here |`.
  - Line 70: ``| Model sources | none | a download needs no account | the app makes four request kinds only (`app/src/main/assets/config/app.json:46-79`) |``
    → ``| Model sources | none | a download needs no account | the app makes five request kinds: four user-started plus the optional update check (`app/src/main/assets/config/app.json:47-88`) |``.
- Why now false: 2.4.0 added the fifth endpoint, and the owner decision removed the Play account. This is the
  environment doc agents are told to read before running anything, so the error propagates.

## 3. P2 findings

### CP-13 [P2] The licence-registry count says 29; the shipped registry and screenshot say 30

- Evidence: `README.md:75,254`; `README.ar.md:73,196`; truth `store/screenshots/README.md:42,58`
  (30 components) and `app/src/main/assets/config/licences.json` (30 entries at HEAD `0729320`; see the working-tree note) [file] [emulator].
- Current → replace:
  - `README.md:75`: `(29 entries, full texts offline)` → `(30 entries, full texts offline)`.
  - `README.md:254`: `28 components + the app subject (29 licence-registry entries)` →
    `29 components + the app subject (30 licence-registry entries)`.
  - `README.ar.md:73`: `(29 مدخلًا مع نصوص التراخيص كاملة دون اتصال)` →
    `(30 مدخلًا مع نصوص التراخيص كاملة دون اتصال)`.
  - `README.ar.md:196`: `28 مكوّنًا مع التطبيق نفسه (29 مدخلًا في سجل التراخيص)` →
    `29 مكوّنًا مع التطبيق نفسه (30 مدخلًا في سجل التراخيص)`.
- Why now false: the registry has 30 entries (29 non-app components + the app subject), matching the
  2.5.0 licences screenshot; the READMEs carried the older 28+app count.

### CP-14 [P2] Public product summaries still describe the 2.2.0-era Lab (two extraction tasks only)

- Evidence: `PRODUCT.md:23`; `website/content/en.json:149-150`; `website/content/ar.json:149-150`;
  contrast `docs/86-2.5.0-release-record.md:62-64` and `README.md:92` [file].
- Current (website EN): title `The Lab: text from an image, speech into text`; body
  `Two extraction tasks that run on the device with no network: read Arabic printed text from a photo and edit it, or turn one saved recording up to ten minutes long into editable text. Page reading works from first launch; audio transcription needs a one-time speech-model download in Settings › Voice. Both results copy and share, and the audio file is never kept.`
- Replace (website EN): title `The Lab: four offline tools`; body
  `Four offline tasks that run on the device with no network: read Arabic printed text from a photo, turn one saved recording up to ten minutes (100 MB) into text, add Arabic tashkeel (up to 400 characters), or translate English into Arabic. Page reading works from first launch; audio needs a one-time speech-model download, and the two text tasks need a chat model. Every result is editable and copy/share only.`
- Replace (website AR): title `المختبر: أربع أدوات دون اتصال`; body
  `أربع مهام تعمل على الجهاز بلا شبكة: اقرأ نصًا عربيًا مطبوعًا من صورة، أو حوّل تسجيلًا محفوظًا حتى عشر دقائق (100 م.ب) إلى نص، أو أضف التشكيل إلى نص عربي (حتى 400 حرف)، أو ترجم الإنجليزية إلى العربية. قراءة الصفحات تعمل من أول تشغيل؛ أما الصوت فيحتاج تنزيل نموذج إملاء مرة واحدة، والمهمتان النصيتان تحتاجان نموذج محادثة. كل النتائج قابلة للتعديل، والنسخ والمشاركة فقط.`
- `PRODUCT.md:23`: add `, adds Arabic tashkeel and translates English into Arabic in the Lab` after the
  existing Lab sentence, or leave the one-line summary and rely on `PRODUCT.md:85`; the current sentence is
  incomplete, not false. The site edit does require regenerating `website/dist`.
- Why now stale: the site promises "two extraction tasks"; 2.5.0 ships four tasks. Users cannot discover
  tashkeel/translation from the public feature section, though the release record and README do say four.

### CP-15 [P2] CONTRIBUTING still says 1,306 tests

- Evidence: `CONTRIBUTING.md:52`; truth `docs/86-2.5.0-release-record.md:134` [file].
- Current: | JVM suite (1,306 tests) | `.\gradlew :app:testLibreDebugUnitTest testDebugUnitTest` |
- Replace: | JVM suite (1,431 tests) | `.\gradlew :app:testLibreDebugUnitTest testDebugUnitTest` |
- Why now false: the 2.5.0 gate runs 1,431 tests; a contributor reading the command table gets an outdated
  expectation.

### CP-16 [P2] SUPPORT's "what build" example is from 1.0.0-rc2

- Evidence: `SUPPORT.md:25`; current version `app/build.gradle.kts:27-28` [file].
- Current: **Version, versionCode and flavour** from **Settings → About** (for example `1.0.0-rc2`, versionCode 13,
- Replace: **Version, versionCode and flavour** from **Settings → About** (for example `2.5.0`, versionCode 41,
- Why now false: no 1.0.0-rc2 build is current; the example trains users to report a version that will never
  match the live release. (The Play sentence in the same section is covered by CP-03.)

## 4. Verified correct — no change

These were checked against the 2.5.0 truth and are already right; they should not be "fixed" in the same pass.

1. **Version/site freshness.** `app/build.gradle.kts:27-28` = 2.5.0/41; `website/site.json:6` = 2.5.0 and
   `:7` = 2026-12-13; `website/dist/index.html:69,344` and the Arabic mirror say 2.5.0 / versionCode 41.
   No 2.6.0 version string exists. [file]
2. **Release facts.** `README.md:50-63` and `README.ar.md:59-60` carry 2.5.0/41, 2026-12-13, APK
   165,244,601 B (157.59 MiB), AAB 74,018,757 B (70.59 MiB); `store/README.md:54-55` and
   `docs/86-2.5.0-release-record.md:142` agree. Only `README.md:102` is stale (CP-01). [file]
3. **Screenshot provenance.** `store/screenshots/README.md:1-7` says signed 2.5.0/41 on API 36
   `emulator-5554`, 1080×2400, 13 Dec 2026; `:41-42,58` says `06-licences-ar.png` shows 2.5.0 and
   30 components. `docs/86-2.5.0-release-record.md:183-185` accurately records that the publication set
   was 2.2.9 and the 2026-12-13 refresh is the 2.5.0 set; `README.md:128` labels the frames as a "real
   emulator", not a phone. [emulator] This is the evidence that makes T-007 (CP-09) wrong.
4. **Lab limits.** `README.md:92` and `README.ar.md:90` state four tasks, one saved audio file up to
   10 minutes/100 MB, 400 characters for each text task, results editable and copy/share. The store full
   descriptions (`en:15`, `ar:15`) say four tasks and never claim PDF or multi-image input; the only
   "camera" word is a singular snapshot in Arabic, not a PDF promise. `docs/86:178` states 400 chars and
   the 768-token ceiling. No copy surface was found claiming auto-send or auto-copy. [file]
5. **store/play/data-safety.** `store/play/data-safety.md:1-11` is titled 2.5.0, prepared 2026-12-13, and
   says five network features / two user-authored inputs; it does not claim a submission. It can stay as-is
   (optionally add "not submitted — no account" when CP-03 lands). [file]
6. **docs/86 addendum.** §7's screenshot note is accurate and should not be rewritten; only T-007 needs the
   matching 2.5.0 evidence. [emulator/file]
7. **docs/86 gate numbers** (1,431; 0/61; 79/79; 282; 5/5; release PASS) are the correction source for
   CP-02/CP-08 and are internally consistent. [file]

## 5. Top-10 fix order

1. **CP-01 + CP-02 — README release facts.** Fix the 2.5.0 APK size and all 1,332/1,306 badges/comments to
   1,431; run `scripts/check-copy.ps1` and `scripts/validate-store.ps1` before commit (read-only audit did not run them).
2. **CP-03 + CP-04 + CP-05 + CP-06 — Play status sweep.** First add the decision record (owner decision,
   2026-12-13), then change README/AR, PRODUCT, website source, store/README and SUPPORT in one commit;
   regenerate `website/dist` with `scripts/build-site.ps1`; do not hand-edit dist.
3. **CP-08 — context/docs/01 truth table.** 19 modules, 2.5.0/41, tag v2.5.0 at `2cc94b7`, 1,431 tests,
   Play out of scope, and re-point the publication citations.
4. **CP-09 — T-007 row.** Mark the 2.5.0 screenshot refresh and remove the 2.2.9/720×1280 wording; cite
   `store/README.md:100-101` and `context/docs/03-handoff.md:68`.
5. **CP-10 — docs/27.** Fix the current-record pointer to docs/86 and either label the file historical
   (recommended) or convert every stale gate number; do not let a 1.0.0 go/no-go stand as the 2.5.0 gate.
6. **CP-07 — store/play/console-answers.** Update the date, remove "submission", add the optional update
   check to the tap/background and permission rows; keep the claim-set pin only if the claims check passes.
7. **CP-11 — README Arabic blurb.** Change "بمهمتين" to "بأربع مهام" and name the two text tasks.
8. **CP-12 — context/docs/02.** Replace the four-request claim with five endpoints and the Play account row
   with "none; Play not pursued"; this is the environment truth agents read first.
9. **CP-13 — licence counts.** 29 → 30 entries, 28 → 29 non-app components in both READMEs.
10. **CP-14 + CP-15 + CP-16 — residual P2s.** Add the two text tasks/limits to the site Lab section,
    update CONTRIBUTING to 1,431 tests, and change the SUPPORT example to 2.5.0/41.

## 6. Six-line handoff summary for the Lead

1. task-59 audit is complete; only writes: `docs/audit-2.6/copy-claims.md`; repo HEAD `0729320`.
2. **P0 = 0; P1 = 12; P2 = 4.** No 2.6.0 build or version exists in the tree; all truth is 2.5.0/41, so no 2.6.0 claim was found to be false.
3. Screenshots: the 2.5.0 set is correct and emulator-only (`store/screenshots/README.md`, `docs/86 §7`); only T-007 still records 2.2.9 (CP-09).
4. Biggest public defects: wrong APK size/test counts (CP-01/02), Play described as pending across README/AR, PRODUCT, site, store, SUPPORT rather than the owner's "not pursued" (CP-03–06), and context/docs/01 still at 2.1.0 (CP-08).
5. Play edits need a committed decision record first — none exists under `context/docs/09-decisions/`; the 2026-12-13 owner decision is Lead-supplied only.
6. Lab limits are consistent where stated; remaining copy work is the Arabic "two tasks" blurb (CP-11), the 2.2-era site Lab section (CP-14), and the 29/30 licence count (CP-13).
