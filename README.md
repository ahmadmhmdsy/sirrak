 <p align="center">
  <img src="store/graphics/icon-512.png" width="112" alt="Sirrak app icon: lapis girih mark on an ivory ground">
</p>

<h1 align="center">سِرِّك · Sirrak</h1>

<p align="center">
  <strong>Private, Arabic-first AI assistant for Android. The model runs on your phone.</strong><br />
  مساعد ذكاء اصطناعي عربي خاص يعمل على جهازك: محادثة وإملاء وإجابة من مستنداتك، دون اتصال.
</p>

<p align="center">
  <a href="https://github.com/ahmadmhmdsy/sirrak/actions/workflows/ci.yml"><img src="https://github.com/ahmadmhmdsy/sirrak/actions/workflows/ci.yml/badge.svg" alt="CI status"></a>
  <a href="https://github.com/ahmadmhmdsy/sirrak/actions/workflows/pages.yml"><img src="https://github.com/ahmadmhmdsy/sirrak/actions/workflows/pages.yml/badge.svg" alt="Site deploy status"></a>
  <img src="https://img.shields.io/badge/license-Apache--2.0-blue.svg" alt="License: Apache-2.0">
  <img src="https://img.shields.io/badge/Android-9%2B%20(API%2028)-3ddc84.svg" alt="Android 9 or newer">
  <img src="https://img.shields.io/badge/JVM%20tests-1%2C332%20green-brightgreen.svg" alt="1,332 green JVM tests">
  <img src="https://img.shields.io/badge/telemetry-none-success.svg" alt="No telemetry">
</p>

<p align="center">
  <b>English</b> ·
  <a href="README.ar.md">العربية</a> ·
  <a href="https://ahmadmhmdsy.github.io/sirrak/">Website</a> ·
  <a href="https://ahmadmhmdsy.github.io/sirrak/privacy/">Privacy</a> ·
  <a href="https://ahmadmhmdsy.github.io/sirrak/security/">Security</a> ·
  <a href="https://github.com/ahmadmhmdsy/sirrak/releases/latest">Download</a> ·
  <a href="docs/README.md">Docs</a>
</p>

---

Sirrak (سِرِّك, Arabic for *your secret*) is a private assistant for Arabic and English that runs a real language
model on your phone. Chat, dictation, document grounding, model management and the Lab's page reading all
work offline; audio-file transcription works after a one-time speech-model download. The only network requests
the app can make are the four you start: a model download, a Hugging Face catalogue search or repository browse
(the words you type go to the public model index), a bounded GGUF header probe, or a direct-link download of a
speech or embedding file you paste — each is listed in the in-app network log. Documents you import are parsed
and indexed on the phone, and only the retrieved text reaches the on-device model; no document is uploaded. No
account, no cloud, no ads, no telemetry, no analytics. Apache-2.0 source.

It is built Arabic-first, not translated as an afterthought: a right-to-left layout designed from the start,
Amiri and IBM Plex Sans Arabic typography, Arabic and English dictation, and five hand-written theme packs
instead of a stock Material palette.

**Status:** the [repository](https://github.com/ahmadmhmdsy/sirrak) and the bilingual site are public, the
privacy and security policies are published in both languages, and the signed **2.2.9** libre APK is served from
[GitHub Releases](https://github.com/ahmadmhmdsy/sirrak/releases/latest). The current release is 2.2.9
(versionCode 37, published 2026-12-11): the eighth trust release after the eight-seat 2.2.0 audit. The voice
card now acts on one busy rule: while model files import, a source installs, a model loads or the engine
retries, every write row is disabled and announced as disabled, so a tap that cannot work is no longer taken
and ignored; a failed engine load names its reason and retries in place from Settings › Voice
(«إعادة محاولة التحميل»), and the chat dictation strip opens voice settings when the load is what failed
instead of pointing at the app's notification settings; cancelling the model picker is silent; and a finished,
not-installed or failed download notification lands on Library › «التنزيلات» instead of the last destination.
2.2.7 made the Lab speak every OCR phase and stop a run from its own page; 2.2.6 made offline-only own every
transfer — cancelling a running speech-model or embedding install as well as a model download, parking a
queued download with a sentence instead of starting a transfer that can only fail, releasing the parked
queue when the mode is left, and reconciling a queue row with the staging file on disk; 2.2.5 made a Lab job
app-scoped; 2.2.4 made a failed restore put the previous data back; 2.2.3 moved the first-run model download
into the durable queue; 2.2.2 closed the legacy-transcript P0 and the two first-viewport gaps; 2.2.1 was the
first trust patch; the Lab itself, including the 29.5-second long-audio fix, is 2.2.0. The release APK is
163,288,538 B (155.72 MiB); the Play AAB is 73,392,281 B (69.99 MiB) but has no store listing. F-Droid and
Play are prepared but have no listing yet — see [Limits](#limits-honest). Full evidence:
[docs/80](docs/81-2.2.9-release-record.md), audit and ruling in [docs/72](docs/72-audit-2.2-council.md).

## Why Sirrak

- **On-device by default.** Chat runs through a statically linked [llama.cpp](https://github.com/ggml-org/llama.cpp)
  engine on the CPU; conversations live in app-private storage.
- **Offline when you want.** Import a GGUF model and the app never needs the network again. An **offline-only**
  switch blocks every request and cancels a running download or install.
- **Arabic-first.** RTL layout, Arabic typography, Arabic dictation, Arabic document retrieval — tested with a
  42-case deterministic retrieval evaluation on every JVM test run (model-free, not a model-quality score).
- **Consistent Arabic terminology.** A Qiyas-reviewed glossary fixes the shipped wording: an AI model is **نموذج**
  (not طراز), prompts are **تعليمات**, and the vision projector is **ملحق الرؤية** — [docs/30](docs/30-arabic-terminology.md).
- **Honest licences.** A bundled licence and credits registry (29 entries, full texts offline) feeds
  Settings → About, [NOTICE](NOTICE) and a drift-tested [CycloneDX SBOM](sbom.cdx.json); every catalogue model
  shows its licence before download.
- **Small and inspectable.** 19 Gradle modules, typed UI slots, a dependency-ordered plugin runtime — a feature
  is one module plus one manifest line, not a fork of the shell.
- **No accounts, no ads, no tracking, no analytics.** There is no server that holds your chats, documents or reports.

## What it does

| Surface | What you get |
|---|---|
| Chat | Streaming answers from a local GGUF model, multiple conversations with search/rename/delete, Markdown rendering, per-conversation system prompt and stop sequences, copy/regenerate/new-chat actions, token meter with measured tok/s |
| Dictation | On-device sherpa-onnx Whisper for Arabic and English; the recording strip shows a live timer with stop and cancel, and the transcript is appended to the composer, never sent automatically; audio never leaves the device |
| Read-aloud | Experimental; reads an answer aloud with the device's installed system voice. No voice data ships, no network voice is used and no quality claim is made |
| Documents | Import PDF, DOCX, EPUB, Markdown or text, index locally (embeddings + Arabic BM25 fused by RRF) and ask questions answered from numbered, explicitly untrusted sources with citation chips and excerpt sheets |
| Library | One device shelf with three segments: **models** (curated catalogue with device-aware fit verdicts — including a compact 2 GB tier —, GGUF import, per-model page), **downloads** (a persisted queue, one transfer at a time, resume/pause/cancel/retry after an app restart, background notification) and **media** |
| Media | Documents stay indexed for cited answers; images and audio live as shelf items; audio is transcribed on the device by Whisper into a text item (the audio never leaves the phone), with a keep-or-once retention choice and per-item agent-access control |
| Lab | A fourth tab with two offline extraction tasks: read Arabic printed text from a photo and edit/copy/share it; turn one saved audio file (up to 10 minutes, 100 MB; wav/m4a/mp3/ogg) into editable text. Page reading works from first launch; audio needs a speech model downloaded in **Settings → Voice** |
| Hugging Face | In-app search over the public GGUF repositories, a repo file list, and a 12 MB-capped GGUF header probe that produces an honest device-fit verdict before any download starts; gated repos explain their gate instead of failing |
| Settings | Six doors with live summaries — appearance & reading, language (inline), privacy & network, voice, advanced, about — instead of one long scroll |
| Tuning | Temperature, top-p, top-k, repeat penalty, context size, streaming, chat-template choice, global and per-model prompts — all provable in one engine log line |
| Themes | Five hand-written theme packs with a live preview and a WCAG contrast gate: Girih & Ink, Lapis Night, Turquoise Dawn, Madder Dusk, Paper |
| Privacy | Per-call network log, offline-only switch, local AI-output reports you choose to export, and an honest state instead of a dead link where no store listing exists yet |

## Install

1. Open [Releases](https://github.com/ahmadmhmdsy/sirrak/releases/latest) and download the signed **libre** APK
   (155.67 MiB / 163,234,846 B, universal arm64-v8a + x86_64). GitHub Releases is the only download path; the Play build is a
   separate signed bundle whose closed testing has not started.
2. Install it on **Android 9+ (API 28)**. Android may ask you to allow installing from this source; the APK is
   signed with the project certificate (SHA-256 <code>4537ECEB9952AC9020EFFCEB8B50CB10AEB795772792D632CFC3D0B9F7106806</code>,
   verify with <code>apksigner verify --print-certs</code>).
3. On first run, choose a model in onboarding, or tap "later" and pick one from **Library → Models**.
4. No chat, speech or vision model is bundled; the Lab includes a 1.4 MB Arabic OCR data file for the image
   task, so page reading works offline from first launch. Download a chat model from the curated catalogue or
   import a GGUF file. After that, switch on **offline-only** and the app cannot reach the network at all.

**F-Droid:** the metadata is prepared, but the submission is not open — the pinned prebuilt sherpa-onnx
runtime still needs a source build in the F-Droid recipe (tracked in
[docs/27](docs/27-sirrak-launch-checklist.md)).
**Google Play:** the signed bundle is built and verified; closed testing has not started, so there is no
Play listing yet.

[Build from source](#build-from-source) if you prefer to compile it yourself.

## Screenshots

<p align="center">
  <img src="store/screenshots/01-home-ar.png" width="190" alt="Arabic home screen">
  <img src="store/screenshots/02-chat-answer-ar.png" width="190" alt="Arabic chat answer">
  <img src="store/screenshots/05-privacy-ar.png" width="190" alt="Privacy and network log">
  <img src="store/screenshots/08-settings-en.png" width="190" alt="English settings">
</p>
<p align="center"><sub>Arabic-first interface, light and dark, five packs, 48 dp touch targets and 200% text support. These frames are from the 2.2.9 release build on a real emulator, Lab tab included.</sub></p>

## Privacy by construction

- **No telemetry, no analytics, no ads, no crash reporting service.** Nothing is sent anywhere unless you start
  a model download, a Hugging Face catalogue search/repository browse, a GGUF header probe, or a direct-link speech/embedding download.
- **Network audit that cannot be hidden.** The app declares every endpoint in configuration and logs the calls
  that actually happened on the device; the log never leaves the phone.
- **Offline-only mode is enforced before a socket opens**, not as a UI hint.
- **Documents, chats, models and settings stay in app-private storage.** An imported document is parsed, chunked
  and embedded locally; only the chunks retrieved for a question reach the on-device model, and the file is
  never uploaded. Share exports happen only through the Android chooser you invoke.
- **Policies (published, bilingual):** [privacy](https://ahmadmhmdsy.github.io/sirrak/privacy/) and
  [security](https://ahmadmhmdsy.github.io/sirrak/security/), also in the repository as [PRIVACY.md](PRIVACY.md)
  and [SECURITY.md](SECURITY.md).

## العربية

<div dir="rtl" lang="ar">

سِرِّك مساعد خاص بالعربية والإنجليزية يعمل على جهازك: المحادثة والإملاء والإجابة من مستنداتك وإدارة النماذج كلها
تعمل دون اتصال. لا يصدر التطبيق إلا الطلبات التي تبدأها أنت: تنزيل نموذج، أو البحث في فهرس Hugging Face
وفتح مستودع، أو فحص محدود (12 م.ب كحد أقصى) لترويسة GGUF — وكلها مسجّلة في سجل الشبكة داخل التطبيق. لا حسابات،
ولا سحابة، ولا إعلانات، ولا تتبّع، ولا قياسات. المصدر مفتوح بترخيص Apache-2.0.

**لماذا سِرِّك؟** المحرّك على الجهاز أولًا (llama.cpp على المعالج)، ووضع "دون اتصال فقط" يمنع كل طلب ويوقف أي
تنزيل جارٍ، والواجهة عربية أولًا من اليمين إلى اليسار بخطوط أميري وIBM Plex Sans Arabic، وخمس حزم ألوان
مكتوبة يدويًا، وسجل تراخيص صادق لكل مكوّن، ولا خادم تُرسل إليه محادثاتك.

**ما الذي يفعله؟** محادثة بثّية مع نموذج محلي مع سجل محادثات وبحث وإعادة تسمية وتصدير؛ إملاء عربي وإنجليزي عبر
sherpa-onnx Whisper على الجهاز؛ الإجابة من مستنداتك (PDF وDOCX وEPUB ونصوص) مع مراجع واقتباسات؛ والمختبر
بمهمتين دون اتصال: قراءة نص عربي مطبوع من صورة، وتحويل ملف صوتي إلى نص بعد تنزيل نموذج إملاء مرة واحدة؛ ومكتبة واحدة
بثلاثة أقسام: النماذج (كتالوج منسّق بحكم توافق صريح مع الجهاز، واستيراد GGUF، وصفحة لكل نموذج)، والتنزيلات
(طابور محفوظ، تنزيل واحد في كل مرة، واستئناف بعد إغلاق التطبيق)، والوسائط (مستندات مفهرسة، وصور، وصوت يُفرَّغ
نصيًا على الجهاز، مع اختيار الإبقاء أو الاستخدام مرة واحدة وتحكّمك في وصول الوكيل). البحث في Hugging Face من
داخل التطبيق مع فحص ترويسة GGUF قبل التنزيل، والإعدادات ستة أبواب بملخصات حيّة بدل تمريرة واحدة طويلة، والخصوصية
بيدك: سجل شبكة لكل طلب، ومفتاح "دون اتصال فقط"، وبلاغات محلية لمخرجات الذكاء الاصطناعي تصدّرها أنت فقط إن أردت.

**التثبيت:** نزّل ملف APK الموقَّع من صفحة [الإصدارات](https://github.com/ahmadmhmdsy/sirrak/releases) على
أندرويد 9 أو أحدث. لا يوجد نموذج محادثة أو إملاء أو رؤية مضمَّن؛ ويضم المختبر ملف بيانات OCR عربيًا بحجم 1.4
ميغابايت لتعمل قراءة الصفحات من أول تشغيل. اختر نموذج محادثة من الكتالوج أو استورد ملف GGUF، ثم فعّل وضع
عدم الاتصال. F-Droid قيد الإعداد وليس منشورًا بعد، وGoogle Play لم يبدأ اختباره المغلق بعد.

اقرأ المزيد في [README.ar.md](README.ar.md).

</div>

## Build from source

Requirements: JDK 21, Android SDK platform 36 + build-tools 36, Android NDK **27.2.12479018** and CMake 3.22.1
for the native engine, Gradle wrapper 8.10.2 (bundled). The llama.cpp source is vendored under
<code>third_party/llama.cpp</code> — no network fetch is needed for the native build.

~~~powershell
# point these at your own JDK 21 and Android SDK
$env:JAVA_HOME = '<path-to-jdk-21>'
$env:ANDROID_HOME = '<path-to-android-sdk>'
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME

# libre debug APK (libre = F-Droid/self-hosted default; play is the Play flavour)
.\gradlew :app:assembleLibreDebug

# 1,306 JVM tests (the same selection CI runs)
.\gradlew :app:testLibreDebugUnitTest testDebugUnitTest

# signed release APK + Play bundle (reads the git-ignored keystore.properties; unsigned without it)
.\gradlew assembleLibreRelease bundlePlayRelease

# quality gates
.\gradlew :app:lintLibreDebug
pwsh -File scripts/ui-regression.ps1     # 5-screen screenshot regression vs committed baselines
pwsh -File scripts/validate-store.ps1    # 79 checks: listing limits, graphics hashes, launch docs
pwsh -File scripts/release-check.ps1     # build + signatures + store assets + screenshots -> build/release-check.json
~~~

More detail: [CONTRIBUTING.md](CONTRIBUTING.md), [docs/05-architecture.md](docs/05-architecture.md) and
[docs/07-test-environment-emulator.md](docs/07-test-environment-emulator.md).

## Repository map

| Path | Contains |
|---|---|
| <code>app/</code> | application shell, composition manifest, host services, engine plugins, download service, settings/library/about plugins, assets |
| <code>core/runtime/</code> | <code>AppContext</code>, typed slots, config validation, service contracts, licence registry + SBOM builder |
| <code>core/design/</code> | theme packs + WCAG contrast gate, tokens, typography, shell, chat/settings components |
| <code>core/rag/</code> <code>core/speech/</code> <code>core/models/</code> <code>core/privacy/</code> | pure-JVM policy cores: retrieval, speech, model management, privacy |
| <code>feature/*</code> | chat, settings, voice, models, privacy plugins contributing through typed slots |
| <code>engine/llamacpp/</code> <code>engine/whisper/</code> | native llama.cpp engine; sherpa-onnx Whisper adapter |
| <code>docs/</code> | public product and build records (63 documents + index) |
| <code>store/</code> | Play/F-Droid listing copy, screenshots, generated graphics, store spec |
| <code>scripts/</code> | build/release/test/store/site quality scripts |
| <code>website/</code> | bilingual static site generated from data, deployed to GitHub Pages |

## Extending it without hardcoding

Everything a user can change is data, not code:

- **Features** are Gradle modules composed by [AppComposition.kt](app/src/main/java/app/sirrak/AppComposition.kt);
  order and enablement come from <code>app/src/main/assets/config/app.json</code> with no rebuild.
- **Cross-feature UI** goes through typed slots in [Slots.kt](core/runtime/src/main/java/app/sirrak/core/runtime/Slots.kt);
  a feature never imports another feature.
- **Theme packs** are one data object each in [ThemePacks.kt](core/design/src/main/java/app/sirrak/core/design/ThemePacks.kt)
  and the contrast gate re-checks every pack.
- **Copy** lives in the resource files; **models, prompts and demo content** are JSON assets; **store graphics**
  are rendered from [brand.json](store/graphics/brand.json); **the website** is rendered from
  [website/site.json](website/site.json).
- **Licences** are one registry entry: About, NOTICE and the SBOM all derive from it, and drift tests fail the
  build if they diverge.

The rules are written down in [CONTRIBUTING.md](CONTRIBUTING.md) and [docs/17-customization-council.md](docs/17-customization-council.md).

## Quality and evidence

| Gate | Result on <code>2.2.9</code> |
|---|---|
| JVM unit tests | **1,339 tests, 0 failures** |
| Arabic retrieval eval | **42/42** deterministic cases (model-free; normalisation, sentence splitting, BM25, negative controls) |
| Android lint | **0 errors**, 61 reviewed warnings |
| Screenshot regression | **5/5 screens, distance 0** against committed baselines |
| Store validator | **79/79 checks** (copy limits, graphics hashes, launch docs) |
| Release gate | [<code>scripts/release-check.ps1</code>](scripts/release-check.ps1) builds, verifies v2 signature + certificate, checks the AAB, validates store assets and runs the screenshot gate |
| SBOM | CycloneDX 1.5, 28 components + the app subject (29 licence-registry entries), drift-tested |
| Accessibility | 48 dp targets, 200% text, RTL mirroring, TalkBack labels, WCAG contrast gate |

## Limits (honest)

- **Performance** is measured on an emulator (API 36 x86_64), not a physical phone; arm64 builds are provided
  but not benchmarked here.
- The signed `2.2.9` release is a universal APK (arm64-v8a + x86_64, 155.72 MiB); the Play AAB is 69.99 MiB.
  No ABI splits yet, and release signing is **v2 only** (v3/v4 key rotation not configured).
- **Model quality varies.** The catalogue ships no bilingual vision model; Arabic vision questions are a known
  limitation. Small models can ignore citations; a deterministic fallback covers that.
- **Media and Hugging Face are V1.** Images are view-only; audio is transcribed on the device and the audio
  itself is not played from chat; a one-time media item is deleted when the app closes because chat cannot yet
  reference shelf media. Hugging Face rows show a repository's GGUF files, not per-file parameter counts or
  quantisation; an unprobed file stays `UNKNOWN` until you run the 12 MB header probe.
- **F-Droid is not published** — the prebuilt sherpa-onnx AAR needs a source build first. **Play is not
  published** — closed testing has not started.
- The policy pages are published in both languages, but no store listing exists yet, so the app shows an
  honest state where that URL is still missing.
- CI runs JVM tests, the Arabic eval and lint; device tests, screenshot regression and release building are
  local (they need an emulator or signing keys) — see [docs/80](docs/81-2.2.9-release-record.md).

## Documentation

- [docs/README.md](docs/README.md) — every public build record, indexed.
- [docs/81-2.2.9-release-record.md](docs/81-2.2.9-release-record.md) — the current release record, including unproven items and the gate log.
- [docs/72-audit-2.2-council.md](docs/72-audit-2.2-council.md) — the audit ruling and the ranked 2.2.2 program.
- [docs/27-sirrak-launch-checklist.md](docs/27-sirrak-launch-checklist.md) — historical gate records through 1.1.0.
- [docs/26-sirrak-p3-polish-launch.md](docs/26-sirrak-p3-polish-launch.md) — launch candidate record.
- [docs/28-public-launch-council.md](docs/28-public-launch-council.md) — repository/site/SEO council decisions.
- [DESIGN.md](DESIGN.md) — the Girih & Ink design system.
- [PRODUCT.md](PRODUCT.md) — product scope and promises.

## Licence, credits and security

Sirrak is licensed under the [Apache License 2.0](LICENSE). Third-party components, fonts and models are listed
in [NOTICE](NOTICE); the full licence texts ship inside the app. No chat, speech or vision model is bundled: the
Lab ships a 1.4 MB Arabic OCR data file so page reading works from first launch, and every model you download or
import remains under its own licence.

Security issues: please use the [private advisory form](https://github.com/ahmadmhmdsy/sirrak/security/advisories/new),
never a public issue. See [SECURITY.md](SECURITY.md). Bugs and feature requests go to
[Issues](https://github.com/ahmadmhmdsy/sirrak/issues); contributing rules are in [CONTRIBUTING.md](CONTRIBUTING.md).

Sirrak is not affiliated with, endorsed by, or sponsored by any model provider. "llama.cpp", "Whisper",
"Qwen", "Llama", "Gemma" and other names are trademarks of their respective owners.
