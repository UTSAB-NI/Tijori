# Entries, categories, people, folders and reminders: delivery summary

Delivered as one integrated candidate on branch `ui-modernization` (base `ccb10bc`, 35+ commits, nothing pushed).
Plan: tracked work items T0-T15 (see `docs/entries/architecture.md` for the design, `verification-checklist.md` for device checks).

## Automated gates at the final head (all run through the gradle-run wrapper)
`:app:assembleDebug :app:lintDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest :app:assembleRelease` -> BUILD SUCCESSFUL.
- Lint: 0 errors, 28 warnings (UseKtx 20, GradleDependency 4, NewerVersionAvailable 2, AndroidGradlePluginVersion 1, ExportedReceiver 1): same rule set as the base.
- Unit tests: all pass (132 at the first full gate; a few more were added by the repair rounds).
- Static greps: no old-stack symbols, no migrations, no raw animation specs outside `ui/motion`, no raw colours outside `ui/theme` (except the documented PDF-page white), no logging of data in data/reminders/security/sync/ui.
- Protected files unchanged vs base: AppRoot, MainActivity, PinStore, SecureFileStore, KeystoreHelper, BackupCrypto, SecurityPrefs. AppLockManager changed only by: the capped external-flow pause (180 000 ms, memory only), removal of the old thumbnail loader, and the scanner-cache sweep.
- Independent reviews: two rounds by fresh read-only reviewers; all blocker/major findings were repaired (save-then-back data-loss race, file edits during save, PDF export memory budget, reminder races, scheduler drift, explicit deletes, notification icon, scanner cache sweep).

## NOT verified (needs a device or emulator)
Nothing has run on a device or emulator. In particular: `VaultDatabaseTest` (compiled, never run), SQLCipher header on disk, foreign-key enforcement on pooled connections, scanner behaviour and page cleanup, lock pause behaviour, notification rendering and the 09:00 schedule, exported PDF appearance, all visual layouts and transitions, Drive backup/restore (Google sign-in still blocked).

## Accepted deviations and known limitations
- Entry detail switches files with tabs, not a swipe pager (a pager pre-composes neighbours and would keep several decrypted files in memory).
- Legacy cleanup runs in `TijoriApp.attachBaseContext` (before Hilt) so the new database cannot be built before the wipe; first run of this build discards old vault data (PIN/lock/account kept).
- PDF export rasterizes PDF pages and is bounded by a 40-page cap and a 40M-pixel budget (about 18 full PDF pages).
- Restored entries get restore-time created/updated dates; restore can create duplicate names across devices; Drive blob orphan possible if an entry is deleted during upload; "Expiring soon" date is computed when Home opens.
- A missing DB key with an existing database crashes loudly (no silent second database).
- Denying the notification permission leaves reminders switched on; Settings shows a "blocked" row.
