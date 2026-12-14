# Listing screenshots (2.7.0 set)

**Status (2026-12-14):** all eight frames are from the **signed 2.7.0 libre release build**
(versionName 2.7.0, versionCode 43), captured on the API 36 emulator `emulator-5554` (1080×2400 px,
portrait, 420 dpi) on 14 Dec 2026 (Asia/Baghdad). None is a mockup. The artifact is
`app/build/outputs/apk/libre/release/app-libre-release.apk`,
SHA-256 `BDBC6C72871E5BD1E9841478AB1A879EA5A31708D46E97BA76D1C5A9C4CFBD6D` (165,263,683 B).

Every frame is a raw emulator capture (`adb shell screencap -p`), full portrait resolution,
no crops and no edits. The UI is Arabic RTL except `08`, which is English LTR captured after
switching the in-app language with the app's own picker (and switching it back afterwards). No
test IME was used: the Arabic prompt in `02` came from the app's own suggestion chip. No
keyboard, snackbar, pointer or automation overlay is in any frame; the status bar and the
bottom navigation are the emulator's real ones. Numeric values are Latin digits, per the app's
digit policy.

The install was a fresh signed 2.7.0 APK with onboarding skipped. Both chat models were imported
through Library → «استيراد ملف GGUF» from files already in `/sdcard/Download`, not downloaded in
the app; `LFM2.5 350M` was selected for `01`/`02`. The Android notification permission was
requested by the first download attempt and allowed, so the foreground-service notification ran;
the status bar's download icon in `04` is the emulator's real one.

Two frames need their acquisition stated (no number in them is fabricated):

- `04-background-download.png` — a **live transfer**, captured while it was running and
  advancing: SmolVLM 500M Instruct at 12% · 55 MB of 437 MB · 1.5 MB/s · ~5 min left, with
  pause/cancel controls, the one-download-at-a-time banner and the catalogue row's own progress
  bar. The transfer was started from the catalogue for the capture and **cancelled afterwards
  without completing**; the frame is Library → Downloads during the real download.
- `07-dictation-ar.png` — no Whisper model is installed, so **no live dictation meter exists and
  none is shown**. The frame shows the app's microphone-permission rationale (title
  «إذن الميكروفون», body «يبقى الصوت على جهازك ولا يُرسل إلى أي خادم», buttons «ليس الآن» /
  «السماح») over a new chat after the RECORD_AUDIO permission was revoked for the capture; the
  permission was granted again after it.

`02-chat-answer-ar.png` is the model's own output, shown as generated: the suggestion question
«ما الفرق بين القياس والاستنباط في أصول الفقه؟» answered on-device by LFM2.5 350M Instruct,
with the app's meter reading 104 tokens · 0.2 tok/s · prep 32.4 s. The 2.7.0 model chip gives the
model name and status a line each instead of one clipped line — that is the shipped layout and the
frame is unedited.

The frames that carry the version number show 2.7.0: `06` has About open behind the licences
sheet (version row 2.7.0, GitHub (APK) channel, 33 components). `03` shows the engine card and
the two installed models (LFM2.5 350M, 229 MB, selected, and qwen2.5 0.5b instruct, 491 MB) plus
the «للتنزيل» catalogue header; `08` is the English settings root with the Language section
expanded (English selected, and the answer-language selector) — it does not carry the version row.
`05` shows the on-device network log with the count this install had recorded at capture time
(2 records: the cancelled SmolVLM transfer and one earlier cancelled catalogue-download attempt),
AI-output reports at 0, and the five-feature network note. The set keeps the same eight frame slots
as the 2.5.0 set, so the Lab's two text pages (tashkeel and English→Arabic translation) are not
among these frames.

| File | Screen | Use |
| --- | --- | --- |
| `01-home-ar.png` | Arabic RTL home / new chat: the LFM2.5 350M model chip with its status on a second line, the persona row (four seats plus «المزيد»), the on-device promise and the suggestion cards | phone 1 |
| `02-chat-answer-ar.png` | Arabic RTL chat: an on-device answer from LFM2.5 350M, answer actions, token meter and speed — see the acquisition note above | phone 2 |
| `03-model-manager-ar.png` | Library → Models: the engine card (LFM2.5 350M, ready on device, 229 MB), the import-GGUF action, the two installed model cards and the «للتنزيل» catalogue header | phone 3 |
| `04-background-download.png` | Library → Downloads with a real running download (SmolVLM 500M Instruct, 12%, speed and ETA), pause/cancel actions and the queue policy — see the acquisition note above | phone 4 |
| `05-privacy-ar.png` | Privacy & data: offline-only switch, on-device network log (2 records), AI-output reports (0), the policy and security-disclosure links, and the note naming the five network features | phone 5 |
| `06-licences-ar.png` | Licences and credits sheet over About: version 2.7.0, GitHub (APK) channel, 33 components, bundled Apache-2.0 entries and offline licence texts | phone 6 |
| `07-dictation-ar.png` | The dictation microphone rationale on a new chat without a Whisper model (no meter, no fake recording) — see the acquisition note above | phone 7 |
| `08-settings-en.png` | English LTR settings root with the section list and live summaries and the Language section expanded (English selected, answer language) — see the note above | phone 8 |

Current digests of the store originals (1080×2400):

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| `01-home-ar.png` | 250,887 | `93719648D6DE07C6EBB1B91ED3E8989E9595CB9A5B03709D409DCDADEF833633` |
| `02-chat-answer-ar.png` | 259,441 | `09CDAB02FB4FED6CE58E876B3992D272B64333939BE55DD618FA49A7EF3C0979` |
| `03-model-manager-ar.png` | 212,624 | `CC4935ED044F9DAD21E6A94991ED7A39A47DB2507F8C5DEA653C789EA43B5984` |
| `04-background-download.png` | 160,537 | `DDA9F58018A580E70531F021C525E83C954B41C48B114D5E68B78005CFDDBF67` |
| `05-privacy-ar.png` | 160,751 | `A1CB52FCB4CA52587A5D5D753CDF5543964F5BE7C172F087C971B327DDE3E888` |
| `06-licences-ar.png` | 220,851 | `B0146A369B4E12B184F295925FB23E2B7C1F2FBAE9722CD2ADE6F6BD6A642C5D` |
| `07-dictation-ar.png` | 205,320 | `F747C56A1E6E14066E0BEAFD205A470EC3FFCBBCAA9C9D343523C32CECE1C91A` |
| `08-settings-en.png` | 186,465 | `32B37C1CF7539E97579882E99BF66354F1FEC65D21F628ACC55E7C5D2E45F847` |

For Play: upload phone screenshots in this order, Arabic locale first. The feature graphic and icon
are ready in `store/graphics/` (generated from `brand.json`, hashes in `manifest.json`,
documented in `store/graphics/README.md`).

## Site copies

The public website publishes 720x1280 captures, not the 1080x2400 Play originals. Those copies are
committed under `website/assets/screenshots/` and regenerated from this directory with
`pwsh -File scripts/refresh-site-screenshots.ps1` (Windows, GDI+), then `scripts/build-site.ps1`
copies them verbatim. Refresh both folders together whenever a screenshot is replaced.
