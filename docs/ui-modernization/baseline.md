# UI modernization baseline (T0)

Captured at the unchanged base `aa60084b4368a17358ea6b6b3ee4f071040385c3`, with only the T0 harness added
(`app/build.gradle.kts` report gate, `src/debug` seeder, `scripts/ui-perf/jank.sh`). No file under
`app/src/main/**` or any resource differs from the base. Later slices read this file and never modify it.

Reproduce the reports:

```
./gradlew :app:compileDebugKotlin --rerun -PcomposeReports=true
# -> app/build/compose_compiler/app-composables.txt, app-composables.csv, app-classes.txt, debug/app-module.json
```

Module metrics (`debug/app-module.json`): 160 composables (132 skippable, 160 restartable), strong skipping
enabled, 4 known-unstable arguments, 34 unknown-stability arguments, 86 classes (39 inferred stable,
39 inferred unstable, 8 uncertain), 191 lambdas all memoized.

Strong skipping is on, so the `skippable` CSV column is not informative (132 of 160 are marked skippable, so it does
not discriminate). The signal is the stability marker per parameter and per class.
Parameters printed without a `stable` or `unstable` prefix have a runtime or combined stability that the
report does not resolve; they are listed below as "unlabeled".

## (a) Compose compiler stability

### Composables with an `unstable` or unlabeled (non-`stable`) parameter

`@dynamic <expression>` defaulted `viewModel` parameters are omitted from the table (every screen has one,
all unlabeled).

| Screen / file | Composable | Parameter | Marker |
| --- | --- | --- | --- |
| detail/DocumentDetailScreen.kt | `ZoomableImage` | `bitmap: Bitmap` | `unstable` |
| detail/DocumentDetailScreen.kt | `MetadataBlock` | `doc: Document` | unlabeled (class `Document` is unstable) |
| detail/DocumentDetailScreen.kt | `PdfViewer` | `renderer: PdfPageRenderer` | unlabeled (class `PdfPageRenderer` is unstable) |
| home/HomeScreen.kt | `DocumentCard` | `doc: Document` | unlabeled (class `Document` is unstable) |
| home/HomeScreen.kt | `DocumentCard` | `loadThumbnail: suspend (Document) -> Bitmap?` | unlabeled |

Every other composable in `app-composables.txt` (AppRoot, AddDocumentScreen, AuthScreen, BackupSection,
PassphraseDialog, DocumentDetailScreen, MetaRow, HomeScreen, EmptyState, LockScreen, PinDots, Keypad, Key,
ForgotPinDialog, TijoriNavHost, ChangePinScreen, SettingsScreen, Header, SwitchRow, TijoriTheme) has only
`stable` parameters apart from the defaulted `viewModel`.

Compiler notes in `app-composables.log`: three "applier inference ... Type disagreement" lines
(`AuthScreen.kt:53`, `ChangePinScreen.kt:51`, `SettingsScreen.kt:57`), informational only.

### State and model class stability (`app-classes.txt`)

| Class | Stability | Cause |
| --- | --- | --- |
| `domain.model.Document` | **unstable** | `createdAt: Instant`, `updatedAt: Instant` are `unstable` (all other fields stable) |
| `ui.home.HomeUiState` | runtime, `Uncertain(List)` | `documents: List<Document>?`; the `List` interface is not provably immutable |
| `ui.backup.BackupUiState` | **unstable** | `consent: IntentSender?` |
| `ui.add.AddUiState` | **unstable** | `uri: Uri?` |
| `ui.detail.DetailUiState` (sealed) | `Loading`, `NotFound`, `Error` stable; `Image` **unstable** (`bitmap: Bitmap`); `Pdf` runtime (`PdfPageRenderer`, `Document`) | Bitmap, PdfPageRenderer (holds `PdfRenderer` and a lock) |
| `ui.settings.ChangePinUiState` | stable | |
| `ui.lock.LockUiState` | stable | |

Other unstable classes of interest: `PdfPageRenderer` (`lock: Any`, `renderer: PdfRenderer`),
`DetailEvent.Share` (`Uri`), all ViewModels (expected, not passed to composables as parameters other than
the defaulted `viewModel`).

## (b) Lint (`:app:lintDebug`)

Result: **0 errors, 24 warnings** (BUILD SUCCESSFUL; `app/build/reports/lint-results-debug.xml`).

| Rule | Count |
| --- | --- |
| `UseKtx` | 17 |
| `GradleDependency` | 3 |
| `NewerVersionAvailable` | 2 |
| `AndroidGradlePluginVersion` | 1 |
| `ExportedReceiver` | 1 (the T0 debug seeder, which is intentionally exported; not present in release) |

Excluding the harness-introduced `ExportedReceiver`, the base code has 0 errors and 23 warnings.
Release `lintVitalRelease` also passed during `:app:assembleRelease`.

## (c) `gfxinfo` jank (device)

**PENDING: measured by the user on the phone.** No numbers have been recorded here; none may be invented.

Prerequisites: debug build installed, phone reachable via `adb devices` (set `ANDROID_SERIAL` if more than
one device). Never uninstall the app or run `connected*AndroidTest` on the phone.

1. Seed data (works while the app is locked; no PIN needed):
   `adb shell am broadcast -a com.mjolnir.tijori.debug.SEED -p com.mjolnir.tijori --ez clear true --ei count 60 --ei pdfPages 30`
   Expect `Broadcast completed`. Seeded documents are named `Seed 01`..`Seed 60`, alternating JPEG and PDF.
   Remove them later with `--ez clear true --ei count 0`. `count` is capped at 500.
2. Home grid scroll (60 documents): unlock the app, stay on Home, scroll to the top, then run
   `scripts/ui-perf/jank.sh 10 up` and again `scripts/ui-perf/jank.sh 10 down`. Run the pair three times.
3. 30-page PDF fast scroll: open an even-numbered `Seed NN` document (PDF, 30 pages), wait for page 1 to
   render, then run `scripts/ui-perf/jank.sh 10 up` and `scripts/ui-perf/jank.sh 10 down`. Run it three times.
4. Record the median of the three runs per row. The script resets gfxinfo, performs the swipes and prints
   `Total frames rendered`, `Janky frames`, and the 50th/90th/95th/99th percentile frame times.

| Scenario | Runs | Total frames | Janky frames (%) | p50 ms | p90 ms | p95 ms | p99 ms |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Home grid, 60 docs, 10 swipes up/down | 3 | PENDING | PENDING | PENDING | PENDING | PENDING | PENDING |
| Detail, 30-page PDF, 10 swipes up/down | 3 | PENDING | PENDING | PENDING | PENDING | PENDING | PENDING |

## (d) Hypotheses H1 to H6

Verdicts use only static evidence (compiler reports and source). Runtime recomposition counts were not
collected, so magnitudes are not claimed.

| # | Verdict | Evidence |
| --- | --- | --- |
| H1 `Document` unstable, Home cards recompose on every Room re-emission | **Confirmed** (cause); magnitude not measured | `app-classes.txt`: `unstable class ...Document`, `unstable val createdAt: Instant`, `unstable val updatedAt: Instant`. `DocumentCard(doc: Document, ...)` has no `stable` marker in `app-composables.txt`. `DocRepositoryImpl.kt:27` rebuilds every `Document` with `rows.map { it.toDomain() }` on each emission, so instances differ and an unstable parameter is compared by instance identity under strong skipping. `HomeScreen.kt:136` keys items by id, so only the card bodies are affected. |
| H2 `viewModel::thumbnail` not memoized at the call site | **Not decidable from static reports (needs runtime recomposition counts)** | `HomeScreen.kt:137` passes `loadThumbnail = viewModel::thumbnail`. The reports list the parameter (`loadThumbnail: SuspendFunction1<Document, Bitmap?>`, unlabeled) but do not show call-site lambda or function-reference memoization. `app-module.json` reports 191 of 191 lambdas memoized, but this does not break out callable references. |
| H3 `ZoomableImage` reads scale/offset in composition | **Confirmed** | `DocumentDetailScreen.kt:202-204` state via `mutableFloatStateOf`; `:223` `.graphicsLayer(scaleX = scale, scaleY = scale, translationX = offsetX, translationY = offsetY)` is the value form, so each pinch/pan frame recomposes. `ZoomableImage(unstable bitmap: Bitmap, ...)` also has an unstable parameter. |
| H4 `PdfViewer` does main-thread `openPage` in composition, allocates list, no keys | **Confirmed** | `DocumentDetailScreen.kt:240` `remember(index) { renderer.aspectRatio(index) }`; `PdfPageRenderer.kt:21-23` `aspectRatio` is `synchronized(lock)` + `renderer.openPage(index)`, called during composition on the main thread. `:236` `itemsIndexed(List(renderer.pageCount) { it })` allocates a list and passes no `key`. |
| H5 `SettingsScreen` has six independent collectors | **Confirmed** (structure); recomposition cost not measured | `SettingsScreen.kt:46-51`: six `collectAsStateWithLifecycle` calls (`account`, `autoBackup`, `wifiOnly`, `biometric`, `lockTimeoutMs`, `blockScreenshots`). All are read in the single `SettingsScreen` composable, so any one changing recomposes that whole function; the report does not show per-row skipping inside it. |
| H6 `BackupUiState` and `AddUiState` unstable | **Confirmed** | `app-classes.txt`: `unstable class ...BackupUiState` (`unstable val consent: IntentSender?`) and `unstable class ...AddUiState` (`unstable val uri: Uri?`). |
