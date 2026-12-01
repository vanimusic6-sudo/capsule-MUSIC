package com.nikhil.yt.ui.component

import android.app.Application
import com.nikhil.yt.ui.player.CapsuleVideoArtworkTransition
import com.nikhil.yt.ui.player.capsuleInlineLyricsStops
import com.nikhil.yt.ui.player.CAPSULE_COVER_HANDOFF_MS
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerOpeningMotionTest {
    @Test fun videoPageNeverInheritsTheAudioOpeningImpulse() {
        for (i in -100..200) {
            val impulse = i / 100f
            assertEquals(1f, playerPageMediaScale(true, impulse), 0f)
            assertTrue(playerPageMediaScale(false, impulse) in 1f..1.025f)
        }
        assertEquals(1f, playerPageMediaScale(true, Float.NaN), 0f)
        assertEquals(1f, playerPageMediaScale(false, Float.NaN), 0f)
        assertEquals(1.025f, playerPageMediaScale(false, 1f), 0f)
    }

    @Test fun foregroundHandoffHasNoHeldBlankIntervalAndNeverOverlaps() {
        var miniPrevious = 1f
        var fullPrevious = 0f
        var empty = 0
        for (step in 0..1000) {
            val p = step / 1000f
            val mini = playerMiniInterfaceAlpha(p)
            val full = playerFullInterfaceAlpha(p)
            assertTrue(mini in 0f..miniPrevious && full in fullPrevious..1f)
            assertEquals("No simultaneous foregrounds at $p", 0f, mini * full, 0f)
            if (mini == 0f && full == 0f) {
                empty++
                assertTrue("Only the foregrounds disappear, not the material",
                    playerMiniDrawAlpha(p) > 0f || playerPresentationOpacity(p) > 0f)
            }
            miniPrevious = mini
            fullPrevious = full
        }
        assertTrue("Only the exact crossover may be empty", empty <= 1)
        assertEquals(0f, playerMiniInterfaceAlpha(PLAYER_INTERFACE_HANDOFF), 0f)
        assertEquals(0f, playerFullInterfaceAlpha(PLAYER_INTERFACE_HANDOFF), 0f)
        assertTrue(playerMiniInterfaceAlpha(PLAYER_INTERFACE_HANDOFF - 0.01f) > 0f)
        assertTrue(playerFullInterfaceAlpha(PLAYER_INTERFACE_HANDOFF + 0.01f) > 0f)
        assertEquals(0f, miniPrevious, 0f)
        assertEquals(1f, fullPrevious, 0f)
        assertEquals(1f, playerMiniInterfaceAlpha(0f), 0f)
        assertEquals(0f, playerFullInterfaceAlpha(0f), 0f)
    }

    @Test fun preparedSceneTravelsWithTheShellWithoutLeavingLowerControlsOffscreen() {
        for (density in listOf(1f, 2f, 3f)) for (heightDp in listOf(500f, 700f, 1000f)) {
            val height = heightDp * density
            val dockTop = (heightDp - 110f) * density
            var previous = Float.POSITIVE_INFINITY
            for (step in 0..1000) {
                val p = step / 1000f
                val frameTop = dockTop * (1f - playerFrameGeometryProgress(p))
                val travel = playerSceneContentTravelY(frameTop, density)
                assertTrue(travel in 0f..minOf(frameTop, 32f * density))
                assertTrue(travel <= previous + 0.001f)
                previous = travel
                if (p >= 0.45f) {
                    // Typical bottom transport zone has a 32dp bottom inset.
                    // Both edges must be available during the moving shell,
                    // rather than entering only as the sheet reaches the top.
                    val controlBottom = height - 32f * density + travel
                    val controlTop = controlBottom - 84f * density
                    assertTrue(controlBottom <= height)
                    assertTrue(controlTop >= frameTop)
                }
            }
            assertEquals(0f, previous, 0f)
        }
        assertEquals(0f, playerSceneContentTravelY(Float.NaN, 1f), 0f)
        assertEquals(0f, playerSceneContentTravelY(500f, 0f), 0f)
    }

    @Test fun foregroundLayerDoesNotMultiplyThePageFadeTwice() {
        for (step in 0..1000) for (velocity in listOf(-4f, 0f, 1f, 4f)) {
            val p = step / 1000f
            val outer = playerTravelPresentationOpacity(p, velocity)
            val target = playerFullInterfaceAlpha(p)
            val effective = outer * playerSceneForegroundLayerAlpha(p, velocity)
            assertEquals(minOf(outer, target), effective, 0.0001f)
        }
    }

    @Test fun foregroundFadeIsSoftAtRealDisplayFrameIntervals() {
        for (opening in listOf(true, false)) {
            val animation = TargetBasedAnimation(
                animationSpec = if (opening) PlayerOpenAnimation else PlayerCloseAnimation,
                typeConverter = Float.VectorConverter,
                initialValue = if (opening) 0f else 1000f,
                targetValue = if (opening) 1000f else 0f,
            )
            for (hz in listOf(60, 90, 120)) {
                var priorMini = if (opening) 1f else 0f
                var priorFull = if (opening) 0f else 1f
                var blankFrames = 0
                var frame = 0
                while (frame * 1_000_000_000L / hz <= animation.durationNanos) {
                    val p = animation.getValueFromNanos(frame * 1_000_000_000L / hz) / 1000f
                    val mini = playerMiniInterfaceAlpha(p)
                    val full = playerFullInterfaceAlpha(p)
                    assertTrue("No abrupt mini fade at $hz Hz", abs(mini - priorMini) <= 0.30f)
                    assertTrue("No abrupt full fade at $hz Hz", abs(full - priorFull) <= 0.30f)
                    assertEquals(0f, mini * full, 0f)
                    if (mini == 0f && full == 0f) blankFrames++
                    priorMini = mini
                    priorFull = full
                    frame++
                }
                assertTrue("Do not hold an empty intermediate frame at $hz Hz", blankFrames <= 1)
            }
        }
    }

    @Test fun mediaDissolveIsContinuousAndReversibleWithOverlap() {
        assertEquals(1f, playerMediaSourceAlpha(0f), 0f)
        assertEquals(0f, playerMediaDestinationAlpha(0f), 0f)
        assertEquals(0f, playerMediaSourceAlpha(1f), 0f)
        assertEquals(1f, playerMediaDestinationAlpha(1f), 0f)
        assertTrue(playerMediaSourceAlpha(0.45f) > 0f)
        assertTrue(playerMediaDestinationAlpha(0.45f) > 0f)
        for (i in 1..1000) {
            val p = i / 1000f
            val prior = (i - 1) / 1000f
            assertTrue(playerMediaSourceAlpha(p) <= playerMediaSourceAlpha(prior) + 0.000001f)
            assertTrue(playerMediaDestinationAlpha(p) >= playerMediaDestinationAlpha(prior) - 0.000001f)
            assertTrue(abs(playerMediaSourceAlpha(p) - playerMediaSourceAlpha(prior)) < 0.01f)
            assertTrue(abs(playerMediaDestinationAlpha(p) - playerMediaDestinationAlpha(prior)) < 0.01f)
        }
    }
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var state: BottomSheetState
    private val foreground = mutableStateOf(true)
    private var miniDraws = 0
    private var miniMounts = 0
    private var miniDisposals = 0
    private var sceneDraws = 0
    private var sceneCompositions = 0
    private var navigationClicks = 0
    private var backgroundBacks = 0
    private var controlClicks = 0
    private var compactClicks = 0
    private var sharedDecoded by mutableStateOf(true)
    private var nestedSurface = false
    private val routeEpoch = mutableStateOf(0)
    private var contentMounts = 0
    private var contentDisposals = 0
    private val measuredContent = mutableListOf<IntSize>()

    private fun mount(portraitPoster: Boolean = false, actualArtworkCard: Boolean = false, decodedArtwork: Boolean = true) {
        sharedDecoded = decodedArtwork
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme {
                val fixturePainter = remember {
                    object : Painter() {
                        override val intrinsicSize = Size(180f, 180f)
                        override fun DrawScope.onDraw() {
                            drawRect(Color(0xFFFFBF4C))
                            drawCircle(Color.Cyan, radius = size.minDimension * 0.25f)
                        }
                    }
                }
                state = rememberBottomSheetState(0.dp, 700.dp, 110.dp,
                    initialAnchor = COLLAPSED_ANCHOR, playerMotion = true)
                PlayerTransitionLifetime(state, foreground.value)
                val modal by remember { derivedStateOf {
                    state.isExpandedOrExpanding || shouldRenderExpandedSurface(state.visualProgress, state.isDismissed)
                } }
                val back = remember { PlayerBackAction() }
                DisposableEffect(back) {
                    back.callback = { if (nestedSurface) nestedSurface = false else state.collapseSoft() }
                    onDispose { back.callback = null }
                }
                Box(Modifier.size(360.dp, 700.dp).clipToBounds().background(Color.Black).testTag("scene")) {
                    PlayerSceneBackdrop(progress = { state.visualProgress }, blocked = modal) {
                        sceneCompositions++
                        Scaffold(
                            containerColor = Color(0xFF317B50),
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            bottomBar = {
                                Box(Modifier.fillMaxWidth().height(60.dp).background(Color.Blue)
                                    .clickable { navigationClicks++ }.testTag("navigation"))
                            },
                        ) { padding ->
                            Box(Modifier.fillMaxSize().padding(padding).drawWithContent {
                                sceneDraws++
                                drawContent()
                            }) { Text("APP SCENE", Modifier.padding(24.dp), color = Color.White) }
                            // Same registration order as the real Scaffold: NavHost first, overlay last.
                            key(routeEpoch.value) {
                                BackHandler { backgroundBacks++ }
                            }
                            key(routeEpoch.value) {
                                if (modal) BackHandler {
                                    if (state.isExpandedOrExpanding) back.handle(state::collapseSoft)
                                }
                            }
                        }
                    }
                    BottomSheet(
                        state = state, backgroundColor = Color(0xFF9B2823), gesturesEnabled = false,
                        backHandlerEnabled = false, collapsedContentHeight = 48.dp,
                        collapsedHorizontalInset = 12.dp, collapsedTopCornerRadius = 14.dp,
                        surfaceAlpha = ::playerHandoffSurfaceAlpha,
                        collapsedContent = {
                            DisposableEffect(Unit) {
                                miniMounts++
                                onDispose { miniDisposals++ }
                            }
                            Box(Modifier.fillMaxSize().padding(horizontal=12.dp)) {
                                Box(Modifier.fillMaxSize()
                                    .drawWithContent { miniDraws++;drawContent() }
                                    .background(Color(0xFF7C3331)).testTag("mini")) {
                                    Image(fixturePainter, contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.align(Alignment.CenterStart).padding(start=10.dp).size(40.dp)
                                            .clip(CircleShape)
                                            .testTag("mini-art"))
                                    Text("PLAYER",Modifier.align(Alignment.CenterStart).padding(start=62.dp)
                                        .testTag("mini-title"),
                                        fontSize=14.sp,color=Color.White)
                                    Box(Modifier.align(Alignment.CenterEnd).size(24.dp)
                                        .clickable{compactClicks++}.testTag("mini-control"))
                                }
                            }
                        },
                    ) {
                        DisposableEffect(Unit) {
                            contentMounts++
                            onDispose { contentDisposals++ }
                        }
                        Box(Modifier.fillMaxSize().testTag("page").onSizeChanged { measuredContent += it }) {
                            Box(Modifier.align(Alignment.TopCenter).padding(top = 56.dp)
                                .size(180.dp,if(portraitPoster)240.dp else 180.dp).testTag("poster")) {
                                if(actualArtworkCard) {
                                    CapsuleVideoArtworkTransition(presentingVideo=false,needsSurface=false,
                                        transitionKey="fixture",artworkCornerRadius=16.dp,
                                        artworkBackground=Color.Magenta,video={}) {
                                        if (sharedDecoded) Image(fixturePainter, contentDescription = null,
                                            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                        else Box(Modifier.fillMaxSize().background(Color.Magenta))
                                    }
                                } else if (sharedDecoded) Image(fixturePainter, contentDescription = null,
                                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                                        .clip(RoundedCornerShape(16.dp)))
                                else Box(Modifier.fillMaxSize().background(Color.Magenta))
                            }
                            Text("PLAYER", Modifier.align(Alignment.Center)
                                .testTag("full-title"),fontSize=23.sp,color=Color.White)
                            Box(Modifier.align(Alignment.CenterEnd).size(48.dp)
                                .clickable { controlClicks++ }.testTag("control"))
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun advance(ms: Long) {
        repeat(((ms + 15) / 16).toInt()) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
    }

    private fun sampleAt(progress: Float, expectedMounts: Int = 1) {
        // Exercise the same mutation/intent owner as a real Mini tap. Raw-delta injection is a
        // gesture escape hatch and does not establish the player's tap-only presentation intent.
        compose.runOnIdle { state.expandSoft() }
        var frames = 0
        while (compose.runOnIdle { state.visualProgress } < progress && frames++ < 100) advance(16)
        compose.runOnIdle {
            assertTrue("opening did not reach sample $progress", state.visualProgress >= progress)
            assertEquals("the native sample must include the actual page tree", expectedMounts, contentMounts)
        }
    }

    private fun pagePoint(x: Float, y: Float): Offset {
        val node = compose.onNodeWithTag("page", useUnmergedTree = true).fetchSemanticsNode()
        return compose.runOnIdle {
            node.layoutInfo.coordinates.localToRoot(Offset(node.layoutInfo.coordinates.size.width * x,
                node.layoutInfo.coordinates.size.height * y))
        }
    }

    private fun rawBounds(tag: String): androidx.compose.ui.geometry.Rect =
        compose.onNodeWithTag(tag,useUnmergedTree=true).fetchSemanticsNode().boundsInRoot

    private fun yellowBounds(bitmap: Bitmap): android.graphics.Rect {
        var left=bitmap.width;var top=bitmap.height;var right=-1;var bottom=-1
        for(y in 0 until bitmap.height) for(x in 0 until bitmap.width) {
            val c=bitmap.getPixel(x,y)
            if(AndroidColor.red(c)>245 && AndroidColor.green(c) in 180..200 && AndroidColor.blue(c) in 65..90) {
                left=minOf(left,x);top=minOf(top,y);right=maxOf(right,x);bottom=maxOf(bottom,y)
            }
        }
        assertTrue("the actual shared artwork must paint",right>=left && bottom>=top)
        return android.graphics.Rect(left,top,right+1,bottom+1)
    }

    @Test fun overlappingOpticalPhasesKeepTheHomeStationary() {
        var previousPage = 0f
        var previousMini = 1f
        var previousNav = 0f
        var previousDim = 0f
        for (i in 0..1000) {
            val p = i / 1000f
            val page = playerPresentationOpacity(p)
            val mini = playerMiniDrawAlpha(p)
            val nav = playerNavigationTuck(p)
            assertTrue(page in previousPage..1f)
            assertTrue(mini in 0f..previousMini)
            assertTrue(nav in previousNav..1f)
            assertTrue("No empty optical handoff", page + mini * (1f - page) >= 0.98f)
            if (page > 0.35f) assertTrue("Navigation already mostly displaced", nav >= 0.89f)
            if (page > 0.5f) assertTrue("Navigation nearly gone at half opacity", nav >= 0.97f)
            assertEquals(1f, playerPresentationScale(p), 0f)
            assertEquals(1f, playerSceneScale(p), 0f)
            val dim = playerSceneDim(p)
            assertTrue(dim in previousDim..0.19f)
            assertTrue(playerLiftShadowAlpha(p) in 0f..0.24f)
            previousDim = dim
            previousPage = page; previousMini = mini; previousNav = nav
        }
        assertEquals(1f, previousPage, 0f)
        assertEquals(0f, previousMini, 0f)
        assertEquals(1f, previousNav, 0f)
        assertEquals(0.19f, previousDim, 0f)
        assertEquals(0f, playerSceneDim(0f), 0f)
        assertEquals(0f, playerLiftShadowAlpha(0f), 0f)
        assertEquals(0f, playerLiftShadowAlpha(1f), 0f)
    }

    @Test fun closingAccentIsSmallVelocityDependentAndReturnsExactlyToDock() {
        for (density in listOf(1f, 2f, 3.5f)) {
            assertEquals(0f, playerMiniTravelPx(0f, 590f * density, density, -1f), 0f)
            assertEquals(0f, playerNavigationTravelPx(0f, 60f * density, density, -1f), 0f)
            assertEquals(1.75f * density, playerMiniTravelPx(0.0262f, 590f * density, density, -0.3f) - playerMiniTravelPx(0.0262f, 590f * density, density, 0f), 0.001f)
            assertEquals(1.25f * density, (playerNavigationStretch(0.0262f, 60f * density, density, -0.3f) - 1f) * 60f * density, 0.001f)
            assertEquals(1f, playerNavigationStretch(0f, 60f * density, density, -1f), 0f)
            assertEquals(0f, playerDockLanding(0.0262f, 0.3f), 0f)
            assertEquals(0f, playerDockLanding(0.0262f, Float.NaN), 0f)
            for (i in 0..1000) {
                val p = i / 1000f
                val landing = playerDockLanding(p, -0.3f)
                assertTrue(landing in 0f..1f)
                if (p >= 0.085f || p <= 0.001f) assertEquals(0f, landing, 0.0001f)
                assertTrue(playerMiniTravelPx(p, 590f * density, density, -0.3f) <= 1.75f * density + 0.001f)
                val height = 60f * density
                val translation = playerNavigationTravelPx(p, height, density, -0.3f)
                val stretch = playerNavigationStretch(p, height, density, -0.3f)
                assertTrue("Bottom edge may never rise above screen", translation in 0f..height)
                assertTrue("Stretch is small", stretch in 1f..1.03501f)
                assertTrue((stretch - 1f) * height <= 1.25f * density + 0.001f)
                // Bottom-pivot transform fixes the bottom for every scale.
                val transformedBottom = height + (height - height) * stretch + translation
                assertTrue(transformedBottom >= height)
            }
        }
    }


    @Test fun classicMiniDoesNotFlyWithExpandedSheetAndContentDoesNotStretch() {
        for (density in listOf(1f, 2f, 3.5f)) {
            for (i in 0..1000) {
                val p = i / 1000f
                val travel = 640f * density * p
                val remaining = 640f * density - travel
                val dockOffset = -travel + playerClassicMiniCounterTravel(travel) +
                    playerClassicMiniDockLift(p, density)
                assertTrue(dockOffset in (-5.001f * density)..0.001f)
                val lead = playerClassicContentLead(p, remaining, density)
                assertTrue(lead <= 0f && -lead <= remaining)
                assertTrue(-lead <= 28.8f * density + 0.001f)
            }
            assertEquals(0f, playerClassicContentLead(1f, 0f, density), 0f)
            assertEquals(0f, playerClassicMiniDockLift(0f, density), 0f)
        }
        assertEquals(0f, playerClassicMiniCounterTravel(-100f), 0f)
        assertEquals(0f, playerClassicMiniCounterTravel(Float.NaN), 0f)
        assertEquals(0f, playerClassicContentLead(0.5f, Float.NaN, 1f), 0f)
    }

    @Test fun physicalSpringRespondsEarlyAndSettlesWithoutRebound() {
        for (spec in listOf(PlayerOpenAnimation, PlayerCloseAnimation)) {
            val animation = TargetBasedAnimation(
                animationSpec = spec, typeConverter = Float.VectorConverter,
                initialValue = 0f, targetValue = 1000f,
            )
            fun at(ms: Long) = animation.getValueFromNanos(ms * 1_000_000L)
            assertTrue("Responsive first two frames without a hard launch", at(33) in 55f..85f)
            assertTrue("Most travel is complete by 200 ms", at(200) > 675f)
            var previous = 0f
            for (ms in 0L..600L) {
                val value = at(ms)
                assertTrue("Rest-to-rest spring cannot bounce", value >= previous - 0.01f)
                assertTrue(value in 0f..1000.01f)
                previous = value
            }
            assertTrue("No persistent animation", animation.durationNanos < 800_000_000L)
        }
        val reversal = TargetBasedAnimation(
            animationSpec = PlayerCloseAnimation, typeConverter = Float.VectorConverter,
            initialValue = 600f, targetValue = 0f,
            initialVelocityVector = AnimationVector1D(1200f),
        )
        assertEquals(600f, reversal.getValueFromNanos(0L), 0.01f)
        assertTrue("An interrupted spring retains the outgoing velocity",
            reversal.getValueFromNanos(1_000_000L) > 600f)
        assertTrue("The latest target wins", reversal.getValueFromNanos(150_000_000L) < 600f)
    }

    @Test fun fullPlayerMotionFinishesWithinShortBoundedTime() {
        mount()
        compose.runOnIdle { state.expandSoft() }
        advance(850)
        compose.runOnIdle { assertTrue(state.isExpanded); assertFalse(state.isAnimationRunning) }
        compose.runOnIdle { state.collapseSoft() }
        advance(850)
        compose.runOnIdle { assertTrue(state.isCollapsed); assertFalse(state.isAnimationRunning) }
    }

    @Test fun contourStartsAtRealMiniRadiusAndStaysRoundUntilFullscreen() {
        assertEquals(14f, playerPageContour(0f, 14f, 1f).radius, 0f)
        assertEquals(0f, playerPageContour(0f, 14f, 1f).bleed, 0f)
        assertTrue(playerPageContour(0.85f, 14f, 1f).bleed > 0f)
        assertTrue(playerPageContour(0.85f, 14f, 1f).radius in 7f..10f)
        assertTrue(playerPageContour(1f, 14f, 1f).bleed > 0f)
        for (i in 1..99) {
            val p = i / 100f
            assertTrue("No blank handoff between Mini and destination",
                playerMiniDrawAlpha(p) > 0f || playerPresentationOpacity(p) >= 0.99f)
        }
    }

    @Test fun closingTailDoesNotDrawOrOwnInput() {
        for (i in 0..25) {
            val p = i / 1000f
            assertEquals(0f, playerPresentationOpacity(p), 0f)
            assertFalse(playerPageVisible(p))
            assertFalse(playerSceneShouldInterceptTouch(p, expanding = false, dismissed = false))
        }
        assertTrue(playerSceneShouldInterceptTouch(0.026f, expanding = false, dismissed = false))
        assertTrue(playerSceneShouldInterceptTouch(0f, expanding = true, dismissed = false))
    }


    @Test fun embeddedLyricsPaletteIsReadableEvenForWhiteOrEmptyCovers() {
        val empty = capsuleInlineLyricsStops(emptyList())
        val bright = capsuleInlineLyricsStops(listOf(Color.White, Color.Yellow))
        assertEquals(3, empty.size)
        assertEquals(3, bright.size)
        assertTrue("the lyric floor is now cover-derived, not a fixed black stop",
            empty.last() != bright.last())
        assertTrue("The bright cover remains legible without darkening at the bottom",
            bright.last().luminance() >= bright.first().luminance() * 0.65f)
        for (stop in bright) {
            assertTrue("the lyrics card must never flash a white background", stop.red < 0.65f)
            assertTrue("the lyrics card must never flash a white background", stop.green < 0.65f)
            assertTrue("the lyrics card must never flash a white background", stop.blue < 0.65f)
        }
        assertTrue("cover crossfade must be finite, not a perpetual animated layer",
            CAPSULE_COVER_HANDOFF_MS in 160..260)
    }

    @Test fun dockApproachNeverAddsASecondSpatialAccelerationSpike() {
        var previous = 0f
        for (i in 1..10000) {
            val p = i / 10000f
            val geometry = playerFrameGeometryProgress(p)
            val slope = (geometry - previous) * 10000f
            assertTrue("Monotonic physical position", slope >= -0.001f)
            assertTrue("No amplified late acceleration", slope <= 1.061f)
            previous = geometry
        }
        assertEquals(1f, previous, 0.00001f)
    }

    @Test fun navigationPressureAndLandingDoNotAddFastImpulses() {
        var previousNav = 0f
        var previousAccent = 0f
        for (ms in 0..650) {
            val t = ms / 1000.0
            val openRate = kotlin.math.sqrt(PLAYER_OPEN_STIFFNESS.toDouble())
            val closeRate = kotlin.math.sqrt(PLAYER_CLOSE_STIFFNESS.toDouble())
            val open = (1.0 - (1.0 + openRate * t) * kotlin.math.exp(-openRate * t)).toFloat()
            val close = ((1.0 + closeRate * t) * kotlin.math.exp(-closeRate * t)).toFloat()
            val velocity = (-closeRate * closeRate * t * kotlin.math.exp(-closeRate * t)).toFloat()
            val nav = playerNavigationTuck(open)
            val accent = 1.75f * playerDockLanding(close, velocity)
            assertTrue("Avoid a fast navigation shove", nav - previousNav < 0.025f)
            assertTrue("Elastic accent builds and releases gently", kotlin.math.abs(accent - previousAccent) < 0.045f)
            previousNav = nav
            previousAccent = accent
        }
    }

    @Test fun growingLowerEdgePushesNavigationWithoutOverlapOrGapAfterContact() {
        for (height in listOf(360f, 700f, 1440f, 2560f)) {
            for (navHeight in listOf(48f, 64f, 96f, 128f)) {
                for (gap in listOf(0f, 4f, 8f, 12f)) {
                    val miniHeight = 64f
                    val top = height - navHeight - gap - miniHeight
                    val initialNavTop = height - navHeight
                    var previousBottom = top + miniHeight
                    var previousNav = 0f
                    for (i in 0..1000) {
                        val p = i / 1000f
                        val frame = playerPresentationBounds(p, 360f, height, top,
                            miniHeight, 12f, navigationHeight = navHeight)
                        val navTravel = playerNavigationTravelPx(p, navHeight, 1f, 0f)
                        val actualNavTop = initialNavTop + navTravel
                        assertTrue(frame.bottom >= previousBottom - 0.001f)
                        assertTrue(navTravel >= previousNav - 0.001f)
                        assertTrue(frame.bottom <= actualNavTop + 0.001f)
                        if (p >= PLAYER_NAV_CONTACT) {
                            assertEquals("Player edge physically displaces the navigation",
                                actualNavTop, frame.bottom, 0.001f)
                        } else {
                            assertEquals(0f, navTravel, 0f)
                        }
                        previousBottom = frame.bottom
                        previousNav = navTravel
                    }
                    assertEquals(height, previousBottom, 0.001f)
                    assertEquals(navHeight, previousNav, 0.001f)
                }
            }
        }
        // Rail layout or a route with no app navigation must not acquire a fictitious contact.
        assertEquals(80f * playerFrameGeometryProgress(0.2f),
            playerLowerEdgeTravelPx(0.2f, 80f, 0f), 0f)
        assertEquals(0f, playerLowerEdgeTravelPx(0.5f, Float.NaN, 64f), 0f)
    }

    @Test fun fullWidthContourGrowsVerticallyFromTheMiniOnDifferentViewports() {
        for (width in listOf(240f, 360f, 700f, 1440f)) for (height in listOf(360f, 700f, 1440f, 2560f)) {
            val top = height - 110f
            val compact = playerPresentationBounds(0f, width, height, top, 48f, 12f, 37f)
            assertEquals(0f, compact.left, 0f)
            assertEquals(top, compact.top, 0f)
            assertEquals(width, compact.right, 0f)
            assertEquals(top + 48f, compact.bottom, 0f)
            var previous = compact
            for (i in 0..1000) {
                val p = i / 1000f
                val frame = playerPresentationBounds(p, width, height, top, 48f, 12f, 37f)
                assertTrue(frame.top <= previous.top + 0.001f)
                assertEquals("full width from the first frame", 0f, frame.left, 0f)
                assertEquals(width, frame.right, 0f)
                assertTrue(frame.bottom >= previous.bottom - 0.001f)
                val miniLead = (frame.top - top) - playerMiniTravelPx(p, top, 1f, 0f)
                assertTrue(miniLead in -0.001f..5.001f)
                if (p <= 0.025f || p >= PLAYER_MINI_FADE_END) assertEquals(0f, miniLead, 0.001f)
                previous = frame
            }
            assertEquals(androidx.compose.ui.geometry.Rect(0f, 0f, width, height), previous)
        }
    }


    @Test fun realPageContentIsUniformAndFollowsOneSceneTransform() {
        mount()
        for (fraction in listOf(0.40f, 0.55f, 0.75f, 0.95f)) {
            sampleAt(fraction)
            val p = compose.runOnIdle { state.visualProgress }
            val a = pagePoint(0f, 0f); val b = pagePoint(1f, 1f)
            val page = compose.onNodeWithTag("page", useUnmergedTree = true).fetchSemanticsNode()
            val actualScale = (b.x - a.x) / page.layoutInfo.coordinates.size.width
            val heightScale = (b.y - a.y) / page.layoutInfo.coordinates.size.height
            assertEquals("photographs cannot be stretched to fill the growing frame", actualScale, heightScale, 0.001f)
            assertEquals(playerPresentationScale(p), actualScale, 0.002f)
            val expectedY = with(compose.density) {
                playerSceneContentTravelY(590.dp.toPx() * (1f - playerFrameGeometryProgress(p)), density)
            }
            assertEquals("all content follows the same vertical position", expectedY, a.y, 2f)
            // The moving shell deliberately occludes the upper part of the
            // prepared page. Inspect the actual native coordinates, not the
            // clipped accessibility rectangle.
            val poster = compose.onNodeWithTag("poster", useUnmergedTree = true)
                .fetchSemanticsNode().layoutInfo.coordinates
            val posterTop = compose.runOnIdle { poster.localToRoot(Offset.Zero) }
            assertEquals(with(compose.density) { 180.dp.toPx() } * actualScale,
                poster.size.width * actualScale, 2f)
            assertEquals("cover stays attached to its moving content",
                a.y + with(compose.density) { 56.dp.toPx() } * actualScale, posterTop.y, 2f)
            capture("morph-open-${(fraction * 100).roundToInt()}").recycle()
        }
        assertEquals("do not remeasure the full player on every frame", 1, measuredContent.distinct().size)
    }

    @Test fun thePageDoesNotCollapseIntoASideStripAtAnyPointInTheMorph() {
        mount()
        for (fraction in listOf(0.10f, 0.25f, 0.45f, 0.65f, 0.85f)) {
            sampleAt(fraction)
            val a = pagePoint(0f, 0f)
            val b = pagePoint(1f, 1f)
            val p = compose.runOnIdle { state.visualProgress }
            val screenCenter = with(compose.density) { 180.dp.toPx() }
            assertEquals("content stays horizontally centered, even during close", screenCenter,
                (a.x + b.x) / 2f, 2f)
            assertEquals("content is never crushed below 95% width",
                with(compose.density) { 360.dp.toPx() } * playerPresentationScale(p),
                b.x - a.x, 2f)
            assertEquals("the content scale never stretches a portrait",
                b.x - a.x, (b.y - a.y) / 700f * 360f, 2f)
        }
    }

    @Test fun nativePhotoCircleStaysRoundThroughPortraitPagePresentation() {
        mount(portraitPoster = true)
        // The new foreground envelope intentionally keeps early frames dim.
        // Check the rendered circle once cyan is optically distinguishable.
        for (fraction in listOf(0.88f, 0.92f, 0.95f)) {
            sampleAt(fraction)
            val bitmap = capture("surface-portrait-${(fraction * 100).roundToInt()}")
            var left = bitmap.width; var top = bitmap.height; var right = -1; var bottom = -1
            for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
                val c = bitmap.getPixel(x, y)
                if (AndroidColor.red(c) < 80 && AndroidColor.green(c) > 140 && AndroidColor.blue(c) > 140) {
                    left = minOf(left, x); top = minOf(top, y); right = maxOf(right, x); bottom = maxOf(bottom, y)
                }
            }
            assertTrue("native photograph must paint", right > left && bottom > top)
            assertEquals("no stretching during either page axis", (right - left).toFloat(), (bottom - top).toFloat(), 3f)
            bitmap.recycle()
        }
    }

    @Test fun actualArtworkAndTitlePaintTogetherDuringSceneReveal() {
        mount(actualArtworkCard = true)
        sampleAt(0.94f)
        val bitmap = capture("surface-complete-content")
        val poster = rawBounds("poster")
        val center = bitmap.getPixel(poster.center.x.roundToInt(), poster.center.y.roundToInt())
        assertTrue("actual artwork must paint in its own slot", AndroidColor.green(center) > 130 && AndroidColor.blue(center) > 125)
        val title = rawBounds("full-title")
        var titlePixels = 0
        for (y in title.top.toInt() until title.bottom.toInt()) for (x in title.left.toInt() until title.right.toInt()) {
            val c = bitmap.getPixel(x, y)
            // The entire page is translucent here. Detect its light glyphs after compositing
            // over the actual green app, rather than expecting already-opaque white pixels.
            if (AndroidColor.red(c) > 140 && AndroidColor.green(c) > 130 && AndroidColor.blue(c) > 130) titlePixels++
        }
        assertTrue("title must arrive with the photograph", titlePixels > 30)
        bitmap.recycle()
    }

    @Test fun realMiniRisesWithDestinationAndReturnsToItsDock() {
        mount()
        val source = rawBounds("mini-art")
        sampleAt(0.27f)
        val raised = rawBounds("mini-art")
        assertTrue(raised.top < source.top)
        assertEquals(source.width, raised.width, 2f)
        advance(850)
        compose.runOnIdle { state.collapseSoft() }
        advance(850)
        assertEquals(source, rawBounds("mini-art"))
    }


    @Test fun lateArtworkChangesDoNotRestartTheWindowOrReplaceItsPage() {
        mount(actualArtworkCard = true, decodedArtwork = false)
        sampleAt(0.90f)
        val before = compose.runOnIdle { state.visualProgress }
        capture("surface-artwork-loading").recycle()
        compose.runOnIdle { sharedDecoded = true }; advance(16)
        compose.runOnIdle {
            assertTrue(state.visualProgress >= before)
            assertEquals(1, contentMounts); assertEquals(0, contentDisposals)
        }
        advance(850)
        val bitmap = capture("surface-artwork-ready")
        val poster = rawBounds("poster")
        assertEquals(AndroidColor.rgb(255, 191, 76), bitmap.getPixel(
            (poster.left + poster.width * 0.2f).roundToInt(),
            (poster.top + poster.height * 0.2f).roundToInt()))
        bitmap.recycle()
    }

    @Test fun idleCompactButtonsKeepTheirActualTouchTargetsAndDoNotOpenThePlayer() {
        mount()
        compose.onNodeWithTag("mini-control", useUnmergedTree = true).performTouchInput { click(center) }
        advance(32)
        compose.runOnIdle { assertEquals(1, compactClicks); assertTrue(state.isCollapsed) }
        compose.onNodeWithTag("navigation").performTouchInput { click(center) }
        compose.runOnIdle { assertEquals(1, navigationClicks); assertTrue(state.isCollapsed) }
    }

    @Test fun closingRetreatsAsOnePageAndLeavesNoArtworkOrInputLayerBelowMini() {
        mount(); val source = rawBounds("mini-art")
        compose.runOnIdle { state.expandSoft() }; advance(850)
        compose.runOnIdle { state.collapseSoft() }
        var sampled = false
        repeat(45) {
            advance(16)
            val p = compose.runOnIdle { state.visualProgress }
            if (!sampled && p in 0.15f..0.5f) {
                val a = pagePoint(0f, 0f)
                val expectedY = with(compose.density) {
                    playerSceneContentTravelY(590.dp.toPx() * (1f - playerFrameGeometryProgress(p)), density)
                }
                assertEquals(expectedY, a.y, 2f)
                capture("surface-closing").recycle(); sampled = true
            }
        }
        assertTrue(sampled)
        val bitmap = capture("closed-no-ghost")
        val ink = yellowBounds(bitmap)
        assertEquals(source.left, ink.left.toFloat(), 3f)
        assertEquals(source.width, ink.width().toFloat(), 4f)
        val navY = with(compose.density) { 670.dp.toPx() }.roundToInt()
        assertEquals(AndroidColor.BLUE, bitmap.getPixel(bitmap.width / 2, navY))
        bitmap.recycle()
        compose.onNodeWithTag("navigation").performTouchInput { click(center) }
        compose.runOnIdle { assertEquals(1, navigationClicks) }
    }

    @Test fun settledPlayerIsExactlyIdentityAndAcceptsItsNativeControls() {
        mount(); compose.runOnIdle { state.expandSoft() }; advance(850)
        val a = pagePoint(0f, 0f); val b = pagePoint(1f, 1f)
        assertEquals(0f, a.x, 1f); assertEquals(0f, a.y, 1f)
        assertEquals(with(compose.density) { 360.dp.toPx() }, b.x, 1f)
        assertEquals(with(compose.density) { 700.dp.toPx() }, b.y, 1f)
        compose.onNodeWithTag("control").performTouchInput { click(center) }
        compose.runOnIdle { assertEquals(1, controlClicks) }
    }

    @Test fun emergingPageControlsCannotReceiveAnEarlyTap() {
        mount(); sampleAt(0.35f)
        compose.onNodeWithTag("scene").performTouchInput { click(Offset(center.x, height - 24f)) }
        compose.runOnIdle { assertEquals(0, controlClicks) }
        advance(850)
        compose.onNodeWithTag("control").performTouchInput { click(center) }
        compose.runOnIdle { assertEquals(1, controlClicks) }
    }

    @Test fun compactSwipeDismissStillMovesMiniDownIndependently() {
        mount()
        fun top()=compose.onNodeWithTag("mini",useUnmergedTree=true).fetchSemanticsNode().boundsInRoot.top
        val dock=top()
        compose.runOnIdle {state.dispatchRawUserDelta(with(compose.density){(-20).dp.toPx()},true,true)}
        assertEquals(with(compose.density){20.dp.toPx()},top()-dock,1f)
        compose.runOnIdle {state.snapTo(state.collapsedBound)}
        assertEquals(dock,top(),1f)
    }

    @Test fun firstTapPreparesThePlayerThenMovesWithinThreeDisplayFrames() {
        mount()
        compose.onNodeWithTag("mini",useUnmergedTree=true).performTouchInput {click(center)}
        // Press preparation mounts the destination without a forced frame delay.
        advance(64)
        compose.runOnIdle {
            assertTrue(state.isExpandedOrExpanding)
            assertEquals(1, contentMounts)
            assertTrue(state.visualProgress > 0.005f)
        }
    }

    @Test fun repeatedRequestsDoNotRestartTheSpringAndItSettlesWithoutALongTail() {
        mount(); compose.runOnIdle {state.expandSoft()}
        advance(80);compose.runOnIdle {state.expandSoft()}
        advance(80);compose.runOnIdle {state.expandSoft()}
        advance(550)
        compose.runOnIdle {assertTrue(state.isExpanded);assertFalse(state.isAnimationRunning)}
        compose.runOnIdle {state.collapseSoft()};advance(850)
        compose.runOnIdle {assertTrue(state.isCollapsed);assertFalse(state.isAnimationRunning)}
    }

    @Test fun softerOpeningRetainsExactlyTheClosingEnvelopeAndEndpoints() {
        for (step in 0..100) {
            val p = step / 100f
            assertEquals(playerPresentationOpacity(p), playerTravelPresentationOpacity(p, -4f), 0f)
            assertEquals(playerPresentationOpacity(p), playerTravelPresentationOpacity(p, 0f), 0f)
            assertTrue(playerTravelPresentationOpacity(p, 4f) in 0f..playerPresentationOpacity(p))
        }
        assertTrue(playerTravelPresentationOpacity(0.35f, 4f) < playerPresentationOpacity(0.35f))
        assertEquals(1f, playerTravelPresentationOpacity(0.74f, 4f), 0f)
    }

    @Test fun openingAndClosingUseTheSameMovingFrameWithoutAVisualTeleport() {
        mount()
        compose.runOnIdle { state.expandSoft() }
        advance(64)
        compose.runOnIdle {
            assertTrue("prepare the first frame before the motion starts", state.visualProgress > 0.005f)
            assertTrue("the moving container is already visible", playerPresentationOpacity(state.visualProgress) > 0f)
        }
        advance(96)
        compose.runOnIdle {
            val p = state.visualProgress
            assertTrue("page follows one bounded vertical trajectory", playerFrameGeometryProgress(p) in 0f..1f)
            assertTrue("real artwork must not collapse into a narrow offset strip",
                playerPresentationScale(p) >= 0.95f)
        }
        advance(600)
        compose.runOnIdle { assertTrue(state.isExpanded); state.collapseSoft() }
        advance(32)
        compose.runOnIdle {
            assertTrue("closing begins from the existing page rather than fading it out",
                playerPresentationOpacity(state.visualProgress) > 0.75f)
        }
        advance(144)
        compose.runOnIdle {
            val p = state.visualProgress
            assertTrue("whole page retires without shrinking into a colored plate", playerFrameGeometryProgress(p) in 0f..1f)
            assertTrue("real Mini remains beneath the page", playerMiniDrawAlpha(p) > 0f)
        }
        advance(600)
        compose.runOnIdle { assertTrue(state.isCollapsed); assertFalse(state.isAnimationRunning) }
    }

    @Test fun reversalContinuesFromTheSamePositionAndLatestIntentWins() {
        mount();compose.runOnIdle {state.expandSoft()};advance(96)
        val before=compose.runOnIdle {state.value.value}
        compose.runOnIdle {state.collapseSoft();assertEquals(before,state.value.value,0.01f)}
        // A spring brakes the inherited velocity, then turns toward the newest target.
        advance(64)
        val turning=compose.runOnIdle {state.value.value}
        assertTrue("reversal brakes toward the latest anchor: $before -> $turning", turning <= before + 0.01f)
        advance(160)
        val closing=compose.runOnIdle {state.value.value}
        assertTrue("the latest closing intent must turn the same page: $before -> $closing",closing<before)
        compose.runOnIdle {state.expandSoft();assertEquals(closing,state.value.value,0.01f)}
        advance(850)
        compose.runOnIdle {assertTrue(state.isExpanded);assertEquals(1,contentMounts)}
    }

    @Test fun reopeningAtTheSourceDoesNotRebuildTheVisiblePageOrClickTheApp() {
        mount();compose.runOnIdle {state.expandSoft()};advance(850)
        compose.runOnIdle {state.collapseSoft()}
        var frames=0
        while(compose.runOnIdle {state.visualProgress}>PlayerSceneTouchThreshold && frames++<60) advance(16)
        compose.runOnIdle {assertTrue(state.compactForegroundAcceptsInput);assertEquals(0,contentDisposals)}
        capture("source-handoff").recycle()
        compose.onNodeWithTag("mini",useUnmergedTree=true).performTouchInput {click(center)}
        advance(850)
        compose.runOnIdle {assertTrue(state.isExpanded);assertEquals(1,contentMounts);assertEquals(0,navigationClicks)}
    }

    @Test fun theStationaryAppAndNavigationNeverReceiveTransitionTaps() {
        mount();capture("collapsed").recycle()
        compose.runOnIdle {state.expandSoft()};advance(32)
        compose.onNodeWithTag("scene").performTouchInput {click(Offset(center.x,height-20f))}
        compose.runOnIdle {assertEquals(0,navigationClicks)}
        advance(850);capture("expanded").recycle()
        compose.onNodeWithTag("control").performTouchInput{click(center)}
        compose.runOnIdle {assertEquals(1,controlClicks)}
    }

    @Test fun coveredMiniAndAppDrawingStopAfterTheWindowBecomesOpaque() {
        mount();compose.runOnIdle {state.expandSoft()};advance(32)
        capture("mini-active").recycle();advance(850)
        val source=miniDraws;val app=sceneDraws;val compositions=sceneCompositions
        assertTrue(source>0)
        advance(1500)
        compose.runOnIdle {assertEquals(source,miniDraws);assertEquals(app,sceneDraws);assertEquals(compositions,sceneCompositions)}
    }

    @Test fun miniAndDestinationRemainAttachedThroughMotionAndRetireOnlyAtRest() {
        mount();sampleAt(0.80f)
        compose.runOnIdle {
            assertTrue(state.isAnimationRunning)
            assertEquals(1,miniMounts);assertEquals(0,miniDisposals)
            assertEquals(1,contentMounts);assertEquals(0,contentDisposals)
            assertTrue(state.compactSurfaceVisible)
        }
        advance(850)
        compose.runOnIdle {assertEquals(0,contentDisposals);assertFalse(state.compactSurfaceVisible)}
        compose.runOnIdle {state.collapseSoft()};advance(64)
        compose.runOnIdle {
            assertEquals(1,miniMounts);assertEquals(0,miniDisposals)
            assertEquals(1,contentMounts);assertEquals(0,contentDisposals)
            assertTrue(state.compactSurfaceVisible)
        }
        advance(850)
        compose.runOnIdle {
            assertEquals(0,miniDisposals);assertEquals(1,contentDisposals)
            assertTrue(state.isCollapsed)
        }
    }

    @Test fun stoppingTheActivityCompletesTheCurrentTargetWithoutHiddenAnimationFrames() {
        mount();compose.runOnIdle {state.expandSoft()};advance(80)
        compose.runOnIdle {foreground.value=false};advance(32)
        compose.runOnIdle {assertTrue(state.isExpanded);assertFalse(state.isAnimationRunning)}
        val draws=sceneDraws;advance(1000)
        compose.runOnIdle {assertEquals(draws,sceneDraws)}
    }

    @Test fun backClosesNestedSurfaceThenPlayerAndConsumesRepeatsDuringClosing() {
        mount();compose.runOnIdle {state.expandSoft()};advance(850)
        compose.runOnIdle {nestedSurface=true;compose.activity.onBackPressedDispatcher.onBackPressed()}
        compose.runOnIdle {assertFalse(nestedSurface);assertTrue(state.isExpanded)}
        compose.runOnIdle {compose.activity.onBackPressedDispatcher.onBackPressed()};advance(64)
        compose.runOnIdle {compose.activity.onBackPressedDispatcher.onBackPressed();assertEquals(0,backgroundBacks)}
        advance(850)
        compose.runOnIdle {assertTrue(state.isCollapsed);compose.activity.onBackPressedDispatcher.onBackPressed();assertEquals(1,backgroundBacks)}
    }

    @Test fun routeRecompositionDoesNotStealPlayerBackOwnership() {
        mount();compose.runOnIdle {routeEpoch.value++};advance(32)
        compose.runOnIdle {state.expandSoft()};advance(850)
        compose.runOnIdle {compose.activity.onBackPressedDispatcher.onBackPressed()};advance(850)
        compose.runOnIdle {assertTrue(state.isCollapsed);assertEquals(0,backgroundBacks)}
    }

    @Test fun cornersFinishOutsideTheSquareViewportInsteadOfLosingTheirRadius() {
        val p=mutableStateOf(0.40f)
        compose.setContent {
            Box(Modifier.size(260.dp,240.dp).background(Color.Green).testTag("scene")) {
                Box(Modifier.fillMaxSize().graphicsLayer {
                    val contour=playerPageContour(p.value,14.dp.toPx(),density)
                    shape=PlayerWindowShape(androidx.compose.ui.geometry.Rect(0f,0f,size.width,size.height),contour.radius,contour.bleed)
                    clip=true
                }.background(Color.Red))
            }
        }
        fun ink(name:String):Int {
            val bitmap=capture(name);val edge=with(compose.density){26.dp.toPx()}.roundToInt()
            val count=(0 until edge).sumOf{y->(0 until edge).count{x->AndroidColor.red(bitmap.getPixel(x,y))>200}}
            bitmap.recycle();return count
        }
        val start=ink("rounded-attached");compose.runOnIdle{p.value=0.88f};val leaving=ink("rounded-leaving")
        compose.runOnIdle{p.value=1f};val end=ink("rounded-outside")
        assertTrue(leaving>start);assertTrue(end>leaving)
    }

    private fun capture(name: String): Bitmap {
        compose.waitForIdle()
        val bounds = compose.onNodeWithTag("scene").fetchSemanticsNode().boundsInRoot
        lateinit var bitmap: Bitmap
        compose.runOnIdle {
            bitmap = Bitmap.createBitmap(bounds.width.roundToInt(), bounds.height.roundToInt(), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.translate(-bounds.left, -bounds.top)
            compose.activity.findViewById<View>(android.R.id.content).draw(canvas)
        }
        val dir = File("build/player-opening-preview").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bitmap
    }
}
