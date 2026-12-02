# T10: Change PIN screen

Base `69964bf6445d1ab472428aef38136d80a99b0ff9`. UI-only slice. PIN verification, throttling, lockout, weak-PIN
rules, confirm/mismatch flow and every message string are unchanged; `PinStore`, `security/`, `LockViewModel`,
`PinPad.kt`, `ui/lock/` and `TijoriNavHost` are untouched. `ChangePinScreen(onDone, viewModel)` keeps its signature.

## What changed

- `ChangePinViewModel`: only `ChangePinUiState.errorTick: Int = 0`, incremented in the `PinResult.Wrong` branch
  (wrong CURRENT PIN), like `LockUiState.errorTick`.
- `ChangePinScreen`: `PinDots`/`Keypad` replaced by `PinPad(...)`; the message/lockout line is the pad's
  `statusContent` in a private `StatusLine` with a fixed height (`spacing.xxl + spacing.sm`), so the keypad never jumps.
- Top bar: `TijoriTopBar` + `BackNavigationIcon(onClick = onDone)`.
- Insets: `Scaffold(contentWindowInsets = WindowInsets(0))` plus
  `windowInsetsPadding(WindowInsets.safeDrawing.only(Horizontal + Bottom))` on the scrolling column, after the
  Scaffold content padding (same pattern as Settings and Auth). The top bar pads itself for the status bar, so
  Scaffold's `padding.top` (the top-bar height) already includes it; the column handles only horizontal and bottom
  insets (navigation bar, cutout, IME), so nothing is counted twice. (A first version used `safeDrawingPadding()`,
  which added the status bar a second time above the title; fixed.) Not device-verified (see check 7). The column
  still scrolls so the keypad is reachable on short/landscape screens.
- Tokens: all spacing is `TijoriTheme.spacing` (no raw `.dp`).
- Motion: private `StepTitle` uses `AnimatedContent(targetState = step)` rendering from the content lambda's own
  `target`; `TijoriMotion.forward()` when the target step ordinal is greater, otherwise `TijoriMotion.fadeThrough()`
  (mismatch restart CONFIRM to NEW). Status line: `AnimatedContent` keyed on presence + `fadeThrough()`. The
  wrong-current-PIN shake and haptic come from `PinPad(errorTick = ...)`.
- Performance: `onDigit`/`onBackspace` are `remember(viewModel)` lambdas, so `Keypad` skips when only the digit count changes.

## Compose compiler report

Before (baseline.md): `ChangePinScreen` had only `stable` parameters apart from the defaulted `viewModel`;
`ChangePinUiState` stable. After (`app-composables.txt`, `app-classes.txt`, Setup R):

```
restartable skippable fun ui.settings.ChangePinScreen(stable onDone: Function0<Unit>, viewModel: ChangePinViewModel? = @dynamic)
restartable skippable fun ui.settings.StepTitle(stable step: ChangePinStep, stable modifier: Modifier? = @static)
restartable skippable fun ui.settings.StatusLine(stable message: String?, stable modifier: Modifier? = @static)
stable class ui.settings.ChangePinUiState { ... stable val errorTick: Int; <runtime stability> = Stable }
```

All new composables are skippable with stable parameters. The informational "applier inference" note for
`ChangePinScreen.kt:51` remains (Scaffold lambda), as in the baseline.

## PENDING: user verification (device checks, not run by the implementer)

1. Settings > Change PIN: wrong CURRENT PIN shakes the dots with a haptic and shows "Wrong PIN · N attempt(s) left"; N counts down.
2. Keep entering wrong current PINs until lockout: banner "Too many attempts. Try again in ..." with a live countdown; keypad disabled and does not jump; enabled again at 0.
3. Correct current PIN, then a weak new PIN (e.g. 123456 or 111111): rejected with the weak-PIN message, stays at the NEW step.
4. Valid new PIN, then a different confirmation: "PINs didn't match. Start again." and the title returns to the NEW step (fade-through, not slide).
5. Valid new PIN and matching confirmation: "PIN changed" toast, screen closes; lock the app and unlock with the new PIN (old PIN rejected).
6. Step titles slide forward CURRENT to NEW to CONFIRM.
7. Portrait and landscape with gesture and 3-button navigation: top bar clear of the status bar, keypad never under system bars, column scrolls to the keypad on a short screen.
