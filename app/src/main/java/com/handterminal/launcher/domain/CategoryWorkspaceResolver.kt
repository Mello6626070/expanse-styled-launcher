package com.handterminal.launcher.domain

import com.handterminal.launcher.domain.model.AppEntry
import com.handterminal.launcher.domain.model.DefaultCategories
import com.handterminal.launcher.domain.model.FocusTimerState
import com.handterminal.launcher.domain.model.LauncherCategory
import com.handterminal.launcher.domain.model.LauncherSettings
import com.handterminal.launcher.domain.model.NotificationItem
import com.handterminal.launcher.domain.model.RailItem

/** Resolved per-category workspace slices derived from settings, installed apps, and notifications. */
data class ResolvedCategoryWorkspace(
    val activeCategory: LauncherCategory,
    val categoryApps: List<AppEntry>,
    val resolvedRailItems: List<RailItem>,
    val categoryNotifications: List<NotificationItem>,
)

/** Auto-DND transition result computed when switching categories or toggling DND manually. */
data class DndTransition(
    val shouldToggleSystemDnd: Boolean,
    val dndManagedByCategory: Boolean,
    val dndPreCategoryEnabled: Boolean,
)

/** Pure domain helpers for category workspace resolution, focus timer transitions, and auto-DND. */
object CategoryWorkspaceResolver {

    fun resolve(
        activeCategoryId: String,
        settings: LauncherSettings,
        apps: List<AppEntry>,
        notifications: List<NotificationItem>,
    ): ResolvedCategoryWorkspace {
        val visibleApps = apps.filter { it.packageName !in settings.hiddenPackages }
        val activeCategory = settings.categories.firstOrNull { it.id == activeCategoryId }
            ?: settings.categories.firstOrNull()
            ?: DefaultCategories.defaults().first()

        val categoryApps = AppCategoryClassifier.appsForCategory(
            categoryId = activeCategory.id,
            apps = visibleApps,
            overrides = settings.appCategoryOverrides,
        )
        val railItems = AppCategoryClassifier.resolveRailItems(
            category = activeCategory,
            apps = visibleApps,
            overrides = settings.appCategoryOverrides,
        )
        val categoryNotifications = if (activeCategory.id == DefaultCategories.HOME_ID) {
            notifications
        } else {
            notifications.filter { item ->
                val itemCategories = AppCategoryClassifier.categoriesFor(
                    app = AppEntry(packageName = item.packageName, label = item.appLabel),
                    overrides = settings.appCategoryOverrides,
                )
                activeCategory.id in itemCategories
            }
        }
        return ResolvedCategoryWorkspace(
            activeCategory = activeCategory,
            categoryApps = categoryApps,
            resolvedRailItems = railItems,
            categoryNotifications = categoryNotifications,
        )
    }

    fun onCategoryChanged(
        targetCategory: LauncherCategory,
        currentDndEnabled: Boolean,
        dndPermissionMissing: Boolean,
        dndManagedByCategory: Boolean,
        dndPreCategoryEnabled: Boolean,
    ): DndTransition {
        if (targetCategory.autoDnd) {
            if (dndPermissionMissing) {
                return DndTransition(
                    shouldToggleSystemDnd = false,
                    dndManagedByCategory = false,
                    dndPreCategoryEnabled = dndPreCategoryEnabled,
                )
            }
            val savedPre = if (dndManagedByCategory) dndPreCategoryEnabled else currentDndEnabled
            return DndTransition(
                shouldToggleSystemDnd = !currentDndEnabled,
                dndManagedByCategory = true,
                dndPreCategoryEnabled = savedPre,
            )
        }
        if (dndManagedByCategory) {
            return DndTransition(
                shouldToggleSystemDnd = currentDndEnabled != dndPreCategoryEnabled,
                dndManagedByCategory = false,
                dndPreCategoryEnabled = dndPreCategoryEnabled,
            )
        }
        return DndTransition(
            shouldToggleSystemDnd = false,
            dndManagedByCategory = false,
            dndPreCategoryEnabled = dndPreCategoryEnabled,
        )
    }

    fun toggleTimer(state: FocusTimerState): FocusTimerState {
        val resetIfDone = if (state.remainingSeconds <= 0) state.durationSeconds else state.remainingSeconds
        return state.copy(remainingSeconds = resetIfDone, isRunning = !state.isRunning)
    }

    fun resetTimer(state: FocusTimerState): FocusTimerState =
        state.copy(remainingSeconds = state.durationSeconds, isRunning = false)

    fun setTimerMinutes(minutes: Int): FocusTimerState {
        val seconds = (minutes.coerceIn(1, 180)) * 60
        return FocusTimerState(durationSeconds = seconds, remainingSeconds = seconds, isRunning = false)
    }

    fun tickTimer(state: FocusTimerState): FocusTimerState {
        if (!state.isRunning) return state
        val next = (state.remainingSeconds - 1).coerceAtLeast(0)
        return state.copy(remainingSeconds = next, isRunning = next > 0)
    }
}
