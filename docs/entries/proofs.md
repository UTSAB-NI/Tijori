# Library proofs (T0)

Evidence comes from the downloaded artifacts in the Gradle cache (AAR/JAR contents read with `javap -c -p -constants` and `strings`) and from the Room 2.8.5 runtime sources JAR. Nothing was run on a device. Verdicts are "established" (read directly in the artifacts) or "not established".

Artifacts: `net.zetetic:sqlcipher-android:4.21.0` (AAR), `androidx.room:room-runtime-android:2.8.5` (`-sources.jar`), `androidx.room:room-compiler:2.8.5` (JAR), `com.google.android.gms:play-services-mlkit-document-scanner:16.0.0` (AAR).

## P1 (a): is `System.loadLibrary("sqlcipher")` required, and where?

Verdict: ESTABLISHED. The app must call it itself, before the first SQLCipher use.

- No class in `sqlcipher-android-4.21.0.aar` `classes.jar` contains a `System.loadLibrary` call or the string `loadLibrary` (searched every class). `SQLiteDatabase.<clinit>`, `SQLiteConnection`, `SupportOpenHelperFactory` and `SupportHelper` do not load it.
- The classes declare many `private static native` methods (for example `SQLiteConnection.nativeOpen`, `nativeKey`, `nativeReKey`, `nativePrepareStatement`), and `jni/<abi>/libsqlcipher.so` exports `JNI_OnLoad` (natives are registered there). Without a load, the first native call throws `UnsatisfiedLinkError`.
- Placement for T2: call `System.loadLibrary("sqlcipher")` once, before constructing `SupportOpenHelperFactory` and before Room opens the database (the factory constructor does not touch native code, but the helper opens the file on first DAO use). Put it in the code that builds the database (the Hilt `DatabaseModule` provider, in a one-shot guarded initializer), not in `Application.onCreate` alone, so instrumented tests that build the database directly also load it.

## P1 (b): does Room 2.8.5 enable `PRAGMA foreign_keys` on a SQLCipher helper?

Verdict: ESTABLISHED. The Room runtime does not do it; the Room KSP-generated code does, per database, and it also runs through a custom `SupportSQLiteOpenHelper.Factory`. SQLCipher does not enable it by default.

- Room runtime (sources JAR): no `PRAGMA foreign_keys` anywhere. The only foreign-key pragmas are `foreign_key_check` (`util/DBUtil.kt`) and `PRAGMA defer_foreign_keys = TRUE` (`RoomDatabase.android.kt`, `performClear`). `RoomOpenHelper.onConfigure` is an empty override; `RoomConnectionManager.android.kt` `SupportOpenHelperCallback.onOpen` forwards to the generated open delegate.
- Room compiler (`room-compiler-2.8.5.jar`): `androidx/room/writer/OpenDelegateWriter.class` emits `connection.execSQL("PRAGMA foreign_keys = ON")` in the generated `onOpen` when `Database.getEnableForeignKeys()` is true (the schema has entities with `@ForeignKey`). The vault schema has foreign keys, so the generated `onOpen` will issue it. Because it is in `onOpen` it runs on the connection the helper opened.
- SQLCipher side: `SQLiteDatabaseConfiguration.foreignKeyConstraintsEnabled` defaults to false (plain field), and `SQLiteConnection.setForeignKeyModeFromConfiguration` only applies it when `SQLiteDatabase.setForeignKeyConstraintsEnabled(true)` was called. Nothing in `SupportHelper` calls it.
- Caveat (not established): which delegate path Room 2.8.5 takes with a custom factory was read from `RoomConnectionManager` only; the pragma is part of the generated `onOpen` in both. SQLCipher uses a connection pool, so the pragma is per connection and must be applied on each; T2 must therefore assert it at runtime. T2 instrumented test: after open, `PRAGMA foreign_keys` returns 1 and deleting a referenced person/category row fails (RESTRICT).

## P1 (c): `SupportOpenHelperFactory` constructor and its parameters

Verdict: ESTABLISHED. Use `SupportOpenHelperFactory(byte[] password, SQLiteDatabaseHook hook, boolean enableWriteAheadLogging)`, or the single-argument form `SupportOpenHelperFactory(byte[])`.

- Fields set by the 4-argument constructor (`SupportOpenHelperFactory.class`): `password: byte[]`, `hook: SQLiteDatabaseHook`, `enableWriteAheadLogging: boolean`, `minimumSupportedVersion: int` (default `UNCHANGED = -1`). The 1-argument form delegates with `hook = null` and `enableWriteAheadLogging = false`; the 3-argument form delegates with `minimumSupportedVersion = -1`.
- Correction to the plan's assumption: the boolean is `enableWriteAheadLogging`, NOT "clear passphrase after open", and the int is `minimumSupportedVersion` (minimum database version), NOT PBKDF iterations. There is no passphrase-clearing or KDF-iteration parameter. Iterations and cipher settings are only changeable through a `SQLiteDatabaseHook` (SQL pragmas in `preKey`/`postKey`); leave the defaults (SQLCipher 4 defaults).
- The password `byte[]` is stored by reference in `SQLiteDatabaseConfiguration.password` and read again by `SQLiteConnection` every time a connection is opened (`nativeKey`), including extra pooled connections. No class calls `Arrays.fill`. So: pass a dedicated array, keep it for the life of the open database and do NOT zero it while the database may open another connection; zero it only when closing the database.
- Room's `setWriteAheadLoggingEnabled` is also forwarded by `SupportHelper`; keep the flag consistent with the Room `journalMode` (`RoomConnectionManager.init` calls `supportOpenHelper.setWriteAheadLoggingEnabled(...)`).

## P1 (d): R8 rules beyond SQLCipher's consumer file

Verdict: ESTABLISHED. No additional rules are needed.

- The AAR ships `proguard.txt` (consumer rules): `-keep,includedescriptorclasses class net.zetetic.database.** { *; }`, the same for interfaces, `-keepclasseswithmembernames class net.zetetic.database.** { native <methods>; }`, `-dontwarn net.zetetic.database.**`, `-keepattributes *Annotation*`.
- The app's release build (`app/build.gradle.kts`, `optimization { enable = true; packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**") }`) only optimizes the listed packages; `net.zetetic.**` is outside the package scope.
- Not verified: a release-build run with a smoke test on a device (not done; no device access). `lintDebug` and `assembleDebug` do not run R8.

## P2: where the document scanner writes page files, and can the app delete them?

Verdict: ESTABLISHED from the library; the runtime behavior itself was not exercised.

- The AAR (`classes.jar`, 590 classes, no native code, no permissions; only `GmsDocumentScanningDelegateActivity`, `exported=false`) is a thin client; scanning runs in Google Play services.
- `com.google.mlkit.vision.documentscanner.internal.zzh.zzd(Uri, String)`, called from the result handler `internal/zzg` with suffix `.jpg` for each page and `.pdf` for the PDF, copies the content the Play services returned into the app's own cache and returns `Uri.fromFile(file)`. The target is `new File(new File(context.getCacheDir(), "mlkit_docscan_ui_client"), "<SystemClock.elapsedRealtimeNanos()>" + ".jpg")`.
- So `Page.getImageUri()` is a `file://` URI into `<cacheDir>/mlkit_docscan_ui_client/<nanos>.jpg`, owned by the app's UID; the app can delete it (`File(uri.path).delete()`).
- The library never deletes those files: no `File.delete`/`deleteOnExit` call exists in any class. It only asks Play services to drop its own side cache (`zzh.zzc(sessionId)`, "Failed to cleanup GMS Core cache"). The copied files stay until the app removes them.
- Implementation for T10: after each page is read and encrypted into the vault, delete that page's file; on cancel/failure/lock and on app start, also delete everything under `cacheDir/mlkit_docscan_ui_client/` (covers process death mid-flow). Only delete files whose canonical path is inside that directory.
- Not established (user-verification item): the result `Uri` branch only copies when `Context.getPackageName()` is not `com.google.android.gms` and the scheme is `content`; if Play services returned a different scheme the code returns null/logs "Failed to save file to local". Confirm on a device with a real scan that pages appear under `cache/mlkit_docscan_ui_client/` (`adb shell run-as` listing) and that they are gone after import. Also unverified: whether the `.pdf` file is ever produced (the plan uses `RESULT_FORMAT_JPEG`, so only pages are used).
