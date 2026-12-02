# Account and backup (T11)

Base `88566df67893800f2b83807cd19ab6bd533f9e62`, branch `task/ui-t11-account`. Files: `ui/auth/AuthScreen.kt`,
`ui/backup/BackupSection.kt`, `ui/backup/BackupViewModel.kt` (progress type only). Wording, error strings, sign-out
(immediate), and all Drive/consent logic are unchanged. Google sign-in is blocked for the user, so every signed-in flow is
UNVERIFIED.

## What changed

- Account header: tonal `Card` (`primaryContainer`) with a circular initial avatar (first letter of the name, else the email,
  `primary`/`onPrimary`, hidden from TalkBack) and the account text. Signed in vs signed out is an `AnimatedContent` with
  `contentKey = { it != null }`, rendering from the lambda's own target.
- Backup panel: `Card` (`surfaceContainer`); the body is an `AnimatedContent` keyed by the phase group (set-up flow vs READY),
  rendering from the lambda target. Busy spinner, determinate progress, message and error each animate in/out with their gap
  as padding inside the animated item (no `spacedBy` over invisible items).
- Progress: `BackupUiState.progress: String?` became `BackupProgress(label, done, total)` (`@Immutable`); `null` conditions
  are unchanged. `ProgressRow` shows the label above a `LinearProgressIndicator(progress = { fraction })` with
  `fraction` from `animateFloatAsState(TijoriMotion.effects())`, read inside the lambda (deferred). Label is above (not beside)
  the bar so it wraps safely at large font scale.
- Message/error visibility: `AnimatedContent` over the nullable value with `contentKey = { it != null }`; the exiting content
  keeps its own last value, so no remembered copy or non-snapshot write is needed.
- Hierarchy: `Button` primary, `OutlinedButton` secondary (Sign out, Restore), `TextButton` tertiary (Skip, dialog actions).
  `TijoriTopBar` + `BackNavigationIcon`. Spacing from `TijoriTheme.spacing`; only the 48dp avatar size is a named constant.
- Passphrase dialog: texts, warning, `remember` (not saveable) state, `KeyboardType.Password`, `autoCorrectEnabled = false`,
  `PasswordVisualTransformation` and validation flow unchanged. Content is `verticalScroll`. No `imePadding()`: a Compose
  `AlertDialog` window already resizes for the IME (adjustResize, fits system windows), so adding it would likely count the
  inset twice. This is a code-level argument only and is on the device checklist below.
- Insets: `Scaffold(contentWindowInsets = WindowInsets(0))`; the column applies the Scaffold top-bar padding, scrolls, then
  `windowInsetsPadding(safeDrawing.only(Horizontal + Bottom))` (includes IME), so insets are counted once and the content
  runs under the navigation bar. The signed-in `BackupSection` has no insets of its own.
- Consent plumbing (`consent` in state, `LaunchedEffect`, launcher, `withToken`, `onConsentResult`, `consentLaunched`) is
  untouched.
- Spinner inside the sign-in button: 2dp padding became `spacing.xs` (4dp). Signed-out content is top-aligned (the old
  `Arrangement.Center` had no effect inside an unbounded scroll).

## Compiler report (H6; `:app:compileDebugKotlin --rerun -PcomposeReports=true`)

| Item | Before (baseline.md) | After |
| --- | --- | --- |
| `AuthScreen`, `BackupSection`, `PassphraseDialog` | `stable` params (defaulted `viewModel` dynamic) | `restartable skippable`, same |
| `BackupUiState` | `unstable class` (`unstable val consent: IntentSender?`) | unchanged: `unstable`; `progress: BackupProgress?` is `stable` |
| `BackupProgress` | n/a | `stable class` (`label`, `done`, `total`) |
| New private composables | n/a | `SignedOutContent`, `SignedInContent`, `AccountHeader`, `BackupPanel`, `AnimatedNote`, `ProgressRow`: all `restartable skippable`; params only primitives, `BackupPhase`, `BackupProgress?`, `Function0` (all `stable`) |

Evidence for H6: `BackupUiState` is unstable only through `consent`. It is consumed only in `BackupSection` (not passed to
children), which passes stable primitive fields to `BackupPanel`, so the unstable class does not block any child from
skipping. No stability annotation was added to `BackupUiState`, and `consent` was not moved to a channel (lead decision).

## Static checks and validation

All against base 88566df plus the working tree that became the single commit (tree identical except this file).

| Check | Command | Exit | Output / run id |
| --- | --- | --- | --- |
| Tests, debug build, lint | `:app:testDebugUnitTest :app:assembleDebug :app:lintDebug` | 0 | BUILD SUCCESSFUL in 20s; workflow 45b49c192f229bc3717ee406fda15854, run 0002 (run 0001 was an `ExperimentalMaterial3Api` opt-in error, fixed) |
| Lint counts (SARIF) | n/a | n/a | 24 results, 0 errors: `UseKtx` 17, `GradleDependency` 3, `NewerVersionAvailable` 2, `AndroidGradlePluginVersion` 1, `ExportedReceiver` 1; no new rule |
| Setup R | `:app:compileDebugKotlin --rerun -PcomposeReports=true` | 0 | BUILD SUCCESSFUL in 4s; run 0003 |
| Release | `:app:assembleRelease` | 0 | BUILD SUCCESSFUL in 1m; run 0004 |
| tween/spring/keyframes/`Color(0x`, raw-dp padding/spacedBy/Spacer, arrayOfNulls/rememberSaveable greps on the two screen files | grep | 1 (no match) | no output |

## PENDING: user verification (device; not run by the implementer)

PENDING: user verification. Nothing below has been verified.

(a) Possible without a working Google sign-in:
1. Signed-out view: message, "Sign in with Google" button, "Skip for now" (closes the screen), top bar back arrow.
2. In a build without `GOOGLE_WEB_CLIENT_ID`: the "isn't configured" error text shows and the button is disabled.
3. Largest font scale and display size: signed-out text wraps, nothing clipped, scrolls to the end above the navigation bar;
   rotate and check side insets.
4. Dark and light themes: legible tonal colors.
5. Passphrase dialog layout and keyboard (only reachable if backup set-up can start; otherwise it moves to (b)).

(b) UNVERIFIED: depends on Google sign-in:
1. Signed-in header: avatar initial, name, email; fade/size transition when signing in and out.
2. Drive consent flow, set-up, unlock existing backup, restore.
3. Passphrase dialog with the keyboard open: both fields reachable, no double inset gap (confirms no `imePadding()` needed).
4. Determinate progress bar and label for upload/restore; messages and errors appear and disappear smoothly with no stray gap.
5. Phase change (set up to READY) animates; "Back up now" / "Restore from Drive" behave as before.
6. Sign out is immediate and returns to the signed-out content.
