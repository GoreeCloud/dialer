package com.goreecloud.dialer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.compose.ui.platform.ComposeView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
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
@RunWith(AndroidJUnit4::class)
class DialerRuntimeSmokeTest {
    @get:Rule val composeRule = createEmptyComposeRule()
    private fun descendants(root: View): Sequence<View> = sequence {
        yield(root)
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) yieldAll(descendants(root.getChildAt(i)))
        }
    }
    private fun button(root: View, title: String): Button =
        descendants(root).filterIsInstance<Button>()
            .first { it.text.toString() == title }

    private fun textExists(root: View, phrase: String): Boolean =
        descendants(root).filterIsInstance<TextView>()
            .any { it.text.toString().contains(phrase) }

    @Test fun keypadAndNavigationAreAvailableWithoutSensitivePermissions() {
        val scenario = ActivityScenario.launch(DialerActivity::class.java)
        try {
            scenario.onActivity { activity ->
                val root = activity.window.decorView
                assertTrue(textExists(root, "Call a number"))
                val call = button(root, "Call")
                assertTrue(call.isShown)
                assertTrue(generateSequence<android.view.View>(call) { it.parent as? android.view.View }
                    .none { it is android.widget.ScrollView })
                val visibleCall = android.graphics.Rect()
                assertTrue(call.getGlobalVisibleRect(visibleCall))
                assertEquals(call.height, visibleCall.height())
                assertTrue(call.compoundDrawables.all { it == null })
                assertTrue(call.gravity and android.view.Gravity.HORIZONTAL_GRAVITY_MASK == android.view.Gravity.CENTER_HORIZONTAL)
                assertTrue(textExists(root, "Private by default"))
            }
            composeRule.onNodeWithText("Contacts").performClick()
            scenario.onActivity { assertTrue(textExists(it.window.decorView, "Contacts stay on your device")) }
            composeRule.onNodeWithText("Recents").performClick()
            scenario.onActivity { assertTrue(textExists(it.window.decorView, "Call history is only read")) }
            composeRule.onNodeWithText("Settings").performClick()
            scenario.onActivity {
                assertTrue(textExists(it.window.decorView, "Phone app"))
                val calling = descendants(it.window.decorView).first { view ->
                    view.contentDescription?.toString() == "Calling, Speed dial, SIM and voicemail"
                }
                calling.performClick()
                assertTrue(descendants(it.window.decorView).any { row ->
                    row.contentDescription?.toString() == "Carrier voicemail, Open carrier voicemail" && row.isClickable
                })
                button(it.window.decorView, "‹  Settings").performClick()
                val permissions = descendants(it.window.decorView).first { view ->
                    view.contentDescription?.toString() == "Permissions, Contacts, call history, notifications"
                }
                permissions.performClick()
                button(it.window.decorView, "Manage Android app permissions")
            }
            composeRule.onNodeWithText("Keypad").performClick()
            scenario.onActivity { assertTrue(textExists(it.window.decorView, "Call a number")) }
        } finally {
            scenario.close()
        }
    }

    @Test fun contactsUsesCompactToolbarAndRadicaleManagementLivesInSettings() {
        val scenario = ActivityScenario.launch(DialerActivity::class.java)
        try {
            composeRule.onNodeWithText("Contacts").performClick()
            scenario.onActivity { activity ->
                val root = activity.window.decorView
                val buttons = descendants(root).filterIsInstance<Button>().toList()
                val selector = buttons.single { it.contentDescription?.toString() == "Contact view, All contacts selected" }
                val create = buttons.single { it.contentDescription?.toString() == "Create contact" }
                val overflow = buttons.single { it.contentDescription?.toString() == "More contact actions" }
                assertSame(selector.parent, create.parent)
                assertSame(selector.parent, overflow.parent)
                assertTrue(selector.isClickable && create.isClickable && overflow.isClickable)
                assertFalse(textExists(root, "Radicale contacts"))
                assertFalse(buttons.any { it.text.toString() == "Open Contacts" || it.text.toString().startsWith("Address book:") })
                assertTrue(descendants(root).filterIsInstance<EditText>().any { it.hint?.toString() == "Search contacts" })
            }
            composeRule.onNodeWithText("Settings").performClick()
            scenario.onActivity { activity ->
                val root = activity.window.decorView
                val radicale = descendants(root).first { view ->
                    view.contentDescription?.toString()?.startsWith("Radicale contacts, ") == true && view.isClickable
                }
                radicale.performClick()
                assertTrue(textExists(root, "radicale.goreecloud.com · Read-only"))
                assertTrue(button(root, "‹  Settings").isClickable)
                assertTrue(descendants(root).filterIsInstance<Button>().any {
                    it.text.toString() in setOf("Connect Radicale", "Refresh contacts", "Manage saved session", "Opening contacts…")
                })
            }
        } finally { scenario.close() }
    }

    @Test fun telIntentPopulatesKeypadWithoutPlacingCall() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:+14155550123")).apply {
            setClass(context, DialerActivity::class.java)
        }
        val scenario = ActivityScenario.launch<DialerActivity>(intent)
        try {
            scenario.onActivity { activity ->
                val edit = descendants(activity.window.decorView).filterIsInstance<EditText>().first()
                assertEquals("+14155550123", edit.text.toString())
                assertTrue(textExists(activity.window.decorView, "Call a number"))
            }
        } finally {
            scenario.close()
        }
    }

    @Test fun staleCallScreenIntentDoesNotHideDialer() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:+12025550199"))
            .setClass(context, DialerActivity::class.java)
            .putExtra(DialerActivity.EXTRA_CALL_SCREEN, true)
            .putExtra(DialerActivity.EXTRA_DTMF, true)
        val scenario = ActivityScenario.launch<DialerActivity>(intent)
        try {
            scenario.onActivity { activity ->
                val root = activity.window.decorView
                val edit = descendants(root).filterIsInstance<EditText>().first()
                assertEquals("+12025550199", edit.text.toString())
                assertTrue(textExists(root, "Call a number"))
            }
        } finally { scenario.close() }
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
            val scenario = ActivityScenario.launch(DialerActivity::class.java)
            try {
                composeRule.onNodeWithContentDescription("2, ABC. Long press to load speed dial")
                    .performSemanticsAction(SemanticsActions.OnLongClick)
                scenario.onActivity { activity ->
                    val edit = descendants(activity.window.decorView).filterIsInstance<EditText>().first()
                    assertEquals("+12025550132", edit.text.toString())
                    assertTrue(textExists(activity.window.decorView, "Call a number"))
                    assertTrue(button(activity.window.decorView, "Call").isShown)
                }
            } finally { scenario.close() }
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
                if (page != "keypad") {
                    composeRule.onNodeWithText(page.replaceFirstChar { it.uppercase() }).performClick()
                }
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
        val scenario = ActivityScenario.launch(DialerActivity::class.java)
        try {
            scenario.onActivity { activity ->
                val keypad = descendants(activity.window.decorView)
                    .filterIsInstance<EditText>().first()
                keypad.setText("+1 (202) 555-0132")
                assertEquals("+1 (202) 555-0132", keypad.text.toString())
            }
            scenario.recreate()
            scenario.onActivity { activity ->
                val restored = descendants(activity.window.decorView)
                    .filterIsInstance<EditText>().first()
                assertEquals("+1 (202) 555-0132", restored.text.toString())
            }
            composeRule.onNodeWithText("Contacts").performClick()
            scenario.onActivity { assertTrue(textExists(it.window.decorView, "Contacts")) }
            scenario.recreate()
            scenario.onActivity { assertTrue(textExists(it.window.decorView, "Contacts stay on your device")) }
            composeRule.onNodeWithText("Keypad").performClick()
            scenario.onActivity { activity ->
                val restored = descendants(activity.window.decorView)
                    .filterIsInstance<EditText>().first()
                assertEquals("+1 (202) 555-0132", restored.text.toString())
            }
        } finally { scenario.close() }
    }

    @Test fun rotationDoesNotReapplyOriginalTelIntentOverDraft() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:5550100")).apply {
            setClass(context, DialerActivity::class.java)
        }
        val scenario = ActivityScenario.launch<DialerActivity>(intent)
        try {
            scenario.onActivity { activity ->
                val keypad = descendants(activity.window.decorView)
                    .filterIsInstance<EditText>().first()
                assertEquals("5550100", keypad.text.toString())
                keypad.setText("5550199")
            }
            scenario.recreate()
            scenario.onActivity { activity ->
                val keypad = descendants(activity.window.decorView)
                    .filterIsInstance<EditText>().first()
                assertEquals("5550199", keypad.text.toString())
            }
        } finally { scenario.close() }
    }

    @Test fun keypadDigitsDeleteAndLongPressZeroAreAccessibleWithoutCalling() {
        val scenario = ActivityScenario.launch(DialerActivity::class.java)
        try {
            fun assertDraft(expected: String) = scenario.onActivity { activity ->
                assertEquals(expected, descendants(activity.window.decorView).filterIsInstance<EditText>().first().text.toString())
            }
            assertDraft("")
            composeRule.onNodeWithContentDescription("2, ABC").performClick()
            composeRule.onNodeWithContentDescription("3, DEF").performClick()
            composeRule.onNodeWithContentDescription("Zero. Long press for plus").performClick()
            assertDraft("230")
            scenario.onActivity { button(it.window.decorView, "⌫").performClick() }
            assertDraft("23")
            composeRule.onNodeWithContentDescription("Zero. Long press for plus")
                .performSemanticsAction(SemanticsActions.OnLongClick)
            assertDraft("23+")
            scenario.onActivity { assertTrue(button(it.window.decorView, "⌫").performLongClick()) }
            assertDraft("")
        } finally { scenario.close() }
    }

}
