# 48 — Stale model card after deletion: Qiyas Council ruling and the 1.3.0 decision sheet

**Date:** 29 November 2026 · **Status:** the fix and the remaining decisions in §7.2 are awaiting the founder's approval; nothing in §6 has been implemented. The 1.3.0 release work described in §7.1 is already pushed and public.

This document exists because the founder asked for three things in one place: a full explanation of the defect that was found but not fixed in 1.3.0, the council's discussion of the proposed solution, and a complete status list of everything still open so he can approve or reject the best fit. It also explains why CI had not been running on the release branch and what was done about it.

---

## 1. What you saw, and why it happens

### 1.1 Reproduction (emulator-5556, signed 1.3.0, unaffected by any experimental setting)

1. Download or keep the curated **LFM2.5 350M Instruct** model (229 MB) until the Library → Models card reads «جاهز على الجهاز».
2. Open Library → Models → the installed model → **delete** it and confirm.
3. The model leaves the device list, and the catalogue row for the same model comes back — but its card still reads **«تم التنزيل والتحقّق.»** and offers **no Download button**. The Downloads surface may also keep the old “verified” row.
4. Force-stop and relaunch the app: the card is in the same state. The only ways out are clearing app data or importing the same GGUF from Hugging Face/search instead of the catalogue.

### 1.2 The mechanism, from the code

The app keeps the “this model is installed” fact in **two durable places**:

- `FileModelStore` (the `.gguf` files under `files/models/` and its `models` state) — the real artifact.
- `DownloadQueue` (persisted to `files/download_queue.json`) — a per-catalogue-entry download row whose terminal phase is `INSTALLED`.

The two are only ever joined by `DownloadBridge.markInstalled(...)` after `ModelAdoptionCoordinator` has imported a verified file; nothing reconciles them afterwards. The exact chain:

- The catalogue card is hidden while an installed model matches it (`LibraryScreen.kt:704-706`, by display name or file-name suffix). After deletion that filter no longer hides the entry, so the card returns.
- Every catalogue card also reads a download row: `val task = tasks.firstOrNull { it.entryId == entry.id }` (`LibraryScreen.kt:717`). `DownloadTaskBody` renders only a status line for `INSTALLED` (`LibraryScreen.kt:1220`: «تم التنزيل والتحقّق.») and deliberately shows no action — that is correct for a genuinely installed model, wrong for a ghost row.
- Deletion only calls `store.delete(model)` (`LibraryScreen.kt:442`; also `ModelDetailPage.kt:214` and `Panels.kt:417`). `FileModelStore.delete` removes the files and refreshes the store; it never tells the download queue.
- Because the row stays `INSTALLED`, `DownloadQueue.enqueue` still answers `AlreadyInstalled` for that entry (`DownloadQueue.kt:299`) and `LibraryScreen.kt:248` maps that answer to “do nothing”. Even if the UI did show a button, the tap would be a silent no-op. That is why the defect is not merely cosmetic.
- The row is persisted, so it survives restart and app updates. `DownloadQueue.remove(id)` and `clearFinished()` already exist but no production caller invokes them on model deletion.

### 1.3 Why it was not caught, and how old it is

`git blame`/history: the download queue and the catalogue-card logic came in `5b344f2` (the 1.1.0 model-manager work), i.e. the defect is present in 1.1.0, 1.1.1, 1.2.0 and 1.3.0. It is **not** a regression from the 1.3.0 work. It escaped because (a) the emulator journeys download a model and never delete one, (b) the unit tests cover queue transitions and model-store files separately but no test crosses the two stores, and (c) the card only exists when a task row exists, so a queue with no reconciliation looks self-consistent. It was recorded honestly as a known residual in [docs/47](47-1.3.0-release-record.md) §3.3/§5 and in the public v1.3.0 release notes, with the Hugging Face/clear-data workaround.

**Impact:** user-visible functional dead end (cannot re-download a deleted curated model), no data corruption, no privacy issue.

---

## 2. The question put to the Qiyas Council

**Mas'ala (framed question):** how should Sirrak make the durable download state stop claiming that a deleted file is installed, without touching every delete call site, without risking a false “not installed” that would make a still-present multi-gigabyte model download twice, and without a schema migration: and when should the fix ship?

**Hudud (constraints the ruling had to respect):**

- No arm64 phone exists; all evidence is emulator-only (FD-16), and no phone claim may be made.
- 1.3.0 is already built, tagged and publicly released; a fix is a new version (proposed 1.3.1 / versionCode 19).
- The defect is pre-existing, so the fix must also repair already-stale rows from 1.1.x/1.2.0/1.3.0 upgrades, not only future deletions.
- No regression in adoption ordering (`importFile` → `markInstalled`), no change to enqueue semantics, no filesystem-aware queue, no schema bump unless unavoidable.
- The release line lives on `feat/arabic-char-chat-28m`; CI and the public Pages site are tied to `main` (see §7.4).

**What counts as an accepted answer (Tahqiq al-manat):** after deleting an installed curated model, the catalogue card shows a working Download action **at once and after restart**; a genuinely installed model’s card stays hidden and its row stays; a queued/running download is untouched; an existing 1.3.0 installation with a stale row is repaired on first launch after upgrade; and the fix is proven by tests that fail before the change and pass after it.

---

## 3. The council and its qiyas cards

Four independent role agents read the repository (queue, bridge, store, adoption coordinator, Library/ModelDetail/Panels wiring, tests, history) and answered separately; the Maestro (Lead) then cross-examined and ruled. The `qiyas` structure is the same one used in docs 28, 41–44.

| Role | Al-Asl (verified precedent) | Al-'Illa (why it transfers) | Tanqih (what not to copy) | Conditions in Sirrak |
|---|---|---|---|---|
| **The Expert** — state integrity | Android 10 scoped storage: `MediaStore`/`MediaProvider` became the sole owner of the media index, and the platform reconciles index rows against filesystem signals instead of trusting every writer. | The index is derived from one authoritative store and revalidated at a boundary on an observability signal; correctness stops depending on every caller remembering to update the duplicate. | Filesystem-wide scans, mtime/size re-identification, `IS_PENDING` visibility, thumbnails, path-as-identity. | `ModelStore.models` emits on every add/remove; the bridge is loaded before reconciliation; only terminal rows are pruned; one atomic persist. |
| **The Engineer** | AOSP `PackageManagerService` boot scan: re-derives install state from `/data/app` and prunes settings whose code path vanished; sibling: `dpkg --audit`. | “Installed” is a claim about an artifact, trusted only while an independent existence check corroborates it; repair the derived store, never the artifact. | Package settings write-back, signature checks, scan locks, reinstall-from-DB, package-owns-files direction. | `INSTALLED` is terminal (`INSTALLABLE = {ACTIVE, VERIFYING}`); model paths are stable; nothing treats the queue as authority. |
| **The Devil's Advocate** | Git's index vs working tree: the index records each path’s location, and `status` / `git rm --cached` reconcile it against the filesystem rather than trusting the last write. | The filesystem owns existence; metadata stores a reference and tests staleness there, so renames or copies cannot fake presence. | Git’s stat-cache heuristics (mtime/size), single-writer assumption, content hashing. | The path is persisted at adoption; reconciliation runs under the bridge lock; only `INSTALLED` rows qualify. |
| **The Naive User** | `MediaScannerConnection` in end-user terms: the gallery fixes a stale thumbnail when it re-checks the file, not when an app happens to remember. | A user deletes a model to free space and expects the catalogue to offer it again; hidden state that survives a restart is indistinguishable from a bug, and “clear app data” is not a fix. | Architecture language, migration talk, two-step ceremonies. | Delete → Download appears immediately; tap works; restart keeps it working; no app-data clear; upgrade repairs the old ghost. |

---

## 4. Transcript

### 4.1 The Expert

“Make the INSTALLED row a validated reference instead of a second copy of the truth: record the adopted file path on the row at `markInstalled`, add one reconciler that prunes only INSTALLED rows whose referent is gone from `ModelStore.models`, and drive it from a host observer of the store. That repairs every delete path (LibraryScreen, ModelDetailPage, Panels, `deleteOrphanFiles`) and every already-stale upgrade row without editing a UI call site.” The Expert required: an additive `installedPath` (schemaVersion stays 1), `dropInstalled(ids)` pruning only `INSTALLED`, a conservative legacy fallback (path, basename, normalised display name, catalogue display name; any doubt keeps the row), reconciliation **after** `downloadBridge.load` (not inside bare `load`, because `DownloadBridgeTest` pins an INSTALLED row across a bare reload), one atomic persist, and the bridge lock so it cannot interleave `markInstalled`.

### 4.2 The Engineer

“Fix the queue, not the card: an INSTALLED row whose artifact is gone must be dropped, or the entry reappears while `enqueue` still answers `AlreadyInstalled` and the tap silently no-ops.” The Engineer proposed a predicate-taking `DownloadQueue.reconcileInstalled(isPresent)` returning removed ids, `installedPath` as a primary key, a shared `InstalledMatch` predicate hoisted from `LibraryScreen.kt:705`, the reconciler in `mutate()` (no pump), the observer after `load{}` in `AppComposition`, `ModelAdoptionCoordinator` passing `model.path`, and tests in `DownloadQueueTest`, `DownloadBridgeTest` and a new `InstalledMatchTest`. Explicitly not changing: `AlreadyInstalled`, the hide rule, `clearFinished`, `uniqueTarget`, the card branch, or the schema.

### 4.3 The Devil's Advocate

It attacked the three obvious fixes by name:

1. **Delete-site notification** — non-causal (`عدم التأثير`): `FileModelStore.delete` ignores `File.delete()`’s boolean, so an unconditional `remove()` at the dialog can make the queue lie the other way; a crash between the two writes resurrects the bug; and `remove()` pumps the next queued transfer (second-order effect). Accept only if unlink success is checked **and** a reconciliation backstop exists.
2. **Name/path-matched reconciliation** — invalid premise (`فساد الاعتبار`): `uniqueTarget` appends `-2`, and `GgufFile.displayName` normalises `-`/`_` and strips the quant tail, so a name-only match will either miss the row or remove a healthy one; the second-order effect is a duplicate multi-gigabyte download. Accept only with a recorded path plus a real existence check.
3. **UI-only derivation** — a no-op: `enqueue` still returns `AlreadyInstalled` and `LibraryScreen.kt:248` swallows it, so the button does nothing and the phantom row remains visible in Downloads. Never accept.

Its constructive minimum: record `installedPath`; prune only INSTALLED rows whose path is gone; run under the bridge lock; keep delete sites untouched; a vanished path must never produce an INSTALLED row.

### 4.4 The Naive User

“I deleted a model to free space; I want the catalogue card to show Download again, a tap to really download, after a restart, without clearing app data.” It rejected hidden-state explanations, demanded the card’s action never be a silent no-op, and asked for a control: a model that is still installed must stay hidden, and a paused download must survive the fix.

### 4.5 Cross-examination and convergence

The bench notes the important result: **the Expert and the Engineer converged independently** on the same architecture (durable path on the row + pure prune + host observer + bridge lock), and the Advocate’s three named objections are all satisfied by that architecture — it is not delete-site-driven, it stores a real path rather than trusting names, and it repairs the queue rather than the paint. The only real split was what to do with **1.3.0-era rows that have no `installedPath`**:

- The Advocate’s blunt rule: drop every pathless INSTALLED row at load.
- The Expert’s rule: treat a pathless row as stale only when no installed model matches it by path, basename, normalised display name or catalogue display name; any doubt keeps it.
- The Engineer’s rule: the same shared `isOnDevice` predicate the card’s hide filter already uses.

**Maestro ruling on the split:** use the shared `isOnDevice` predicate for legacy rows, not a blanket drop. It still repairs the founder’s ghost immediately (the deleted LFM2.5 350M matches nothing), and it cannot erase a row for a model that is still present. A blanket drop would also discard legitimate “installed” history for every upgrading user without proving anything the predicate does not already prove. The predicate is safe in the false-negative direction: if it fails to recognise a live model, the row is kept (the card stays hidden, which is the harmless state) and the next model-list emission after a real deletion evaluates again and drops it.

---

## 5. Maestro verdict

### 5.1 Options considered

| Option | Change | Verdict | Reason |
|---|---|---|---|
| **A. Delete-site notification** | Call `bridge.remove(entryId)` from the three delete dialogs. | **Rejected as the fix** | Non-causal: misses upgrades and any future delete path; crash window between file and row writes; `remove()` pumps the queue; would recreate the duplication the bug is made of. |
| **B. UI-only derivation** | Ignore INSTALLED rows; show Download when no installed model matches. | **Rejected** | A no-op: `enqueue` still answers `AlreadyInstalled`, the tap is swallowed, and Downloads keeps the phantom row. |
| **C. Reconciled durable state** | Record `installedPath` at adoption; prune only INSTALLED rows whose reference is gone; run at load and on every `modelStore.models` emission, under the bridge lock; legacy rows judged by the shared on-device predicate. | **Chosen** | Fixes every path and every old ghost without touching call sites; satisfiable with pure tests; no schema change. |
| **D. No code, document the workaround** | Hugging Face import / clear data. | **Rejected** | Functional defect in a public release; the fix is small and testable; the workaround costs the user a multi-GB download or their data. |
| **E. Blanket drop of pathless rows at load** | Clear all 1.3.0-era INSTALLED rows. | **Rejected as primary** | Blunt; discards legitimate history; the shared predicate is strictly more precise and still clears the ghost. |

### 5.2 The ruling (what will be built if you approve)

The queue stops being a second source of truth and becomes a **validated reference**:

1. **Data:** `DownloadTask` gains an additive `installedPath: String? = null` (JSON already ignores unknown keys and encodes defaults; `schemaVersion` stays 1). `DownloadQueue.install(id, installedPath)` records it; no migration.
2. **Write:** `ModelAdoptionCoordinator` passes `model.path` to `DownloadBridge.markInstalled(id, path)`, which stores the absolute path under the existing bridge lock.
3. **Match:** a new pure `InstalledMatch` predicate is the single definition of “on device”, hoisted from `LibraryScreen.kt:705` and extended with normalised basename comparison. Primary key for new rows: `installedPath`. Legacy rows (pathless): stale when no installed model matches the entry’s display name / file name; any live match keeps the row.
4. **Prune:** `DownloadQueue.reconcileInstalled(isPresent)` removes only `INSTALLED` rows whose predicate says absent, persists once, returns removed ids, and never touches `ACTIVE`, `PAUSED`, `VERIFYING` or other phases. `DownloadBridge.reconcileInstalled(isPresent)` runs it inside `mutate()` (no pump).
5. **Trigger:** `AppComposition` calls it after `downloadBridge.load`, then collects `modelStore.models` on the download scope and reconciles on each emission. The first collection replays the initial scan, so an upgrade with a stale row repairs itself on first launch; every delete path and `deleteOrphanFiles` is covered without editing a dialog. Removed ids are logged at info level.
6. **Not changed:** delete dialogs, the card’s rendering/hide logic, `enqueue` semantics, `clearFinished`, `uniqueTarget`, the schema, or the queue’s filesystem ignorance.

### 5.3 Step Zero — prove it before writing the fix

On the existing 1.3.0 emulator state (the LFM2.5 350M row is already stale):

1. Reproduce and capture: catalogue card reads «تم التنزيل والتحقّق.»; `adb shell run-as app.sirrak cat files/download_queue.json` shows the entry in `INSTALLED`; Library→Downloads shows the ghost.
2. Write the failing tests first: a `DownloadQueueTest` that feeds a stale INSTALLED row and expects it gone and persisted; a `DownloadBridgeTest` that expects `enqueue` to answer `Added` (not `AlreadyInstalled`) after reconciliation; an `InstalledMatchTest` table for curated/`-2`/legacy/HF/unknown cases. Run them on the unmodified code and record the red output.
3. Only then implement the five points in §5.2 and rerun to green. This is the same Step-Zero discipline used in docs 39 and the 1.3.0 dictation work.

### 5.4 Acceptance metrics

- New unit tests (expected 8–10) fail before the change and pass after; the existing app (277), chat (132), runtime (101), speech (43), voice (3) suites stay green; lint 0 errors; copy lint unchanged.
- Emulator-5556, signed 1.3.1, installed **over** the current 1.3.0 state without clearing data: first launch removes the stale row, the card offers Download, the tap starts a real transfer, deletion from ModelDetailPage and Panels behaves identically, restart keeps it clean, a still-installed model stays hidden, and a paused/queued download is neither started nor cancelled.
- `download_queue.json` after the delete contains no INSTALLED row for the deleted entry; no FATAL/ANR in logcat during the run.

### 5.5 Risks and mitigations

| Risk | Mitigation |
|---|---|
| **False prune** — a live model’s row is removed, the card reappears, a duplicate download is offered. | Primary key is the recorded absolute path; only `INSTALLED` rows qualify; legacy rows use the same on-device predicate as the hide filter and keep the row on any live match; removed ids are logged; tests cover curated, `-2`, legacy, HF and unknown rows. |
| **Adoption race** — reconciliation runs between `importFile` and `markInstalled`. | The row is `VERIFYING` in that window, not `INSTALLED`; reconcile only prunes `INSTALLED`; both operations take the bridge lock; the observer after `markInstalled` sees the recorded path. |
| **Old rows with no path** (every 1.1.x–1.3.0 upgrade). | Conservative predicate; a still-installed model keeps its row; a deleted one matches nothing and is pruned. |
| **Delete failure** — `FileModelStore.delete` ignores `File.delete()`’s boolean. | Out of scope for 1.3.1: if the file survived, the model still exists and the row legitimately stays; this is a separate latent issue recorded in §7.3. |
| **Performance** | One pass over a handful of rows on model-store changes; single persist; no filesystem walk beyond the already-existing scan. |
| **No phone** | All new evidence is emulator-only and labelled as such; no arm64 claim is added. |

### 5.6 First action after approval

Run Step Zero (§5.3) on the current emulator state and land the failing tests; then implement §5.2. No production code had been touched when this sheet was written.

**Done 29 Nov 2026 (approval: A1–A4 approved, A5 still open):** Step Zero reproduced the ghost LFM2.5 350M row and recorded the red tests; the implementation landed as commit `239d923` with 15 new tests; the shipped release is recorded in [docs/49](49-1.3.1-release-record.md).

---

## 6. 1.3.1 release plan (approved 29 Nov 2026 and shipped — record in [docs/49](49-1.3.1-release-record.md))

| Item | Proposed |
|---|---|
| Version | `1.3.1`, versionCode 19 (1.3.0 / 18 stays downloadable) |
| Scope | The stale-card fix only. UX/copy residuals are listed in §7.3 and proposed for 1.4.0 so a patch stays a patch. |
| Gates | Full JVM suites (app/chat/runtime/speech/voice) with the new tests, `:app:lintLibreDebug` 0 errors, copy lint, store 79, site 225, `validate-repo.ps1 -SkipLive`; signed minified APK + Play AAB with recorded SHA-256 |
| Emulator evidence | The six legs in §5.4, including in-place upgrade from the current 1.3.0 state (no data clear) and both delete paths; all emulator-only and labelled |
| Metadata | CHANGELOG entry; store “what’s new”; website published-build claim → v1.3.1; store screenshot **06** (About/licences) recaptured because it shows the version; screenshots README provenance; docs/49 release record |
| Public release | `v1.3.1` tag + GitHub release with APK, AAB and `SHA256SUMS`; re-pin `store/repo-spec.json` and `store/store-spec.json`; release notes state the bug, the fix and emulator-only evidence |
| Effort | One implementation block (code + tests green), then one release block (build, emulator journey, release) — the same shape as 1.3.0, but one subsystem instead of four |
| Rollback | If the fix fails any gate, 1.3.0 remains latest and the additive field is reverted; no user data migration is involved either way |

---

## 7. The decision sheet

### 7.1 Already done for you in this turn (no approval needed; say so if you object)

| # | What | Evidence |
|---|---|---|
| D1 | **Public GitHub release `v1.3.0`** with the signed libre APK, signed Play AAB and `SHA256SUMS`, marked latest: <https://github.com/ahmadmhmdsy/sirrak/releases/tag/v1.3.0> | APK 146,298,577 B SHA-256 `3CAB5E65…B490`; AAB 65,468,032 B SHA-256 `AA894471…1C6E`; anonymous download answers 302→200 with the exact length |
| D2 | `store/repo-spec.json` pins `v1.3.0`; `store/store-spec.json` pins both 1.3.0 digests; `validate-repo.ps1 -SkipLive` release-digest checks now PASS (26 checks, only the two account-side security-setting checks fail) | command output 29 Nov 2026 |
| D3 | Store README artifacts table now records the 1.3.0 AAB and the release link; docs/47 §1/§5/§6 and docs/45 updated | those files |
| D4 | Public site claims corrected (published build → v1.3.0 · versionCode 18; GitHub-Releases note; 40-document count) and the site rebuilt/validated (225 checks) | website/content, website/dist |
| D5 | CI now runs on `feat/**` pushes (`ci.yml`, commit `cbbe1f9`) instead of only `main`/PR | CI runs listed in §7.4 |
| D6 | Site pipeline made cross-platform: 720×1280 captures committed under `website/assets/screenshots/`, refreshed by a Windows-only helper script; `build-site.ps1` only copies bytes, so the Linux CI runner needs no GDI+ | commit `5e4e662`, `scripts/README.md` |

### 7.2 Needs your approval

| # | Decision | Recommendation | If you say no |
|---|---|---|---|
| **A1** | **Ship the §5.2 fix as 1.3.1 / versionCode 19, with the §5.4 evidence and the §6 release plan.** | **Approve.** It is the smallest honest repair; the bug is user-facing and pre-existing; the design is council-reviewed and unit-testable. | 1.3.0 stays latest with the known issue documented; the catalogue re-download remains broken. |
| **A2** | **Merge the release train into `main` (PR, rebase-merge) so the default branch and the public Pages site show the latest release.** | **Approve, after 1.3.1 is green** (one merge instead of two). The Pages environment only allows `main` deployments (§7.4), so the live site stays on the old rc2 text until this merge. | Nothing else breaks, but GitHub `main` stays 29 commits behind and the live site keeps claiming rc2. |
| **A3** | **Enable GitHub secret scanning, push protection and Dependabot alerts/security updates** on the public repo. | **Approve.** They are free for public repos, and they close the only two failing repository-validator checks (26/26 after). I can set them through the API on your yes. | `validate-repo.ps1` keeps exactly 2 red account-side checks; no functional impact. |
| **A4** | **Keep 1.3.1 to the stale-card fix only**, and batch the UX/copy residuals into 1.4.0 (§7.3). | **Approve.** A patch should not carry eight unrelated behaviour/copy changes. | Tell me which extras you want in 1.3.1 and I will scope them with their own tests/evidence. |
| **A5** | **Phone testing.** Tell me when you will test on your own phone; then the D1 kit + M3b (C1-O2 startup program) and the arm64-only evidence rows become possible. | No action now; the repo stays emulator-only and every claim says so. | M3b/D3-O2 stay blocked (FD-16). |

**Resolution, 29 Nov 2026:** the founder answered "approve, proceed, continue until you finish, use goal". **A1 approved** (built, shipped and recorded in [docs/49](49-1.3.1-release-record.md)); **A2 approved and executed** after 1.3.1 was green (PR rebase-merge into `main`); **A3 done** (secret scanning, push protection, Dependabot security updates enabled — `validate-repo.ps1 -SkipLive` is 26/26); **A4 approved** (1.3.1 carries the stale-card fix only); **A5 has no date yet**, so every claim in this release stays emulator-only and M3b/D3-O2 remain blocked.

### 7.3 Everything still open, with status

| # | Item | State | Recommendation |
|---|---|---|---|
| 1 | Stale catalogue card / cannot re-download after deleting an installed model | **Fixed in 1.3.1** (commit `239d923`; Step Zero + 15 new tests; emulator journey in docs/49) | Done — keep the regression tests green |
| 2 | `FileModelStore.delete` ignores `File.delete()`’s boolean | **Fixed in 1.4.0** (`ModelDeleteResult` + pure `ModelFileDeletion`, commits `7ae09a8`, `f46ab14`, `2b1c139`; every delete surface keeps a surviving model and shows the failure dialog) | Done — keep `ModelFileDeletionTest` / `ModelDeleteNextTest` / `DeleteFailureNoticeTest` green |
| 3 | Dictation meter not demonstrated on a device (no Whisper model in the build) | **Accepted evidence gap**, honest in docs/47 and release notes; unit-tested only | Demonstrate when a Whisper model is imported; no code change now |
| 4 | BACK from conversation history exits to the launcher instead of the chat tab | **Fixed in 1.4.0** (`7ae09a8`: `BackHandler(enabled = showHistory)`; reproduced on the 1.3.1 baseline, evidence in `build/ux-audit/fix-verify/task-42/`) | Device re-check in the 1.4.0 journey (docs/52) |
| 5 | Two different sentences for one stop event (snackbar «أوقفت الإجابة.» vs recovery strip «انقطعت الإجابة… · إعادة المحاولة») | **Fixed in 1.4.0** (`7ae09a8` + `29185ba`): the in-session sentence stays, the stopped partial keeps its inline marker, and the recovery strip says the question was saved without an answer instead of claiming an interruption | Stop-before-token journey leg needs a loaded model on the signed build (docs/52); a durable stop marker stays a 1.5.0 residual |
| 6 | Stale busy sentence «هناك تنزيل آخر قيد التشغيل…» seen after a download completed (pre-fix run; not re-checked on final 1.3.0) | **Confirmed real on 1.3.1 and fixed in 1.4.0** (`7ae09a8`: pure `classifyStartOutcome` + `QueuedDownloadNotice`; cleared on a queue-signature change or after 4 s; same-row Busy counts as started). Evidence: `build/ux-audit/fix-verify/task-42/ev-row6-*` | Done — notice is process-only by design |
| 7 | 350M answer-quality variance | **Accepted model limitation**, not an app defect | Keep expectations copy; no action |
| 8 | C5 leftovers: pre-existing Arabic prose still uses Arabic-Indic digits (e.g. «حتى ٤ تسلسلات», «(٥٠ ميجابايت)»), `library_model_footprint` renders `%d` under AR | **Fixed in 1.4.0** (`7ae09a8` + copy work): Latin digits in prose, footprint/fit lines formatted through `SirrakFormat.count` with `%s`; copy lint PASS over 7 modules / 1,984 resources / 986 references | AR model-card screenshot recorded in docs/52 |
| 9 | Library export filenames can collide (same-minute exports) | **Fixed in 1.4.0** (`29185ba`: title + `YYYYMMDD-HHmm`, Windows-safe, 60-character cap, `-2/-3` collision counter against Download/Sirrak; `ConversationFilesTest` 9) | Done |
| 10 | Queued-second-download copy (B5 wording) | **Fixed in 1.4.0** (`7ae09a8`): queued pill/body and the busy notice state the automatic hand-off, with no speed/time/dollar promise; `QueuedDownloadNoticeTest` 6 + `StartReportClassificationTest` 7 | Done |
| 11 | A stopped turn is exported as a user turn (export honesty) | **Fixed in 1.4.0** (`29185ba`): the JSON shape was already correct after B3-O1 (pinned by `ConversationExportStoppedTurnTest` 4 and `ChatStoreExportHonestyTest` 2, no manufactured red); the Markdown writer now prints the existing stopped marker | Done |
| 12 | D3-O2 device-aware onboarding recommendation | **Deferred**, needs D1 phone numbers (FD-16) | Revisit after A5 |
| 13 | M3b / C1-O2 measured startup program | **Blocked**, needs an arm64 phone run | After A5 |
| 14 | F-Droid and Play publication | **Blocked on accounts/tooling**: F-Droid recipe still needs a source build of the pinned sherpa-onnx runtime; Play needs closed testing | Not actionable in this repo alone |
| 15 | `main` 29 commits behind the release branch; live Pages site stuck on the Nov 25 rc2 content | **Fixed 29 Nov 2026** by the A2 PR rebase-merge; `main` and the Pages site now carry 1.3.1 | Done |
| 16 | Secret scanning / push protection / Dependabot alerts disabled | **Fixed 29 Nov 2026** (A3): both scanning settings and Dependabot security updates enabled; `validate-repo.ps1 -SkipLive` 26 checks, 0 failed | Done |
| 17 | CI did not run on the release branch | **Fixed this turn** (D5); see §7.4 for the run history and the site-linux bug found by the first runs | Keep it on |
| 18 | No public GitHub release for 1.3.0 | **Fixed** (D1) | Keep the per-release pattern for 1.3.1 |
| 19 | Store screenshots/About show 1.3.0 | **Fixed for 1.3.1**: 06 (About/licences) and 08 (EN About) recaptured from the signed build; the site 720×1280 copies refreshed | Done |
| 20 | Physical-phone verification | **Pending on you** | A5 |

### 7.4 CI: why it did not run, and what it does now

**Why it did not run.** `ci.yml` triggered only on `push` to `main` and on `pull_request`; the release train lives on `feat/arabic-char-chat-28m`, and no PR is open, so every release-branch push since 1.2.0 was unverified by GitHub. `workflow_dispatch` existed but was never used. This is also why the live Pages site has been frozen: `pages.yml` triggers on `main` pushes (or manual dispatch), and its `github-pages` environment only permits deployments from `main`.

**What changed.** Commit `cbbe1f9` adds `feat/**` to the CI push branches and explains why in the workflow. Every push to the release branch now runs the same four jobs as `main`:

- **JVM unit tests (libre debug)** — `./gradlew :app:testLibreDebugUnitTest testDebugUnitTest`
- **Arabic eval** — normalisation, sentences, BM25, negative controls
- **Android lint (libre debug)** — 0 errors expected
- **Public site** — rebuild from data, validate all 225 checks, and fail if committed `website/dist` is out of date

CI deliberately does **not** run the emulator journeys, screenshot regression, signing or the store validators; those stay local by design (docs 07 and 26) because they need a booted emulator, the release key and the local SDK. So a green CI is necessary but not sufficient for a release; the release record still carries the emulator evidence.

**Run history on the release branch (29 Nov 2026; `ed302fd` is this document's commit):**

| Run | Commit | Result | Meaning |
|---|---|---|---|
| [46273261259](https://github.com/ahmadmhmdsy/sirrak/actions/runs/46273261259) | `cbbe1f9` | cancelled | Expected: a second push landed moments later and CI’s `cancel-in-progress` concurrency superseded it. |
| [46273734358](https://github.com/ahmadmhmdsy/sirrak/actions/runs/46273734358) | `6277787` | **failure** | A real finding: the site job failed on Linux because the 1.3.0 site builder used `System.Drawing` (GDI+) to downscale screenshots — a portability regression introduced in `a2cb42e` that had never been executed on Linux before. JVM tests, Arabic eval and lint passed. |
| [46274613835](https://github.com/ahmadmhmdsy/sirrak/actions/runs/46274613835) | `5e4e662` | cancelled | Superseded by the docs push while lint was still running; its JVM, Arabic and site jobs had already passed, which showed D6 fixed the Linux site failure. |
| [46275074501](https://github.com/ahmadmhmdsy/sirrak/actions/runs/46275074501) | `ed302fd` | **success** | The first fully green branch run: JVM unit tests 2m07s, Arabic eval 1m36s, lint 5m50s, public site 14s — all four jobs success. |
| [46274706500](https://github.com/ahmadmhmdsy/sirrak/actions/runs/46274706500) | `5e4e662` | **failure** | Manual `pages.yml` dispatch from the branch: “Build and validate” passed, but the `Deploy` job was rejected by the `github-pages` environment’s branch policy (“Branch … is not allowed to deploy to github-pages”). This confirms the site cannot be refreshed without A2. |

### 7.5 Public access to the latest build

- Release page: <https://github.com/ahmadmhmdsy/sirrak/releases/tag/v1.3.1> (marked `latest` since 29 Nov 2026). Download `app-libre-release.apk` for sideloading; it is the signed file verified on the emulator (§5.4, docs/49 §4), and `SHA256SUMS` lets you verify the transfer. 1.3.0 remains at <https://github.com/ahmadmhmdsy/sirrak/releases/tag/v1.3.0> as history.
- The release notes state the stale-card fix and the emulator-only evidence (FD-16), so nothing is hidden from a future phone tester.
- `v1.3.1` is now the release to use for phone testing once A5 has a date.
- `validate-repo.ps1 -SkipLive` now proves the published assets’ GitHub-computed digests match `store/store-spec.json` (26 checks, 0 failed, A3 included); with the release published the live check is green too.

---

## 8. The asks, in one line each

1. **A1 — approve the 1.3.1 fix** (design in §5.2, evidence in §5.4, release in §6)?
2. **A2 — merge the release train to `main` after 1.3.1** so the default branch and public site show the latest release?
3. **A3 — may I enable secret scanning, push protection and Dependabot alerts/security updates** on the repo?
4. **A4 — keep 1.3.1 to the stale-card fix only**, with the other residuals batched for 1.4.0?
5. **A5 — when will the phone run happen?** Until then everything stays emulator-labelled.

The asks above were approved on 29 Nov 2026 while this sheet still said no production code had been written for the fix; the resolution in §7.2 records what followed — `239d923` implemented the rule, 1.3.1 shipped, and the release train merged to `main` (docs/49).
