# Sirrak 2.2.0: copy, claims and product-truth audit

**Auditor:** copy-claims-auditor, reporting to lead  
**Date:** 2026-12-11, Asia/Baghdad  
**Release audited:** Sirrak 2.2.0, versionCode 29, release commit 3de118e, annotated tag v2.2.0 (tag object 3063c45), HEAD 6c87c4f.  
**Deliverable:** this file only. No source, test, store asset, website input or generated surface was edited; no git mutation, Gradle, adb, emulator or network run was made.

## 0. Verdict

| Severity | Count | Meaning |
|---|---:|---|
| P0 | 2 | A shipped or canonical public surface states something false about privacy or the current release. Fix before the next build is called done. |
| P1 | 5 | A visible surface is stale or overbroad enough that a careful reader cannot tell what 2.2.0 actually is. |
| P2 | 5 | Polish or evidence-record precision; no user is blocked. |

**Top three:**

1. **P0-1** — The shipped About screen says **three** network requests; the shipped endpoint registry, the hosted policy and the store listing say **four**.
2. **P0-2** — The root PRIVACY.md is still **policy version 2 / Applies to 1.1.0**, while the app opens the hosted page whose policy is **version 4 / 2.2.0**.
3. **P1-2** — The website says every screenshot is the shipping build, but the screenshots come from 1.3.0/1.4.0, show a three-tab bar and an About frame that says 1.4.0; no Lab frame exists.

The release record itself (docs/71-2.2.0-release-record.md) is unusually honest about limits. The damage is almost entirely in the **outer shell**: the repo's front page, root policy copy, store evidence files and screenshots were not carried forward with the release.

---

## 1. Evidence and method

### 1.1 Shipped versus working tree

The audit reads the **tagged release** and treats it as what users received. At audit time the working tree also contained uncommitted edits from a parallel truth pass:

- CONTRIBUTING.md: test count changed to 1,301;
- app/src/main/res/values/strings.xml and values-en/strings.xml: privacy statement changed to four requests;
- docs/60-emulator-only-evidence.md: status moved to 2.2.0;
- store/README.md: partial 2.2.0 artifact rows added, but a stale 1.4.0 row remains.

Those edits are **not** in tag v2.2.0. P0-1 therefore describes the shipped APK and says explicitly that a working-tree fix exists but is uncommitted. README.md and README.ar.md were **not** modified at audit time, so P1-1 is not an artifact of the truth pass.

### 1.2 Method

Static reading of the public surfaces named in the brief, plus the source of truth for each number: app/build.gradle.kts, app/src/main/assets/config/app.json, the app and Lab string resources, docs/71, docs/68, docs/69, docs/61, docs/59, docs/64, docs/58, docs/29, docs/04, docs/27, CHANGELOG.md, store/claim files and the claim scripts. Arabic strings are quoted from values/strings.xml; English from values-en/strings.xml.

No evidence is invented. Where a fact could only be established by running the app or reading a live console, the report says **not observable from this repo** and does not upgrade it to a finding.

### 1.3 Limits

- No Android build, test run, emulator, physical phone, Play Console, or deployed website was used. All checks are repository-static.
- Screenshot contents are established from provenance and filenames, not from a fresh pixel-by-pixel inspection.
- The release APK was not decompiled; shipped strings are read at the tag, not extracted from the compiled APK.
- A full dependency/SDK audit for telemetry was not performed; the network claim is supported only by the endpoint registry and public copy.
- 63 documents are indexed by docs/README.md; this audit read only the ones that own a claim above.

---

## 2. Mission A: public promises versus 2.2.0

The table starts from the public wording, then checks the 2.2.0 evidence. A "Holds" verdict means the substance is true even if the surrounding page is stale; the stale page itself is a finding below.

| # | Promise, as a user would read it | Where it is made | What 2.2.0 actually does | Verdict |
|---:|---|---|---|---|
| 1 | Offline is the default; core flows work without a network; no web search, leaderboard or cloud. | docs/04-product-spec.md:29-31; PRODUCT.md:23; website/content/en.json:61-64 | Registry contains only four model/file requests (app/src/main/assets/config/app.json:47-80); OCR works from first launch (docs/71:43); audio needs a one-time speech model (docs/71:70). | Holds, with the audio prerequisite stated in-app. |
| 2 | Only four user-started requests: model download, Hugging Face search, capped GGUF probe, direct-link speech/embedding download. | store/listing/en/full_description.txt:1,28; website/content/en.json:61-64; PRIVACY.md:11-13; store/claims/endpoints.md:5 | Registry lists exactly those four, all userInitiated (app/src/main/assets/config/app.json:47-80); hosted policy v4 (website/content/policies.json:8). | Holds in the registry, policy and store listing; contradicted in README, README.ar, PRODUCT and the shipped About screen. |
| 3 | No chat or speech model is bundled; the Lab includes a 1.4 MB Arabic OCR asset. | README.md:95; README.ar.md:94; website/content/en.json:94; store/listing/en/full_description.txt:23; PRIVACY.md:118-119; docs/71:18,50 | app/src/main/assets/tessdata/ara.traineddata is 1,432,056 B; docs/71:50. | Holds. |
| 4 | Nothing is bundled / no model is bundled / the app ships no model. | website/content/en.json:360 and ar.json:360; PRODUCT.md:85; README.md:268; README.ar.md:215; docs/59:300; store/play/data-safety.md:60 | A Tesseract traineddata model file is inside the APK. | False as written. P1-3. |
| 5 | Current release is 2.2.0, versionCode 29, published 2026-12-11. | website/content/en.json:61-62; store/listing/en/whats_new.txt:1-6; docs/71:126-131; app/build.gradle.kts:25-28 | Tag v2.2.0 points at 3de118e; versionCode 29; versionName 2.2.0. | Holds on site, store and release record; README says 1.1.0 is the current candidate. P1-1. |
| 6 | Signed APK is about 156 MiB. | store/listing/en/full_description.txt:4; website/content/en.json:61-63; README.md:88-89; docs/71:101 | 163,209,418 B = 155.65 MiB. | Holds on store/site; README says about 139 MiB. P1-1. |
| 7 | JVM suite is 1,301 tests, 0 failures. | docs/71:99; CONTRIBUTING.md:52 (working-tree fix) | Release gate reports 1,301 at 0 failures. | Holds; README badge and build table still say 744. P1-1. |
| 8 | UI baseline covers five screens at distance 0. | docs/71:81,109; README.md:182 | Five captures: home, library-models, library-media, lab-tasks, settings. | Holds; README says four. P1-1. |
| 9 | Lab is a fourth tab with exactly two implemented tasks and no placeholder tile. | docs/71:22-29,35-38; website/content/en.json:149-150; store/listing/en/full_description.txt:15 | feature/lab registers LAB, LAB_OCR and LAB_AUDIO; the task list only exposes implemented ids; release smoke saw two ready cards (docs/71:113-118). | Holds. |
| 10 | Image-to-text works from first launch, offline, on an Arabic printed page, with an editable result and copy/share; no layout analysis. | docs/71:25,43,50-56; store/listing/en/full_description.txt:15; website/content/en.json:150 | Bundled ara.traineddata; Tesseract; copy says printed page; docs/71:56 excludes tables, columns and handwriting. | Holds for Arabic; docs/71 also says Arabic **or English**, which the package cannot support. P2-4. |
| 11 | Audio-to-text: one file, wav/m4a/mp3/ogg, up to 10 minutes and 100 MB, editable, whole file, never uploaded. | docs/71:26,64-71; store/listing/en/full_description.txt:15; website/content/en.json:150 | Strings and runner enforce 10 minutes/100 MB; the windowed path fixes the 29.5-second truncation. | Holds after a speech model is downloaded; the website bullet omits that prerequisite. P2-2. |
| 12 | Arabic transcription is release quality. | Not claimed in store listing or site | docs/71:73,89 says the test model is a quality stand-in and Arabic quality is not claimed. | No quality promise is made. Holds as a limit. |
| 13 | Read-aloud uses the device's own voice; experimental; no shipped voice data; no network voice; no quality claim. | docs/61:145-158; PRODUCT.md:23; feature/voice/src/main/res/values/strings.xml:131 | The 1.7 fallback remains, pending founder ratification. PRODUCT.md:23 still says read-aloud is "planned for 1.7". | Holds for shipped behaviour; PRODUCT is stale. P1-1. |
| 14 | Public eval is 42 deterministic retrieval/text cases with method and limits. | website/content/eval.json; website/content/en.json:278,283; docs/58:238 | 42 cases, minCases 40, configuration hash and explicit "what this does not measure". | Holds. |
| 15 | Model quality on a real phone is not claimed. | docs/71:84-90; website FAQ 364 | No phone ran; OCR quality is fixtures only; E4 memory target not demonstrated. | Holds; the limit is disclosed. |
| 16 | Documentation set is 63 documents. | website/content/en.json:379; docs/README.md:3-5 | 63 docs are indexed. | Holds on the site; README.md:200 says 24. P1-1. |
| 17 | Five hand-written theme packs, RTL Arabic-first shell, Arabic and English. | README.md:42-43,54; website/content/en.json:129 | 2.2.0 baseline shows the shell; prior records cover the theme gate. Not re-run here. | Holds on prior evidence; not re-executed. |
| 18 | Android 9+ (API 28); arm64 for phones; x86_64 for emulators only. | store/listing/en/full_description.txt:4,21; README.md:90-92; app/build.gradle.kts:25,33 | minSdk 28; only arm64-v8a and x86_64 are packaged. | Holds. |
| 19 | Play and F-Droid are not published; signed APK via GitHub only. | store/listing/en/full_description.txt:4; README.md:97-100; website/content/en.json:338-339 | Play closed testing not started; F-Droid not submitted; no listing. | Holds. |
| 20 | The Play data-safety answers describe the shipping build. | store/play/data-safety.md:8,60; docs/71:105 | The sheet header says 2.1.0 and line 60 says the app ships no model. | False for 2.2.0. P1-5. |
| 21 | No account, cloud, ads, analytics, telemetry or crash-reporting service. | store/listing/en/full_description.txt:27; website/content/en.json:61-70; PRIVACY.md:9-13 | No such endpoint or SDK appears in the files inspected; all four requests are user-initiated. | Holds on available evidence; static check only. |
| 22 | Every screenshot on the site is the shipping build, not a mockup. | website/content/en.json:89 and ar.json:89 | Provenance says 01-05 and 07 are from 1.3.0, 06 and 08 from 1.4.0; no Lab frame. | False. P1-2. |
| 23 | "Not shipped" in the 2.2.0 changelog is truthful. | CHANGELOG.md:36-42; docs/71:84-90,136-142 | Translation is 2.3/E3; image generation is out; OCR quality is fixture-only; E4 is not demonstrated; no phone. | Holds. |
| 24 | Other model hubs and model formats are explicitly unsupported. | CHANGELOG.md:71-73; docs/29:11-14; docs/69:33-35 | Ollama/ModelScope and non-.zip GitHub archives are unsupported; text is GGUF-only; vision is mmproj; embeddings are .litertlm; speech is Whisper ONNX. | Holds. |
| 25 | Policy version 4 applies to 2.2.0. | website/content/policies.json:8,70; PRIVACY.md:3,141-143 | Hosted policy is v4/2.2.0; the root repository copy is v2/1.1.0. | False in the root copy. P0-2. |
| 26 | Image generation is out; it is not planned for 2.3. | docs/64:29,114-125; docs/68:537; docs/69:32; CHANGELOG.md:36-42 | No engine, model, catalogue row or UI ships; revisit only for a licence-clean model at about 1.5 GB working set and a supported mobile runtime. | Holds. |
| 27 | The launch checklist is the ordered pre-release gate and its status is current. | docs/27:1-10,144-181; README.ar.md:207 | The document records rc2 and 1.1.0 gates; the current 2.2.0 gate log is docs/71:92-120 and its open items are docs/71:136-142. | Stale as a current gate, accurate as history. P2-3. |

### 2.1 The changelog's "not shipped" section is the best copy in the release

CHANGELOG.md:36-42, docs/71:84-90 and docs/71:136-142 agree with each other and with the code: translation has no tile in 2.2; image generation has no engine; OCR quality is measured on fixtures, not real documents; the E4 RSS target was missed at 488/572/745 MB; no phone ran the build. Nothing in the release contradicts these limits. The audit found **no case of a quietly invented quality claim**. The failures are much more mundane: numbers and app-store evidence that were not regenerated.

---

## 3. Findings

Each finding answers the same questions: what the user sees, what the user is likely to think at worst, what is already good, what is bad, and the smallest honest fix. Dispositions: fix-now, needs-design, defer, no-action.

### P0-1 — The shipped About screen says three network requests; the app has four

**Disposition:** fix-now  
**Surface:** shipped APK, About/Settings privacy statement.

**What the user sees.** In the shipped Arabic UI:

> لا يرسل سِرِّك محادثاتك أو ملفاتك إلى أي خادم. الطلبات الشبكية الثلاثة — تنزيل نموذج، بحث في Hugging Face، فحص ترويسة GGUF محدود — تبدأها أنت، ويُسجَّل كل منها في سجل الشبكة على جهازك.

In the shipped English UI:

> Sirrak never sends your chats or documents to a server. Only three requests go online, and you start each one: a model download, a Hugging Face search, and a capped GGUF header probe. All three are recorded in the on-device network log.

The endpoint registry in the same APK lists four: model_download, direct_link, hf_search and hf_probe (app/src/main/assets/config/app.json:47-80, all userInitiated). store/claims/endpoints.md:5 and store/claims/endpoints.json also say four. docs/71:18 and docs/71:105 say the endpoint count stays four and the claim set passed.

The source at tag v2.2.0 is three (app/src/main/res/values/strings.xml:12; values-en/strings.xml:15). At audit time the working tree contained an uncommitted four-request edit, so a fix existed but was not in the shipped tag. If that edit has since been committed, it is still not part of v2.2.0.

**What the user thinks at worst.** "The app knows about a fourth request and hides it from the screen that is supposed to disclose it. Which of the two is lying?" A privacy statement that undercounts its own registry is the single most damaging sentence in the product, because the whole brand is the count.

**What is good.** The app really does gate all four behind user actions, records them in the network log, and the hosted policy and store listing already say four. No silent endpoint was found.

**What is bad.** The most visible privacy sentence in the app disagrees with the registry compiled into the same APK, and the mismatch survived a release gate that reports "claim-set PASS".

**Smallest honest fix.** Commit the existing four-request strings, ship them in 2.2.1, and add a test that the About statement's count is derived from or compared with the endpoint registry. The existing AppConfigTest pins the endpoint count, but nothing pins the sentence next to it. Re-run claims.ps1 and check-copy after the change.

### P0-2 — Root PRIVACY.md is policy v2 for 1.1.0 while the hosted policy is v4 for 2.2.0

**Disposition:** fix-now  
**Surface:** public repository copy linked from README; the app itself opens the hosted page.

**What the user sees.** PRIVACY.md:3:

> Last updated: 2026-11-25 · Policy version 2 · Applies to 1.1.0 (versionCode 14).

The same file says the policy is published at the hosted privacy URL and that the app opens that page (PRIVACY.md:5-7). The hosted page is now version 4 and applies to 2.2.0 (website/content/policies.json:8,70). The body of the root file has already been partly updated: it says four requests (PRIVACY.md:11-13) and describes the bundled OCR asset (PRIVACY.md:118-119). But its header, its "Changes to this policy" section and several version references still say version 2 and 1.1.0 (PRIVACY.md:32, 76, 103, 141-143).

docs/71:142 records the gap in one line: the repository copy still states policy version 2 while the hosted policy is version 4; the site is authoritative. CHANGELOG.md:56 had claimed the 2.1.0 policy copy was updated.

**What the user thinks at worst.** "The privacy policy that governs 2.2.0 has not actually been updated; the body was patched but the legal version was not. Or the repo is abandoned and the hosted page is the only maintained thing." A reviewer comparing the two pages sees a direct contradiction about which policy applies to the build, the Lab OCR asset and the fourth request.

**What is good.** The hosted policy is correct and the app opens the hosted URL. The root body has the new facts and even the honest OCR qualification.

**What is bad.** A public, linked copy claims to be an older policy for an older version, while describing newer behaviour. Version, effective date and "changes" section are exactly the parts a privacy reader trusts.

**Smallest honest fix.** Do not hand-edit the root file. Generate PRIVACY.md from website/content/policies.json during the site build, or replace the root copy with a short, clearly dated pointer to the hosted v4 policy and delete the duplicated body. Add a drift check that the policy version in the repo, the app config and policies.json agree. If the root copy is intentionally historical, rename it and label it "historical policy for 1.1.0; current policy at the hosted URL".

### P1-1 — README, README.ar, PRODUCT and store/README still describe 1.1.0/1.4.0

**Disposition:** fix-now  
**Surface:** repository landing page in both languages; product statement; store release notes.

**What the user sees.** The first screen of the repository says, in effect: the signed APK is 1.0.0-rc2 from releases/latest; the current release is candidate 1.1.0; the APK is about 139 MiB. The badges say 744 JVM tests. The build table still describes 744 tests and a four-screen baseline. The docs line says 24 documents. The module line says 15 modules. The quality table is titled 1.1.0. The licence section says model weights are not bundled. PRODUCT.md says 548 green tests, "no model is bundled", and read-aloud "planned for 1.7". store/README.md still heads its artifact table "Artifacts (1.4.0 release, 30 Nov 2026)" and labels 1.4.0 current.

Exact anchors: README.md:17, 34-36, 45-52, 67, 88-89, 174, 182, 200, 225-234, 240-242, 268; README.ar.md:17, 35-38, 45-52, 87-89, 152, 215; PRODUCT.md:23, 84-85, 91; store/README.md:47, 70.

The tagged release is 2.2.0/29 with 1,301 tests, five baseline screens, 63 indexed docs, 16 modules, a 155.65 MiB APK and a Lab tab (docs/71:99-109, 81; docs/README.md:3-5; settings.gradle.kts:28-44). CONTRIBUTING.md in the working tree has already been fixed to 1,301; the tag does not.

**What the user thinks at worst.** "2.2.0 was never really released, or this repository was abandoned in November 2026. The install instructions are for a build I cannot find, and the test count is inflated or stale." On a project whose central claim is evidence, the front page reads as evidence of neglect.

**What is good.** README.md:95 and README.ar.md:94 already carry the correct nuanced sentence about the 1.4 MB Lab asset. The store listing, site and release record are current. The numbers themselves exist in docs/71; this is a propagation failure, not missing evidence.

**What is bad.** The primary landing page contradicts the release it is supposed to describe, in both languages. PRODUCT.md carries the same stale counts and the read-aloud "planned" line. The store artifact table is a release record that says 1.4.0 is current.

**Smallest honest fix.** One truth pass over README.md, README.ar.md, PRODUCT.md and store/README.md using docs/71 and store/store-spec.json as the only sources: 2.2.0/29, 163,209,418 B (155.65 MiB), 1,301 tests, five-screen baseline, 63 docs, 16 modules, Lab row, fourth request, qualified model sentence, read-aloud shipped as experimental. Commit the working-tree truth-pass edits at the same time. Add a short "current release" block generated from store-spec or release-check JSON so the next release cannot leave it behind by hand.

### P1-2 — The screenshots are from 1.3.0/1.4.0 and the site calls them the shipping build

**Disposition:** fix-now  
**Surface:** website and README screenshots; store screenshot set.

**What the user sees.** website/content/en.json:89 and ar.json:89 say:

> Every screenshot below is the shipping build on a real emulator, not a mockup.

The provenance file, store/screenshots/README.md, says 01-05 and 07 are from the signed 1.3.0 build and 06 and 08 are from the signed 1.4.0 build. The files are dated 2026-11-29/30. There is no Lab frame. The About frame in the set visibly carries 1.4.0. The website copies are 720x1280 regenerations of those same frames.

task T-007 tracks exactly this: the store screenshots still show the 2.1.0-era three-tab UI, no Lab tab, and must be refreshed alongside the 2.2.0 Play listing (context/docs/04-tasks.md:52).

**What the user thinks at worst.** "The 2.2.0 Lab is a mockup; the screenshots are from an old build, so the site's claim that they are the shipping build is false. What else is staged?" This is the most visible evidence on the marketing surface and it is demonstrably not from the release it advertises.

**What is good.** The project already has a five-screen 2.2.0 UI baseline captured from the release (scripts/ui-baseline; docs/71:81,109). The provenance is honestly documented, which makes the gap fixable without guesswork.

**What is bad.** The public site claims current-build screenshots, the images show an old build, and no screenshot shows the headline feature. The longer this sits, the more the site's "not a mockup" sentence reads as the opposite.

**Smallest honest fix.** Recapture the store set from the signed 2.2.0 APK on the 1080x2400 emulator, including the four-tab shell and both Lab tasks, regenerate the 720x1280 site copies, update store/screenshots/README.md provenance, and refresh the screenshot frames in both READMEs. Until that exists, remove the "shipping build" sentence and label the current set "1.4.0 interface; 2.2.0 Lab frames pending" rather than letting the claim stand.

### P1-3 — "Nothing is bundled" survives on six high-authority surfaces

**Disposition:** fix-now  
**Surface:** website FAQ, README licence section, README.ar licence section, PRODUCT, docs/59, Play data-safety sheet.

**What the user sees.** website/content/en.json:360:

> Every model's licence is shown before download; nothing is bundled.

The Arabic FAQ is the same: ولا شيء مضمَّن (ar.json:360). README.md:268 says "Model weights are not bundled". README.ar.md:215 says أوزان النماذج غير مضمَّنة. PRODUCT.md:85 says "No model is bundled — text, embedding, vision (mmproj) and Whisper speech weights are all user-acquired". docs/59:300 says "The app ships no model weights". store/play/data-safety.md:60 says "the app ships no model and no network AI service".

The app does ship a model: app/src/main/assets/tessdata/ara.traineddata, 1,432,056 B, described by docs/71:18 and docs/71:50 as the new Arabic Tesseract model. The accurate qualified sentence already exists in README.md:95, README.ar.md:94, website/content/en.json:94, store/listing/en/full_description.txt:23 and PRIVACY.md:118-119: no chat or speech model is bundled; the Lab includes a 1.4 MB OCR asset. docs/71:82 even says the store and site copy were corrected to that sentence, but the older absolute sentence remains in the FAQ and elsewhere.

**What the user thinks at worst.** "The app is hiding a model, or the privacy copy is simply false. If it says nothing is bundled and there is a model file in the APK, what else is not disclosed?" The asset is small and harmless; the absolute wording is the problem, not the bundle.

**What is good.** The qualified sentence is already written, translated and shipped in the most important places. The bundled asset is tiny, Arabic-only OCR data with no licence gate and no download.

**What is bad.** Six public surfaces still make an absolute claim that a file listing disproves. Two of them (website FAQ, Play data-safety) are exactly where a sceptical reader goes to check the claim. The release record says the correction happened, which makes the leftovers look unnoticed rather than deliberate.

**Smallest honest fix.** Replace the absolute sentence everywhere with the existing qualified wording: no chat, speech or vision model is bundled; the Lab includes a 1.4 MB Arabic OCR data file so page reading works offline from first launch. Add "nothing is bundled", "no model is bundled" and "ships no model weights" to the claim-ban list so check-copy fails on them. The site, store listing and privacy policy already show the target wording.

### P1-4 — README, README.ar and PRODUCT say three network requests

**Disposition:** fix-now  
**Surface:** public repository prose and product statement.

**What the user sees.** The README's privacy paragraph says the only network traffic is three requests: a model download, a Hugging Face index search and a capped GGUF header probe. README.ar.md:35-38 says the same in Arabic. PRODUCT.md:23 says "Its only network traffic is three requests the user starts". The registry, store listing, website and policy say four, including the direct-link download of a speech or embedding file (app/src/main/assets/config/app.json:56-63; store/listing/en/full_description.txt:1,28; website/content/en.json:61-64; PRIVACY.md:11-13).

**What the user thinks at worst.** "The direct-link fetch is not declared in the repo, so the privacy claim is incomplete. The fourth request is the one that can contact an arbitrary host the user pastes; omitting it is the worst one to omit." The direct link is user-initiated and policy-covered, but a reader cannot know that from the README.

**What is good.** All four endpoints are user-started and logged. The store and site already enumerate the fourth correctly. The fix is a sentence, not a code change.

**What is bad.** The repo landing page undercounts the exact thing the privacy claim is about. This is the same root cause as P0-1 but on different surfaces, and fixing only the app string would leave the README wrong.

**Smallest honest fix.** Add the direct-link request to README.md, README.ar.md and PRODUCT.md, using the same wording as the store listing. Prefer a generated one-line endpoint summary over hand-counted prose, and extend claims.ps1 to scan the public Markdown files so the next endpoint change cannot leave the prose behind.

### P1-5 — The Play data-safety sheet is dated 2.1.0 and says the app ships no model

**Disposition:** fix-now, before any Play submission  
**Surface:** store/play/data-safety.md, the repository transcription of the Play Console answer sheet.

**What the user sees.** store/play/data-safety.md:8 says "2.1.0 has four user-initiated network features". Line 60 says "the app ships no model and no network AI service". The current release is 2.2.0 and ships the 1.4 MB OCR asset (docs/71:18,29). The four-endpoint part is correct and matches the registry; the version and model sentence are not.

**What the user thinks at worst (a Play reviewer or a careful user).** "The data-safety declaration describes a previous build. The app now contains a model file the form says it does not ship. The answers have not been re-derived for the version under review." This is a policy/trust problem, not a UX one, and it is exactly the document Play relies on.

**What is good.** The four network features are correctly declared and are all user-initiated. The OCR asset is not a network service and does not change the "no data collected/shared" core of the form. The repository has a pinned, dated transcription, which is better than an untracked console answer.

**What is bad.** The version header, the "ships no model" sentence and the claim-set pin are stale. Because the sheet is explicitly dated and hash-pinned, it looks authoritative while describing the wrong build.

**Smallest honest fix.** Re-derive the sheet for 2.2.0: header/date to 2.2.0, qualify the bundled OCR asset, keep the four-endpoint inventory, re-pin the console answers hash, and re-run the claim gate. Do this before the first Play closed test, not after. If Play submission is still months away, mark the file "draft for 2.1.0; must be re-derived before submission" so nobody copies it forward.

### P2-1 — The same Lab audio limit appears as ١٠/١٠٠ on the card and 10/100 on the task page

**Disposition:** fix-now  
**Surface:** Arabic Lab task card versus Arabic audio task page.

**What the user sees.** The Arabic task card (feature/lab/src/main/res/values/strings.xml:17):

> ملف واحد حتى ١٠ دقائق وبحجم ١٠٠ ميغابايت. تحويل الكلام يحتاج تنزيل نموذج من المكتبة أولًا.

The Arabic page (same file:46):

> ملف واحد، حتى %1$d دقائق وحجم %2$d ميغابايت. مثال على الصيغ: wav وm4a وmp3 وogg.

The page passes 10 and 100, so it renders Latin digits. The English card and page are consistent (values-en/strings.xml:17,46). The same limit therefore appears as ١٠/١٠٠ and 10/100 in one flow.

**What the user thinks at worst.** "Are these different limits? Did the app change the cap between the card and the page?" The answer is no, which is exactly the kind of doubt a polished Arabic-first app should not create.

**What is good.** Both strings state the same limit, the task card also states the model prerequisite, and the English side is consistent.

**What is bad.** The Arabic surface mixes Arabic-Indic and Latin digits for the same values, and the card is hardcoded while the page is formatted. It looks like two different authors and two different policies.

**Smallest honest fix.** Pick one convention for technical limits and apply it in both places. The smaller change is to make the Arabic card a formatted string with %1$d/%2$d and pass 10/100, matching the page. If the product wants Arabic-Indic digits in prose, format both surfaces with Arabic-Indic numerals instead; do not leave a split.

### P2-2 — The website says both Lab tasks run offline, but audio needs a model download first

**Disposition:** fix-now  
**Surface:** website Lab inventory, both languages; same omission in the store listing.

**What the user sees.** website/content/en.json:150:

> Two extraction tasks that run on the device with no network: read a printed page from a photo and edit the Arabic text, or turn one saved recording up to ten minutes long into editable text.

The Arabic bullet is equivalent (ar.json:150). The image task does work on first launch because its model is bundled (docs/71:43). The audio task does not: the card says تحويل الكلام يحتاج تنزيل نموذج من المكتبة أولًا (values/strings.xml:17) and docs/71:70 says the page offers the Library when a model is missing. The store listing has the same omission at line 15 (though the requirements section at line 23 correctly says no speech model is bundled).

**What the user thinks at worst.** "The site says audio transcription works offline with no network. I installed it and the audio task says I must download a model first. The offline claim is conditional and the site hid the condition." The app itself is honest; the marketing bullet is not.

**What is good.** The task card states the prerequisite clearly and links to the Library; the OCR task really is first-launch offline; the release record states the split (docs/71:43).

**What is bad.** The one-line Lab summary flattens two tasks with different first-run requirements into one "works offline" claim. The image task earns it; the audio task earns it only after a one-time download.

**Smallest honest fix.** Add "after downloading a speech model from the Library" to the audio half of the bullet in both languages, or split the bullet into "works from first launch" for OCR and "needs a one-time speech model" for audio. The exact wording already exists in the Lab card; reuse it.

### P2-3 — docs/27 reads as the current launch checklist but is a 1.1.0 record

**Disposition:** fix-now  
**Surface:** docs/27-sirrak-launch-checklist.md, linked from README.ar and the docs index as "what is done and what is blocked".

**What the user sees.** docs/27:144-160 records the 1.0.0-rc2 publication with 567 tests and a four-screen baseline; docs/27:162-181 records the 1.1.0 UX candidate, again with a four-screen baseline. The page is a series of historical gates, not a 2.2.0 checklist. The current release record is docs/71, whose §7 lists the unproven items and whose §8 is the gate log. A reader following the README's "launch checklist" link lands on a page whose newest state is 1.1.0.

**What the user thinks at worst.** "The current release is still 1.1.0, or the 2.2.0 gates were never recorded. The project's own checklist stops before the Lab." The page is honest history, but the link text and the absence of a banner make it read as current.

**What is good.** The historical records are detailed and internally consistent; docs/71 now exists and is the current record; docs/README.md indexes it.

**What is bad.** A page titled "launch checklist" with no "historical" header is the first place a curious reader goes, and it contradicts the release record without saying it is older.

**Smallest honest fix.** Add a short status banner at the top: "Historical gate records through 1.1.0. The current release record is docs/71-2.2.0-release-record.md; its §7 lists what is not proven." Change the README link label to "historical launch checklist (through 1.1.0)" and point the top-level "current" link at docs/71. Do not rewrite the historical entries.

### P2-4 — docs/71 says OCR reads Arabic or English, but only Arabic data is packaged

**Disposition:** fix-now (documentation), needs-design if English is intended  
**Surface:** 2.2.0 release record.

**What the user sees.** docs/71:25 says the image task can "read Arabic or English printed text on the device with Tesseract". docs/71:52 says the language is "-l ara when the recogniser is asked for Arabic, -l eng for English". The APK contains only app/src/main/assets/tessdata/ara.traineddata (glob of the asset directory). TesseractOcrEngine defaults to DEFAULT_LANGUAGE = "ara" (engine/ocr/src/main/java/app/sirrak/engine/ocr/TesseractOcrEngine.kt:158), the app binds the engine with defaults (app/src/main/java/app/sirrak/AppComposition.kt:422), and feature/lab has no language selector. The website and store listing say Arabic, so the user-facing copy is correct; the release record overstates.

**What the user thinks at worst.** "English OCR is supported, so I can photograph an English page." If a future or hidden path ever passes "eng" with the same asset path, TessdataInstaller would copy the Arabic traineddata to eng.traineddata (engine/ocr/src/main/java/app/sirrak/engine/ocr/TessdataInstaller.kt:20-27), and Tesseract would either fail or misread. In the shipped app there is no such path, so the user cannot hit it today; the issue is the claim and the trap.

**What is good.** The product-facing copy consistently says Arabic, and the bundled asset is explicitly Arabic. The limit is honest on the site and in the store.

**What is bad.** The public release record is the document the next engineer trusts for capability. It claims a language path that has no data, no UI and no test.

**Smallest honest fix.** Change docs/71:25 and docs/71:52 to Arabic-only and delete the -l eng sentence, unless English is a real 2.2.0 capability. If English is intended, bundle eng.traineddata, add a language selector and a test, and size the APK delta; that is a feature, not a copy fix. Until then, do not let the release record claim it.

### P2-5 — The store short description omits the Lab, but the limit is tight

**Disposition:** defer (revisit with the Play listing)  
**Surface:** store/listing/en/short_description.txt and ar/short_description.txt.

**What the user sees.** English: "Private Arabic AI on device. Chat, dictate, documents. Signed APK on GitHub." Arabic: "مساعد عربي خاص: محادثة وإملاء ومستندات دون اتصال. APK موقَّع من GitHub." The 2.2.0 headline — the Lab, OCR and audio transcription — is absent. The full description covers it (store/listing/en/full_description.txt:15).

**What the user thinks at worst.** "This is the same chat/dictation app as before; there is nothing new in 2.2.0." The short description is the only line many users read.

**What is good.** The line is accurate and within the store's 80-character limit; the full description and what's-new carry the Lab correctly. The store listing is not live yet, so the cost of waiting is low.

**What is bad.** The new tab is invisible in the shortest, highest-leverage copy. Nothing is false; the listing simply under-sells the release.

**Smallest honest fix.** If the character budget allows, replace "Chat, dictate, documents" with "Chat, OCR, audio, docs" in both languages and keep the signed-APK clause. If it does not fit, leave it and make the Lab the first line of the full description and what's-new, which it already is. Do this with the Play listing refresh, not as a release blocker.

---

## 4. Mission B: pending-feature ledger

Decision state is quoted from the owning record. "Offline" asks whether the feature can work with no network beyond the user's own downloads. Sizes are the documented estimate; "not sized" means the cited record does not estimate it, and I did not invent one.

| Item | Decision state and citation | One-line user value | Blocking gate | Offline-only | Licence risk | Rough size | Type |
|---|---|---|---|---|---|---|---|
| **Translation task** | 2.3 candidate after E3; no tile in 2.2 (docs/68:536; docs/69:31; docs/71:138) | Translate a passage between Arabic and English without uploading it | E3: 60 sentences (20 MSA, 20 Iraqi, 20 English), chat baseline plus Qwen3-0.6B Q8, Qwen2.5-0.5B q4 and OPUS-MT; chrF/COMET plus blind 1-5 rating on 20; ship only within about 3 COMET of the chat baseline and at least 80% usable (docs/68:385-390). NLLB/Seamless refused; OPUS-MT or small Apache GGUF only if E3 passes (docs/68:536) | Yes, if the chosen model is small and local; the chat baseline is already local | Moderate: Apache/permissive model and tokenizer only; NLLB/Seamless are out for licence/size reasons | 3-4 days for E3; implementation unsized | Feature, gated |
| **Image generation** | Refused; spike closed negative (docs/64:29,114-125; docs/68:537; docs/69:32) | Generate images from a prompt on the phone | A licence-clean model at about 1.5 GB working set and a supported mobile runtime; none exists today | Yes, if such a model exists; no network service | High: every candidate at the 6 GB target was OpenRAIL or non-commercial | Not sized; revisit only if the gate changes | Feature, refused |
| **Other model hubs (Ollama, ModelScope, non-.zip GitHub archives)** | Explicitly unsupported (CHANGELOG.md:71-73) | One place to fetch models from more sources | A host adapter, size and licence validation, and a clear failure story; the cited record does not name a user request | Only the download needs a network; the model runs offline afterward | Host-specific and often unknown; the app cannot vouch for the file | Not sized in the cited record | Feature, not scheduled |
| **Model-type expansion (safetensors, PyTorch bins, ONNX LLMs, TensorFlow checkpoints)** | Current formats are fixed: text GGUF, vision mmproj GGUF, embeddings .litertlm, speech Whisper ONNX; other formats are not loadable (docs/29:11-14). Founder wants many model types, one at a time (docs/68:520-524) | Use a model without converting it outside the app | A runtime and converter per format; a real user need; the format must fit the licence policy | Yes once converted or loaded; conversion may be external | Runtime-dependent; LiteRT, ONNX and llama.cpp are permissive, model licences vary | Large and unsized; a platform project, not a 2.3 slot | Feature, no slot |
| **Read-aloud / TTS decision** | Shipped 1.7 fallback: device system voice, experimental, no shipped voice data, no network voice, no quality claim; **pending founder ratification** (docs/61:145-158) | Hear an answer aloud without sending it anywhere | Founder keep/remove decision; TTS-A2 phone/listening gate cannot run under emulator-only evidence (docs/59:528-529) | Yes, if the user's installed Arabic TTS voice works offline; the app never selects a network voice | None for redistribution: no voice bytes ship; the route uses the user's installed engine | 0 now; removal is one commit if declined | Decision plus verification gap |
| **Diacritizer and a shipped Arabic voice** | Not built; the clean voice route needs own G2P plus a diacritizer; GPL phonemizer refused (docs/59:247-265,528) | Correct Arabic pronunciation with a voice the app can ship | Licence-clean voice plus corpus; G2P inventory match; TTS-A1 desk and TTS-A2 phone; diacritizer quality | Yes, after a one-time voice model download; no network synthesis | High: voice corpus must be CC0/CC-BY and commercially usable; no NC/ND/SA/OpenRAIL/research-only | Diacritizer 5-8 days (docs/59:291); voice work gated separately | Feature, blocked |
| **Eval split: model-quality protocol** | The 42-case retrieval/text eval shipped and is explicitly model-free (docs/58:79,238; website/content/eval.json). C4/E6b model-output protocol is separate and not run | An honest answer to "is the model good", not just "does retrieval work" | C4: 40 frozen prompts, 2 raters on 20%, kappa at least 0.6 (docs/58:249); a phone for device claims; founder writing time | Yes: human rating, no network | None | 4.5 days (docs/58:249) | Verification gap |
| **Play rollout** | Not started; Play bundle exists and is signed; listing waits for closed testing (website/content/en.json:338-339; docs/64:136) | Reach Play users with the same signed app | Founder feature-completeness confirmation; closed testing with 12 testers for 14 days as the last verified rule (docs/05-architecture.md:368; docs/06-roadmap.md:535; verify current Play rules); Data-safety re-derivation (P1-5) | The app stays offline; Play distribution itself is an account/network process | Play policy applies; no new model licence issue | Calendar-bound, not developer-days alone | Release gate, not a feature |
| **F-Droid** | Not submitted; recipe ready but the pinned sherpa-onnx runtime needs a source build (README.md:97-100; docs/48-stale-model-card-council-and-decision-sheet.md:219) | F-Droid users can install a reproducible free build | Source build of the pinned AAR, recipe review, maintainer time | The app stays offline; distribution is not | AAR is permissive; the source build must be reproducible | Not sized in the cited record | Distribution gate |
| **Physical-phone measurement** | Missing; every device claim is emulator-only (T-003, context/docs/04-tasks.md:48; docs/71:86) | Turn "works on an emulator" into "works on a phone", including speed, thermal, battery and camera | A real A54-class phone and an owner-approved measurement run | Not applicable; measurement is local | Not applicable | A campaign, not a code estimate | Verification gap |
| **Licence-class gate** | Described but not implemented (T-002, context/docs/04-tasks.md:47; docs/59:430) | A restrictive model cannot slip into the catalogue or a release | Owner choice of where the class field and ban list live; implementation and tests | Not applicable; it is a release-time mechanism | High if absent: GPL, NC, ND, SA, OpenRAIL or research-only could pass | About 1.5 founder-days (docs/59:430) | Verification gap, safety gate |
| **Claim-verification coverage** | Current checks cover store/claims, the data-safety phrase, website policies and the pinned console answers (scripts/claims.ps1:70-121; app/src/test/java/app/sirrak/ClaimDivergenceTest.kt:61-88); README, README.ar, PRODUCT, root PRIVACY and website FAQ are outside the net | Promises cannot drift silently between releases | Extend the scanner to the public Markdown and FAQ surfaces; regenerate the endpoint sentence; add policy-version drift | Not applicable | Not applicable | Small, not sized | Verification gap |
| **Hands-free voice** | Deferred (docs/58:194) | Talk naturally without tapping the mic | Iraqi ASR at 25% WER or better, barge-in, battery budget, phone test | Yes in principle, but always-on mic and local ASR; no network | TTS/ASR chain inherits the voice licence problem | 12-16 days (docs/58:194) | Feature, deferred |
| **Local API / MCP** | Local OpenAI-compatible server is COND at 1.9; MCP client DEFERRED (docs/58:193,196) | Let other local apps use the model or tools | A named user request; loopback-only design, per-install key, caps, threat model and security review | Yes by design: loopback/local transport only | Low for the server; MCP tools need allowlisting and no remote transport | 8-10 days local API; 9-12 days MCP (docs/58:193,196) | Feature, conditional/deferred |
| **16 locales** | Refused now; 3 days per locale forever plus a maintainer per locale (docs/58:197) | More people use the app in their own language | Named maintainers, locale QA, font coverage and RTL matrix | Yes after translation; no network | Translation memory and fonts need licence review | 3 days per locale plus ongoing ownership | Feature, refused now |

### 4.1 The pattern in the ledger

The open list is not a backlog of half-built features. It is mostly **gates with named evidence**: E3 for translation, C4 for model quality, TTS-A2 for voice, a phone for every device claim, a licence class for safe catalogues, a Play closed test for distribution. The one feature with a real 2.3 slot is translation, and its gate is designed to kill it cheaply.

The most expensive omission is not any of these features. It is the **claim-verification net**: the release gate reports "claim-set PASS" while the shipped About string says three and the README says three. The gate was scoped to generated claims and the store sheet, not to the prose and Markdown that users actually read.

---

## 5. Mission C: what should 2.3 be?

### 5.1 Recommendation

**Rank 1: translation, but only after E3, and only if E3 passes.** Translation is the one feature with a founder-approved 2.3 slot, a pre-registered quality gate and a cheap kill condition. It has real user value for the same Arabic-first audience, it can run fully offline with a small local model, and the licence route is already bounded to Apache/permissive options. The gate is unusually concrete: 60 sentences across MSA, Iraqi and English; four systems including the existing chat baseline; chrF/COMET plus a blind 1-5 human rating on 20; ship only within about 3 COMET of the chat baseline and at least 80% usable (docs/68:385-390). That is three to four days to learn whether a dedicated translator is worth building. If it fails, the existing translator persona remains the answer and the slot goes back to evidence, not to a consolation feature. The mistake would be to build a translation tile first and run E3 afterward; the gate exists to prevent exactly that.

**Rank 2, only if it does not displace the E3 work: the chat-to-Lab OCR shortcut.** The plan already names it as a later release: the chat photo sheet would push "scan text" into the Lab with the image URI (docs/69:65). It reuses the shipped OCR engine and bundled model, needs no new licence, no new model and no new network path, and it fixes a real discovery problem: a user who attaches a photo in chat has no obvious route to the Lab. It is small enough to be a rounding error next to E3, but it should not be used as an excuse to skip the gate. PDF OCR, batch/folder OCR, live scanning and OCR-result translation are explicitly out (docs/69:33,37); do not smuggle them in through this shortcut.

Do **not** put image generation, a marketplace, extra hubs or model-format expansion into 2.3. Each is either refused, a platform project, or blocked on a business decision larger than the release.

### 5.2 Council question

> For 2.3, should the council approve **E3 first and translation second** — three to four founder-days, 60 sentences, kill unless within about 3 COMET of the chat baseline and at least 80% of the blind-rated sentences are usable — and, if E3 passes, commit a dedicated translation task rather than extending the existing translator persona; or should the team take the chat-to-Lab OCR shortcut first and defer translation until a later cycle even if E3 passes?

The first option spends seven to ten days before a visible feature exists, but it is the only route that respects the existing licence and quality constraints and it produces a reusable eval asset. The second option ships a small, honest improvement inside the already-shipped Lab, but it leaves the founder's stated expansion path idle for another cycle. The council should decide which cost it is more willing to pay, not whether translation is desirable in the abstract.

---

## 6. What 2.2.0 does not prove (and does not claim)

These are **not** findings; they are the disclosed gaps that the next cycle inherits. They matter because the copy is only honest if these stay visible.

| Gap | Evidence | Why it is not a claim finding |
|---|---|---|
| E4 memory target not demonstrated | Peak 488 MB (engine test), 572 MB (UI test), 745 MB (audio) against a 250 MB target; docs/71:87 | The record calls these upper bounds and does not claim a pass; no public copy promises 250 MB. |
| OCR quality on real documents | Printed fixture 1.26% CER, photo fixture 1.13%; docs/71:55,88 | The copy says printed page, not general OCR; real books, receipts and low light are explicitly unmeasured. |
| Arabic transcription quality | Tiny test model is a stand-in; docs/71:73,89 | No quality claim is made; the transcript coverage is the measured property. |
| RTL at 200% font scale on Lab pages | Not separately captured; docs/71:90 | The shared shell is tested; no Lab-specific accessibility claim is made. |
| Physical phone | No phone ran the build; docs/71:86 | Every device number is emulator-only and labelled as such in the release record. |
| Model output quality (C4/E6b) | Retrieval eval is model-free; docs/58:79 | The site says what the eval measures and does not measure; no model-quality aggregate is published. |

The only tension in this table is with **stale public prose** that still speaks as if the lab is a future feature or as if the app has no bundled model. The release record itself is consistent.

---

## 7. Task-ledger update after this audit

This is context for the lead, not a finding. The shared task rows in context/docs/04-tasks.md lag the working tree:

- **T-001** is still pending. The working tree has the app-string fix, but it is uncommitted and the tag is wrong. This audit also adds README.md, README.ar.md and PRODUCT.md to the same task; the current T-001 scope names only the app strings and README.
- **T-002** (licence-class gate) is still pending and is the highest-leverage safety gap in the ledger. The 1.5-day estimate in docs/59:430 is credible; it should be scheduled before the next feature that adds a model.
- **T-003** (phone) is still pending and blocks every device quality claim.
- **T-004** (context pack CI) is still pending.
- **T-005** (stale docs) is partly fixed in the working tree: CONTRIBUTING.md is now 1,301 and docs/README.md now reaches 2.2.0, but store/README.md still has the 1.4.0 row, and README itself is not in T-005's scope. Fold the README/PRODUCT truth pass into T-005 rather than opening a separate task.
- **T-006** is done and matches the release record.
- **T-007** is still pending and is the visible P1-2. No screenshot file has changed since 2026-11-29/30.

---

## 8. What this audit did not check

- The deployed site, GitHub release assets, certificate chain and live Play Console form. The repo's release record and file contents are the evidence here.
- The compiled APK's resources. Strings were read at tag v2.2.0 in source; a decompiled build could differ but no evidence suggests it does.
- The actual pixels of the screenshots. The dates, filenames and provenance are enough to establish they predate 2.2.0 and contain no Lab frame, but I did not re-open each image.
- All 63 documents. I read the ones that own a claim above; docs/33, docs/57, docs/66 and docs/67 were not read in full.
- Any legal review of the privacy policy or model licences. This is a copy/claims audit, not legal advice.
- A full dependency and SDK audit for telemetry. The endpoint registry and public copy are the only evidence used for the no-telemetry claim.

---

## Appendix A: exact Arabic surfaces quoted

**Shipped About privacy statement (tag v2.2.0, values/strings.xml:12; working tree uncommitted four-request version not shown):**

> لا يرسل سِرِّك محادثاتك أو ملفاتك إلى أي خادم. الطلبات الشبكية الثلاثة — تنزيل نموذج، بحث في Hugging Face، فحص ترويسة GGUF محدود — تبدأها أنت، ويُسجَّل كل منها في سجل الشبكة على جهازك.

**Lab task-card audio limit and prerequisite (values/strings.xml:17):**

> ملف واحد حتى ١٠ دقائق وبحجم ١٠٠ ميغابايت. تحويل الكلام يحتاج تنزيل نموذج من المكتبة أولًا.

**Lab audio page limit (values/strings.xml:46, rendered with 10 and 100):**

> ملف واحد، حتى %1$d دقائق وحجم %2$d ميغابايت. مثال على الصيغ: wav وm4a وmp3 وogg.

**Lab missing-model state (recorded in docs/71:117-118):**

> تحويل الكلام يحتاج نموذجًا صوتيًا. نزّله من المكتبة أولًا.

**Website Arabic Lab bullet (ar.json:150):**

> مهمتان لاستخراج النص تعملان على الجهاز بلا شبكة: اقرأ صفحة مطبوعة من صورة وعدّل نصها العربي، أو حوّل تسجيلًا محفوظًا حتى عشر دقائق إلى نص قابل للتعديل. النتيجتان تُنسخان وتُشاركان، والملف الصوتي لا يُحفظ.

**Website Arabic FAQ, the absolute bundle claim (ar.json:360):**

> ... رخصة كل نموذج تُعرض قبل التنزيل، ولا شيء مضمَّن.

**README.ar install and licence lines (README.ar.md:88, 215):**

> ... نحو 139 MiB، شامل arm64-v8a وx86_64 ...

> أوزان النماذج غير مضمَّنة: كل نموذج ينزّله المستخدم أو يستورده تحت رخصته الخاصة.

**Read-aloud Arabic label (feature/voice/src/main/res/values/strings.xml:131):**

> قراءة الإجابة بصوت عالٍ

---

*End of audit. One deliverable only; no other file changed.*