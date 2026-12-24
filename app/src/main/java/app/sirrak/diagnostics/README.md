# Diagnostics (1.9 A-4)

The local support report (docs/59 §5 A-4). One tap in Settings → التشخيص builds a bounded JSON
report and hands it to the system share sheet; the app never sends it and holds no network path.

- `DiagnosticsSchema` — the whole vocabulary. Only `app_start`, `process_exit`,
  `uncaught_exception`, `save_failed` (which store, which exception class) and `engine_exit` (one reason
  code) exist, each with an exact field list. A prompt, chat, document, path or token
  has no field here, and an unknown code/field is dropped on write **and** on read.
- `DiagnosticsLog` — a bounded ring (200 events / 32,000 chars) persisted as one small text file;
  a crash handler can call it (it never throws) and the oldest entries are trimmed first.
- `DiagnosticsReport` — the report DTO and its builder; it drops the oldest events until the encoded
  report fits 64,000 chars, so a share is never unbounded. The canary tests in
  `app/src/test/java/app/sirrak/diagnostics/DiagnosticsTest.kt` plant a prompt, a model path and a
  token in a log file and assert no report contains them, including when the file was written by hand.
- `AndroidDiagnosticsFacts` — device/thermal/battery facts plus `ApplicationExitInfo` reasons
  (API 30+; older devices say "not available" rather than "none"). Model identity is quantisation and
  a whole-MB size bucket, never a file name or path.
- `DiagnosticsService` — records `app_start`/`uncaught_exception` and builds a report; the plugin
  and page only format it.

The report is evidence for the founder's support-time ceiling, not telemetry: nothing is collected or
transmitted unless the user picks a share target.
