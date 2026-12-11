# Local backup and restore (1.9 A-7)

One file the user creates, keeps and restores: chats, their attachments, the Library shelf, the
document index and the main settings. The format is plain ZIP so a user can open it with any archive
tool and see what it holds.

## Where it lives

- `BackupFormat` / `BackupArchive` — Android-free format, writer and verified reader.
- `AndroidBackupService` — the real directories, the SAF document, the curated settings.
- `BackupPlugin` — the Settings door (`settings.backup`) and the compact page UI.

## What a backup contains

| Area | Files |
|---|---|
| Chats | `conversations/<id>.json` and `conversations/index.json` |
| Attachments | `attachments/<conversationId>/<file>` |
| Library shelf | `media/index.json`, `media/files/*` |
| Document index | `rag/documents/*`, `rag/embedding/*`, `rag/single-copy-migration.json` |
| Settings | `model_settings.json` (generation defaults) plus the curated settings in the manifest |

The archive layout is `manifest.json` first, then every file under `data/`. The manifest records the
schema version, creation time, app version, package name, the curated settings, and for every entry
its exact path, size and SHA-256. `BackupFormat.ALLOWED_ROOTS` is the only whitelist; writer and
reader both use it.

## What it never contains

Model weights, voice packs, the embedding bundle, the diagnostics ring, caches, the model-identity
key file and other app-internal state. Excluding weights and voice packs is a licence rule (docs/59
§4.7), not a storage optimisation: a backup may not make Sirrak a redistributor of Llama/Gemma or
voice files. The Settings copy says which categories are excluded.

## Restore semantics

1. The chosen document is copied into the private cache (the ZIP reader needs random access, a SAF
   stream does not give it).
2. `BackupArchive.restore` validates the manifest: schema version, package name, current-or-older
   app version, path whitelist, per-entry and total limits, well-formed hashes.
3. Every entry is extracted into a staging directory while its size and SHA-256 are verified. A
   mismatch, a missing entry or a truncated stream leaves the app untouched.
4. 2.2.4: the move is journaled. Each existing target is renamed into a rollback directory before its
   replacement is renamed in; if any later entry cannot be written, every journaled original is put
   back before the failure is reported, so the page can say the previous data is back. An entry with
   the same path replaces the current file; an entry not in the backup is left alone (the restore adds
   history, it does not silently delete what is already there). Free space is preflighted first (the
   archive plus 32 MiB), because a move that cannot finish is exactly how a half-restore used to
   happen.
5. Curated settings are applied through the same `SettingsService`/store setters the Settings page
   uses, so a removed theme pack or an unknown language id resolves to a valid state. A backup with
   no settings applies nothing.
6. The page tells the user to close Sirrak and open it again. The conversation, library and RAG
   stores load in their constructors, so a process restart is the honest way to make every screen
   read the restored files; the app closes itself on the user's tap.

## Bounds and typed refusals

- `MAX_ENTRIES` 20,000; `MAX_TOTAL_BYTES` 512 MiB; `MAX_ENTRY_BYTES` 256 MiB.
- `BackupFailure`: `NOT_A_BACKUP`, `NEWER_APP`, `UNSAFE_ENTRY`, `TOO_LARGE`,
  `HASH_MISMATCH`, `WRITE_FAILED`, plus the 2.2.4 restore codes `STORAGE_LOW`,
  `RESTORE_WRITE_FAILED` (journal replayed, previous data back) and `RESTORE_ROLLBACK_FAILED`
  (the journal could not be replayed — the only sentence that does not promise an untouched app).

## Tests

`app/src/test/java/app/sirrak/backup/BackupArchiveTest.kt` uses real files and the real ZIP reader:
round-trip across all allowed areas, newer-app refusal, foreign-package refusal, whitelist and
duplicate-path refusal, oversized-entry refusal, tampered-byte refusal with an untouched
destination, traversal-path refusal, non-ZIP refusal, empty-history round-trip, the journaled rollback when a
later file cannot be written, the free-space margin and the size format.
Device behaviour (SAF pickers, settings application, the close/reopen) is in docs/60.
