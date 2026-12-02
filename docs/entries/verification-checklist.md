# Device verification checklist (PENDING: user verification)

The first run of the new build discards old vault data. The user supplies the PIN.

- [ ] **Encryption:** on a debug build `adb shell run-as com.mjolnir.tijori head -c 16 databases/vault.db | xxd` does not show `SQLite format 3`; `strings` on the file shows no entry title. `tijori.db` no longer exists.
- [ ] **People/categories/folders:** create a person, a category with icon and colour, a folder; try deleting a protected default, a non-empty category (blocked, then "move all to ..."), a person who owns entries.
- [ ] **Entries:** create a License entry with Front and Back from the scanner and from the picker; open it and swipe between the files; edit it (reorder, relabel, add, remove); create a second License for the same owner and see the archive offer; Archived filter; pin it and open it from the Home strip.
- [ ] **Reminders:** set an expiry within 7 days; "Expiring soon" lists it; deny and grant the notification permission; the summary notification text shows only a count (adjust the device clock or wait for the daily run).
- [ ] **Export/share:** export an entry as one PDF, open the shared file, front and back are on separate pages and a PDF file's pages were rasterized.
- [ ] **Lock:** background the app for > 30 s while NOT in the scanner/picker (locks); keep the scanner open ~60 s (does not lock on return); keep it open > 3 minutes (locks on return).
- [ ] **Navigation:** Settings -> Categories / People / Folders open and go back; editing an entry from detail returns to detail; locking while in the editor discards staged files.
- [ ] **Upgrade:** installing over the old version keeps the PIN and lock settings, empties the vault, and Home shows the empty state.
- [ ] **Backup/restore:** UNVERIFIED while Google sign-in is blocked.
