# Sirrak privacy policy

Last updated: 2026-12-14 · Policy version 5 · Applies to 2.10.1.

Published at <https://ahmadmhmdsy.github.io/sirrak/privacy/> — Arabic:
<https://ahmadmhmdsy.github.io/sirrak/ar/privacy/>. The app opens this page from
**Settings → Privacy & data → Privacy policy**.

Sirrak (سِرِّك) is a private AI assistant for Android that runs its language model on your phone. There is
no account, no sign-in and no cloud behind it, so there is no server holding your conversations. The app
works fully offline once a model is imported or downloaded. It touches the network for five features:
four you start yourself — a model download, a Hugging Face index search, a capped header probe that
estimates whether a model fits this phone, and a direct-link download of a speech or embedding file you
paste — and one optional update check, off by default, which you turn on in **Settings → Updates** and can
switch off at any time. While it is on, it asks only GitHub's public Releases API for the newest release.

## In short

- Chats, documents, media, models and settings stay in app-private storage on your device.
- There is no telemetry, no analytics, no crash reporting, no advertising and no account.
- The five network features are the four that start with a tap — model download, Hugging Face search,
  capped header probe, direct-link download — and the optional update check, which is off by default, runs
  only while you have it switched on, and can be switched off at any time. Offline-only mode blocks all of
  them before a socket opens.

## What stays on your device

- **Chats** — conversations, prompts, answers, titles, system prompts and per-conversation settings.
- **Documents** — files you add to the Library (PDF, DOCX, EPUB, Markdown and plain text), their extracted
  text, chunks and embedding vectors.
- **Documents are never uploaded** — importing parses, chunks and embeds the file on the phone; only the local
  text retrieved for a question is added to the on-device model's prompt.
- **Media** — images, audio clips and their on-device Whisper transcripts that you add to the Library's
  Media segment. Audio is transcribed on the phone and the recording is never uploaded. Each item is kept
  or used once according to your choice; a once-only item is never indexed and is deleted when the app
  closes. Media is not tied to a conversation.
- **Models** — GGUF model files you download or import, and any projector file paired with them.
- **Settings** — theme, language, text size, engine tuning, prompts and the offline-only switch.
- **Dictation audio** — held in memory or a temporary file only while a transcription runs, never uploaded;
  the transcript reaches the composer and is saved only if you send it.
- **Network log** — the calls this app actually made on this device: endpoint, host, local time, outcome and
  bytes. It is capped at the 50 newest entries and is never uploaded.
- **AI-output reports** — the reason, an optional note and a short excerpt of the answer, capped at 50
  reports. A report leaves the device only when you tap Share and pick an app in the Android chooser.

"App-private storage" means Android's per-app data directory. Other apps cannot read it on a non-rooted
device, and it is removed when you uninstall Sirrak or clear its app data.

## What leaves your device

Sirrak has five network features. Four start with your tap: downloading a model, searching the public
Hugging Face model index, reading a capped byte range of a GGUF header to estimate device fit, and
downloading a speech or embedding model file from a direct link you paste. The fifth, the optional update
check, runs only while you have it switched on: one `GET` of GitHub's public Releases API at most once
every 12 hours when the app opens, and whenever you tap **Check now**. It can be switched off at any time.

- Every request is addressed to `huggingface.co`, the public model resolver — or to `api.github.com` for
  the optional update check, or, only for a direct-link download of a speech or embedding file, the https
  host you paste. The same hosts are shown in **Settings → Privacy & data → Network log**; the update
  check appears there as `update_check`.
- A **download** is a `GET` for the model repository and file you chose. It carries a standard user agent
  (`Sirrak/0.1 (Android; on-device model downloader)`) and — only if you typed a token for a gated model —
  an `Authorization: Bearer` header with that token. As with any HTTPS download, the server's redirects for
  the file are followed.
- A **search** sends the words you typed to the public model index. Opening a repository sends its public
  name to read the file list.
- A **header probe** asks for at most 12 MB of the header of the single GGUF file you inspect, using ranged
  reads, not the whole model. Its authorization token is dropped when the transfer moves to the download
  host.
- A **direct-link download** fetches the one speech or embedding file at the https URL you pasted. Your
  Hugging Face token is never sent to that host; only the plain file request leaves the device.
- The **optional update check** sends no chat, prompt, document, media, report, contact, location, device
  identifier, advertising identifier or account credential. It is a single `GET` with a standard user agent
  that names the app and its version. If a newer release is found, a notification can tell you; tapping it
  opens the public GitHub release page in your browser. Sirrak never downloads or installs an update itself.
- Apart from the optional Hugging Face token you type (sent only in an `Authorization` header for a gated
  download or probe), none of them carries chat text, prompt, document, media, report, contact, location,
  device identifier, advertising identifier or account credential. The network layer still reveals your IP
  address to Hugging Face, to GitHub for the optional update check, or to the host you pasted, as any HTTPS
  request does, and the server may log it with the time and the file, query or API path requested.
- Hugging Face, GitHub for the optional update check, and any host you paste a direct link to each serve
  under their own terms and privacy policy. That logging and those terms are theirs, not Sirrak's.
- There are no analytics, no crash reporting, no ads, no tracking and no remote accounts. The optional
  update check is the only network feature that can run on its own schedule while you have it switched on;
  a download you already requested may resume by itself. The check sends no user data and can be switched
  off at any time.

The optional Hugging Face token is held in memory for the current session only; the app never writes it to
storage, the network log or a report. There is no "remember this token" option in 2.2.7.

**Offline-only mode** is a switch in **Settings → Privacy & data**. When it is on, the app refuses every new
network request — including the optional update check — and cancels a running download and an in-flight
speech or embedding install; the check runs before a socket is opened, so neither a
metered nor an unmetered connection can bypass it. Chat, dictation, media transcription, document search
and reports keep working. The switch is off by default, and model downloads, searches and probes otherwise
wait for an unmetered connection (Wi-Fi or Ethernet) or ask you before using mobile data.

## Permissions

| Permission | Why it is declared | When it is used |
| --- | --- | --- |
| `INTERNET` | fetch a model file you chose, search the public model index, probe a file header, or ask GitHub for the newest release while the optional update check is on | only while one of those actions runs; the update check only while it is switched on |
| `ACCESS_NETWORK_STATE` | check the connection before a download, search or probe | same |
| `RECORD_AUDIO` | dictation, transcribed on the device | only while dictation is active |
| `POST_NOTIFICATIONS` | show download progress and a Cancel action, and a release notice while the optional update check is on | from the first download on Android 13+; optional |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` | keep a download alive when you leave the app | only during a download |

The app declares no location, contacts, camera, phone, SMS, storage or accessibility permission. Photos and
documents are read only through the Android system picker, or through a one-shot camera intent you choose,
and only for the item you selected.

## Retention and deletion

- Delete a chat, document, media item or model from inside the app. Deleting a model removes its file from
  app-private storage.
- Media items are kept or used once according to your choice; a once-only item is never indexed and is
  deleted when the app closes. Media is not tied to a conversation.
- A Hugging Face token is discarded when the app process ends; it is never persisted.
- The network log and the report queue each have a clear action and a fixed cap (50 entries, 50 reports).
- Exports and shared reports leave only through the Android chooser you invoke.
- Uninstalling Sirrak deletes all app-private data; **Settings → Apps → Sirrak → Storage → Clear storage**
  does the same without uninstalling.

## Children

Sirrak is a general-purpose tool, not directed at children, and it collects no personal data. There is no
account, profile or age gate, and so no children's data for the app to hold. A parent or guardian with a
question can use the contact route below.

## Third-party models and services

No chat or speech model is bundled with Sirrak. The single bundled model is the Lab's Arabic page-reading
model: a 1.4 MB Apache-2.0 Tesseract asset inside the APK that needs no download and no licence acceptance.
Each catalogue model is downloaded or imported by you under its own licence, which the app shows before
download; that licence is between you and the model's publisher, and some licences restrict commercial use or
require attribution. Sirrak is not affiliated with, endorsed by or sponsored by any model provider.

Browsing, searching, probing and downloading from Hugging Face are also subject to Hugging Face's terms and
privacy policy, and a gated model's token belongs to your Hugging Face account and is governed by Hugging
Face's policies. The optional update check is subject to GitHub's terms and privacy policy.

## The website

The project site at <https://ahmadmhmdsy.github.io/sirrak/> is static: generated HTML, CSS, fonts and
screenshots from committed data. It sets no cookies, runs no analytics, loads no third-party scripts, has no
forms and does not fingerprint visitors. It is hosted on GitHub Pages, so GitHub's infrastructure may log
requests (IP address, user agent, time) under GitHub's own privacy statement; that logging happens outside
the app and outside the project's control.

**To be plain about the framing:** the hosted policy page is a document, not a service. It has no account,
no form and no cookie, and it does not collect, store or process anything about you.

## Changes to this policy

This policy is versioned with the app: version 5 was introduced with 2.4.0 (12 December 2026) and is
the version shipped with 2.5.0; version 4 was introduced with 2.2.0 (10 December 2026). The 2.5.0 bump
adds no data path: the two Lab text tasks — Arabic tashkeel and English→Arabic translation — run on the
chat model already on the device, work offline, add no endpoint and save their result like any other Lab
run. The 2.4.0 bump adds one optional network feature — the GitHub Releases update check — which is off
by default, sends no user data, and can be switched off at any time; it adds no data category.
The 2.3.0 bump adds one optional user-initiated transfer: the Arabic OCR engine package is fetched from the project's Hugging Face repository through the same model-download request and endpoint as a model file, only when you tap Download, and it carries no new data category; the 2.2.9 bump added no data path (keyboard padding, the Lab result field text direction, an image decode moved off the main thread, cold-start timing and the release screenshot capture all stay on the device); the 2.2.8 bump added no data path (voice-card busy states,
a retried model load and notification routing all stay on the device); the 2.2.7 bump added no data path
either (Lab announcements and an OCR cancel stay on the device); the 2.2.5 bump made a Lab job app-scoped, so leaving the page or a process restart keeps the run and its text; the 2.2.4 bump made a failed restore put the previous
data back; the 2.2.3 bump added the durable download queue; the
2.2.2 bump added the direct-link download you paste as a separate user-initiated network request. Material changes
will be shown in the app before they take effect, and this page keeps the same URL. If a future version adds
a network feature or stores something new, this document will say so before that version ships.

## Contact

- **Privacy questions** — open an issue through <https://github.com/ahmadmhmdsy/sirrak/issues/new/choose> with
  a subject beginning `privacy:`; the hosted page also suggests the `privacy` label. Please do not include
  personal data.
- **Security vulnerabilities** — never a public issue. Use the private advisory form at
  <https://github.com/ahmadmhmdsy/sirrak/security/advisories/new>; see [SECURITY.md](SECURITY.md).

## Related documents

- [SECURITY.md](SECURITY.md) — how to report a vulnerability and what is in scope.
- [store/play/data-safety.md](store/play/data-safety.md) — the Play data-safety answers that match this
  policy.
- [docs/26-sirrak-p3-polish-launch.md](docs/26-sirrak-p3-polish-launch.md) — how the privacy surfaces and
  their tests were built.
- [README.md](README.md) — product overview, install and build instructions.
