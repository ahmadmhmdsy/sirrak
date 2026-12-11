# Sirrak 2.2.0 — Screens and Screen States

**Seat:** SCREEN AND STATE AUDITOR (post-release audit + Qiyas Council evidence base)
**Base:** shipped tag `v2.2.0` (release commit `3de118e`, versionCode 29, 2026-12-11); repo HEAD at audit time `6c87c4f`. Citations are to the **shipped tag** unless a line is marked *worktree*.
**Peer reports in this folder:** `journey.md`, `interaction.md`, `copy-claims-product.md`, `fresh-install.md`. This pass does not re-file their findings; §4.2 records where it concurs with new state evidence.
**Deliverable:** this file only. No source, asset or peer report was edited.

## 0. The question this pass asks

The journey seat narrates time: what a person does in what order, and where it breaks. This seat subtracts time and asks a narrower question of every surface:

> For every state this screen can be in, **what does the user see, and what does that make them believe** — about whether the app is working, whether it is finished, whether it is lying, and whether anything is still expected of them?

A screen is a claim. A spinner claims "something is happening". A disabled button claims "you cannot yet". A blank area claims "there is nothing here". Each of those claims is only honest if the program behind it can honour it. The matrix in §3 is therefore a truth table: state *as the screen represents it* vs state *as the program can be in it*.

This is also the pass `docs/33-ux-audit-1.1.0.md:4` recorded as owed: the 1.1.0 screens/IA review "did not deliver". This report is the screen-state half of that debt, limited honestly to what one seat could verify in one session (§7).

**Severity vocabulary** (quoted from `docs/33-ux-audit-1.1.0.md:17`): **P0** breaks or actively misleads on the core promise · **P1** the user cannot complete or does not discover the main path, or trust breaks · **P2** friction, hesitation, extra work · **P3** polish.

**Each finding answers five questions:** (1) what the user SEES; (2) what the user most plausibly THINKS — read in the worst honest interpretation: broken / slow / empty / lying; (3) good or bad for the promise; (4) the smallest honest fix; (5) disposition: **fix-now**, **needs-design**, **defer**, **no-action**.

## 1. Evidence base, and what it can and cannot support

| Evidence kind | What was used | Weight |
|---|---|---|
| Shipped source | `git show v2.2.0:<path>` for every surface read; line numbers in this report are from the tag | Strong for "what code is in the build"; weaker for "what pixels appear" |
| Shipped string resources | `values/strings.xml` + `values-en/strings.xml` per module; Arabic quoted verbatim | Strong |
| Config assets | `app/src/main/assets/config/app.json`, catalogue and licence JSON | Strong |
| Device observation | **Borrowed**, attributed: `fresh-install.md` C1–C4 and `journey.md` walk on `emulator-5558` (720×1280, 320 dpi, API 36). This seat ran no device session of its own (see §7) | Medium: one emulator profile, one walk, no physical phone |
| Release record | `docs/71-2.2.0-release-record.md` §release smoke (lines 111–120) | Medium: one scripted pass |
| Peer findings | cited by their own IDs; never restated as mine | Convergence only |

**What this report is not.** It is not a usability test: no user was observed, so every "what the user thinks" is an inference from copy, layout and state transitions, and is written as an inference. It is not a visual/pixel audit: no screenshots were captured by this seat, so contrast, clipping and RTL geometry are cited from peers (`interaction.md`, `fresh-install.md`) where they matter and otherwise marked unverified (§7). It is not the copy audit: exact Arabic is quoted as evidence, but claim analysis belongs to `copy-claims-product.md`.

**Worktree warning.** Other agents were editing this tree while this report was written (2.2.1 fixes in flight: Library segment routing, About copy, HfPlugin). For every claim marked *worktree* the line was read from the working tree and may move. Everything else is the tag. Where a fix is already in flight, the finding says so and keeps the shipped behaviour as the finding.

## 2. Surface inventory

Every surface a user can reach in v2.2.0, by entry point. "Page" = pushed page that covers the shell (`core/design/Shell.kt:127-141`); "sheet" = modal from a page; "inline" = section inside another page.

### A. Shell and conversation

| # | Surface | Entry | Source |
|---|---|---|---|
| A1 | Four-tab shell + page stack | app start, destination tap | `Shell.kt`, `SirrakApp.kt:67-87` |
| A2 | Chat — first run, no model | first tab | `feature/chat/.../ChatScreen.kt` |
| A3 | Chat — empty conversation | tab or "new chat" | `ChatScreen.kt` |
| A4 | Chat — streaming turn | send | `ChatScreen.kt:297-360`, `ChatStore.kt` |
| A5 | Chat — stopped by user | stop button | `ChatStore.kt:1116-1141` |
| A6 | Chat — engine failure turn | failed generation | `ChatScreen.kt:738-820`, `EngineFailureCopy` |
| A7 | Chat — save-failure banner | persistence failure | `ChatScreen.kt:1270-1295` |
| A8 | Chat — truncated / context-limited answer | engine truncation | `ChatScreen.kt` answer actions |
| A9 | Chat — interrupted turn after process death | relaunch | `ChatStore.kt` interrupted copy |
| A10 | Chat — answer language mismatch | Arabic question, Latin answer | `ChatScreen.kt`, `reply_language_mismatch` strings |
| A11 | Conversation history sheet | top-bar history | `ChatHistory.kt` |
| A12 | Document scope picker + citations | composer document control | `RagUi.kt` |
| A13 | Attachments sheet + shared-text intake | paperclip; external share | `AttachmentUi.kt`, `SharedIntake` |
| A14 | Dictation controls (inline) | mic | `feature/voice/.../DictationControls.kt` |
| A15 | Read-aloud (inline + settings) | speak button | `ReadAloudUi.kt` |

### B. Library and model acquisition

| # | Surface | Entry | Source |
|---|---|---|---|
| B1 | Library — Models segment | tab 2 → Models | `app/.../LibraryScreen.kt:252-547` |
| B2 | Library — Downloads segment | tab 2 → Downloads | `LibraryScreen.kt:1031-1095` |
| B3 | Library — Media segment | tab 2 → Media | `MediaLibrarySection.kt` |
| B4 | Documents shelf (inside library/media page) | document import | `DocumentsLibrarySection.kt` |
| B5 | HF search page | Models segment → Hugging Face | `HfBrowseScreens.kt:100-330` |
| B6 | HF repo page | search result | `HfBrowseScreens.kt:330-760` |
| B7 | Model detail page | installed model card | `ModelDetailPage.kt` |
| B8 | Engine-model chip + doorway sheet | chat top bar | `Panels.kt` |

### C. Settings, privacy, speech

| # | Surface | Entry | Source |
|---|---|---|---|
| C1 | Settings root (doors) | tab 4 | `feature/settings/.../SettingsScreen.kt` |
| C2 | Appearance page | Settings → المظهر | `SettingsScreen.kt` |
| C3 | Language door (inline) | Settings → اللغة | `SettingsScreen.kt` |
| C4 | Privacy page | Settings → الخصوصية | `feature/privacy/.../PrivacySection.kt` |
| C5 | Network-audit sheet | Privacy → سجل الشبكة | `NetworkAuditSheet.kt` |
| C6 | AI-reports sheet | Privacy → تقارير الذكاء الاصطناعي | `AiReportsSheet.kt` |
| C7 | About page + licences sheet | Settings → حول | `app/.../AboutPlugin.kt:52-108` |
| C8 | Backup page | Settings → النسخ الاحتياطي | `BackupPlugin.kt` |
| C9 | Diagnostics page | Settings → التشخيص | `DiagnosticsPlugin.kt` |
| C10 | Advanced / RAG page | Settings → متقدّم | `RagPlugin.kt` |
| C11 | Voice settings section | Settings → الصوت | `VoiceSettingsSection.kt` |
| C12 | Speech source sheet | Voice settings → download/import | `SpeechSourceSheet.kt` |
| C13 | Dictation failure strips / rationale | mic withheld | `DictationControls.kt:377-421` |

### D. Lab (new in 2.2.0)

| # | Surface | Entry | Source |
|---|---|---|---|
| D1 | Lab task list | tab 3 | `feature/lab/.../LabScreen.kt` |
| D2 | Lab — image text (OCR) page | Lab card 1 | `LabOcrScreen.kt`, `LabOcrRunner.kt` |
| D3 | Lab — audio transcription page | Lab card 2 | `LabAudioScreen.kt` |

### E. First run

| # | Surface | Entry | Source |
|---|---|---|---|
| E1 | Onboarding — privacy | first launch | `OnboardingScreen.kt:432-440` |
| E2 | Onboarding — language | first launch | `OnboardingScreen.kt:442-455` |
| E3 | Onboarding — model + smoke test | first launch | `OnboardingScreen.kt:457-748` |

### F. Cross-cutting surfaces

| # | Surface | Entry | Source |
|---|---|---|---|
| F1 | Download notifications (progress + results) | any download | `app/.../DownloadNotifications.kt` |
| F2 | Copy / share result confirmations | Lab, chat, reports, diagnostics | `LabResultField.kt`, `ChatScreen.kt:243-254` |
| F3 | Unknown-page fallback | any dead route | `SirrakApp.kt:67-76` |

**Count: 45 surfaces** (15 + 8 + 13 + 3 + 3 + 3). Three surfaces the 1.1.0 IA expected are *absent by construction* rather than empty: a Downloads page (`PageIds.DOWNLOADS` never contributed), a Media page (`MEDIA`), a Models page (`MODELS`). Their absence is proven in §4.2 (C-01) because a shipped CTA routes to `MODELS`.

## 3. State-coverage matrix

Legend: **✓** state exists and is represented honestly · **~** state exists but is weak, generic, stale or actionless (see §3.7) · **✗** state is reachable in the program but not represented on this surface · **–** not applicable · **?** not verified by this seat (§7).

Columns: **Def**ault · **Emp**ty (no data) · **Wrk** working/progress · **Par**tial (partial data or partial result) · **Err** error/failure · **Off** offline · **Prm** permission · **Pre** prerequisite missing (model, engine, embedding, token) · **Res** success/result · **Can** cancel/stop/throw-away.

### 3.1 Group A — shell and conversation

| # | Surface | Def | Emp | Wrk | Par | Err | Off | Prm | Pre | Res | Can |
|---|---|---|---|---|---|---|---|---|---|---|---|
| A1 | Shell + page stack | ✓ | – | – | – | **✗** | – | – | – | – | ✓ |
| A2 | Chat first run, no model | ✓ | ✓ | – | – | – | – | – | ✓ | – | – |
| A3 | Chat empty conversation | ✓ | ✓ | – | – | – | – | – | – | – | – |
| A4 | Chat streaming turn | ✓ | – | ✓ | ✓ | – | – | – | – | – | ✓ |
| A5 | Chat stopped answer | ✓ | – | – | ✓ | – | – | – | – | ✓ | ✓ |
| A6 | Chat engine failure turn | – | – | – | – | ✓ | – | – | ✓ | – | – |
| A7 | Chat save-failure banner | – | – | – | – | ✓ | – | – | – | – | – |
| A8 | Chat truncated answer | – | – | – | ✓ | – | – | – | – | ✓ | – |
| A9 | Chat interrupted turn | – | – | – | ✓ | ✓ | – | – | – | – | – |
| A10 | Chat language mismatch | – | – | – | – | ✓ | – | – | – | – | – |
| A11 | History sheet | ✓ | ✓ | ? | – | ✓ | – | – | – | ✓ | ✓ |
| A12 | Document scope + citations | ✓ | ✓ | ✓ | ✓ | ✓ | – | – | ✓ | ✓ | ✓ |
| A13 | Attachments + shared text | ✓ | ✓ | ✓ | – | ✓ | – | – | – | ✓ | ✓ |
| A14 | Dictation controls | ✓ | – | ✓ | – | ✓ | – | ✓ | ✓ | ✓ | ✓ |
| A15 | Read-aloud | ~ | – | ✓ | – | ~ | – | – | ✓ | ✓ | ✓ |

A2 note: the action is right (Library), but the sentence does not distinguish "no model at all" from "model installed, engine unloaded" — see C-05. A8: truncation is stated; the 1.1.0 *silent empty answer* defect now has a store test pinning the typed failure. A11 "Wrk" is a weak mark: the history sheet's open-failure path is a banner, not a busy state; marked ? because the sheet opens synchronously and no device slow-storage observation exists.

### 3.2 Group B — library and model acquisition

| # | Surface | Def | Emp | Wrk | Par | Err | Off | Prm | Pre | Res | Can |
|---|---|---|---|---|---|---|---|---|---|---|---|
| B1 | Library — Models | ✓ | ✓ | ~ | – | ~ | ~ | – | ✓ | ✓ | – |
| B2 | Library — Downloads | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ~ | ✓ | ✓ | ✓ |
| B3 | Library — Media | ✓ | ✓ | ✓ | ✓ | ✓ | – | ✓ | ✓ | ✓ | ✓ |
| B4 | Documents shelf | ✓ | ✓ | ✓ | ✓ | ✓ | – | – | ✓ | ✓ | ✓ |
| B5 | HF search | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | – | ✓ | ✓ | – |
| B6 | HF repo page | ✓ | – | ✓ | – | ✓ | ✓ | – | ✓ | ✓ | – |
| B7 | Model detail | ✓ | ✓ | ✓ | ✓ | ✓ | – | – | ✓ | ✓ | ~ |
| B8 | Engine chip + doorway | ✓ | – | ✓ | – | ✓ | – | – | ✓ | ✓ | – |

B1 "Wrk ~": the only in-progress signal on this segment is the `ActiveDownloadChip` at the page top (`LibraryScreen.kt:499-509`); the catalogue card for the same model keeps its plain «تنزيل» action, so the segment does not tell you which download is running without leaving to Downloads. B1 "Err ~": a failed download is visible as a Downloads-row failure, not against the catalogue card that started it. B2 "Prm ~": the notification permission is a system dialog plus a note elsewhere; the downloads list does not say why notifications are silent. B7 "Can ~": measuring has no cancel (C-08). B5 "Can –": an in-flight search cannot be cancelled directly; editing the query supersedes it (the 400 ms debounce window is finding N-06).

### 3.3 Group C — settings, privacy, speech

| # | Surface | Def | Emp | Wrk | Par | Err | Off | Prm | Pre | Res | Can |
|---|---|---|---|---|---|---|---|---|---|---|---|
| C1 | Settings root | ✓ | – | – | – | – | – | – | – | – | – |
| C2 | Appearance | ✓ | – | – | – | – | – | – | – | ✓ | – |
| C3 | Language door | ✓ | – | – | – | – | – | – | – | ✓ | – |
| C4 | Privacy page | ✓ | – | ✓ | – | ~ | ✓ | ~ | – | ✓ | – |
| C5 | Network-audit sheet | ✓ | ✓ | – | – | ? | – | – | – | ✓ | – |
| C6 | AI-reports sheet | ✓ | ✓ | – | – | – | – | – | – | ✓ | – |
| C7 | About + licences | ✓ | – | – | – | ✓ | – | – | – | ✓ | – |
| C8 | Backup page | ✓ | – | ✓ | ✓ | ✓ | – | – | – | ✓ | **✗** |
| C9 | Diagnostics page | ✓ | – | ~ | – | – | – | – | – | ✓ | – |
| C10 | Advanced / RAG | ✓ | ✓ | ✓ | ✓ | ✓ | – | – | ✓ | ✓ | ✓ |
| C11 | Voice settings section | ✓ | ✓ | ✓ | – | ~ | – | – | ✓ | ✓ | ✓ |
| C12 | Speech source sheet | ✓ | ✓ | ✓ | – | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| C13 | Dictation failures | – | – | – | – | ✓ | – | ✓ | ✓ | – | ✓ |

C4 "Wrk ✓": turning offline-only on while a download runs cancels it and the row states that. C4 "Err ~": the policy/security rows fall back to `privacy_not_published` when the URL is absent — honest, but a state the user cannot act on; recorded, not filed. C4 "Prm ~": the notifications switch shows app-level permission state while its label speaks about channels — interaction territory, not filed here. C8 "Can ✗": a running backup has no cancel and no progress figure — C-07. C9 "Wrk ~": diagnostics collects into a value before showing; the working state is at most one frame and does not mislead. C11 "Err ~": engine-load failure is the generic dead end — N-03. C13 "Res –": dictation inserts into the composer; the composer is the result surface, correct.

### 3.4 Group D — Lab (new in 2.2.0)

| # | Surface | Def | Emp | Wrk | Par | Err | Off | Prm | Pre | Res | Can |
|---|---|---|---|---|---|---|---|---|---|---|---|
| D1 | Lab task list | ✓ | – | – | – | – | – | – | **✗** | – | – |
| D2 | Lab OCR page | ✓ | – | ✓ | ~ | ✓ | – | – | ✓ | ✓ | **✗** |
| D3 | Lab audio page | ✓ | – | ✓ | – | ✓ | – | ✓ | **✗** | ✓ | ~ |

D1 "Pre ✗": both cards carry the same unconditional «جاهز» pill (`LabScreen.kt:107`) even when the audio task cannot run without a speech model; the card states no prerequisite. This is the surface half of interaction F-06 and the state half of fresh-install C4 — C-04. D2 "Can ✗": the working state has no cancel; leaving the page is the only stop and the screen does not offer it (`LabOcrScreen.kt:191-205`). D2 "Par ~": an empty OCR success is drawn in error colour with no retry inside the branch (`LabOcrScreen.kt:206-218`) — C-09 concurs with journey P2-3. D3 "Pre ✗": the missing-model state exists but its only action is dead — C-01. D3 "Can ~": cancel exists and calls `job?.cancel()`, but the strip does not change until the coroutine reaches a cancellation point (interaction F-02); the cancelled state itself is honest when it lands.

### 3.5 Group E — first run

| # | Surface | Def | Emp | Wrk | Par | Err | Off | Prm | Pre | Res | Can |
|---|---|---|---|---|---|---|---|---|---|---|---|
| E1 | Onboarding privacy | ✓ | – | – | – | – | – | – | – | – | – |
| E2 | Onboarding language | ✓ | – | – | – | – | – | – | – | – | – |
| E3 | Onboarding model + smoke test | ✓ | ✓ | ✓ | ✓ | ✓ | – | – | ✓ | ✓ | ~ |

E3 is the strongest state surface in the app: typed download failure reasons with retry (`OnboardingScreen.kt:549-568`, `downloadReasonText` 750-772), unknown-size indeterminate bar (`:528-539`), verifying word (`:540-548`), metered question + declined note (`:400-428, 570-572`), and a smoke test with ready / running+cancel / failed+retry / Latin-only mismatch+Arabic retry / answer states (`:667-748`). E3 "Can ~": the model download cannot be paused or cancelled from onboarding (same class as C-07; journey P1-7 for downloads). E3 "Emp ✓": an empty catalogue has its own recommendation reason (`models_recommended_why_empty_catalogue`).

### 3.6 Group F — cross-cutting

| # | Surface | Def | Emp | Wrk | Par | Err | Off | Prm | Pre | Res | Can |
|---|---|---|---|---|---|---|---|---|---|---|---|
| F1 | Download notifications | – | – | ✓ | – | ✓ | – | ✓ | – | ✓ | ✓ |
| F2 | Copy / share confirmations | – | – | – | – | **✗** | – | – | – | ✓ | – |
| F3 | Unknown-page fallback | – | – | – | – | **✗** | – | – | – | – | – |

F1: two channels (progress, results), separate ids per outcome including speech 4105/4106 and embedding 4107/4108 (`DownloadNotifications.kt`); the progress notification cancels the download, the result notification only opens the app (C-06). F2: copy confirms inline; **share has no failure state at all** — `startActivity(Intent.createChooser(…))` is unguarded (`LabResultField.kt:101-109`), so where no share target resolves the tap does nothing and says nothing (N-07). F3: a pushed page id that contributes no page is closed by a `LaunchedEffect` with no message (`SirrakApp.kt:67-76`); it is indistinguishable from a back press. This is the mechanism behind C-01.

### 3.7 What the matrix says as a whole

Counted over the 45 surfaces and the ten state columns where each applies — a raw count over 450 cells, not a weighted score: **✓ 187 · ~ 14 · ✗ 7 · ? 2 · – 240**. The shape of the gaps is consistent, and worth naming before the findings:

1. **The app is better at "failed" than at "failed, now what".** Typed failure copy is everywhere (downloads, onboarding, backup, diagnostics, HF, media receipts, chat, Lab). What is missing is the next action *inside* the failure state: voice engine load (N-03), a dead library CTA (C-01), share (N-07).
2. **Prerequisite states are the weak spot, not error states.** The two states that most mislead are both prerequisites: Lab cards claim «جاهز» with no speech model (D1), and the audio page's prerequisite action is dead (D3).
3. **Nothing important is absent — except at the edges.** Every primary tab has its ordinary states; the missing ones are those that only appear after something else broke first (OCR preview decode, share target, unknown page).
4. **Success states are honest everywhere read.** No invented percentages, no fake progress, no fabricated numbers; unknown totals fall back to indeterminate (`OnboardingScreen.kt:528-539`, `Downloads.kt`). That is the 2.x standard holding.

## 4. Findings

### 4.1 New findings (filed here for the first time)

#### N-01 — P1 — The app misspells its own name «سرّاق» (thief) in the voice module's privacy copy

**Sees.** In Settings → الصوت and in dictation/read-aloud copy the product is written **«سرّاق»** — with shadda and doubled rāʾ — which is the Arabic word for *thief*. Four shipped strings: the dictation source privacy note (`feature/voice/src/main/res/values/strings.xml:39`), the Hugging Face source body (`:41`), the "no offline Arabic voice" status (`:129`), and the read-aloud note (`:133`). The canonical name is «سِرِّك» (`app_name` in `app/src/main/res/values/strings.xml`; `PRODUCT.md:73` "Sirrak (سِرِّك, your secret)").

**Thinks.** Worst honest reading: *"this screen was not written by the people who made the app"* — a privacy paragraph that gets the product's own name wrong, in the module that asks for microphone and speech-model consent, reads as a copycat or a machine translation. The correct name is the product promise ("your secret"); «thief» is its exact opposite. Whoever notices cannot un-notice it on the very screens that assert local processing.

**Good/bad.** Bad. Trust copy is the one place where a typo is not cosmetic.

**Why the gates missed it.** `values-en` spells "Sirrak" correctly, so AR/EN parity and dead-string gates pass; the copy gate compares presence and claims, not orthography. The same wrong form also appears in three JVM test fixtures, which is how it keeps being copied forward.

**Smallest honest fix.** Replace «سرّاق» with «سِرِّك» in those four strings (AR only; EN untouched). Then one repo-wide brand-term check in the copy gate asserting every `values*/strings.xml` occurrence of the name matches `app_name`. Same family: `feature/models/src/main/res/values/strings.xml:98` writes «سِرّك» without the kasra in the first-run privacy sentence — normalise in the same pass.

**Disposition: fix-now.** Copy-only, S.

#### N-02 — P1 — The network-purpose count still contradicts itself on two surfaces after the About fix lands

**Sees.** The About statement in the shipped tag lists **three** network requests: «الطلبات الشبكية الثلاثة — تنزيل نموذج، بحث في Hugging Face، فحص ترويسة GGUF محدود…» (`app/src/main/res/values/strings.xml:12`; EN:15 "Only three requests"). The registry has **four** endpoints: `model_download`, `direct_link`, `hf_search`, `hf_probe` (`app/src/main/assets/config/app.json:47-80`). That About defect is filed (copy seat P0-1) and a fix is already in the worktree (*worktree*: About AR/EN now say four). But the same undercount lives on two surfaces the pending fix does not touch:

- Privacy page note `privacy_note` lists model download, HF search/open-repo and the capped GGUF probe — **no direct-link download** (`feature/privacy/src/main/res/values/strings.xml:17`).
- First-run privacy step `onboarding_privacy_network` says the only background connection is a model download you started, and otherwise "only when you ask — Hugging Face search or a file-header probe": again three (`feature/models/src/main/res/values/strings.xml:99`).

**Thinks.** Worst reading after the About fix: *"the privacy page is the old, softer version; About is the new one — which one is true?"* Two screens in one app now enumerate different sets of network purposes, and the dedicated privacy surface is the one that understates. For a brand whose promise is "nothing leaves the device except what you can name", that is a trust break, not a wording nit.

**Good/bad.** Bad, and *worse* the moment the About fix ships alone — which is the current plan in the tree.

**Smallest honest fix.** Reword both notes to the same four purposes and derive the enumeration from one source: one string or string array built from `app.json`'s endpoint list, used by About, Privacy and onboarding; extend `scripts/claims.ps1` to compare the number and names of purposes in shipped copy against the registry, so the three surfaces cannot drift again. A shorter sentence ("the four requests About lists") still needs the one source; do not hand-write the count twice.

**Disposition: fix-now, together with copy P0-1** — do not ship the About fix alone.

#### N-03 — P2 — Speech engine-load failure is a generic, dead-end state

**Sees.** When the transcription engine fails to load its model, Settings → الصوت shows the status «تعذّر التحميل» (`dictation_status_failed`) under the selected model. The row is not tappable (no `onClick` at `VoiceSettingsSection.kt:100-103`), gives no reason and offers no retry. In chat, dictating then fails with a reason-bearing strip («تعذّر تشغيل المحرّك» plus reason) but the only action is «إغلاق» (`DictationControls.kt:397-421`); the settings door appears only for `SpeechReasons.NO_PERMISSION` (`DictationActions.kt:13`). The only recovery the UI makes discoverable is deleting and re-adding the model.

**Thinks.** *"The download was bad / the app is broken."* The state says "couldn't load" but names neither what could not load nor what to do; the plausible options are reinstall (losing the model), choose another model, or stop using dictation. On a release whose Lab audio task also depends on a speech model, "couldn't load" is the exact sentence that should carry a retry.

**Good/bad.** Bad — honest but terminal. P2 (not P1): reinstall recovers, and the main path works when the model loads.

**Smallest honest fix.** Two lines, no new surface: (a) map `TranscriptionStatus.FAILED` to the stored failure reason (the same `SpeechReasons` catalogue the sheet already localises) and show it under the row; (b) add one «إعادة المحاولة» action calling the existing `suspend fun load(model)` (`core/speech/.../Transcription.kt:44`) — the status flow then moves FAILED → LOADING → READY. Add `ENGINE_LOAD_FAILED` to `wantsSettingsAction` so the chat strip can route to this row.

**Disposition: fix-now (S).**

#### N-04 — P2 — OCR preview can fail silently, leaving an unexplained empty area above an enabled action

**Sees.** After picking an image, if the preview bitmap cannot be decoded the preview composable returns early and draws **nothing** (`LabOcrScreen.kt:254-267`; the decode failure is caught and reduced to null at `:277-295`). The page still shows the extract button, enabled, with no sentence where the image should be.

**Thinks.** *"Did my pick work? Is it loading? Did the image not go in?"* The page's state is "image selected"; the visible state is "no image" — so the user presses extract blind, or picks again needlessly. The failure is rare (corrupt or unsupported image) but it is exactly where the app must say what happened.

**Good/bad.** Bad for a single-task page whose only task is image → text; empty space that means "failed" is a silent lie.

**Smallest honest fix.** Add one string — `lab_ocr_preview_failed` «تعذّر عرض معاينة الصورة، لكن يمكنك المتابعة واستخراج النص.» — with the existing pick action beside it, and render it instead of the early return; keep extract enabled because OCR does not need the preview. (The plainer alternative — state the failure and disable extract until a preview decodes — would block a working path, so the first option is the honest one.)

**Disposition: fix-now (S).**

#### N-05 — P3 — Onboarding's download button stays enabled during phases where a tap is silently ignored

**Sees.** On the model step, while the queue is QUEUED or VERIFYING the progress block already renders queued/verifying (`OnboardingScreen.kt:516-548`), yet the primary download button remains enabled — its guard excludes only DOWNLOADING (`:346-353`). Tapping it calls `downloader.start`, whose `enqueue` returns immediately for QUEUED, DOWNLOADING and VERIFYING (`core/models/.../Downloads.kt:260-267`). Nothing happens, and nothing says why.

**Thinks.** *"The button is broken / my tap did not register."* One ignored tap is small; it is also the first button a first-run user ever presses, which is where "does this app respond?" gets answered.

**Good/bad.** Mildly bad. P3.

**Smallest honest fix.** Make the button's enabled predicate false whenever `downloadActive` is true (that value already exists at `:127-129`) and draw the retry action only for FAILED. One line.

**Disposition: fix-now (trivial).**

#### N-06 — P3 — HF search shows the previous query's results under the new query for the debounce window, with nothing marking them stale

**Sees.** Type in the HF search field: the query text changes immediately (`HfSearchSession.onQueryChange` only assigns `query`, `HfBrowseSession.kt:97-99`), but the phase and the result list keep the previous search until the 400 ms debounce fires and the next call flips the phase to LOADING (`HfBrowseScreens.kt:112`, session `:129-137`, `:187`). So for that gap the screen says "query X" while showing results of query X-minus-k, and the only note is «يبحث تلقائيًا بعد توقّفك عن الكتابة.» (`hf_search_debounce_note`).

**Thinks.** Reading the list inside the window: *"these are my results"* — and can open a repo or start a download for a model that does not match the query on screen. The window is ≈0.4 s before the request plus time to first byte, so most users never see it; the risk is real on a slow device and for an accessibility user reading the list by focus.

**Good/bad.** Mild. P3, and a clean instance of "the state the screen represents" lagging "the state the program is in".

**Smallest honest fix.** Use the existing `lastRequest` field (`HfBrowseSession.kt:95`): when the query/filters no longer match it and the phase is LOADED, render a one-line stale note («النتائج من البحث السابق») over the list — or set phase to LOADING synchronously in `onQueryChange`. The first keeps content and is more honest; pick one.

**Disposition: defer (P3).**

#### N-07 — P3 — Lab share can fail with no state at all; copy confirmation is invisible to a screen reader

**Sees.** «مشاركة» in a Lab result calls `context.startActivity(Intent.createChooser(…))` with no catch and no failure copy (`LabResultField.kt:101-109`). On a device with no activity resolving the intent (rare, real on stripped builds) the tap does nothing. Separately, copy success is a normal `Text` for 1.8 s (`LabResultField.kt:85-95`) that is not a live region, so TalkBack reads nothing.

**Thinks.** Share: *"the share button is broken."* Copy: a screen-reader user believes copy failed (same underlying gap as interaction's a11y deferral #3).

**Good/bad.** P3. Chat's export and the reports/diagnostics shares do have explicit COPIED/SHARED/FAILED states — Lab is the odd one out.

**Smallest honest fix.** Wrap the chooser in `runCatching`; on failure show one note «تعذّرت المشاركة على هذا الجهاز.» and keep the text selectable. Add `statusLiveRegion()` to the copy confirmation — one modifier, already used elsewhere for exactly this.

**Disposition: fix-now (S); a11y seat may own it, filed here because it is a state gap.**

#### N-08 — P3 — Lab audio's availability is a one-shot snapshot; a model installed while the page is open never changes the page

**Sees.** `val availability = remember(service) { service.availability() }` (`LabAudioScreen.kt:66`) is computed once per service instance and never observed. Speech-model installs are app-scoped and continue after the user leaves Settings (`AppSpeechModelInstaller`: leaving the Settings page does not kill a download that already started). If the user starts a speech-model download, leaves Settings and opens Lab → audio while it is still running, the page keeps the "needs a model" state even after the model lands; re-entry is required to notice.

**Thinks.** *"It still says I need to download the model, and I did."* The completion notification can make it worse: the app says both.

**Good/bad.** Mild P3 (re-entry fixes it; rare interleaving).

**Smallest honest fix.** Collect the speech-model store's models flow in the page (the store is already flow-shaped for other consumers), or re-read on ON_RESUME via a lifecycle observer — the smallest change is a `LaunchedEffect(Unit)` re-reading availability on resume.

**Disposition: defer (P3).**

#### N-09 — P3 — Model detail's measurement row stays tappable while the measurement it starts is running

**Sees.** The "measure on this device" row accepts taps while a run is in progress; the inner `measure()` returns early when already measuring (`ModelDetailPage.kt` measurement section), so a second tap is silently dropped. The row itself keeps its normal look; the state line above it («جارٍ القياس… ثلاث جولات») is the only signal.

**Thinks.** *"It ignored me"* — the same ignored-tap class as N-05, in a rarer place.

**Good/bad.** Mild P3.

**Smallest honest fix.** Disable the row while `measuring` is true (one modifier), so the state line and the affordance agree.

**Disposition: fix-now (trivial, batch with N-05).**

### 4.2 Convergent findings — filed elsewhere, concurred here with state evidence

These are **not new defects**. They appear because the state lens reaches the same place by a different route; each row adds what the state view contributes and points at the owning report. The council should count each once, under the owning report's ID.

| # | Sev | The state fact this pass verified | Owned by | State-view addition |
|---|---|---|---|---|
| C-01 | **P0** | Lab → audio with no speech model shows «تحويل الكلام يحتاج نموذجًا صوتيًا…» + «فتح المكتبة»; the CTA pushes `PageIds.MODELS`, no module contributes that page id, so the shell's unknown-page fallback closes the page with no message (`LabAudioScreen.kt:123-132`, `LabPlugin.kt:67` shipped, `Pages.kt:25`, `SirrakApp.kt:67-76`). Device-confirmed in fresh-install C1; the dead route and the silent fallback are source-verified here. | interaction F-01; fresh-install C1 | The page's **only** remedial action is this dead one; the fallback surface (F3) is itself state-less, so a real user path ends in a blank frame — that pairing is why this is P0 rather than a dead-code nit |
| C-02 | **P1** | Onboarding step 3 puts the primary download CTA below the first viewport; nothing above the fold signals that an action exists further down | fresh-install C2 | The step's state is "recommendation shown", but the *actionable* state is off-screen — on first run, the model step reads as informational |
| C-03 | **P1** | Library → Models first viewport shows the install/import area and no catalogue card; the catalogue is reached only by scrolling | fresh-install C3 | The segment's default state and its "there is a model for you" state are in different viewports |
| C-04 | **P1** | Both Lab cards carry an unconditional «جاهز» pill even when the audio task's prerequisite is missing (`LabScreen.kt:107`) | interaction F-06; fresh-install C4 | D1 in the matrix: the task list's status state is *false* for one of its two tasks; the card says a thing the page then contradicts |
| C-05 | **P2** | Chat's no-model empty state says "get a model" even when a model is installed but the engine is unloaded — one sentence for two different prerequisites | journey P2-1 | A2: the empty state's copy does not branch on the prerequisite it is representing |
| C-06 | **P2** | Both download notification outcomes open `MainActivity` only; the notification promises a result and lands on whichever screen was last open | interaction F-10 | The result state after leaving the app has no destination state of its own; the only way to see what happened is to remember where Downloads lives |
| C-07 | **P2** | Backup's working state has no progress figure and no cancel (`BackupPlugin.kt` Working branch) | journey P1-7 | C8 "Can ✗": the state is honest ("working") but inert; every other long operation in the app has either a percent or a cancel |
| C-08 | **P2** | Deleting a model while a download of it is queued/running is destructive and not framed that way in the confirmation copy | interaction F-04 | The delete dialog's state does not branch on "download in flight"; the user only learns from the Downloads list afterwards |
| C-09 | **P2** | OCR success-with-empty-text renders `lab_ocr_empty_result` in error colour inside the Done branch, with no retry in that branch (`LabOcrScreen.kt:206-218`) | journey P2-3 | D2 "Par ~": "success" and "failure" share one visual state; the retry exists only two branches away |
| C-10 | **P2** | The HF repo page's download CTA is gated on a downloads page that does not exist; the shipped notice tells the user to follow progress "from the downloads page" | interaction F-05 | B6: the repo page's post-enqueue state points at a surface the app cannot show; the worktree fix (Library → Downloads segment) is the right direction |
| C-11 | **P2** | Cancelling the dictation model picker surfaces the `IMPORT_EMPTY` failure sentence instead of "cancelled" (`VoiceSettingsSection.kt:75-96`) | interaction F-08 | A cancelled state is represented as an error — the one state whose honesty matters most for a file picker |
| C-12 | **P2** | Onboarding's download runs outside the download queue, so its progress is invisible in Library → Downloads while it runs | journey P0-1 (in its own ranking) | E3: the early state is correct on-screen but absent from the app's single download ledger — two sources of truth for "what is downloading" |
| C-13 | **P3** | The audio Lab page shows no "leave page = lose the run" guard; returning to the task list shows no in-flight indication | journey P0-2 | D3 "Wrk": the running state has no representation outside the page that owns it — the task list's state matrix has no "task running" cell at all |
| C-14 | **P3** | Library → Downloads installed rows pass `onOpen = {}` and `selected = false`, so a card that looks tappable does nothing (`LibraryScreen.kt` downloads segment) | interaction F-03 | B2: the row's affirmative state (installed) has a dead affordance — the only such row state in the library |
| C-15 | **P3** | Queued downloads are drawn with the same "downloading" language and bar as active ones | interaction F-11 | B2 "Par ~": partial/queued is represented in the same colour as working; the phase word is the only distinction |
| C-16 | **P3** | Voice settings' add-model row and installed-list actions are gated by `busyAny` with silent no-op handlers | interaction F-12 | C11: a disabled-looking-but-enabled row; the state "busy" is not reachable from that row's appearance |

**Counting.** This table carries 16 rows: 1 P0 (C-01), 3 P1 (C-02..C-04), 8 P2 (C-05..C-12), 4 P3 (C-13..C-16). Combined with §4.1's nine new findings: **25 distinct ranked rows — P0 1, P1 5, P2 10, P3 9** (of which 9 are new here; the rest are counted once, under their owners). See §8.

## 5. Cross-cutting observations from the matrix (not separate findings)

**O-1 — "False ready".** Three surfaces assert readiness before the program can honour it: Lab cards («جاهز» with no speech model, C-04), the engine chip in the chat top bar when the installed model is unloaded (C-05), and onboarding's installed note if the import is still pending (untested edge, not filed). The shared fix is a rule, not a patch: every affirmative status word must be computed from the same predicate the action will test, and where the two are different objects (task card vs page availability, chip vs engine status) the card must render the *page's* predicate.

**O-2 — Error states name the failure but not the exit.** Surveyed every error branch rendered in 2.2.0: downloads, onboarding, chat, backup, diagnostics, HF, media, Lab, dictation, RAG. Copy is typed and localised almost everywhere — but an inline next action exists in only some: download retry ✓, onboarding retry ✓, chat remedy by class ✓, backup failed ✓ (retry), diagnostics ✓ (re-share), HF ✓ (retry/clear), media receipt → retry ✓, Lab OCR failed ✓ retry, Lab audio failed ✓ retry. Dead ends and weak ends are exactly the ones filed: N-03 (voice engine load), C-01 (model missing), C-10 (downloads page missing), N-07 (share), C-09 (empty OCR inside Done). This is a rule the codebase already follows in seven of twelve places.

**O-3 — One-shot reads of mutable services.** Two surfaces snapshot a service in composition instead of observing it: Lab audio's `availability()` (N-08) and onboarding's device profile (`OnboardingScreen.kt:131`; it has a `refreshKey` that is bumped after a successful model import, so the snapshot is refreshed on the path the code knows about — the profile genuinely does not change during onboarding, so no finding). The audit rule: any `remember(service) { service.someState() }` whose value can change while the screen is on top is a stale-state bug waiting for its interleaving. Only one instance is user-visible today (N-08); the rest are deliberate caches.

**O-4 — Silent fallbacks that render nothing.** Four places in 2.2.0 turn an unreachable/failed branch into an empty screen or no-op rather than a sentence: the shell's unknown-page close (F3/C-01), OCR's preview early return (N-04), the unguarded share chooser (N-07), and the downloads-row no-op (C-14). Each is individually rare; together they are the class where the user cannot distinguish "nothing to show" from "the app failed to show it".

**O-5 — Numeric consistency across states.** Lab's card says the audio limit in Arabic-Indic digits («١٠ دقائق» / «١٠٠ ميغابايت») while the picker enforces and restates it in Latin digits (copy seat P2-1). The state lens adds: the same screen therefore presents the limit twice in two numeral systems; a user who reads only one of the two may believe the other. Fix once, in the string source.

**O-6 — Announcements.** Errors and phase changes are announced with `statusLiveRegion()` in most modern surfaces (onboarding download/verify/fail, chat save banner, failure strips, Lab audio chunk progress), which is why the a11y story is mostly good on states. The exceptions are the *confirmations* (Lab copy, N-07) and the copy of some success notes. The pattern is already implemented; the gap is coverage, not design.

## 6. Verified-good ledger — states that need no action

Recorded so the council does not re-audit them, and so "no finding" is evidence rather than silence.

| Surface | Why it is good |
|---|---|
| HF search (B5) | All six phases distinct and drawn: idle, loading, BLOCKED (offline / metered declined, with the reason), FAILED (retry), LOADING_MORE with old page kept, LOADED incl. empty-with-clear-chips; debounce note permanent. Only the debounce window is weak (N-06) |
| HF repo (B6) | LOADING, FAILED, TOKEN_REQUIRED (with the token door), BLOCKED, gated-probe failure states, download section; sizes and caps stated before action |
| Download notifications (F1) | Two channels, per-outcome ids, progress notification is the only one with cancel; result notification honest (window 4105/4106, embedding 4107/4108). No fake percent |
| Downloads row states (B2) | queued/downloading/verifying/paused/completed/failed/restore-problem all represented with typed reasons and retry; notification-permission note present |
| Onboarding model + smoke test (E3) | The richest state surface in the app (see §3.5): typed failures, unknown size, verifying, metered consent, installed note, smoke test ready/running+cancel/failed/mismatch, empty-catalogue reason |
| Chat turn states (A4–A10) | streaming, stopped-with-continue, typed engine failure with per-class remedy, truncation, interrupted-after-process-death, language mismatch — each with distinct copy |
| Chat save failure (A7) | Banner with retry and export — the 1.1.0 P0-5 defect properly closed, including a live region |
| Document scope + citations (A12) | picker empty/large-refusal, embedding-missing action, importing note, citations, retention choices, import rejection mapping |
| Attachments + shared text (A13) | unavailable-line copy, shared-text validation, preparation states |
| Dictation (A14/C13) | recording elapsed/level, transcribing, permission rationale, reason-bearing failure strip; only the failure *route* is weak (N-03) |
| Speech source sheet (C12) | checking, variants with too-large rows, install percent + unknown size, verifying, done, failed, cancel-install; offline and metered reasons |
| Privacy audit + AI reports (C5/C6) | declared endpoints vs recorded calls, empty states, clear share COPIED/FAILED |
| Backup / diagnostics (C8/C9) | typed created/restored/failed; diagnostics SHARED/COPIED/FAILED |
| Media shelf (B3) | per-kind empty notes, receipts, image viewer Loading/Failed/Ready, transcript dialog states, access switch gating |
| Documents shelf (B4) | statuses, plural details, retry, delete dialog, rejection sentence, reindex note |
| Settings root / appearance / language (C1–C3) | doors, one expanded door, theme + font scale applied live; nothing to mislead |
| About + licences (C7) | licence count from registry, missing-text fallback in the sheet |
| Shell page stack (A1) | top-page-only rendering, back behaviour, bottom bar hidden while a page is open — correct; only the unknown-page fallback is silent (F3) |

## 7. Honest nulls

What this pass did not establish, and will not assert:

1. **No device session by this seat.** The serial (`emulator-5558`) was reserved for the fresh-install runner; every device claim is borrowed and attributed to `fresh-install.md` / `journey.md`. The release-record smoke (`docs/71:111-120`) is a scripted pass, not this seat's observation.
2. **No screenshots.** Contrast, clipping, RTL geometry and font-scale behaviour are cited from `interaction.md` where peer-verified, otherwise unverified. The matrix is a code-reading truth table plus borrowed device evidence.
3. **Matrix cells are presence-and-shape judgments**, not pixel observations. A ✓ means "the state exists and the program behind it can honour it", as read in the tag; it does not mean the state was seen on a screen. Cell counts (`✓187 · ~14 · ✗7 · ?2 · –240`) are raw, unweighted, and should not be quoted as a score.
4. **Three "?" cells** (A11 working, C5 error, and the E4 memory question below) are marked rather than guessed.
5. **Slow/constrained device behaviour** — slow storage, memory pressure during OCR/transcription, TalkBack reading of long lists — was not observed; the E4 memory figures (488 MB engine / 572 MB UI-test / 745 MB audio upper bounds) are instrumented upper bounds, not PSS, and prove no ≤250 MB envelope.
6. **Arabic quality** is out of scope for a state audit: OCR accuracy was fixture-only in the release record, transcription quality is explicitly not claimed, and this report asserts neither.
7. **RTL at 200 % on the Lab pages** was not captured (`docs/71` §7 says the same); no finding is derived from it.
8. **What the user thinks is inference.** No usability session, no analytics (the app has none by design), no support transcripts. Every "Thinks" line is the worst honest reading of the copy and layout — labelled as such so the council can weigh it as argument, not data.
9. **The working tree moved under this report.** Line numbers are tag-accurate; *worktree* claims were true when read and may have changed. Re-read before patching.
10. **No claim about why a defect exists** (design vs regression vs missing test) beyond what the code shows; causes are named only where a gate or test is identifiable.

## 8. Counts, order and the question for the council

**New findings (this file): 9** — P0 0 · P1 2 (N-01, N-02) · P2 2 (N-03, N-04) · P3 5 (N-05, N-06, N-07, N-08, N-09).

**Convergent rows: 16, counted once under the owning report** — P0 1 (C-01) · P1 3 (C-02, C-03, C-04) · P2 8 (C-05..C-12) · P3 4 (C-13..C-16). **Combined, deduplicated headline: 25 rows — P0 1 · P1 5 · P2 10 · P3 9.**

**Distinct after merging with peers: no new P0; the state pass adds no P0.** Its top contribution is N-02 (a trust-count contradiction that shipping copy P0-1 alone would *create*) and N-01 (the brand misspelling); its sharpest P2 is N-03 (engine-load dead end, which the matrix shows is the voice module's only actionless failure state).

**Order I would fix them in** (smallest total trust per unit of work first):

1. **N-02 + copy P0-1 together** — one source for the network purposes, three surfaces, then the claims gate. Do not ship the About fix alone.
2. **N-01** — four AR strings + brand-term gate; zero risk, pure trust.
3. **C-01** — route the audio prerequisite to the room that owns speech models (Settings → الصوت) and reword the two audio strings; add a JVM guard that every pushed page id resolves to a contributed page, and delete or contribute the dead ids.
4. **N-03** — reason + retry for engine load, plus the settings route for `ENGINE_LOAD_FAILED`.
5. **N-04, N-05, N-07, N-09** — one-string/one-line fixes; batch as a copy-and-guards pass with N-01.
6. **N-06, N-08** — defer to 2.2.2 unless the fix batch is open anyway; both are one-liners with a visible state improvement.

**The question this report puts to the council:** I ranked two *honesty* defects P1 that no peer filed — the product's own name misspelled as "thief" in its privacy copy (N-01), and a network-purpose count that will contradict itself across three screens the day the About fix ships (N-02). Both are copy-level but neither is cosmetic: they damage exactly the claim 2.2.0 is sold on. Is the council willing to hold the About fix until N-02 lands with it, and to treat a brand-name/trust-copy lint as release-gate work rather than polish? My recommendation: **yes to both**; they are small, testable, and they are the cheapest trust the release can buy.

## Appendix A — exact Arabic quoted in this report

| Resource | Arabic (shipped tag) |
|---|---|
| `app_name` | سِرِّك |
| `privacy_statement` (EN "Only three requests") | لا يرسل سِرِّك محادثاتك أو ملفاتك إلى أي خادم. الطلبات الشبكية الثلاثة — تنزيل نموذج، بحث في Hugging Face، فحص ترويسة GGUF محدود… |
| `privacy_note` | *(paraphrase — see N-02; the note enumerates three purposes and omits the direct-link download)* |
| `onboarding_privacy_body` | سِرّك يبقى على جهازك: لا حساب، لا تتبّع، ولا تُرسل محادثاتك أو صوتك أو مستنداتك إلى أي خادم. |
| `onboarding_privacy_network` | لا يتصل التطبيق بالشبكة في الخلفية إلا لتنزيل نموذج بدأته أنت؛ يستمر التنزيل بإشعار بعد مغادرة التطبيق. غير ذلك: لا اتصال إلا عند طلبك — بحث Hugging Face أو فحص ترويسة ملف. |
| `lab_ready` | جاهز |
| `lab_task_audio_limits` | ملف واحد حتى ١٠ دقائق وبحجم ١٠٠ ميغابايت. تحويل الكلام يحتاج تنزيل نموذج من المكتبة أولًا. |
| `lab_audio_need_model` | تحويل الكلام يحتاج نموذجًا صوتيًا. نزّله من المكتبة أولًا. |
| `lab_audio_open_library` | فتح المكتبة |
| `lab_ocr_empty_result` | لم نجد نصًا في هذه الصورة. جرّب صورة أوضح. |
| `lab_audio_chunk_progress` | الجزء `%1$d` من `%2$d` |
| `lab_audio_cancelled` | أُلغي التحويل. لم يُحفظ أي ملف. |
| `lab_result_copied` | نُسخ النص |
| `dictation_status_failed` | تعذّر التحميل |
| `dictation_source_privacy_note` | …«سرّاق»… *(fragment, preserving the shipped misspelling; see N-01)* |
| `hf_search_debounce_note` | يبحث تلقائيًا بعد توقّفك عن الكتابة. |
| `save_failed_banner` | لم تُحفظ المحادثة على هذا الجهاز. تحقّق من المساحة، ثم أعد المحاولة أو صدّرها. |
| `model_timing_measuring` | جارٍ القياس… ثلاث جولات |

*Ellipses mark excerpts, not omitted words inside a sentence; the two paraphrased rows are labelled. Arabic is quoted with its shipped diacritics, including where the diacritics are the defect (N-01).*

## Appendix B — peer cross-reference map

| Mine | Peer ID | Relationship |
|---|---|---|
| N-01 | — | new; overlaps no peer finding (the copy seat's network count was P0-1; the brand name was not filed) |
| N-02 | copy P0-1 | extension: same root cause, two more surfaces; must ship together |
| N-03 | interaction F-xx (dictation route gap) / journey P1-6 | related but distinct: those are model-missing routes; this is engine-load failure |
| N-04 | — | new |
| N-05 | — | new; same class as interaction F-12 silent taps, different surface |
| N-06 | — | new |
| N-07 | interaction deferral #3 (a11y, copy confirmation) | partial overlap, filed here as a state gap incl. share failure |
| N-08 | — | new |
| N-09 | — | new; same class as F-12 / N-05 |
| C-01..C-16 | see the Owned-by column in §4.2 | same defects, one count each, owned by the peer report |

*End of report. One file, one seat, one lens: 45 surfaces, 25 ranked rows, 10 honest nulls. The states that matter most in 2.2.0 are not missing — they are present, typed and honest — except where a prerequisite is involved. That is the finding worth carrying into 2.2.1.*

