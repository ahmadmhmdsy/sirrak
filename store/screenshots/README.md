# Listing screenshots (2.10.0 set, `06` from 2.10.1)

**Status (2026-12-24):** `06` was recaptured from the **signed 2.10.1 libre release build** (versionCode 45,
SHA-256 `E687D1ADF68250767FE55205A3C8C2EC0E3B81A98BD240A2761D38085154D06A`), on a fresh install with onboarding
skipped, because it shows the version and the licence count. The other seven screens did not change in 2.10.1,
so their 2.10.0 frames stay. What follows describes the 2.10.0 capture.

**2.10.0 capture (2026-12-23):** all eight frames were from the **signed 2.10.0 libre release build**
(versionName 2.10.0, versionCode 44), captured on the API 36 emulator `emulator-5558` (`sirrak36`,
1080×2400 px, portrait, 420 dpi through the runtime display override on a 720×1280 panel) on 23 Dec
2026 (Asia/Baghdad). None is a mockup. The artifact is
`app/build/outputs/apk/libre/release/app-libre-release.apk`,
SHA-256 `2F92DDA9F23F813E98AB7E83F972038833A6D539E62E0B1179E6E7F754419988` (165,446,959 B).

Every frame is a raw emulator capture (`adb shell screencap -p`), full portrait resolution,
no crops and no edits. The UI is Arabic RTL except `08`, which is English LTR captured after
switching the in-app language with the app's own picker (and switching it back afterwards). No
test IME was used: the Arabic prompt in `02` came from the app's own suggestion chip. No
keyboard, snackbar, pointer or automation overlay is in any frame; the status bar and the
bottom navigation are the emulator's real ones. Numeric values are Latin digits, per the app's
digit policy.

The install was a fresh signed 2.10.0 APK with onboarding skipped. Both chat models were imported
through Library → «استيراد ملف GGUF» from files already in `/sdcard/Download`, not downloaded in
the app; `LFM2.5 350M` was selected for `01`/`02`. The Android notification permission was
requested by the first download attempt and allowed, so the foreground-service notification ran;
the status bar's download icon in `04` is the emulator's real one.

Two frames need their acquisition stated (no number in them is fabricated):

- `04-background-download.png` — a **live transfer**, captured while it was running and
  advancing: SmolVLM 500M Instruct at 24% · 105 MB of 437 MB · 3.9 MB/s · ~2 min left, with
  pause/cancel controls, the one-download-at-a-time banner at the top and the queue-policy note.
  The transfer was started from the catalogue for the capture and **cancelled afterwards without
  completing**; the frame is Library → Downloads during the real download.
- `07-dictation-ar.png` — no Whisper model is installed, so **no live dictation meter exists and
  none is shown**. The frame shows the app's microphone-permission rationale over a new chat,
  captured after the RECORD_AUDIO permission was revoked for the capture: title «إذن الميكروفون»,
  body «يحتاج الإملاء إلى الميكروفون لتحويل كلامك إلى نص. يبقى الصوت على جهازك ولا يُرسل إلى أي
  خادم.», buttons «ليس الآن» / «السماح». The permission was granted again after the capture.

`02-chat-answer-ar.png` is the model's own output, shown as generated: the suggestion question
«ما الفرق بين القياس والاستنباط في أصول الفقه؟» answered on-device by LFM2.5 350M Instruct,
with the app's meter reading 80 tokens · 0.5 tok/s · prep 12.5 s. The frame is unedited and
includes the «إعادة المحاولة بنموذج آخر» action.

The frame that carries the version number shows 2.10.1: `06` has About open behind the licences
sheet (version row 2.10.1, GitHub (APK) channel, 32 components). `03` shows the engine card and
the two installed models (LFM2.5 350M, 229 MB, selected, and qwen2.5 0.5b instruct, 491 MB) plus
the «للتنزيل» catalogue header and the top of the SmolVLM 500M Instruct card. `08` is the English
Language page (App language: English selected; Answer language: Automatic) — the 2.8 release
moved Language from an expanded Settings section to its own page (V-11) and gave it the
answer-language selector. `05` shows the on-device network log with the count this install had
recorded at capture time (1 record: the cancelled SmolVLM transfer), AI-output reports at 0, and
the five-feature network note. The set keeps the same eight frame slots as the 2.7.0 set.

| File | Screen | Use |
| --- | --- | --- |
| `01-home-ar.png` | Arabic RTL home / new chat: the LFM2.5 350M model chip with «جاهز على الجهاز» on its second line, the persona row (four seats plus «المزيد»), the on-device promise and the four suggestion cards | phone 1 |
| `02-chat-answer-ar.png` | Arabic RTL chat: an on-device answer from LFM2.5 350M, answer actions (read aloud, report, share, regenerate, copy), token meter and speed, and «إعادة المحاولة بنموذج آخر» — see the acquisition note above | phone 2 |
| `03-model-manager-ar.png` | Library → Models: the engine card (LFM2.5 350M, ready on device, 229 MB), the import-GGUF action, the two installed model cards and the «للتنزيل» catalogue header | phone 3 |
| `04-background-download.png` | Library → Downloads with a real running download (SmolVLM 500M Instruct, 24%, 105 MB of 437 MB, 3.9 MB/s, ~2 min), pause/cancel actions and the queue policy — see the acquisition note above | phone 4 |
| `05-privacy-ar.png` | Privacy & data: offline-only switch, on-device network log (1 record), AI-output reports (0), the policy and security-disclosure links, and the note naming the five network features | phone 5 |
| `06-licences-ar.png` | Licences and credits sheet over About: version 2.10.1, GitHub (APK) channel, 32 components, bundled Apache-2.0 entries and offline licence texts | phone 6 |
| `07-dictation-ar.png` | The dictation microphone rationale on a new chat without a Whisper model (no meter, no fake recording) — see the acquisition note above | phone 7 |
| `08-settings-en.png` | English LTR Language page: App language (English selected, «العربية» available) and Answer language (Automatic / العربية / English) with helper copy — see the note above | phone 8 |

Current digests of the store originals (1080×2400):

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| `01-home-ar.png` | 230,127 | `AABB2C0BD9D1E61583D68483B8CE209E638E2C4CDA6386EB0B61F73BC87BFC83` |
| `02-chat-answer-ar.png` | 200,837 | `067ECFE3941F7D1DA00578BE557D4459B141A96F992A79D90668C643015A9434` |
| `03-model-manager-ar.png` | 199,615 | `CAE77AD992341889F6C38D9430016AE648FCC88B766FADE0609B942E7A2B42CA` |
| `04-background-download.png` | 153,624 | `CFB2920F062C1F9241B19E994369C47F5860B4BDA85EAD22C4A88851EE9D067A` |
| `05-privacy-ar.png` | 161,408 | `9551533B344BC293A7DC1D0E80B2362709AC3756EE2E640A067D3994AB930E04` |
| `06-licences-ar.png` | 217,481 | `FE4E7203FD149C027FD45D42D51EFFC740135363036D9249B3B70C9257C3D7AF` |
| `07-dictation-ar.png` | 196,959 | `F9810CB6E41FF4B63172A8D56FE5F91979433E8954A42FEC2295FD8DDF55B340` |
| `08-settings-en.png` | 93,434 | `8A9C5C38A5F5256B1804D91807B04ED6325351585A68429886C523DC52A24B28` |

For Play: upload phone screenshots in this order, Arabic locale first. The feature graphic and icon
are ready in `store/graphics/` (generated from `brand.json`, hashes in `manifest.json`,
documented in `store/graphics/README.md`).

## Site copies

The public website publishes 720x1280 captures, not the 1080x2400 Play originals. Those copies are
committed under `website/assets/screenshots/` and regenerated from this directory with
`pwsh -File scripts/refresh-site-screenshots.ps1` (Windows, GDI+), then `scripts/build-site.ps1`
copies them verbatim. Refresh both folders together whenever a screenshot is replaced.
