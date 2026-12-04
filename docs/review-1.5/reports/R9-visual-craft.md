# R9 — Visual craft & consistency

**Sirrak 1.5.0 UI/UX review · one reviewer · READ-ONLY**
Evidence: `build/ux-audit/review-1.5/pilot` (91 manifest rows, 73 valid). Emulator-only: Pixel-class AVD, Android 16 / API 36, 1080x2400 px @ 420 dpi (~411 dp), Arabic RTL, Girih & Ink light unless a row says otherwise. Captured 2 Dec 2026.

**Mode:** Operate. `impeccable context` was run once against this repo (platform: android) and its native-Android audit guidance applied: Material 3 structure, 48 dp targets, dark theme and font scale inside the pass, screenshots from the emulator only. The skill's interview step was substituted by the fixed brief (subagent brief), as the skill permits.

**Method.** Screenshots for composition; `dumps/*.xml` for exact bounds and verbatim strings; PNG pixel probes via ffmpeg where colour or stroke is the claim; the two recordings sampled as 10-frame filmstrips for motion; every code ref read with grep/read before citing. Strings are quoted from the dumps (node text, never retyped); anything I propose is marked *(proposed)*.

---

## Findings

### R9-01 — Two accent families, one meaning: "selected"
- **severity:** P2
- **page + state:** Settings / Appearance at 130% (63); also Appearance 100% (62), Library tabs (01, 55)
- **evidence:** shots `63-settings-130-ar.png`, `62-settings-appearance-ar.png`, `01-library-models-top-ar.png`, `55-library-media-ar.png`; dumps `63-settings-130-ar.xml`, `01-library-models-top-ar.xml`
- **exact strings:** «النظام» · «الأكبر» · «حجم النص» · «جِرِه والحِبر»
- **measured:** on 63 the segmented control's selected cell paints `#D8E2F0` (216,226,240 = lapis `primaryContainer`); the selected text-size row and the selected colour-pack row, about 900 px below it on the same screen, paint `#D6E9E5` (214,233,229 = turquoise `secondaryContainer`). Ground `#F7F3EA`. The same mint appears on the pack picker rows.
- **code:** `core/design/src/main/java/app/sirrak/core/design/Settings.kt:149` (segment uses `primaryContainer`) vs `core/design/src/main/java/app/sirrak/core/design/FontScale.kt:137` and `core/design/src/main/java/app/sirrak/core/design/ThemePackPicker.kt:48` (rows use `secondaryContainer`)
- **category:** colour · state consistency
- **consequence:** "selected" reads as two different things within one screen and across the app, and the second one is turquoise — the role DESIGN reserves for source/citation emphasis only (DESIGN.md:115). On the pack list the mint row also sits beside previews whose action bar is a third colour, so one screenful shows three accents where the world allows one plus brass.
- **proposed change:** *simple* — point `FontScale.kt:137` and `ThemePackPicker.kt:48` at `primaryContainer`, so every "chosen" surface is the same container. *advanced* — move selection into the token layer as a `selectionContainer`/`selectionBorder` pair and add a test asserting one container role is used for selection, the way `ThemePacksTest` already pins the 20 contrast pairs.
- **effort:** S · **confidence:** high
- **falsification test:** probe any third selected row on any screen; if it paints `primaryContainer`, the finding is a two-screen artefact and is withdrawn. DESIGN contains no sentence naming `secondaryContainer` as a selection role.
- **structural:** no · **needs-phone:** no · **outside-contract:** no

### R9-02 — The active conversation is marked with a floating coloured side rule
- **severity:** P2
- **page + state:** Chat / history drawer, one conversation active (52)
- **evidence:** shot `52-chat-history-ar.png`; dump `52-chat-history-ar.xml`; crop `_r9tmp/history-1.5x.png`
- **exact strings:** «المحادثات» · «ابحث في محادثاتك…» · «خيارات المحادثة»
- **code:** `feature/chat/src/main/java/app/sirrak/feature/chat/ChatHistory.kt:421` (active row gets `surfaceContainerHigh`) and `:430-436` (a 3 dp x 34 dp `primary` bar, `RoundedCornerShape(2.dp)`, inset 12 dp from the row's edge)
- **category:** pattern · state consistency
- **consequence:** the same state is marked twice (fill plus rail), and the rail is a coloured side border — the one thing DESIGN's don'ts name explicitly. Because it is 34 dp tall inside a ~96 dp row and stops short of both rounded corners, it does not read as a selection rail: it reads as a scrollbar or a storage meter parked on the row. It is also the third selection idiom in the app (container tint in the tabs, mint container in Settings rows, rail here).
- **proposed change:** *simple* — delete the rail and keep the `surfaceContainerHigh` fill, matching the tab and Settings idiom after R9-01. *advanced* — if the drawer needs a stronger active mark, promote the title to `titleMedium` + `onSurface` and keep the container; no rule.
- **effort:** S · **confidence:** high
- **falsification test:** a second screen using the same rail for the same meaning (there is none), or a DESIGN line sanctioning a coloured side rule (DESIGN.md:498 forbids it).
- **structural:** no · **needs-phone:** no · **outside-contract:** no

### R9-03 — The empty chat repeats the girih mark five times and paints the first one in the action colour
- **severity:** P2
- **page + state:** Chat / first run, no model (33); same composition in 12
- **evidence:** shots `33-chat-first-run-no-model-ar.png`, `12-chat-empty-ar.png`; dump `33-chat-first-run-no-model-ar.xml`
- **exact strings:** «مساعدك الخاص،
يعمل على جهازك ولا يغادره.» · «لا حساب. لا سحابة. لا تتبّع.» · «جرّب أن تسأل» · «ما الفرق بين القياس والاستنباط في أصول الفقه؟»
- **measured:** the hero star is dark blue (lapis); the four suggestion rows each carry a small brass star at 16 dp; suggestion rows and their text start at x=63 (24 dp) while the composer and everything else on the page start at x=53 (20 dp) — a 10 px jog down the page edge.
- **code:** `core/design/src/main/java/app/sirrak/core/design/Common.kt:105` (`GirihMark(..., tint = MaterialTheme.colorScheme.primary)` overrides the component default), `core/design/src/main/java/app/sirrak/core/design/Girih.kt:40` (`tint: Color = ...brass`), `Chat.kt:437` (one `GirihMark` per suggestion), `Common.kt:101` (`padding(horizontal = 24.dp)`)
- **category:** colour role · ornament · spacing lattice
- **consequence:** DESIGN ships the mark as "one eight-point star drawn with a Canvas in brass" and asks for the girih mark and brass to be "one structural moment each"; here the mark is used as a bullet five times and the hero copy is tinted with the action colour on a screen where no action is being sent. That weakens both signals: lapis stops meaning "you can act", and the ornamental mark stops being an event.
- **proposed change:** *simple* — drop the `tint` override (brass), remove the per-row `GirihMark` (a ruled row needs no bullet), set `padding(horizontal = 20.dp)`. *advanced* — give the suggestion row one non-ornamental leading mark (a hairline rule or the deck's own numbering) and keep the star for the streaming and empty hero only.
- **effort:** S · **confidence:** high
- **falsification test:** `Girih.kt:83` documents the filled star as "a small filled star used as a bullet/tick", so per-row use is defensible on its own; if that comment is the ruling, the repetition half weakens — but the lapis hero (`Common.kt:105`) and the 24 dp margin (`Common.kt:101`) remain independent, measured defects.
- **structural:** yes · **needs-phone:** no · **outside-contract:** no

### R9-04 — The three "dark theme" captures are light; dark contrast is unreviewed
- **severity:** P1 (evidence-blocking) — P2 if it turns out to be a capture error only
- **page + state:** Chat 66, Library 67, Settings 68, labelled "dark theme / Lapis Night dark"
- **evidence:** shots `66-chat-dark-ar.png`, `67-library-dark-ar.png`, `68-settings-dark-ar.png`, `65a-chat-130-ar.png`; dumps `66-chat-dark-ar.xml` … `68-settings-dark-ar.xml`; pixel probes
- **measured:** 66 ground = `#EFF2F6` (239,242,246) = Lapis Night **light** ground; 67 and 68 = `#F6F8FB` (246,248,251). The dark ground the contract specifies is `#0F1416` (DESIGN.md:109). Separately, 65a's ground is `#F3F2E5` = Turquoise Dawn **light**, while `manifest.csv` rows 65a and 66-68 carry "Girih & Ink (light)" and the pilot README calls 66-68 "dark theme".
- **exact strings:** «ليلي» · «نهاري» · «النظام» (the control that should have produced the dark state)
- **code:** contract only — DESIGN.md:109 (ground `#0F1416`: "Dark is a first-class night majlis scheme"); no app code path is proven at fault.
- **category:** theme coverage · evidence integrity
- **consequence:** no genuine dark render exists in the pack, so every dark-contrast claim in the 1.5.0 review is unsupported and the "first-class dark scheme" is untested. Two causes are possible and must not be conflated: (a) the capture session applied a pack but not the night mode, or (b) Appearance → «ليلي» did not apply and the app stayed in the day scheme — which would be a P1 product bug, not an evidence defect. The manifest also mislabels 65a's pack, so any colour claim made on the 130% frame is confounded.
- **proposed change:** *simple* — re-capture 66-68 with `cmd uimode night yes` **and** Appearance → «ليلي», probe the ground before accepting them, and correct the manifest/README mapping for 65a. *advanced* — add a day/night/130% trio per surface to the capture script so a pack or mode change can never silently substitute for the state under review.
- **effort:** S · **confidence:** high on the frames, low on the cause
- **falsification test:** one night-mode capture whose ground probes ≈`#0F1416`. If it does, this is a labelling defect only.
- **structural:** no · **needs-phone:** no · **outside-contract:** no

### R9-05 — At 130% the model chip collapses to four letters while its status keeps full width
- **severity:** P2
- **page + state:** Chat header, model ready, text size 130% (65a); compare 51b at 100% and 66
- **evidence:** shots `65a-chat-130-ar.png`, `51b-chat-answered-ar.png`, `66-chat-dark-ar.png`; dumps `65a-chat-130-ar.xml`, `51b-chat-answered-ar.xml`
- **exact strings:** node text is «arabic char chat 28m q8 0 guard» in both frames; painted as `ara…` at 130% and `arabic ch…` at 100%, beside «جاهز على الجهاز»
- **measured:** at 100% the chip label node is [661,204][823,252] and already ellipsised; at 130% roughly four Latin glyphs of it survive while the static status «جاهز على الجهاز» keeps its full width. The dump confirms the full 30-character model name is still the node text — only the painting is cut.
- **code:** `Chat.kt:489-503` — the label is `Modifier.weight(1f, fill = false)`, `maxLines = 1`, ellipsised; the status Text is unweighted, so it is measured first and keeps natural width (the comment at `:493-494` records this as a deliberate P1-22 trade-off).
- **category:** typography · hierarchy under font scale
- **consequence:** the chip is the only door to the model sheet, and at the app's largest supported text size it says nothing: the identifier is destroyed to protect a status word that also exists in Library → Models. The trade-off was correct at 100% but inverts at 130%, which is the size the setting exists for. It is the one cramped-130% case in the pack that survives every other surface's reflow.
- **proposed change:** *simple* — give the status the weight and the ellipsis (it is the redundant half), or hide the status below a measured width and keep the name. *advanced* — a two-line chip at ≥115% (name on line 1, status on line 2) inside the same 48 dp target, which keeps both facts and reads as a passport stamp rather than a truncated tag.
- **effort:** S · **confidence:** high
- **falsification test:** a dump of 65a showing the painted label ≥8 characters, or a 130% capture on a wider viewport where the label survives — the emulator is 411 dp; 46 (360 dp) at 130% would show whether it degrades further.
- **structural:** yes · **needs-phone:** no · **outside-contract:** no

### R9-06 — Onboarding steps 1 and 3 disagree about where the page ends and where the action lives
- **severity:** P2
- **page + state:** Onboarding 1 of 3 (30), 3 of 3 (32); 2 of 3 (31) for comparison
- **evidence:** shots `30-onboarding-01-ar.png`, `31-onboarding-02-ar.png`, `32-onboarding-03-ar.png`; dumps `30-onboarding-01-ar.xml`, `32-onboarding-03-ar.xml`
- **exact strings:** «1 من 3» · «خصوصيتك أولًا» · «التالي» · «تخطّي الآن» · «3 من 3» · «اختر نموذجك» · «تنزيل النموذج الموصى به» · «رجوع» · «لاحقًا — سأحتاج نموذجًا أولًا»
- **measured:** on 30 the primary button's text is at y 1202-1257 and the last element («تخطّي الآن») ends at y=1383, leaving ~810 px of empty page below it (37% of the 2196 px usable height); the primary action sits at ~56% of the screen. On 32 the same action is at y 1788-1843 and the page ends at y=1969 (10% empty). The primary action therefore moves 586 px between two consecutive steps.
- **code:** `feature/models/src/main/java/app/sirrak/feature/models/OnboardingScreen.kt:272-276` — `ReadingColumn` wrapping a top-anchored `Column(...).verticalScroll(...)`; each step appends its actions inline (the action rows at `:326` and `:356`), so the button's y is a by-product of copy length.
- **category:** composition · hierarchy
- **consequence:** the first screen a new user sees is a headline, one paragraph, a card and a button with a large ivory void beneath — it reads as an unfinished form rather than as the quiet desk the rest of the app establishes. The primary action also moves between steps, so "where is Next" has to be re-found on every swipe of a three-step flow.
- **proposed change:** *simple* — a fixed footer slot (primary button + skip) pinned above the system bar, with the step body centred in the remaining space; that alone makes 1/3 and 3/3 end at the same y. *advanced* — one onboarding scaffold with header (progress + «n من 3»), centred body and footer, so a step cannot drift and the composition survives 130%.
- **effort:** M · **confidence:** high
- **falsification test:** a 130% or tablet capture of the flow showing the action anchored; or a design ruling that onboarding actions are intentionally inline.
- **structural:** yes · **needs-phone:** no · **outside-contract:** yes — DESIGN.md:403-406 fixes the flow's progress bar and «n من 3» label but says nothing about step composition or where the primary action sits; a footer slot would add that rule to the contract.

### R9-07 — The Media page is a column of five equal paragraphs, and its import rows have no affordance
- **severity:** P2
- **page + state:** Library / Media, nothing imported (55); after a failed save (58) the same page is unchanged
- **evidence:** shot `55-library-media-ar.png`; dump `55-library-media-ar.xml`
- **exact strings:** «استيراد مستند» · «استيراد صورة» · «استيراد مقطع صوتي وتفريغه» · «غير متاح: لا يوجد نموذج تفريغ Whisper مُنزَّل.» · «المساحة المستخدمة: 513 kB» · «العناصر المؤقتة لا تُفهرس أبدًا، ويُحذف ملفها عند إغلاق التطبيق.»
- **measured:** between the tab row and «السياسة الافتراضية» the page renders one intro paragraph, three rows, then four more full-width muted paragraphs (gate explanation, storage total, size limits, temporary-file note) at the same size and colour; the two enabled rows carry no trailing glyph, and the third row's trailing slot holds a two-line status instead.
- **code:** `app/src/main/java/app/sirrak/MediaLibrarySection.kt:184`, `:197`, `:210` (the three import rows) and `:238` (`SettingsNote(R.string.media_import_note)`) — one row shape and one note style for every line of prose.
- **category:** hierarchy · affordance · state distinction
- **consequence:** nothing scans. The only three things a user can do on this page look like the five things they can only read, and the one row that *is* disabled (audio) is distinguished only by a status sentence in the slot where the other two rows show nothing — so "enabled" and "disabled" are told apart by absence. A first-time user cannot tell that «استيراد مستند» is a button.
- **proposed change:** *simple* — one trailing chevron (or the import glyph) on the two enabled rows, the disabled row's reason reduced to one line with the gate glyph, and the four paragraphs collapsed to one note plus a "Policy" link. *advanced* — a Media section built from the same row primitive as Settings (leading glyph, label, trailing action/state, one caption) with the explanatory prose moved behind «السياسة الافتراضية», which already exists as a section.
- **effort:** M · **confidence:** high
- **falsification test:** a Media state with documents imported (none captured — see "States not reviewed"); if the rows then show counts and chevrons, the affordance half of the finding is empty-state-only.
- **structural:** yes · **needs-phone:** no · **outside-contract:** no

---

## Craft anchors (consistency that holds)

Three things I checked *for* consistency and found holding — they are the baseline the fixes above should not disturb.

1. **Composer geometry survives the scale change.** In 33 and 65a the composer's field node keeps the same width and bottom edge — [331,1916][875,1985] at 100%, [331,1898][875,1985] at 130%: same 20 dp margins, 26 dp radius, 1 dp hairline, same slot order (clip at start, text, mic, send disc at end). The bar grows 18 px upward to hold the larger text instead of clipping. This is the most reliable object in the app.
2. **The two-family type rule holds everywhere I looked.** Amiri appears only in display, assistant prose and the wordmark; every control, label and value is IBM Plex Sans Arabic. No screen falls back to a system face, and no control borrows the serif for emphasis.
3. **The navigation bar is one component, three places.** Chat / Library / Settings: icon in a lapis-container pill, label always visible, same targets at 100% and 130% (33, 51b, 55, 65a, 66). Whatever happens to selection elsewhere (R9-01, R9-02), the shell itself is consistent.

## Checked and not raised

- **The segmented control's outline — measured, withdrawn.** The brief's hypothesis was a doubled outline at the segment seam. I probed the source pixels: the outer border, the seam between two segments and the selected cell's outer edge are all the *same* 3 px of `#767C81` (118,124,129) at this density (~1.14 dp), and the selected cell's border is grey like the rest, not lapis — so `activeBorderColor = primary` (`Settings.kt:151`) is not painting, and there is no two-tone outline and no doubled seam. Not a finding.
- **The answer action row under prose (51b).** I first read it as uneven, then measured the four glyph centres at 147 px steps — it is a regular 48 + 8 dp rhythm. Not a finding. (The two plugin actions are 20 dp touch targets, which belongs to the a11y reviewer, not R9.)
- **The attach sheet's disabled rows (53)** *are* faded — «مستند» and «صورة» render in muted ink while «نص مشارك» is full ink. Not a finding.
- **The model sheet's filled primary button is a destructive action** («إلغاء تحميل النموذج») with the benign «افتح المكتبة» demoted to a text button (54) — a real hierarchy inversion, held back only by the 8-finding cap; it is the strongest candidate for an eighth finding.
- **One transition frame** in `recordings/rec-chat.mp4` (~10 s, entering Chat from Settings) shows the app's own navigation bar over an unpainted black band while the destination cross-fade runs; the frames either side are correct. One frame is not enough to raise it — re-capture at 60 fps and check whether the shell's background is missing for the length of the 240 ms animation (DESIGN.md:238-241) before calling it a motion defect.

## States not reviewed

- **True dark scheme** — the pack contains no dark render (R9-04); every colour claim for night mode is untested.
- **Text at 85% and 115%** — only 100% and 130% were captured; mid-scale reflow is unverified.
- **Landscape, tablet/foldable, 200% system font** — not captured and not in the app's own scale; DESIGN defers tablet layout.
- **English Settings, Voice, About, Onboarding** — English evidence is Library-only (41-43); cross-locale craft is unverified outside one screen.
- **Imported-document Media state** — no successful import exists (58 shows the list unchanged), so R9-07's populated state is unseen.
- **Downloads paused/error, model delete dialog, more than two installed models** — not captured.
- **Motion** — the two 45 s recordings were sampled as 10-frame filmstrips (5 s apart): the inking star, the live token meter and the post-stream appearance of the answer actions all read correctly. Frame-by-frame easing, sheet open/close and destination transitions are unreviewed, and no reduced-motion path exists to review (DESIGN defers it).
- **Real hardware** — every measurement here is emulator-only; nothing in this report claims phone behaviour.

## Scope verdict

**R9's visual-craft dimension is reviewable but not clean.** The world's bones are intact and unusually strict for a 1.4.0: two bundled families used by role, one action colour, hairlines instead of shadows, and a composer and shell that survive 130% with their geometry intact (the two anchors above are real). What fails is *consistency between components*: selection is spoken in three accents (R9-01, R9-02), the empty state spends the girih mark five times in two colours (R9-03), and the two surfaces carrying the most first-run traffic — onboarding and Media — fall back to plain text stacks with no composition (R9-06, R9-07).

Two of these block a clean verdict rather than a merge. **R9-04** removes a whole dimension from the evidence pack: no dark render exists, so the "first-class dark scheme" cannot be certified in 1.5.0, and if the night switch itself is the cause it is a P1 product defect, not a capture slip. **R9-05** is the one place where 130% still breaks: the header discards the model's name to keep a status word.

The brief's own hypothesis about a doubled segmented-control outline did not survive measurement, and neither did the uneven action row — both are recorded above so they are not re-litigated. No bidi break was found in any reviewed string: mixed Arabic/Latin lines (dates in history rows, «1.12 GB» cards, the LTR token meter) all hold their reading order, and the forced-LTR values from M4/M10 are doing their job.

Recommended order: R9-04 (re-capture, decide cause) → R9-01 (one selection container) → R9-03 (mark discipline) → R9-06 / R9-07 (two composed surfaces) → R9-02, R9-05.

The change set is small and central: six of seven findings are fixed in `core/design` (Settings.kt, FontScale.kt, ThemePackPicker.kt, Common.kt, Chat.kt) or in one app-level section (MediaLibrarySection.kt) without touching copy, behaviour or the frozen strings. Nothing here needs a phone to confirm except the one state the pack does not contain.
