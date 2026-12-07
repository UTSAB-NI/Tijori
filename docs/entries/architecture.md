# Entries architecture (integrated app)

## Model

- Person (`isMe` always present as `person_me`), Category (name, icon, colour, `keepsOne`, `hidden`; six defaults that are editable and hideable but not deletable, "Other" is the fallback and not hideable), Folder (one level, a subject; deleting it leaves entries folderless).
- Entry: title (1..80), owner, category, optional folder, optional document and expiry date (epoch days), note (<= 2000), pinned, archived, `lastReminderThreshold`, and 1..20 ordered files with optional labels. Limits: 25 MB per file, 150 MB per entry.
- Storage: SQLCipher-encrypted Room database `vault.db` (version 1, schema in `app/schemas/com.mjolnir.tijori.data.vault.VaultDatabase/1.json`). The 32-byte key is generated once, wrapped with the Keystore AEAD and kept in `tijori_db_key`. File bytes stay in `filesDir/vault/<fileId>.enc` (+ `<fileId>.thumb`), encrypted with the Tink streaming AEAD (AAD = file id, thumbnails `thumb:<fileId>`). Deletes remove database rows first, vault files afterwards.
- Soft single rule: for a `keepsOne` category, creating a NEW entry for an owner who already has a non-archived one offers to archive the old one. Editing never prompts.

## Navigation

`HomeRoute` (category tiles, Pinned/Expiring soon strips, flat search), `CategoryRoute(categoryId)` (owners with documents in the category, always shown), `OwnerRoute(categoryId, ownerId)` (documents, folder chips, Archived toggle), `AddRoute(categoryId?, ownerId?)` (editor, new; the optional ids preset a new entry, a hidden or unknown category falls back to the default), `EntryDetailRoute(entryId)`, `EditEntryRoute(entryId)`, `SettingsRoute`, `CategoriesRoute`, `PeopleRoute`, `FoldersRoute`, `ChangePinRoute`, `AuthRoute`. Both nav entry decorators are kept, so the editor and detail ViewModels are scoped to their back stack entry; popping an entry (or the lock removing the UI tree) clears them, and the editor ViewModel wipes its staged files in `onCleared`.

## Backup layout

See `backup.md` (catalog `tijori-catalog.tbk` + `file-<fileId>.tbk` blobs, meta file unchanged). Restore adds what is missing, local data wins.

## Reminder policy

Thresholds 30, 7 and 0 days. A daily worker (about 09:00 local) posts ONE summary notification with a count only (channel `expiry_reminders`, lock-screen visibility private with a generic public version). An entry notifies when its candidate threshold is smaller than `lastReminderThreshold`; changing the expiry date resets it. Notification permission is requested in context (editor, Settings switch); denial leaves "Expiring soon" on Home working.

## Lock pause

`AppLockManager.beginExternalFlow()` / `endExternalFlow()` bracket the scanner and file picker only. The pause is in memory, never persisted, reset on process death and capped at 180 000 ms (`LockGrace`). Everything else about locking (instant lock, `FLAG_SECURE`, temp wipe on lock/start) is unchanged. Locking clears the thumbnail cache.

## From scratch / legacy cleanup

There is no migration. `LegacyDataCleaner` runs from `TijoriApp.attachBaseContext`, i.e. before Hilt creates any singleton, so it cannot race the new database or a cached preference. When the `tijori_generation` preference is below 2 it: deletes `tijori.db` (and `vault.db`, with their -wal/-shm/-journal files), deletes every file in `filesDir/vault`, clears `tijori_backup` (the old backup key), `tijori_catalog` (dirty flag) and the last-sync status in `tijori_sync` (the auto/Wi-Fi settings are kept), then stores generation 2. PIN, lock, security, account and Google preferences are untouched. Old-format backup blobs already on Drive are not read or deleted by the new code; the user must set up a backup again.

## Debug seeder

`DebugSeedReceiver` (debug source set only, absent from release): `adb shell am broadcast -a com.mjolnir.tijori.debug.SEED -p com.mjolnir.tijori --ei count 60 --ei pdfPages 3 [--ez clear true]`. Creates `Seed NN` entries with 1-3 JPEG/PDF files through the repositories; `clear` deletes `Seed ` entries and their vault files.

## Known limitations

- Backup/restore is unverified against real Drive (Google sign-in blocked); only the catalog codec is unit tested.
- Deletions and edits made on another device are not propagated (single-writer assumption).
- PDF export rasterizes PDF pages (text becomes an image) and caps at 40 pages.
- Scanner page cleanup depends on library behavior recorded in `proofs.md` (P2).
- Instrumented tests compile but were not run in this slice (no emulator).
- Old-format Drive backups are orphaned, not converted.
