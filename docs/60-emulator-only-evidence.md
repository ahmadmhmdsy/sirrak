# Emulator-only evidence (AC-17)

Status: **current** for the 1.6.0 through 2.2.3 releases (1.6, 1.7, 1.8, 1.9, 2.0, 2.1, 2.2, 2.2.1, 2.2.2, 2.2.3); no physical phone has been measured. This note is the written amendment the 1.6 plan calls AC-17: every
behaviour claim about the app in this release is evidenced on the Android emulator only. A physical phone is
not provided for this programme (founder decision, 2026-12-05); no phone claim is made anywhere in the docs,
the store copy or the site.

## Device under test

Two AVDs were used in the 1.6 evidence set. The W3 and W7 captures come from the isolated
`sirrak36` device; the W2 measurement cards come from the shared `review36b` device.

| Field | `sirrak36` (W3, W7) | `review36b` (W2) |
|---|---|---|
| Serial | `emulator-5558` | `emulator-5556` |
| Android | API 36 | API 36 |
| Screen | 720 x 1280, **320 dpi** | 720 x 1280, 420 dpi |
| Window in dp | 360 x 640 (a normal phone) | 274 x 487 (smaller than any target phone) |
| Renderer | host GPU (`-gpu host`), NVIDIA Quadro RTX 3000 via the emulator's OpenGL ES translator | software (`swiftshader_indirect`) |
| Navigation | 3-button | 3-button |
| Keyboard | none installed; ASCII prompts sent with `adb shell input text` | ADBKeyboard IME (Arabic input via base64 broadcast) |
| Models | LFM2.5 350M Instruct (229 MB), Qwen2.5 0.5B Instruct Q4_K_M (491 MB) | same two models |

The `sirrak36` AVD boots with:

```powershell
emulator -avd sirrak36 -port 5558 -no-window -no-audio -no-boot-anim -gpu host -no-snapshot-save
```

**Density matters, and the first attempt got it wrong.** The AVD image defaulted to 420 dpi for a 720 x 1280
screen, which is a 274 x 487 dp window: smaller than any phone the app targets. At that density the chat
viewport shrank to ~176 px and the oldest visible turn was clipped, which at first looked like a rendering
defect in the new retry code. The measured facts were: the store held both turns, the transcript on disk was
correct, and the accessibility tree showed only the tail of the last item. Setting the density to 320 dpi
(`adb shell wm density 320`, persisted as `hw.lcd.density = 320` in the AVD's `config.ini`) produced the
expected 360 x 640 dp layout and all W3 captures were retaken. No app-code fix was involved in that symptom.

Any number that depends on hardware (speed, memory, thermals, battery) is labelled *emulator* and is not a
phone measurement.

## What emulator evidence covers

- Installation and upgrade over an existing install (`adb install -r`), data preserved.
- The full chat path: import a GGUF, load it, ask in Arabic and English, stop mid-stream, background/return,
  cold relaunch, delete/undo, export Markdown.
- W2 measured model cards and fit-first catalogue behaviour.
- W3 non-destructive retry on another model: picker rows, the kept previous answer, model names on both
  attempts, restore on failure, and the model switch back.
- W4 nonce fence and W5 the public eval page (built and served locally; the page itself needs no device).
- W6 first-contact fixes and the notification rationale with a denied permission path.
- W7 the 30-minute scripted reliability loop (cold relaunch, stop, background, ordinary answers; no app crash
  or ANR allowed). The loop is not only evidence: it caught a real native crash in the pre-fix 1.6 build
  (two llama.cpp generations sharing one context after a stop) and now guards the fix in `LlamaCppEngine`
  (docs/56 §14.6).
- 1.8 personas (see the section below): the five curated seats, the greeting and suggested questions on an
  empty chat, the seat persisted across a cold relaunch, and the sheet rendered at the 130% font scale.
- 1.8 T5 tool gate (see the section below): 80 model answers (40 Arabic prompts x 2 instruction-tuned
  GGUFs) produced through the real engine on the emulator, scored for JSON format, tool/argument
  decision and allowlist violations. This is a capability measurement, not a phone-speed claim.
- 2.0 bounded continuation (see the section below): a started answer finished while the app was in the
  background under a visible notification with Stop, the Stop action ended it, the hard bound stopped
  it without a tap, and with the notification permission denied the service still ran with the
  notification suppressed.

## What it does not cover

- Phone performance, thermals, battery, real keyboard behaviour, TalkBack and OEM share sheets.
- Play production rollout: still behind the founder's feature-completeness confirmation (docs/58 §12).
- Any hardware-specific GPU claim. GPU work stays a labelled A/B against the CPU baseline, measured on this
  emulator only.

## Evidence locations

Evidence is kept out of git (build/ux-audit, build/models) and referenced by name in the release record:

| Set | Path |
|---|---|
| W7 loop output | `build/ux-audit/review-1.6/w7/` |
| W7 smoke runs | `build/ux-audit/review-1.6/w7-smoke/` |
| First contact, 1.5.1/1.6 | `build/ux-audit/first-contact/` |
| Model measurements | `build/ux-audit/review-1.6/w2/` |
| W3 retry evidence | `build/ux-audit/review-1.6/w3/` — `01-before.png`, `02-picker.png`, `03-switching.png`, `04-after-retry.png`, `05-previous.png`, `06-reopen.png` plus the matching `*.xml` accessibility dumps |
| W6 denied-notification evidence | `build/ux-audit/review-1.6/w6/` — `01-rationale.png` (rationale shown with the permission refused), `02-download-denied-chip.png` and `03-download-progress-denied.png` (chip percent/size/speed and "الإشعارات مغلقة؛ التقدّم يبقى ظاهرًا هنا." while the download runs), `04-cancelled.png` (cancelled state) |
| 1.9 share, tile and search | `build/share-target-1.9.png`, `build/share-warm-1.9.png`, `build/qs-panel-1.9.png`, `build/qs-tile-1.9.png`, `build/search-snippet-1.9.png` (section below) |
| 1.9 diagnostics, A/B, backup, assist | `build/diagnostics-*.png`, `build/diagnostics-report-1.9.json`, `build/ab-*.png`, `build/backup-*.png`, `build/assist-*.png` (sections below) |
| 2.0 bounded continuation | `build/continuation-2.0-notification.png`, `continuation-2.0-background-completed.png`, `continuation-2.0-stop-from-notification.png`, `continuation-2.0-hard-bound.png`, `continuation-2.0-notification-denied.png`, `continuation-2.0-streaming-before-home.png`, `continuation-2.0-evidence.txt`, `continuation-2.0-logcat.txt` (section below) |

## 2.0 bounded continuation

Evidence on `sirrak36` (720 x 1280, 320 dpi), debug build clean-installed, LFM2.5 350M Q4_K_M imported;
files live in `build/`. Full transcript with the dumpsys values: `continuation-2.0-evidence.txt`;
filtered logcat: `continuation-2.0-logcat.txt`. Design and contract: docs/64 §3.

| File | Shows |
|---|---|
| `continuation-2.0-notification.png` | the shade while a started answer finishes with the app away: one silent low-importance notification "Sirrak is finishing the answer", "Continues for at most 5 minutes · starts no new work", and the STOP action |
| `continuation-2.0-background-completed.png` | after returning: the full 512-token answer that finished while the app was in the background (8.7 tok/s, 8.4 s prefill), with the service and its notification already gone |
| `continuation-2.0-stop-from-notification.png` | after tapping STOP in the shade: "أوقفت الإجابة." with its retry link, service and notification gone |
| `continuation-2.0-hard-bound.png` | after the debug-only 15-second bound elapsed with no user action: "أوقفت الإجابة."; the shipped constant is 300000 ms and the extra is ignored in release builds |
| `continuation-2.0-notification-denied.png` | with `POST_NOTIFICATIONS` revoked: streaming continued in the background under the service with no notification record, and the app reopened with the answer still arriving |
| `continuation-2.0-streaming-before-home.png` | the state before Home: the answer still in prefill, so the continuation is finishing a turn the user already sent |

What this pass does not show: phone performance, thermal or battery effect of background decode, or
any GPU behaviour. The five-minute value itself is a constant; the same stop path was exercised with a
debug-only 15-second override, and the release build always uses 300000 ms.

## 1.9 local search, share target, quick-settings tile and diagnostics

Evidence on `sirrak36` (720 x 1280, 320 dpi) with the debug build installed over the 1.8 release data; files
live in `build/`:

| File | Shows |
|---|---|
| `share-target-1.9.png` | a `SEND text/plain` launch on a cold app opens a fresh chat with the shared Arabic question sitting in the composer, unsent |
| `share-warm-1.9.png` | the same SEND while the app is already open (the `onNewIntent` path) opens a new draft with the second text; the earlier conversation is untouched in history |
| `qs-panel-1.9.png` | the «New chat» quick-settings tile in the shade: monochrome chat icon and the localised `qs_new_chat_label` |
| `qs-tile-1.9.png` | a tile tap lands on a new empty chat and closes the history sheet that was open |
| `search-snippet-1.9.png` | history search for `Tokyo` in a 3-message chat whose preview is `sea`: the row shows the matched excerpt, not the last message |

The search fix has JVM coverage that the device cannot show: `ConversationsTest` pins the snippet/ellipsis
rules and `FileConversationLibraryTest` pins that every write path (create, save, rename, delete, rebuild,
migrate) invalidates the cached corpus, so a query never reads a stale copy.

**Two defects this pass caught.** (1) `MainActivity` was `launchMode="standard"`: a SEND delivered while the
app was already open was reported by the system as delivered to the top instance but reached no callback, so
the shared text was lost. The activity is now `singleTop` and the warm share lands in `onNewIntent`.
(2) Replacing a draft through the share target or the tile showed the «لم تُحفظ المحادثة» banner: the saved
queue still held a write for the draft that was just pruned, and the library's `false` answer ("no such id")
was read as a write error. Only a thrown write error is a save failure now, and adopting a conversation clears
the banner.

**The diagnostics report (A-4)** is one Settings door («التشخيص», summary «تقرير محلي») and one page: the
action, the saved-event count and the note that the report is local and contains no chats, documents,
paths or tokens. Tapping the action opens the system share sheet with the report itself; Sirrak is not
offered as a target (the report describes the app, it does not go back into it). Files in `build/`:

| File | Shows |
|---|---|
| `diagnostics-settings-1.9.png` | the door in Settings next to «عن سِرِّك», with its live summary |
| `diagnostics-1.9.png` | the page: action row, «الأحداث المحفوظة: N» and the note, all RTL |
| `diagnostics-share-1.9.png` | the share sheet previewing the JSON report; targets are Bluetooth and Messaging only |
| `diagnostics-paste-1.9.png` | the report pasted into a chat composer to read it back on the device (never sent) |
| `diagnostics-report-1.9.json` | the same report decoded from the accessibility dump: 4,625 chars |

The report that run produced (emulator facts, abbreviated): schema 1; app 1.8.0 / code 25 / libre /
en-US; device Android SDK built for x86_64, API 36, x86_64, 2,472 MB RAM, 3,150 MB free; power thermal
NONE, battery 100 %, charging; engine llamacpp with `modelSelected: false` (no model installed on this
emulator) and null quantisation; `exitsAvailable: true` with 16 real `ApplicationExitInfo` records —
`PACKAGE_UPDATED` from the debug installs and `USER_REQUESTED` from force-stops, with foreground/background
importance; five `app_start` events carrying version name, code and flavour; and the note. No chat text,
file path or token appears.

**One defect this pass caught.** The first exit-code table stopped at 13, so the API 36 records
`PACKAGE_UPDATED` (16) and the `FREEZER`/`PACKAGE_STATE_CHANGE` codes (14, 15) came out as `UNKNOWN`;
the table now covers 0–16 and the importance table covers the API 36 constants, re-verified from the
device report above. The crash handler itself is covered by the JVM tests (class and top method are
recorded, the exception message is not); no deliberate crash was induced on the emulator, so a real
`CRASH` exit record is the one line this evidence does not contain.

**The A-2 two-model comparison** reuses the W3 retry door: one answer, «إعادة المحاولة بنموذج آخر»,
pick the second model, and the retry runs sequentially on the same question. What A-2 adds is that each
attempt carries the engine's own measurement, persisted with the turn; the byline and the previous-attempt
block both print it as «الرموز المولّدة: N · X رمز/ث · التحضير: Y ث». Evidence from one run on `sirrak36`
(debug build, LFM2.5 350M and qwen2.5 0.5B Instruct installed in app storage):

| File | Shows |
|---|---|
| `ab-draft-1.9.png` | the shared Arabic question in a fresh composer, unsent, LFM2.5 loaded |
| `ab-compare-1.9.png` | the comparison after the qwen retry: qwen answer with 38 tokens · 3.6 tok/s · prefill 14.5 s, previous LFM2.5 attempt with 17 tokens · 4.6 tok/s · prefill 6.4 s, both model names shown, header back on LFM2.5 |
| `ab-reopen-1.9.png` | the same two lines after `force-stop` and a cold relaunch: the numbers are read from the transcript, not from a live engine |

The saved transcript proves the same numbers are durable, not a render effect (`run-as`, abbreviated):

```json
{"role":"ASSISTANT","text":"…","modelName":"qwen2.5 0.5b instruct",
 "previousAttempt":{"text":"…","modelName":"LFM2.5 350M",
   "stats":{"promptTokens":134,"generatedTokens":17,"prefillMs":6438.632,"ttftMs":6439.365,
            "generationMs":3690.537,"tokensPerSecond":4.606375711718918}},
 "stats":{"promptTokens":134,"generatedTokens":38,"prefillMs":14499.463,"ttftMs":14501.631,
          "generationMs":10466.754,"tokensPerSecond":3.6305429553422193}}
```

An engine that reports no STATS line (the demo engine, or a scripted test engine) leaves both sides
without stats: nothing is estimated or carried over from the previous attempt, and the JVM tests pin
that a zero or partial block reads as "not measured".

**One defect this pass caught.** The live numbers first vanished after a cold reopen: `ChatStore` and
`ConversationExport` carried the new field, but the durable transcript has its own `TurnDto` in
`FileConversationLibrary`, so only the export path was wired. The transcript DTO now writes an optional
`stats` object on the turn and inside `previousAttempt`, with the same tolerant read as the other
optional blocks (a pre-1.9 transcript decodes to null), and `FileConversationLibraryTest` round-trips
both sides through real files. The on-device reopen above is the re-check.

**The A-7 full local backup/restore (docs/59 §5 A-7, §4.7)** is one Settings door («النسخة
الاحتياطية», summary «نسخة محلية واحدة») and one page with two actions. Create writes a ZIP to a
document the user picks in the system save sheet; restore validates that document, shows what it
holds, and writes only after confirmation. The page note names what is inside (chats, attachments,
Library, documents, main settings) and what is not (models, voice packs, diagnostics). Files in
`build/`:

| File | Shows |
|---|---|
| `backup-page-1.9.png` | the page in Settings: create and restore rows, the exclusions note, RTL |
| `backup-create-picker-1.9.png` | the system save sheet in Downloads with the suggested name `sirrak-backup-2026-12-07.sirrakbak` |
| `backup-created-1.9.png` | the result line: 7 files · 5 KB, with the note unchanged |
| `backup-restore-picker-1.9.png` | the open sheet listing the created archive |
| `backup-restore-preview-1.9.png` | the confirm dialog: Sirrak 1.8.0, the date, 7 files (5 KB), and "nothing changes before you confirm" |
| `backup-restored-1.9.png` | the result line 7 files · 5 KB, "main settings were restored", and the close action |
| `backup-history-1.9.png` | after `pm clear`, a cold launch, and the restore: the history holds the five backed-up chats with their excerpts |
| `backup-library-1.9.png` | the same restore leaves the Library without models: the archive carried no weights |
| `backup-dark-restored-1.9.png` | a second cycle with dark mode and 115 % text before the backup: the restored settings are already applied on the result screen |
| `backup-dark-final2-1.9.png` | the same device after close-and-reopen: dark mode, 115 % text and the restored chat with its A-2 measured line |

The archive itself was pulled and read on the host: `manifest.json` plus seven `data/` entries
(`conversations/c-*.json` for five chats, `conversations/index.json`, `rag/single-copy-migration.json`),
each with its size and SHA-256 in the manifest; no model, speech or diagnostics path appears. The
restore test was a real data loss, not a copy: `pm clear` removed all app data (including the two
installed GGUF files), the fresh app opened with onboarding and an empty history, then the backup
file in Downloads was restored and the chats returned with the same ids and the same saved
measurements. `BackupArchiveTest` pins the format and every refusal case with real files.

**Two device behaviours this pass recorded.** (1) DocumentsUI appends `.zip` to the name even when
the suggested name ends in our own `.sirrakbak`; restore validates by content and its picker accepts
any document, so the extra suffix changes nothing. (2) The emulator process exited once between the
two restore cycles; it was restarted with the same flags, the app data persisted, and the pass
resumed from the restored state. Neither is a product defect.

**The 1.9 ACTION_ASSIST entry** is one intent filter on `MainActivity` and one branch in its intake:
the system launches `ACTION_ASSIST` and the app opens a new chat, exactly like the quick-settings
tile. There is no VoiceInteractionService, no session, no recognition service, no overlay and no
role request in the code. On AOSP the assistant role (`ROLE_ASSISTANT`) qualifies a package either
by a voice-interaction service whose metadata says `supportsAssist=true` or by an activity filter
for `ACTION_ASSIST` (`AssistantRoleBehavior`); the activity filter alone is enough, so the smaller
shape was kept after the larger one had been tried. The user's selection in Settings is the grant
and Android shows its own assistant consent screen there. The app never reads the intent's assist
extras (screen text or screenshot), never logs them and never persists them; the handler looks only
at the action. Files in `build/`:

| File | Shows |
|---|---|
| `assist-picker-1.9.png` | Settings → Default digital assistant app, with None and Sirrak listed while the app has only the activity filter |
| `assist-confirm-1.9.png` | Android's own consent dialog when Sirrak is chosen; this is the platform's wording, not Sirrak copy |
| `assist-granted-1.9.png` | Sirrak selected; `cmd role get-role-holders android.app.role.ASSISTANT` returns `app.sirrak` (`build/assist-role-1.9.txt`) |
| `assist-gesture-1.9.png` | the cold assistant gesture (swipe from the bottom corner in gesture navigation) opens a fresh chat |
| `assist-warm-1.9.png` | a warm `ACTION_ASSIST` delivered to the running instance (singleTop) also opens a new chat |
| `build/assist-gesture-log-1.9.txt` | the system's own start record: `START … act=android.intent.action.ASSIST … cmp=app.sirrak/.MainActivity` from SystemUI's uid |
| `build/assist-dumpsys-1.9.txt` | the registered filter in the package dump: `android.intent.action.ASSIST → app.sirrak/.MainActivity` (activity only) |

The gesture pass enabled gesture navigation on the emulator (`com.android.internal.systemui.navbar.gestural`)
and used a diagonal swipe from the bottom-right corner; with the older three-button navigation the
same role is reachable through the launcher's assistant gesture, but the emulator's long-press Home
did not fire it during this pass, so the gesture-navigation path is the recorded one. After
reinstalling the debug APK, the role picker briefly showed the application class name and a
placeholder icon (`app.sirrak.SirrakApplication`); the same picker after a reboot showed "Sirrak"
and the launcher icon. That is PermissionController's label cache, not a manifest defect, and the
evidence above is from the refreshed state.

## 1.8 personas

The five curated seats are plain content records in `app/src/main/assets/content/prompt_presets.json`
(prompt, greeting, three suggested questions, recommended model, localised ar/en). Evidence was taken on
`sirrak36` (720 x 1280, 320 dpi, host GPU) with the debug build; files live in
`build/ux-audit/review-1.8/personas/`:

| File | Shows |
|---|---|
| `personas-1-empty.png` | the persona chips on the first screen (معلّم، باحث، كاتب، مترجم + المزيد) above the promise |
| `personas-7-sheet.png` | the sheet: title, hint, كل seat's description, greeting preview and recommended model; the active seat marked «مختارة» |
| `personas-6-fresh.png` | معلّم applied: chip highlighted, the greeting «أهلًا. سأشرح الفكرة خطوة بخطوة…» on the empty chat |
| `personas-8-researcher.png` | switching to باحث from the sheet: chip and greeting both change |
| `personas-9-font-130.png`, `personas-10-sheet-130.png` | the same screens at `settings put system font_scale 1.3`; names, descriptions and the mixed Arabic/Latin model line wrap without horizontal clipping |
| `personas-ui*.xml` | matching accessibility dumps (chip bounds, sheet rows, greeting node) |

The persisted evidence is the conversation file read back over `run-as`:

```json
{"schemaVersion":2,"id":"c-00567e544276","personaId":"researcher",
 "systemPrompt":"نظّم الإجابة على شكل خلاصة ثم تفاصيل. افصل صراحة بين ما ورد في المصادر وما هو استنتاج أو رأي. …"}
```

The prompt is stored in the transcript (not looked up at request time), so a later edit of the content
asset cannot rewrite what an existing chat was told; the seat id is only the label/greeting handle. A
cold relaunch restored both the seat and its greeting from that file. The precedence matrix is a JVM
test on the shipped layer code: a non-blank conversation prompt (the seat) wins over the app/model
default, a blank or missing one falls back, and generation overrides never replace it;
`ChatStoreConversationsTest` also pins that a hand-edited prompt drops the seat while saving an
unchanged prompt keeps it. A data-level test covers ten mixed-script names (Arabic + Latin + digits)
resolving exactly in both languages.

The one deliberate deviation from the G6 wording: «portable JSON record» is satisfied by the content
schema itself (a localised JSON record with no runtime code, no account and no server), not by a user
import/export screen. docs/17 §8.2 listed local duplicate/edit as optional; it is cut with no founder
request, and no marketplace or avatar surface exists.

The W3 sequence on `sirrak36` was: open the saved turn with LFM2.5 350M loaded → tap
"إعادة المحاولة بنموذج آخر" (`02-picker`: the picker lists only `qwen2.5 0.5b instruct · يناسب جهازك`) →
tap that row (`03-switching`: header shows the new model, the wait line shows "أقرأ سؤالك…") → wait for the
settled answer (`04-after-retry`: byline "النموذج: qwen2.5 0.5b instruct", "إظهار المحاولة السابقة", the
header back on LFM2.5 350M) → tap "إظهار المحاولة السابقة" (`05-previous`: "المحاولة السابقة · LFM2.5 350M"
with the old text) → force-stop and relaunch (`06-reopen`: the same byline and previous-attempt block, read
back from `conversations/<id>.json`, which now stores `modelName` and `previousAttempt`).

The release record in docs/56 §14 names the files that back each W item. A reader can replay the W7 loop with:

```powershell
pwsh -NoProfile -File scripts/reliability-loop.ps1 -Serial emulator-5558 -Minutes 30 -OutDir build\ux-audit\review-1.6\w7
```

The loop keeps its conversation context small (it starts a new chat once the context meter passes 300 tokens):
on this emulator a 0.5B model took over three minutes to prefill an ~800-token conversation, which made a fixed
300 s wait flaky rather than finding a product defect. The model-switch cycle therefore waits up to 420 s for a
finished answer before opening the W3 retry picker, and reads the switch back from the header, the byline and the
settle markers.

## 1.8 T5 tool gate

T5 asks whether the local models can choose and fill Sirrak's three deterministic tools reliably enough
for the 1.9 model-chosen loop. The method, prompt set, scoring rules, raw answers and limits live in
[docs/t5-1.8](t5-1.8/README.md); this section only records what was run where.

- Harness: `app/src/debug/java/app/sirrak/T5EvalActivity.kt` (debug source set only; it cannot start in
  a release APK), loading the model through the shipped `LlamaCppEngine`. 40 Arabic prompts per model,
  greedy decoding, 1024-token context, no grammar constraint, 180 s per-item timeout.
- Subjects on `sirrak36`: Qwen2.5-1.5B-Instruct Q4_K_M (1066 MB, the GGUF the catalogue lists as ready
  to import) and Qwen2.5-0.5B-Instruct Q4_K_M (491 MB, the small model of the 1.6/1.7 evidence sets).
  LFM2.5-350M was excluded after a first pass showed it is a base completion model with no chat
  template (it echoed the prompt); that pass is not counted.
- Result: 1.5B format 26/26 (100%), decision 27/40 (67.5%), 0 allowlist violations; 0.5B format 16/26
  (61.5%), decision 23/40 (57.5%), 0 allowlist violations. **Gate fails** (needs >=90% format, >=70%
  decision on two models): the plan's below-gate branch applies, so 1.9 ships without the
  model-chosen loop and only explicit tool buttons remain.
- Raw answers are committed, not just the summary: `docs/t5-1.8/results/*.json` (device files were
  pulled from `files/t5/` over `run-as`). Reproduce with the commands in the T5 README.

The date prompts are the clearest example of a real semantic limit rather than a parser limit: the 1.5B
model reverses the calendar direction, echoes an input date instead of converting it, or fails on a
month name. A JSON grammar (planned for 1.9) would make those answers well-formed but not correct, which
is why the decision number, not the format number, drives the gate.

## Limits

- One emulator configuration per evidence set, one API level. A layout defect that only appears on a
  narrower phone would not be caught here; the responsive checks in the UI review run at 720 x 1280 and at a
  landscape rotation.
- The emulator's model speed is not representative of any phone; the W7 loop asserts stability and recovery,
  not tokens per second. `sirrak36` renders on the host GPU, so its frame times are not a phone GPU
  measurement either.
- Results are reproducible only with the same AVD image and the density and renderer named above
  (`review36b` additionally needs ADBKeyboard installed for the Arabic input in the W2 captures).
- Persona evidence is render/state evidence, not answer-quality evidence: `sirrak36` has no chat model
  installed in this set, so no persona answer was generated. The prompt that would be sent was verified
  in the saved transcript and in JVM layer tests, not by a model reply.
