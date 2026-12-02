# Settings screen (T9)

Base `f535b0a634ccc9f959c942d3e0d8ef45ec0399d9`, branch `task/ui-t9-settings`. Files: `ui/settings/SettingsScreen.kt`,
`ui/settings/SettingsViewModel.kt`. Setter behavior, rows, texts, disabled conditions and navigation callbacks are unchanged.

## What changed

- H5: `SettingsUiState` (`@Immutable`) built by `combine` over account, autoBackup, wifiOnly, backupReady, biometric,
  lockTimeoutMs, blockScreenshots; `stateIn(WhileSubscribed(5_000), initialState())` with the initial value computed
  synchronously, so the first frame has real values. The screen has one `collectAsStateWithLifecycle` call.
- `backupReady` was a property re-read each recomposition. It is now a `MutableStateFlow` in the combine;
  `refreshBackupReady()` sets it from `backup.isSetUp` and the screen calls it from `LifecycleResumeEffect(Unit)`, so
  returning from Account after setting up backup enables the backup rows.
- Preferences that can change outside this screen: `autoBackupEnabled`, `wifiOnly` and `biometricEnabled` are written only by
  this ViewModel (grep of `app/src/main`: other code only reads them). `lockTimeoutMs`, `blockScreenshots` (SecurityPrefs
  flows) and `account` (AuthManager flow) are already flows. `backup.isSetUp` (`crypto.hasKey()`) is the only value
  changed elsewhere (Account/Backup screen), hence the refresh.
- Components: `TijoriTopBar` + `BackNavigationIcon` with `pinnedScrollBehavior` and `nestedScroll`; `SettingsSectionHeader`,
  `SettingsRow`, `SwitchSettingsRow` (the row owns the disabled semantics and the single dimming; the inner `Switch` does
  not receive `enabled`, so a disabled row is not dimmed twice). Local `Header` and `SwitchRow` deleted.
- Insets: `Scaffold(contentWindowInsets = WindowInsets(0))`; the scroll column applies the Scaffold top-bar padding, then
  `windowInsetsPadding(safeDrawing.only(Horizontal + Bottom))` inside the scroll, so nothing is counted twice and the last row
  clears the navigation bar (the top inset is handled by the top bar).
- Auto-lock dialog: each option row is `selectable(role = Role.RadioButton)` with `RadioButton(onClick = null)`: one click
  handler per row. Same options and selection/dismiss behavior.
- No raw dp, no animation specs, no `Color(0x...)` in the screen.

## Compiler report (`:app:compileDebugKotlin --rerun -PcomposeReports=true`)

| Item | Before (baseline.md) | After |
| --- | --- | --- |
| `SettingsScreen` | `stable` params, six collectors | `restartable skippable`, `stable` callbacks, `viewModel` dynamic default, one collector |
| `SettingsUiState` | n/a | `stable class` (`account: UserAccount?` is `runtime`, rest `stable`) |
| `Header`, `SwitchRow` | restartable composables | removed |

## Static checks

- `collectAsStateWithLifecycle` in `SettingsScreen.kt`: `grep -c` prints 2 (one import line, one call); there is one collector.
- Header/SwitchRow, tween/spring/keyframes/Color(0x, raw-dp padding greps: no output. `refreshBackupReady` matched at line 57.
- Lint (SARIF, debug): 24 results, all existing rules (`UseKtx` 17, `GradleDependency` 3, `NewerVersionAvailable` 2,
  `AndroidGradlePluginVersion` 1, `ExportedReceiver` 1); no errors, no new rule.

## PENDING: user verification (device; not run by the implementer)

PENDING: user verification. Nothing below has been verified.

1. Toggle Automatic backup (after backup is set up), Wi-Fi only, Fingerprint unlock and Block screenshots, force-stop and relaunch:
   each toggle keeps its state.
2. Tap Auto-lock, choose another option: the dialog closes, the subtitle updates, and the app locks after that delay in the background.
3. Toggle Block screenshots: the effect (screenshot blocked / recents preview) is immediate.
4. With backup not set up: the backup rows are dimmed and disabled. Open Account, set up backup, go back: the rows are enabled without leaving Settings.
5. With TalkBack, each switch row is read and toggled as one control (no separate inner switch focus).
6. Scroll the page: the top bar stays pinned; the last row clears the gesture/navigation bar; rotate and check side insets.
