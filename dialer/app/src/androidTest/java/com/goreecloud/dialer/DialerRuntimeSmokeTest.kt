package com.goreecloud.dialer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream
import android.net.Uri
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import org.junit.runner.RunWith

/**
 * Disposable emulator checks only. Never places a real call or requests phone
 * role/permission, so these tests are safe to run without a SIM.
 */
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class DialerRuntimeSmokeTest {
    @get:Rule val composeRule = createEmptyComposeRule()
    private fun number() = composeRule.onNodeWithContentDescription("Phone number")
    private fun assertDraft(expected: String) {
        composeRule.waitForIdle()
        assertEquals(expected, number().fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
    }
    private fun tab(id: String) { composeRule.onNodeWithTag("tab-$id").performClick(); composeRule.waitForIdle() }
    private fun press(description: String) = composeRule.onNodeWithContentDescription(description).performClick()
    private fun hold(description: String) = composeRule.onNodeWithContentDescription(description).performSemanticsAction(SemanticsActions.OnLongClick)

    @Test fun keypadAndNavigationAreAvailableWithoutSensitivePermissions() {
        ActivityScenario.launch(DialerActivity::class.java).use {
            composeRule.onNodeWithText("Name or number").assertIsDisplayed()
            composeRule.onNodeWithContentDescription("Place phone call").assertIsDisplayed()
            composeRule.onNodeWithContentDescription("Voicemail").assertIsDisplayed()
            tab("contacts")
            composeRule.onNodeWithText("See your people here").assertIsDisplayed()
            composeRule.onNodeWithText("Allow contacts").assertIsDisplayed()
            tab("recents")
            composeRule.onNodeWithText("See who called").assertIsDisplayed()
            composeRule.onNodeWithText("Allow call history").assertIsDisplayed()
            press("Settings")
            composeRule.waitForIdle()
            composeRule.onNodeWithText("When someone calls").performScrollTo().assertIsDisplayed()
            // Back leads to the page Settings was opened from.
            composeRule.onNodeWithContentDescription("Back").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("See who called").assertIsDisplayed()
            tab("keypad")
            composeRule.onNodeWithText("Name or number").assertIsDisplayed()
        }
    }

    @Test fun everySettingsPageOpensAndGoesBack() {
        ActivityScenario.launch(DialerActivity::class.java).use {
            press("Settings")
            composeRule.waitForIdle()
            for ((row, inside) in listOf("When someone calls" to "Show who it is when locked", "Speed dial" to "Hold a key to bring up its number. It never calls by itself.",
                "Contacts" to "Family book", "What Dialer can see" to "Tracks you or shows ads")) {
                composeRule.onNodeWithText(row).performScrollTo().performClick()
                composeRule.waitForIdle()
                composeRule.onNodeWithText(inside).performScrollTo().assertIsDisplayed()
                composeRule.onNodeWithContentDescription("Back").performScrollTo().performClick()
                composeRule.waitForIdle()
                composeRule.onNodeWithText("Your phone app", substring = true, ignoreCase = true).performScrollTo().assertIsDisplayed()
            }
            composeRule.onNodeWithText("Quiet callers").performScrollTo().performClick()
            composeRule.waitForIdle()
            press("Back")
        }
    }

    @Test fun choosingSomeoneForSpeedDialCanBeLeft() {
        val store = SpeedDialStore(InstrumentationRegistry.getInstrumentation().targetContext)
        store.clear()
        ActivityScenario.launch(DialerActivity::class.java).use {
            press("Settings")
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Speed dial").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onAllNodesWithText("Choose someone")[0].performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Choose someone for 2").assertIsDisplayed()
            press("Back")
            composeRule.waitForIdle()
            composeRule.onAllNodesWithText("Choose someone")[0].assertIsDisplayed()
            assertTrue(store.entries().isEmpty())
        }
    }

    @Test fun telIntentPopulatesKeypadWithoutPlacingCall() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:+14155550123")).setClass(context, DialerActivity::class.java)
        ActivityScenario.launch<DialerActivity>(intent).use { assertDraft("+14155550123") }
    }

    @Test fun staleCallScreenIntentDoesNotHideDialer() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:+12025550199"))
            .setClass(context, DialerActivity::class.java)
            .putExtra(DialerActivity.EXTRA_CALL_SCREEN, true)
            .putExtra(DialerActivity.EXTRA_DTMF, true)
        ActivityScenario.launch<DialerActivity>(intent).use {
            assertDraft("+12025550199")
            composeRule.onNodeWithContentDescription("Place phone call").assertIsDisplayed()
        }
    }

    @Test fun installedPackageAllowsRadicaleNetworkButNoUnnecessaryWritePermission() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val packageInfo = context.packageManager.getPackageInfo(
            context.packageName, PackageManager.GET_PERMISSIONS
        )
        val requested = packageInfo.requestedPermissions?.toList().orEmpty()
        assertTrue(requested.contains(Manifest.permission.INTERNET))
        assertFalse(requested.contains(Manifest.permission.WRITE_CONTACTS))
        assertFalse(requested.contains(Manifest.permission.WRITE_CALL_LOG))
        assertFalse(requested.contains(Manifest.permission.READ_SMS))
    }
    @Test fun favoritesAreLocalReversibleAndNotRawPhoneNumbers() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val store = FavoritesStore(app)
        val testContactId = Long.MAX_VALUE - 7L
        store.remove(testContactId)
        try {
            assertFalse(store.contains(testContactId))
            assertTrue(store.toggle(testContactId))
            assertTrue(store.contains(testContactId))
            assertFalse(store.all().any { "555" in it || "+" in it })
            assertFalse(store.toggle(testContactId))
            assertFalse(store.contains(testContactId))
            assertTrue(store.toggle(testContactId))
            store.remove(testContactId)
            assertFalse(store.contains(testContactId))
        } finally {
            store.remove(testContactId)
        }
    }

    @Test fun localScreeningIsOptInAndRulesCanBeRemoved() {
        val store = LocalScreeningStore(InstrumentationRegistry.getInstrumentation().targetContext)
        store.clear()
        try {
            assertFalse(store.enabled())
            assertTrue(store.numbers().isEmpty())
            assertFalse(store.add("911"))
            assertTrue(store.add("+1 (202) 555-0132"))
            assertTrue(store.add("+12025550132"))
            assertEquals(setOf("+12025550132"), store.numbers())
            assertFalse(store.enabled())
            store.setEnabled(true)
            assertTrue(store.enabled())
            store.remove("+12025550132")
            assertTrue(store.numbers().isEmpty())
        } finally { store.clear() }
        assertFalse(store.enabled())
    }

    @Test fun speedDialStoresValidatedSlotsAndLoadsWithoutCalling() {
        val store = SpeedDialStore(InstrumentationRegistry.getInstrumentation().targetContext)
        store.clear()
        try {
            assertFalse(store.assign(1, "2025550132"))
            assertFalse(store.assign(2, "911"))
            assertTrue(store.assign(2, "+1 (202) 555-0132"))
            assertEquals(mapOf(2 to "+12025550132"), store.entries())
            ActivityScenario.launch(DialerActivity::class.java).use {
                hold("2, ABC. Hold for +1 202-555-0132")
                assertDraft("+12025550132")
                composeRule.onNodeWithContentDescription("Place phone call").assertIsDisplayed()
            }
            store.remove(2)
            assertTrue(store.entries().isEmpty())
        } finally { store.clear() }
    }

    @Test fun hardBlockIsSeparatelyOptInAndLocalRulesAreReversible() {
        val store = LocalScreeningStore(InstrumentationRegistry.getInstrumentation().targetContext)
        store.clear()
        try {
            assertFalse(store.enabled())
            assertFalse(store.rejectEnabled())
            assertTrue(store.addRejected("+12025550132"))
            assertTrue(store.addAllowed("+12025550132"))
            assertFalse(store.addRejected("911"))
            assertEquals(setOf("+12025550132"), store.rejected())
            assertEquals(setOf("+12025550132"), store.allowed())
            store.setRejectEnabled(true)
            assertTrue(store.rejectEnabled())
            store.removeRejected("+12025550132")
            assertTrue(store.rejected().isEmpty())
        } finally { store.clear() }
        assertFalse(store.rejectEnabled())
        assertTrue(store.allowed().isEmpty())
    }

    @Test fun captureOfflineEmptyStateScreensForReview() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val scenario = ActivityScenario.launch(DialerActivity::class.java)
        try {
            val pages = listOf("keypad", "recents", "contacts", "settings")
            for (page in pages) {
                if (page == "settings") press("Settings") else tab(page)
                composeRule.waitForIdle()
                instrumentation.waitForIdleSync()
                // A blank image on some accelerated emulators is not a
                // telephony test failure. CI records only available evidence.
                val bitmap: Bitmap? = instrumentation.uiAutomation.takeScreenshot()
                if (bitmap != null) {
                    val context = instrumentation.targetContext
                    val folder = context.getExternalFilesDir("screenshots")
                        ?: continue
                    folder.mkdirs()
                    FileOutputStream(File(folder, "$page.png")).use {
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                    bitmap.recycle()
                }
            }
        } finally {
            scenario.close()
        }
    }

    @Test fun activityRecreationRetainsDraftAndSelectedPage() {
        ActivityScenario.launch(DialerActivity::class.java).use { scenario ->
            number().performTextInput("+1 (202) 555-0132")
            assertDraft("+1 (202) 555-0132")
            scenario.recreate()
            assertDraft("+1 (202) 555-0132")
            tab("contacts")
            scenario.recreate()
            composeRule.onNodeWithText("See your people here").assertIsDisplayed()
            tab("keypad")
            assertDraft("+1 (202) 555-0132")
        }
    }

    @Test fun rotationDoesNotReapplyOriginalTelIntentOverDraft() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:5550100")).setClass(context, DialerActivity::class.java)
        ActivityScenario.launch<DialerActivity>(intent).use { scenario ->
            assertDraft("5550100")
            number().performTextReplacement("5550199")
            scenario.recreate()
            assertDraft("5550199")
        }
    }

    @Test fun keypadDigitsDeleteAndHoldingZeroWorkWithoutCalling() {
        ActivityScenario.launch(DialerActivity::class.java).use {
            assertDraft("")
            press("2, ABC"); press("3, DEF"); press("Zero. Hold for plus")
            assertDraft("230")
            press("Delete last digit")
            assertDraft("23")
            hold("Zero. Hold for plus")
            assertDraft("23+")
            hold("Delete last digit")
            assertDraft("")
        }
    }

    @Test fun digitsGoWhereTheCursorIs() {
        ActivityScenario.launch(DialerActivity::class.java).use {
            press("2, ABC"); press("4, GHI")
            number().performTextInputSelection(TextRange(1))
            press("3, DEF")
            assertDraft("234")
            press("Delete last digit")
            assertDraft("24")
        }
    }
}
