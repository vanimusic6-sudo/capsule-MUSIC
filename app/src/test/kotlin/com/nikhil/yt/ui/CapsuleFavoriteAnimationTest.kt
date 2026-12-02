package com.nikhil.yt.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.nikhil.yt.R
import com.nikhil.yt.ui.component.CapsuleFavoriteColors
import com.nikhil.yt.ui.component.CapsuleFavoriteIcon
import com.nikhil.yt.ui.component.PlaylistAction
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CapsuleFavoriteAnimationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun pressDeformsTheHeartAndEachClickTogglesItsOpeningOnce() {
        var liked by mutableStateOf(false)
        var clicks = 0
        compose.setContent {
            MaterialTheme {
                val interaction = remember { MutableInteractionSource() }
                Box(Modifier.background(Color.Black)) {
                    IconButton(
                        onClick = { clicks++; liked = !liked },
                        interactionSource = interaction,
                        modifier = Modifier.size(72.dp).testTag("like-button"),
                    ) {
                        CapsuleFavoriteIcon(liked, Color.White,
                            Modifier.size(48.dp).testTag("heart"), interaction)
                    }
                }
            }
        }
        val initial = capture()
        assertEquals(0, AndroidColor.red(initial.getPixel(initial.width / 2, initial.height / 2)))
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("like-button").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(160)
        val pressed = capture()
        assertTrue("The pressed heart must become wider", inkWidth(pressed) > inkWidth(initial))
        assertTrue("The pressed heart must become shorter", inkHeight(pressed) < inkHeight(initial))
        compose.onNodeWithTag("like-button").performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1000)
        val filled = capture()
        assertEquals(1, clicks)
        val active = CapsuleFavoriteColors.active.toArgb()
        val filledCenter = filled.getPixel(filled.width / 2, filled.height / 2)
        assertEquals(AndroidColor.red(active), AndroidColor.red(filledCenter))
        assertEquals(AndroidColor.green(active), AndroidColor.green(filledCenter))
        assertEquals(AndroidColor.blue(active), AndroidColor.blue(filledCenter))
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.action_remove_like)).assertIsDisplayed()
        compose.onNodeWithTag("like-button").performClick()
        compose.mainClock.advanceTimeBy(1000)
        val empty = capture()
        assertEquals(2, clicks)
        assertEquals(0, AndroidColor.red(empty.getPixel(empty.width / 2, empty.height / 2)))
        assertEquals(inkWidth(initial), inkWidth(empty))
        assertEquals(inkHeight(initial), inkHeight(empty))
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.action_like)).assertIsDisplayed()
        compose.mainClock.autoAdvance = true
    }


    @Test fun explicitUserActionTokenKeepsDelayedStateChangeAnimated() {
        var liked by mutableStateOf(false)
        var actionToken by mutableStateOf(0)
        compose.setContent {
            MaterialTheme {
                Box(Modifier.background(Color.Black)) {
                    CapsuleFavoriteIcon(
                        liked = liked,
                        tint = Color.White,
                        modifier = Modifier.size(48.dp).testTag("heart-token"),
                        userActionToken = actionToken,
                    )
                }
            }
        }

        compose.mainClock.autoAdvance = false
        compose.runOnIdle { actionToken += 1 }
        compose.mainClock.advanceTimeBy(400)
        compose.runOnIdle { liked = true }
        compose.mainClock.advanceTimeBy(100)
        val midway = captureTag("heart-token")
        val midwayRed = AndroidColor.red(midway.getPixel(midway.width / 2, midway.height / 2))
        compose.mainClock.advanceTimeBy(600)
        val settled = captureTag("heart-token")
        val settledRed = AndroidColor.red(settled.getPixel(settled.width / 2, settled.height / 2))
        compose.mainClock.autoAdvance = true

        assertTrue("explicit action token must animate instead of snapping", midwayRed < settledRed)
        assertTrue("favorite must finish filled", settledRed > 100)
    }

    @Test fun mountedStateChangesAnimateWithoutPressAndTrackReplacementSnaps() {
        var liked by mutableStateOf(false)
        var mediaId by mutableStateOf("first")
        compose.setContent {
            Box(Modifier.background(Color.Black)) {
                CapsuleFavoriteIcon(liked = liked, tint = Color.White, stateKey = mediaId,
                    modifier = Modifier.size(48.dp).testTag("heart"))
            }
        }
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { liked = true }
        compose.mainClock.advanceTimeBy(64)
        val intermediate = capture()
        compose.mainClock.advanceTimeBy(300)
        val final = capture()
        assertTrue(AndroidColor.red(intermediate.getPixel(intermediate.width / 2, intermediate.height / 2)) <
            AndroidColor.red(final.getPixel(final.width / 2, final.height / 2)))
        compose.runOnIdle { mediaId = "next"; liked = false }
        compose.mainClock.advanceTimeByFrame()
        val fresh = capture()
        assertEquals(0, AndroidColor.red(fresh.getPixel(fresh.width / 2, fresh.height / 2)))
        compose.mainClock.autoAdvance = true
    }

    @Test fun firstFavoriteOnNewPlaybackIdentityDoesNotSnapWhenDatabaseCatchesUp() {
        var mediaId by mutableStateOf("first")
        var databaseId by mutableStateOf("first")
        var databaseLiked by mutableStateOf(false)
        var actionToken by mutableStateOf(0)
        compose.setContent {
            Box(Modifier.background(Color.Black)) {
                CapsuleFavoriteIcon(
                    liked = databaseId == mediaId && databaseLiked,
                    tint = Color.White, stateKey = mediaId, userActionToken = actionToken,
                    modifier = Modifier.size(48.dp).testTag("heart"),
                )
            }
        }
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { mediaId = "second"; actionToken = 0 }
        compose.mainClock.advanceTimeByFrame()
        compose.runOnIdle { actionToken++ }
        compose.mainClock.advanceTimeBy(400)
        compose.runOnIdle { databaseId = "second"; databaseLiked = true }
        compose.mainClock.advanceTimeBy(64)
        val midway = capture()
        compose.mainClock.advanceTimeBy(400)
        val settled = capture()
        compose.mainClock.autoAdvance = true
        assertTrue(AndroidColor.red(midway.getPixel(midway.width / 2, midway.height / 2)) <
            AndroidColor.red(settled.getPixel(settled.width / 2, settled.height / 2)))
    }

    @Test fun playlistFavoriteUsesTheSharedAnimatedHeart() {
        var liked by mutableStateOf(false)
        var clicks = 0
        compose.setContent {
            MaterialTheme {
                Row(Modifier.size(120.dp, 60.dp)) {
                    PlaylistAction(
                        icon = if (liked) R.drawable.favorite else R.drawable.favorite_border,
                        label = "favorite",
                        onClick = { clicks++; liked = !liked },
                        favoriteKey = "playlist",
                    )
                }
            }
        }
        compose.onNodeWithContentDescription("favorite").performClick()
        compose.waitForIdle()
        assertEquals(1, clicks)
        compose.onNodeWithContentDescription(
            compose.activity.getString(R.string.action_remove_like), useUnmergedTree = true,
        ).assertIsDisplayed()
    }

    private fun inkWidth(image: Bitmap): Int {
        val columns = (0 until image.width).filter { x ->
            (0 until image.height).any { y -> AndroidColor.red(image.getPixel(x, y)) > 200 }
        }
        return columns.last() - columns.first() + 1
    }

    private fun inkHeight(image: Bitmap): Int {
        val rows = (0 until image.height).filter { y ->
            (0 until image.width).any { x -> AndroidColor.red(image.getPixel(x, y)) > 200 }
        }
        return rows.last() - rows.first() + 1
    }

    private fun capture(): Bitmap = captureTag("heart")

    private fun captureTag(tag: String): Bitmap {
        compose.waitForIdle()
        val bounds = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        lateinit var bitmap: Bitmap
        compose.runOnIdle {
            bitmap = Bitmap.createBitmap(bounds.width.roundToInt(), bounds.height.roundToInt(), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.translate(-bounds.left, -bounds.top)
            compose.activity.findViewById<View>(android.R.id.content).draw(canvas)
        }
        return bitmap
    }
}
