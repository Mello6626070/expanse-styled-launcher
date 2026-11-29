# Multi-use category workspaces and dynamic rail design specification

Date: 2026-11-29
Target platform: Android 10+ (`minSdk = 29`, `compileSdk = 35`, `targetSdk = 35`)
Stack: Native Kotlin, Jetpack Compose, Jetpack DataStore, Kotlinx Serialization, MapLibre Android SDK

## Overview and goals

This specification redesigns the launcher from five fixed screens (`HOME`, `NAV`, `DRAWER`, `NOTIFICATIONS`, `CONTROLS`) into a multi-use, category-driven terminal. Categories move into a horizontal icon strip directly above the bottom `ArcDock`, and the left sidebar (`LeftRail`) becomes a dynamic column of apps and launcher tools tailored to the active category.

Core goals:
- Replace the fixed five-button left rail with a horizontal `CategoryStrip` above `ArcDock` hosting nine default categories (`home`, `comms`, `social`, `media`, `web`, `files`, `nav`, `system`, `finance`) plus user-created custom categories.
- Drive `LeftRail` dynamically from the active category's `railItems`, displaying a variable number of apps, dynamic shortcuts, custom Android intents, and built-in launcher tools.
- Adapt center modules, filtered inline notifications, optional theme overrides, optional auto-DND focus rules, and `ArcDock` shortcuts per category.
- Keep a dedicated global `Notifications` view accessible from a `TopStatusBar` alerts badge and the `Home` priority alerts card, and remove the swipe-down notification gesture from `HomeScreen`.
- Provide built-in multi-use modules (`FOCUS_TIMER`, `SCRATCHPAD`, `WEB_SEARCH_BOOKMARKS`, `STORAGE_SUMMARY`) and `RunIntent` hooks so custom tools and self-built apps can live in any category.

## Domain model and persistence

### Category and workspace models

Update `app/src/main/java/com/handterminal/launcher/domain/model/TerminalModels.kt` to replace `ScreenView` as the top-level workspace driver with a data-driven category model:

- **`LauncherTool` enum**: built-in launcher views and inline utilities (`ALL_APPS`, `NOTIFICATIONS`, `CONTROLS`, `SETTINGS`, `CATEGORY_EDITOR`, `FOCUS_TIMER`, `SCRATCHPAD`, `WEB_SEARCH`, `STORAGE_VIEW`, `WEATHER_DRAWER`).
- **`CategoryModule` enum**: composable center workspace blocks (`CLOCK_HEADER`, `DEVICE_TELEMETRY`, `PRIORITY_ALERTS`, `CATEGORY_NOTIFICATIONS`, `ACTIVE_MEDIA`, `MEDIA_VOLUME`, `FOCUS_TIMER`, `SCRATCHPAD`, `WEB_SEARCH_BOOKMARKS`, `STORAGE_SUMMARY`, `NAV_MAP`, `HARDWARE_CONTROLS`, `PINNED_APPS`, `CATEGORY_APPS`).
- **`RailItem` sealed interface**:
  - `LaunchApp(packageName: String, activityName: String = "", label: String)`
  - `OpenTool(tool: LauncherTool, label: String)`
  - `LaunchShortcut(packageName: String, shortcutId: String, label: String)`
  - `RunIntent(label: String, uriOrAction: String, packageName: String = "")`
- **`LauncherCategory` data class**:
  - `id: String` (slug such as `"home"`, `"comms"`, `"social"`, `"media"`, `"web"`, `"files"`, `"nav"`, `"system"`, `"finance"`, or generated custom ID)
  - `label: String`
  - `iconKey: String`
  - `visible: Boolean = true`
  - `themeOverride: TerminalThemeId? = null`
  - `autoDnd: Boolean = false`
  - `leftDockOverride: DockAction? = null`
  - `rightDockOverride: DockAction? = null`
  - `modules: List<CategoryModule>`
  - `railItems: List<RailItem>`
- **`DockAction` extension**: keep `LaunchApp` and add `OpenTool(tool: LauncherTool)` and `OpenCategory(categoryId: String)`. Map any persisted legacy `OpenScreen` strings during DataStore decoding (`HOME` -> `OpenCategory("home")`, `NAV` -> `OpenCategory("nav")`, `DRAWER` -> `OpenTool(LauncherTool.ALL_APPS)`, `NOTIFICATIONS` -> `OpenTool(LauncherTool.NOTIFICATIONS)`, `CONTROLS` -> `OpenTool(LauncherTool.CONTROLS)`).
- **`FocusZone` enum**: extend to `RAIL`, `CATEGORY_STRIP`, and `CONTENT`.
- **`LauncherUiState` updates**: replace `activeScreen` with `activeCategoryId: String = "home"` and `activeToolOverlay: LauncherTool? = null`, add `focusTimer: FocusTimerState`, `scratchpadText: String`, `webBookmarks: List<WebBookmark>`, `dndManagedByCategory: Boolean = false`, and `dndPreCategoryEnabled: Boolean = false`.

### Default 9 categories

`DefaultCategories` seeds nine built-in categories (and exposes `FOCUS_TIMER`, `SCRATCHPAD`, and `RunIntent` in `CategoryEditor` for any existing or custom category):

1. `home` (`HOME`): modules `[CLOCK_HEADER, DEVICE_TELEMETRY, PRIORITY_ALERTS, PINNED_APPS]`; rail `[ALL_APPS, CONTROLS, SCRATCHPAD, SETTINGS]`.
2. `comms` (`COMMS`): modules `[CATEGORY_NOTIFICATIONS, CATEGORY_APPS]`; rail populated from top messaging/dialer apps plus quick contacts/shortcuts.
3. `social` (`SOCIAL`): modules `[CATEGORY_NOTIFICATIONS, CATEGORY_APPS]`; rail populated from top social apps plus `FOCUS_TIMER`.
4. `media` (`MEDIA`): modules `[ACTIVE_MEDIA, MEDIA_VOLUME, CATEGORY_APPS]`; rail `[CONTROLS, YouTube/video/music apps]`.
5. `web` (`WEB`): modules `[WEB_SEARCH_BOOKMARKS, CATEGORY_APPS]`; rail `[WEB_SEARCH, installed browsers]`.
6. `files` (`FILES`): modules `[STORAGE_SUMMARY, CATEGORY_APPS]`; rail `[STORAGE_VIEW, file managers and cloud drive apps]`.
7. `nav` (`NAV`): modules `[NAV_MAP]`; rail `[WEATHER_DRAWER, installed maps/transit apps]`.
8. `system` (`SYSTEM`): modules `[HARDWARE_CONTROLS, CATEGORY_APPS]`; rail `[CONTROLS, ALL_APPS, CATEGORY_EDITOR, SETTINGS]`.
9. `finance` (`LIFE`): modules `[PRIORITY_ALERTS, CATEGORY_APPS]`; rail `[banking, wallet, calendar, health apps]`.

When category default rail items reference app classes (such as browsers or video players), `LauncherViewModel` resolves installed `AppEntry` matches dynamically unless the user explicitly pins custom `railItems` for that category.

### App classification and DataStore persistence

- Extend `AppEntry` with `systemCategory: Int = ApplicationInfo.CATEGORY_UNDEFINED` populated by `AppRepository.toAppEntry`.
- Add pure `AppCategoryClassifier` (`app/src/main/java/com/handterminal/launcher/domain/AppCategoryClassifier.kt`) mapping each `AppEntry` to one or more category IDs using `systemCategory` plus deterministic package/label heuristics (for example dialer/SMS/Discord/Telegram/WhatsApp -> `comms`; Reddit/Instagram/X/TikTok -> `social`; YouTube/Spotify/VLC -> `media`; browsers -> `web`; file/cloud/PDF -> `files`; Maps/Waze/transit -> `nav`; banking/wallet/calendar/health -> `finance`; settings/system utilities -> `system`).
- Layer user overrides (`appCategoryOverrides: Map<String, Set<String>>`) over classifier output so an app can belong to zero, one, or multiple categories. Apps with no category match remain visible in `ALL_APPS`.
- Update `SettingsStore` (`app/src/main/java/com/handterminal/launcher/data/prefs/SettingsStore.kt`) to persist `categories` (including per-category `railItems` and `RunIntent` entries), `appCategoryOverrides`, `scratchpadText`, and `webBookmarks` as `kotlinx.serialization` JSON keys alongside existing `LauncherSettings` preferences.

## Shell layout and thumbstick navigation

### Outer HUD frame and chrome

Keep `ChamferFrameOverlay`, `VerticalEdgeTicker`, and `ArcDock` in `LauncherShell.kt`:
- **Active theme resolution**: `LauncherShell` selects `activeCategory.themeOverride ?: uiState.settings.themeId`, propagating to the bezel stroke, bottom ambient wash, and center cards.
- **`TopStatusBar.kt`**: add a compact `ALERTS [N]` badge next to the clock (`onOpenNotifications` callback) displaying total unread notifications (`notifications.size`) so the global `NotificationsScreen` is one tap away from any category.
- **Dynamic `LeftRail.kt`**: replace fixed `ScreenView.entries` rendering with `activeCategory.railItems` inside a scrollable `52.dp` column of `38.dp` circular rings. `OpenTool` rings show an accent stroke highlight and toggle `activeToolOverlay` (or open that tool view); `LaunchApp`, `LaunchShortcut`, and `RunIntent` rings launch immediately. Show the right-edge caret pip when `focusZone == FocusZone.RAIL`.
- **New `CategoryStrip.kt`**: place a horizontal `LazyRow` directly above `ArcDock` inside `LauncherShell`. Each item renders a compact geometric glyph and short uppercase label for each visible `LauncherCategory`, followed by a `+` button opening `LauncherTool.CATEGORY_EDITOR`. Hide `CategoryStrip` alongside `LeftRail` and `VerticalEdgeTicker` when `sidebarsOpen == false`.
- **Per-category `ArcDock.kt`**: resolve `leftAction = activeCategory.leftDockOverride ?: settings.leftDockAction` and `rightAction = activeCategory.rightDockOverride ?: settings.rightDockAction`.
- **Remove Home swipe-down**: remove vertical swipe-down notification gesture detection (`onSwipeDownNotifications`) from `HomeScreen.kt`, `CenterScreenHost.kt`, `LauncherViewModel.kt`, and `MainActivity.kt`.

### Center workspace and ThumbstickReducer

- Update `CenterScreenHost.kt`:
  - When `activeToolOverlay != null`, render the active tool view (`ALL_APPS` -> `AppDrawerScreen`, `NOTIFICATIONS` -> `NotificationsScreen`, `CONTROLS` -> `ControlsScreen`, `SETTINGS` -> `SettingsScreen`, `CATEGORY_EDITOR` -> `CategoryEditorScreen`).
  - Otherwise, if the active category includes `NAV_MAP`, render `NavScreen`; otherwise render `CategoryWorkspaceScreen`, a scrollable column rendering `activeCategory.modules` in order.
- Update `ThumbstickReducer.kt`:
  - `HoldToggleSidebars`: toggles `sidebarsOpen`.
  - `SelectCategory(categoryId)`: switches `activeCategoryId`, resets `railFocusIdx = 0`, clears `activeToolOverlay`, and triggers `CategoryChanged` effect for auto-DND sync.
  - `OpenTool(tool)` / `CloseTool`: opens or clears `activeToolOverlay`.
  - `FocusZone.RAIL`: `UP`/`DOWN` step `railFocusIdx` through `activeCategory.railItems`; pressing `DOWN` past the last rail item moves to `FocusZone.CATEGORY_STRIP` (and if `railItems` is empty, `FocusZone.RAIL` skips directly to `FocusZone.CATEGORY_STRIP` or `CONTENT`). `RIGHT` moves to `FocusZone.CONTENT`. `Tap` triggers the focused `RailItem`.
  - `FocusZone.CATEGORY_STRIP`: `LEFT`/`RIGHT` cycle `activeCategoryId` across visible categories; `UP` moves to `FocusZone.RAIL` (or `CONTENT` if rail is empty); `Tap` moves to `FocusZone.CONTENT`.
  - `FocusZone.CONTENT`: delegates to the active `activeToolOverlay` or active category's focusable items (app grid, notifications list, controls rows, or map zoom/weather drawer). `LEFT` at column 0 or `Back` closes `activeToolOverlay` first, then steps back to `FocusZone.RAIL`, then returns to `"home"` if on another category.

## Multi-use tools, notifications, and DND behavior

### Built-in modules and custom app hooks

- **Focus timer (`FOCUS_TIMER`)**: `FocusTimerState(durationSeconds, remainingSeconds, isRunning)` managed by a coroutine ticker inside `LauncherViewModel`, supporting presets (`15m`, `25m`, `45m`), start/pause, and reset. Continues counting when switching categories.
- **Scratchpad (`SCRATCHPAD`)**: inline multi-line `BasicTextField` card persisted via `SettingsStore` with a quick clear action.
- **Web search and bookmarks (`WEB_SEARCH_BOOKMARKS`)**: URL/query input launching `Intent(Intent.ACTION_VIEW, uri)` (or Google search URL fallback for non-URL text) plus editable pinned bookmark rows.
- **Storage summary (`STORAGE_SUMMARY`)**: displays `DeviceStatus.storageSummary` with a filled bar and quick launch rows for assigned file apps.
- **Category editor and app tagging (`CategoryEditorScreen`)**:
  - Reorder, show/hide, rename, add, and delete custom categories (blocking deletion/hiding of `"home"`).
  - Configure per-category icon, `themeOverride`, `autoDnd`, left/right `ArcDock` overrides, active `CategoryModule` list, and `railItems` (including adding `RunIntent` entries with label, URI/action, and optional package name for self-built APKs or Termux shortcuts).
  - Long-pressing an app icon in any category grid or `ALL_APPS` opens an assignment sheet to toggle its membership in any category.

### Category notifications and auto-DND

- `NotificationsScreen` holds all active notifications with `ALL` / `APPS` / `SYSTEM` filters and opens from `TopStatusBar` `ALERTS` or `Home`'s priority alerts card.
- `CATEGORY_NOTIFICATIONS` inside a category filters `uiState.notifications` to entries whose `packageName` maps to the active category via `AppCategoryClassifier` plus user overrides, preserving inline reply and dismiss.
- Auto-DND uses `QuickToggleController`:
  - When switching into a category with `autoDnd == true`, if `dndPermissionMissing` is false, capture `dndPreCategoryEnabled = controls.dndEnabled`, turn DND on, and set `dndManagedByCategory = true`. If permission is missing, surface a `[GRANT DND]` row instead of crashing.
  - When leaving an `autoDnd` category to one with `autoDnd == false`, restore `dndPreCategoryEnabled` if `dndManagedByCategory` is true, then clear `dndManagedByCategory`. Manual user DND toggles clear `dndManagedByCategory` so manual intent wins.

## Error handling and testing strategy

### Error handling and migration

- **Missing packages and failed intents**: launching a `LaunchApp`, `LaunchShortcut`, `RunIntent`, or `DockAction` wraps `startActivity` in `runCatching` (catching `ActivityNotFoundException` and `SecurityException`) and shows a brief status label or ignores stale pins without crashing.
- **Zero-category and empty-rail guards**: `"home"` cannot be hidden or deleted, guaranteeing at least one visible category. Empty `railItems` skip `FocusZone.RAIL` cleanly in `ThumbstickReducer`.
- **DataStore migration**: `SettingsStore` keeps existing preference keys intact, maps legacy `ScreenView` dock values to `OpenCategory` / `OpenTool`, and wraps new JSON decoding (`categories`, `appCategoryOverrides`, `webBookmarks`) in `runCatching` with fallback to the 9 default categories on missing or corrupt JSON.

### Testing plan

- `AppCategoryClassifierTest.kt`: verify Android category mapping, package heuristics, and multi-category user override precedence.
- `SettingsStoreTest.kt`: verify round-trip serialization of custom categories, `RailItem` variants, bookmarks, scratchpad text, legacy `DockAction` migration, and corrupt JSON fallback.
- `ThumbstickReducerTest.kt`: verify variable-length `LeftRail` wrapping, empty-rail skip, `CATEGORY_STRIP` switching, `Back` overlay closing order, and focus timer/category events.
- `LauncherViewModelCategoryTest.kt`: verify auto-DND capture/restore, manual DND override clearing, focus timer countdown, and category notification filtering.
- `OuterChromeTest.kt` and `LauncherShellUiTest.kt`: verify `CategoryStrip` rendering above `ArcDock`, dynamic per-category `LeftRail` ring counts, `TopStatusBar` `ALERTS` trigger, and removal of `Home` swipe-down.
