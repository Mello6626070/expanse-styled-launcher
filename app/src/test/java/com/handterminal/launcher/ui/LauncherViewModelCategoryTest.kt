package com.handterminal.launcher.ui

import com.handterminal.launcher.domain.CategoryWorkspaceResolver
import com.handterminal.launcher.domain.model.AppEntry
import com.handterminal.launcher.domain.model.DefaultCategories
import com.handterminal.launcher.domain.model.FocusTimerState
import com.handterminal.launcher.domain.model.LauncherCategory
import com.handterminal.launcher.domain.model.LauncherSettings
import com.handterminal.launcher.domain.model.LauncherTool
import com.handterminal.launcher.domain.model.NotificationItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherViewModelCategoryTest {

    @Test
    fun autoDndCapturesPriorStateAndRestoresWhenLeavingCategory() {
        val focusCat = LauncherCategory(id = "focus", label = "FOCUS", iconKey = "custom", autoDnd = true)
        val homeCat = DefaultCategories.defaults().first { it.id == DefaultCategories.HOME_ID }

        val enter = CategoryWorkspaceResolver.onCategoryChanged(
            targetCategory = focusCat,
            currentDndEnabled = false,
            dndPermissionMissing = false,
            dndManagedByCategory = false,
            dndPreCategoryEnabled = false,
        )
        assertTrue(enter.shouldToggleSystemDnd)
        assertTrue(enter.dndManagedByCategory)
        assertFalse(enter.dndPreCategoryEnabled)

        val exit = CategoryWorkspaceResolver.onCategoryChanged(
            targetCategory = homeCat,
            currentDndEnabled = true,
            dndPermissionMissing = false,
            dndManagedByCategory = enter.dndManagedByCategory,
            dndPreCategoryEnabled = enter.dndPreCategoryEnabled,
        )
        assertTrue(exit.shouldToggleSystemDnd)
        assertFalse(exit.dndManagedByCategory)
    }

    @Test
    fun autoDndDoesNothingWhenPermissionMissing() {
        val focusCat = LauncherCategory(id = "focus", label = "FOCUS", iconKey = "custom", autoDnd = true)
        val result = CategoryWorkspaceResolver.onCategoryChanged(
            targetCategory = focusCat,
            currentDndEnabled = false,
            dndPermissionMissing = true,
            dndManagedByCategory = false,
            dndPreCategoryEnabled = false,
        )
        assertFalse(result.shouldToggleSystemDnd)
        assertFalse(result.dndManagedByCategory)
    }

    @Test
    fun categoryNotificationsFilterToActiveCategoryApps() {
        val settings = LauncherSettings(
            appCategoryOverrides = mapOf("com.chat.app" to setOf(DefaultCategories.COMMS_ID)),
        )
        val notifications = listOf(
            NotificationItem(key = "1", packageName = "com.chat.app", appLabel = "Chat", title = "Hi", text = "Ping"),
            NotificationItem(key = "2", packageName = "com.reddit.frontpage", appLabel = "Reddit", title = "Reply", text = "Post"),
        )
        val apps = listOf(
            AppEntry(packageName = "com.chat.app", label = "Chat"),
            AppEntry(packageName = "com.reddit.frontpage", label = "Reddit"),
        )

        val commsWorkspace = CategoryWorkspaceResolver.resolve(DefaultCategories.COMMS_ID, settings, apps, notifications)
        assertEquals(listOf("1"), commsWorkspace.categoryNotifications.map { it.key })

        val homeWorkspace = CategoryWorkspaceResolver.resolve(DefaultCategories.HOME_ID, settings, apps, notifications)
        assertEquals(listOf("1", "2"), homeWorkspace.categoryNotifications.map { it.key })
    }

    @Test
    fun focusTimerTransitionsCountDownAndStopAtZero() {
        var timer = FocusTimerState(durationSeconds = 2, remainingSeconds = 2, isRunning = false)
        timer = CategoryWorkspaceResolver.toggleTimer(timer)
        assertTrue(timer.isRunning)

        timer = CategoryWorkspaceResolver.tickTimer(timer)
        assertEquals(1, timer.remainingSeconds)
        assertTrue(timer.isRunning)

        timer = CategoryWorkspaceResolver.tickTimer(timer)
        assertEquals(0, timer.remainingSeconds)
        assertFalse(timer.isRunning)

        timer = CategoryWorkspaceResolver.resetTimer(timer)
        assertEquals(2, timer.remainingSeconds)
        assertFalse(timer.isRunning)
    }

    @Test
    fun isNavMapActiveReturnsTrueForNavOverlayWithoutNavCategory() {
        assertTrue(LauncherViewModel.isNavMapActive(DefaultCategories.HOME_ID, LauncherTool.NAV_MAP))
        assertTrue(LauncherViewModel.isNavMapActive(DefaultCategories.NAV_ID, null))
        assertFalse(LauncherViewModel.isNavMapActive(DefaultCategories.HOME_ID, null))
    }
}
