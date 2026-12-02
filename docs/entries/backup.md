# Backup v1 (catalog + file blobs)

Drive `appDataFolder` layout:

- `tijori-backup-meta.json`: plaintext KDF params, salt and passphrase verifier (unchanged).
- `tijori-catalog.tbk`: one encrypted JSON (persons, categories, folders, entries with their file lists, `v = 1`), AAD `catalog-v1`, appProperties `{kind: catalog}`.
- `file-<fileId>.tbk`: encrypted header `{v, fileId, entryId, label, mimeType, sizeBytes}` then the file bytes, AAD = fileId, appProperties `{kind: file, fileId}`.

Sync order: unsynced file blobs, then the catalog if `CatalogDirtyFlag` is dirty, then pending remote deletions (`syncPendingDeletions`, called separately). The flag is cleared before the catalog is built and re-set if the upload fails, so a change made during an upload is never lost. The catalog is uploaded first and older copies removed afterwards (the Drive client has no update call). Creating/unlocking a backup and `disconnect()` mark the catalog dirty so the next sync republishes it.

Restore: decode the catalog (version, referential integrity, file order by position, 1..20 files), insert missing persons/categories/folders by id (local wins), then every entry not present locally together with its file blobs (AAD and header verified, re-encrypted with the device key). An entry whose blob fails is skipped and counted; nothing partial is left in the vault.

## Limitations

- Restored entries get `createdAt`/`updatedAt` = restore time, and the reminder threshold is reset (the entry repository sets these on create).
- Entries that already exist locally are left untouched, including their files. Deletions and edits made on another device are not propagated (single-writer assumption).
- Metadata-only edits re-upload only the catalog.

## UNVERIFIED

Google sign-in is blocked, so no Drive call (upload, resume, deletion, restore) has been exercised against real Drive. Only the catalog codec is unit tested (`CatalogCodecTest`). No names or titles are logged.
