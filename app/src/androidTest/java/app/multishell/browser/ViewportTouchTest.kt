package app.multishell.browser

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import kotlin.math.min

class ViewportTouchTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun phoneAndDesktopTouchCoordinates() {
        val touches = LinkedBlockingQueue<Pair<Float, Float>>()
        val device = InstrumentationRegistry.getInstrumentation()
        val activity = ui.activity
        val window = activity.window.decorView
        for (size in listOf(null, ScreenSize(1280,720), ScreenSize(390,844))) {
            val page = View(activity)
            ui.runOnUiThread {
                page.setOnTouchListener { view, event ->
                    if (event.actionMasked == MotionEvent.ACTION_UP) {
                        touches.offer(event.x / view.width to event.y / view.height)
                        view.performClick()
                    }
                    true
                }
                activity.setContent {
                    Box(Modifier.fillMaxSize().padding(top = 90.dp, bottom = 80.dp)) {
                        BrowserSurface(page, size)
                    }
                }
            }
            ui.waitForIdle()
            ui.waitUntil(4000) { page.width > 0 && page.isAttachedToWindow }
            val density = activity.resources.displayMetrics.density
            val w = window.width.toFloat()
            val h = window.height - 170 * density
            val scale = if (size == null) 1f else min(w / page.width, h / page.height)
            val viewportWidth = page.width * scale
            val viewportHeight = page.height * scale
            val left = (w - viewportWidth) / 2f
            val top = 90 * density + (h - viewportHeight) / 2f
            for ((x,y) in listOf(.08f to .1f,.92f to .1f,.5f to .5f,.08f to .9f,.92f to .9f)) {
                val time = SystemClock.uptimeMillis()
                for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                    val event = MotionEvent.obtain(time, SystemClock.uptimeMillis(), action,
                        left + x * viewportWidth, top + y * viewportHeight, 0)
                    event.source = InputDevice.SOURCE_TOUCHSCREEN
                    device.sendPointerSync(event)
                    event.recycle()
                }
                val result = touches.poll(2, TimeUnit.SECONDS)
                assertNotNull("missed $size at ($x,$y)", result)
                assertEquals("X at $size", x, result!!.first, .012f)
                assertEquals("Y at $size", y, result.second, .012f)
            }
        }
    }
}
