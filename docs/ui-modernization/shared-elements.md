# Shared-element transitions (T12)

Status: implemented to the documented API; visual correctness is PENDING user verification (it
cannot be observed from the build environment). No fallback was taken.

## What was implemented

| Route pair | Shared key | Home/source side | Destination side |
|---|---|---|---|
| Home -> Detail (and back) | `DocumentSharedKey(docId)` | thumbnail `Box` in `DocumentCard` (`HomeScreen.kt`) | persistent state container (`AnimatedContent`) under the Scaffold in `DocumentDetailScreen.kt` |
| Home FAB -> Add (and back) | `FabSharedKey` | `ExtendedFloatingActionButton` in `HomeScreen.kt` | `Scaffold` root of `AddDocumentScreen` |

- `ui/motion/SharedTransition.kt`: `documentSharedBounds(key, resizeMode, clipShape)` now
  defaults to `ScaleToBounds(ContentScale.Fit, Center)`, animates bounds with
  `TijoriMotion.spatial()` through a `BoundsTransform`, and optionally clips to a shape while in
  the overlay (`OverlayClip(shape)`). It still returns the receiver unchanged when
  `LocalSharedTransitionScope` is null and reads `LocalNavAnimatedContentScope` only after that
  check. The thumbnail/viewer use scale-to-bounds Fit; the FAB uses scale-to-bounds Fit with the
  large shape as overlay clip; the Add root uses `RemeasureToBounds` (the screen reflows to the
  animating bounds instead of stretching) with the same clip shape, which morphs the rounded FAB
  into the screen.
- `TijoriNavHost.kt`: `entry<DetailRoute>` and `entry<AddRoute>` carry metadata
  `NavDisplay.transitionSpec + popTransitionSpec + predictivePopTransitionSpec`, all
  `TijoriMotion.fadeThrough()`, so the slide does not fight the shared bounds. Other routes keep
  the global slides. `rememberNavBackStack(HomeRoute)`, both decorators, `onBack`, the
  `showAuthIntro` effect and all callbacks are unchanged.
- `DocumentCard` keeps `Modifier.animateItem(...)`; no `skipToLookaheadSize` was needed or added
  (decision pending the on-device check below).
- The FAB tag sits after `windowInsetsPadding`, and the Detail tag after the Scaffold
  padding, so the shared bounds are the visible content area, not the inset area.

## API / sample references followed

- Navigation 3 UI 1.2.2 sources: `NavDisplay.transitionSpec/popTransitionSpec/predictivePopTransitionSpec`
  (`Map<String, Any>` metadata, combined with `+`), entry `metadata` parameter; precedence
  "transitioning NavEntry.metadata > Scene.metadata > NavDisplay defaults".
- Sample `SceneNavSharedElementSample` (`SharedTransitionLayout` around `NavDisplay`, keyed shared
  modifier using `LocalNavAnimatedContentScope.current`); here `SharedTransitionLayout` already wraps
  `NavDisplay(sharedTransitionScope = this)` from T3.
- Compose Animation 1.10 `SharedTransitionScope.sharedBounds(... boundsTransform, resizeMode,
  clipInOverlayDuringTransition)`, `ResizeMode.scaleToBounds/RemeasureToBounds`, `OverlayClip(shape)`.

## Crash-safety analysis

`LocalNavAnimatedContentScope` throws outside a nav entry. `documentSharedBounds` reads it only
after `LocalSharedTransitionScope` is non-null; that local is provided only inside
`TijoriNavHost`'s `NavDisplay` subtree. Every tagged composable (`DocumentCard` thumbnail and the
FAB inside `HomeScreen`, the state container in `DocumentDetailScreen`, the root of `AddDocumentScreen`) is
composed in the content lambda of `entry<HomeRoute>`, `entry<DetailRoute>` or `entry<AddRoute>`.
Where it might not hold: `HomeScreen`'s FAB and cards are not in dialogs or sheets; the Detail
info bottom sheet and dialogs are not tagged. Previews and tests have no shared scope, so the
modifier is a no-op there. The Detail tag sits on the persistent `AnimatedContent` container under the Scaffold (inside
`entry<DetailRoute>`), not on the viewers, because the screen starts in `Loading` and the viewers
exist only after decrypt and decode (about 100-400 ms, longer than the transition). The container is
composed from the first frame, so the shared bounds always have a target; the loading, error and
loaded states (including the loading spinner) all carry the tag and the viewer fades in inside it.
The tag follows `padding(padding)` and the modifier does not change layout, so the loaded content is
laid out exactly as before; the container is the area under the top bar, which is the viewer area
(the image viewer additionally keeps its own `navigationBarsPadding`, so the container is larger than
the Fit-scaled image by at most the navigation-bar inset). Shared overlays are in memory
only; locking stays instant because the lock gate is outside `NavDisplay`.

## Fallback

None taken. If any item below fails and cannot be repaired, the pre-authorized fallback is to drop
the tag for that route (cross-fade only) and record the reason here.

## PENDING: user verification

1. Image document: from Home tap its card. The thumbnail grows into the viewer. Press back, then
   repeat and use the predictive-back gesture: it shrinks back into the same card.
2. PDF document: repeat step 1.
3. Tap the Add FAB: it expands into the Add screen with rounded corners flattening out. Back (button
   and gesture): it contracts into the FAB.
4. Open a LARGE photo and a multi-page PDF: confirm the thumbnail grows into the screen even while
   the document is still loading, and the content then fades in inside it.
5. Check for flicker, a wrong-element jump (another card moving), or a clipped or stretched screen
   during all of the above. Note whether `animateItem` on the card visibly conflicts.
6. `adb shell settings put global animator_duration_scale 0`: open a document and Add; both
   complete instantly with the correct final state. Restore with
   `adb shell settings put global animator_duration_scale 1`.
7. Open a document, then lock the app (screen off/lock action): the lock screen shows instantly.
