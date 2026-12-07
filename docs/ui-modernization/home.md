# Home screen (T6)

Base `7c021b5b93977e491779894ebcc440f358c4e384`, branch `task/ui-t6-home`. Files: `ui/home/HomeScreen.kt`,
`ui/home/HomeViewModel.kt`, new `ui/home/DocumentCardUi.kt`. Search (300 ms debounce, `flatMapLatest`), category
filter, `DocRepository` and `ThumbnailLoader` behavior are unchanged.

## What changed

- `DocumentCardUi` (`@Immutable`): id, name, categoryLabel, sizeLabel, dateLabel, isPdf. `HomeViewModel` maps
  `Document` to it with `DocFormat` under `flowOn(Dispatchers.Default)`; `HomeUiState.documents` is
  `List<DocumentCardUi>?` (`null` = loading; `HomeUiState` is `@Immutable`).
- `HomeViewModel.thumbnail(id)` looks the `Document` up in the map from the latest emission and calls
  `ThumbnailLoader.load`; it returns null when the id is gone. The screen remembers the function reference.
- Layout: `Scaffold(contentWindowInsets = WindowInsets(0))`; header respects the top safe-drawing inset, the body the
  horizontal one; grid `contentPadding` bottom is the constant `lg + ExtendedFabHeight + lg` (FAB clearance), and the
  bottom safe-drawing inset (nav bar or IME) comes from a trailing full-span grid spacer that reads it in layout (see
  "Insets and accessibility (fix)"); the FAB gets horizontal and bottom insets itself. Spacing and shapes come from `TijoriTheme.spacing` / `MaterialTheme.shapes`.
- Card: `ElevatedCard` (`shapes.medium`), thumbnail `aspectRatio(4f / 3f)`, PDF/IMG fallback kept, name uses
  `minLines = 2` instead of a fixed height. Grid items: `key = id`, `contentType = "document"`, remembered click lambda.
- Motion (all `TijoriMotion`): `animateItem` (spatial placement, effects fades); thumbnail alpha via
  `animateFloatAsState` read in `graphicsLayer {}`; loading / empty / filter-empty / grid via `AnimatedContent`
  (`fadeThrough`, `contentKey = { it::class }`, content rendered from the lambda target, so an exiting grid keeps its
  items); `ExtendedFloatingActionButton` with `expanded` from `derivedStateOf { firstVisibleItemIndex == 0 }`.
  The empty and no-result states are one `Empty(filtering)` branch, so they update in place without a transition.
- Empty states use `StatusMessage`; local `DATE_FORMAT`, `formatSize`, `label()` deleted. No shared-element tags (T12).

## Insets and accessibility (fix)

- The bottom inset is no longer read in composition. The grid `contentPadding` bottom is constant
  (`lg + ExtendedFabHeight + lg`); a trailing full-span grid item (`Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))`,
  key `bottom-inset`, contentType `inset`) reads the animated inset in layout only, so the IME animation does not
  recompose the grid branch. The spacer is a grid item, so it also adds one `spacedBy(md)` gap of scroll extent
  even when the inset is 0 (harmless). Cards still scroll under the gesture bar; document items keep `key`/`contentType`.
- FAB name: the `Add` icon carries `contentDescription = "Add document"`. This is the actual fix: the first version
  had no accessible name when the FAB was collapsed to its icon. The visible "Add" label keeps a
  `clearAndSetSemantics {}`, which is redundant but harmless: Material3 1.4.0's `ExtendedFloatingActionButton` already
  clears the label's semantics inside its animated `text` slot. The merged node announces "Add document" once when
  expanded and when collapsed (the label is not composed then; the icon name remains).
- Empty-vault text now reads "Tap Add to add your first document. It is encrypted before it is stored."

## Compiler report (Setup R, `:app:compileDebugKotlin --rerun -PcomposeReports=true`)

| Item | Before (baseline.md) | After |
| --- | --- | --- |
| `DocumentCard` param 1 | `doc: Document` unlabeled (unstable class) | `stable card: DocumentCardUi` |
| `DocumentCard` `loadThumbnail` | `suspend (Document) -> Bitmap?` unlabeled | `SuspendFunction1<String, Bitmap?>` still unlabeled (see note) |
| `DocumentCard` `onClick`, `modifier` | stable | `stable onClick: Function0<Unit>`, `stable modifier` |
| `DocumentCard` | restartable | `restartable skippable` |
| `HomeUiState` | runtime, `Uncertain(List)` | `stable class` (`query`, `category` stable; `documents: List<DocumentCardUi>?` runtime) |
| `DocumentCardUi` | n/a | `stable class`, all six fields `stable` |

Note: the compiler report never labels a suspend function type `stable`, so `loadThumbnail` stays unlabeled
(as in the baseline). The card is `skippable`, and the instance passed is remembered per `viewModel`, so under strong
skipping it compares equal across recompositions. H1 is fixed (the unstable `Document` is gone from the card). H2 is
addressed by remembering the reference at the call site; its runtime effect is not measured.

## Static checks

- `grep -rnE "formatSize|DATE_FORMAT|replaceFirstChar" ui/home/`: no output.
- `grep -rnE "\b(tween|spring|keyframes)\(|Color\(0x" ui/home/`: no output.
- Raw-dp padding/spacing grep on `HomeScreen.kt`: no output. Intrinsic sizes are named constants
  (`MinCardWidth`, `ExtendedFabHeight`, `CARD_THUMBNAIL_RATIO`).
- Lint: 0 errors, 23 warnings (baseline 24): `UseKtx` 17, `GradleDependency` 3, `NewerVersionAvailable` 2, `ExportedReceiver` 1.

## PENDING: user verification (device; not run by the implementer)

PENDING: user verification. Nothing below has been verified.

1. gfxinfo, 60 documents (seed per baseline.md step 1: `Seed 01`..`Seed 60`). Unlock, stay on Home, scroll to top, then
   `scripts/ui-perf/jank.sh 20 up` and `scripts/ui-perf/jank.sh 20 down`, three times each; the janky-frame
   percentage must be no worse than the T0 baseline (`baseline.md` section (c), also still PENDING). Before/after: PENDING.
2. Type in search: the grid narrows after about 300 ms; the clear button empties the field.
3. Tap each category chip and "All": the grid filters; no-result shows "No matching documents".
4. Add and delete a document: the grid updates live; cards animate their placement.
5. Thumbnails fade in over the PDF/IMG badge as they load.
6. Scroll down: the FAB collapses to an icon; back at the top it expands to "Add".
7. Empty vault shows "Your vault is empty"; a search with no hits shows "No matching documents".
8. TalkBack: with the grid scrolled so the FAB is collapsed, focus the FAB; it announces "Add document" once. At the top (expanded) it also announces "Add document" once.
9. Tap the search field: the keyboard animates and the last grid row stays reachable above it.
10. Rotate the device: state is kept; cards and FAB clear the system bars and gesture bar; the last row is reachable.
