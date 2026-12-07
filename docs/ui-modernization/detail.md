# T7: Document detail

Base `28f1517715595d7129f2b5fbd320714741c035b3`. Touched: `ui/detail/DocumentDetailScreen.kt`, `PdfPageRenderer.kt`,
`DocumentDetailViewModel.kt` (only `DetailUiState.Pdf` and the off-main aspect-ratio pass).

## What changed

- H3: `ZoomableImage` reads scale/offset only inside `graphicsLayer { }` (`Animatable` scale and `Animatable<Offset>`).
  Pinch 1x..6x, pan clamped to the fitted image bounds, double-tap toggles 1x and 2.5x about the tap point with
  `TijoriMotion.spatial()`. Gesture frames use `snapTo` (undispatched); no value-form `graphicsLayer`.
- H4: `PdfPageRenderer.aspectRatio(index)` is replaced by `aspectRatios(): List<Float>` (one locked pass). The
  constructor stays cheap, so `ThumbnailLoader` is unaffected. The ViewModel calls it once on `Dispatchers.IO` right after
  creating the renderer (renderer closed if it throws) and carries it in `DetailUiState.Pdf(document, renderer, aspectRatios)`.
  The composition never calls the renderer except via `produceState` page renders on `Dispatchers.Default`.
- `PdfViewer`: `items(count, key = { it })`, placeholder uses `aspectRatios[index]`, page fades in (alpha read in
  `graphicsLayer`, `effects()`), page pill reads `pageProvider: () -> Int` (`derivedStateOf`) and shows through
  `AnimatedVisibility` while scrolling (plus 1.2 s linger). Page background stays `Color.White` (paper exception).
  List content padding includes the navigation-bar inset; Scaffold excludes the bottom inset so viewers own it.
- State swap: `AnimatedContent(state, contentKey = { it::class }, fadeThrough())`, content from the lambda target.
- `TijoriTopBar` + `BackNavigationIcon`; share/delete are `ConfirmDialog` (delete `Destructive`, wording unchanged);
  details is a `ModalBottomSheet` (`@OptIn(ExperimentalMaterial3Api)` on `DocumentInfoSheet`, works on 1.4.0) with
  `SettingsRow` label/value rows. Formatting via `DocFormat`; `formatSize`, `DATE_TIME`, label expression deleted.
- Shared-element prep: `ZoomableImage(..., modifier)` and `PdfViewer(..., modifier)` apply the caller modifier at the root.
  `documentSharedBounds` is NOT added (T12). Both are now public so T12 can reuse them. `DocumentDetailScreen` carries a
  screen-level `@OptIn(ExperimentalMaterial3Api)` because `TijoriTopBar`'s `scrollBehavior` type is experimental.
- Unchanged: load/decrypt, in-memory image decode, `decryptToTemp`, `onCleared` (renderer close + `deleteRecursively`),
  share via `FileProvider`, delete order, error messages.

## Fix: details sheet

- The sheet content column scrolls (`verticalScroll(rememberScrollState())`), so every row is reachable on short
  screens; the sheet keeps its own inset handling and the bottom padding.
- Each `MetaRow` uses `clearAndSetSemantics { contentDescription = "$label, $value" }`: one node announced label first
  ("Name, <value>"), while the visual layout (value headline, label supporting) is unchanged.

## Compose compiler report (Setup R)

| Symbol | Before (baseline.md) | After |
|---|---|---|
| `ZoomableImage` | `unstable bitmap: Bitmap` | `bitmap: ImageBitmap` (not `unstable`; runtime-checked), restartable skippable |
| `PdfViewer` | `renderer` unlabeled | `renderer`, `aspectRatios: List<Float>` unlabeled (runtime), restartable skippable |
| `DocumentDetailScreen` | stable params + defaulted `viewModel` | same |
| `DetailUiState.Image` | unstable (`Bitmap`) | unstable (unchanged; state holder only, bitmap is converted with `remember` before reaching the composable) |
| `DetailUiState.Pdf` | runtime (`PdfPageRenderer`, `Document`) | runtime, plus `aspectRatios: List<Float>` |
| `PageIndicator`, `ScrollingPageIndicator`, `PdfPage` | n/a | all params stable (provider is `Function0<Int>`) |

No stability annotations added.

## PENDING: user verification (device checks, not run by the implementer)

1. 30-page seeded PDF: `scripts/ui-perf/jank.sh 20 up` before (base) and after; janky-frame % no worse than baseline.
2. Image: pinch, pan (cannot leave image bounds), double-tap in and out; smooth.
3. PDF: scroll shows "n / total" pill while scrolling and fades after; pages fade in; last page clears the gesture bar.
4. Details sheet, Share (warning then chooser), Delete (confirm, returns to Home).
5. Loading fades into content; damaged document shows the decrypt error text.
6. Rotation on image and PDF.
7. Details sheet in landscape: scroll and reach every row, including Updated and Backup.
8. TalkBack on the sheet reads "Name, <value>" (label then value) for each row.
