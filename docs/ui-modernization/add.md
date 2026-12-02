# Add document screen (T8)

Base `f399e796d9c41baf68a7aaa45fa6e6f04529ec89`, branch `task/ui-t8-add`. Files: `ui/add/AddDocumentScreen.kt`
only. `AddDocumentViewModel` and `AddUiState` are unchanged; the picker contract (`OpenDocument` with
`application/pdf`, `image/*`), `onFilePicked` / `onNameChange` / `onCategoryChange` / `save`,
`LaunchedEffect(state.saved)`, all error strings and the `Encrypt & save` label are unchanged.

## What changed

- `AddDocumentScreen(onDone, modifier = Modifier, viewModel)`: `modifier` applied at the `Scaffold` root (no
  `documentSharedBounds` yet; that is T12). `TijoriTopBar` with `BackNavigationIcon(onClick = onDone)`.
- Insets (AC2): `Scaffold(contentWindowInsets = WindowInsets(0))` (the top bar handles the status bar). The body is
  one `windowInsetsPadding(WindowInsets.safeDrawing.only(Horizontal + Bottom))` applied outside `verticalScroll`.
  `safeDrawing` unions system bars, cutout and IME by taking the max per side, so nothing is counted twice, and the
  scroll viewport shrinks above the keyboard so the name field and `Encrypt & save` stay reachable.
- `FilePickerCard`: `OutlinedCard` (`shapes.large`) with `Icons.Filled.Add` and "Choose file (PDF or image)" / "Change file".
- `FileDetails` (file summary via `formatFileSize`, note, name field, chip row via `DocCategory.displayName()`) is one
  composable shown with `AnimatedVisibility` (`fadeIn(effects) + expandVertically(spatial)` and the matching exit).
  `ErrorText` is an `AnimatedContent` (`fadeThrough`,
  `contentKey = { it != null }`) rendering from the lambda target, so the message stays during the exit with no
  non-snapshot state written in composition.
- Spacing: the outer column has no `spacedBy`; `FileDetails`, the error and Save each carry a `spacing.lg` top gap
  inside their own animation, so with nothing visible picker-to-Save is one `lg` (as before T8) and the gap
  animates in and out with each item.
- `SaveButton`: `CircularProgressIndicator` (20 dp, 2 dp stroke, named constants) cross-fades with the label
  (`AnimatedContent`, `TijoriMotion.fadeThrough()`); enabled state is still `canSave`.
- Local `formatSize` and the `replaceFirstChar` label are deleted. Spacing from `TijoriTheme.spacing`; motion only via `TijoriMotion`.

## Compiler report (Setup R, `:app:compileDebugKotlin --rerun -PcomposeReports=true`)

| Item | Before (baseline.md) | After |
| --- | --- | --- |
| `AddDocumentScreen` params | `onDone` stable, `viewModel` defaulted | `stable onDone`, `stable modifier`, `viewModel` defaulted; `restartable skippable` |
| `FilePickerCard` | n/a | `stable hasFile`, `stable onClick`, `stable modifier`; `restartable skippable` |
| `FileDetails` | n/a | all 7 params `stable` (String, Long, String, `DocCategory`, two `Function1`, `Modifier`); `restartable skippable` |
| `ErrorText`, `SaveButton` | n/a | all params `stable` (`ErrorText`: `error: String?`, `modifier`); `restartable skippable` |
| `AddUiState` (H6) | **unstable** (`uri: Uri?`) | still unstable (`uri`); not changed (ViewModel file is not owned by T8) |

H6 is worked around, not fixed: no child receives `AddUiState`; the screen passes only primitive fields and
remembered callbacks, so a keystroke recomposes `AddDocumentScreen` and `FileDetails` (name changed) but skips
`FilePickerCard`, `ErrorText` and `SaveButton`. Runtime recomposition counts are not measured.

## Static checks

- `grep -nE "formatSize|replaceFirstChar"`: no output.
- `grep -nE "\b(tween|spring|keyframes)\(|Color\(0x"`: no output.
- Raw-dp padding/spacing grep: no output (only `SaveSpinnerSize`, `SaveSpinnerStroke` constants use `.dp`).
- `grep -nE "contentWindowInsets|safeDrawing"`: both match; `grep -nE "imePadding|WindowInsets.navigationBars"`: no output.
- Lint: 0 errors, 23 warnings (baseline 24): `UseKtx` 17, `GradleDependency` 3, `NewerVersionAvailable` 2, `ExportedReceiver` 1.

## PENDING: user verification (device; not run by the implementer)

PENDING: user verification. Nothing below has been verified.

1. Home -> Add (FAB). Pick a PDF: the details section fades and expands in; the card label becomes "Change file"; name is pre-filled.
2. Repeat with an image.
3. Tap the Name field so the keyboard opens: the field and `Encrypt & save` stay reachable (scroll if needed); nothing is hidden behind the keyboard or the navigation bar.
4. Pick an unsupported file (e.g. a .txt/.zip via the picker): "Only PDF and image files are supported" fades in. Pick a file over 25 MB: "File is larger than 25 MB".
5. Change category chips (row scrolls horizontally); clear the name: Save is disabled.
6. Tap `Encrypt & save`: the label cross-fades to a spinner, then the app returns to Home with the new document.
7. Back arrow returns to Home without saving.
8. Rotate while a file is chosen and while the keyboard is open: state is kept; content clears the system bars and cutout.
