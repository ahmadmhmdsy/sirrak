# 41 — Tier-A solutions: Qiyas Council ruling (Mode C)

**Date:** 28 Nov 2026 · **Mode:** C (Qiyas + closed council) · **Chair:** the Maestro, silent until §6 · **Language:** English (UI copy kept verbatim in Arabic where it ships)

**Question put to the council (founder's intent, 28 Nov):** focus on Tier A; recheck each issue so we have the full picture; propose every solution; discuss each one with the council; the founder decides, then we move to Tier B.

**Scope carried into the room:** **A1** (duplicate mismatch notice), **A3** (download-size vs memory-footprint wording, moving verdict), **A5** (Arabic hero questions in the English UI). **A2** and **A4** were withdrawn *before* the council met — recheck showed both were evidence artefacts, not defects ([docs/40](40-issue-backlog-by-tier.md) §1.2/§1.4). The council verified that withdrawal and did not spend a round re-litigating it.

**Hard constraints**

1. 1.1.1 is signed, shipped and frozen; these changes land in **1.1.2** (UX) or **1.2.0** (behaviour/schema), with a version bump and fresh evidence.
2. No commits by agents. No new dependencies. No model downloads required for the fix round.
3. The app is Arabic-first and offline-first; the English UI is a courtesy, not a second product.
4. Every claim must be provable on `emulator-5556` or in a unit test; "works on my screen" is not evidence.
5. The release manager's cost of re-baselining (signed APK, versionCode, G3-style targeted legs) is real and counts against every option.

## 1. Seated roles

### Core roles

| Role | Qiyas duty | Signature question |
|---|---|---|
| **The Expert** — mobile-AI product architect | Takhrij al-Manat | Why did the precedent *really* work, and what breaks in 6–24 months? |
| **The Engineer** — Android/Compose implementer | Al-Far' | What is the precedent, and what is the cause? |
| **The Devil's Advocate** | Al-Qawadih | Where does the cause break? |
| **The Naive User** — Arabic-first phone user, low patience, reads nothing twice | Tahqiq al-Manat | What's in it for me, and why would I bother? |
| **The Maestro** | silent judge | — |

### Dynamic roles

**Role: The Arabic-Language Guardian**
- Mandate: the Arabic-first promise, terminology ([docs/30](30-arabic-terminology.md)), and the honesty of Arabic copy.
- Signature question: «هل هذه الجملة صادقة وواضحة لقارئ عربي؟»
- Qiyas tool: الفارق المؤثر — when copy transfers badly between locales.
- Red line: English-first phrasing smuggled into the Arabic product, or a number with no unit/label.

**Role: The Release Manager**
- Mandate: the frozen signed candidate, the 1.1.2/1.2.0 boundary, and the evidence cost of every change.
- Signature question: "What does this cost to prove, and what does it risk breaking after the APK is signed?"
- Qiyas tool: الأثر الثاني — the second-order cost of a "tiny" change.
- Red line: an unprovable change, or a schema bump smuggled into a copy fix.

## 2. Global invariants (Expert, before any branch)

- **I1 — One action, one notice.** A control whose effect targets one entity must appear once, attached to that entity. A list that renders a global flag per row multiplies the notice by the number of items.
- **I2 — Two quantities, two names.** When a screen shows a download size and a memory need, both must be labelled with what they buy (disk vs RAM), especially when one triggers a warning.
- **I3 — Live data must say it is live.** A verdict recomputed from free RAM is a reading, not a promise. A reading shown without a freshness cue invites the user to treat it as a stable fact.
- **I4 — The Arabic sample *is* the product.** Translating the demo questions to make the English UI look complete would remove the only place where the product shows its actual purpose.
- **I5 — Prove on the emulator or in a test.** Every surviving option must name its cheapest falsification before it can be scheduled.

## 3. Qiyas cards

Surface similarity is not a cause; each card names the mechanism that transfers.

### A1 — duplicate mismatch notice

| Option | Al-Asl (precedent) | Al-'Illa (cause) | Tanqih (noise not copied) | Cost / risk |
|---|---|---|---|---|
| **A1-O1 Gate on the newest item** | Android's per-event notification model: one notification per event, never one per list row | The flag and its action describe the *newest* exchange; rendering it inside a list of N answers necessarily produces N copies | Notification styling, icon, timing — irrelevant | ~1 line + a unit test; risk low. Banner may sit under a tall answer but follow-latest already scrolls to the end of the list |
| **A1-O2 Hoist to a fixed strip above the composer** | Chat apps put connection/blocked-state bars in the host chrome, not inside messages | The notice is a conversation-level state, so it belongs to the host, not to an item | The exact strip height/colour | Layout restructuring in `ChatScreen`, risk of colliding with the attachment/meter chips; proof requires re-running composer legs |
| **A1-O3 Fold it into the newest answer's action row** | Inline error with retry (a failed message offers retry on itself) | The action is answer-local, so it can live with the other answer actions | The full action-bar spacing rules | Medium: changes `AnswerActions` contract; proof cost higher than O1 |

### A3 — download size vs memory footprint, and a verdict that moves

| Option | Al-Asl | Al-'Illa | Tanqih | Cost / risk |
|---|---|---|---|---|
| **A3-O1 Label both numbers (copy only)** | App stores separate "Download size" and "Installed size"; Android Settings separates "Storage" from "Memory" | The two numbers answer different questions (disk to get it, RAM to run it); naming both removes the apparent contradiction | Store-specific wording, download progress UI | String-only in `app` module (TIGHT body + WONT\_RUN subtitle) + one unit test on the formatting; low risk, no layout change |
| **A3-O1b Add a freshness caption to the fit section** | Live-status labels ("live traffic", "updated just now") | The verdict is recomputed from free RAM, so it must say it is a reading | Live-updating animation | One string + placement under the «للتنزيل» header; trivial |
| **A3-O2 Add a footprint line on the model card** | Store listings show both numbers side by side | Keeps both numbers visible before any dialog | Card-specific layout | Medium: the meta line is already near the width limit (1.5B line spans 635→985 px); needs a second line and RTL proof; better at 1.2.0 |
| **A3-O3 Freeze the verdict per screen/session** | Cached "last checked" ratings | Stops the visible flip but makes a stale reading look current — violates I3 | — | Low code cost, high honesty cost; **dropped** |
| **A3-O3b Hysteresis on the tight band** | Hysteresis in battery/thermals indicators | Prevents flicker exactly at the boundary | Battery-specific thresholds | Needs calibration and a device matrix; the observed flip was *across runs*, not flicker inside one screen; **suspended on test** |
| **A3-O4 Remove the 792 number, stay qualitative** | Plain-language warnings ("this may be closed by the system") | Avoids the arithmetic mismatch | — | Cheapest, but removes the explanation the user needs to choose; **dropped** |
| **A3-O5 Calibrate the 300 MB overhead** | Measured, not modelled, runtime overhead | The fixed 300 MB is a conservative estimate (code comment in `ModelFit.kt`); calibrating per size is more accurate | Probe methodology | Needs real-device measurements; **suspended on D1 phone test** |

### A5 — Arabic questions in the English UI

| Option | Al-Asl | Al-'Illa | Tanqih | Cost / risk |
|---|---|---|---|---|
| **A5-O1 Label the deck (copy only)** | Language-learning decks keep the target-language sentence and gloss it; menus label "Arabic" rather than translate the samples | The sample exists to demonstrate the Arabic-first assistant; a label tells the English reader why it is Arabic and what happens on tap | Deck styling | One caption string ×2 locales + optional badge; trivial |
| **A5-O2 Localize the prompts for English UI** | Fully localized demo content in mainstream apps | Would make the English UI feel finished, but removes the Arabic demo and invites English answers from small models — a product pivot for a cosmetic gain | — | Medium code (`promptEn` + repository logic + content authoring); risk to the promise; **suspended on founder intent** |
| **A5-O3 "بالعربية" badge per card** | Bilingual menus tag language per item | Same cause as O1, per item | Badge design | Small, but redundant if O1 ships; **downgraded to optional** |
| **A5-O4 Hide the deck in English UI** | — | — | — | Removes the only guidance for a new user; **dropped** |

## 4. Objections fired (named)

- **Material difference (الفارق المؤثر), Devil's Advocate vs A1-O2:** a host-level strip assumes the user is at the bottom; in a long conversation the strip is a *new* surface with its own scroll/IME interactions. The notice's cause is "the newest answer is in the wrong language", not "the conversation needs a status bar".
- **Non-causation (عدم التأثير), Devil's Advocate vs A3-O3:** the "flip" observed in G3 was between separate runs with different free RAM (a loaded engine, a fresh boot), not a recomposition flicker. Caching would not fix the user's comprehension problem — it would hide it.
- **Invalid premise (فساد الاعتبار), Engineer vs A2 (checked before the room):** "the CTA is clipped" was never a layout fact; the dump was pre-layout. The council accepted the withdrawal and recorded the evidence limitation.
- **Reality check (تحقيق المناط), Naive User on A3:** "The row says 491 MB; the dialog says 792; I don't know which one I'm buying. Tell me the download is 491 and it needs 792 to run — in one line."
- **Reality check, Naive User on A5:** "If the app is in English and shows me Arabic questions, I assume it's unfinished. If it tells me 'this is an Arabic demo', I tap it and I understand why the answer is Arabic."
- **Second-order effect, Release Manager:** copy-only fixes still require a signed rebuild and a targeted evidence pass; card-layout changes expand that pass into Library, RTL and font-scale checks. Keep 1.1.2 to string + one-line logic changes.
- **Counter-case (النقض), Arabic Guardian vs A5-O2:** an English prompt deck would silently move the product from "Arabic-first assistant" to "bilingual chatbot" — the audit's own claim (A5 accepted as designed) would need to be reversed in the docs.
- **Invalid premise, Expert vs A3-O4:** removing the number would not fix honesty; it would delete the one place where the fit arithmetic is explained.

## 5. Transcript (condensed)

**Round 1 — first drafts.**

**Engineer:** proposes A1-O1 (gate), A3-O1 + O1b + O2 (labels, caption, card line), A5-O2 (localize prompts) — the "clean product" version of all three.

**Devil's Advocate:** kills the A5-O2 premise first (Naqd): the deck is the product demo; localizing it "finishes" a screen and ends the promise. On A1 it pushes O2 (host strip) as "more honest"; on A3 it attacks O2's layout cost and claims O3's snapshot is the real fix for the moving verdict.

**Naive User:** rejects A3-O4 and the current dialog copy: "stop telling me two numbers without saying which is which." Agrees the A1 banner "looked like two bugs" and does not care where it lives as long as it is once.

**Arabic Guardian:** A1 copy is acceptable as-is; A3 must keep «الذاكرة» for RAM and «التنزيل» for disk, never «رام»; A5-O1 caption must be phrased for an Arabic-first product, not as an apology for Arabic.

**Release Manager:** A1-O1 and A5-O1 are string/one-line changes; A3-O1 is string-only; A3-O2 changes layout; A3-O3 changes behaviour; A5-O2 changes content + code. "Ship the cheap, provable ones first; schedule the rest."

**Round 2 — forced revision.**

**Engineer (revises):** A1-O1 stays, with `.statusLiveRegion()` on the notice so TalkBack announces it once (same pattern as the truncated/stopped notices). A3-O2 moves to 1.2.0; A5-O2 suspended; adds A3-O1b (freshness caption) because it is one string and directly answers I3.

**Devil's Advocate (attacks the revision):** if the caption says "computed now", does it lie when the user scrolls for ten minutes without a recomputation? *Expert:* no — the value is computed in composition from the latest capacity report; the caption should say «من الذاكرة المتاحة الآن» ("from the memory available now"), which is exactly what the number is. The wording survives.

**Naive User:** asks for the dialog to name the download size first, then the memory need — "I already know the file size from the row; tell me what it *costs* to run."

**Arabic Guardian:** proposes the final Arabic body: «حجم التنزيل %1$s، ويحتاج عند التشغيل إلى نحو %2$d ميغابايت من الذاكرة، بما فيها السياق الافتراضي؛ قد يوقفه النظام أثناء المحادثة. هل تريد التنزيل؟» and the WONT\_RUN subtitle: «يحتاج نحو %1$d ميغابايت من الذاكرة، والمتاح الآن نحو %2$d؛ جرّب نموذجًا أصغر.»

**Release Manager:** accepts the 1.1.2 bundle as: A1-O1(+live region), A3-O1, A3-O1b, A5-O1. Notes that A3-O1 requires the dialog caller to pass the file size, and WONT\_RUN needs both numbers — a `LibraryScreen` change but no new layout.

**Round 3 — pushback on the surviving bundle.**

**Devil's Advocate:** A1-O1 keeps the notice under the newest answer; if the answer is longer than the viewport the user may never see the notice. *Engineer:* the list already follows the end of the stream and on settle scrolls to the true bottom (`followLatest` effect); the notice sits after the actions row, so it is at the bottom — verified in G3 by the same mechanism that shows the stopped/truncated notices there.

**Arabic Guardian:** A5-O1's caption must also exist in Arabic UI for parity, or the Arabic screen will have a lone English-only concept in the asset? *Release Manager:* strings must be symmetric (policy from docs/36 §7); ship both locales, with the Arabic caption phrased naturally («أسئلة عربية جاهزة؛ الإجابة تتبع لغة سؤالك.»).

**Naive User:** still wants one thing: "when it says يعمل بصعوبة, tell me it may be closed — not that it will fail." The existing TIGHT title/body already says «قد يوقفه النظام»; the revised body keeps that.

**Round 4 — stop condition.** No new objection; the only open questions are founder-level: whether 1.1.2 ships now, and whether A5-O2 (English prompts) is wanted as a product direction. The Maestro speaks.

## 6. Maestro's verdict

### 6.1 Verdict table

| Option | Verdict | Why |
|---|---|---|
| **A1-O1** gate on newest + live region + store test | **SURVIVED** | Fixes the defect at its cause; one line; provable on device by the existing two-prompt mismatch repro |
| A1-O2 host strip | **DROPPED** | New surface for an answer-local notice; expands proof to composer/IME legs |
| A1-O3 fold into action row | **DOWNGRADED (optional, 1.2.0)** | Nice, not needed; touches the action contract |
| **A3-O1** label both numbers in TIGHT dialog + WONT\_RUN subtitle | **SURVIVED** | Directly answers the Naive User; string-only |
| **A3-O1b** freshness caption under «للتنزيل» | **SURVIVED** | One string; makes the live verdict honest (I3) |
| A3-O2 footprint line on the card | **PROMOTED to 1.1.2 by the founder (28 Nov)** — council had downgraded it to 1.2.0 on proof cost; the founder chose (a)+(b)+(c), so the card change ships in 1.1.2 with its layout proof | The line is the first thing the Naive User asked for: both numbers, labelled, before any dialog |
| A3-O3 snapshot verdict | **DROPPED** | Hides a live reading; violates I3 |
| A3-O3b hysteresis | **SUSPENDED ON TEST** | No flicker observed within a screen; needs device matrix and calibration |
| A3-O4 remove the number | **DROPPED** | Deletes the explanation |
| A3-O5 calibrate 300 MB overhead | **SUSPENDED ON D1** | Needs real-phone measurements; keep the conservative estimate and label it as an estimate in docs |
| **A5-O1** label the Arabic starter deck | **SURVIVED** | Keeps the Arabic-first demo, tells the English reader why; one string ×2 locales |
| A5-O2 localize prompts | **SUSPENDED ON FOUNDER INTENT** | A product-direction change, not a polish; only on an explicit founder yes |
| A5-O3 per-card badge | **DOWNGRADED (bundle with O1 if cheap)** | Redundant after the caption; acceptable as a small extra |
| A5-O4 hide the deck | **DROPPED** | Removes new-user guidance |

### 6.2 The solution to schedule (1.1.2)

**1. A1 — one notice, under the answer it acts on.**
- In `ChatScreen.kt`, hoist the newest check (already computed at line 397 for `AnswerActions`) and gate the block: render only when the item is the newest assistant item **and** `store.answerLanguageMismatch()`.
- Add `.statusLiveRegion()` to the notice text (matches `answer_truncated` / `answer_stopped_partial`).
- Keep the existing store semantics (`ChatStore.kt:739` newest-only) and the existing copy/action.
- Test: new `ChatStoreTest` case — two answered turns with the newest mismatched → flag true; then a third Arabic answer settles → flag false (the flag tracks the newest turn). Device: two prompts, the second forcing an English answer; dump must contain exactly **one** mismatch node and one action; tap → regenerated; count 0.

**2. A3 — two labelled numbers.**
- TIGHT body (`library_fit_tight_confirm_body`, `app/src/main/res/values/strings.xml:316-318` and `values-en`): «حجم التنزيل %1$s، ويحتاج عند التشغيل إلى نحو %2$d ميغابايت من الذاكرة، بما فيها السياق الافتراضي؛ قد يوقفه النظام أثناء المحادثة. هل تريد التنزيل؟» / "Download size %1$s; running it needs about %2$d MB of memory, context included, and the system may stop it mid-conversation. Download anyway?"
- Caller (`LibraryScreen.kt:406-431`) already has the verdict: pass `formatBytes(verdict.footprint.fileBytes)` as the first argument and `verdict.footprint.totalBytes / ModelFitEngine.MB` as the second.
- WONT\_RUN subtitle (currently «الذاكرة المتاحة أقل من حاجة النموذج.», `library_fit_ram_reason`, rendered at `LibraryScreen.kt:774-781` via `fitReasonText`, `1011-1018`): «يحتاج نحو %1$d ميغابايت من الذاكرة، والمتاح الآن نحو %2$d؛ جرّب نموذجًا أصغر.» / "Needs about %1$d MB of memory; about %2$d MB is free now. Try a smaller model." The verdict is already in that scope, so `fitReasonText` grows a verdict/parameter pair — no new state.
- Freshness caption under «للتنزيل»: «الحالة محسوبة من الذاكرة المتاحة الآن.» / "Status is computed from the memory available now."
- Card footprint line (A3-O2, now in scope): under the spec line in the catalogue card add «التنزيل %1$s · التشغيل نحو %2$d م.ب» / "Download %1$s · runs in ~%2$d MB", where %1$s is the file size label and %2$d is `footprint.totalBytes / MB`. To avoid showing 491 MB twice, the spec line loses its size field (`library_model_meta` becomes «%1$s · %2$s»: params · quantization) and the new labelled line carries the numbers; if the file size is unknown the line is omitted rather than guessed. Placement: directly under the meta line, above the LIMITED note and the fit reason (`LibraryScreen.kt:748-781`).
- The 300 MB overhead stays a conservative estimate; document it as such (docs, not UI). No behaviour change to `ModelFit`.
- Test: string formatting unit test (both locales, no missing placeholders); screenshot at font scale 1.0 and 1.3 for truncation; capture the TIGHT dialog when the state is reachable (load a model first, as in G3).

**3. A5 — label the Arabic starter deck.**
- Add one caption under «جرّب أن تسأل» / "Try asking" (`EmptyConversation` in `core/design/.../Common.kt:86-133` gains a nullable `suggestionsHint`): AR «أسئلة عربية جاهزة؛ الإجابة تتبع لغة سؤالك.» / EN "Arabic starter questions — the answer follows your question's language."
- Keep `demo_chat.json` and `AssetContentRepository.suggestions()` unchanged. (If the founder wants English prompts, that is A5-O2 in 1.2.0, with its own content review.)
- Test: string parity (AR/EN), English-UI screenshot, Arabic-UI screenshot; no truncation at 1.0/1.3 font scale.

**Packaging:** versionCode 16 / versionName «1.1.2», CHANGELOG entry, signed minified APK, then the targeted evidence pass — not the whole G3:
(a) mismatch repro leg (A1), (b) Library model cards in RUNS/TIGHT/WONT\_RUN states + TIGHT dialog + WONT\_RUN row in AR and EN, at font scale 1.0 and 1.3 (A3), (c) English and Arabic empty states (A5). Re-run G3 only if a shared surface changed (none of the three touches onboarding, engine, downloads or queue).

**Founder decisions requested (before any code):**
1. Approve the 1.1.2 bundle A1 + A3(copy) + A5(label) — yes/no.
2. A3: accept the copy-only scope now, with the footprint line at 1.2.0? Or defer A3 entirely to 1.2.0?
3. A5: keep the Arabic deck labelled (O1), or do you want English prompt variants (O2, product direction, 1.2.0)?

### 6.3 Step Zero (cheapest falsification)

One debug build, one emulator run, ~25 minutes: apply the three 1.1.2 edits, run the mismatch leg and dump the model row / dialog; **kill criteria:** more than one mismatch notice, a missing/duplicated placeholder in either locale, any truncation in the dialog at font scale 1.3, or a new jank/blank-frame regression on the Library screen. If any trigger fires, revise before touching the release version.

### 6.4 Continue / kill metrics

- **Continue:** 1 mismatch notice in the two-answer repro; exactly one «أعد التوليد بالعربية»; string parity 100 % for every touched module; TIGHT dialog renders both numbers in AR and EN at 1.0 and 1.3 font scale; no new strings without both locales; targeted legs PASS.
- **Kill/rollback:** A1 repro still shows two notices on device; any layout overflow in the dialog; any change required in `ModelFit` arithmetic to make the copy true (would move A3 to 1.2.0).

### 6.5 Risks and mitigations (surviving objections)

- **Tall newest answer may hide the notice** → the existing follow-latest/scroll-to-end behaviour puts it in view; verify in the device leg.
- **The "computed now" caption could be read as a promise** → wording says it is a reading of available memory, not a guarantee; TIGHT copy already says «قد يوقفه النظام».
- **Placeholder/RTL regressions in new Arabic copy** → string parity test + RTL screenshot; Arabic Guardian's copy is final unless the founder edits it.
- **Card footprint line widening or wrapping** → the line is short by design («التنزيل 491 م.ب · التشغيل نحو 792 م.ب»); the longest entry (1.5B/1.12 GB) sets the width; proof at font scale 1.3 and in RTL before the APK is signed.
- **A5 caption may feel like an apology** → it is framed as a fact («الإجابة تتبع لغة سؤالك»), not a disclaimer.

### 6.6 What fell (recorded so it is not re-proposed blindly)

Sticky footer for onboarding (A2: withdrawn — no defect); auto-title for reopened chats (A4: withdrawn — titles already derived); caching the fit verdict; removing the 792 number; English prompt localization (until the founder asks); hysteresis (until a flicker is measured).

### 6.7 First action

~~Await the founder's answers to the three decisions in §6.2; on a yes, implement the 1.1.2 bundle exactly as scoped and run the Step Zero script before any version bump.~~ **Superseded by §7 — the founder answered on 28 Nov 21:24 (+03:00); implementation is on hold until he confirms A5 and says go.**

## 7. Decision log (founder, authoritative)

**Recorded 28 Nov 2026, 21:24–21:30 +03:00 (Asia/Baghdad). No implementation has started; the record below is the approval, not the work.**

| ID | Decision | Status |
|---|---|---|
| **FD-1** | Ship the 1.1.2 UX patch: versionCode 16 / versionName "1.1.2", signed minified release APK, targeted evidence pass (not a full G3). Bundle = A1 (gate on newest + live region + test), A3 (a)+(b)+(c), A5 label. | **APPROVED** |
| **FD-2** | A3 scope is **(a) both-number copy + (b) freshness caption + (c) card footprint line** — the founder promoted (c) from the council's 1.2.0 deferral into 1.1.2. | **APPROVED — overrides the council's downgrade** |
| **FD-3** | A5 = **label-only (a)** — the Arabic starter deck stays native Arabic content in both UI languages, with the explanatory caption in each locale's own language. No English prompt variants. | **APPROVED (28 Nov, 21:37 +03:00)** |
| **FD-4** | Do not implement anything until the founder says the discussion is finished; keep and save the approved decisions. | **IN FORCE** |
| **FD-5** | **Product-language policy (founder, 28 Nov 21:37):** the app stays **Arabic-first**; Arabic is always supported first/default; but every other language is **first-class, not second-class** — each locale has its own native content and details, and a user in each locale must never be confused by content from another locale. **No hardcoding** of text or locale-specific branches anywhere: adding a future language must be a content/translation task, not an app rewrite, and the same locale-driven mechanism must serve every section, not just the starter deck. | **IN FORCE — architectural constraint for all remaining tiers and the final plan** |
| **FD-6** | **Process:** finish Tier A decisions, then analyse/recheck each remaining tier (B, C, D, E) with the council and bring the founder a per-item option set + recommendation; once every tier's solutions are approved, produce one complete implementation plan that can be executed in full (combining coupled items, no per-item approval needed). | **IN FORCE — current phase** |

**Consequences of FD-2 to carry into the plan**

- 1.1.2 proof grows from "string-only" to include the **catalogue card layout**: AR + EN, font scale 1.0 and 1.3, RTL, longest entry (1.5B / 1.12 GB) and a short entry (0.5B / 491 MB).
- The card line and the spec line must not duplicate the size: `library_model_meta` drops its third field; the new labelled line carries «التنزيل … · التشغيل نحو …». Exact copy in §6.2.
- A3-O5 (calibrating the 300 MB overhead) and A3-O3b (hysteresis) remain suspended; nothing in FD-2 changes the arithmetic.
- Everything else in §6.1 stands: A1-O2 dropped, A1-O3 deferred, A3-O3 dropped, A3-O4 dropped, A5-O2 **rejected by FD-3 (not merely suspended)**, A5-O3 optional (badge text via resources if kept), A5-O4 dropped.
- **FD-5 implications for A5 (and every later locale change):** the caption and every user-visible string come from resources with both locales present (no hardcoded Arabic/English in Kotlin); the starter-deck content stays data-driven from the asset JSON, so a future locale adds a content entry + a locale-keyed field (with Arabic as fallback) instead of new code branches; when the deck later gains native content for another language, the mechanism must select per-locale content with an explicit fallback to Arabic, and must be reusable by other sections that carry content (suggestions, onboarding copy, sample prompts, FAQ) rather than a one-off patch. Proposed schema direction to design in the full plan: `demo_chat.json` suggestions gain an optional locale map (e.g. `prompt` per locale with `ar` as the base) and the repository resolves by current UI locale with fallback to Arabic; no per-language `if` statements.

**State of the repository at the time of this record:** HEAD `5ff987d`, 1.1.1 signed candidate untouched, no code edits for Tier A yet. The only files written for this round are [docs/40](40-issue-backlog-by-tier.md), [docs/41](41-tier-a-solutions-council.md) and the corrections in [docs/36](36-ux-audit-1.1.0-fix-record.md).
