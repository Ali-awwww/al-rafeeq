package com.aistudio.rafeeq.app.prayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fix round 2 (reviewer N2 + QA N1/N2/N3 — Ali's «اشعارات لا تتاخر»):
 * the pure notification-health model. A prayer alarm is only
 * trustworthy when ALL THREE hold — notification permission, exact
 * alarm grant, battery exemption — and every gap must be visible, so
 * the issue list is the contract the UI renders.
 */
class NotificationHealthTest {

    @Test
    fun allOkHasNoIssues() {
        val health = NotificationHealth.allOk()
        assertTrue(health.allOk)
        assertTrue(health.issues().isEmpty())
    }

    @Test
    fun allDeniedListsAllThreeIssuesInOrder() {
        val health = NotificationHealth.allDenied()
        assertFalse(health.allOk)
        assertEquals(
            listOf(
                NotificationHealthIssue.POST_NOTIFICATIONS_DENIED,
                NotificationHealthIssue.EXACT_ALARM_DENIED,
                NotificationHealthIssue.BATTERY_OPTIMIZATION_ON,
            ),
            health.issues(),
        )
    }

    @Test
    fun notificationsDeniedIsItsOwnIssue() {
        val health = NotificationHealth(
            notificationsGranted = false,
            exactAlarmGranted = true,
            batteryExempt = true,
        )
        assertEquals(listOf(NotificationHealthIssue.POST_NOTIFICATIONS_DENIED), health.issues())
    }

    @Test
    fun exactAlarmDeniedIsItsOwnIssue() {
        val health = NotificationHealth(
            notificationsGranted = true,
            exactAlarmGranted = false,
            batteryExempt = true,
        )
        assertEquals(listOf(NotificationHealthIssue.EXACT_ALARM_DENIED), health.issues())
    }

    @Test
    fun batteryOptimizationIsItsOwnIssue() {
        val health = NotificationHealth(
            notificationsGranted = true,
            exactAlarmGranted = true,
            batteryExempt = false,
        )
        assertEquals(listOf(NotificationHealthIssue.BATTERY_OPTIMIZATION_ON), health.issues())
    }

    @Test
    fun exactAlarmAvailableBelowApi31IsAlwaysTrue() {
        // Below Android 12 every alarm is exact by the platform — the
        // grant check only applies on API 31+.
        assertTrue(AlarmRequestCodes.exactAlarmAvailable(30, false))
        assertTrue(AlarmRequestCodes.exactAlarmAvailable(29, false))
    }

    @Test
    fun exactAlarmAvailableOnApi31PlusFollowsTheGrant() {
        assertTrue(AlarmRequestCodes.exactAlarmAvailable(31, true))
        assertFalse(AlarmRequestCodes.exactAlarmAvailable(31, false))
        assertTrue(AlarmRequestCodes.exactAlarmAvailable(33, true))
        assertFalse(AlarmRequestCodes.exactAlarmAvailable(33, false))
        assertTrue(AlarmRequestCodes.exactAlarmAvailable(36, true))
        assertFalse(AlarmRequestCodes.exactAlarmAvailable(36, false))
    }

    @Test
    fun transsionManufacturersGetXosGuidance() {
        assertEquals(BatteryGuidanceKind.TRANSSION_XOS, batteryGuidanceKind("Infinix"))
        assertEquals(BatteryGuidanceKind.TRANSSION_XOS, batteryGuidanceKind("TECNO"))
        assertEquals(BatteryGuidanceKind.TRANSSION_XOS, batteryGuidanceKind("itel"))
        assertEquals(BatteryGuidanceKind.TRANSSION_XOS, batteryGuidanceKind("Transsion"))
    }

    @Test
    fun otherManufacturersGetGenericGuidance() {
        assertEquals(BatteryGuidanceKind.GENERIC, batteryGuidanceKind("samsung"))
        assertEquals(BatteryGuidanceKind.GENERIC, batteryGuidanceKind("Xiaomi"))
        assertEquals(BatteryGuidanceKind.GENERIC, batteryGuidanceKind(""))
    }

    @Test
    fun xosStepsStartWithPhoneMasterAutoStart() {
        val steps = batteryStepsFor("Infinix")
        assertEquals(4, steps.size)
        assertTrue(steps[0].contains("Phone Master"))
        assertTrue(steps[0].contains("التشغيل التلقائي"))
        assertTrue(steps[1].contains("السماح بالنشاط في الخلفية"))
        assertTrue(steps[2].contains("Battery Lab"))
        assertTrue(steps[3].contains("القفل"))
    }

    @Test
    fun genericStepsHaveNoXosContent() {
        val steps = batteryStepsFor("samsung")
        assertEquals(2, steps.size)
        assertTrue(steps[0].contains("غير مقيد"))
    }

    @Test
    fun phoneMasterPackagesArePhonemasterFirst() {
        // AW item 185 fix-round correction: phonemanager is the
        // services APK with no launcher — it is only the fallback.
        assertEquals("com.transsion.phonemaster", PHONE_MASTER_PACKAGES[0])
        assertEquals("com.transsion.phonemanager", PHONE_MASTER_PACKAGES[1])
        assertEquals(2, PHONE_MASTER_PACKAGES.size)
    }

    @Test
    fun xosStepsCarryTheHonestUnverifiedNote() {
        assertTrue(XOS_STEPS_NOTE.contains("XOS 14.5"))
    }
}
