# Multi-use category workspaces and dynamic rail implementation plan

Date: 2026-11-29
Source specification: `docs/superpowers/specs/2026-11-29-category-workspaces-design.md`
Application ID and base package: `com.handterminal.launcher`

## Environment baseline

Run Gradle builds and tests using JDK 21:
- Command prefix: `mise x java@21 -- ./gradlew ...`
- Android SDK targets: `minSdk = 29`, `compileSdk = 35`, `targetSdk = 35`

## Task 1. Domain models, default 9 categories, and AppCategoryClassifier

Replace `ScreenView` as the primary workspace driver with `LauncherCategory`, `RailItem`, `CategoryModule`, `LauncherTool`, and `FocusZone.CATEGORY_STRIP`, seed the 9 default categories (`home`, `comms`, `social`, `media`, `web`, `files`, `nav`, `system`, `finance`), and add pure `AppCategoryClassifier`.

### Files to create or modify

- Modify `app/src/main/java/com/handterminal/launcher/domain/model/TerminalModels.kt`
- Create `app/src/main/java/com/handterminal/launcher/domain/model/DefaultCategories.kt`
- Create `app/src/main/java/com/handterminal/launcher/domain/AppCategoryClassifier.kt`
- Create `app/src/test/java/com/handterminal/launcher/domain/AppCategoryClassifierTest.kt`

### Implementation steps

1. Create `AppCategoryClassifierTest.kt` first (Red phase):
   - Assert Android `ApplicationInfo.CATEGORY_SOCIAL`, `CATEGORY_AUDIO`, `CATEGORY_VIDEO`, `CATEGORY_MAPS`, `CATEGORY_PRODUCTIVITY` map to matching default category IDs.
   - Assert package/label heuristics classify dialer/SMS/Discord/Telegram into `comms`, Reddit/Instagram/X/TikTok into `social`, YouTube/Spotify/VLC into `media`, Chrome/Firefox/Brave into `web`, file managers/Drive/PDF into `files`, Maps/Transit into `nav`, and banking/wallet/calendar/health into `finance`.
   - Assert manual `appCategoryOverrides: Map<String, Set<String>>` overrides classifier defaults and supports multi-category membership and empty sets.
2. Update `TerminalModels.kt`:
   - Add `LauncherTool` (`ALL_APPS`, `NOTIFICATIONS`, `CONTROLS`, `SETTINGS`, `CATEGORY_EDITOR`, `FOCUS_TIMER`, `SCRATCHPAD`, `WEB_SEARCH`, `STORAGE_VIEW`, `WEATHER_DRAWER`).
   - Add `CategoryModule` (`CLOCK_HEADER`, `DEVICE_TELEMETRY`, `PRIORITY_ALERTS`, `CATEGORY_NOTIFICATIONS`, `ACTIVE_MEDIA`, `MEDIA_VOLUME`, `FOCUS_TIMER`, `SCRATCHPAD`, `WEB_SEARCH_BOOKMARKS`, `STORAGE_SUMMARY`, `NAV_MAP`, `HARDWARE_CONTROLS`, `PINNED_APPS`, `CATEGORY_APPS`).
   - Add `RailItem` sealed interface (`LaunchApp`, `OpenTool`, `LaunchShortcut`, `RunIntent`) and `WebBookmark`, `FocusTimerState`, `LauncherCategory`.
   - Extend `DockAction` with `OpenTool(tool: LauncherTool)` and `OpenCategory(categoryId: String)`.
   - Extend `AppEntry` with `systemCategory: Int = ApplicationInfo.CATEGORY_UNDEFINED`.
   - Update `FocusZone` to `RAIL`, `CATEGORY_STRIP`, `CONTENT`.
   - Update `LauncherSettings` with `categories`, `appCategoryOverrides`, `scratchpadText`, `webBookmarks`.
   - Update `LauncherUiState` to replace `activeScreen` with `activeCategoryId: String = "home"` and `activeToolOverlay: LauncherTool? = null`, plus `resolvedRailItems: List<RailItem>`, `categoryApps: List<AppEntry>`, `focusTimer: FocusTimerState`, `dndManagedByCategory: Boolean`, and `dndPreCategoryEnabled: Boolean`.
   - Replace `ThumbstickEvent.SelectScreen` with `SelectCategory(categoryId: String)`, `OpenTool(tool: LauncherTool)`, `CloseTool`, `ActivateRailItem(item: RailItem)`, and update `ThumbstickEffect` (`RunIntent`, `OpenTool`, `CategoryChanged`).
3. Create `DefaultCategories.kt` and `AppCategoryClassifier.kt` (Green phase):
   - Seed the 9 default categories (`home`, `comms`, `social`, `media`, `web`, `files`, `nav`, `system`, `finance`), keeping `FOCUS_TIMER`, `SCRATCHPAD`, and `RunIntent` available for user configuration without creating a default `dev` category.
   - Implement `AppCategoryClassifier.categoriesFor(app, overrides)` and `resolveRailItems(category, apps, overrides)`.

### Verification

Run `mise x java@21 -- ./gradlew testDebugUnitTest --tests "*AppCategoryClassifierTest*"`.
Expected output: all `AppCategoryClassifierTest` cases pass with exit code `0`.

## Task 2. SettingsStore persistence and legacy migration

Persist custom categories, app-to-category overrides, scratchpad text, web bookmarks, and `RailItem` variants (`RunIntent` included) via DataStore JSON serialization, while migrating legacy `OpenScreen` dock bindings cleanly.

### Files to modify

- `app/src/main/java/com/handterminal/launcher/data/prefs/SettingsStore.kt`
- `app/src/test/java/com/handterminal/launcher/data/prefs/SettingsStoreTest.kt`

### Implementation steps

1. Update `SettingsStoreTest.kt` first (Red phase):
   - Verify legacy stored `DockAction` JSON for `HOME`, `NAV`, `MAP`, `WEATHER`, `DRAWER`, `NOTIFICATIONS`, and `CONTROLS` decodes cleanly to `OpenCategory` / `OpenTool`.
   - Verify round-trip persistence for `LauncherCategory` lists (including `themeOverride`, `autoDnd`, `leftDockOverride`, `rightDockOverride`, `modules`, and `railItems` with `RunIntent`), `appCategoryOverrides`, `scratchpadText`, and `webBookmarks`.
   - Verify malformed or empty category JSON falls back safely to `DefaultCategories.defaults()`.
2. Update `SettingsStore.kt` (Green phase):
   - Add `@Serializable` DTOs for `LauncherCategory`, `RailItem`, `DockAction` (`OpenCategory`, `OpenTool`, `LaunchApp`), and `WebBookmark`.
   - Add Preferences keys `KEY_CATEGORIES_JSON`, `KEY_APP_CATEGORY_OVERRIDES_JSON`, `KEY_SCRATCHPAD_TEXT`, and `KEY_WEB_BOOKMARKS_JSON`.
   - Add suspend mutators: `saveCategories`, `setAppCategories`, `setScratchpadText`, `saveWebBookmarks`, and update `decodeDockAction` for legacy `ScreenView` strings.

### Verification

Run `mise x java@21 -- ./gradlew testDebugUnitTest --tests "*SettingsStoreTest*"`.
Expected output: all `SettingsStoreTest` cases pass with exit code `0`.

## Task 3. ThumbstickReducer for dynamic rail and CategoryStrip

Update `ThumbstickReducer` to route 5-way thumbstick movement across dynamic `resolvedRailItems`, horizontal `CATEGORY_STRIP`, tool overlays, and `CONTENT`.

### Files to modify

- `app/src/main/java/com/handterminal/launcher/domain/ThumbstickReducer.kt`
- `app/src/test/java/com/handterminal/launcher/domain/ThumbstickReducerTest.kt`

### Implementation steps

1. Update `ThumbstickReducerTest.kt` first (Red phase):
   - Verify `FocusZone.RAIL` wraps `UP` cleanly, moves to `FocusZone.CATEGORY_STRIP` when pressing `DOWN` past the last `resolvedRailItems` entry, and skips `RAIL` when `resolvedRailItems` is empty.
   - Verify `FocusZone.CATEGORY_STRIP` cycles visible categories on `LEFT`/`RIGHT`, resets `railFocusIdx = 0`, clears `activeToolOverlay`, emits `CategoryChanged`, moves to `RAIL` (or `CONTENT`) on `UP`, and moves to `CONTENT` on `Tap`.
   - Verify `Tap` on `RAIL` activates the focused `RailItem` (`OpenTool` opens overlay, `LaunchApp`/`LaunchShortcut`/`RunIntent` emits matching `ThumbstickEffect`).
   - Verify `Back` closes `weatherDrawerOpen` first, then `activeToolOverlay`, then returns from `CONTENT` to `RAIL` (or `CATEGORY_STRIP`), and finally returns from any non-`home` category to `"home"`.
2. Update `ThumbstickReducer.kt` (Green phase):
   - Implement `reduceRail`, `reduceCategoryStrip`, `reduceToolOverlay`, `reduceCategoryContent`, and `reduceBack` matching the spec rules.

### Verification

Run `mise x java@21 -- ./gradlew testDebugUnitTest --tests "*ThumbstickReducerTest*"`.
Expected output: all `ThumbstickReducerTest` cases pass with exit code `0`.

## Task 4. AppRepository metadata, ViewModel state, multi-use tools, and auto-DND

Capture `ApplicationInfo.category` in `AppRepository`, wire category filtering, focus timer, scratchpad, bookmarks, `RunIntent`, auto-DND restoration, and `ALERTS` notification opening in `LauncherViewModel`, and remove `onSwipeDownNotifications`.

### Files to create or modify

- Modify `app/src/main/java/com/handterminal/launcher/data/apps/AppRepository.kt`
- Modify `app/src/main/java/com/handterminal/launcher/ui/LauncherViewModel.kt`
- Modify `app/src/main/java/com/handterminal/launcher/MainActivity.kt`
- Create `app/src/test/java/com/handterminal/launcher/ui/LauncherViewModelCategoryTest.kt`

### Implementation steps

1. Create `LauncherViewModelCategoryTest.kt` first (Red phase):
   - Assert entering a category with `autoDnd = true` captures `dndPreCategoryEnabled` and enables DND when permission is granted, and leaving restores prior DND unless the user toggled DND manually.
   - Assert category notification filtering matches only apps assigned to the active category while `NOTIFICATIONS` tool displays all notifications.
   - Assert focus timer (`start`, `pause`, `reset`, `setDurationMinutes`) counts down across category switches.
2. Update `AppRepository.kt`:
   - Populate `systemCategory = appInfo.category` in `toAppEntry` (Android `minSdk = 29` already guarantees `ApplicationInfo.category` availability).
   - Add `runCustomIntent(uriOrAction: String, packageName: String)` wrapped in `runCatching` handling `http`/`https` or custom URI schemes and explicit package/action intents safely.
3. Update `LauncherViewModel.kt` and `MainActivity.kt`:
   - Resolve `activeCategory`, `resolvedRailItems`, `categoryApps`, and category-filtered notifications inside `uiState`.
   - Replace `onSwipeUpOpenDrawer` / `onSwipeDownNotifications` with `onOpenNotificationsTool()`, `onOpenAllAppsTool()`, category editor actions (`addCategory`, `updateCategory`, `deleteCategory`, `reorderCategories`, `setAppCategories`), `focusTimer` ticker actions, `updateScratchpad`, `addBookmark` / `removeBookmark`, `openWebQuery`, and `executeRailItem`.
   - Implement `syncCategoryAutoDnd` on category switch and clear `dndManagedByCategory` when `onToggleDnd` is invoked manually.

### Verification

Run `mise x java@21 -- ./gradlew testDebugUnitTest --tests "*LauncherViewModelCategoryTest*" --tests "*IconProcessorAndAppRepositoryTest*"`.
Expected output: all tests pass with exit code `0`.

## Task 5. HUD chrome: CategoryStrip, dynamic LeftRail, TopStatusBar alerts, and ArcDock overrides

Update the outer HUD frame so categories render in a horizontal strip above `ArcDock`, `LeftRail` displays the active category's variable apps and tools, `TopStatusBar` exposes `ALERTS [N]`, and `ArcDock` resolves per-category actions.

### Files to create or modify

- Create `app/src/main/java/com/handterminal/launcher/ui/chrome/CategoryStrip.kt`
- Modify `app/src/main/java/com/handterminal/launcher/ui/chrome/LeftRail.kt`
- Modify `app/src/main/java/com/handterminal/launcher/ui/chrome/TopStatusBar.kt`
- Modify `app/src/main/java/com/handterminal/launcher/ui/chrome/ArcDock.kt`
- Modify `app/src/main/java/com/handterminal/launcher/ui/LauncherShell.kt`
- Modify `app/src/test/java/com/handterminal/launcher/ui/chrome/OuterChromeTest.kt`

### Implementation steps

1. Update `OuterChromeTest.kt` first (Red phase):
   - Assert `CategoryStrip` displays visible category buttons plus `+` edit button, hides when `sidebarsOpen = false`, and invokes `onSelectCategory`.
   - Assert `LeftRail` renders the exact count of `resolvedRailItems` for the active category (for example 3 vs 7 rings) and displays the focus caret when `focusZone == FocusZone.RAIL`.
   - Assert `TopStatusBar` renders the `ALERTS` unread badge and triggers `onOpenNotifications`.
   - Assert `ArcDock` uses category dock overrides when present and falls back to global dock actions otherwise.
2. Create `CategoryStrip.kt` and update `LeftRail.kt`, `TopStatusBar.kt`, `ArcDock.kt`, and `LauncherShell.kt` (Green phase):
   - Implement `CategoryStrip` as an `AnimatedVisibility`-wrapped horizontal `LazyRow` directly above `ArcDock`, drawing minimalist geometric category glyphs (`home`, `comms`, `social`, `media`, `web`, `files`, `nav`, `system`, `finance`, `custom`) and `+`.
   - Update `LeftRail` to render `resolvedRailItems` inside a vertically scrollable `52.dp` `Column` of `38.dp` circles with tool accent highlighting.
   - Update `TopStatusBar` to render the clickable `ALERTS [N]` badge beside the clock.
   - Update `ArcDock` label formatting for `OpenTool` and `OpenCategory`.
   - Update `LauncherShell` to resolve `activeCategory.themeOverride ?: uiState.settings.themeId`, pass resolved dock overrides, and mount `CategoryStrip` between the center row and `ArcDock`.

### Verification

Run `mise x java@21 -- ./gradlew testDebugUnitTest --tests "*OuterChromeTest*"`.
Expected output: all `OuterChromeTest` cases pass with exit code `0`.

## Task 6. Center category workspaces, tool modules, Home swipe removal, and CategoryEditorScreen

Implement `CategoryWorkspaceScreen` composing `CategoryModule` blocks, add `CategoryEditorScreen` and app-category assignment UI, remove `HomeScreen` swipe-down, wire `CenterScreenHost`, and update UI tests.

### Files to create or modify

- Create `app/src/main/java/com/handterminal/launcher/ui/screens/CategoryWorkspaceScreen.kt`
- Create `app/src/main/java/com/handterminal/launcher/ui/screens/CategoryEditorScreen.kt`
- Modify `app/src/main/java/com/handterminal/launcher/ui/screens/HomeScreen.kt`
- Modify `app/src/main/java/com/handterminal/launcher/ui/screens/AppDrawerScreen.kt`
- Modify `app/src/main/java/com/handterminal/launcher/ui/CenterScreenHost.kt`
- Modify `app/src/test/java/com/handterminal/launcher/ui/LauncherShellUiTest.kt`
- Modify `app/src/test/java/com/handterminal/launcher/ui/screens/HomeAndNotificationsScreenTest.kt`

### Implementation steps

1. Update `LauncherShellUiTest.kt` and `HomeAndNotificationsScreenTest.kt` first (Red phase):
   - Replace 5-screen `ScreenView` shell tests with tests cycling all 9 default categories via `CategoryStrip`, verifying center module headers, dynamic `LeftRail` counts, `TopStatusBar` `ALERTS` opening `NotificationsScreen`, and long-press app category assignment.
   - Verify vertical swipe-down on `Home` no longer triggers `onSwipeDownNotifications`.
2. Implement `CategoryWorkspaceScreen.kt` and `CategoryEditorScreen.kt`:
   - `CategoryWorkspaceScreen` renders each `CategoryModule` in `activeCategory.modules` cleanly using `ChamferCard` (`CLOCK_HEADER`, `DEVICE_TELEMETRY`, `PRIORITY_ALERTS`, `CATEGORY_NOTIFICATIONS`, `ACTIVE_MEDIA`, `MEDIA_VOLUME`, `FOCUS_TIMER`, `SCRATCHPAD`, `WEB_SEARCH_BOOKMARKS`, `STORAGE_SUMMARY`, `HARDWARE_CONTROLS`, `PINNED_APPS`, `CATEGORY_APPS`).
   - `CategoryEditorScreen` supports creating, renaming, reordering, hiding/showing categories (blocking delete/hide of `"home"`), toggling `themeOverride`, `autoDnd`, dock overrides, modules, and adding `RailItem` entries including `RunIntent`.
3. Update `HomeScreen.kt`, `AppDrawerScreen.kt`, and `CenterScreenHost.kt`:
   - Remove `onSwipeDownNotifications` pointer/drag handlers from `HomeScreen.kt` (reusing its card composables inside `CategoryWorkspaceScreen` or keeping `HomeScreen` focused on `home` modules).
   - Add an `ASSIGN CATEGORIES` action in `AppDrawerScreen` and `CATEGORY_APPS` long-press menu to toggle category membership per package.
   - Update `CenterScreenHost` to route `activeToolOverlay` (`ALL_APPS`, `NOTIFICATIONS`, `CONTROLS`, `SETTINGS`, `CATEGORY_EDITOR`) or `NavScreen` / `CategoryWorkspaceScreen`.

### Verification

Run the full unit and Robolectric Compose test suite plus debug APK compilation:
`mise x java@21 -- ./gradlew testDebugUnitTest assembleDebug`
Expected output: all unit and Compose UI tests pass and `assembleDebug` exits with code `0`.
