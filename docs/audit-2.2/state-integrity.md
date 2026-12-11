# State integrity and truthfulness audit — Sirrak 2.2.0

**Auditor:** state-integrity-and-truthfulness-auditor (Qiyas Council, post-release seat)

**Date:** 2026-12-11, Asia/Baghdad

**Release audited:** Sirrak 2.2.0, versionCode 29, release commit `3de118e`, annotated tag `v2.2.0`.

**Deliverable:** this file only. No source, asset, test, store or policy file was edited; no Gradle, adb, emulator, network or git-mutating command was run. The audit is repository-static; every runtime condition below is a code-path proof or an explicit "not observable from repo", never an observation.

**Scope of the question.** Sirrak persists state that users trust: a download queue, a Media shelf with transcripts, a model store with an engine chip, a backup file, an offline-only switch, two Lab runners. This audit compares, for each such surface, the **persisted truth** with the **truth the UI claims**, and records the window in which they differ. It does not review visual design, copy voice (owned by the copy/claims seat) or performance.

---

## 0. Verdict

| Severity | Count | Meaning (docs/33:62) |
|---|---:|---|
| **P0** | **2** | Breaks or actively misleads on the core promise. Fix before the next build is called done. |
| **P1** | **2** | The user cannot complete or does not discover the main path, or trust breaks. |
| **P2** | **3** | Friction or a copy inaccuracy; no user is blocked. |

**Top three**

1. **P0-1 — The offline-only switch strands the running download as a phantom ACTIVE row and does not stop speech/embedding fetches.** The switch copy promises «يمنع كل طلب شبكة جديد، ويوقف أي تنزيل جارٍ»; the only stop hook calls `ModelDownloader.cancel()` directly, so the queue row stays ACTIVE (with its byte count and Cancel/Pause buttons) while the transfer is dead, queued rows behind it never auto-start, and a speech-model or embedding install in flight keeps issuing remaining file GETs.
2. **P0-2 — Media audio transcripts created before 2.2 are still marked `READY` although the app only stored the first 29.5 s.** 2.2 fixes the code path for new runs; it does not re-read or mark existing transcripts, and there is no coverage/version field to tell. The row says «النص جاهز», the dialog opens a partial text as the whole text, and the assistant indexes it as a full document.
3. **P1-3 — A verified file that fails import is reported as a failed download with no discoverable reason.** The row says «تعذّر التنزيل: خطأ غير متوقع.» and the notification says «لم يكتمل التنزيل… افتح التطبيق لمعرفة السبب» — while the download did complete and the reason the app knows (`import_failed`) is mapped to the generic string. Retry then re-downloads from zero while the row keeps its old ~100 %.

The rest of the queue and backup machinery is substantially more honest than 2.1.0: process-death repair, verification-failure byte reset, stale-installed reconciliation, queue order, result notifications and the engine chip all hold under this read (see §4). The two P0s are not cosmetic: one touches the privacy promise, the other the completeness promise of transcription.

---

## 1. Method, evidence basis and limits

### 1.1 What was read

Repository-static reading of the **tag `v2.2.0`** (release commit `3de118e`, versionCode 29), because that is what shipped. The checkout also contains an **uncommitted 2.2.1 pass** by other agents (git status at audit time listed, among others, `AppComposition.kt`, `LibraryScreen.kt`, `HfPlugin.kt`, `LibraryPlugin.kt`, `LabAudioScreen.kt`, `feature/lab` strings, About privacy string, docs). The pass adds `LibrarySegmentRequest` plumbing (+7 lines in `AppComposition`, +11 in `LibraryScreen`), routes the HF downloads affordance through that request, and moves the Lab "missing speech model" door from the Library to Settings › Voice; it does **not** touch any state machine, queue, transcript, backup or notification code cited below. Citations are therefore **tag line numbers**; a working-tree citation for the two shifted files would be +7 / +11 after the marked insertion points. Where the working tree is actively changing under the pass, the tag is the only stable basis.

The records named in the brief were read first: **docs/33 §2.3** (download/state honesty long tail), **docs/40 B5** (its five remaining items), **docs/40 A3** (fit wording, see §1.2), **docs/67 §3** (download-feedback contract), **docs/71 §5** (audio task and the 29.5 s fix), **docs/69 §10.4** (the defect is in scope; "the shipped Media Library path therefore stores only the first 29.5 s of longer items"). No item below is a re-report of a defect these records already list as fixed; §4 lists the five B5 items and re-verifies them against 2.2 code.

### 1.2 Records consulted

| Record | What it says | Status in 2.2.0 |
|---|---|---|
| docs/33:62 | P0/P1/P2 definitions used above | Applied unchanged. |
| docs/33:83 | P1-15 "retry restarts from zero while showing ~100 %" — a state-honesty defect | Fixed for verification failures (see §4.2); **the same shape survives in the import-failure retry** (P1-3) because the queue retry keeps bytes while the file is gone. |
| docs/33:93 | The download/state-honesty long tail (load error, verifying cancel, unknown size, process death, raw codes…) | The five items docs/40:78 re-fixed are in `DownloadQueue`/`DownloadBridge` and verified here; the rest of the tail was not re-audited. |
| docs/40:28 (A3) | Fit card mixes **download size** with **RAM footprint**; verdict moves with live free RAM | Tracked, not a persisted-state audit item. It remains a visible number-meanings trap on the model card; not re-audited here. |
| docs/40:70,78 (B5) | Download/state honesty batch; five real items remained at the 28 Nov recheck | All five verified fixed in 2.2.0 code (§4.2, §4.5–4.8). |
| docs/67:43-50 | One result per transition; INSTALLED means store import accepted; failure notification says the download did not finish | Holds, with the richness gap P1-3: import failure is not a download failure but the notification says it is. |
| docs/71:27,75,79 | 2.2 routes both Lab and Library Media through the windowed path; "its transcripts no longer stop at 29.5 s" | True **for new runs only**; the record is silent about already-stored transcripts (P0-2). |
| docs/71 §7, docs/60 | Emulator-only evidence; no phone, OCR/Arabic quality unproven | Respected: no phone/thermal/battery claim is made in this report. |
| docs/69:306-311,343-346 | The 29.5 s defect is in scope; fix shared in `:core:speech`; "No file copy is kept" for Lab audio | The shared fix is real; the legacy-data consequence is not covered (P0-2); the no-file fact backs P2-7. |
| docs/59:304-308,338 | A-7 backup: history areas only, versioned format, user owns the file | Holds; the failure copy overclaims safety (P1-4). |

### 1.3 How the "what the user thinks" lines were produced

From the exact shipped strings (Arabic from `values/strings.xml` and the feature modules, read at the tag) and from the control flow that decides when each string is shown. They are **reconstructions of the app's own claim**, not usability-test results; no user was observed. Where a reading could only be confirmed by running a build, the item is in §6 instead of being asserted.

### 1.4 Limits

- **No runtime run.** No build, no adb, no emulator, no phone. All findings are proven from code and resources; the frequency and the exact pixels are not observed.
- **Strings read at the tag resources, not extracted from the compiled APK.** The APK shipped from this tag, so the source of truth is the same, but this audit did not decompile the artifact.
- **No fault injection.** Conditions such as "disk full during restore", "store import throws", "process killed mid-download" are code paths, not executed scenarios.
- **Installed-base data is unknowable from the repo.** Whether any upgrade device actually holds pre-2.2 Media audio records cannot be read from source; P0-2 is conditional on that data existing, and the condition is stated in the finding.
- **Not observable from repo:** real network behaviour of a mid-transfer switch on a specific OEM, real SAF provider failure modes, real free-space thresholds, and any phone-only behaviour. These remain "not observable from repo".

---

## 2. State-truth matrix

Legend: **HONEST** = the displayed claim matches the persisted truth for every state the code can produce; **LIES** = a reachable state disagrees; **FRAGILE** = honest only while a screen stays composed; **TRANSIENT** = divergence bounded to one frame/reconciliation.

| # | Surface | Persisted truth (home) | What the surface shows | Divergence window | Verdict |
|---:|---|---|---|---|---|
| 1 | Active model-download row | `DownloadQueue` snapshot JSON: phase, bytes, interrupted | Library › التنزيلات row, header chip «قيد التنزيل: …», Pause/Cancel | progress writes are coalesced (≤ one tick, honest); a raw downloader cancel leaves phase ACTIVE with no transfer behind it, so the row can lie until restart (P0-1) | **LIES** |
| 2 | Download result notification | queue transition into INSTALLED or FAILED | one silent notification naming the task | accurate for real INSTALLED/FAILED; for `import_failed` it says the download did not finish although it did (P1-3) | **LIES** (P1-3) |
| 3 | Ongoing download notification (4101) | downloader progress flow | system notification with progress | removed when the raw cancel clears progress, while row 1 stays ACTIVE (P0-1) | **LIES** (P0-1) |
| 4 | Engine chip | `EngineStatus` + selected model | distinct label/body for Ready/Loading/Failed/Unloaded | none found: Failed names the failure, Unloaded says «النموذج محدَّد لكنه غير محمّل. حمّله للبدء.» | **HONEST** |
| 5 | Engine failure reason | `EngineStatus.Failed(reason)` | chip + body line | none found (B5 fixed) | **HONEST** |
| 6 | Installed model card | `ModelStore` list | row/card in the library | after a model is deleted, its INSTALLED row can survive one frame until the store-emission `reconcileDownloadRows` removes it (TRANSIENT; the reconcile runs on every model-store emission, and at load before the UI reads the queue) | **TRANSIENT** |
| 7 | Media audio transcript | `MediaRecord.transcriptStatus` + stored text file | «النص جاهز» row; tap opens «نص «…»» | permanent for pre-2.2 records (P0-2); new runs honest | **LIES** (P0-2) |
| 8 | Audio transcript as assistant knowledge | RAG document built from the transcript text | citations/answers | same permanent partial document as row 7 (P0-2) | **LIES** (P0-2) |
| 9 | Media transcript retry | status FAILED → PENDING → READY/FAILED | retry icon only on FAILED, working row | honest | **HONEST** |
| 10 | Lab audio progress | `LabAudioRunner` state (memory) | «الجزء %1$d من %2$d», bar, cancel | honest while the page is composed; leaving or rotating discards it without trace (P2-6) | **FRAGILE** |
| 11 | Lab audio result | editable text in `remember` only | editor + «عدّل النص قبل نسخه أو مشاركته.» + copy/share | never persisted (by design); cancellation copy implies a file would have been saved (P2-7) | **LIES** (copy, P2-7) |
| 12 | Lab OCR result | in-memory result; image not kept | editable text; copy/share; stated limit | none found: image not kept is stated in the page copy (docs/71:54) | **HONEST** |
| 13 | Backup restore outcome | staged + hash-verified, then sequential writes into app-private roots | «تمت الاستعادة: …», or one failure sentence that says «لم يتغيّر شيء» | mid-write failure can leave some targets replaced and settings not applied, while copy says nothing changed (P1-4) | **LIES** (P1-4) |
| 14 | Backup creation outcome | cache zip → SAF document | «أُنشئت النسخة…», or failure sentence | app data is untouched; the chosen document may be partially written before the copy fails (weaker half of P1-4; wording wrong, data claim about app true) | **PARTIAL** |
| 15 | Offline-only switch | `OfflineModeStore` + `AndroidNetworkPolicy` | «غير متصل تمامًا»; «يمنع كل طلب شبكة جديد، ويوقف أي تنزيل جارٍ…» | new requests are refused at the policy seams, but a running model download is cancelled outside the queue, and speech/embedding installs keep fetching remaining files (P0-1) | **LIES** (P0-1) |
| 16 | QUEUED row auto-start | persisted QUEUED + memory-only metered consent | «سيبدأ تلقائيًا بعد انتهاء التنزيل الحالي.» | holds forever when the link is metered and consent is absent; the row names no gate (P2-5) | **LIES** (P2-5) |
| 17 | Process-death interrupted row | ACTIVE repaired to PAUSED + `interrupted=true`, bytes kept | «توقّف بسبب إغلاق التطبيق؛ يمكنك المتابعة من حيث توقّف.» | honest from the queue's own facts; after a P0-1 phantom row it misattributes the cause, and the kept byte count may no longer match any partial file | **HONEST / LIES via P0-1** |
| 18 | Verification-failure row | FAILED with bytes read from disk (0 after `.part` deletion) | 0 % and the specific reason (e.g. «الملف تالف (بصمة SHA-256 مختلفة).») | none found (P1-15 fixed) | **HONEST** |
| 19 | Queue order vs execution | same comparator in `DownloadQueue.tasks()` and `DownloadBridge.pump()` | row order | none found | **HONEST** |
| 20 | Unknown-size row | `sizeBytes <= 0` | «الحجم غير معروف بعد · N بايت» + indeterminate bar | no invented 0 %; none found | **HONEST** |
| 21 | Corrupt queue | load problems codes | one warning row + clear action | files untouched; warning persists across recomposition | **HONEST** |
| 22 | HF "show downloads" shortcut | page registry | row present only with a real page | no dead doorway in the shipped composition (`downloadsPageAvailable` false); post-tag pass changes the route, not the truth claim | **HONEST** |
| 23 | Backup settings restore | settings applied only after files | «استُعيدت الإعدادات الأساسية.» only when `settingsApplied` | honest on success; on failure settings stay old while some files may be new (P1-4 mixed state) | **HONEST / PARTIAL via P1-4** |

**Tally:** 23 surfaces; 9 honest (4, 5, 9, 12, 18, 19, 20, 21, 22), 2 transient/fragile (6, 10) and 12 that diverge in some degree (1, 2, 3, 7, 8, 11, 13, 15, 16 are outright LIES; 14 is PARTIAL; 17 and 23 are mixed). Three distinct root causes carry them: P0-1, P0-2, and the group P1-3/P1-4/P2-5/P2-7. The matrix is the primary artefact; findings below explain and fix the divergences.

---

## 3. Findings

Each finding is ordered as the brief requires: **what the user sees → what the user thinks (worst honest interpretation) → good or bad → smallest honest fix**. Ranked P0 → P2.

### 3.1 P0-1 — The offline-only switch leaves a phantom ACTIVE download and keeps fetching installs

**Severity:** P0 · **Disposition:** fix-now

**Evidence.**
- The promise, shipped in the Settings privacy group: `feature/privacy/src/main/res/values/strings.xml:6` «غير متصل تمامًا», `:8` «يمنع كل طلب شبكة جديد، ويوقف أي تنزيل جارٍ. التطبيق يعمل كاملاً دون إنترنت.», and the network note `:17`. The switch writes the store and only then calls the host: `feature/privacy/src/main/java/app/sirrak/feature/privacy/PrivacySection.kt:43-54`.
- The **only** host action: `AppComposition.kt:488-496` — `onOfflineEnabled = { runCatching { context.service(ModelDownloader::class.java).cancel() } }`. Nothing tells `DownloadBridge`, the speech installer or the embedding acquirer.
- What that raw cancel does: `Downloads.kt:243-250` — increments `runId`, cancels the job, **deletes the `.part` file**, sets `_progress = null`. It is the legacy onboarding path's cancel, not the queue's.
- The bridge cannot hear it: its collector ignores null progress (`DownloadBridge.kt:141-149`), and `handleProgress` has no cancel signal — INSTALLED/IDLE are explicitly not row transitions (`:500-547`). The persisted row therefore stays **ACTIVE** in `DownloadQueue` (one ACTIVE invariant, `DownloadQueue.kt:329-343`).
- Consequences in the same process: `pump()` returns WAITING while `queue.active() != null` (`DownloadBridge.kt:320-350`), so **queued rows behind it never start**; `DownloadService` stops its foreground notification when progress becomes null while the row remains (`DownloadService.kt:89-105`), so the system notification disappears but the row and header chip keep showing «قيد التنزيل: …» (`LibraryScreen.kt:501-509`, `ActiveDownloadChip` `:1164-1166`).
- The byte count is now a second lie. Nothing resets the row; on the next process start `load()` repairs ACTIVE→PAUSED with bytes intact and `interrupted=true` (`DownloadBridge.kt:181-195`, `DownloadQueue.kt:373-375`). Resume keeps those bytes (`DownloadQueue.kt:334-343`), while the staging file no longer exists, so the transfer restarts at zero (`Downloads.kt:380-398` resume offset logic) and the row only moves when new bytes pass the stale value — `updateProgress` never rewinds (`DownloadQueue.kt:350-360`). The row can show 60 % while nothing close to 60 % of this run exists.
- Speech installs are not stopped at all. `AppSpeechModelInstaller.execute` checks the offline flag **once**, before the file loop (`SpeechAcquisitionServices.kt:254-268`), then loops files and calls `fetchToFile` per file (`:270-307`); that helper has no policy recheck (`:450-484`). A multi-file Whisper install keeps issuing the remaining GETs after the switch. The embedding acquirer is the same shape: offline checked per file at download start (`EmbeddingAcquisition.kt:84-110`), no mid-transfer recheck. Both expose `cancel()` already (`SpeechAcquisitionServices.kt:249-252`, `EmbeddingAcquisition.kt:325-328`).
- New requests are genuinely blocked at the policy seams (`AndroidNetworkPolicy.blockedReason`, `HfAccessPolicy`, `HfClient` per-call policy, model downloader check `Downloads.kt:296`). The switch's first sentence and the HF/browse sentences hold; the **"stops any running download" sentence does not**, and the queue state is stranded.

**What the user sees.** They start a model download (or a speech model install), watch the chip count up, then open Settings › Privacy and turn on «غير متصل تمامًا». The header chip still says «قيد التنزيل: Qwen… · 42 %», the row still shows progress with Pause/Cancel, and the system notification vanishes. A second file they had queued keeps saying «سيبدأ تلقائيًا بعد انتهاء التنزيل الحالي.» while nothing runs. If they close and reopen the app, the row becomes «توقّف بسبب إغلاق التطبيق؛ يمكنك المتابعة من حيث توقّف.» at the same 42 %; tapping Resume appears to work but the bar sits at 42 % for a long time (in fact the file restarts at 0).

**What the user thinks (worst honest interpretation).** "The switch did not do what it says — the app is still downloading, or it says it is while nothing happens." Or, from the privacy promise: "I asked for fully offline and it kept using the network." The stranded row reinforces "the app is broken or frozen"; the restart note supplies the wrong cause ("the app was closed", not "the offline switch killed it"), and the unchanged percentage suggests a resume that is not happening.

**Good or bad.** Bad. This is the one control whose entire purpose is a truthful promise about the network; its own copy says it stops a running transfer, and three independent facts (row phase, byte count after resume, continued file GETs) can each misstate something about it. The fix is small and local because every piece already exists: the bridge has `cancel(id)`, the installers have `cancel()`, and the queue has a zero-byte CANCELLED transition.

**Smallest honest fix.**
1. Replace the raw downloader cancel in the host hook with one host action, e.g. `downloadBridge.cancelActiveForOffline()`: under the bridge lock, cancel the ACTIVE row through the queue (CANCELLED with `downloadedBytes = 0`, exactly `DownloadQueue.kt:464-471` semantics) and call `port.cancel()`, which also clears tokens and pumps the next row. Keep the raw `ModelDownloader.cancel()` for the onboarding direct download, which has no queue row.
2. In the same host hook, call `SpeechModelInstaller.cancel()` and `EmbeddingAcquirer.cancel()` (both in the container) so a running install stops instead of issuing the remaining GETs.
3. Make the bridge refuse automatic and explicit starts while offline: `pump()` and `startWithOutcome` should consult `OfflineModeStore` before `port.start`, leaving rows QUEUED (visible, honest) or failing them with `offline_mode` — one rule, not three. The downloader's own policy check then becomes the second line of defence.
4. Harden the byte count for the restart path: when a queue row is resumed/repaired and its `downloadedBytes > 0` but the staging `.part` is absent, report 0 (or reset the row at repair time). This also removes the residual "stuck at old %" class in the offline path and after an import failure retry (P1-3).
5. Add one honest string for the row, e.g. a CANCELLED reason «أُوقف لأن التطبيق في وضع عدم الاتصال؛ لم يبقَ ملف جزئي.», and use it in the row and (optionally) in the chip instead of pretending a transfer continues.

**Why P0.** The claim is the app's core privacy claim, the divergence is user-visible in the main download flow, and the state left behind is actively wrong (ACTIVE with bytes) rather than merely stale copy.

---

### 3.2 P0-2 — Pre-2.2 Media transcripts are still `READY` although only the first 29.5 s were stored

**Severity:** P0 · **Disposition:** fix-now (conditional on pre-2.2 records existing; the code path is unconditional)

**Evidence.**
- The defect and the fix: docs/69:306-311 — "the pinned sherpa-onnx 2.0.1 AAR truncates every recogniser call at 29.5 s; the shipped Media Library path therefore stores only the first 29.5 s of longer items." docs/71:27 says the Library's Media transcription used the truncating call directly, so a 2-minute recording produced a 29.5-second transcript; docs/71:75 and :79 say the shared windowed path now carries the Library fix. All three statements are about **the call**, not about **stored transcripts**, and none mentions a migration or a coverage marker (docs/71 §10's deferred list at :136-142 has none).
- The record model has no coverage or version field: `MediaModels.kt:38-47` (status enum), `:83-99` (`MediaRecord`: status, failure text, file, access, retention — no coverage/transcript-version). The index schema version is written as 1 and never used to distinguish transcript semantics: `MediaStore.kt:247-258` (`SnapshotDto(version=1)`), `:319-330` (`SCHEMA_VERSION=1`), `:162-172` (read ignores `version`), `:347-349` (unknown status falls back to NOT_APPLICABLE — but `READY` is known).
- `READY` is produced only after `transcribeStored` wrote a transcript, with no length/coverage check: `MediaLibrary.kt:398-448`. Reading is gated on READY only: `:223-230`. The UI treats READY as complete: row click opens the dialog only for READY (`MediaLibrarySection.kt:515-525`), the dialog loads `transcriptText` (`:476`), and the status line for READY is «النص جاهز» (`:867-869`; `media_strings.xml:70`). The retry action exists only for FAILED (`MediaLibrarySection.kt:528-537`); a READY row has no re-transcribe path.
- The assistant inherits the partial text as full knowledge: an audio transcript is indexed as one text/plain document when `shouldIndex` says READY (`MediaLibrary.kt:470-497`, `MediaPolicy.kt:78-84`), so retrieval cites it without any coverage caveat. P0-2 therefore also affects answers, not only the shelf.
- Nothing in 2.2 rewrites old records: no migration code exists in `MediaStore`/`MediaLibrary` (the only transcript writer is `transcribeStored`, reached by explicit retry for FAILED, or import).
- The release record itself is honest that 2.1.0 shipped the truncation (docs/71:27) and that 2.2 fixes it (docs/71:79), so the gap is purely that the **already-stored data** keeps the old, now-false status.

**What the user sees.** On a device that used Media audio before 2.2 (a 2-minute voice note, a 9-minute recording), after the upgrade the Media shelf shows the item with «النص جاهز». Tapping it opens «نص «recording.m4a»» containing only the first ~29.5 s — often a sentence fragment — with no ellipsis, no length cue, no warning. There is no retry icon (that is FAILED-only) and no way to re-run from the row; the assistant may cite that fragment as the recording's content.

**What the user thinks (worst honest interpretation).** "The transcript is ready — this is everything it said." Or: "the recording was short / the app lost the rest." Both are wrong; the text simply stops at the old AAR ceiling, and the UI has no vocabulary for "ready but partial".

**Good or bad.** Bad and permanent for the affected records: a status that was correct under 2.1.0's limitation becomes a false claim after the limitation is fixed. It is invisible (a truncated transcript reads like a short one), and it contaminates RAG answers. The fix does not need a database migration: the codebase already reads JSON with `ignoreUnknownKeys = true` (`MediaStore.kt:51-55`), so an optional field with a default can be added without touching old files.

**Smallest honest fix.**
1. Add an optional transcript-coverage marker to `MediaRecord` (e.g. `transcriptCoverage: FULL | UNKNOWN`, default `UNKNOWN` on decode). Absent in old JSON → decodes to UNKNOWN; every new successful transcription writes FULL. Keep the store version at 1: this is an additive defaulted field, the same class docs/40:76 already says needs no migration.
2. In the shelf, render the difference: READY + UNKNOWN gets a warning line under «النص جاهز» («نص قديم قد لا يغطي الملف كاملًا») and an action «إعادة التحويل» that calls the existing `retryTranscription(record.id)` (`MediaLibrary.kt:211-225`), which already sets PENDING and runs the windowed path. After it succeeds the row becomes READY + FULL and the warning disappears. FAILED + retry keeps working as today.
3. Before re-indexing a re-transcribed record, remove the old RAG document: `indexIfAllowed` writes a new id but does not remove the previous one (`MediaLibrary.kt:462-469`); the removal pattern already exists for DENIED (`:233-243`). Without this, the old truncated text stays retrievable under a dead id.
4. Do not silently re-transcribe in the background: re-encoding can be long and private; an explicit action matches the app's consent style. A one-line note in the Media empty/footer copy is enough.

**Why P0.** "النص جاهز" is a completion claim about a user's own file; for a whole upgrade cohort it is false, unfixable from the UI, and it propagates into assistant answers. The condition (pre-2.2 records) should be named in the fix and in the release note; it does not lower the severity of the code fact, which is that the app cannot tell a full transcript from a truncated one.

---

### 3.3 P1-3 — An import failure is shown as a failed download, with a generic reason and a restart-at-100 % retry

**Severity:** P1 · **Disposition:** fix-now

**Evidence.**
- The adoption path imports the verified file; on any store failure it sets the event code `import_failed`, deletes the verified file, clears the downloader snapshot, and marks the queue row FAILED: `ModelAdoptionCoordinator.kt:50-74` (esp. `:58-62`, `:65-73`). The bytes were downloaded and verified before this point (`Downloads.kt:404-421`).
- The queue turns that into FAILED and pumps the next row: `DownloadBridge.kt:483-493` → `DownloadQueue.kt:395-419`. Because no byte count is passed, the row **keeps** its recorded bytes (typically 100 %).
- The row text is «تعذّر التنزيل: %1$s» (`strings.xml:374`) with the reason from `downloadReasonLabel` (`LibraryScreen.kt:1658-1673`), whose map has no `import_failed` entry and falls through to `download_reason_generic` «خطأ غير متوقع.» (`LibraryScreen.kt:1868-1883`, `strings.xml:397`).
- The result notification is chosen purely from the queue phase: FAILED after an attempted phase posts the failure variant (`DownloadResultsNotifier.kt:73-88`), whose copy is «لم يكتمل التنزيل» and «لم يكتمل تنزيل %1$s. افتح التطبيق لمعرفة السبب وإعادة المحاولة.» (`DownloadNotifications.kt:128-136`, `strings.xml:285-286`). The download *did* complete; only the import failed.
- Retry is not honest either: `retry` re-queues keeping bytes (`DownloadQueue.kt:421-423`), the start keeps bytes (`:334-343`), `updateProgress` never rewinds (`:350-360`), and the staging file was deleted by the coordinator, so the transfer restarts at zero while the row holds the old 100 %. This is exactly the P1-15 shape docs/33:83 declared fixed for verification failures, surviving in the import path.

**What the user sees.** The download reaches 100 % / verification, then the row turns red: «تعذّر التنزيل: خطأ غير متوقع.», and a silent notification says «لم يكتمل التنزيل — افتح التطبيق لمعرفة السبب». They open the app and the reason is the generic sentence; retry starts a full re-download while the row sits at 100 % and the speed line counts real bytes.

**What the user thinks (worst honest interpretation).** "The download failed — the network or the server is broken, and the app does not know why." Or: "Retry is stuck at 100 %, so it is not really retrying." The truth — the bytes reached the device and the install step rejected them — is unavailable, so the one action that might help (free space, remove a conflicting model, pick a different file) cannot be chosen.

**Good or bad.** Bad: mislabels the failing stage, offers no actionable reason, and the retry contradicts the bar. The failure itself is rare (the file passed checksum and GGUF validation), but the code path is explicit and its message is the only feedback a user gets.

**Smallest honest fix.**
1. Give `markFailed` a byte parameter (or clear bytes when the staged file was deleted) and call `markFailed(id, "import_failed", downloadedBytes = 0)` in `ModelAdoptionCoordinator`. The row then shows 0 % from the start of the retry — the same P1-15 rule that verification failures already follow.
2. Map `import_failed` in `downloadReasonLabel` to its own sentence, e.g. «اكتمل التنزيل لكن تعذّر تثبيت الملف. تحقّق من المساحة أو أعد المحاولة.», and add the same code to the notification decision (a distinct title/text: «تم تنزيل الملف لكن لم يُثبَّت», opening the row). The decision function already isolates the mapping in one place (`DownloadResultsNotifier.downloadResultFor`).
3. Optionally rename the row action for this code from «إعادة المحاولة» to «إعادة التنزيل», because that is what it does.

**Why P1.** The user cannot discover the real stage or the real remedy, and the retry indication is actively wrong; the data itself is not corrupted by it.

---

### 3.4 P1-4 — A failed restore says «لم يتغيّر شيء» although it can leave the library partly overwritten

**Severity:** P1 · **Disposition:** fix-now for the copy + free-space preflight; **needs-design** for rollback

**Evidence.**
- Restore is two-phase: extract every entry into staging and verify size + SHA-256 **before** any write (`BackupArchive.kt:321-358`), then `moveIntoPlace` copies entries one by one into the app-private roots (`:360-391`). `moveIntoPlace` creates parent dirs, writes each target with `outputStream()` (truncating an existing file at the same path), throws `WRITE_FAILED` on the first failure, and has **no rollback and no free-space preflight** (`:360-391`). `AndroidBackupService.restoreBackup` only applies settings after the archive returns; on throw it skips them and keeps whatever the loop already wrote (`AndroidBackupService.kt:75-93`).
- The failure text is decided by `failureMessage`, whose own comment states "every sentence says nothing changed" (`BackupPlugin.kt:259-271`): WRITE_FAILED → `backup_write_failed` «تعذّرت الكتابة في المكان المختار؛ لم يتغيّر شيء.» (`strings.xml:511`); anything unclassified → `backup_failed` «تعذّر إكمال العملية؛ لم يتغيّر شيء.» (`:512`). For a restore there is no "chosen place" for the app data; the wording only fits creation.
- The pre-restore dialog promises only "nothing changes before you confirm" (`backup_preview_body`, `strings.xml:503`), which is true; the post-failure sentence reuses that absoluteness for the write phase, where it is not.
- Creation shares the sharp edge more weakly: the archive is built in cache then copied to the SAF document (`AndroidBackupService.kt:43-63`); a copy failure can leave a partial target document while the app data is indeed untouched (`backup_failed` is then true about app history, false about the user's file).

**What the user sees.** They restore a backup on a device with little free space (or a storage path that fails mid-way). The page shows one of the two «لم يتغيّر شيء» sentences. Some conversations/documents/attachments from the backup are already on the shelf, some old files with the same ids were overwritten by restored versions, the settings are still the old ones, and the restart prompt (shown only on success, `BackupPlugin.kt:200-215`) never appears.

**What the user thinks (worst honest interpretation).** "Nothing changed, so I can simply retry / the restore did not work." If they retry, the same partial overwrite can repeat; if they had edited a conversation after the backup, its earlier version may already be gone. The phrase "تعذّرت الكتابة في المكان المختار" tells them a place was chosen for writing, which is the backup file, not the library.

**Good or bad.** Bad: the app's only recovery feature makes a stronger safety claim than it can keep in the write phase. The impact is a partial merge, not total corruption (old files not in the backup stay; settings stay old), but "nothing changed" is exactly the sentence a cautious user acts on.

**Smallest honest fix.**
1. Split the copy by direction: restore failures say the restore stopped and may have partially applied, e.g. «أُوقفت الاستعادة بعد كتابة جزء من العناصر؛ قد تكون بعض المحادثات أو الملفات تغيّرت. لا تُعِد المحاولة قبل التحقّق من المساحة.»; creation failures keep «لم يتغيّر شيء» (about app history) with a note that an incomplete backup file may remain.
2. Free-space preflight before `moveIntoPlace`: compare manifest total + margin with `filesDir.usableSpace` and refuse with one sentence before the first write. Cheap, removes the most likely trigger.
3. Reduce the truncated-existing-file window: write each target to a sibling temp and rename over the target (the app already uses atomic temp+move for its own stores, `QueueFileStore.kt:31-61`), so a mid-copy failure leaves the old file intact rather than half-written.
4. Rollback/journal for a true all-or-nothing restore is a design item: staging is verified, but a write journal plus a startup repair step is needed. Do not claim it in copy until it exists.

**Why P1.** Restore is the recovery path; a false "nothing changed" can turn one failed attempt into a mixed library the user does not know to inspect.

---

### 3.5 P2-5 — Queue rows promise an automatic start where the network gate will hold forever

**Severity:** P2 · **Disposition:** fix-now (small copy + one exposed flag)

**Evidence.**
- `pump()` starts the head QUEUED row only when the port is unmetered or the in-memory `meteredConsent` holds; otherwise it returns WAITING (`DownloadBridge.kt:310-350`). Consent is memory-only on purpose and is dropped when the queue drains, on pause/cancel/remove, and on process restart (`:122-130`, `:317-318`).
- The QUEUED row has one body regardless of the gate: `ProgressLine(library_download_queued_detail)` (`LibraryScreen.kt:1583-1590`), «سيبدأ تلقائيًا بعد انتهاء التنزيل الحالي.» (`strings.xml:381`). The busy snackbar makes the same promise («…وسيبدأ تلقائيًا بعد انتهائه.», `:380`). The segment note adds «تُتابع الملفات من حيث توقفت بعد عودة التطبيق.» (`:377`, rendered at `LibraryScreen.kt:1070`).
- When the gate holds, there is no per-row state and no banner: the only metered surface is the consent dialog, and it is shown only when the user explicitly starts (`LibraryScreen.kt:694-710`; `library_metered_cancel` «انتظر Wi-Fi», `strings.xml:424-427`). A row queued on Wi-Fi and then carried onto mobile data sits at that copy silently; `onNetworkAvailable` can resume it later, but nothing says it is waiting.
- The process-death sentence is additionally over-broad: after a kill, ACTIVE rows are repaired to PAUSED with `interrupted=true` and deliberately **not** started until a tap (`DownloadBridge.kt:181-195`, docs/31/B5 rationale in the comment). The note's "files continue from where they stopped after the app returns" holds for a backgrounded live process (foreground service) but not for those rows.

**What the user sees.** On Wi-Fi they queue two models. They leave Wi-Fi. The first transfer fails or finishes, and the second row keeps saying «سيبدأ تلقائيًا بعد انتهاء التنزيل الحالي.» for hours; no progress, no Wi-Fi badge, no explanation. After a process kill, the paused row keeps «توقّف بسبب إغلاق التطبيق…» and the footer still implies the app resumes them by itself.

**What the user thinks (worst honest interpretation).** "The queue is broken / the app forgot my download", or conversely "it will start by itself and may spend my mobile data" — both plausible readings of the same sentence, and neither is what happens (it waits, silently, and only a tap can move it on mobile data).

**Good or bad.** Mostly copy and one missing state flag: no data is spent, and an explicit Start re-asks the honest consent dialog. It still breaks trust in the queue's self-description.

**Smallest honest fix.** Expose the gate on the row (`DownloadTask` + `waitingFor = WIFI` when QUEUED, metered and no consent) and branch the body: metered-waiting says «بانتظار Wi-Fi. لن يبدأ تلقائيًا على بيانات الجوال.» (with the existing Start button re-asking), otherwise keep the current sentence. Trim the footer note to say process-killed rows resume with one tap. No new persistence; the flag derives from the same data `pump()` reads.

---

### 3.6 P2-6 — The Lab long-audio run and result live and die with the page composition

**Severity:** P2 · **Disposition:** needs-design

**Evidence.**
- The runner, file URI, editable text and job are all page state: `LabAudioScreen.kt:63-64` (`rememberCoroutineScope`, `remember(service){ LabAudioRunner(service) }`), `:69-71` (URI and editor text in `remember`), `:84-96` (start/cancel launched in that scope), with no `rememberSaveable` anywhere in `feature/lab` (verified by search at the tag). The state machine itself returns `Cancelled` on `CancellationException` and rethrows (`LabAudioRunner.kt:34-65`), which only matters if the screen still exists to show it.
- Pages live inside the shell's destination content and are replaced when the page pops: `Shell.kt:125-141`, `SirrakApp.kt:63-77`. The activity declares no `configChanges` and no orientation lock (`AndroidManifest.xml:52-56`), so rotation recreates the activity and the composition.
- The page shows progress «الجزء %1$d من %2$d» and a determinate bar (`LabAudioScreen.kt:170-193`; string `feature/lab/src/main/res/values/strings.xml:52`), but never warns that leaving or rotating ends the run. Only the explicit Cancel creates the Cancelled state and its copy (`:222-235`, `:55`); a composition dispose just kills the job.

**What the user sees.** They start a 9-minute recording (2.2's own measured case: 28 parts, ~232 s). Four parts in, they press Back to check the Library or rotate the phone. The page closes; returning to the Lab shows the idle picker with the file re-selectable — and no message, no result, no "cancelled". If they rotate, the same reset happens mid-run.

**What the user thinks (worst honest interpretation).** "The app silently dropped my work" or "it crashed"; the run was long enough that the loss is felt, and there is no sentence to explain it.

**Good or bad.** Bad but bounded: nothing persisted is corrupted, the user can re-pick the file, and the audio task is explicitly a foreground, page-level task. Still, 2.2's own restrictions (10 minutes) make long runs the normal case, so page-bound lifetime is a design mismatch rather than an edge.

**Smallest honest fix.** Prefer hoisting the runner and its job to the host/plugin app graph (the same pattern as `AppSpeechModelInstaller`, whose comment explicitly keeps installs alive across page leaves, `SpeechAcquisitionServices.kt:196-201`), with the page observing state; then a back/rotate keeps working and a notification can report completion. If that is too large for the next build, the smallest honest step is a confirmation before leaving while Working («سيُلغى التحويل إذا غادرت الصفحة. هل تريد المتابعة؟») plus `rememberSaveable` for the done text, and a one-line note under the start button that the task does not continue in the background. The OCR page has the same composition-bound pattern (`LabOcrScreen.kt:58-83`), but its tasks are short; fix the shared pattern once if the host-owned route is chosen.

---

### 3.7 P2-7 — The cancellation copy implies a successful conversion saves a file, but the Lab never saves a result

**Severity:** P2 · **Disposition:** fix-now (copy only)

**Evidence.**
- Cancelled state copy: `feature/lab/src/main/res/values/strings.xml:55` «أُلغي التحويل. لم يُحفظ أي ملف.», shown at `LabAudioScreen.kt:222-235`. The success state offers an editable field, copy/share and «ملف آخر» (`:195-205`) and the note «عدّل النص قبل نسخه أو مشاركته.» (`:59`). There is no save action anywhere in the page.
- The design is explicit that no file is kept: docs/69:343 "No file copy is kept", and the OCR table says the image "is not kept after the task" (docs/71:54). The record's state model has no "saved" state (docs/71:39).

**What the user sees.** They cancel a long transcription and read «لم يُحفظ أي ملف». Later, after a successful run, they look for the saved file — in Downloads, in the Library, on the device — and find nothing; the text exists only in the editor and on the clipboard if they tapped copy.

**What the user thinks (worst honest interpretation).** "If it had finished, a file would exist somewhere; the app lost it / saved it somewhere I cannot find." The cancellation sentence defines the normal outcome as "a file is saved", so the absence after success reads as a defect.

**Good or bad.** Bad copy, no data lie: the app is honest about not saving but the sentence's baseline is wrong. Cheap to fix and worth doing before the next Lab touch.

**Smallest honest fix.** Reword the cancellation to what is actually true — e.g. «أُلغي التحويل قبل أن يكتمل النص؛ لم يُنشأ نص.», shown after the user's own tap OR the page-bound cancellation (if P2-6's warning is added) — and make the done note explicit: «انسخ النص أو شاركه إن أردت الاحتفاظ به؛ لا يُحفظ في التطبيق.» A real "save as .txt" action is a feature, not a truth fix; if added later, the cancellation sentence can return to its current shape.

---

## 4. Re-checked: earlier honesty fixes that still hold

These are the items docs/40:78 listed as remaining (or earlier audits closed) — re-verified against 2.2 code so they are not re-reported.

1. **Process death never shows a running transfer.** Load repairs ACTIVE→PAUSED with `interrupted=true` and bytes intact, without starting it; only a tap resumes (`DownloadBridge.kt:168-195`; `DownloadQueue.markInterrupted` `:373-375`). The repair needs a successful snapshot write; a failed write leaves the in-memory PAUSED row and the next write retries (same file, :175-179).
2. **Verification failure does not keep a stale 100 %.** The downloader deletes `.part` and estimates bytes from what exists (0) on checksum/size/GGUF failure (`Downloads.kt:404-421`, `:453-464`), and the bridge records exactly those bytes (`DownloadBridge.kt:526-539`). Copy for checksum is specific (`strings.xml:394`). This is the P1-15 fix.
3. **Result notifications are one-per-transition and seeded on load.** The notifier seeds the first emission and only announces transitions from attempted phases (`DownloadResultsNotifier.kt:39-59`, `:66-88`), matching docs/67:43-50. A loaded history row does not alert.
4. **INSTALLED means the store accepted the file.** Only the adoption coordinator's success calls `markInstalled` (`ModelAdoptionCoordinator.kt:58-74`); the bridge's markInstalled is the only writer (`DownloadBridge.kt:455-469`). "Done before usable" is not a defect in this path (the import-failure *labeling* is P1-3).
5. **Stale installed row cannot survive a model deletion.** `reconcileInstalled` runs after load and on every model-store emission (`AppComposition.kt:298-314`; `DownloadBridge.kt:471-481`), so an INSTALLED row is a reference checked against the store.
6. **Engine chip states are distinct and do not name an unusable model as ready.** Ready / Loading / Failed / Unloaded map to different labels and bodies; Unloaded keeps the chosen name and says «النموذج محدَّد لكنه غير محمّل. حمّله للبدء.» (`Panels.kt:64-123`, `strings.xml:462`). This was the B5 "engine load failure hides its reason" item — the Failed body now carries it (`Panels.kt:199-238`).
7. **Displayed queue order is the execution order.** `DownloadQueue.tasks()` sorts by `phaseRank` then `createdAt` (`DownloadQueue.kt:288-289`, phase rank :582) and `pump()` starts `tasks().first { QUEUED }` (`DownloadBridge.kt:320-330`). Same source, no re-implementation.
8. **Unknown total size does not print 0 %.** The row branches on `sizeBytes <= 0`, shows an indeterminate bar and «الحجم غير معروف بعد · N بايت» (`LibraryScreen.kt:1600-1617`; `strings.xml:447`) — B5 item, verified.
9. **A verifying row can be cancelled.** The VERIFYING branch keeps the cancel action (`LibraryScreen.kt:1646-1656`) — B5 item, verified.
10. **A corrupt queue is not rendered as "no downloads".** Load problems are surfaced as `restoreProblems` and a warning row with a clear action; files on disk are untouched (`DownloadBridge.kt:181-201`, `:352-363`; docs/40:78).
11. **Restore verifies every byte before writing.** Extraction + size + SHA-256 happen entirely in staging; a hash mismatch refuses before any target write (`BackupArchive.kt:321-358`). This is why the "nothing changed" family is *true* for invalid/newer/unsafe/too-large/hash-mismatch — only the write-phase failure class (P1-4) breaks it.
12. **Lab OCR does not pretend to keep the image.** The page copy states the limit and the image is not stored (`docs/71:54`; `LabOcrScreen.kt:58-83`), and the OCR limits string is explicit (`feature/lab/.../strings.xml:12`).

---

## 5. Unproven here — the device and fault-injection list

Nothing below was executed; each is a code path that needs a runtime repro before it can be called observed. Ordered by user impact.

1. **Offline switch during an active model download** (P0-1): start a download, flip the switch, screenshot chip/row/notification, tap Pause/Resume, kill and relaunch, screenshot the byte count. Confirms the phantom ACTIVE row and the stale percentage.
2. **Offline switch during a multi-file speech install** (P0-1): install a Whisper model from Settings › Voice, flip mid-install, watch the per-file progress; a network monitor (device-side) shows whether remaining GETs finish. Same for an embedding install.
3. **Upgrade with pre-2.2 Media audio** (P0-2): take a 2.1.x device (or restore its `media` store) with a >29.5 s transcript, upgrade to 2.2.0, open the row, compare the dialog text to the recording length; check the assistant cites only the fragment. This is the only way to establish whether real user data is affected.
4. **Import failure** (P1-3): force `store.importFile` to fail (fault-injected store, or fill the target storage) after a verified download; capture row, notification and retry percentage.
5. **Restore with insufficient space / failing target** (P1-4): restore a backup on a device with less free space than the manifest total; capture the failure sentence, then inspect whether some files changed and settings did not.
6. **Metered wait with a queued row** (P2-5): queue two downloads on Wi-Fi, move to mobile data, let the first finish; capture the second row's copy and whether any Wi-Fi badge appears.
7. **Rotation or Back during a long Lab run** (P2-6): 9-minute fixture, rotate/back mid-run, return; capture the state and copy.

**Not observable from repo (and not asserted as findings):** how often these conditions occur in the installed base; real SAF provider failure semantics; real free-space numbers; OEM background/foreground service behaviour; any physical-phone, thermal, battery or real-camera behaviour. Those remain outside this audit, as they were outside docs/71's claims.

---

## 6. Disposition summary

| Finding | Severity | Root cause | Disposition | Smallest change |
|---|---|---|---|---|
| P0-1 offline switch strands queue + keeps installs fetching | P0 | host hook bypasses the queue; bridge has no stop-for-offline path; byte count survives file deletion | fix-now | bridge cancel-for-offline + cancel installers + pump offline gate + byte reset on missing part |
| P0-2 legacy transcripts READY though partial | P0 | no coverage/version marker; READY is the only read gate; no re-transcribe path for READY | fix-now | optional coverage field (default UNKNOWN), badge + re-transcribe action, reindex old doc removal |
| P1-3 import failure presented as download failure | P1 | `import_failed` unmapped; markFailed keeps bytes; notification is phase-only | fix-now | distinct reason string + notification variant + zero bytes on import failure |
| P1-4 restore failure says nothing changed | P1 | sequential non-atomic write phase, no rollback/preflight; one absolute failure copy for every stage | fix-now (copy + preflight); needs-design (rollback) | restore-specific copy + free-space preflight + temp-file replacements; journal later |
| P2-5 queued copy promises auto-start across a metered gate | P2 | gate state is not on the row; one queued copy | fix-now | expose `waitingFor` and branch the row copy; trim footer promise |
| P2-6 Lab run dies with the page | P2 | runner/job in page composition | needs-design (cheap guard now) | host-owned runner or leave-confirmation + saveable text |
| P2-7 cancellation copy implies a saved file | P2 | copy baseline wrong; no save action exists | fix-now | reword cancellation and done note |

**Overall.** The persisted state machines are sound where 2.2 invested: single-slot queue, ACTIVE repair, honest verification failures, adoption-gated INSTALLED, staged backup verification, and an engine chip that distinguishes four states. The two P0s are both edges the release record's own honesty made visible but did not close: the offline switch is a host action that stops the wrong layer, and the 29.5 s fix repaired the pipeline without repairing the data it had already written. Fixing P0-1 and P0-2 needs no new subsystem — a bridge stop path, two installer cancels, one offline gate, one optional record field, one row action — and they close the two P0-level places where the persistent record itself is false; the P1s close the same gap at the message layer.

**Audit files:** this file only (`docs/audit-2.2/state-integrity.md`). No existing file was modified.
