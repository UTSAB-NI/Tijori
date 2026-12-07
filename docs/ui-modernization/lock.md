# T5: Lock screen, PIN pad and app gate

Base `f6a5006c7831a57783ef669f46b264f09d60aa61`. UI-only slice: `LockViewModel`, `BiometricAuth`, `AppViewModel`,
`security/`, `data/` and `domain/` are untouched.

## What changed

- New `ui/components/PinPad.kt`: `PinPad` (composes `PinDots`, an optional `statusContent` slot, `Keypad`),
  public `PinDots` and `Keypad` (still used by `ChangePinScreen`, whose imports were repointed), private `PinDot`
  and `Key`, and `formatWait`. `LockScreen.kt` no longer defines `PinDots`, `Keypad`, `Key` or `formatWait`.
- Insets: the lock column applies `safeDrawingPadding()` before the scroll, so the keypad stays reachable on
  short or landscape screens.
- Tokens: spacing comes from `TijoriTheme.spacing`; key and dot diameters are private constants in `PinPad.kt`.
- Motion (all specs from `TijoriMotion`): key press scale (`animateFloatAsState`, read in `graphicsLayer`);
  dot fill (`animateColorAsState`, read in `drawBehind`) plus a scale pulse (read in `graphicsLayer`); wrong-PIN shake
  and haptic via `animateTo(offsetDp, fastSpatial())` over `shakeOffsetsDp`; prompt swap via
  `AnimatedContent(targetState = mode)` + `fadeThrough()`; message/lockout line via `AnimatedContent` keyed on
  presence (countdown updates in place) inside a fixed-height box so the keypad never jumps.
- `ForgotPinDialog` is a `ConfirmDialog(tone = Destructive)`; wipe behavior and text unchanged.
- `AppRoot`: unlock uses `TijoriMotion.fadeThrough()`; lock stays `ContentTransform(EnterTransition.None, ExitTransition.None)`.

## Compose compiler report

Before (baseline.md, base commit): `LockScreen`, `PinDots`, `Keypad`, `Key`, `ForgotPinDialog` have only `stable`
parameters apart from the defaulted `viewModel`. After (`app-composables.txt`, Setup R):

```
fun ...ui.components.PinPad(
  stable filledCount: Int
  stable enabled: Boolean
  stable onDigit: Function1<Int, Unit>
  stable onBackspace: Function0<Unit>
  stable modifier: Modifier? = @static <expression>
  stable errorTick: Int = @static 0
  stable statusContent: Function2<Composer, Int, Unit>? = @static <expression>
)
fun ...ui.components.PinDots(
  stable filled: Int
  stable modifier: Modifier? = @static <expression>
  stable shakeTrigger: Int = @static 0
)
fun ...ui.components.Keypad(
  stable enabled: Boolean
  stable onDigit: Function1<Int, Unit>
  stable onBackspace: Function0<Unit>
  stable modifier: Modifier? = @static <expression>
)
```

`LockScreen` remembers `onDigit`/`onBackspace`, so a digit entry changes only `filledCount` and `Keypad` skips.

## PENDING: user verification (device checks, not run by the implementer)

1. Unlock by fingerprint and by PIN.
2. 5 wrong PINs: lockout banner and countdown appear; keypad does not jump.
3. "Forgot PIN?" dialog: open and Cancel only (never confirm on the phone).
4. Keypad fully visible with gesture navigation in portrait and landscape.
5. Android Studio Layout Inspector (recomposition counts): typing 3 digits leaves `Keypad` at 0 recompositions.
6. Emulator (`Medium Phone API 37.0`), fresh install: PIN setup works (create, confirm, mismatch, weak PIN rejected).
7. Background the app, return past the timeout: it locks instantly with no fade of document content.
