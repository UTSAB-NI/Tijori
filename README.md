# Tijori

An Android vault for important documents: licences, citizenship, vehicle papers, insurance, medical and
financial records. Everything is encrypted on the device, works offline, and can be backed up to your own
Google Drive with a passphrase only you know.

## Features

**Organise**
- Categories, people and one level of folders. Home shows cards per category or per person, reorderable;
  empty cards are hidden. A category can skip the folder step.
- Entries hold several files (images and PDFs), each with an optional label (Front, Back, Page 2).
  Gallery view with thumbnails, pinch zoom, compare, rotate and crop.
- Smart fields per category, for example licence number, blood group and category for a licence, or the
  certificate number for a citizenship document. Fields are editable per category.
- Automatic names from a prefix per category or folder, with a `{date}` token. Optional amount with totals,
  which suits recurring bills such as bike servicing. Monthly folder reminders.
- Search, a by-person view, pinned documents for quick access.

**Read documents**
- Scan with the on-device document scanner, or import images and PDFs.
- On-device text reading (ML Kit, English and Devanagari) suggests dates, numbers and field values. You tap
  to apply each suggestion; nothing is filled in automatically. Nepali (Bikram Sambat) dates are converted to
  normal dates (BS 2000-2090).

**Keep it safe**
- SQLCipher database with a Keystore-protected key, encrypted files and thumbnails, instant lock, and
  `FLAG_SECURE` screens.
- Expiry reminders as local notifications.
- Share or download a copy with an optional watermark ("who it is for, and why") and file details removed.
  Downloads go to `Downloads/Tijori` and are not encrypted once they leave the app.
- Encrypted Drive backup and restore (app data folder, passphrase based).

**Look and feel**
- Dark "luxe vault" theme, follows the system light or dark mode, accent colours and true black.
  Full-screen viewer with swipe between pages.

## Build

Requirements: Android Studio with a recent JDK, Android SDK platform 37. `minSdk` is 26.

```sh
./gradlew :app:assembleDebug          # debug APK in app/build/outputs/apk/debug/
./gradlew :app:testDebugUnitTest      # unit tests
./gradlew :app:lintDebug              # lint
```

Install in place on a connected phone, keeping its data:

```sh
adb install -r --user 0 app/build/outputs/apk/debug/app-debug.apk
```

### Google sign-in (for Drive backup)

Backup needs a Google Cloud OAuth setup and the Drive API enabled. Put the web client ID in
`local.properties`, which is not committed:

```properties
GOOGLE_WEB_CLIENT_ID=your-web-client-id.apps.googleusercontent.com
```

Without it the app builds and runs, but sign-in and backup are disabled.

## Tech stack

Kotlin, Jetpack Compose with Material 3 and Navigation 3, Hilt, Room with SQLCipher, WorkManager,
ML Kit (document scanner and text recognition), Google Drive REST for backup.

## Project layout

```
app/src/main/java/com/mjolnir/tijori/
  data/       Room database and migrations, repositories, export, OCR, Drive backup
  domain/     models and pure rules (names, fields, dates, reminders, text parsing)
  security/   Keystore key, encrypted file store, app lock
  ui/         screens (home, owner, detail, editor, organize, settings, backup) and theme
docs/         architecture, backup format and UI notes
```

The database schema is exported to `app/schemas/` and every version change has a tested migration.

## Documentation

- [Architecture](docs/entries/architecture.md)
- [Backup format](docs/entries/backup.md)
- [UI modernization notes](docs/ui-modernization/)

## Privacy

No analytics or tracking. Text reading runs on the device, and recognised text is never stored or logged.
Drive backup is optional and encrypted before it leaves the phone.

## Status

Personal project under active development. No licence has been chosen yet, so all rights are reserved.
