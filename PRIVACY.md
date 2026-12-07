# Tijori Privacy Policy

_Last updated: 7 December 2026_

Tijori is an Android app that stores your documents in an encrypted vault on your phone. This page explains
what the app does with your information. In short: your documents stay on your device, and the developer
never receives them.

## What Tijori stores

Documents you add (images and PDFs), their titles, dates, notes, amounts, people, categories and folders.
All of it is stored on your device in an encrypted database and encrypted files. The encryption key is kept
in the Android Keystore. Tijori has no server of its own.

## Backup to Google Drive (optional)

If you turn on backup, you sign in with your Google account. Tijori asks only for access to its own hidden
**app data folder** in your Google Drive (the `drive.appdata` permission). It cannot see your other Drive files.

Your documents and details are encrypted on your phone with a passphrase that only you know **before** they
are uploaded. The developer cannot read your backup and cannot recover your passphrase. If you forget it, the
backup cannot be restored. You can stop using backup at any time, and you can delete the backup data from your
Google account's Drive settings.

## Reading text from documents

When you scan or import a document, Tijori can suggest dates and numbers using Google ML Kit text recognition.
This runs **on your device**. The text it recognises is not stored, not logged and not sent anywhere.

## Sharing and downloading

When you share or download a copy of a document, that copy is **not encrypted** and leaves the protection of
the app. You can add a watermark and remove file details first. What you do with the copy is up to you.

## What Tijori does not do

- No analytics, advertising or tracking.
- No sale or sharing of your data with third parties.
- No account with the developer. Google sign-in is used only for the optional Drive backup.

## Permissions

- **Camera / document scanner**: to scan documents.
- **Notifications**: for expiry reminders.
- **Internet**: only for the optional Google Drive backup.

## Deleting your data

Deleting a document removes it from the vault. Uninstalling the app removes all local data. Backups in your
Google Drive stay until you delete them there.

## Changes and contact

If this policy changes, the updated version will be published at this address. Questions can be sent through
the project's issue tracker: https://github.com/UTSAB-NI/Tijori/issues
