# UI modernization: summary and final verification (T13)

Tested commit: `ab1bee7df16a44995e90b654fb1ffeaf4442d23c` (branch `task/ui-t13-final`, integrated head of T0-T12).
Original base: `aa60084b4368a17358ea6b6b3ee4f071040385c3`. Base plus harness: `992d1e6c0dc45d6be9312673bbba67c9f273c8ac`.
No device check has been run by any implementer. Everything under "PENDING" and "UNVERIFIED" is unverified.

## (a) Per-screen before and after

Before = `baseline.md` (aa60084 plus harness). After = reports regenerated at the tested commit. "Device" columns are PENDING for every row.

| Screen | Before (compiler report) | After (compiler report) | Main change | Device |
| --- | --- | --- | --- | --- |
| Lock + PIN pad (T5) | all params stable | `PinPad`, `PinDots`, `Keypad` all stable; `Keypad` skips on digit entry (remembered lambdas) | shared `PinPad`, safe-drawing insets, TijoriMotion key/dot/shake/prompt motion | PENDING |
| Home (T6) | `DocumentCard(doc: Document)` unlabeled (unstable class), `loadThumbnail` unlabeled | `stable card: DocumentCardUi`; `loadThumbnail: SuspendFunction1<String, Bitmap?>` still unlabeled (function types are never labelled); `DocumentCard` restartable skippable; `HomeUiState` stable | card UI model formatted off-main, keyed grid, insets, animateItem, FAB expand/collapse | PENDING |
| Detail (T7) | `ZoomableImage(unstable bitmap: Bitmap)`, `PdfViewer(renderer)` unlabeled, `MetadataBlock(doc)` unlabeled | `ZoomableImage(bitmap: ImageBitmap)` not `unstable`; `PdfViewer(renderer, aspectRatios: List<Float>)` unlabeled (runtime); `MetadataBlock` removed | scale/offset read only in `graphicsLayer {}`; PDF aspect ratios computed once off-main; keyed pages; info sheet | PENDING |
| Add (T8) | `AddUiState` unstable (`Uri?`), screen params stable | `AddUiState` still unstable; children take primitives only, all new composables skippable with stable params | picker card, animated details, `contentWindowInsets = WindowInsets(0)` plus one `safeDrawing.only(Horizontal + Bottom)` padding outside `verticalScroll`, save progress | PENDING |
| Settings (T9) | six collectors in one composable | one collector, `SettingsUiState` stable (`account` runtime), `SettingsScreen` skippable | single `uiState`, shared Settings components, `refreshBackupReady()` on resume | PENDING |
| Change PIN (T10) | stable | stable; `ChangePinUiState` stable (`errorTick` added); `StepTitle`, `StatusLine` skippable | reuse `PinPad`, step transitions, fixed-height status line | PENDING |
| Account/Backup (T11) | stable params, `BackupUiState` unstable | `BackupUiState` still unstable (`consent: IntentSender?`); `BackupProgress` stable; all new composables skippable | header card, animated panel, determinate progress | UNVERIFIED: depends on Google sign-in (signed-in parts) |
| Navigation / shared elements (T12) | n/a | `documentSharedBounds` (not a composable) has `unstable key: Any` | Home card to Detail and FAB to Add shared bounds; fade-through entries | PENDING |

Module metrics: baseline 160 composables, 132 skippable, 4 known-unstable arguments, 86 classes. Now 238 composables, 193 skippable,
4 known-unstable arguments, 97 classes (5 marked stable, 46 inferred stable, 39 inferred unstable, 7 uncertain), 253 of 253 lambdas memoized.
Lint: baseline 24 warnings (0 errors); now 24 warnings (0 errors). Slice docs recorded 23 before the T0 `ExportedReceiver` entry was counted by the SARIF; final SARIF has 24.

## (b) Final verification results

Workflow id `607061785613be21bb16e034e87c8c92` (gradle-run wrapper), tested SHA `ab1bee7`, one command at a time.

| Check | Command (inner) | Exit | Result | Run |
| --- | --- | --- | --- | --- |
| Aggregate | `:app:assembleDebug :app:lintDebug :app:testDebugUnitTest :app:assembleRelease` | 0 | BUILD SUCCESSFUL in 1m 31s | 0001 |
| Compiler reports | `:app:compileDebugKotlin --rerun -PcomposeReports=true` | 0 | BUILD SUCCESSFUL in 8s; `app-composables.txt`, `app-classes.txt`, `debug/app-module.json` written | 0002 |

Lint (`lint-results-debug.sarif`): 24 results, 0 errors, 24 warnings (limit 24): `UseKtx` 17, `GradleDependency` 3, `NewerVersionAvailable` 2,
`AndroidGradlePluginVersion` 1, `ExportedReceiver` 1 (the debug-only seeder). Release `lintVitalRelease` ran inside `assembleRelease`.

Unit tests (JUnit XML, `testDebugUnitTest`): 7 tests, 0 failures, 0 errors, 0 skipped (`ExampleUnitTest` 1, `ui.format.DocFormatTest` 4, `ui.theme.ColorContrastTest` 2).

### Static invariants (run from the checkout; paths relative to `app/src/main/java/com/mjolnir/tijori`)

| Invariant | Output | Verdict |
| --- | --- | --- |
| duplicated helpers (`private fun formatSize`, `private fun DocCategory.label`, `replaceFirstChar`) | only `ui/format/DocFormat.kt:40: fun DocCategory.displayName(): String = name.lowercase().replaceFirstChar { it.uppercase() }` | expected single match |
| ad hoc `tween(`/`spring(`/`keyframes(` outside `ui/motion` | none | pass |
| composition-phase `graphicsLayer(scaleX\|scaleY\|translationX\|translationY\|alpha` | none | pass |
| raw `padding`/`spacedBy`/`Spacer` dp in `*Screen.kt`, `BackupSection.kt` | none | pass |
| raw colors outside `ui/theme` | `ui/detail/DocumentDetailScreen.kt:392: ... .background(Color.White)` | expected: documented PDF page paper |
| `ExitTransition.None` in `AppRoot.kt` | `33: else ContentTransform(EnterTransition.None, ExitTransition.None)` | matches (instant lock) |
| `FLAG_SECURE` in `MainActivity.kt` | lines 30 (comment), 34, 35 | matches |
| `DebugSeedReceiver` in release merged manifest | 0 | pass |
| `DebugSeedReceiver` in debug merged manifest | 1 | pass |
| `arrayOfNulls\|rememberSaveable` in `ui` | `navigation/TijoriNavHost.kt:11` import and `:53` use of `rememberSaveableStateHolderNavEntryDecorator()` (Navigation 3 decorator, not a `rememberSaveable` call); no `arrayOfNulls` | benign |

`@Immutable` / `@Stable` usage (no `@Stable` anywhere):

| Location | Type | Truthful? |
| --- | --- | --- |
| `ui/home/DocumentCardUi.kt:6` | `DocumentCardUi` (6 `val`s: Strings, Boolean) | Yes |
| `ui/home/HomeViewModel.kt:29` | `HomeUiState` (String, enum?, `List<DocumentCardUi>?`) | Yes in practice: the list is produced by `docs.map { it.toCardUi() }` (a fresh read-only list per emission) and never mutated afterwards |
| `ui/home/HomeScreen.kt:73` | private sealed `HomeBody` (`Grid(cards: List<DocumentCardUi>)`) | Yes: wraps the same never-mutated lists |
| `ui/theme/Spacing.kt:8` | `Spacing` (Dp values) | Yes |
| `ui/backup/BackupViewModel.kt:28` | `BackupProgress(label, done, total)` | Yes |
| `ui/settings/SettingsViewModel.kt:26` | `SettingsUiState` (primitives plus `UserAccount?`, a data class of `String`/`String?`) | Yes |

No annotated type holds a mutable collection that is mutated.

## Compiler-report comparison against baseline

Baseline non-`stable` parameters and their status now:

| Baseline composable / parameter | Baseline marker | Now |
| --- | --- | --- |
| `ZoomableImage(bitmap: Bitmap)` | `unstable` | `bitmap: ImageBitmap`, not marked `unstable` (runtime-checked), skippable |
| `MetadataBlock(doc: Document)` | unlabeled | composable removed (details sheet uses string rows) |
| `PdfViewer(renderer: PdfPageRenderer)` | unlabeled | still unlabeled (class unstable); plus `aspectRatios: List<Float>` unlabeled (runtime); skippable |
| `DocumentCard(doc: Document)` | unlabeled | now `stable card: DocumentCardUi` |
| `DocumentCard(loadThumbnail: suspend (Document) -> Bitmap?)` | unlabeled | `SuspendFunction1<String, Bitmap?>` still unlabeled by compiler design; card is skippable, instance remembered |

New `unstable` parameter on any composable: none. The only `unstable` parameter in `app-composables.txt` is `unstable key: Any` on
`ui.motion.documentSharedBounds` (line 242). That is a plain `Modifier` extension function, not a `@Composable`; it is neither restartable nor skippable,
so the marker has no skipping effect. New unlabeled (runtime) parameters: `PdfViewer.aspectRatios` and `PdfPage`'s `renderer` (same unstable `PdfPageRenderer` class, skippable under strong skipping).

Class stability (`app-classes.txt`):

| Class | Baseline | Now |
| --- | --- | --- |
| `Document` | unstable (`Instant`) | unstable (unchanged; domain model not modified; no longer passed to Home cards) |
| `HomeUiState` | runtime (`List`) | stable class (`documents` runtime) |
| `BackupUiState` | unstable (`consent`) | unstable (`consent: IntentSender?`; lead decision not to move it) |
| `AddUiState` | unstable (`uri`) | unstable (ViewModel file left unchanged; children get primitives) |
| `DetailUiState` | `Loading`/`NotFound`/`Error` stable; `Image` unstable; `Pdf` runtime | same: `Image` unstable (`Bitmap`), `Pdf` runtime (`Runtime(PdfPageRenderer),Runtime(Document)`), state holder only |
| `ChangePinUiState` | stable | stable |
| `LockUiState` | stable | stable |
| `SettingsUiState` | n/a | stable (`account` runtime) |
| `DocumentCardUi` | n/a | stable |
| `BackupProgress` | n/a | stable |

## Behavior-parity audit

`git diff --stat aa60084..HEAD -- app/src/main/java/com/mjolnir/tijori` filtered to `data/`, `domain/`, `security/`, `sync/`, `di/`: no files.
Outside `ui/` the only changes since aa60084 are the T0 harness (`app/build.gradle.kts`, `app/src/debug/AndroidManifest.xml`,
`app/src/debug/java/.../DebugSeedReceiver.kt`, `scripts/ui-perf/jank.sh`) and theme resources (`res/values{,-night}/colors.xml`, `themes.xml`).
Total: 50 files changed, 3317 insertions, 725 deletions (including these docs).

ViewModel and renderer changes (`ui/**/*ViewModel.kt` plus `PdfPageRenderer.kt`):

| File | Change | Why behavior is preserved |
| --- | --- | --- |
| `BackupViewModel.kt` | `BackupProgress(label, done, total)` replaces `String?`; the two `progress` assignments keep the same text and the same `total > 0` null condition | same label strings, same conditions; extra fields only feed a progress bar. Consent plumbing untouched |
| `ChangePinViewModel.kt` | `errorTick` added, incremented in the `PinResult.Wrong` branch | extra counter only drives shake and haptic; message and step unchanged |
| `HomeViewModel.kt` | maps `Document` to `DocumentCardUi` under `flowOn(Dispatchers.Default)`; `thumbnail(id)` looks up the latest emission's map; `HomeUiState.documents` type changed | query, debounce 300 ms, `flatMapLatest`, repository call unchanged. `documentsById` is set before each emission and `@Volatile`. Thumbnail returns null when the id is gone (before: the caller passed the object). Date uses `updatedAt` as before |
| `SettingsViewModel.kt` | one `combine` `uiState` replaces separate flows and the `backupReady` getter; `refreshBackupReady()` | setters unchanged; initial state computed synchronously; `backupReady` re-read on resume to match the old per-recomposition read |
| `DocumentDetailViewModel.kt` + `PdfPageRenderer.kt` | `openPdf` computes `aspectRatios()` once on IO; renderer closed if it throws | **Notable, not identical**: aspect ratios for every page are now read before the PDF is shown (previously per page, lazily, on the main thread). For very large PDFs the spinner may last longer; a page that cannot be opened now fails the whole load into the existing `Error` state (previously it would have thrown during composition). Same decrypt, temp-file and cleanup flow |

I found no regression in the audited code. The Detail load-time change is the one behavior difference to watch on the phone (see checklist).

## (c) Deviations from the plan recorded by the lead

- T0: the seeder uses a Hilt `@EntryPoint` instead of `@AndroidEntryPoint`; `pdfPages` is capped at 200. T0's device `gfxinfo` baseline was DEFERRED by user decision to a final A/B on the phone (see (e)).
- T3: documents why `LocalNavAnimatedContentScope` is read unguarded after the shared-scope null check.
- T5: the shake uses `TijoriMotion.fastSpatial()` steps (no tween spec exists); `PinPad` gained a `statusContent` slot; `ChangePinScreen.kt` got an import-only edit.
- T6: `loadThumbnail` cannot be labelled `stable` by the compiler (function types are never labelled), but the card is skippable and the instance is remembered.
- T8: had a repair commit (pure `ErrorText`, no persistent gaps).
- T9: added `refreshBackupReady()` on resume to preserve behavior.
- T11: kept Drive consent plumbing untouched and only added `BackupProgress`.
- T12: extended `SharedTransition.kt` (resize mode, clip shape) and had a repair commit (shared tag on the persistent Detail container).
- Worker concurrency was capped at 2 because of 12 GB RAM; one worker was interrupted by a transient API/TLS error and resumed.

## (d) PENDING: user verification (consolidated)

Nothing below has been verified. Items marked `UNVERIFIED: depends on Google sign-in` need a working Google account on the device.

### Lock and PIN pad
1. Unlock by fingerprint and by PIN.
2. 5 wrong PINs: lockout banner and countdown appear; keypad does not jump.
3. "Forgot PIN?" dialog: open and Cancel only (never confirm on the phone).
4. Keypad fully visible with gesture navigation in portrait and landscape.
5. Android Studio Layout Inspector (recomposition counts): typing 3 digits leaves `Keypad` at 0 recompositions.
6. Emulator (`Medium Phone API 37.0`), fresh install: PIN setup works (create, confirm, mismatch, weak PIN rejected).
7. Background the app, return past the timeout: it locks instantly with no fade of document content.

### Home
1. gfxinfo, 60 documents: see (e). The janky-frame percentage must be no worse than the baseline.
2. Type in search: the grid narrows after about 300 ms; the clear button empties the field.
3. Tap each category chip and "All": the grid filters; no-result shows "No matching documents".
4. Add and delete a document: the grid updates live; cards animate their placement.
5. Thumbnails fade in over the PDF/IMG badge as they load.
6. Scroll down: the FAB collapses to an icon; back at the top it expands to "Add".
7. Empty vault shows "Your vault is empty"; a search with no hits shows "No matching documents".
8. Rotate the device: state is kept; cards and FAB clear the system bars and gesture bar; the last row is reachable.

### Document detail
1. 30-page seeded PDF: `scripts/ui-perf/jank.sh` before (baseline build) and after; janky-frame % no worse than baseline (see (e)). Also note how long the loading spinner shows for the 30-page PDF (all aspect ratios are now read before display).
2. Image: pinch, pan (cannot leave image bounds), double-tap in and out; smooth.
3. PDF: scroll shows "n / total" pill while scrolling and fades after; pages fade in; last page clears the gesture bar.
4. Details sheet, Share (warning then chooser), Delete (confirm, returns to Home).
5. Loading fades into content; damaged document shows the decrypt error text.
6. Rotation on image and PDF.

### Add document
1. Home -> Add (FAB). Pick a PDF: the details section fades and expands in; the card label becomes "Change file"; name is pre-filled.
2. Repeat with an image.
3. Tap the Name field so the keyboard opens: the field and `Encrypt & save` stay reachable (scroll if needed); nothing is hidden behind the keyboard or the navigation bar.
4. Pick an unsupported file (e.g. a .txt/.zip via the picker): "Only PDF and image files are supported" fades in. Pick a file over 25 MB: "File is larger than 25 MB".
5. Change category chips (row scrolls horizontally); clear the name: Save is disabled.
6. Tap `Encrypt & save`: the label cross-fades to a spinner, then the app returns to Home with the new document.
7. Back arrow returns to Home without saving.
8. Rotate while a file is chosen and while the keyboard is open: state is kept; content clears the system bars and cutout.

### Settings
1. Toggle Automatic backup (after backup is set up; UNVERIFIED: depends on Google sign-in), Wi-Fi only, Fingerprint unlock and Block screenshots, force-stop and relaunch: each toggle keeps its state.
2. Tap Auto-lock, choose another option: the dialog closes, the subtitle updates, and the app locks after that delay in the background.
3. Toggle Block screenshots: the effect (screenshot blocked / recents preview) is immediate.
4. With backup not set up: the backup rows are dimmed and disabled. Open Account, set up backup, go back: the rows are enabled without leaving Settings (UNVERIFIED: depends on Google sign-in).
5. With TalkBack, each switch row is read and toggled as one control (no separate inner switch focus).
6. Scroll the page: the top bar stays pinned; the last row clears the gesture/navigation bar; rotate and check side insets.

### Change PIN
1. Settings > Change PIN: wrong CURRENT PIN shakes the dots with a haptic and shows "Wrong PIN · N attempt(s) left"; N counts down.
2. Keep entering wrong current PINs until lockout: banner "Too many attempts. Try again in ..." with a live countdown; keypad disabled and does not jump; enabled again at 0.
3. Correct current PIN, then a weak new PIN (e.g. 123456 or 111111): rejected with the weak-PIN message, stays at the NEW step.
4. Valid new PIN, then a different confirmation: "PINs didn't match. Start again." and the title returns to the NEW step (fade-through, not slide).
5. Valid new PIN and matching confirmation: "PIN changed" toast, screen closes; lock the app and unlock with the new PIN (old PIN rejected).
6. Step titles slide forward CURRENT to NEW to CONFIRM.
7. Portrait and landscape with gesture and 3-button navigation: top bar clear of the status bar, keypad never under system bars, column scrolls to the keypad on a short screen.

### Account and backup
(a) Possible without a working Google sign-in:
1. Signed-out view: message, "Sign in with Google" button, "Skip for now" (closes the screen), top bar back arrow.
2. In a build without `GOOGLE_WEB_CLIENT_ID`: the "isn't configured" error text shows and the button is disabled.
3. Largest font scale and display size: signed-out text wraps, nothing clipped, scrolls to the end above the navigation bar; rotate and check side insets.
4. Dark and light themes: legible tonal colors.
5. Passphrase dialog layout and keyboard (only reachable if backup set-up can start; otherwise it moves to (b)).

(b) UNVERIFIED: depends on Google sign-in:
1. Signed-in header: avatar initial, name, email; fade/size transition when signing in and out.
2. Drive consent flow, set-up, unlock existing backup, restore.
3. Passphrase dialog with the keyboard open: both fields reachable, no double inset gap (confirms no `imePadding()` needed).
4. Determinate progress bar and label for upload/restore; messages and errors appear and disappear smoothly with no stray gap.
5. Phase change (set up to READY) animates; "Back up now" / "Restore from Drive" behave as before.
6. Sign out is immediate and returns to the signed-out content.

### Shared-element transitions
1. Image document: from Home tap its card. The thumbnail grows into the viewer. Press back, then repeat and use the predictive-back gesture: it shrinks back into the same card.
2. PDF document: repeat step 1.
3. Tap the Add FAB: it expands into the Add screen with rounded corners flattening out. Back (button and gesture): it contracts into the FAB.
4. Open a LARGE photo and a multi-page PDF: confirm the thumbnail grows into the screen even while the document is still loading, and the content then fades in inside it.
5. Check for flicker, a wrong-element jump (another card moving), or a clipped or stretched screen during all of the above. Note whether `animateItem` on the card visibly conflicts.
6. `adb shell settings put global animator_duration_scale 0`: open a document and Add; both complete instantly with the correct final state. Restore with `adb shell settings put global animator_duration_scale 1`.
7. Open a document, then lock the app (screen off/lock action): the lock screen shows instantly.

## (e) Device A/B jank procedure (baseline vs final)

Run from a checkout of the final branch (this repository) with the phone connected (`adb devices`; export `ANDROID_SERIAL` if several devices).
Never uninstall the app and never run `connected*AndroidTest` on the phone.

1. Build the baseline in a throwaway worktree (do not touch the integration checkout):
   ```
   git worktree add --detach "$(mktemp -d)/ab-baseline" 992d1e6c0dc45d6be9312673bbba67c9f273c8ac
   cd <that directory>
   cp <your checkout>/local.properties .    # gitignored; never commit it
   ./gradlew :app:assembleDebug
   adb install -r --user 0 app/build/outputs/apk/debug/app-debug.apk
   ```
2. Seed (works while the app is locked):
   `adb shell am broadcast -a com.mjolnir.tijori.debug.SEED -p com.mjolnir.tijori --ez clear true --ei count 60 --ei pdfPages 30`
   Expect `Broadcast completed`. Documents `Seed 01`..`Seed 60` alternate JPEG and PDF.
3. Home grid: unlock, stay on Home, scroll to the top, then `scripts/ui-perf/jank.sh 10 up` and `scripts/ui-perf/jank.sh 10 down`; repeat the pair three times (scroll back to the top between pairs).
4. 30-page PDF: open an even-numbered `Seed NN` (PDF), wait for page 1, then `scripts/ui-perf/jank.sh 10 up` / `10 down`, three times.
5. Record the median of the three runs per row in the baseline table below.
6. Install the final build over it: from the final checkout `./gradlew :app:assembleDebug`, then `adb install -r --user 0 app/build/outputs/apk/debug/app-debug.apk`. The seeded data survives `install -r`; if documents are missing, repeat step 2. Repeat steps 3-5 into the final table.
7. Compare janky-frame percentage and p95/p99 per row. The final build must be no worse than baseline (slice docs used `20` swipes in places; use `10` throughout for comparability).
8. Cleanup: `adb shell am broadcast -a com.mjolnir.tijori.debug.SEED -p com.mjolnir.tijori --ez clear true --ei count 0`, then remove the worktree: `git worktree remove --force <ab-baseline dir>`.

### Results (measured 2026-12-02, one phone, 3 runs per cell, medians)

Setup: Samsung SM-S931B (120 Hz), both builds are DEBUG builds installed in place over each other (`adb install -r --user 0`), the same 60 seeded documents, `scripts/ui-perf/jank.sh 10 <up|down>` run 3 times per direction and screen. Baseline = commit `992d1e6` (original UI plus the T0 harness); final = the code verified at `31cd79a` (later commits are docs only). "Janky frames" is gfxinfo's current metric (frames that missed their deadline); "legacy" is the older metric (frames slower than ~16 ms).

| Scenario | Build | Total frames | Janky frames (%) | Janky (legacy %) | p50 ms | p90 ms | p95 ms | p99 ms |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Home grid, 60 docs, 10 swipes up | baseline 992d1e6 | 318 | 4.62 | 7.08 | 6 | 9 | 11 | 15 |
| Home grid, 60 docs, 10 swipes up | final (code = 31cd79a) | 333 | 3.02 | 7.85 | 6 | 9 | 12 | 19 |
| Home grid, 60 docs, 10 swipes down | baseline 992d1e6 | 305 | 6.79 | 11.48 | 6 | 10 | 13 | 16 |
| Home grid, 60 docs, 10 swipes down | final (code = 31cd79a) | 332 | 3.60 | 10.81 | 6 | 11 | 14 | 17 |
| Detail, 30-page PDF, 10 swipes up | baseline 992d1e6 | 334 | 4.08 | 3.35 | 5 | 7 | 8 | 14 |
| Detail, 30-page PDF, 10 swipes up | final (code = 31cd79a) | 339 | 3.54 | 7.67 | 6 | 9 | 13 | 21 |
| Detail, 30-page PDF, 10 swipes down | baseline 992d1e6 | 320 | 3.44 | 4.38 | 5 | 7 | 8 | 20 |
| Detail, 30-page PDF, 10 swipes down | final (code = 31cd79a) | 329 | 3.06 | 6.38 | 5 | 8 | 10 | 24 |

Reading of the results (facts first, then hypotheses):
- **Home grid:** janky frames improved clearly (4.62% to 3.02% swiping up, 6.79% to 3.60% down); the legacy metric is about the same (7.08 to 7.85 up, 11.48 to 10.81 down); the tail is slightly higher (p95 +1 ms, p99 +1 to +4 ms).
- **30-page PDF:** janky frames are marginally lower (4.08 to 3.54 up, 3.44 to 3.06 down) but the legacy metric roughly doubled (3.35 to 7.67 up, 4.38 to 6.38 down) and the tail is clearly higher (p95 8 to 13 ms up, 8 to 10 ms down; p99 14 to 21 ms up, 20 to 24 ms down).
- **Against the plan's criterion** ("janky-frame percentage and p95/p99 no worse than baseline"): met for the janky-frame percentage on both screens; NOT met for p95/p99 (Home: marginal; PDF: clear). This should not be reported as "no regression".
- **Not established:** the cause. Unmeasured candidates on the PDF screen: the per-page fade-in (`Animatable` plus a `LaunchedEffect` per page, replayed whenever a page re-enters), the page-indicator pill, the `documentSharedBounds` tag on the always-present Detail container, and the extra `AnimatedContent` layer. On Home: the taller cards and the thumbnail fade. These are hypotheses only; nothing has been bisected.
- **Limits:** n = 3 per cell; baseline PDF p99 ranged 12 to 21 ms across runs, so small differences are within noise but the PDF tail difference (final 19 to 26 vs baseline 12 to 21) is larger than that spread; swipes are injected by `adb input` (not human gestures); debug builds (no R8, extra Compose overhead), so absolute values are not representative of release; one device; thermal state was not controlled.

### Results, release-like builds (measured 2026-12-02, same phone and protocol, medians of 3)

Same procedure, but both sides are R8-minified RELEASE builds (`assembleRelease`) signed with the existing debug key so they install over the app in place (certificate SHA-1 `b627bf95...` verified equal to the installed app). Release builds contain no seeder; the 60 seeded documents remained in the database.

| Scenario | Build | Total frames | Janky frames (%) | Janky (legacy %) | p50 ms | p90 ms | p95 ms | p99 ms |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Home grid, 60 docs, 10 swipes up | baseline 992d1e6 | 337 | 2.08 | 0.30 | 5 | 6 | 7 | 9 |
| Home grid, 60 docs, 10 swipes up | final (code = 31cd79a) | 347 | 1.44 | 1.44 | 5 | 7 | 8 | 10 |
| Home grid, 60 docs, 10 swipes down | baseline 992d1e6 | 326 | 3.02 | 0.31 | 5 | 6 | 7 | 9 |
| Home grid, 60 docs, 10 swipes down | final (code = 31cd79a) | 337 | 1.81 | 1.46 | 5 | 7 | 8 | 10 |
| Detail, 30-page PDF, 10 swipes up | baseline 992d1e6 | 341 | 2.35 | 2.35 | 5 | 5 | 6 | 15 |
| Detail, 30-page PDF, 10 swipes up | final (code = 31cd79a) | 334 | 2.40 | 2.10 | 5 | 8 | 9 | 11 |
| Detail, 30-page PDF, 10 swipes down | baseline 992d1e6 | 335 | 1.78 | 1.49 | 5 | 5 | 6 | 13 |
| Detail, 30-page PDF, 10 swipes down | final (code = 31cd79a) | 336 | 2.68 | 3.27 | 5 | 6 | 6 | 17 |

Reading of the release-like results:
- Release is much smoother than debug for both builds (Home p99 about 9-10 ms vs 15-19 ms in debug), so the debug-build tail numbers above were inflated by debug overhead.
- **Home:** janky frames are lower in the final build (2.08 to 1.44% up, 3.02 to 1.81% down). p95/p99 are consistently about 1 ms higher (7 to 8 ms, 9 to 10 ms); the final cells are tight (p99 10-11 ms in all six runs), so this small difference is probably real but is about one millisecond. The legacy metric rose in absolute terms from near zero (0.30 to 1.44% up, 0.31 to 1.46% down).
- **30-page PDF:** swiping up the builds are about equal (janky 2.35 vs 2.40%, p99 15 vs 11 ms in the final build's favor, p95 6 vs 9 ms against it). Swiping down the final build is slightly worse (janky 1.78 to 2.68%, legacy 1.49 to 3.27%, p99 13 to 17 ms) but the ranges overlap (baseline p99 11-18 ms, final 15-20 ms), so with 3 runs this is not conclusive.
- **Effect on the earlier conclusion:** the clear PDF tail regression seen in debug builds largely does not reproduce in release-like builds. The strict plan criterion ("janky-frame percentage and p95/p99 no worse than baseline") is met for Home's janky percentage, marginally missed for Home's p95/p99 (+1 ms), and unresolved for PDF swiping down (slightly worse medians, overlapping ranges). Do not report this as a proven regression, and do not report it as proven parity. (Superseded for PDF swiping down by the interleaved study below.)
- **Still not established:** the cause of any remaining PDF difference. The unmeasured candidates listed above (per-page fade-in replay, page-indicator pill, shared-element tag on the Detail container, extra `AnimatedContent`) remain hypotheses. If the PDF-down difference matters, the next step is a larger sample (for example 10 runs per cell, interleaved) before any bisection.
- **Limits:** n = 3 per cell; `adb input` swipes; one device; thermal state not controlled; debug-key signing (no Play signing); R8 enabled but no baseline profile.

### Interleaved study: 30-page PDF, release-like builds (measured 2026-12-02)

Purpose: settle whether the slightly worse PDF swiping-down numbers above are real. Design: same release-like builds, same phone, same document (`Seed 02`), four alternating blocks (baseline, final, baseline, final), 8 pairs of `scripts/ui-perf/jank.sh 10 up|down` per block, so 16 runs per direction per build; the app was reinstalled in place (`adb install -r --user 0`), unlocked and the same PDF reopened before every block. Raw data: `docs/ui-modernization/data/pdf-ab-interleaved.csv` (64 rows). Statistics: medians, permutation test on the difference of medians (20,000 shuffles), bootstrap 95% confidence interval of the difference (10,000 resamples).

Difference = final minus baseline (positive means the final build is worse):

| Direction | Metric | Baseline median | Final median | Difference (95% CI) | Permutation p |
| --- | --- | --- | --- | --- | --- |
| down | janky frames % | 1.99 | 2.40 | +0.41 (+0.01 to +0.76) | 0.011 |
| down | legacy janky % | 2.06 | 3.70 | +1.65 (+0.48 to +2.33) | 0.006 |
| down | p90 / p95 / p99 ms | 5 / 6 / 15 | 6 / 7 / 18 | +1 / +1 / +3 ms | 0.29 / 0.15 / 0.32 |
| up | janky frames % | 2.10 | 2.12 | +0.02 (-0.27 to +0.64) | 0.957 |
| up | legacy janky % | 1.52 | 2.58 | +1.06 (-0.15 to +2.10) | 0.076 |
| up | p90 / p95 / p99 ms | 5 / 6 / 11 | 6 / 7 / 14 | +1 / +1 / +3 ms | 0.29 / 0.29 / 0.41 |

Findings:
- **Swiping down, a small but real regression exists:** about +0.4 percentage points of janky frames (roughly one to two extra janky frames per 10-swipe run) and about +1.7 points on the legacy metric. Both are statistically detectable. The final build was worse in both interleaved block pairs (baseline B1 1.84 / B2 2.26 vs final F1 2.40 / F2 2.47 median janky %).
- **Swiping up:** no difference in janky frames; the legacy metric is borderline (p = 0.076).
- **Tail latency (p95/p99):** the final build is 1 ms (p95) and 3 ms (p99) higher in the medians, but the confidence intervals include zero, so the tail difference is not established either way.
- **No drift:** the same build in its first vs second block does not differ (baseline p = 0.23, final p = 0.65).
- **Against the plan's criterion:** "janky-frame percentage no worse than baseline" is NOT met for PDF swiping down (small, statistically supported). It is met for Home and for PDF swiping up.
- **Not established:** the cause. The asymmetry (down only) is a clue, not an explanation. Candidate causes remain unmeasured hypotheses: the per-page fade-in (`Animatable` plus a `LaunchedEffect` per page, replayed whenever a page re-enters composition), the page-indicator pill, the `documentSharedBounds` tag on the always-present Detail container, and the extra `AnimatedContent` layer. A bisection (variants with one candidate removed, measured with the same interleaved protocol) is the next step if the regression is to be removed.
- **Limits:** one phone, `adb input` swipes (not human gestures), debug-key signing, R8 without a baseline profile, thermal state not controlled (interleaving mitigates drift but does not remove it).

## Post-review repairs

Two independent reviews were run: the first (`fix-first`) produced the findings below, the second (`ship`) ran on the repaired range. The repairs:

1. Add insets: `contentWindowInsets = WindowInsets(0)` plus one `safeDrawing.only(Horizontal + Bottom)` padding outside `verticalScroll` (no `imePadding()`).
2. Change PIN status-bar inset: `safeDrawing.only(Horizontal + Bottom)` instead of `safeDrawingPadding()`, which counted the status bar twice.
3. Home FAB accessible name: the icon carries "Add document" (the collapsed FAB had no name).
4. Home layout-phase bottom inset: constant grid `contentPadding` plus a trailing full-span spacer that reads the inset in layout.
5. Home empty-state text: "Tap Add to add your first document. It is encrypted before it is stored."
6. Detail info sheet: content scrolls, and each row announces "label, value".
7. Settings switch rows: a disabled row is dimmed once (the inner `Switch` no longer receives `enabled`).

All device checks remain PENDING user verification; the checklist in (d) already reflects the repaired behavior only where stated and nothing is claimed as passed.
