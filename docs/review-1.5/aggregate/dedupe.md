# Sirrak 1.5.0 UI/UX review — aggregate, dedupe and proposed scope

Aggregator: this document merges the nine reviewer reports in build/ux-audit/review-1.5/reports. It does not re-review the app, re-open captures as new evidence, or add findings. Every row below is traceable to a reviewer finding ID; the evidence pack is cited only where a reviewer's claim needed checking against the pilot README or manifest.

- Review cycle: 1.5.0. Build under review: signed 1.4.0 (versionCode 20), libre, commit 2e0f488, emulator-5556, 1080x2400 @420 dpi, Arabic RTL.
- Inputs: R1-chat-workspace.md, R2-library-downloads.md, R3-media-documents.md, R4-hf-acquisition.md, R5-settings-model-config.md, R6-onboarding-shell.md, R7-first-contact.md, R8-a11y-rtl.md, R9-visual-craft.md; pilot/README.md, pilot/manifest.csv (checked, not re-reviewed).
- Merge rule: one UID per mechanism/cause. Same symptom on two surfaces stays separate when the fix differs; one finding that names two mechanisms is assigned to its primary cause and cross-referenced.
- Severity: maximum across sources. Where reviewers disagree materially, the row says so. Severity definitions are the reviewers' (docs/33:62 as used by R2; R7 states its own).
- Structural: the fix changes a shared component, state ownership, information architecture or ordering — not copy or a single label. Needs-phone: the claim can only be settled on physical hardware. Outside-contract: explicitly marked by the reviewer; R2 is the exception (see 1.3).
- Effort scale used in the tables: S = one call site, string or component; M = shared component, state branch or one flow across 2–3 screens; L = new surface or data/schema. No UID as scoped below needs L; U-08 only becomes L if the full criteria layer and HF filtering are folded in, which this scope does not propose.

---

## 1. Counts

### 1.1 Raw findings per report

| Report | Total | P0 | P1 | P2 | P3 | Structural | Needs-phone | Outside contract |
|---|---|---|---|---|---|---|---|---|
| R1 chat workspace | 8 | 1 | 2 | 4 | 1 | 5 | 1 | 6 |
| R2 library & downloads | 10 | 0 | 3 | 5 | 2 | 2 | 1 (†) | 0 (‡) |
| R3 media & documents | 8 | 0 | 2 | 4 | 2 | 5 | 0 | 0 |
| R4 Hugging Face | 5 counted (+2 observations) | 0 | 1 | 3 | 1 | 3 | 0 | 3 |
| R5 settings & model config | 7 | 0 | 0 | 6 | 1 | 4 | 0 | 3 |
| R6 onboarding & shell | 7 | 0 | 1 | 3 | 3 | 4 | 0 | 1 |
| R7 first contact | 9 | 0 | 3 | 4 | 2 | 4 | 5 | 0 (unmarked) |
| R8 accessibility & RTL | 5 | 0 | 0 | 4 | 1 | 3 | 1 | 0 |
| R9 visual craft | 7 | 0 | 1 | 6 | 0 | 4 | 0 | 1 |
| **Total** | **66** (+2 observations) | **1** | **13** | **39** | **13** | **34** | **8** | **14** |

(†) R2-05 is the only R2 finding marked needs-phone; R2-03 needs a live Hugging Face check to falsify, not hardware.
(‡) R2 states in its evidence section that no DESIGN.md spec exists for the post-1.1.0 Library/HF surfaces and that its Library findings are therefore outside the DESIGN.md contract, citing docs/31 instead — but it does not carry an outside-contract field on any finding. Counting it strictly would add up to 9 more rows and roughly double the category; the tables below therefore report the explicit count and flag R2 separately.

### 1.2 After dedupe

| Measure | Value |
|---|---|
| Raw findings | 66 counted (+2 code/string observations, U-28/U-29) |
| Unique causes (UIDs) | **50** (R4-07 added as U-50 after the aggregate) |
| Findings folded into multi-source causes | 30, across 12 UIDs |
| Single-source causes | 38 |
| Reduction | 16 rows |
| Severity after merge (counted) | P0 1 · P1 8 · P2 28 · P3 11 (+2 observations) |
| Structural causes | 27 of 50 |
| Needs-phone causes | 7 |
| Outside-contract causes | 14 UIDs (15 raw findings) |

The severity distribution moves only where the same cause was counted twice or split: P1 13→8, P2 39→28, P3 13→11, P0 unchanged at 1. The single P0 (U-01) is the only finding in the set that a first-run user can hit on the happy path and that makes the product assert something false about itself while refusing the core action.

**Post-patch note (2026-12-04):** R4 was revised after this aggregate: its 5 counted findings are R4-01/02/03/06 plus the new R4-07 (U-50); R4-04 and R4-05 are now code/string observations, retained as U-28/U-29 but excluded from counted severities. The R4 row in 1.1 and the 1.2 totals above reflect the patched report.

### 1.3 Counting notes

- **R2-03 and R4-01 are the same defect counted twice** (HF fit hint from the smallest .gguf). Both reports are P1 and cite the same code; they merge into U-26. Raw totals therefore over-count P1 by one, and the two reviewers disagree on the structural flag (R2: no; R4: yes).
- **R9-04 is an evidence defect, not a product defect.** It is carried as U-49 at P1 because it blocks a dimension of the review, but it must not appear in the change brief as app work; its fix is a capture pass. **Resolved 2026-12-04:** true night renders 72–76 now exist (ground #0F1416); the night switch works when its chip is tapped accurately. U-49 is closed as a capture defect; no dark-mode product bug is confirmed.
- **R4-04 and R4-05 are now observation-only** (R4 separated them after this aggregate). Their causes stay listed as U-28/U-29 for a future pass, but they are not counted as observed findings and do not enter the 1.5.0 must-set on their own.
- **R6's adjacent observation** (two adopters race for one downloaded file, OnboardingScreen.kt:254-270 vs ModelAdoptionCoordinator.kt) is explicitly uncounted and unverified by R6. It is excluded here and must not enter scope as a finding; it is a test candidate.
- **R6-05's outside-contract flag is narrow** ("yes, in the narrow sense"): the ruling does not promise an import door on step 3. It is counted once, with that caveat.
- **R7 does not use the outside-contract category**; its rows are marked 0 rather than re-derived.

---

## 2. Master dedupe table

Column key: Sev = merged severity (source severities in brackets where they differ). Src = every source finding ID. Str = structural. Ph = needs-phone. Eff = effort. Evidence = primary shot/dump IDs plus the decisive code refs as the reviewers cited them.

### 2.1 Chat

| UID | Cause | Sev | Src | Str | Eff | Ph | Consequence | Primary evidence |
|---|---|---|---|---|---|---|---|---|
| U-01 | A one-word prompt is refused as too long while three context numbers appear on one screen | **P0** (R1-01 P0, R1-03 P1) | R1-01, R1-03 | yes | M | no | A "Hello" turn fails while the meter reads «157 / 1536 رمز تقديري», the copy says 2048 and the passport says «512»; the only offered recovery «إعادة المحاولة» re-sends the identical prompt. R1 itself calls the two findings one defect seen twice. | 50, 50c, 50d, 54 (+xml); ChatStore.kt:606,642-655; LlamaCppEngine.kt:417-428; strings.xml:119; ChatBudget.kt:42-61 |
| U-02 | Composer, mic, attach and send are painted under the system navigation bar while typing | P1 (R1-02 P1 / R8-04 P2, "would be P1 if reproduced") | R1-02, R8-04 | yes | S | **yes** | Measured bounds put the field at y 2227–2353 and send at [58,2232][184,2358] inside the 3-button nav strip; ENTER changes nothing for ≥30 s and only BACK restores the layout (49d). Both reviewers rely on frames the manifest marks valid=no; R8 rates confidence medium-low. | 49/49b/49c/49d (+xml); ChatScreen.kt:272,238; Common.kt:67; Shell.kt:72,79; MainActivity.kt:17 |
| U-03 | The no-model state offers only actions that cannot succeed, and the one working door is an unlabelled chip | P1 (R6-01, R7-01 P1; R1-04, R6-04 P2) | R1-04, R6-01, R6-04, R7-01 | yes | S | **yes** | «إعادة المحاولة» re-enters EngineStatus.Unloaded; onboarding promises «احصل على نموذج» in chat and the label exists only as dead code in a bypassed sheet; the chip «لا يوجد نموذج · غير محمّل» is a status pill with no verb. Fixed by one change set (gate retry on Ready; render the CTA; give the chip an action role). | 12, 33, 32, 50 (+xml); Panels.kt:89-95,246-257; ChatStore.kt:592-598,1736-1742; OnboardingScreen.kt:471; ChatScreen.kt:668-687 |
| U-04 | Streaming stats contradict themselves: one label, two speed definitions, an ETA that grows | P2 | R1-07 | yes | M | no | The same turn reports «≈ 2.7 رمز/ث» then «≈ 10 رمز/ث»; «بقي ≈ 30 ث» at 5 s becomes «بقي ≈ 40 ث» at 12 s. The final figure is decode-only, the streaming figure includes prefill, both carry the same label. | 51, 70, 51b (+xml); ChatMeter.kt:53-58; ChatBudget.kt:69-75; strings.xml:147 |
| U-05 | The model chip ellipsises to "ara…" at 130% while the status keeps full width | P2 | R1-05, R8-02, R9-05 | no | S | no | At the app's largest text size the only identifier of the loaded model collapses to four letters to protect «· جاهز على الجهاز», which is repeated in Library and the passport. Three reviewers measured the same component. | 65a, 51b, 53/54 (65a label 37x23 dp); Chat.kt:489-508; ChatScreen.kt:279-286 |
| U-06 | The model passport's filled button unloads the model; opening the Library is a text link | P2 | R1-06 | no | S | no | A user who opens a read-only facts sheet to check the context size and presses the obvious lapis button loses the loaded model. R9 independently calls this a real hierarchy inversion and withheld it only under its 8-finding cap. | 54 (+xml); Panels.kt:183-188 |
| U-07 | History rows give no sign that a conversation's last turn failed | P3 | R1-08 | no | S | no | Failed and answered conversations look identical in the drawer; the preview falls back to the user's own text and the count under-reports. | 52 (+xml); ChatHistory.kt:451-457; ChatStore.kt:1207-1214 |

### 2.2 Library, catalogue and downloads

| UID | Cause | Sev | Src | Str | Eff | Ph | Consequence | Primary evidence |
|---|---|---|---|---|---|---|---|---|
| U-08 | Library Models offers no criteria and opens on a model the device cannot run | **P1** (R2-01, R7-02 P1; R2-07 P2) | R2-01, R2-07, R7-02 | yes | M | **yes** | First card is the 1.12 GB Qwen2.5 1.5B with «لن يعمل»; the 229 MB LFM2.5 is third, below the fold and never labelled recommended; no search, filter or sort exists. The recovery dialog (U-13) is the only route from the blocked card. | 34, 01, 03, 16, 43 (+xml); LibraryScreen.kt:826-857,683-689; models_catalogue.json order; R7-02 dump 16 |
| U-09 | GGUF import is a status-shaped row inside «المحرّك», and its picker accepts every file type | **P1** | R2-02, R7-03 | yes | M | **yes** | The only bring-your-own-model door has the geometry of a read-only status row; the picker lists JPG, JSON, MP4, ZIP and labels the .gguf "BIN file"; a wrong pick can leave Sirrak. | 34, 01, 04 (+xml); LibraryScreen.kt:782-799,511; Settings.kt:60-114 |
| U-10 | A completed download leaves no record in the Downloads segment | P2 | R2-04 | no | S | no | After the banner is dismissed the queue says «لا تنزيلات جارية.» although the model is installed and verified; «تم التنزيل والتحقّق.» exists as a string but is never shown. | 26, 18b, 05 (+xml); LibraryScreen.kt:896-898,456-498; strings.xml:291,294 |
| U-11 | A running download is visible only inside Library; the shell has no badge | P2 (R2-05 no / R6-03 yes on structural) | R2-05, R6-03 | yes | S | **yes** | A 491 MB transfer is invisible from Chat; after a skip-mid-download the chat chip says no model while a model is downloading. R2 needs a phone only to check the notification channel. | 18b, 19 (+xml); LibraryScreen.kt:406-418; Shell.kt:86-108; docs/31:161,338 |
| U-12 | Downloads re-renders installed models as clickable rows that do nothing | P2 | R2-06 | no | S | no | The dump marks both rows clickable but the callback is empty; the empty copy points "below" to a catalogue that lives on another segment. | 26, 05 (+xml); LibraryScreen.kt:925-946,1084-1107; Settings.kt:60-114 |
| U-13 | The smaller-models dialog's rows look like text; its only labelled control is «لا» | P3 | R2-10 (R7-02 second half) | no | S | no | A tap on an unlabelled row starts a download; the dismiss label answers a question the dialog never asked. R7 treats this as part of its P1 recovery path; it is merged here at P3. | 16 (+xml); LibraryScreen.kt:672-751,720-734,745-749; strings.xml:328-338 |
| U-14 | RAM figures change units between surfaces; the "available now" figure has no unit | P2 | R2-08 | no | S | no | «يحتاج نحو 1,421 ميغابايت من الذاكرة، والمتاح الآن نحو 838؛» then «795 م.ب», then «792 ميغابايت», then "MB" and «ميغابايت» in one sentence. Frozen copy; needs founder sign-off before the string changes. | 01, 16, 17, 43 (+xml); strings.xml:320,330,336; values-en:298 |
| U-15 | Imported models are named from the file name and cannot be renamed | P3 | R2-09 | no | M | no | «arabic char chat 28m q8 0 guard» is the app-bar title of the model page; two similar imports are indistinguishable. | 14b, 15b, 26 (+xml); Models.kt:212-218; ModelDetailPage.kt:78 |
| U-16 | The shared row primitive gives no sign that a row opens something | P2 | R4-03, R5-01, R5-04 | yes | S | no | Settings doors, the Hugging Face door and the network-log rows all read as read-only status cards; the 41-request privacy log looks like a statistic. One chevron or trailing action on the shared component fixes all three; R5-04 is explicitly the same root cause as R5-01. | 59, 35, 13, 03 (+xml); Settings.kt:61-114; SettingsScreen.kt:62-73; PrivacySection.kt:56-88; LibraryScreen.kt:858-877 |
| U-17 | The fit pill and the explanation under it contradict each other on the same card | P2 | R7-06 | no | S | no | «يعمل بصعوبة» sits directly above «لم يتحقّق التطبيق من بيانات هذا الملف بعد، فلا يمكن الحكم.»; the same sentence appears under two different verdicts across three cards. | 02 (+xml); LibraryScreen.kt:1169-1177,1529-1542; strings.xml:317,321,325 |

### 2.3 Media and documents

| UID | Cause | Sev | Src | Str | Eff | Ph | Consequence | Primary evidence |
|---|---|---|---|---|---|---|---|---|
| U-18 | A saved document produces no acknowledgement anywhere on screen | **P1** | R3-01 | yes | S | no | The sheet closes before the import starts and the result is discarded; the page is byte-identical to the before-state, so success and "nothing happened" look the same. Whether the file was stored is still unconfirmed (C4). | 55, 57, 58 (+xml); MediaLibrarySection.kt:162-171,232-234; MediaLibrary.kt:286-291; MediaText.kt:15-21 |
| U-19 | Import doors never name their formats, the kind comes from the door, and no picked type is validated | **P1** (R3-02 P1, R7-04 P2) | R3-02, R7-04 | yes | M | no | The picker shows every file in Downloads; a .zip picked under «استيراد مستند» is stored as a document that can never be indexed, and the sheet reports the door's claim as the file's type. | 55, 56, 71 (+xml); MediaLibrarySection.kt:183-223,191; DocumentPicker.kt:24-52; MediaLibrary.kt:244-295 |
| U-20 | Retention sheet: two same-weight links, inverted confirm/dismiss roles, no cancel | P2 | R3-03 | yes | S | no | The blue 60-character "dismiss" label performs the import; the real dismiss is an outside tap; at 130% the pair stop looking like a pair. Two clickable nodes in the whole dialog, no «إلغاء». | 57 (+xml); MediaLibrarySection.kt:365,388-397 |
| U-21 | «مؤقت» is a dead end in this release and the sheet does not say so | P2 | R3-04 | no | S | no | Temporary items are never indexed and nothing links media to chat, so choosing it costs a copy and leaves nothing to show; the sentence that says so is on the shelf behind the modal. | 55, 57 (+xml); MediaPolicy.kt:73-83; PRODUCT.md:59 |
| U-22 | The default-retention control cannot change any import, while the sheet quotes it as if it governs | P2 | R3-05 | yes | S | no | Setting the default to «مؤقت» changes nothing; every production call site passes an explicit retention, so the sheet's «الافتراضي المحفوظ: احفظ · مسموح» is decorative. | 55, 57 (+xml); MediaLibrarySection.kt:251,389,394; MediaPolicy.kt:86-90 |
| U-23 | The audio door stays tappable while labelled unavailable, opens a picker, then answers with nothing | P2 | R3-06 | yes | S | no | Row is clickable at [53,1039][1027,1219] with value «غير متاح: لا يوجد نموذج تفريغ Whisper مُنزَّل.», and the reason is then suppressed. R3 infers the silent outcome from bounds and code; the tap itself is not captured. | 55 (+xml); MediaLibrarySection.kt:209-223,143-146,232 |
| U-24 | The storage line is ambiguous, unattributed, and cannot display a small import | P3 | R3-07 | no | S | no | «المساحة المستخدمة: 513 kB» with no visible item; %.0f kB means a 58 B import can never move the number — the measurement artefact behind C4. | 55, 58 (+xml); MediaLibrarySection.kt:235-237; MediaText.kt:15-21; MediaStore.kt:149-151 |
| U-25 | The Media shelf is a prose wall and its import rows carry no affordance | P2 (R9-07 P2, R3-08 P3) | R3-08, R9-07 | yes | M | no | Whisper prerequisite stated twice within 60 dp; four equal-weight paragraphs under three rows; enabled and disabled rows are told apart by absence. | 55 (+xml); MediaLibrarySection.kt:184-238; strings 211-213,227-228 |

### 2.4 Hugging Face

| UID | Cause | Sev | Src | Str | Eff | Ph | Consequence | Primary evidence |
|---|---|---|---|---|---|---|---|---|
| U-26 | The HF fit hint is computed from the smallest .gguf, not from a runnable model | **P1** (R2-03 no / R4-01 yes on structural) | R2-03, R4-01 | yes | S | no | «قد يناسب — افتح المستودع للتحقق» on 27B repositories on a ~795 MB usable budget, while a sibling 27B says «لا يناسب جهازك تقديرًا»; a failed estimate silently drops the chip. The approved wording is not the defect (docs/50 §4.2); the input is. | 21b, 23 (+xml); HfBrowserEnrichment.kt:166-178,304-318; HfBrowseLogic.kt:56-57,108-112 |
| U-27 | HF result rows omit exact size and quant | P2 | R4-02 | yes | S | no | The two numbers that decide a 0.5–2 GB download are behind every repo page; download/like counts are the only visible comparison axis. Recorded tension: docs/50 §4.1 may have deliberately narrowed the row. | 21b, 02 (+xml); HfBrowseScreens.kt:224-284,870-874; HfClient.kt:200-215 |
| U-28 | Probe copy promises an "unmetered connection" the app does not guarantee | P2 | R4-04 | no | S | no | The note says the probe runs over an unmetered connection; the very next string asks «فحص عبر بيانات الجوال؟». False network-consent copy in a metered-data product. | hf_strings.xml:56-58 (+en); HfBrowseScreens.kt:550-563,905-945; HfServices.kt:100-102 |
| U-29 | A 429 discards the known Retry-After and says "wait a little" | P3 | R4-05 | yes | S | no | The app knows the wait and invites an immediate retry that produces another 429. | HfClient.kt:155-159; HfBrowseSession.kt:163; HfBrowseScreens.kt:977-995; hf_strings.xml:28 |
| U-30 | The empty state repeats the field label and hides the query example until focus | P3 | R4-06 | no | S | no | The same sentence twice; the only syntax example appears only while the field is focused. | 09, 21 (+xml); HfBrowseScreens
| U-50 | On the HF repo page, selecting a file only tints the row; the only next step is below the fold | P2 | R4-07 | yes | S | no | The user taps one of three 10–12 GB files marked «لن يعمل», sees only a blue tint, and the download section sits below the probe/metadata/verdict stack; no `selected=true` state is exposed. | 23 (+xml); HfBrowseScreens.kt:493-541,845-901,745-765 |.kt:109-141; hf_strings.xml:9-14 |

### 2.5 Settings and model configuration

| UID | Cause | Sev | Src | Str | Eff | Ph | Consequence | Primary evidence |
|---|---|---|---|---|---|---|---|---|
| U-31 | About claims "F-Droid" for a build distributed as a GitHub APK | P2 | R5-02 | no | S | no | Every non-play flavor prints F-Droid; the one screen that answers "where did this come from?" gives a false answer, which is also the update-path disambiguator. Distribution itself is not provable from the pack (Q4). | 61 (+xml); AboutPlugin.kt:77-84; build.gradle.kts:66-70; strings.xml:229-231 |
| U-32 | Text size reports a multiplier instead of the size you get, and the 200% clamp is invisible | P2 | R5-03 | no | S | no | On a phone already at 200%, «افتراضي 100%» renders at 200% and «الأكبر 130%» changes nothing, so the control appears broken for the users who need it. The 200% state itself is derived, not captured. | 62, 63, 44 (+xml); FontScale.kt:55-71,112-123; SettingsScreen.kt:119-130 |
| U-33 | Voice is a first-run dead end: the prerequisite is jargon, controls stay live, the composer mic is unconditional | P2 | R5-05 | yes | M | no | Door reads «نقرة · لا يوجد نموذج» (a mode joined to a missing dependency); import asks for encoder/decoder/tokens found in a file manager; the mic renders in the very first chat. | 60, 59, 33 (+xml); VoicePlugin.kt:69-106; docs/31:175 |
| U-34 | The semantic-search/embedding prerequisite is hidden under a mislabelled «متقدم» door | P2 (R5-06, R7-05 P2; R7-09 P3) | R5-06, R7-05, R7-09 | yes | M | no | Document Q&A needs a .litertlm import from «متقدم»; nothing on the Media path says so, and the door summary «البحث الدلالي غير مهيأ» reads as an error. R5-06 calls it a junk drawer that no longer holds the ruling's engine controls; R7-09 says the page is coherent and only the label is wrong (C11). | 35, 38, 27, 33 (+xml); RagPlugin.kt:59-88; strings.xml:41-42,165; ChatStore.kt:227 |
| U-35 | The model page speaks engine: «الكود», bare context integers, a silent reload | P3 | R5-07 | no | S | no | Defaults "from the code"; a tap on a bare 512 reloads the engine with no busy state; the trained cap is shown, the memory consequence required by docs/31:164 is not. | 15 (+xml); ModelControlPanels.kt:107-110; ModelDetailPage.kt:142-181; strings.xml:123 |

### 2.6 Onboarding and shell

| UID | Cause | Sev | Src | Str | Eff | Ph | Consequence | Primary evidence |
|---|---|---|---|---|---|---|---|---|
| U-36 | System BACK finishes onboarding from steps 2–3, contradicting «رجوع» | P2 | R6-02 | yes | S | no | Two back controls disagree; the platform one drops the user to the launcher and the next launch restarts at «1 من 3». Code-inferred, not captured. | 31, 32 (+xml); SirrakApp.kt:47; OnboardingScreen.kt:328-331,359-362 |
| U-37 | The model step is a one-option door | P3 | R6-05 | yes | S | no | «اختر نموذجك» offers one download and no import, catalogue or Library route, while the same screen names a better model. R6 marks this outside the contract only in the narrow sense (1.3). | 32 (+xml); OnboardingScreen.kt:346-352,481-507 |
| U-38 | The language chosen mid-flow is applied only after finish, with no sign | P3 | R6-06 | no | S | no | Tapping English leaves the rest of setup in Arabic; the Settings control does the opposite and recreates immediately. English selection itself is not captured. | 31 (+xml); OnboardingScreen.kt:289-296,161-164; SettingsScreen.kt:161-166 |
| U-39 | Onboarding can never be re-run; skipped is written but never read | P3 | R6-07 | yes | S | no | No reset route although the ruling places one in Advanced; nothing in chat, Library or Settings distinguishes configured from skipped. | 35, 38 (+xml); SharedPrefsModelManagerStores.kt:55-58; Onboarding.kt:17-24; docs/31:176 |
| U-40 | Step 1 never says what the app is; it opens with a privacy essay in implementation jargon | P2 | R7-07 | no | S | **yes** | No app name or purpose before six lines naming Hugging Face and header probing; the visible «تخطّي الآن» is the easy exit into the no-model chat. | 30 (+xml); OnboardingScreen.kt:431-440; feature/models strings:97-101 |
| U-41 | Onboarding composition: the primary action moves 586 px between steps and step 1 ends in a 37% void | P2 | R9-06 | yes | M | no | "Where is Next" must be re-found on every step; the first screen reads as an unfinished form. | 30, 31, 32 (+xml); OnboardingScreen.kt:272-276,326,356 |

### 2.7 Accessibility and RTL

| UID | Cause | Sev | Src | Str | Eff | Ph | Consequence | Primary evidence |
|---|---|---|---|---|---|---|---|---|
| U-42 | Trailing Latin values reverse inside Arabic sentences | P2 | R8-01 | yes | S | no | «kB 513», «MB 36», «%100»: the unit leads the number on three surfaces, including the selected-model line at 130%. The isolation helper already exists and is used elsewhere. | 55, 64a, 67, 68 (+xml); MediaLibrarySection.kt:236; LibraryScreen.kt:1099; Accessibility.kt:53; FontScale.kt:154-157 |
| U-43 | At 130% one segmented option loses its outline | P3 | R7-08 | no | S | **yes** | «نهاري» floats unbounded beside a boxed «ليلي» and a selected pill; still tappable. R9 measured the *doubled-seam* hypothesis and withdrew it — a different claim, not corroboration (C6). | 44, 45 vs 36, 34 (+xml); Settings.kt:125-171; LibraryScreen.kt:419-444 |
| U-44 | The Arabic count noun is invariable («2 رسالة») | P3 | R8-05 | no | S | no | Ungrammatical for 2 and for 3–10 in the product's primary language; five of seven visible history rows. Frozen copy. | 52 (+xml); strings.xml:35; ChatHistory.kt:465 |
| U-45 | Disabled attachment reasons render at 4.0–4.2:1 | P2 | R8-03 | yes | S | no | The only text that explains why two rows are disabled is the faintest on the sheet, at ~14 sp, and it carries the recovery step. | 53 (+xml); AttachmentUi.kt:296-301,325; DESIGN.md:119-120 |

### 2.8 Visual craft and consistency

| UID | Cause | Sev | Src | Str | Eff | Ph | Consequence | Primary evidence |
|---|---|---|---|---|---|---|---|---|
| U-46 | "Selected" is painted in two accent families | P2 | R9-01 | no | S | no | The segmented cell uses the lapis container; the selected size and pack rows 900 px below use the turquoise container, which the contract reserves for source emphasis. | 63, 62, 01 (+xml, pixel probes); Settings.kt:149; FontScale.kt:137; ThemePackPicker.kt:48 |
| U-47 | The active conversation is marked by a floating coloured side rule | P2 | R9-02 | no | S | no | The state is marked twice (fill plus 3x34 dp rail) and the rail reads as a scrollbar; DESIGN forbids coloured side rules. | 52 (+xml); ChatHistory.kt:421,430-436 |
| U-48 | The empty chat repeats the girih mark five times and tints the hero with the action colour | P2 | R9-03 | yes | S | no | Lapis stops meaning "you can act"; suggestion rows sit 10 px off the page's 20 dp margin. | 33, 12 (+xml); Common.kt:101,105; Girih.kt:40; Chat.kt:437 |

### 2.9 Cross-cutting (evidence)

| UID | Cause | Sev | Src | Str | Eff | Ph | Consequence | Primary evidence |
|---|---|---|---|---|---|---|---|---|
| U-49 | The three "dark theme" captures are light; dark mode is unreviewed | **P1** (evidence-blocking) | R9-04 | no | S | no | Grounds probe #EFF2F6 / #F6F8FB where the contract specifies #0F1416; every dark-contrast claim in this cycle is unsupported until re-captured. Not app work — see C1. | 66, 67, 68 pixel probes; DESIGN.md:109; manifest now marks these valid=no |

### 2.10 Finding-to-UID index

R1: 01 U-01 · 02 U-02 · 03 U-01 · 04 U-03 · 05 U-05 · 06 U-06 · 07 U-04 · 08 U-07
R2: 01 U-08 · 02 U-09 · 03 U-26 · 04 U-10 · 05 U-11 · 06 U-12 · 07 U-08 · 08 U-14 · 09 U-15 · 10 U-13
R3: 01 U-18 · 02 U-19 · 03 U-20 · 04 U-21 · 05 U-22 · 06 U-23 · 07 U-24 · 08 U-25
R4: 01 U-26 · 02 U-27 · 03 U-16 · 04 U-28 · 05 U-29 · 06 U-30
R5: 01 U-16 · 02 U-31 · 03 U-32 · 04 U-16 · 05 U-33 · 06 U-34 · 07 U-35
R6: 01 U-03 · 02 U-36 · 03 U-11 · 04 U-03 · 05 U-37 · 06 U-38 · 07 U-39
R7: 01 U-03 · 02 U-08 (dialog half U-13) · 03 U-09 · 04 U-19 · 05 U-34 · 06 U-17 · 07 U-40 · 08 U-43 · 09 U-34
R8: 01 U-42 · 02 U-05 · 03 U-45 · 04 U-02 · 05 U-44
R9: 01 U-46 · 02 U-47 · 03 U-48 · 04 U-49 · 05 U-05 · 06 U-41 · 07 U-25

---

## 3. Cross-cutting themes

**T1 — Doors without handles (U-03, U-08, U-09, U-13, U-16, U-23, U-25, U-33, U-34).** One row primitive is used for navigation, action, status and "unavailable", with no chevron, no trailing action and no pressed cue — and a clickable container still consumes the tap when its callback is empty (R2-06, R2-10, R4-03, R5-01, R5-04, R5-06, R9-07). The user cannot tell a door from a read-out, which is why the HF door, the GGUF import, the privacy log, the Voice page and the embedding prerequisite all fail at the same seam.

**T2 — Actions that cannot succeed, and outcomes with no receipt (U-03, U-10, U-12, U-18, U-22, U-23, U-29).** In each case the control is enabled because state is not consulted (retry with no engine; default retention with no call site; installed rows with an empty lambda; audio with no Whisper; retry against a known Retry-After), and when it fails the message is suppressed or identical to success (R1-04, R3-01, R3-05, R3-06, R4-05, R6-04). This is the pattern behind the P1 first-run failures, not a set of unrelated bugs.

**T3 — Numbers that argue with each other (U-01, U-04, U-14, U-17, U-24, U-26, U-42).** Each surface formats its own quantity from a different source: the banner says 2048, the meter 1536, the passport 512 (R1-01/R1-03); the pill says «يعمل بصعوبة» while the reason says the file cannot be judged (R7-06); RAM is م.ب, ميغابايت, MB and unitless (R2-08); the fit hint is a file floor presented as a device verdict (R2-03/R4-01). The trust layer is arithmetic the app cannot keep consistent with itself.

**T4 — Model-less contradictions (U-03, U-23, U-33, U-34, U-37).** Five features are present before their prerequisite is: chat without a model, audio without Whisper, dictation without Whisper, document Q&A without an embedding model, a model step with one model. In every case the prerequisite lives in another screen and is named in jargon or not at all (R1-04, R3-06, R5-05, R5-06/R7-05, R6-05).

**T5 — Acquisition is split three ways and ordered against the device (U-08, U-09, U-19, U-26, U-27, U-37).** Curated catalogue, the user's own file and Hugging Face are three doors of unequal weight, all rendered as settings furniture; the catalogue opens on a model the phone cannot run, the picker shows every file type, and HF rows withhold the two numbers that decide a download (R2-01/R2-02, R2-07, R4-02, R7-02/R7-03). This is the structural core of the cycle: one acquisition-entry design plus fit-first ordering retires a large share of the P2 load.

**T6 — Engine-speak at the decision point (U-09, U-26, U-33, U-34, U-35).** «BIN file», GGUF, .litertlm, «الكود», «البحث الدلالي غير مهيأ», encoder/decoder/tokens, «قد يناسب» — the words that carry the decision are the words a non-technical user cannot decode (R2-02, R4-01, R5-05, R5-06, R5-07, R7-03). The copy elsewhere is disciplined; the failure is confined to prerequisite and state labels.

**T7 — RTL, plurals and scale erosion (U-05, U-42, U-43, U-44, U-45, U-48).** The app's Arabic and its 130% story are strong overall (R8's checks), but bidi isolation is applied ad hoc (three regressions on one page family), the count noun is ungrammatical, the chip loses the model name at the size the setting exists for, and one segmented option loses its border at 130%. These are small, central, shared-component fixes.

---

## 4. Proposed 1.5.0 scope

Conservative by design: only what removes a false statement, an unrecoverable first-run state or a structural blocker is Must. Everything else is sequenced behind it. The change brief will be written from this section and needs a second founder approval before implementation.

### 4.1 Must — P0/P1 plus the structural work that unlocks them

| # | Work item | UIDs | Rationale | Effort | Order / dependencies |
|---|---|---|---|---|---|
| M1 | **DONE 2026-12-04** — dark re-captured; contrast still to be judged | U-49 | R9-04 was an evidence defect, not app work: 72–76 are genuine Lapis Night renders (ground #0F1416, pixel-verified), and the earlier light frames came from a tap that missed the night chip. No product bug confirmed. | done | Closed before the room. Remaining: judge dark contrast from 72–76 and record it in the brief. |
| M2 | One authoritative token budget from the loaded engine | U-01 | P0: a one-word prompt is refused while three numbers disagree; the retry repeats the refusal (R1-01, R1-03). | M | Needs Q1 (which layer refuses) before the fix is sized; a copy-only change moves the false error rather than removing it. |
| M3 | Make the no-model state legal: one labelled acquisition action, retry gated on Ready | U-03 | P1: onboarding promises a control that is not rendered and the only working door is an unlabelled chip (R1-04, R6-01, R6-04, R7-01). | S | After M2 (shares the engine-status guard). Depends on Q3 for the onboarding sentence. |
| M4 | Open the catalogue on a model that runs | U-08 (+U-13) | P1: the first card is «لن يعمل» and the recommended 229 MB model is third and unlabelled (R2-01, R2-07, R7-02). Ordering + a "recommended for this device" chip + dialog row actions; do not fold in the full criteria sheet. | M | Independent of M1. Before or with M3, because the no-model CTA lands here. |
| M5 | One import entry with a typed picker and a pre-pick sheet | U-09 | P1: the only bring-your-own-model door reads as status and its picker shows every file type (R2-02, R7-03). | M | Do with M6 (same sheet); needs a decision on .gguf MIME support per API. |
| M6 | Name accepted formats and reject mismatches before the sheet | U-19 | P1: a .zip is stored as a document that can never be indexed (R3-02, R7-04). | M | Reuses M5's sheet; Arabic + English copy. |
| M7 | A receipt for a saved document | U-18 | P1: success is indistinguishable from nothing (R3-01). Replace the pre-import close with result-driven confirmation. | S | Independent of C4: build the receipt even while the storage outcome stays unconfirmed. |
| M8 | Compute the HF fit hint from a runnable model file | U-26 | P1: «قد يناسب» on 27B repositories on a sub-1 GB budget (R2-03, R4-01). Classify projector/shard/auxiliary; keep the negative hint; fall back to «غير متحقَّق» rather than silence. | S | Independent; U-27 (size on the row) can reuse the same tree later. |
| M9 | Put the composer above the system navigation bar | U-02 | P1 if reproduced: the primary action sits inside the nav strip while typing (R1-02, R8-04). | S | Needs Q6 / a phone run for sign-off; the inset change itself is small. |

**Promotion candidate, not Must under this rubric:** U-28 (the probe promises an "unmetered connection" while the next string asks about mobile data, R4-04). It is P2 and copy-only, but it is a false claim about how the app spends the user's data. If the founder treats false network-consent copy as blocking, it is the cheapest item in the document to pull into Must.

### 4.2 Should — P2 with high user value and low risk

| # | Work item | UIDs | Rationale | Effort | Order / dependencies |
|---|---|---|---|---|---|
| S1 | One row affordance on the shared component (chevron / trailing action) | U-16 | Fixes three P2s with one primitive and is the enabler for U-33/U-34 discoverability (R4-03, R5-01, R5-04). | S | Before U-33/U-34 if either moves into 1.5.0 scope. |
| S2 | Download presence: badge, completed record, working installed rows | U-10, U-11, U-12 | Three cheap state-visibility fixes on one segment (R2-04, R2-05, R2-06, R6-03). | S | Together, one pass. |
| S3 | Make the fit pill and its reason use one axis | U-17 | The decision card currently argues with itself (R7-06). | S | With S4 (both edit fit copy areas). |
| S4 | One RAM unit family and a unit on "available now" | U-14 | Frozen copy; needs founder sign-off (Q3) (R2-08). | S | With S3; string + one formatter. |
| S5 | Retention cluster: matched verbs, explicit cancel, disclose «مؤقت», fix or remove the default | U-20, U-21, U-22 | Three P2s on one modal; two are copy, one needs a product ruling (Q5) (R3-03, R3-04, R3-05). | S | After Q5. U-22 is the only code change. |
| S6 | Keep the model name legible at 130% | U-05 | The chip discards the model identity at the size the setting exists for (R1-05, R8-02, R9-05). | S | Component-only. |
| S7 | Isolate interpolated Latin values at the format layer | U-42 | Three visible regressions, one helper already exists (R8-01). | S | Consider with S8 (same surfaces). |
| S8 | Raise disabled-reason contrast to body contrast | U-45 | The recovery text is the faintest on the sheet (R8-03). | S | Component constant. |
| S9 | Passport hierarchy: navigation primary, unload secondary + confirm | U-06 | Read-only sheet makes destruction the main action (R1-06). | S | Copy-free. |
| S10 | Step 1 identity line before the privacy essay | U-40 | First five seconds never say what the app is (R7-07). | S | Needs copy approval. |
| S11 | Tell the truth about the build channel | U-31 | About prints F-Droid for a non-Play build; exact fix depends on Q4 (R5-02). | S | After Q4. |
| S12 | One selection idiom: one container role, no coloured rail | U-46, U-47 | Two visual-consistency P2s in shared components (R9-01, R9-02). | S | Design sign-off; do not touch tokens beyond role mapping. |
| S13 | Platform BACK returns to the previous step instead of finishing onboarding | U-36 | P2: back on steps 2–3 drops the user to the launcher and restarts at «1 من 3» (R6-02). | S | Code-inferred; verify on device first, then one back handler. |
| S14 | Remove the "unmetered" claim from the probe note | U-28 | False network-consent copy in a metered-data product (R4-04); see the Must-table note. | S | Independent; copy only, no ruling broken. |

### 4.3 Later — P2/P3 with a trigger

| Work item | UIDs | Trigger |
|---|---|---|
| Streaming stats: one rate, drop the ETA or make it converge | U-04 | Engine exposes real token counts / prefill timing (R1-07). |
| History failure marker | U-07 | Next history pass; no dependency (R1-08). |
| Model naming: canonical default + rename | U-15 | Second imported model, or model-management work (R2-09). |
| Audio door state matching its availability | U-23 | When the Whisper prerequisite is designed (pairs with U-33) (R3-06). |
| Storage line: label, decimal, inventory | U-24 | Bundle with any Media pass; low value alone (R3-07). |
| Media hierarchy: composed rows, prose behind a disclosure | U-25 | First populated Media state, or when U-19 lands (R3-08, R9-07). |
| HF row size/quant | U-27 | After M8; same tree call, no new endpoint (R4-02). |
| 429 countdown and disabled retry | U-29 | Rate-limit state is reproduced (R4-05). |
| HF empty state: retitle, persistent example | U-30 | Copy pass (R4-06). |
| Text-size semantics: "relative to system", effective size | U-32 | Accessibility pass; copy now, effective display later (R5-03). |
| Voice empty state and conditional mic | U-33 | If Voice is in 1.5.0 scope at all; needs a product decision on Whisper sourcing (R5-05). |
| Semantic search: move to Media, rename the door, disclose the prerequisite | U-34 | If document Q&A is in 1.5.0 scope; needs C11 resolved (R5-06, R7-05, R7-09). |
| Model page: «قيم مدمجة», unit on context rows, busy state | U-35 | Model-config pass (R5-07). |
| Step-3 secondary door (import / Library) | U-37 | Onboarding redesign; S as a door, L only if the catalogue is embedded (R6-05). |
| Language switch applied immediately | U-38 | Onboarding pass; verify English capture first (R6-06). |
| Onboarding re-run + live skipped flag | U-39 | Settings pass; pairs with U-03's banner (R6-07). |
| Onboarding footer slot / composed steps | U-41 | Onboarding redesign (R9-06). |
| 130% segmented outline | U-43 | After M1-style re-capture at 130%; the cause is unproven (R7-08). |
| Arabic plurals | U-44 | Frozen copy: founder-signed copy pass (R8-05). |
| Girih mark discipline and 20 dp margin | U-48 | Visual pass; needs a ruling on Girih.kt:83's bullet comment (R9-03). |

### 4.4 Do-not-touch in this cycle

- **Frozen 1.4.0 copy** (docs/53 §4.5): library_fit_ram_reason (U-14), library_fit_numbers, library_fit_tight_confirm_body, library_fit_cancel = «لا» (U-13), history_messages (U-44), the onboarding step-3 promise sentence (U-03 must be made true, not silently rewritten), the media «مؤقت» semantics sentence (U-21), and the approved fit-hint wording «قد يناسب — افتح المستودع للتحقق» (U-26 changes the input, not the copy). Each change needs explicit founder sign-off.
- **Rulings**: docs/31:160 Models order and the HF door's position; docs/31:161 Downloads queue contents; docs/31:162 the three Media doors (the single-door idea is a product call, not a defect fix — R3-02); docs/31 Q3 dropping HF filters and full browsing (U-08 must not add HF filtering or an indexed search); docs/31:175 the Voice door; docs/31:176 Advanced contents (U-34 restores, does not reinvent); docs/50 §4.1-4.2 enrichment scope and the 8-call prefetch cap (U-26, U-27).
- **PRODUCT.md:59** — the no-model chip is the door; U-03 adds a labelled action beside it and must not remove it.
- **DESIGN.md** — no new accent family for selection (U-46 consolidates existing roles); no coloured side rules (U-47); hairlines, not shadows.
- **The three-step onboarding arc** — U-41 composes it, U-37 adds a door; neither adds or removes a step.
- **The 1.4.0 evidence pack** — do not edit captures; add a 1.5.0 pack. (The manifest has already been annotated with R3/R9 corrections; that is the right pattern.)

---

## 5. Conflicts and evidence defects

These are the places where the reports disagree, or where the pack cannot support the claim. Each item states what it affects and what must not be repeated. No item here is a new finding.

**C1 — The "dark" captures were light; resolved by re-capture (R9-04; direct check).** 66/67/68 probe #EFF2F6 and #F6F8FB, not the contract's #0F1416; the original manifest called them "Lapis Night dark" and now records them as valid=no and "mislabelled night". The cause was a missed tap, not a product failure: on 2026-12-04 the Appearance → «ليلي» chip was tapped on its own bounds and the app rendered #0F1416 immediately; 72–76 capture the verified dark state (73–76 with dumps). **R9-04 is closed as an evidence defect.** **Must not be repeated:** that 66–68 are dark, or that the night switch fails. Dark contrast may now be judged from 72–76; the three-class light-pack claim at 65a remains as recorded.

**C2 — R4's original shot mapping was wrong; patched with shot 23 (R4 scope note).** The brief named shots 34/36/37/38/44 for Hugging Face; in this pack those are Library first-run (34) and Settings Appearance/Language/Advanced (36/37/38/44). R4 was re-scoped to 09/21/21b and then, in its patched version, to **23** — a valid HF repo-detail capture — which added counted R4-07 (U-50). The probe, metered dialog and 429 states remain code/string-level (U-28/U-29, observation-only). **Must not be repeated:** that shots 34/36/37/38/44 show Hugging Face, or that the probe consent or 429 state was rendered in this cycle.

**C3 — The import recording does not reach the retention sheet (R3; README check).** README describes rec-import.mp4 as "Media → import document → picker → notes.txt preview → retention sheet"; R3 sampled it and found it parked in the Downloads picker from ~21 s to the end. The sheet journey rests on 57/58 alone. **Must not be repeated:** that the recording shows the sheet, the save, or the outcome.

**C4 — "513 kB unchanged" does not prove the save failed (R3-01).** 58 B formats as "513 kB" at %.0f kB (MediaText.kt:15-21), so the storage line cannot move; a failed import would have rendered a note (MediaLibrary.kt:396-399) and 58 has none; the sheet closes before the import and discards the result (MediaLibrarySection.kt:162-171). The plausible reading is silent success, not failure. The README's "outcome unconfirmed / silent failure" wording is the safe one; the manifest note now carries R3's argument. **Must not be repeated:** "the save failed" or "the file was not stored". The settling capture is a scroll to «المستندات» after saving, which does not exist.

**C5 — R1's use of manifest-invalid rows (R1 method note).** R1-02 rests on 49/49b/49c and R1-01's replication on 50c/50d, all valid=no; R1 labels them and the README names 50c as the replication. R8 uses the same 49 series as a hypothesis only (confidence medium-low) and notes 49 shows a 3-button nav bar while 49d shows gesture nav, so the mechanism may be an emulator nav-mode switch. **Must not be repeated:** that the under-nav-bar composer was proven, and the P1 vs P2 severity as settled.

**C6 — The doubled segmented outline was withdrawn (R9, measured).** R9 probed the seam and outer border and found the same 3 px #767C81, with no two-tone and no doubling, and explicitly did not raise it. R7-08 raises a different defect — one option loses its border at 130% — from stills, with the cause unproven. **Must not be repeated:** "doubled outline" or "two-tone seam"; U-43 stands only as "one segment loses its outline at 130%, needs re-capture".

**C7 — The picker is not MIME-filtered (R2-02, R7-03; manifest check).** manifest row 04 says "GGUF MIME filter"; dump 04 lists JPG, JSON, MP4, ZIP and a .gguf labelled "BIN file", and the code launches arrayOf("*/*"). R7 flags the contradiction. **Must not be repeated:** that the picker filters to GGUF, or that the manifest's row description is evidence.

**C8 — The manifest's text_size column is wrong for 130% rows (R8 evidence note).** 63/64/64a/65/65a read 100% in the column while filenames, state notes and measured metrics show 130%. **Must not be repeated:** any 130% measurement provenance taken from that column.

**C9 — Shot 23/24 are mislabelled (R2, R3; manifest now corrected).** 23 is the HF repo detail despite its media filename; 24 is an invalid duplicate of 23. R2 caught it; the manifest now reads "repo page (mislabeled)". **Must not be repeated:** that 23/24 show the Media shelf or a document import sheet.

**C10 — R2-03 and R4-01 are one defect counted twice.** Same code, both P1, conflicting structural flags (R2 no, R4 yes). The merge is U-26; raw totals over-count P1 by one. **Must not be repeated:** "two independent P1s in HF acquisition".

**C11 — R5-06 and R7-09 disagree about «متقدم».** R5-06 calls it a junk drawer that no longer holds the ruling's engine controls (docs/31:176); R7-09 says the page is coherent once opened and only the summary mispredicts. Both agree the door mispredicts discovery. The difference decides whether U-34 is a move/restore (M) or a relabel (S). **Must not be restated as consensus:** "Advanced is a junk drawer".

**C12 — The R1-01 emitter is unproven.** R1 proves the contradiction (2048 / 1536 / 512, refusal of "Hello") but not whether the pre-flight, the native fit check or a maxTokens interaction refused it; the fix's size depends on it. **Must not be repeated:** "the pre-flight check rejects a one-word prompt".

**C13 — Several findings are code-inferred, not captured.** The audio tap no-op (R3-06), system BACK on onboarding (R6-02), the English mid-flow selection (R6-06), the 200% text-size behaviour (R5-03), the 429 state (R4-05), and R7's abandonment/tap counts (no interaction log exists) are all inferences. They are legitimate findings but not rendered evidence. **Must not be repeated:** as "observed" or "captured".

**C14 — R6's adoption race is not a finding.** R6 explicitly files it as an adjacent, unverified observation (two adopters for one downloaded file, OnboardingScreen.kt:254-270 vs ModelAdoptionCoordinator.kt). **Must not enter the change brief** without a repeat-download test.

**C15 — Memory figures drift because they are live readings.** 883 / 838 / 795 / 854 MB across captures (R7; R2-08), consistent with free-memory sampling, not a defect. **Must not be repeated:** any single number as "the" device budget; the fit arithmetic's inputs, not its presentation, are what matter.

---

## 6. Open questions for the Maestro

1. **Which layer refuses the one-word prompt, and which context number is authoritative?** R1-01's contradiction is proven, the emitter is not (C12). One logcat run (`conversation does not fit context: prompt=… max=… n_ctx=…`) decides whether U-01 is a copy fix or a budget-plumbing fix, and whether the 512 training cap is the number to enforce.
2. **Is fit-first ordering plus a recommendation the whole Library scope, or does the criteria layer ship too?** R2-01 is M for chips/order and L if HF filtering is folded in; docs/31 Q3 drops HF filters. This decides whether U-08 is one sprint or two, and whether U-27 lands with it.
3. **Which frozen 1.4.0 strings may change in 1.5.0, and who signs?** U-14 (units), U-13 («لا»), U-21 («مؤقت»), U-44 (plurals) and the onboarding promise in U-03 all touch docs/53 §4.5 copy. Without a ruling, the brief must treat them as fixed and the findings stay open.
4. **What channel does this artifact actually ship through, and should About expose a build channel?** U-31 is S only once the answer is known; a guessed replacement (GitHub vs direct) would be a new false claim.
5. **Is temporary media display-only in 1.5.0 — hide the option or disclose it?** U-21 and U-22 depend on whether media→chat lands this cycle (PRODUCT.md:59). Disclose is cheap; hide is a product call; making the default live is the only code path that changes behaviour.
6. **Does 1.5.0 sign-off require a new capture pass (dark, phone insets, 130% segmented, populated Media), or are the gaps documented and accepted?** U-49, U-02, U-43 and U-25 cannot be closed on the current pack. If accepted, the verdict must say which dimensions were not reviewed rather than implying they passed.

---

### Provenance of direct checks

Only two pack files were consulted beyond the nine reports: pilot/README.md and pilot/manifest.csv. The manifest rows behind the conflicts in section 5 were checked directly, and where the manifest's note contradicted a report the note is quoted rather than adjudicated. Nothing here re-derives a finding from a capture, dump or source file, and no finding was added, removed or re-severity'd on the strength of a check — only the counting and conflict notes above.
## 7. Post-aggregation corrections (Lead, 2026-12-04)

Applied after the aggregate was delivered; they correct the record, they do not add findings.

- **Dark evidence closed (C1, U-49).** True night renders exist: 72 (appearance test), 73 Settings, 74 Chat, 75 Library models, 76 Library media — all ground #0F1416, pixel-verified; 73–76 have dumps. The cause of the earlier light frames was a missed tap on the «ليلي» chip, not a product failure. 66–68 stay valid=no. R9-04 is an evidence defect that is now resolved; no dark-mode product bug is confirmed. Scenario M1 is therefore done with no app work.
- **R4 patched.** Counted findings are R4-01, R4-02, R4-03, R4-06 and the new R4-07 (= U-50, P2, structural); R4-04 and R4-05 are code/string observations, kept as U-28/U-29 but excluded from counted severities. Shot 23 is a valid HF repo-detail capture and is now in scope. Raw counted findings are 66 (+2 observations); UIDs are 50; counted distribution after merge is P0 1 · P1 8 · P2 28 · P3 11 (+2 observations).
- **Manifest is now 97 rows / 75 valid.** 66–68 are valid=no and labelled "light (mislabelled night)"; 63/64a/65a read text_size 130%; 23 is labelled HF repo detail; 72–76 are the verified dark captures; 77 is a day-restored sanity shot, valid=no.
- **README corrections appended** (pilot/README.md, last section): dark is capturable and was captured; text-size labels fixed; rec-import.mp4 ends in the picker; "513 kB unchanged" is a rounding artefact, not proof of import failure; 23 is HF repo detail; the Lead's earlier HF shot mapping was wrong.
- **Effect on the room's target.** The implementation must-set is M2–M10 (9 items); M1 is closed. The one promotion candidate remains U-28 (false "unmetered" claim, S); the aggregate keeps it in Should to honour the stated rubric, and the room decides.

---

*End of aggregate. The change brief (docs/55) is written from §4 as corrected here, after the review-room ruling.*
