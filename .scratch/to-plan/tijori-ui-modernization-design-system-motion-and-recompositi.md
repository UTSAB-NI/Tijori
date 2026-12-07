<!-- to-plan:conversation-plan:v1 id=d5971b9a-0095-47f1-8b11-2393020472f9 -->

# Tijori UI modernization: design system, motion and recomposition audit

**Planned against:** `master` at `aa60084b4368a17358ea6b6b3ee4f071040385c3`
**Local state:** Clean

## Approved source contract

**Goal.** Modernize the whole Tijori Android UI (`app/src/main/java/com/mjolnir/tijori/ui/**` and the theme files) in reviewable per-screen slices, in three workstreams:

1. **Design system.** A unified Material 3 system: typography, color roles, spacing tokens, edge-to-edge handling, and shared reusable slot components (designed with the `compose-component-design` skill).
2. **Motion.** Fluid, cohesive animations plus screen and shared-element transitions across all screens (`compose-animations` skill).
3. **Performance.** A recomposition and stability audit of every screen (`compose-performance` skill), driven by measurement.

**Acceptance criteria** (referenced as AC1–AC9 below):

- **AC1** Full light and dark M3 color-role coverage in the existing teal/brass brand, with WCAG AA contrast for every on-color pair, a complete type scale, shapes, and spacing tokens, all provided by `TijoriTheme`.
- **AC2** Edge-to-edge is correct on every screen: no content hidden under system bars or the IME, scrolling lists run under the navigation bar, and the window theme is night-aware (no white window flash in dark mode).
- **AC3** Shared slot components exist and are used: top bar, confirm dialog, status/empty state, settings rows, PIN pad, and file/date/category formatters. No duplicate `formatSize`, date formatter or category-label helper remains.
- **AC4** A cohesive motion system: forward, back and predictive-back navigation transitions, state-change transitions on every screen, and shared-element transitions Home thumbnail → Detail and Home FAB → Add. **Locking the app stays instant.** All motion comes from `TijoriMotion` tokens, and the app stays correct with animations disabled.
- **AC5** A measured baseline (compose compiler reports and `gfxinfo` jank) is recorded before any screen changes, and every screen slice records before/after evidence.
- **AC6** Every documented recomposition hotspot is fixed or explicitly justified, and no screen regresses against baseline.
- **AC7** Each screen is an independent slice that can be reviewed and verified on its own.
- **AC8** Behavior parity: every existing flow (lock/PIN, add, browse/search/filter, view/share/delete, backup UI, settings, change PIN) still works.
- **AC9** Security invariants are unchanged (see Guardrails).

**Scope.** Everything under `ui/` and `ui/theme/`, plus `res/values*/themes.xml` and `colors.xml`. It also includes the minimum ViewModel or UI-state reshaping a slice names explicitly, a debug-only measurement harness, and `docs/ui-modernization/`.

**Out of scope.** Localization and string-resource extraction; a bundled custom font; light/dark user toggle; dynamic-color setting UI (stays opt-in off); new Compose dependencies; changes to data, domain, security, sync or backup logic; any Material 3 Expressive (`@ExperimentalMaterial3ExpressiveApi`) API; bumping the Compose BOM.

**Constraints.** Kotlin 2.4.10, AGP 9.5.3, BOM 2026.09.00 (Material3 1.4.0, animation/foundation/ui 1.12.1), Navigation 3 UI 1.2.2, minSdk 26, targetSdk/compileSdk 37 — all unchanged. Only `material-icons-core` icons plus a few vector drawables.

## Approach

Measure first, then build the shared foundation, then modernize each screen as an independent slice, then add the cross-screen shared-element transitions, then run a final regression pass.

1. **T0** records a baseline (compose compiler reports, lint, `gfxinfo` jank on seeded data) and adds a debug-only seeding harness.
2. **T1–T4** build the foundation: tokens, motion tokens, navigation transitions with shared-transition infrastructure, and shared components with tested formatters.
3. **T5–T11** are the per-screen slices. Each adopts the tokens and components, adds screen-appropriate motion, fixes insets, and fixes performance issues that T0 confirms.
4. **T12** adds the two shared-element transitions, which by nature span screens.
5. **T13** does the final regression, release-build and documentation pass.

## Guardrails

- **Security invariants unchanged (AC9).**
  - `AppRoot` keeps **instant** lock (no exit animation when locking), so document content never lingers on screen.
  - `FLAG_SECURE` behavior and the Settings toggle are unchanged.
  - Thumbnails stay encrypted at rest and `ThumbnailLoader.clearMemory()` on lock stays wired.
  - No plaintext document content is written to disk or logged by any UI change.
  - Shared-element overlays render only in-process, in memory, and never persist anything.
  - No document names or content in log output.
- **Never run `connected*AndroidTest` or uninstall the app on the physical phone.** That wipes the vault, PIN and backup key. First-run (PIN setup) paths are verified on the emulator (`Medium Phone API 37.0`) or on a fresh install only.
- **Behavior parity (AC8).** ViewModels, repositories and security code change only where a slice names a specific UI-state reshaping.
- **Build environment.** Every Gradle command runs through the `gradle-run` wrapper (**Setup G**). The wrapper accepts no env prefixes, so a JDK must be on `PATH` or `JAVA_HOME` must already be set in the executing environment (the machine's JDK is Android Studio's JBR at `/home/mjolnir/android-studio/jbr`). If no JDK is available, stop and report. Never run Gradle directly.
- **Slice ownership.** Screen slices (T5–T11) must not edit `ui/components/**`, `ui/theme/**`, `ui/motion/**`, `ui/format/**`, `ui/navigation/**`, `build.gradle.kts` or `libs.versions.toml`. If a screen needs a change there, stop and amend the owning foundation slice (see Re-plan triggers).
- **No speculative stability annotations.** Apply `@Stable`/`@Immutable` or stability config only when the T0 report proves the cause, per the compose-performance skill.
- Continue routine implementation and fixture corrections within unchanged requirements, coverage, architecture and authority; record the correction and renew affected evidence. A factual plan mismatch allows one diagnosis and two repair cycles; ordinary repairs do not consume that budget. Investigate unknown overlap; stop for material design/contract changes or exhausted grants.

## Planning decisions

- **Keep the teal/brass brand.** `Theme.kt` sets `dynamicColor = false` with the comment "keeps its own vault identity", and the launcher/splash use the same teal. Modernizing means completing the color roles (today only 5 roles are set: primary, onPrimary, secondary, background, surface) and tuning dark mode, not rebranding.
- **Own motion tokens, not Material's `MotionScheme`.** The shipped Material3 is 1.4.0 (verified in the debug APK's `META-INF`), where `MotionScheme` is `internal` in the library source. `TijoriMotion` therefore defines spring specs for spatial motion and tween specs for effects, using the standard M3 easing values (standard `0.2,0,0,1`; emphasized-decelerate `0.05,0.7,0.1,1`; emphasized-accelerate `0.3,0,0.8,0.15`).
- **Shared elements through Navigation 3 1.2.2's own support.** The non-hidden `NavDisplay` overload accepts `sharedTransitionScope`, `transitionSpec`, `popTransitionSpec` and `predictivePopTransitionSpec`, and `LocalNavAnimatedContentScope` exposes the entry's `AnimatedContentScope` (verified in the 1.2.2 sources jar, sample `SceneNavSharedElementSample`). The lock gate sits outside `NavDisplay`, so shared elements never cross a lock.
- **Predictive back is available.** The test phone is API 37 and the app targets 37, where predictive back is on by default. No manifest change is needed.
- **Verification without new dependencies.** No screenshot-test library is added. Evidence per slice is: (a) Gradle build/lint/unit tests; (b) compose compiler reports; (c) `gfxinfo` frame stats on seeded data; (d) static grep invariants; (e) a precise manual device checklist the user runs (the PIN is known only to the user).
- **Strong skipping is on (Kotlin ≥ 2.0.20),** so the `skippable` column of `composables.csv` is not informative. The signal is the per-parameter `stable`/`unstable` markers in `*-composables.txt` and `*-classes.txt`.
- **Hotspot hypotheses, all verified in T0 before any fix** (H1–H6). Only H3 and H4 are already proven from source (file and line given):
  - H1: `Document` is unstable (contains `java.time.Instant`), so every Room re-emission recomposes all Home cards.
  - H2: `viewModel::thumbnail` passed to `DocumentCard` is not memoized.
  - **H3 (proven in source):** `ZoomableImage` reads `scale/offsetX/offsetY` in composition via `graphicsLayer(scaleX = scale, …)` (`DocumentDetailScreen.kt:223`), so every pinch/pan frame recomposes. Fix with the lambda form (deferred read).
  - **H4 (proven in source):** `PdfViewer` runs `remember(index) { renderer.aspectRatio(index) }` (`DocumentDetailScreen.kt:240`), which does a locked `openPage` on the main thread during composition (`PdfPageRenderer.kt:21–23`), and `itemsIndexed(List(renderer.pageCount){it})` (`:236`) allocates a list and has no keys.
  - H5: `SettingsScreen` has six independent `collectAsStateWithLifecycle` collectors (`SettingsScreen.kt:46–51`).
  - H6: `BackupUiState` (holds `IntentSender`) and `AddUiState` (holds `Uri`) are unstable.
- **No inset handling exists today.** There is no `WindowInsets`/`imePadding`/`safeDrawing` anywhere in `ui/`, although `MainActivity` calls `enableEdgeToEdge()`, the manifest sets `adjustResize`, and targetSdk is 37. `AddDocumentScreen` is not scrollable, and `LockScreen` has no safe-drawing padding. The window theme `Theme.Tijori` is Light-only (no `values-night`).
- **Icons.** `material-icons-core` only; any extra icon is a small vector drawable. `material-icons-extended` is not added.
- **Debug seeding harness.** Browsing and scroll-jank evidence needs ≥ 60 documents, including multi-page PDFs; importing them by hand is impractical. T0 adds a debug-source-set broadcast receiver. It lives only in `src/debug` and is verified absent from the release manifest.

## Implementation context

- **Existing:** `ui/theme/Theme.kt` — `TijoriTheme(darkTheme, dynamicColor=false)` builds a 5-role light/dark scheme and calls `MaterialTheme(colorScheme, typography)` with no shapes or motion; `Color.kt` defines 8 colors; `Type.kt` is the Studio template (3 styles on `FontFamily.Default`).
- **Existing:** `ui/navigation/TijoriNavHost.kt` — `TijoriNavHost(showAuthIntro)` owns `rememberNavBackStack(HomeRoute)` and a default-transition `NavDisplay` with `entryDecorators = [saveableStateHolder, viewModelStore]`; routes in `Routes.kt` (`HomeRoute`, `DetailRoute(docId)`, `AddRoute`, `AuthRoute`, `SettingsRoute`, `ChangePinRoute`).
- **Existing:** `ui/AppRoot.kt` — `AnimatedContent` on `lock == UNLOCKED`, fade on unlock and `ExitTransition.None` on lock.
- **Existing screens (all in `ui/`):**
  - `lock/LockScreen.kt` (214 lines; also defines `PinDots`, `Keypad`, `Key`, `formatWait`, the shake via `Animatable`, and `ForgotPinDialog`)
  - `home/HomeScreen.kt` (236)
  - `detail/DocumentDetailScreen.kt` (262)
  - `add/AddDocumentScreen.kt` (117)
  - `settings/SettingsScreen.kt` (180)
  - `settings/ChangePinScreen.kt` (91)
  - `auth/AuthScreen.kt` (120)
  - `backup/BackupSection.kt` (162)
- **Existing duplication to remove:** `formatSize` ×3 (`HomeScreen.kt:232`, `DocumentDetailScreen.kt:258`, `AddDocumentScreen.kt:112`), date formatters ×2, and the `name.lowercase().replaceFirstChar{…}` category label ×3.
- **Existing tests:** only the template `ExampleUnitTest` and `ExampleInstrumentedTest`. `testDebugUnitTest` passes at the baseline SHA.
- **New:** `ui/theme/{Shape,Spacing}.kt`; `ui/motion/{TijoriMotion,SharedTransition}.kt`; `ui/components/{TijoriTopBar,ConfirmDialog,StatusMessage,SettingsRow,PinPad}.kt`; `ui/format/DocFormat.kt`; `app/src/debug/**` seeder; `scripts/ui-perf/jank.sh`; `docs/ui-modernization/**`.
- **Follow:** `ui/home/HomeScreen.kt:DocumentCard` for the existing card structure; `ui/lock/LockScreen.kt:PinDots` for the existing deferred-read pattern (`Modifier.offset { … }` reading an `Animatable`).
- **Setup G (used by every Validate/Final command).** From the repository root, with a JDK available (Guardrails), run each Gradle command as the entire shell command through the wrapper:
  `python3 <gradle-run skill dir>/scripts/gradle_run.py run --workflow <id> --scope targeted --question "<question>" -- ./gradlew <tasks>`,
  after creating one workflow with `python3 <gradle-run skill dir>/scripts/gradle_run.py create` (gradle-run skill dir: `~/.claude/plugins/cache/chrisbanes-skills/chrisbanes-skills/<version>/skills/gradle-run`). Below, **`G(<tasks>)`** means that.
- **Setup R (compiler reports).** `G(:app:compileDebugKotlin --rerun -PcomposeReports=true)` writes `app/build/compose_compiler/*-composables.txt`, `*-composables.csv` and `*-classes.txt` (the property gate is added in T0).
- **Setup D (device).** The phone is reachable with `adb devices` (wireless). Seed with `adb shell am broadcast -a com.mjolnir.tijori.debug.SEED -p com.mjolnir.tijori --ei count 60 --ei pdfPages 30` (T0). Measure with `scripts/ui-perf/jank.sh` (T0). The user must unlock the app and open the screen under test before running `jank.sh`.

## Implementation slices

**Task graph and parallelism:** The graph is acyclic.

| Task | Depends on |
| --- | --- |
| T0 | none |
| T1, T2 | T0 |
| T3 | T2 |
| T4 | T1 |
| T5, T6, T7, T8, T9, T11 | T1, T2, T4 |
| T10 | T5 |
| T12 | T3, T6, T7, T8 |
| T13 | T5–T12 |

- **Behavioral prerequisites.** All slices depend on T0 so the baseline is captured at the unchanged base before anything changes. T10 consumes `PinPad` from T5. T12 consumes tokens from T3 and screens from T6–T8.
- **Shared-file mutation conflicts (serialize).**
  - `ui/navigation/TijoriNavHost.kt`: T3 then T12.
  - `HomeScreen.kt`: T6 then T12.
  - `DocumentDetailScreen.kt`: T7 then T12.
  - `AddDocumentScreen.kt`: T8 then T12.
  - `LockScreen.kt` and `AppRoot.kt`: T5 only.
  - `app/build.gradle.kts`: T0 only.
  - `res/values*/themes.xml`: T1 only.
- **Final integration.** T13 requires everything integrated; it owns no code except fixes for regressions it finds.
- **Concurrent-ready work.**
  - T1 ∥ T2 (disjoint paths: `ui/theme` + `res` vs `ui/motion`).
  - After T1 + T2 + T4, T5, T6, T7, T8, T9 and T11 are independent preparation.
  - Each owns its screen's own files plus its own `docs/ui-modernization/<slice>.md`.
  - Each is gated by a focused `G(...)` check and its own device checklist.
  - Each stops at the ownership boundary in Guardrails (no edits to shared foundation paths).
  - They run in separate worktrees, so no shared Gradle build output is contended.

### 1. Baseline and measurement harness

**Task ID:** `T0`
**Depends on:** `none`
**Prerequisites:** Setup G available.
**Files and symbols:**
- `app/build.gradle.kts` (add a `composeCompiler { }` block)
- new `app/src/debug/AndroidManifest.xml`
- new `app/src/debug/java/com/mjolnir/tijori/debug/DebugSeedReceiver.kt`
- new `scripts/ui-perf/jank.sh`
- new `docs/ui-modernization/baseline.md`

**Implementation:**
1. In `app/build.gradle.kts`, add the property-gated reports block from the compose-performance stability reference: when `providers.gradleProperty("composeReports").orNull == "true"`, set `composeCompiler { reportsDestination = metricsDestination = layout.buildDirectory.dir("compose_compiler") }`. It has no effect when the property is absent.
2. `DebugSeedReceiver`: `@AndroidEntryPoint BroadcastReceiver`, exported only in `src/debug/AndroidManifest.xml`, action `com.mjolnir.tijori.debug.SEED`. Extras:
   - `count` (default 0), `pdfPages` (default 3), and `clear` (boolean, deletes documents whose name starts with `Seed `).
   - It uses `goAsync()`, then injects `DocRepository` and `SecureFileStore`.
   - For each of `count` documents it alternates: a generated JPEG (`Bitmap` + `Canvas`, ~1200×1600) or a generated PDF (`android.graphics.pdf.PdfDocument`, `pdfPages` pages).
   - It encrypts through `SecureFileStore.encrypt` and saves via `DocRepository.save` with names `Seed NN`, rotating `DocCategory`.
   - It works without an unlock because it uses only the device key.
3. `scripts/ui-perf/jank.sh <repeat> <up|down>`: reads `adb shell wm size`, runs `adb shell dumpsys gfxinfo com.mjolnir.tijori reset`, performs `<repeat>` `adb shell input swipe` gestures, then prints the `Total frames rendered`, `Janky frames` and `50th/90th/95th/99th percentile` lines from `dumpsys gfxinfo`. It honors `ANDROID_SERIAL`.
4. **Capture the baseline now, at the unchanged base, before any other task lands.** Write `docs/ui-modernization/baseline.md` with:
   - (a) a per-screen table of composables with any `unstable` parameter, from `*-composables.txt`, and the stability of `Document`, `HomeUiState`, `BackupUiState`, `AddUiState`, `DetailUiState`, `ChangePinUiState`, `LockUiState` from `*-classes.txt`;
   - (b) `lintDebug` warning and error counts;
   - (c) `gfxinfo` numbers for a Home grid scroll over 60 seeded documents and for a fast scroll through a 30-page PDF (user-assisted);
   - (d) a confirm/refute verdict with evidence for each hypothesis H1–H6.

**Validate:**
- From the repository root run `G(:app:assembleDebug :app:testDebugUnitTest)`; expect `BUILD SUCCESSFUL`.
- Run Setup R and expect `ls app/build/compose_compiler/*-composables.txt` to list a file.
- Run `G(:app:assembleRelease)` and expect `grep -c DebugSeedReceiver` on the release merged manifest (`app/build/intermediates/merged_manifest/release/**/AndroidManifest.xml`) to print `0`.
- With the debug build installed, run `adb shell am broadcast -a com.mjolnir.tijori.debug.SEED -p com.mjolnir.tijori --ei count 60 --ei pdfPages 30`; expect `Broadcast completed`, and Home then lists 60 additional `Seed NN` documents.

**Complete when:** `baseline.md` exists with all four sections, the H1–H6 verdicts are recorded, and the harness commands above behave as stated. Later slices read `baseline.md` and never modify it.

### 2. Design tokens: colors, typography, shapes, spacing, night-aware window

**Task ID:** `T1`
**Depends on:** `T0`
**Prerequisites:** T0 baseline recorded.
**Files and symbols:**
- `ui/theme/Color.kt`, `Type.kt`, `Theme.kt` (`TijoriTheme`)
- new `ui/theme/Shape.kt`, `ui/theme/Spacing.kt`
- `res/values/themes.xml`, `res/values/colors.xml`
- new `res/values-night/themes.xml` and `colors.xml`
- new test `app/src/test/java/com/mjolnir/tijori/ui/theme/ColorContrastTest.kt`

**Test:** JVM unit test on `internal val TijoriLightColors` / `TijoriDarkColors`. For each scheme, for these pairs, assert contrast ratio ≥ 4.5:1 (WCAG relative luminance): primary/onPrimary, primaryContainer/onPrimaryContainer, secondary/onSecondary, secondaryContainer/onSecondaryContainer, tertiary/onTertiary, tertiaryContainer/onTertiaryContainer, error/onError, errorContainer/onErrorContainer, surface/onSurface, surfaceVariant/onSurfaceVariant, background/onBackground, inverseSurface/inverseOnSurface; also `outline` on `surface` ≥ 3.0:1. Sensitivity check: temporarily set `onPrimary` to a low-contrast color and confirm the test fails, then revert. If Compose `Color` utilities cannot load in a plain JVM test, compute luminance from `Color.toArgb()` with plain arithmetic.
**Implementation:**
1. **Colors.** Define a complete light and dark `ColorScheme` covering every role M3 1.4.0 components read: primary/secondary/tertiary families with containers, error family, background, surface, surfaceVariant, `surfaceContainerLowest…Highest`, outline/outlineVariant, inverse roles, scrim. Derive the tonal ramps from seeds `#0F5C63` (primary), `#8A6A1F` (secondary/brass) and neutrals around `#0E1416` / `#F7FAFA`. Exact hex values are the implementer's routine choice; the contrast test enforces them.
2. **Typography.** Define all 15 M3 styles explicitly on `FontFamily.Default` (no bundled font). Keep the brand mark `तिजोरी` legible: use `displaySmall`/`headlineMedium` for it.
3. **Shapes.** `Shapes(extraSmall = 4, small = 8, medium = 12, large = 20, extraLarge = 28)` dp, passed to `MaterialTheme`.
4. **Spacing.** An `@Immutable` `Spacing(xs = 4, sm = 8, md = 12, lg = 16, xl = 24, xxl = 32)` dp, provided through `LocalSpacing` and read as `TijoriTheme.spacing`. That is an `object TijoriTheme` with an `@ReadOnlyComposable` getter, per the composition-contracts reference.
5. **Window theme.** `Theme.Tijori` day = `android:Theme.Material.Light.NoActionBar`; night (`values-night`) = `android:Theme.Material.NoActionBar`. Set `android:windowBackground` to day/night colors from `colors.xml`. `Theme.Tijori.Starting` keeps the teal splash in both modes.
6. `dynamicColor` stays `false` by default.

**Validate:** From the repository root run `G(:app:testDebugUnitTest --tests "*ColorContrastTest")` and expect all contrast assertions pass; then `G(:app:assembleDebug :app:lintDebug)` and expect `BUILD SUCCESSFUL` with lint errors = 0 and warnings ≤ the T0 count.
**Complete when:** the tests and build pass, and on the phone (user) the app in system dark mode shows no white window flash on cold start or rotation, and every screen renders in both modes with no unreadable text.

### 3. Motion tokens

**Task ID:** `T2`
**Depends on:** `T0`
**Prerequisites:** T0.
**Files and symbols:** new `ui/motion/TijoriMotion.kt` (`object TijoriMotion`).
**Implementation:**
1. Duration constants: short 150 ms, medium 300 ms, long 450 ms.
2. Easings: standard, emphasized-decelerate and emphasized-accelerate (values in Planning decisions).
3. Spec factories, each generic in the value type:
   - `spatial<T>()`: a spring with damping ratio 0.8 and medium stiffness, for position, size and shape.
   - `fastSpatial<T>()`: a spring with damping ratio 0.8 and high stiffness, for small controls.
   - `effects<T>()`: tween with standard easing, for alpha and color.
4. Content-transform helpers returning `ContentTransform`: `fadeThrough()` (state swaps in place), `forward()`, `backward()` (horizontal slide ~30% plus fade, using `spatial`/`effects`).
5. `TijoriMotion.shakeOffsetsDp` (`-14, 14, -10, 10, -5, 0`) and `TijoriMotion.shakeStepMillis` (`45`): the values from today's `PinDots` wrong-PIN shake, which T5's `PinPad` and T10 consume.
6. The file has no composables and no dependency on any screen.

**Validate:** From the repository root run `G(:app:assembleDebug)` and expect `BUILD SUCCESSFUL`; run `grep -rn "object TijoriMotion" app/src/main/java/com/mjolnir/tijori/ui/motion` and expect one match.
**Complete when:** `TijoriMotion` compiles and exposes the helpers above, with doc comments stating when to use spatial vs effects.

### 4. Navigation transitions and shared-transition infrastructure

**Task ID:** `T3`
**Depends on:** `T2`
**Prerequisites:** T2.
**Files and symbols:** `ui/navigation/TijoriNavHost.kt` (`TijoriNavHost`), new `ui/motion/SharedTransition.kt`.
**Implementation:**
1. `SharedTransition.kt` defines `LocalSharedTransitionScope` (a `compositionLocalOf<SharedTransitionScope?>` defaulting to `null`) and `@Composable fun Modifier.documentSharedBounds(key: Any): Modifier`. It reads `LocalSharedTransitionScope` and `LocalNavAnimatedContentScope`, applies `sharedBounds(rememberSharedContentState(key), animatedVisibilityScope)`, and returns the receiver unchanged (a safe no-op) when either scope is unavailable (previews, tests). It is the only place that touches those locals.
2. In `TijoriNavHost`, wrap the existing `NavDisplay` in `SharedTransitionLayout`, provide `LocalSharedTransitionScope`, and pass `sharedTransitionScope = this` plus `transitionSpec` / `popTransitionSpec` / `predictivePopTransitionSpec` built from `TijoriMotion.forward()` / `backward()` and a scale-plus-slide predictive spec that uses the swipe-edge parameter.
3. The `entryDecorators`, `rememberNavBackStack(HomeRoute)` and the `showAuthIntro` effect are unchanged. No shared elements are tagged yet (T12).

**Validate:** From the repository root run `G(:app:assembleDebug)` and expect `BUILD SUCCESSFUL`; run `grep -n "sharedTransitionScope" app/src/main/java/com/mjolnir/tijori/ui/navigation/TijoriNavHost.kt` and expect a match.
**Complete when:** on the phone (user), Home → Settings → Account and back each slide in the correct direction, and a back-swipe from Account shows the predictive-back preview, with no crash or visual glitch and no change to lock or unlock behavior.

### 5. Shared components and formatters

**Task ID:** `T4`
**Depends on:** `T1`
**Prerequisites:** T1 (spacing, shapes).
**Files and symbols:**
- new `ui/components/TijoriTopBar.kt`, `ConfirmDialog.kt`, `StatusMessage.kt`, `SettingsRow.kt`
- new `ui/format/DocFormat.kt`
- new test `app/src/test/java/com/mjolnir/tijori/ui/format/DocFormatTest.kt`

**Test:** `DocFormatTest` (JVM). Inputs and expected outputs for `formatFileSize(bytes, locale = Locale.US)`:
- `-1` → `unknown size` (lowercase, matching today's Add screen, which renders it after a `·`)
- `0` → `0 B`
- `1023` → `1023 B`
- `1024` → `1 KB`
- `1536` → `1 KB` (integer KB, the existing behavior)
- `1048576` → `1.0 MB`
- `26214400` → `25.0 MB`

`formatDate(instant, zone = ZoneId.of("UTC"), locale = Locale.US)` returns exactly `Jan 2, 2026` for `Instant.parse("2026-01-02T03:04:05Z")`. `formatDateTime(...)` with the same arguments only asserts `contains("2026")` and `contains("Jan")`, because the time separator varies by JDK/ICU version. `DocCategory.displayName()` returns `Medical` for `MEDICAL` and `Id` for `ID`. Sensitivity: change the KB threshold to 1000 and confirm the test fails.
**Implementation:** Each composable takes `modifier: Modifier = Modifier` after required parameters, applies it at its root, and uses slots for variable regions (compose-component-design).
- `TijoriTopBar(title: @Composable () -> Unit, modifier, navigationIcon: (@Composable () -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}, scrollBehavior: TopAppBarScrollBehavior? = null)`, plus a `BackNavigationIcon(onClick)` helper. A `null` navigation icon suppresses the slot.
- `ConfirmDialog(title: String, text: @Composable () -> Unit, confirmLabel: String, onConfirm, onDismiss, modifier, dismissLabel = "Cancel", tone: DialogTone = DialogTone.Default)`. `DialogTone { Default, Destructive }` is a constrained semantic parameter (confirm button color), not a Boolean shape flag.
- `StatusMessage(icon: ImageVector, title: String, modifier, supportingContent: (@Composable () -> Unit)? = null, actionContent: (@Composable () -> Unit)? = null)`, centered column. Callers pass the `fillMaxSize()`; an absent slot emits no node and no spacing.
- `SettingsSectionHeader(text, modifier)` and `SettingsRow(headlineContent, modifier, onClick: (() -> Unit)? = null, supportingContent = null, leadingContent = null, trailingContent = null, enabled = true)`, plus `SwitchSettingsRow(title, subtitle, checked, onCheckedChange, modifier, enabled)`. It uses `Modifier.toggleable(role = Role.Switch)` once, replacing today's clickable-plus-Switch double semantics. A disabled row fades its alpha with a deferred read.
- `DocFormat.kt`: `formatFileSize`, `formatDate` (date only, used by Home) and `formatDateTime` (used by Detail's metadata), and `DocCategory.displayName()`, as above. Two functions, not a Boolean flag. They replace all three `formatSize` copies, both date formatters and the three label expressions, but the call sites are migrated by the screen slices, not here.
- One `@Preview` per component for reviewers.

**Validate:** From the repository root run `G(:app:testDebugUnitTest --tests "*DocFormatTest")` and expect all assertions pass; then `G(:app:assembleDebug :app:lintDebug)` and expect `BUILD SUCCESSFUL` with lint errors = 0.
**Complete when:** the components and formatters exist with the stated signatures, and the tests and build pass. No screen file is modified.

### 6. Lock screen, PIN pad and app gate

**Task ID:** `T5`
**Depends on:** `T1, T2, T4`
**Prerequisites:** T1, T2, T4.
**Files and symbols:**
- `ui/lock/LockScreen.kt` (`LockScreen`, `PinDots`, `Keypad`, `Key`, `ForgotPinDialog`)
- new `ui/components/PinPad.kt`
- `ui/AppRoot.kt` (`AppRoot`)
- new `docs/ui-modernization/lock.md`

**Implementation:**
1. **Extract `PinPad`** (modifier first; `filledCount: Int`, `enabled`, `errorTick: Int = 0`, `onDigit`, `onBackspace`) with `PinDots` and `Keypad` as separate composables inside it, so a digit entry recomposes `PinDots` and the pressed key only, not the whole keypad. `LockScreen.kt` stops defining `PinDots`, `Keypad`, `Key`; `formatWait` moves with the pad (T10 imports it from there).
2. **Insets (AC2):** the screen root applies `safeDrawingPadding()`; the keypad stays reachable on short or landscape screens (scroll preserved).
3. **Tokens:** spacing, `shapes`, typography (`headlineMedium` for the prompt) replace the 14 raw `.dp` literals. Keys become `Surface(shape = CircleShape, onClick)` with ripple and button role.
4. **Motion** (all from `TijoriMotion`): key-press scale via `animateFloatAsState` read inside `graphicsLayer { }`; dot fill via `animateColorAsState` and a small scale pulse; wrong-PIN shake plus haptic (keep today's behavior, now using `TijoriMotion` timings); title/prompt changes between SETUP_NEW, SETUP_CONFIRM and ENTER use `AnimatedContent(targetState = mode)` with a `fadeThrough` transform and the content lambda's own target (compose-animations identity rule); the lockout banner uses `AnimatedVisibility`.
5. `ForgotPinDialog` becomes `ConfirmDialog(tone = Destructive)`.
6. **`AppRoot`** switches its fade to `TijoriMotion.fadeThrough()` for unlock only. **The lock direction stays `ExitTransition.None` (instant).**
7. Evidence-gated performance work: lift lambdas so the pad's parameters are all `stable` in the Setup R report.

**Validate:**
- From the repository root run `G(:app:assembleDebug :app:lintDebug)`, expect `BUILD SUCCESSFUL`, lint errors = 0 and warnings ≤ baseline.
- Run Setup R, then `grep -A8 "fun PinPad" app/build/compose_compiler/*-composables.txt`; expect every parameter `stable`.
- Run `grep -nE "\b(tween|spring|keyframes)\(|Color\(0x" app/src/main/java/com/mjolnir/tijori/ui/lock/LockScreen.kt app/src/main/java/com/mjolnir/tijori/ui/components/PinPad.kt`; expect no output (all timing comes from `TijoriMotion`).

**Complete when:** `docs/ui-modernization/lock.md` records before/after report excerpts, and the user confirms on the phone: unlock by fingerprint and by PIN, 5 wrong PINs → lockout banner and countdown, "Forgot PIN?" dialog (cancel only), keypad fully visible with gesture navigation in portrait and landscape; in Android Studio's Layout Inspector (recomposition counts), typing 3 digits leaves `Keypad` at 0 recompositions; on the emulator, a fresh-install PIN setup (create → confirm → mismatch → weak PIN rejected) works; and background-then-return past the timeout locks instantly with no fade of document content.

### 7. Home

**Task ID:** `T6`
**Depends on:** `T1, T2, T4`
**Prerequisites:** T1, T2, T4.
**Files and symbols:**
- `ui/home/HomeScreen.kt` (`HomeScreen`, `DocumentCard`, `EmptyState`)
- `ui/home/HomeViewModel.kt` (`HomeUiState`)
- new `ui/home/DocumentCardUi.kt`
- new `docs/ui-modernization/home.md`

**Implementation:**
1. **Card UI model (H1/H2).**
   - Add an immutable `DocumentCardUi(id, name, categoryLabel, sizeLabel, dateLabel, isPdf)`. `HomeViewModel` maps `Document` → `DocumentCardUi` off the main thread, using `DocFormat`.
   - `HomeUiState.documents` becomes `List<DocumentCardUi>?`. The card then needs no formatting in composition and depends on stable inputs.
   - `loadThumbnail` is passed as a hoisted `suspend (String) -> Bitmap?` keyed by id and remembered.
   - Items use `key = { it.id }` and `contentType = "document"`.
2. **Layout (AC2):**
   - `Scaffold(contentWindowInsets = WindowInsets(0))` with explicit insets: the header (search row + chips) respects the status bar, and the grid's `contentPadding` adds the navigation-bar inset and FAB clearance, so cards scroll under the gesture bar.
   - The search field, chips and card spacing use spacing tokens (replaces the 16 `.dp` literals).
   - Cards use `OutlinedCard`/`ElevatedCard` with `shapes.medium`; the thumbnail area is a fixed 4:3 box.
3. **Motion:**
   - Keep `Modifier.animateItem()` on cards but with `TijoriMotion.spatial`.
   - The thumbnail fades in when it arrives (alpha via `animateFloatAsState`, read in `graphicsLayer { }`).
   - The loading → empty → filter-empty → grid branches use `AnimatedContent(contentKey = branch)`; the FAB becomes an `ExtendedFloatingActionButton` whose `expanded` follows `derivedStateOf { gridState.firstVisibleItemIndex == 0 }`.
4. `EmptyState` becomes `StatusMessage`; the two copies of `DATE_FORMAT`/`formatSize`/`label()` are deleted.
5. Shared-element tags are **not** added here (T12).

**Validate:**
- From the repository root run `G(:app:assembleDebug :app:lintDebug)`, expect `BUILD SUCCESSFUL`, lint errors = 0.
- Run Setup R, then `grep -A12 "fun DocumentCard" app/build/compose_compiler/*-composables.txt`; expect every parameter `stable`.
- Run `grep -nE "formatSize|DATE_FORMAT|replaceFirstChar" app/src/main/java/com/mjolnir/tijori/ui/home/`; expect no match.

**Complete when:**
- `home.md` records before/after for H1/H2 and gfxinfo.
- On the phone with 60 seeded documents, `scripts/ui-perf/jank.sh 20 up` shows janky-frame % no worse than the T0 baseline.
- The user confirms search narrowing, chips, add/delete live updates, thumbnails fading in, FAB collapse on scroll, empty/no-result states, and rotation.

### 8. Document detail

**Task ID:** `T7`
**Depends on:** `T1, T2, T4`
**Prerequisites:** T1, T2, T4.
**Files and symbols:**
- `ui/detail/DocumentDetailScreen.kt` (`DocumentDetailScreen`, `ZoomableImage`, `PdfViewer`, `MetadataBlock`)
- `ui/detail/PdfPageRenderer.kt`
- `ui/detail/DocumentDetailViewModel.kt` (`DetailUiState.Pdf`)
- new `docs/ui-modernization/detail.md`

**Implementation:**
1. **H3 (deferred reads).** `ZoomableImage` reads `scale`/`offsetX`/`offsetY` only inside `graphicsLayer { … }`. Add double-tap-to-zoom using an `Animatable` with `TijoriMotion.spatial`, and clamp pan to the image bounds.
2. **H4 (PDF list).**
   - Compute page aspect ratios once, off the main thread: `PdfPageRenderer` exposes `aspectRatios: List<Float>` computed in the `DetailUiState.Pdf` creation path on `Dispatchers.IO`.
   - `PdfViewer` becomes `items(count = pageCount, key = { it })`, with no `renderer.aspectRatio(...)` call and no list allocation in composition.
   - A page fades in when rendered (alpha deferred). A page-indicator pill ("3 / 12") reads `derivedStateOf { listState.firstVisibleItemIndex + 1 }` and is shown with `AnimatedVisibility` while scrolling.
3. **State transitions.** Loading → Image/Pdf/Error/NotFound use `AnimatedContent` with `contentKey` = state shape and content from the lambda target.
4. **Components and tokens.**
   - `TijoriTopBar` (back, details, share, delete actions); the delete and share dialogs become `ConfirmDialog`; the details dialog becomes a `ModalBottomSheet` with `SettingsRow`-style metadata rows.
   - All formatting goes through `DocFormat`; the local `formatSize`, `DATE_TIME` and label expression are deleted.
   - Zoom image and PDF list respect navigation-bar insets (AC2).
   - The PDF page background stays `Color.White` (documented exception: it mirrors paper).

**Validate:**
- From the repository root run `G(:app:assembleDebug :app:lintDebug)`, expect `BUILD SUCCESSFUL`, lint errors = 0.
- Run `grep -nE "graphicsLayer\((scaleX|translationX)|itemsIndexed\(List\(|renderer\.aspectRatio\(" app/src/main/java/com/mjolnir/tijori/ui/detail/DocumentDetailScreen.kt`; expect no match.
- Run Setup R and compare `ZoomableImage`/`PdfViewer`/`DocumentDetailScreen` parameter stability with the T0 baseline.

**Complete when:**
- `detail.md` records before/after.
- `scripts/ui-perf/jank.sh 20 up` on a 30-page seeded PDF shows janky-frame % no worse than baseline.
- The user confirms pinch/pan/double-tap zoom is smooth, PDF scroll with page indicator, share/delete/details flows, loading fade, damaged-document error text, and rotation.

### 9. Add document

**Task ID:** `T8`
**Depends on:** `T1, T2, T4`
**Prerequisites:** T1, T2, T4.
**Files and symbols:** `ui/add/AddDocumentScreen.kt` (`AddDocumentScreen`), new `docs/ui-modernization/add.md`. `AddDocumentViewModel.kt` is unchanged.
**Implementation:**
1. **Insets (AC2).** The content column becomes scrollable with `imePadding()` and safe-drawing padding, so with the keyboard open the name field and **Encrypt & save** stay reachable. This fixes the current non-scrollable layout under edge-to-edge with `adjustResize`.
2. **Layout.** The picker becomes a large tappable card (icon plus "Choose file (PDF or image)") using spacing tokens and `shapes`. The file summary, name field, category chips and the "original stays where it is" note are one composable that appears with `AnimatedVisibility` (`fadeIn` + `expandVertically` on `TijoriMotion.spatial`) once a file is chosen. Errors use `AnimatedVisibility`.
3. **Save button.** An in-button `CircularProgressIndicator` (20 dp, stroke 2 dp) cross-fades with the label.
4. **Components/formatters.** Chip labels use `DocCategory.displayName()` and the size uses `formatFileSize` (the local `formatSize` and label expression are deleted); `TijoriTopBar` replaces the raw `TopAppBar`.
5. **Performance.** Extract the details block as its own composable taking primitive parameters, so keystrokes in the name field do not recompose the picker card. Check `AddUiState` (holds `Uri`, H6) in the Setup R report and only change it if the report proves churn.

**Validate:**
- From the repository root run `G(:app:assembleDebug :app:lintDebug)`, expect `BUILD SUCCESSFUL`, lint errors = 0.
- Run `grep -nE "formatSize|replaceFirstChar" app/src/main/java/com/mjolnir/tijori/ui/add/`; expect no match.
- Run Setup R and record the report excerpt in `add.md`.

**Complete when:** the user confirms that with the keyboard open the Save button is reachable, picking a PDF and an image reveals the details with animation, an unsupported file and an oversized file show the error, saving returns to Home with the new document, and rotation preserves state.

### 10. Settings

**Task ID:** `T9`
**Depends on:** `T1, T2, T4`
**Prerequisites:** T1, T2, T4.
**Files and symbols:**
- `ui/settings/SettingsScreen.kt` (`SettingsScreen`, `SwitchRow`)
- `ui/settings/SettingsViewModel.kt`
- new `docs/ui-modernization/settings.md`

**Implementation:**
1. **H5.** Add an immutable `SettingsUiState(account, autoBackup, wifiOnly, backupReady, biometric, biometricAvailable, lockTimeoutMs, blockScreenshots)` to the ViewModel, built with `combine` over the existing flows and exposed with `stateIn(WhileSubscribed(5_000))`. The screen uses one `collectAsStateWithLifecycle`, replacing the six at `SettingsScreen.kt:46–51`. All setters keep their current behavior.
2. **Components.** `TijoriTopBar` with a pinned scroll behavior; sections and rows from `SettingsSectionHeader`, `SettingsRow`, `SwitchSettingsRow`. The local `SwitchRow` and `Header` are deleted. The auto-lock picker keeps a dialog, with rows as `Modifier.selectable(role = Role.RadioButton)` (one click handler per row).
3. **Insets and tokens (AC2).** The scrolling column gets navigation-bar inset padding; row and section spacing use tokens.
4. **Motion.** Disabled-row dimming animates (inside `SettingsRow`); dialogs use the default M3 motion.

**Validate:**
- From the repository root run `G(:app:assembleDebug :app:lintDebug)`, expect `BUILD SUCCESSFUL`, lint errors = 0.
- Run `grep -c "collectAsStateWithLifecycle" app/src/main/java/com/mjolnir/tijori/ui/settings/SettingsScreen.kt`; expect `1`.

**Complete when:** the user confirms every toggle persists across relaunch, the auto-lock picker changes the lock delay, the "Block screenshots" toggle takes effect immediately, the disabled backup rows dim and re-enable after setup, and the TalkBack/accessibility label for each switch row reads as one toggle.

### 11. Change PIN

**Task ID:** `T10`
**Depends on:** `T5`
**Prerequisites:** T5 (`PinPad`, `formatWait`).
**Files and symbols:**
- `ui/settings/ChangePinScreen.kt` (`ChangePinScreen`)
- `ui/settings/ChangePinViewModel.kt` (`ChangePinUiState`)
- new `docs/ui-modernization/change-pin.md`

**Implementation:**
1. Use `PinPad` and `TijoriTopBar`; the screen imports `formatWait` from its new home.
2. Add `errorTick: Int` to `ChangePinUiState`, incremented on a wrong current PIN, so the pad shakes like the lock screen.
3. The step title uses `AnimatedContent(targetState = step)` with `TijoriMotion.forward()` for CURRENT → NEW → CONFIRM and fade-through for the restart after a mismatch.
4. The layout gets safe-drawing padding and spacing tokens (replaces the 6 `.dp` literals).

**Validate:** From the repository root run `G(:app:assembleDebug :app:lintDebug)` and expect `BUILD SUCCESSFUL` with lint errors = 0.
**Complete when:** the user confirms wrong current PIN → shake and attempts counter, lockout countdown, weak PIN rejected, mismatch restart, success toast, and unlocking with the new PIN.

### 12. Account and backup

**Task ID:** `T11`
**Depends on:** `T1, T2, T4`
**Prerequisites:** T1, T2, T4.
**Files and symbols:**
- `ui/auth/AuthScreen.kt` (`AuthScreen`)
- `ui/backup/BackupSection.kt` (`BackupSection`, `PassphraseDialog`)
- `ui/backup/BackupViewModel.kt` (`BackupUiState.progress`)
- new `docs/ui-modernization/account.md`

**Implementation:**
1. **Account header.** A tonal card with a circular initial avatar (first letter of the name or email, token colors) and the account text; the signed-out state keeps the optional-sign-in message and the "Skip for now" action. Signed-in/signed-out is an `AnimatedContent` keyed by presence of the account (`contentKey`).
2. **Backup panel.** A card whose content is an `AnimatedContent(contentKey = phase)`. Upload and restore progress becomes determinate: replace `progress: String?` with `progress: BackupProgress?(done, total, label)` in `BackupUiState`, shown with a `LinearProgressIndicator(progress = { animated fraction })`. Messages and errors use `AnimatedVisibility`.
3. **Passphrase dialog.** The content scrolls and uses `imePadding()` so both fields stay visible with the keyboard open. The existing warning text and in-memory-only passphrase handling are unchanged.
4. **Hierarchy and tokens.** Primary action = `Button`, secondary = `OutlinedButton`, tertiary = `TextButton`; spacing tokens replace the 13 `.dp` literals; `TijoriTopBar` replaces `TopAppBar`.
5. **H6.** Check `BackupUiState` (holds `IntentSender`) in the Setup R report. Move `consent` out of state into a one-shot channel **only if** the report proves it causes avoidable recomposition. Sign-out behavior stays as is (no new confirmation).

**Validate:** From the repository root run `G(:app:assembleDebug :app:lintDebug)` and expect `BUILD SUCCESSFUL` with lint errors = 0; run Setup R and record the `BackupSection`/`AuthScreen` report excerpts in `account.md`.
**Complete when:** the user confirms, in the states reachable without a working Google sign-in (signed-out view, unconfigured-state message, layout with large font scale), that the panels render and animate correctly, and that when sign-in works the signed-in header, passphrase dialog (keyboard open), progress bar and messages behave as before. If sign-in is still blocked, record "signed-in flows unverified" in `account.md` and do not claim them verified.

### 13. Shared-element transitions: Home → Detail and FAB → Add

**Task ID:** `T12`
**Depends on:** `T3, T6, T7, T8`
**Prerequisites:** T3 (infrastructure), T6, T7, T8 (the three screens are final).
**Files and symbols:**
- `ui/home/HomeScreen.kt` (card thumbnail, FAB)
- `ui/detail/DocumentDetailScreen.kt` (viewer container)
- `ui/add/AddDocumentScreen.kt` (screen root)
- `ui/navigation/TijoriNavHost.kt` (per-entry `NavDisplay.transitionSpec` metadata for `AddRoute`)
- new `docs/ui-modernization/shared-elements.md`

**Implementation:** Work in two steps and verify the first on the phone before starting the second (this is the bounded proof for the pair).
1. **Home → Detail.** The thumbnail box in `DocumentCard` and the viewer container in `DocumentDetailScreen` (zoom image area or first PDF page) both get `Modifier.documentSharedBounds(DocumentSharedKey(docId))`. Resize mode is `ScaleToBounds(ContentScale.Fit)`. Keep `animateItem()` on the card itself. If it conflicts visibly with the shared bounds, apply `skipToLookaheadSize`/`renderInOverlayDuringTransition` before dropping any animation.
2. **FAB → Add** (container transform). The FAB and the root surface of `AddDocumentScreen` share `FabSharedKey` with shape morphing and clip-in-overlay; `AddRoute` declares its enter/exit through `NavDisplay.transitionSpec` metadata (fade-through for the remaining content).
3. Reduce-motion correctness: with the system animation scale at 0, both navigations complete instantly with correct final state.

**Validate:**
- From the repository root run `G(:app:assembleDebug :app:lintDebug)`, expect `BUILD SUCCESSFUL`, lint errors = 0.
- With the phone connected run `adb shell settings put global animator_duration_scale 0`; the user opens a document and the Add screen, and both open correctly with no animation. Then run `adb shell settings put global animator_duration_scale 1` to restore.

**Complete when:** the user confirms the thumbnail visibly grows into the viewer and shrinks back on back and on predictive-back, the FAB expands into the Add screen and contracts back, the transition is correct for both a PDF and an image document, there is no flicker or wrong-element jump, and `shared-elements.md` records the result. If either transition cannot be made correct within the repair allowance, apply the pre-authorized fallback in Allowed deviations.

### 14. Final regression, release verification and documentation

**Task ID:** `T13`
**Depends on:** `T5, T6, T7, T8, T9, T10, T11, T12`
**Prerequisites:** all slices integrated.
**Files and symbols:** new `docs/ui-modernization/summary.md`; fixes only for regressions found here.
**Implementation:** Run Final validation, compare against `baseline.md` for every screen, record per-screen before/after, remaining intentional deviations, and any unverified (user or sign-in-dependent) checks in `summary.md`, and fix any regression found within the owning slice's files.
**Validate:** the Final validation section below, in full.
**Complete when:** all Final validation checks pass or are explicitly recorded as unverified with a reason, and `summary.md` exists.

## Acceptance coverage

| Acceptance criterion | Slice | Verification |
| --- | ---: | --- |
| AC1 Full light/dark roles, AA contrast, type scale, shapes, spacing | 2 (T1) | `ColorContrastTest` passes (both schemes); `assembleDebug`/`lintDebug` |
| AC2 Edge-to-edge and IME correct on every screen; night-aware window | 2 (T1), 6 (T5), 7 (T6), 8 (T7), 9 (T8), 10 (T9), 11 (T10), 12 (T11) | Each slice's device checklist (gesture-nav and keyboard cases); T1 dark-mode launch check; Final grep for inset APIs |
| AC3 Shared components used; duplicates removed | 5 (T4), 6–12 | `DocFormatTest`; per-slice `grep` for deleted helpers; Final grep |
| AC4 Cohesive motion; instant lock; works with animations off | 3 (T2), 4 (T3), 6–13 | T3 transition checklist; T5 instant-lock check; T12 shared-element and animation-scale-0 checks; Final `tween/spring` grep |
| AC5 Baseline recorded; before/after per screen | 1 (T0), 6–13 | `baseline.md`; each `docs/ui-modernization/<slice>.md` |
| AC6 Hotspots fixed or justified; no regressions | 6 (T5), 7 (T6), 8 (T7), 9 (T8), 10 (T9), 12 (T11), 14 | H3/H4 greps (T7); H1/H2 report check (T6); H5 grep (T9); `gfxinfo` no worse than baseline; Final report diff |
| AC7 Independent per-screen slices | 6–12 | Disjoint file sets per slice; per-slice `docs` and device checklist |
| AC8 Behavior parity | 6–14 | Per-slice device checklists; Final full-app walkthrough |
| AC9 Security invariants unchanged | 6 (T5), 14 | T5 instant-lock check; Final `FLAG_SECURE`/clearMemory grep, release manifest check |

## Final validation

- **Build, lint, tests, release shrinker.** From the repository root, after Setup G, run `G(:app:assembleDebug :app:lintDebug :app:testDebugUnitTest :app:assembleRelease -PcomposeReports=true)` at the integrated delivery candidate; expect `BUILD SUCCESSFUL`, lint errors = 0 and warnings ≤ the T0 count, all unit tests passing, and R8 completing without missing-class errors.
- **Static invariants** (from the repository root; each must print nothing unless stated):
  - `grep -rnE "private fun formatSize|private fun DocCategory.label|replaceFirstChar" app/src/main/java/com/mjolnir/tijori/ui`
  - `grep -rnE "\b(tween|spring|keyframes)\(" app/src/main/java/com/mjolnir/tijori/ui | grep -v "/ui/motion/"`
  - `grep -rnE "graphicsLayer\((scaleX|scaleY|translationX|translationY|alpha)" app/src/main/java/com/mjolnir/tijori/ui`
  - `grep -rnE "(padding|spacedBy)\([^)]*[0-9]+\.dp|Spacer\(Modifier\.(height|width)\([0-9]+\.dp" app/src/main/java/com/mjolnir/tijori/ui --include=*Screen.kt --include=BackupSection.kt`
  - `grep -rnE "Color\(0x|Color\.(White|Black|Red)" app/src/main/java/com/mjolnir/tijori/ui | grep -v "/ui/theme/"` must show only the documented PDF-page `Color.White` in `ui/detail/`.
  - `grep -n "ExitTransition.None" app/src/main/java/com/mjolnir/tijori/ui/AppRoot.kt` must still match (instant lock).
  - `grep -rn "FLAG_SECURE" app/src/main/java/com/mjolnir/tijori/MainActivity.kt` must still match.
  - `grep -c DebugSeedReceiver` on the release merged manifest (`app/build/intermediates/merged_manifest/release/**/AndroidManifest.xml`) must print `0`.
- **Compiler reports.** Compare each screen's composables in the new `*-composables.txt` against `baseline.md`: every composable that had an `unstable` parameter in the baseline is now `stable` or has a recorded justification; no new `unstable` parameter appears.
- **Jank.** On the phone with 60 seeded documents and a 30-page seeded PDF, run `scripts/ui-perf/jank.sh 20 up` on Home and on Detail; janky-frame % and the 95th/99th percentiles are no worse than baseline.
- **User walkthrough on the phone** (the user supplies the PIN): lock/unlock, add, browse/search/filter, open/zoom/share/delete, settings, change PIN, account screen, plus `adb shell settings put global animator_duration_scale 0` for a no-animation pass (restore with `... 1`). The recorded result goes in `summary.md`. Do not run `connected*AndroidTest` on the phone.
- **Unverifiable here.** Signed-in Google/Drive UI states depend on sign-in, which is currently blocked; record them as unverified rather than passed.

## Review focus

- **Lock timing.** Confirm no lock-direction transition, shared-element overlay or animation delays hiding content when the app locks, and that `AppRoot` plus `ThumbnailLoader.clearMemory()` behavior is unchanged.
- **Foundation ownership.** Confirm screen slices did not edit foundation paths, and that no composable gained a Boolean shape flag where a slot or semantic type fits.
- **State reshaping.** The only ViewModel/state changes are `HomeUiState`/`DocumentCardUi` (T6), `DetailUiState.Pdf` aspect ratios (T7), `SettingsUiState` (T9), `ChangePinUiState.errorTick` (T10) and `BackupUiState.progress` (T11). Confirm each preserves existing behavior.
- **Debug harness leakage.** Confirm the seeder is only under `src/debug` and absent from the release manifest.

## Allowed deviations

- Exact dp, ms, spring and hex values, component names and file splits within the stated contracts, provided the contrast test, grep invariants and checklists still pass.
- A needed icon missing from `material-icons-core` may be added as a vector drawable of ≤ 24 dp. `material-icons-extended` still may not be added.
- `ModalBottomSheet` (T7) may fall back to the existing `AlertDialog` if it needs an experimental API the project cannot opt into cleanly.
- **Pre-authorized shared-element fallback (T12):** if, after the repair allowance, Home → Detail or FAB → Add cannot be made free of flicker or wrong-element jumps, ship that route with the plain `transitionSpec` forward/back from T3 (no shared bounds), and record the reason and evidence in `shared-elements.md`.

## Re-plan triggers

- A screen slice needs a change in `ui/components/**`, `ui/theme/**`, `ui/motion/**` or `ui/format/**`: amend the owning foundation slice (T1–T4) instead of editing it from the screen slice.
- The T0 baseline refutes H1/H2/H5/H6 or shows an unexpected hotspot: re-scope the affected screen slice before implementing it.
- Navigation 3 1.2.2 or Compose animation 1.12.1 behaves differently from the verified source for shared elements inside `LazyVerticalGrid` items (beyond the T12 fallback).
- Any task requires a Compose BOM bump, a new compile dependency, a `compileSdk` change, or a Material 3 Expressive API.
- The JDK needed by the Gradle wrapper is unavailable in the executing environment (Guardrails): stop and report rather than running Gradle directly.
