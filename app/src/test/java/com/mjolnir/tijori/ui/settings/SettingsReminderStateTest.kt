package com.mjolnir.tijori.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsReminderStateTest {
    @Test
    fun enabledAndGranted() =
        assertEquals(ReminderRowState.Enabled, reminderRowState(remindersEnabled = true, notificationsGranted = true))

    @Test
    fun disabledByUserRegardlessOfPermission() {
        assertEquals(ReminderRowState.DisabledByUser, reminderRowState(false, true))
        assertEquals(ReminderRowState.DisabledByUser, reminderRowState(false, false))
    }

    @Test
    fun enabledButBlockedNeedsPermission() =
        assertEquals(ReminderRowState.NeedsPermission, reminderRowState(true, false))

    @Test
    fun turningOnWithoutPermissionRequestsFirst() =
        assertEquals(ReminderToggleAction.RequestPermissionFirst, reminderToggleAction(turnOn = true, notificationsGranted = false))

    @Test
    fun turningOnWithPermissionAppliesAndTurningOffAlwaysApplies() {
        assertEquals(ReminderToggleAction.Apply, reminderToggleAction(true, true))
        assertEquals(ReminderToggleAction.Apply, reminderToggleAction(false, false))
        assertEquals(ReminderToggleAction.Apply, reminderToggleAction(false, true))
    }
}
