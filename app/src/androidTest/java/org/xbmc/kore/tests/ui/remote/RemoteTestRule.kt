package org.xbmc.kore.tests.ui.remote

import android.view.View
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.TestRule
import org.xbmc.kore.R
import org.xbmc.kore.tests.ui.AbstractTestClass
import org.xbmc.kore.ui.sections.remote.RemoteActivity

/** Existing integration tests own the launch and re-launch of RemoteActivity. */
class RemoteTestRule(private val compose: ComposeTestRule = createEmptyComposeRule()) : TestRule by compose {
    private fun label(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)
    private fun pad() = compose.onNodeWithContentDescription(label(R.string.remote_touchpad))

    fun swipe(x: Int, y: Int) {
        pad().performTouchInput {
            val distance = 24 * density
            swipe(center, center + Offset(x * distance, y * distance), durationMillis = 120)
        }
        compose.waitForIdle()
    }

    fun tap() {
        pad().performTouchInput { click() }
        compose.waitForIdle()
    }

    fun waitForPlayback(activity: RemoteActivity) {
        compose.waitUntil(5000) {
            compose.runOnUiThread {
                val remote = activity.findViewById<View>(R.id.remote_touchpad)
                (remote.parent as View).findViewById<View>(R.id.media_panel).isShown
            }
        }
    }

    fun waitForSeek(step: String) {
        compose.waitUntil(3000) { AbstractTestClass.getPlayerHandler().lastSeekStep == step }
    }

    fun seek(forward: Boolean) {
        pad().performTouchInput {
            val spread = Offset(0f, 20 * density)
            val delta = Offset((if (forward) 60 else -60) * density, 0f)
            down(0, center - spread)
            down(1, center + spread)
            updatePointerTo(0, center - spread + delta)
            updatePointerTo(1, center + spread + delta)
            move()
            up(1)
            up(0)
        }
        compose.waitForIdle()
    }

    fun contextMenu() {
        pad().performSemanticsAction(SemanticsActions.OnLongClick)
        compose.waitForIdle()
    }

    fun click(id: Int) {
        compose.onNodeWithText(label(id)).performClick()
        compose.waitForIdle()
    }

    fun holdInfo() {
        compose.onNodeWithText(label(R.string.info)).performTouchInput { longClick() }
        compose.waitForIdle()
    }
}
