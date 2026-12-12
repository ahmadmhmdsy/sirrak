# Listing screenshots (2.2.9 set)

**Status (2026-12-12):** all eight frames are from the **signed 2.2.9 libre release build**
(versionCode 38), captured on the API 36 emulator `emulator-5554` (1080×2400 px, portrait,
420 dpi) on 12 Dec 2026 (Asia/Baghdad). None is a mockup. The artifact is
`app/build/outputs/apk/libre/release/app-libre-release.apk`,
SHA-256 `4A86ACB6AFD3EC3AF2651B37AC014A807130A8D3973B632C2C9BD5AE11CD6190` (163,288,538 B).

Every frame is a raw emulator capture (`adb shell screencap -p`), full portrait resolution,
no crops and no edits. The UI is Arabic RTL except `08`, which is English LTR captured after
switching the in-app language with the app's own picker (and switching it back afterwards). No
test IME was used: the Arabic prompt in `02` came from the app's own suggestion chip. No
keyboard, snackbar, pointer or automation overlay is in any frame; the status bar and the
bottom navigation are the emulator's real ones. Numeric values are Latin digits, per the app's
digit policy.

Three frames need their acquisition stated (no number in them is fabricated):

- `04-background-download.png` — a **live transfer**, captured while it was running and
  advancing: SmolVLM 500M Instruct at 4% · 20 MB of 437 MB · 3.3 MB/s · ~3 min left, with
  pause/cancel controls and the one-download-at-a-time policy. The transfer was started from
  the catalogue for the capture and **cancelled afterwards without completing**; the frame is
  Library → Downloads during the real download. The same transfer also ran its
  foreground-service notification; the in-app screen was shipped because it shows speed and ETA
  and stays Arabic.
- `07-dictation-ar.png` — no Whisper model is installed, so **no live dictation meter exists and
  none is shown**. The frame shows the app's microphone-permission rationale (title
  «إذن الميكروفون», body «يبقى الصوت على جهازك ولا يُرسل إلى أي خادم», buttons «ليس الآن» /
  «السماح») over the chat home after the RECORD_AUDIO permission was revoked for the capture.
  Dismissing it produces the honest denial strip with «فتح الإعدادات»; that strip is the
  fallback, not a faked recording state.
- `02-chat-answer-ar.png` — the answer text is the model's own output, shown as generated: the
  suggestion question «ما الفرق بين القياس والاستنباط في أصول الفقه؟» answered on-device by
  LFM2.5 350M Instruct, with the app's meter reading 68 tokens · 0.6 tok/s · prep 12.3 s.

The frames that carry the version number show 2.2.9: `06` has About open behind the licences
sheet (version row 2.2.9, GitHub (APK) channel, 29 components), and `08` has About Sirrak
reading 2.2.9. `03` shows the two installed models only (LFM2.5 350M Instruct, 229 MB, and
Qwen2.5 0.5B Instruct, 491 MB); no «لن يعمل» verdict card is in frame. `05` shows the
on-device network log with the count this install had recorded at capture time (4 requests),
AI-output reports at 0, and the four user-started network features in the note.

| File | Screen | Use |
| --- | --- | --- |
| `01-home-ar.png` | Arabic RTL home / new chat: the LFM2.5 350M Instruct model chip («جاهز على الجهاز»), the on-device promise and the four suggestion chips | phone 1 |
| `02-chat-answer-ar.png` | Arabic RTL chat: an on-device answer from LFM2.5 350M Instruct, answer actions, token meter and speed — see the acquisition note above | phone 2 |
| `03-model-manager-ar.png` | Library → Models: the engine card (LFM2.5 350M Instruct, ready on device, 229 MB), the import-GGUF row, the two installed model cards and the «للتنزيل» catalogue header | phone 3 |
| `04-background-download.png` | Library → Downloads with a real running download (SmolVLM 500M Instruct, 4%, speed and ETA), pause/cancel actions and the queue policy — see the acquisition note above | phone 4 |
| `05-privacy-ar.png` | Privacy & data: offline-only switch, on-device network log (4 requests), AI-output reports (0), the policy and security-disclosure links, and the note naming the user-started network features | phone 5 |
| `06-licences-ar.png` | Licences and credits sheet over About: version 2.2.9, GitHub (APK) channel, 29 components, bundled Apache-2.0 entries and offline licence texts | phone 6 |
| `07-dictation-ar.png` | The dictation microphone rationale on the chat home without a Whisper model (no meter, no fake recording) — see the acquisition note above | phone 7 |
| `08-settings-en.png` | English LTR settings root with the six doors and their live summaries; About Sirrak reads 2.2.9, and the language section is collapsed | phone 8 |

Current digests of the store originals (1080×2400):

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| `01-home-ar.png` | 226,634 | `95A99F10CF750614E673190A55576CC541750583C9E4B9E6E3AB1A609CABE790` |
| `02-chat-answer-ar.png` | 207,741 | `17807592D4E65F23C26B8AD9707E81E08F03E5CC128C38B2FA55F5BCBFCA2F5C` |
| `03-model-manager-ar.png` | 195,330 | `4CA6EF48AE04D09D994372F324C5FA55EB0DFF1584E9391B1F372BED7F1FDD3B` |
| `04-background-download.png` | 183,191 | `F42AAADA832F43AC02B5CECB554472A3F3B01F0D462CE2DD3E6CE06E719157B7` |
| `05-privacy-ar.png` | 149,903 | `49C3EDB7A2E6562244AE462B9F2D021574249EFBFE0E06B416334E6D639CF5C3` |
| `06-licences-ar.png` | 202,574 | `1117CCA8D68CB5F261E729C4F52827B7DF5E70647AC788DF4C477D17F2188D88` |
| `07-dictation-ar.png` | 184,322 | `F7497EC8A24E1D38FE3121C124E7283417DA215CD58FE8F6E9382E32D7D6AF98` |
| `08-settings-en.png` | 142,904 | `2118CD6B44AAF633CB21AA6F826323D03E1189A9A3FFBFD4CD8D9C16D7C85DFB` |

For Play: upload phone screenshots in this order, Arabic locale first. The feature graphic and icon
are ready in `store/graphics/` (generated from `brand.json`, hashes in `manifest.json`,
documented in `store/graphics/README.md`).

## Site copies

The public website publishes 720x1280 captures, not the 1080x2400 Play originals. Those copies are
committed under `website/assets/screenshots/` and regenerated from this directory with
`pwsh -File scripts/refresh-site-screenshots.ps1` (Windows, GDI+), then `scripts/build-site.ps1`
copies them verbatim. Refresh both folders together whenever a screenshot is replaced.
