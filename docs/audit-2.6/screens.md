# 2.5.0 screen-by-screen critique (Operate mode)

- **Mode:** Impeccable *Operate* — the visitor completes a task; scanability, consistency and native
  expectations outrank expression. Native platform: Assessment A only (the browser/detector
  assessment in `reference/critique.md` does not apply to a native app), no degraded banner.
- **Build critiqued:** 2.5.0 (About page row «الإصدار 2.5.0», device) on `emulator-5554`,
  1080×2400 @ 420 dpi (override; ≈2.625 px/dp), Android 16 (API 36), Arabic locale.
- **Date:** 2026-12-13, 23:25–23:47 +03:00 (single session, ~22 min device walk). Read-only: no app data wiped, no code edited.
- **Evidence labels:** `[device]` = capture from the running 2.5.0 build
  (`build/ux-audit-2.6/*.png`, git-ignored); `[store]` = the shipped store capture
  (`store/screenshots/*.png`, same build); `[code]` = source citation `path:line`.
  Bounds quoted in px are uiautomator bounds from the live device.
- **Not re-tested here:** long-running download/verify/failure states (would require triggering
  network work on the emulator), 200 % text, TalkBack traversal, English UI, 1.3 font scale.
  The 2.2.0 state matrix at `docs/audit-2.2/screens.md` still owns state coverage.
- **World:** Girih & Ink as shipped (ivory field, ink text, lapis as the only action colour,
  brass decoration; Amiri for display/app-bar prose, IBM Plex Sans Arabic for UI). This critique
  does **not** propose a new visual world; it measures the shipped one against `DESIGN.md`.

## Surfaces walked (10)

| # | surface | evidence | one-line verdict |
|---|---|---|---|
| 1 | Chat home, empty (new conversation) | [store] `01-home-ar.png`, [device] `09-chat-home.png` (with turns) | Hero promise is the best thing in the app; the composer below it is visibly broken |
| 2 | Chat, settled answer + actions | [store] `02-chat-answer-ar.png` | Reading type excellent; header chip and action cluster are weaker than the prose |
| 3 | Chat, stopped answer (continue/retry) | [device] `09-chat-home.png` | Remediation present but undifferentiated |
| 4 | Lab list (four tasks) | [device] `05-lab-list.png` | Honest states, all four in one viewport; copy repeats and a QA-process footnote leaks |
| 5 | Lab · OCR, empty | [device] `06-lab-ocr.png` | Two filled lapis buttons; the optional download competes with the task |
| 6 | Lab · tashkeel, empty | [device] `07-lab-tashkeel.png` | Clear, honest, sparse; ~55 % of the page is blank |
| 7 | Lab · translation, empty | [device] `08-lab-translation.png` | Same shape as tashkeel; title fits one line; honest model-judgement note |
| 8 | Settings root | [device] `01-settings-root.png`, `02-settings-root-scrolled.png` | Door list is readable; ten doors, one summary per door, one door behaves differently |
| 9 | Settings → Updates | [device] `03-settings-updates.png` | Default state instructs a button that is not on screen; duplicate title |
| 10 | Settings → About | [device] `04-settings-about.png` | Content correct; duplicate title; the identity surface is plain |

## Findings

Severity vocabulary is `docs/33-*.md`: **P0** breaks/actively misleads the core promise ·
**P1** cannot complete, does not discover the main path, or trust breaks · **P2** friction/extra
work/visible defect · **P3** polish. Counts: **P0 0 · P1 3 · P2 5 · P3 6**.

| id | sev | surface | finding | evidence |
|---|---|---|---|---|
| V-01 | P1 | Chat composer | The two composer slot actions are stacked vertically (calculator glyph floating above the mic) instead of one action row; the bar grows to ≈105 dp (275 px) instead of ≈60 dp | [store] `01-home-ar.png`, `02-chat-answer-ar.png`; [device] `09-chat-home.png`; [code] `ChatScreen.kt:966` + `SlotHost.kt:26-31` + `ToolsPlugin.kt:46` + `VoicePlugin.kt:80` |
| V-02 | P1 | Settings → Updates | The only card's visible description says the check runs «عند الضغط على «التحقق الآن»», but the «التحقق الآن» row is rendered only when the switch is on, i.e. it is absent in the default state the description is shown in; the page also shows no current version and no status in that state | [device] `03-settings-updates.png`; [code] `UpdatePlugin.kt:117-133`, `app/src/main/res/values/strings.xml:533-534` |
| V-03 | P1 | Chat header | With a conversation present the model chip ellipsises the model name to «LFM2.5 3…»: the label is the weighted, ellipsised text while the status keeps its natural width, and wordcraft + three icon actions share the row | [store] `02-chat-answer-ar.png`; [device] `09-chat-home.png`; [code] `Chat.kt:486-513` (weight + `TextOverflow.Ellipsis` on label) |
| V-04 | P2 | Lab · OCR | Two filled lapis buttons on one page: the task's primary «اختيار صورة» and the optional 7.5 MB «تنزيل المحرك»; the optional setup reads as a second primary, and a third text link «الصفحة الأصلية والنموذج» completes a four-action block | [device] `06-lab-ocr.png`; [code] `LabOcrScreen.kt:463` next to the page's primary button |
| V-05 | P2 | Updates, About | Page title printed twice: Amiri page title in the app bar, then the same words in Plex as the first section header, ~110 px apart; two typographic roles for one label | [device] `03-settings-updates.png`, `04-settings-about.png`; [code] `UpdatePlugin.kt:74,118`, `AboutPlugin.kt:55,77` |
| V-06 | P2 | Lab list | The audio card states its speech-model prerequisite three times (pill «يحتاج نموذجًا», summary, limits line «…يحتاج نموذجًا من الإعدادات › الصوت أولًا»), while the ready cards' summaries still say «يحتاج نموذج محادثة مرة واحدة» next to a «جاهز» pill | [device] `05-lab-list.png`; [code] `feature/lab/src/main/res/values/strings.xml:42-43,124-127` |
| V-07 | P2 | Lab list | The last thing on the list is engineering-process copy: «نضيف مهمة جديدة فقط بعد أن تنجح في اختبارات التطبيق.» — the user is told about the team's test gate where they expect a next step | [device] `05-lab-list.png`; [code] `LabScreen.kt:116-120`, `feature/lab/src/main/res/values/strings.xml:6` |
| V-08 | P2 | Chat home | Persona row: the pinned «المزيد» text button abuts the horizontal scroll row, which hard-clips the last chip mid-glyph at the row edge; chips are fixed at 40 dp high (`height(40.dp)`) under the 48 dp target rule | [store] `01-home-ar.png` (persona row); [code] `ChatScreen.kt:1572-1595`, `DESIGN.md:142` |
| V-09 | P3 | Chat, stopped answer | «متابعة» and «إعادة المحاولة» are the same weight and the same colour, one after the other, with no word about what differs (continue the partial answer vs start the turn again) | [device] `09-chat-home.png`; [code] `ChatScreen.kt` stop-state block |
| V-10 | P3 | Chat, settled answer | The settled generation speed is printed twice within one screen: the answer stats line «رمز/ث: 0.3» and the meter row «≈ 0.3 رمز/ث»; the meter also puts speed at the far left and the token budget at the far right of one row | [store] `02-chat-answer-ar.png` |
| V-11 | P3 | Settings root | One door (اللغة) expands in place while every other door pushes a page; expanding it pushes التحديثات/عن سِرِّك/التشخيص/النسخة الاحتياطية out of the first viewport | [device] `01-settings-root.png` vs `02-settings-root-scrolled.png` |
| V-12 | P3 | Settings pages vs Lab pages | Two page families with different body rhythm: settings body starts ~10 dp under the hairline (`SettingsPageScaffold` padding top 4 dp + section 6 dp), Lab text pages ~18 dp (vertical 14 dp + 4 dp) — same product, two top rhythms | [code] `Page.kt:101-107`, `LabTextScreen.kt:119-125`; [device] `04-settings-about.png` vs `07-lab-tashkeel.png` |
| V-13 | P3 | Settings → Updates | Door summary «متوقف» (off) is the same word a user would read as "unavailable/stopped"; it names the switch state, not the update state | [device] `01-settings-root.png`, `02-settings-root-scrolled.png`; [code] `UpdatePlugin.kt:90`, strings.xml:526 |
| V-14 | P3 | Lab · tashkeel / translation | First viewport is intro line + field + CTA + note, then ~55 % blank; no sample text and no clipboard shortcut, so the first run needs a manual paste or typing | [device] `07-lab-tashkeel.png`, `08-lab-translation.png`; [code] `LabTextScreen.kt:196-240` |

## Screen detail

### 1–3. Chat home, answer, stopped answer

**Works.** The empty-state promise («مساعدك الخاص، يعمل على جهازك ولا يغادره.» + «لا حساب. لا سحابة.
لا تتبّع.») is the strongest first viewport in the product: Amiri at display size, the eight-point
star, three concrete sample questions each with a one-line meta. Settled answers read as documents,
not bubbles — 19/33 Amiri at 20 dp margins, exactly the DESIGN.md reading surface. RTL mirroring is
correct throughout: back arrow points right on pages, chevrons sit on the left, the send button
sits at the row's end (left) with a left-pointing send glyph, nav order right→left is
المحادثة · المكتبة · المختبر · الإعدادات. The answer action row (copy, regenerate, share, flag,
read aloud) is quiet enough to keep the prose primary. Touch targets measured on device are 48 dp
where expected (composer buttons 48 dp; page back 48 dp, e.g. [944,75][1070,201]).

**V-01 (P1) — composer actions stacked.** On every chat screenshot, including the shipped store
capture, the composer shows a calculator glyph floating above the mic at the row's start. Cause is
mechanical: `ChatScreen.kt:966` passes `trailing = { SlotList(Slots.ChatComposerTrailing) }`, and
`SlotList` renders a **Column** (`SlotHost.kt:26-31`). Two contributors render into it —
`ToolsPlugin.kt:46` (order 10, the 1.8 calculator action) and `VoicePlugin.kt:80` (order 20, the
dictation mic) — so the 48 dp tools button sits on top of the 48 dp mic button inside the composer's
Row. Consequences visible in the capture: two icons at different baselines in the bar's leading
corner, no label on the upper one, and the bar inflated from the design's ≈60 dp to ≈105 dp
(275 px at 2.625 px/dp). `SlotRow` exists for exactly this case and documents itself as "a future
composer toolbar" (`SlotHost.kt:33-53`); the chat screen picked the Column host.

**V-03 (P1) — the running model's name is the text that gets cut.** On the empty home the chip is
complete: «LFM2.5 350M · جاهز على الجهاز» ([store] `01-home-ar.png`). With turns present, the
header adds history, new-chat and overflow actions, and the chip becomes «LFM2.5 3… · جاهز على
الجهاز» — the status word keeps its width while the model name is the ellipsised element
(`Chat.kt:492-511`: label weighted with `TextOverflow.Ellipsis`, status unweighted). The chip's own
comment says it is the doorway to the model passport, so the identity the product promises
("your model, on your device") is the part that disappears. The shipped store capture shows the
same truncation, so this is not an emulator artifact.

**V-08 (P2) — persona row.** A horizontally scrolling chip row plus a pinned «المزيد» TextButton
(`ChatScreen.kt:1572-1595`). Because the scroll row has no edge treatment, the last chip is
hard-clipped mid-glyph against the pinned button; the cut reads as a rendering fault on the empty
home. The chips are also constrained to 40 dp (`:1589`), under the 48 dp rule stated in
`DESIGN.md:142`; the knock-on target height is measurable at the screen edge.

**V-09 / V-10 (P3).** After a stop, «متابعة» and «إعادة المحاولة» are identical text buttons; the
difference (keep the partial answer vs discard and re-run) is not stated, and a turn that ended
early is exactly when the user needs that distinction. When an answer settles, speed appears twice
(stats line and meter) and the meter row splits speed (far left) from the token budget (far right)
across the full width, which reads as two unrelated readouts.

### 4. Lab list

**Works.** All four tasks fit one viewport with a state pill each: OCR «جاهز», audio «يحتاج نموذجًا»,
tashkeel «جاهز», translation «جاهز». The prerequisite pill is honest (the audio task really has no
speech model installed on this device), which is the 2.2.1 fix holding. Card anatomy is consistent:
icon, title, summary, limits line, chevron; subtitle «مهام تعمل على جهازك» states the promise of the
whole surface in five words.

**V-06 (P2) — one prerequisite said three times.** Card 2 repeats the speech-model fact in the pill,
the summary and the limits line ("…تحويل الكلام يحتاج نموذجًا من الإعدادات › الصوت أولًا."). On the
other hand, cards 3 and 4 keep the sentence «يحتاج نموذج محادثة مرة واحدة» while their pill says
جاهز, so a ready task's body still reads like an unmet prerequisite. One rule per card — state pill
for current readiness, body for what the task does — would remove both.

**V-07 (P2) — the footnote is about us, not about the user.** The list ends with «نضيف مهمة جديدة فقط
بعد أن تنجح في اختبارات التطبيق.» That is an engineering-process statement (the 2.2.0 plan's own
words) shown to a user who is looking for their next task. The last line of an Operate surface
should be an affordance or a sign-off the user can act on.

### 5–7. Lab pages (OCR, tashkeel, translation)

**Works.** Each page opens with one sentence of what it does and what it needs, then the field or the
two source buttons, then the action. The tashkeel and translation limits lines are the honesty the
product promises: «التشكيل اجتهاد النموذج لا قاعدة قطعية» / «الترجمة اجتهاد النموذج لا نص معتمد» —
before the first run, not after a bad result. Disabled run buttons are visible-but-muted (tashkeel
«شكّل النص», translation «ترجم إلى العربية»), not hidden. Page titles fit one line in Amiri and are
not clipped at 420 dpi («ترجمة من الإنجليزية إلى العربية» fits at 943 px). Field labels float
correctly in the empty state (`النص العربي`, `النص الإنجليزي`), the Arabic field is RTL and the
English-input field keeps an RTL label with content-direction text, which is the correct choice for
an Arabic UI.

**V-04 (P2) — OCR has two primaries.** At idle the page offers a filled lapis «اختيار صورة», an
outlined «التقاط صورة», then a second filled lapis «تنزيل المحرك» in the optional-engine block
(`LabOcrScreen.kt:463`), plus a text link. The engine is explicitly optional and explicitly not
promised to be more accurate (`:432-437`), yet it is painted with the same action weight as the
task's first step. In Operate mode the first button on this page is the one the user came for; the
optional 7.5 MB setup should be tonal/outlined or a single row with its own state.

**V-14 (P3) — emptiness is not a problem by itself, but the page gives no shortcut.** Two thirds of
each text page is blank below the CTA. A sample line ("جرّب نصًا") or a paste-from-clipboard action
next to the field would let a first-time user run the task without leaving the app to find text.

### 8–10. Settings

**Works.** The door list is the clearest settings surface in the app: ten doors, each with a live
summary line that carries state instead of a generic subtitle (e.g. الصوت «نقرة · لا يوجد نموذج»,
متقدم «البحث الدلالي غير مهيأ», التحديثات «متوقف», النسخة الاحتياطية «نسخة محلية واحدة»). The switch
row on Updates is a single 48 dp checkable target ([53,332][1027,587]); back arrow is 48 dp. The
About page's privacy statement is now accurate for 2.5.0: «خمسة طلبات فقط: أربعة تبدأها أنت … وواحد
اختياري للتحقق من التحديثات…». Licences row states «30 مكوّنًا» and the note says the texts are
bundled in-app, which is the right level of detail for About.

**V-02 (P1) — the Updates page tells the user to press a button that is not there.** In the default
state (check off — the shipped default), the page is one card: title «التحقق من التحديثات», the
switch, and the always-visible description «…يسأل GitHub عن أحدث إصدار عند فتح التطبيق (مرة كل 12
ساعة) وعند الضغط على «التحقق الآن».» The «التحقق الآن» row only exists inside `if (enabled)`
(`UpdatePlugin.kt:133`), so the page's own copy names a control the reader cannot see. In the same
state the page shows no current version, no last-check time and no result — the branch that would
render them is inside the same gate (`:141-163`). The user's reasonable question ("am I current?")
is unanswered until they enable a network check they may not want. The page still has ~62 % blank
space under the card. Fix direction: always render the status/current-version rows; render the check
row disabled with an explanation instead of removing it, or rewrite the description so it does not
reference the hidden row.

**V-05 (P2) — same title twice.** Both Updates and About print their name in Amiri in the app bar and
again in Plex as the first section header (`UpdatePlugin.kt:74,118`; `AboutPlugin.kt:55,77`). Two
typefaces for one label on two adjacent lines is the one place the app breaks its own
display-vs-UI rule: a section header that repeats the page title is structural padding, not
hierarchy. Other settings pages either start with their first real section or use a distinct label,
so this is a two-file fix, not a system change.

**V-11 / V-13 (P3).** The language door expands inline while every other door navigates; after
expanding it, eight of ten doors are below the fold, so the first viewport no longer answers "where
is X" without scrolling. The Updates door summary «متوقف» describes the switch, not the update
state, and reads as "updates are stopped/unavailable".

## The single worst first-impression defect

**V-01 — the stacked composer actions.** The first screen of the app is the empty chat, and the
composer is the one control a first-time user is certain to look at. In that bar the two contributed
actions render as a vertical stack: the calculator glyph hangs above the mic, off the button
baseline, unlabelled, inside an ivory pill; the bar itself is ≈105 dp tall instead of ≈60 dp. It is
visible in both the shipped store screenshots and every live capture, which means it is what a
store visitor and a first-run user both see. It does not stop anyone from sending a message, which
is why it is P1 and not P0 — but it is the defect that makes the product look un-finished at the
exact moment it is trying to look calm and deliberate.

## The single highest-leverage fix

**Render `chat.composer.trailing` with `SlotRow` instead of `SlotList`** — one line at
`feature/chat/src/main/java/app/sirrak/feature/chat/ChatScreen.kt:966`:

```kotlin
trailing = { SlotRow(Slots.ChatComposerTrailing) },
```

`SlotRow` already exists in core design for this exact purpose (it documents itself as the
composer-toolbar host, `SlotHost.kt:33-53`), so this is a host-choice correction, not a new
component. It fixes the first-impression defect on every conversation, for both present and future
composer contributors, and it is verifiable with one screenshot. It also exposes the next question
honestly — mic + calculator + paperclip + send in one 48 dp row is tight at 1080 px — so the follow-up
is a deliberate decision about which of those actions belongs in the bar, not another layout patch.

## Top-10 fix list (ordered by leverage ÷ effort)

1. **V-01** · `ChatScreen.kt:966` — use `SlotRow` for the composer trailing slot (one line; fixes the
   primary-surface break).
2. **V-03** · `Chat.kt:486-513` + chat header — stop ellipsising the model name: give the chip the
   width it needs (move the status word to the passport sheet / a status dot, or put the chip on its
   own row, or fold the three header actions into the overflow menu).
3. **V-02** · `UpdatePlugin.kt:117-163` — always show current version + status; do not hide the
   «التحقق الآن» row that the visible description names (render it disabled with the reason).
4. **V-05** · `UpdatePlugin.kt:118`, `AboutPlugin.kt:77` — delete the duplicate section header (or
   replace it with a real subgroup title).
5. **V-04** · `LabOcrScreen.kt:463` — demote «تنزيل المحرك» from filled to tonal/outlined; keep one
   filled action per page.
6. **V-06** · `feature/lab/src/main/res/values/strings.xml:42-43,124-127` — one prerequisite statement
   per card; drop «يحتاج نموذج محادثة» from the body once the pill says جاهز.
7. **V-07** · `LabScreen.kt:116-120` + `feature/lab/src/main/res/values/strings.xml:6` — replace the
   QA-process footnote with a user-facing line (or remove it).
8. **V-08** · `ChatScreen.kt:1572-1595` — 48 dp chips + edge padding/fade on the persona row so the
   last chip is not clipped against «المزيد».
9. **V-09** · chat stopped-answer block — word the difference between «متابعة» and «إعادة المحاولة»
   (e.g. "أكمل من حيث توقّف" vs "ابدأ الإجابة من جديد"), or style one as primary and the other as text.
10. **V-12/V-13** · `Page.kt:101-107` vs `LabTextScreen.kt:123` — settle one page-body top rhythm;
    and give the Updates door a summary that names the update state («لم يُفحص بعد» / «محدّث»), not
    the switch state.

## Six-line summary for the lead

1. Walked ten 2.5.0 surfaces on `emulator-5554` (1080×2400 @ 420 dpi) plus the shipped store
   captures; no P0 found — **P1 3 · P2 5 · P3 6**.
2. Worst first-impression defect: the chat composer's two slot actions stack vertically (calculator
   above mic, bar ≈105 dp instead of ≈60 dp) on every conversation, including the store screenshot;
   cause is `SlotList` used as the composer trailing host (`ChatScreen.kt:966`).
3. Highest-leverage fix: swap that host to the existing `SlotRow` — one line, fixes the primary
   surface for all present and future composer actions.
4. Other P1s: the model chip ellipsises the running model's name to «LFM2.5 3…» once a conversation
   exists, and Settings → Updates' only visible description instructs a «التحقق الآن» button that is
   hidden in its default off state (page shows no version or status at all).
5. P2s: OCR page carries two filled lapis primaries (optional engine download tied with the task),
   duplicate page titles on Updates and About, Lab card prerequisite stated three times, a QA-process
   footnote in the Lab list, and the persona row clipping a chip mid-glyph at 40 dp height.
6. What holds: reading-surface typography, RTL mirroring, honest model-judgement copy, 48 dp targets
   where measured, and a genuinely clear settings door list; everything above is fixable inside the
   shipped Girih & Ink system — no new visual world needed.
