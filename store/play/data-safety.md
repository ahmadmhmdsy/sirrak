# Google Play — Data safety answers (2.5.0, prepared 2026-12-13)

These answers match the shipped code. They are written to copy-paste into Play Console → App content →
Data safety, and to survive a reviewer reading `PRIVACY.md`.

## Section: Data collection and sharing

**Read this before answering in the console.** 2.5.0 has five network features — unchanged from 2.4.0;
the two Lab text tasks it adds are offline and make no request: four start with a user
tap and one is an optional update check that stays off until the user turns it on. Two of them send
user-authored input off the device. Answer:

| Question | Answer | Evidence |
| --- | --- | --- |
| Does your app collect or share any of the required user data types? | **Yes — one narrow type: In-app search history.** The words typed into the Hugging Face search go to `huggingface.co` when the user taps Search; a repository name is sent when the user opens a result; a file name is sent for a download or header probe. Purpose: app functionality (finding and fetching a model). Those four are optional and user-started; each needs a tap to enable it. The fifth feature, the optional update check, is off by default and sends no user data: it is one GET to `api.github.com` with the app's standard user agent. A download you already requested may start by itself when the app opens on an unmetered network or when Wi-Fi returns, and it may continue while the app is backgrounded in a data-sync foreground service; it carries only the repository and file name you asked for. Sirrak never stores this server-side, never uses it for tracking and never links it to an account. A direct-link download goes to the https host you paste; the app never chooses it. Every other type is **No**. | `app/src/main/assets/config/app.json:47-87` (five endpoints: four `userInitiated: true`; `update_check` is `false`); `PRIVACY.md` §What leaves your device; the in-app network log. |
| Does your app share data with third parties? | **Yes — the words you tap Search with, or the repository/file name of the model you chose, go to Hugging Face**, the public model-index operator, only when the user searches, opens a repository, downloads a file or runs a header probe. A download is a GET for a public file; the only user data it can carry is the user's own Hugging Face token for a gated repo (`Authorization` header, memory only, never persisted). No device identifier, contacts, location, ad ID, financial or health data is ever sent. The optional update check sends no user data; it is a GET to `api.github.com`. | as above; must match the in-app network log and `PRIVACY.md`. |

Every other declared data type — messages, files and docs, audio, app activity, device or other IDs,
location, personal info, financial info, health, contacts, calendar, photos/videos, advertising ID —
is **not collected** and **not shared**: it stays in app-private storage and never leaves the device.

If a reviewer asks why a file download is not "sharing": it is a transfer of a public file the user
asked for. The search text and any direct-link URL you paste are the only user-authored inputs that
leave the device; neither is stored by Sirrak, and both are covered by the row above. A direct-link
download goes to the host in the URL you pasted and is recorded in the on-device network log under the
model-download row, with that host shown.

The app does bundle one data asset: `assets/tessdata/ara.traineddata`, a 1.4 MB Arabic OCR data file
(1,432,056 B) for the Lab's image task. It is app content, not user data, and is never transmitted. The optional 7,464,151-byte Arabic OCR Nano engine is separate: when the user taps Download it is fetched from the project's Hugging Face repository through the same user-initiated model-download path and endpoint as a model file, with the same size/SHA-256 verification and no new data category.

## Data stored on device (never transmitted)

| Data | Where | Leaves device? |
| --- | --- | --- |
| Chat messages, titles, settings | app-private storage | no |
| Imported documents, chunks, local embeddings | app-private storage | no |
| Dictation audio | memory / temp file during transcription | no |
| Installed model files and the optional OCR engine package | app-private storage | no |
| Network audit log (host, time, outcome, bytes) | SharedPreferences | no |
| AI-output reports (excerpt, reason, note) | SharedPreferences | no, until the user taps Share (system chooser) |

## Security practices (Play section)

- Data encrypted in transit? **Not applicable** for a public-file download; HTTPS is used.
- Users can delete data? **Yes** — uninstalling removes everything; in-app actions clear history, the
  network log, reports and models.
- Committed to the Play Families policy? **No** (not directed at children).
- Independent security review? **No**.
- Security contact: see repository `SECURITY.md` (draft until the address is published).

## Permissions and why

| Permission | Why | When asked |
| --- | --- | --- |
| INTERNET, ACCESS_NETWORK_STATE | download a model the user selects (including a direct link the user pastes), search the public model index, probe a file header, and — only while the optional update check is on — ask `api.github.com` for the newest release | only while one of those actions runs; the update check only while it is switched on |
| RECORD_AUDIO | dictation, transcribed on device | first dictation |
| FOREGROUND_SERVICE, FOREGROUND_SERVICE_DATA_SYNC | keep a model download alive while backgrounded | automatic with a download |
| POST_NOTIFICATIONS | show the download progress/cancel notification, and a release notice when the optional update check finds one | when a download starts (Android 13+); optional |

No location, contacts, camera (the system camera app is used for photos), storage, SMS or phone
permissions.

## Content rating notes

- User-generated content shared by the app: none (conversations stay on device unless the user
  copies them).
- Model answers are generated on device by a model the user installed; the app bundles no chat, speech
  or vision model and uses no network AI service (it does ship a 1.4 MB Arabic OCR data file for offline
  page reading). This affects the "AI-generated content" disclosures: the app is an on-device client, not
  a hosted generative service.
