# Telefy Design System

Single source of truth for colors, type, shape and spacing. New UI code must use
these tokens instead of hardcoded values.

## Tokens

| Layer | Entry point | File |
|---|---|---|
| Color roles | `MaterialTheme.colorScheme.*` | `ui/theme/ThemeManager.kt` |
| Status colors | `MaterialTheme.telefyColors.*` | `ui/theme/SemanticColors.kt` |
| Typography | `MaterialTheme.typography.*` | `ui/theme/Typography.kt` |
| Shapes | `MaterialTheme.shapes.*`, `TelefyCorners.*` | `ui/theme/Shapes.kt` |
| Spacing | `MaterialTheme.spacing.*` | `ui/theme/Spacing.kt` |

## Semantic colors

`success`, `onSuccess`, `successContainer`, `onSuccessContainer`,
`warning`, `onWarning`, `warningContainer`, `onWarningContainer`,
`danger`, `onDanger`, `dangerContainer`, `onDangerContainer`,
`info`, `onInfo`, `infoContainer`, `onInfoContainer`,
`cloud`, `onCloud`, `glassBorder`, `skeleton`.

Dark/light values are chosen from the active scheme's background luminance, and
`cloud` follows the theme's primary color.

## Rules

1. Never write `Color(0xFF…)` in a screen or component. Use a `colorScheme` or
   `telefyColors` role. If no role fits, add one to `TelefySemanticColors`.
2. Never pass `fontSize = ….sp` to `Text`. Use `style = MaterialTheme.typography.*`.
   Exception: emoji glyphs (until they are replaced by vector icons).
3. Use `MaterialTheme.shapes.*` for clipping/rounding; `TelefyCorners` only for
   parameters that require a `Dp`.
4. Use the 4dp spacing scale: `xxs 2 · xs 4 · sm 8 · md 12 · lg 16 · xl 24 ·
   xxl 32 · xxxl 48`.
5. Every theme must be checked in both light and dark variants.

## Migration status

- [x] Token layer (`Typography`, `Shapes`, `Spacing`, `SemanticColors`) wired in `Theme.kt`
- [x] `ui/components/DesignSystemComponents.kt`
- [x] `ui/components/CommonUI.kt`
- [x] `MainActivity.kt` bottom dock, transfer bar, privacy shield
- [x] `HomeScreen.kt` (only exception: Google brand colors in avatar sweep gradient + emoji `fontSize`)
- [x] `CloudDriveScreen.kt` (only exception: `Color.White` / `Color.Black` in media viewer + status scrims; `Color.Transparent`)
- [x] `MediaGalleryScreen.kt` (only exception: `Color.White` on actual `Color.Black` media scrims; `Color.Transparent`)
- [x] `LocalFilesScreen.kt` (only exception: `Color.White` / `Color.Black` in media scrim + checkbox border; `Color.Transparent` tab container)
- [x] `SearchScreen.kt` (only exception: `Color.Transparent` in `TextField`; `Color.White` removed)
- [ ] `ToolsScreen.kt`
- [ ] `SettingsScreen.kt`
- [ ] `DocumentVaultScreen.kt`
- [x] `TeleScan*Screen.kt` (`TeleScanHomeScreen`, `TeleScanMeScreen`, `TeleScanSuiteScreen`, `TeleScanToolsScreen`; only exception: emoji `fontSize`)
- [ ] Remaining dialog components

## Finding leftovers

```sh
rg -n 'Color\(0x' app/src/main/java/com/teledrive/app/ui
rg -n 'fontSize\s*=' app/src/main/java/com/teledrive/app/ui
```
