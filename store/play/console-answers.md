# Google Play Console answers — transcribed, dated, pinned

Play Console → App content is a web form; it cannot be generated from this repository. These are the
answers transcribed from the canonical sources, so a reviewer can compare what was submitted with what
the code declares. **Canonical sources:** `app/src/main/assets/config/app.json` (network endpoints),
`store/play/data-safety.md` (full answer rationale), `PRIVACY.md`, and the generated claim set in
`store/claims/`. Transcribed on **2026-12-07** for the 1.7.0 submission (first transcribed for 1.6.0 on 2026-12-06; the answers are unchanged).

## Data safety — Data collection and sharing

| Console question | Answer to select |
| --- | --- |
| Does your app collect or share any of the required user data types? | **Yes** — In-app search history (user-initiated Hugging Face search/open/download/probe only) |
| Is all of the user data collected by your app encrypted in transit? | Yes — HTTPS to `huggingface.co` |
| Do you provide a way for users to request that their data be deleted? | Not applicable — no server-side data; uninstalling removes everything |
| Does your app share any of the required user data types with third parties? | **Yes** — the same search text goes to Hugging Face, the public model-index operator |
| Purpose of collection/sharing | App functionality |
| Type of data shared | In-app search history (text typed into search, repository/file names) |
| Is this data optional? | Yes — every request is started by a user tap; nothing is sent in the background |

All other data types — messages, files and docs, audio, app activity, device or other IDs, location,
personal info, financial info, health, contacts, calendar, photos/videos, advertising ID — are
**not collected and not shared**.

## Permissions declaration

| Permission | Declaration |
| --- | --- |
| INTERNET, ACCESS_NETWORK_STATE | Core functionality: user-started model download, Hugging Face search, GGUF header probe |
| RECORD_AUDIO | Dictation; audio is transcribed on device and never leaves it |
| FOREGROUND_SERVICE, FOREGROUND_SERVICE_DATA_SYNC | Keep a user-started model download alive while backgrounded |
| POST_NOTIFICATIONS | Show download progress and a cancel action (Android 13+) |

## Content rating and AI disclosure

- No user-generated content is shared by the app; conversations stay on the device.
- The app ships no model and no hosted generative service; answers are produced on device by a model
  the user installs. It is an on-device client, not a hosted AI service.

## Integrity

The pin below is the SHA-256 of the generated claim set (`store/claims/endpoints.json` as written by
`scripts/claims.ps1`). When the endpoint registry changes the pin changes, `scripts/claims.ps1 -Check`
fails, and these answers must be re-read against the new claim set before the next submission.

<!-- claim-set-sha256: 69c89b638cfcec7a0299dd5fb946a1e294c8a2a72f44d6cf99fd352676b9fd37 -->
