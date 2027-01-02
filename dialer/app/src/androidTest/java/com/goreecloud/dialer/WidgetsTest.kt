package com.goreecloud.dialer

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/** The widgets as a launcher builds them, with invented people. Nothing is read from the device and nothing is called. */
@RunWith(AndroidJUnit4::class)
class WidgetsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app: Context = instrumentation.targetContext
    private fun face(file: String): Bitmap = instrumentation.context.assets.open(file).use { requireNotNull(BitmapFactory.decodeStream(it)) }
    private val people by lazy { listOf(WidgetPerson("Nora Field", "+13125550142", false, face("nora.jpg")), WidgetPerson("Grandma June", "+13125550110", true, face("june.webp")),
        WidgetPerson("Theo Brandt", "+13125550127", false, null), WidgetPerson("Mateo Ruiz", "+13125550128", false, null)) }
    private val today = System.currentTimeMillis() - 60_000
    private val nora by lazy { MissedState.Somebody("Nora called twice", today, "+13125550142", 1, 3, "Nora Field", face("nora.jpg")) }

    /** Somebody who has used Dialer before: no guide and no tips in the way. */
    @Before fun notTheFirstTime() { FirstUse(app).apply { setupDone = true; tipsDone = true } }

    /** Every widget with its size in dp, below each other. */
    private fun show(name: String, dark: Boolean = false, check: (List<View>) -> Unit = {}, widgets: (Context) -> List<Triple<RemoteViews, Int, Int>>) {
        ActivityScenario.launch(DialerActivity::class.java).use { scenario ->
            var views = emptyList<View>()
            scenario.onActivity { activity ->
                val shown = activity.createConfigurationContext(Configuration(activity.resources.configuration).apply {
                    uiMode = uiMode and Configuration.UI_MODE_NIGHT_MASK.inv() or if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO })
                val density = activity.resources.displayMetrics.density
                fun px(dp: Int) = (dp * density).toInt()
                val home = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(px(16), px(48), px(16), 0); setBackgroundColor(if (dark) 0xFF334347.toInt() else 0xFFCBDADC.toInt()) }
                views = widgets(shown).map { (remote, wide, high) ->
                    val frame = FrameLayout(activity)
                    home.addView(frame, LinearLayout.LayoutParams(px(wide), px(high)).apply { bottomMargin = px(14) })
                    remote.apply(shown, frame).also { frame.addView(it, FrameLayout.LayoutParams(-1, -1)) }
                }
                activity.setContentView(home)
            }
            instrumentation.waitForIdleSync()
            Thread.sleep(500)
            instrumentation.uiAutomation.takeScreenshot()?.let { picture ->
                val folder = app.getExternalFilesDir("screenshots")?.apply { mkdirs() } ?: return@let
                FileOutputStream(File(folder, "main-widget-$name.png")).use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
                picture.recycle()
            }
            scenario.onActivity { check(views) }
        }
    }

    private fun texts(view: View): List<String> = when (view) {
        is TextView -> listOf(view.text.toString()).filter { it.isNotBlank() && view.visibility == View.VISIBLE }
        is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
        else -> emptyList()
    }
    private fun spoken(view: View): List<String> = listOfNotNull(view.contentDescription?.toString()) + if (view is ViewGroup) (0 until view.childCount).flatMap { spoken(view.getChildAt(it)) } else emptyList()

    private fun all(context: Context) = listOf(Triple(Widgets.peopleView(context, people, true, 360, 150), 360, 150), Triple(Widgets.missedView(context, nora, true, 360, 186), 360, 186),
        Triple(Widgets.missedView(context, nora, false, 174, 130), 174, 130), Triple(Widgets.missedView(context, MissedState.Nobody, true, 174, 130), 174, 130))

    @Test fun bothWidgets() = show("both", check = { (faces, missed, hidden, nobody) ->
        assertEquals(listOf("Nora", "Grandma", "Theo", "Mateo"), texts(faces))
        assertEquals(listOf("Call Nora Field", "Call Grandma June", "Call Theo Brandt", "Call Mateo Ruiz"), spoken(faces))
        assertEquals("Nora\ncalled twice", texts(missed).first())
        assertTrue(texts(missed).containsAll(listOf("Call back", "1 more")))
        assertTrue("Call Nora Field back" in spoken(missed))
        assertEquals(listOf("3 missed calls", "Names are hidden"), texts(hidden))
        assertEquals(listOf("All caught up", "No missed calls"), texts(nobody))
    }) { all(it) }
    @Test fun bothWidgetsInDark() = show("both-dark", dark = true) { all(it) }

    @Test fun otherStates() = show("states", check = { views ->
        assertEquals(listOf("Pick favorites", "In Dialer"), texts(views[0]))
        assertEquals(listOf("Not allowed yet", "Tap to set it up"), texts(views[1]))
        assertTrue(texts(views[2]).first().startsWith("(312) 555-0188 called"))
        assertEquals(2, texts(views[4]).size)
    }) { context -> listOf(
        Triple(Widgets.peopleView(context, emptyList(), true, 174, 120), 174, 120),
        Triple(Widgets.missedView(context, MissedState.NotAllowed, true, 174, 120), 174, 120),
        Triple(Widgets.missedView(context, MissedState.Somebody("(312) 555-0188 called", today, "+13125550188", 0, 1, null, null), true, 340, 150), 340, 150),
        Triple(Widgets.missedView(context, MissedState.Somebody("Theo called", today, "+13125550127", 2, 3, "Theo Brandt", null), true, 340, 150), 340, 150),
        Triple(Widgets.peopleView(context, people, true, 170, 110), 170, 110)) }

    private fun art(view: View): List<Bitmap> = when (view) {
        is ImageView -> listOf((view.drawable as BitmapDrawable).bitmap)
        is ViewGroup -> (0 until view.childCount).flatMap { art(view.getChildAt(it)) }
        else -> emptyList()
    }

    @Test fun namesStayOutWhenTheyAreHidden() = show("hidden", check = { (faces, different, small) ->
        assertEquals(listOf("1", "2"), texts(small))
        // Only the place in the row, never a name.
        assertEquals(listOf("1", "2", "3", "4"), texts(faces))
        assertEquals(listOf("1", "2", "3", "4"), texts(different))
        val slots = (1..4).map { "Show favorite $it in Dialer" }
        assertEquals(slots, spoken(faces))
        assertEquals(slots, spoken(different))
        val originalArt = art(faces)
        val differentArt = art(different)
        assertEquals(4, originalArt.size)
        assertEquals(4, differentArt.size)
        // Changing every name and photo must not change a single pixel of a hidden tile.
        assertTrue(originalArt.zip(differentArt).all { (one, other) -> one.sameAs(other) })
    }) { context ->
        val different = people.reversed().mapIndexed { index, person ->
            WidgetPerson("Different ${index + 1}", person.number, person.several, person.photo)
        }
        listOf(
            Triple(Widgets.peopleView(context, people, false, 360, 150), 360, 150),
            Triple(Widgets.peopleView(context, different, false, 360, 150), 360, 150),
            Triple(Widgets.peopleView(context, people, false, 174, 120), 174, 120),
        )
    }

    /** The number is white and stands on the figure or beside it, so every solid color of the tile has to carry white text. */
    @Test fun hiddenSlotsCarryWhiteText() {
        for ((width, height) in listOf(82 to 420, 90 to 60, 90 to 150, 350 to 150)) {
            val bitmap = WidgetArt.somebody(width, height, 0f, true, true)
            var figure = 0
            for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
                val color = bitmap.getPixel(x, y)
                if (color == WidgetArt.FIGURE) figure++
                val contrast = 1.05 / (android.graphics.Color.luminance(color) + .05)
                assertTrue("white on ${Integer.toHexString(color)} has only $contrast", contrast >= 4.5)
            }
            assertTrue("the figure can be seen in $width x $height", figure > width * height / 12)
        }
    }

    /** A home screen applies an update to the tiles that are already there. */
    @Test fun aRefreshReplacesTheTiles() {
        instrumentation.runOnMainSync {
            val frame = FrameLayout(app)
            val placed = Widgets.peopleView(app, people, true, 360, 150).apply(app, frame)
            assertEquals(listOf("Nora", "Grandma", "Theo", "Mateo"), texts(placed))
            Widgets.peopleView(app, people, false, 360, 150).reapply(app, placed)
            assertEquals(listOf("1", "2", "3", "4"), texts(placed))
            Widgets.peopleView(app, people.take(2), true, 360, 150).reapply(app, placed)
            assertEquals(listOf("Nora", "Grandma"), texts(placed))
        }
    }

    @Test fun savedFavoritesCanBeReadAndErased() {
        val store = WidgetPeople(app)
        try {
            store.save(people)
            val read = requireNotNull(store.read())
            assertEquals(people.map { Triple(it.name, it.number, it.several) }, read.map { Triple(it.name, it.number, it.several) })
            assertTrue(maxOf(requireNotNull(read[0].photo).width, read[0].photo!!.height) <= 720)
            assertNull(read[2].photo)
            store.clear()
            assertNull(store.read())
            assertFalse(File(app.filesDir, "widget").exists())
        } finally { store.clear() }
    }

    @Test fun withoutPermissionNothingIsRead() {
        if (app.checkSelfPermission(android.Manifest.permission.READ_CALL_LOG) != android.content.pm.PackageManager.PERMISSION_GRANTED) assertSame(MissedState.NotAllowed, WidgetData.missed(app))
        if (app.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != android.content.pm.PackageManager.PERMISSION_GRANTED) assertTrue(WidgetData.phoneFavorites(app).isEmpty())
    }
}
