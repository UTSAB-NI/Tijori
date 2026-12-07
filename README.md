<div align="center">

# 🔐 Tijori

**Your documents, locked in a vault that lives only on your phone.**

Licences, citizenship, vehicle papers, insurance, medical and financial records: scanned, organised,
read automatically and backed up, all encrypted.

![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Encryption](https://img.shields.io/badge/Database-SQLCipher-1f6feb)
![Status](https://img.shields.io/badge/status-in%20development-orange)

</div>

---

## 📥 Download

Tijori is not on the Play Store, so install it from the APK:

1. Open the **[latest release](https://github.com/UTSAB-NI/Tijori/releases/latest)** on your phone and download `app-release.apk`.
2. Open the file. Android will ask you to allow installs from your browser or file manager; allow it for this install.
3. Open Tijori and set a PIN.

**Drive backup:** when you sign in with Google for the first time you may see *"Google hasn't verified this app"*.
That is expected for an app outside the Play Store. Tap **Advanced → Go to Tijori**. The app only asks for its own
hidden app data folder in your Drive and cannot see your other files. Backups are encrypted with a passphrase
that only you know, so keep it safe: if you lose it, the backup cannot be restored.

---

## ✨ Features

### 🗂️ Organise your way
- 📁 **Categories, people and folders.** Home shows cards per category or per person. Reorder them, and
  empty ones are hidden. A category can skip the folder step.
- 📄 **Multi-file entries.** Images and PDFs with labels such as *Front*, *Back*, *Page 2*.
- 🖼️ **Gallery view** with thumbnails, pinch zoom, side-by-side compare, rotate and crop.
- 🧩 **Smart fields per category.** For example licence number, blood group and category for a licence, or the
  certificate number for a citizenship document. Editable per category.
- 🏷️ **Automatic names** from a prefix per category or folder, with a `{date}` token.
- 💰 **Amounts and totals** for recurring bills such as bike servicing, plus monthly folder reminders.
- 🔎 **Search**, a **by-person** view and **pinned** documents for one-tap access.

### 📷 Add and read documents
- 🧾 **Scan** with the on-device document scanner, or **import** images and PDFs.
- 🔤 **On-device text reading** (English and Devanagari) suggests dates, numbers and field values.
  You tap to apply each suggestion; nothing is filled in behind your back.
- 🇳🇵 **Nepali dates.** Bikram Sambat dates (BS 2000–2090) and Nepali digits are converted to normal dates.

### 🛡️ Built to be private
- 🔒 **Encrypted everywhere:** SQLCipher database with a Keystore-protected key, encrypted files and thumbnails.
- ⚡ **Instant lock** and blocked screenshots (`FLAG_SECURE`).
- ⏰ **Expiry reminders** as local notifications, with *expired* and *expiring soon* kept separate.
- 📤 **Share or download safely:** optional watermark (who it is for, and why) and file details stripped.
  Downloads go to `Downloads/Tijori`.
- ☁️ **Encrypted Drive backup and restore** into your own app data folder, protected by a passphrase only you know.

### 🎨 Look and feel
- 🌗 Dark "luxe vault" theme that follows the system light or dark mode, with accent colours and true black.
- 👆 Full-screen viewer with real swipe between pages.

---

## 🚀 Getting started

**You need:** Android Studio with a recent JDK and Android SDK platform 37. The app runs on Android 8.0 (API 26) and up.

```sh
./gradlew :app:assembleDebug          # debug APK in app/build/outputs/apk/debug/
./gradlew :app:testDebugUnitTest      # unit tests
./gradlew :app:lintDebug              # lint
```

Install on a connected phone and keep its data:

```sh
adb install -r --user 0 app/build/outputs/apk/debug/app-debug.apk
```

### ☁️ Enable Drive backup (optional)

Backup needs a Google Cloud OAuth setup with the Drive API enabled. Put the web client ID in
`local.properties`, which is never committed:

```properties
GOOGLE_WEB_CLIENT_ID=your-web-client-id.apps.googleusercontent.com
```

Without it the app builds and runs, but sign-in and backup are turned off.

---

## 🧱 Tech stack

| Area | What it uses |
|---|---|
| UI | Kotlin, Jetpack Compose, Material 3, Navigation 3 |
| Data | Room + SQLCipher, schema exported and migrated per version |
| DI and work | Hilt, WorkManager |
| Reading documents | ML Kit document scanner and text recognition (Latin and Devanagari) |
| Backup | Google Drive REST, encrypted with a passphrase-derived key |

## 🗺️ Project layout

```
app/src/main/java/com/mjolnir/tijori/
├── data/       Room database and migrations, repositories, export, OCR, Drive backup
├── domain/     models and pure rules (names, fields, dates, reminders, text parsing)
├── security/   Keystore key, encrypted file store, app lock
└── ui/         screens (home, owner, detail, editor, organize, settings, backup) and theme
docs/           architecture, backup format and UI notes
```

## 📚 Documentation

- 🏗️ [Architecture](docs/entries/architecture.md)
- ☁️ [Backup format](docs/entries/backup.md)
- 🎨 [UI modernization notes](docs/ui-modernization/)

## 🔏 Privacy

No analytics and no tracking. Text reading runs on the device, and recognised text is never stored or logged.
Drive backup is optional and encrypted before it leaves the phone.

## 📌 Status

A personal project under active development. No licence has been chosen yet, so all rights are reserved.
