package com.nikhil.yt.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Structural safeguards for subtle regressions Robolectric cannot simulate:
 * Material3 OS predictive Back is NOT the same thing as holding an action tile,
 * and two independent full-screen masks must not be reintroduced for Lyrics.
 */
class PlayerTransitionArchitectureTest {
    private fun source(path: String): String =
        listOf(File("src/main/kotlin/$path"), File("app/src/main/kotlin/$path"))
            .firstOrNull(File::isFile)?.readText() ?: error("Missing $path")

    @Test fun allMenusKeepNativeSwipesButAvoidPlatformPredictiveBackScaling() {
        val menu = source("com/nikhil/yt/ui/component/BottomSheetMenu.kt")
        assertTrue(menu.contains("ModalBottomSheet("))
        assertTrue(menu.contains("skipPartiallyExpanded = false"))
        assertTrue(menu.contains("PredictiveBackHandler("))
        assertTrue(menu.contains("shouldDismissOnBackPress = false"))
        assertTrue(menu.contains("PredictiveBackHandler(enabled = !state.dismissRequested)"))
        assertTrue(menu.contains("LocalCapsuleMenuPressGuard provides true,"))
        assertTrue(menu.contains("LocalOverscrollFactory provides null,"))
        assertTrue(menu.contains("state.completeAnimatedDismiss(generation)"))
        assertTrue(menu.contains("observedGeneration != generation"))
        assertTrue(menu.contains("progress.collect { }"))
        // The normal More variants must stay native sheets. Fullscreen
        // Lyrics gets one bounded Dialog because its former compact sheet
        // displayed only the scrim on some OEM builds.
        val nativeMenu = menu.substringBefore("private fun CompactLyricsMoreDialog(")
        val lyricsDialog = menu.substringAfter("private fun CompactLyricsMoreDialog(")
        assertFalse(nativeMenu.contains("\n    Dialog("))
        assertTrue(lyricsDialog.contains("\n    Dialog("))
        assertTrue(lyricsDialog.contains("state.content(this@Column)"))
        assertTrue(lyricsDialog.contains(".navigationBarsPadding()"))
        assertTrue(lyricsDialog.contains("if (measuredHeightPx > 0)"))
        assertFalse(menu.contains("rememberDraggableState"))
    }

    @Test fun immersiveArtworkUsesOnePhotographicBackgroundAndNoPressedWhiteOverlay() {
        val immersive = source("com/nikhil/yt/ui/player/CapsuleImmersiveContent.kt")
        // The old two-coroutine readiness gate, tall ray projection and
        // independent audio fade must never return.
        assertTrue(immersive.contains("matchedPaint = immersivePaintCache[paintKey]"))
        assertTrue(immersive.contains("entryScene?.takeIf { it.paintKey == paintKey }?.bitmap"))
        assertTrue(immersive.contains("?: withContext(Dispatchers.Default)"))
        assertTrue(immersive.contains("val currentSceneReady = frame?.key == visualKey && matchedPaint != null"))
        assertTrue(immersive.contains("ImmersiveAudioScene("))
        assertTrue("An exact matched bitmap is displayed opaquely, not as a flashing scrim",
            immersive.contains("sceneAlpha = { sceneRevealAlpha.value }"))
        assertFalse("No second tinted photo overlay", immersive.contains("matchedPaint?.second?.let"))
        assertFalse("A raw thumbnail cannot flash during foreground restoration",
            immersive.contains("model = mediaMetadata.thumbnailUrl"))
        assertFalse("The photo must not be faded separately from its track scene",
            immersive.contains("alpha = capsuleImmersiveArtworkOpacity("))
        assertFalse("The palette miniature is not an outgoing fullscreen photo",
            immersive.contains("painter = frame.preview") || immersive.contains("bitmap = frame.preview"))
        assertTrue(immersive.contains("painter = preparedFrame.painter"))
        assertFalse("A previous song must never be drawn below the current cover",
            immersive.contains("painter = leaving.painter") || immersive.contains("val outgoingFrame"))
        assertTrue(immersive.contains("sharedProgress = sharedVideoProgress"))
        assertTrue(immersive.contains("capsuleImmersiveVideoBackplateAlpha(sharedVideoProgress.value)"))
        assertFalse(immersive.contains("pageTextureReadyFor"))
        assertFalse(immersive.contains("preparedPhotoOverlay"))
        assertFalse(immersive.contains("alpha = if (frame == null || pairReady) 1f else 0f"))
        val player = source("com/nikhil/yt/ui/player/Player.kt")
        assertTrue(player.contains("val warmedImmersiveTone ="))
        assertTrue(player.contains("enabled = onScreen && !enrichedMetadata?.thumbnailUrl.isNullOrBlank()"))
        assertTrue(player.contains("warmedImmersiveTone = warmedImmersiveTone"))
        val backdrop = source("com/nikhil/yt/ui/player/CapsuleVideoAmbientBackdrop.kt")
        assertTrue(backdrop.contains("onFirstTextureReady"))
        assertTrue(backdrop.contains("blend.animateTo("))
        assertTrue(backdrop.contains("capsuleVideoSpatialBitmap("))

        val floor = source("com/nikhil/yt/ui/player/CapsuleImmersiveFloor.kt")
        assertTrue(floor.contains("val visibleField = image.capsuleImmersiveVisibleField(artworkAspect, landscape)"))
        assertFalse(floor.contains("val rawEdge = capsuleDominantEdgeColor(visibleTail)"))
        assertFalse(immersive.contains("immersiveSpatialFieldBitmap("))
        assertFalse(immersive.contains("ImmersiveSoftArtwork("))
        assertFalse(floor.contains("val edgeBands = image.immersiveBottomEdgeBands("))
        assertTrue(floor.contains("val edgeBands: List<Color> = emptyList()"))
        assertTrue(floor.contains("val preview: ImageBitmap? = null"))
        assertTrue("Only the full-size source may be shown; never allocate a second preview bitmap",
            floor.contains("preview = null"))
        assertTrue("Shared immersive sample is high quality",
            floor.contains("ARTWORK_SAMPLE_SIZE = 960"))
        assertFalse("No separate low-res frame must be rendered during scene preparation",
            immersive.contains("CapsuleImmersiveCurrentTrackPreview("))
        assertTrue(floor.contains("fun Bitmap.immersiveBottomBackground(artworkAspect: Float)"))
        assertFalse(floor.contains("immersiveArtworkBackground("))
        assertTrue(floor.contains("nearWhiteBackground = nearWhite"))
        // Palette and crop behaviour are covered with native bitmap inputs in
        // CapsuleImmersiveImageBackdropTest, not obsolete extraction strings.

        val videoArtwork = source("com/nikhil/yt/ui/player/CapsuleVideoArtworkTransition.kt")
        assertTrue(videoArtwork.contains("interactionSource = artworkTapInteraction"))
        assertTrue(videoArtwork.contains("indication = null"))
        assertTrue(videoArtwork.contains("onClick = onArtworkClick"))
    }

    @Test fun playerUsesOneRoundedDestinationAndTheRealMovingMini() {
        val main = source("com/nikhil/yt/MainActivity.kt")
        val sheet = source("com/nikhil/yt/ui/component/BottomSheet.kt")
        val window = source("com/nikhil/yt/ui/component/PlayerWindow.kt")
        val mini = source("com/nikhil/yt/ui/player/CapsuleMiniPlayer.kt")
        val player = source("com/nikhil/yt/ui/player/Player.kt")
        assertTrue(main.contains("classicPlayerPresentation = false"))
        assertTrue(sheet.contains("if (state.playerMotion) {"))
        assertTrue(window.contains("playerPresentationBounds(p, size.width, size.height,"))
        assertTrue(window.contains("playerMiniTravelPx(p, dockTop, density, state.frameVelocityFraction)"))
        assertTrue(window.contains("alpha = playerMiniDrawAlpha(p)"))
        assertTrue(window.contains("translationY = frame.top"))
        assertTrue(window.contains("translationY = size.height"))
        assertTrue(window.contains("shape = RectangleShape"))
        assertTrue(window.contains("if (alpha <= 0f) state.collapsedBound.toPx() + miniHeight.toPx()"))
        assertTrue(player.contains("keepWarm = onScreen && state.playerMotion && !state.isDismissed"))
        assertTrue(window.contains("Box(Modifier.fillMaxSize(), content = backgroundContent)"))
        assertFalse(window.contains("alpha = playerSceneForegroundLayerAlpha("))
        assertTrue(window.contains("Modifier.zIndex(2f)"))
        assertTrue(window.contains("Modifier.fillMaxSize().zIndex(3f)"))
        assertTrue(window.contains("val miniInterfaceAlpha = remember { { 1f } }"))
        assertFalse(window.contains("playerSceneContentTravelY("))
        assertFalse(window.contains("LocalPlayerContentAperture"))
        val canvas = source("com/nikhil/yt/ui/player/CapsuleLightCanvasV2.kt")
        assertFalse(canvas.contains("LocalPlayerContentAperture"))
        assertTrue(window.contains("LocalPlayerMiniInterfaceAlpha provides miniInterfaceAlpha"))
        assertTrue(mini.contains("miniInterfaceAlpha?.invoke() ?: 1f"))
        assertTrue(window.contains("Box(Modifier.fillMaxSize(), content = content)"))
        assertTrue(window.contains("Box(Modifier.fillMaxSize().graphicsLayer().background(backgroundColor))"))
        assertTrue(window.contains("alpha = playerLiftShadowAlpha(p)"))
        assertFalse(window.contains("alpha = playerPresentationOpacity"))
        assertFalse(window.contains("scaleX ="))
        assertFalse(window.contains("scaleY ="))
        assertTrue(window.contains("PlayerWindowShape(Rect(frame.left, 0f, frame.right, frame.height), radius, 0f)"))
        assertFalse(window.contains("PlayerArtworkMotion("))
        assertFalse(window.contains("Brush.horizontalGradient"))
        assertFalse(mini.contains(".playerArtworkEndpoint("))
        assertTrue(player.contains("foregroundAlpha = { 1f }"))
        assertTrue(main.contains("playerNavigationTravelPx(p, distance, this.density,"))
        assertTrue(main.contains("transformOrigin = TransformOrigin(0.5f, 1f)"))
        assertTrue(main.contains("playerNavigationStretch(p, distance, this.density,"))
        assertTrue(main.contains(".drawWithContent { if (navDraws) drawContent() }"))
        assertTrue(main.contains("interactionEnabled = shouldShowNavigationBar && !playerSceneBlocksTouch"))
    }

    @Test fun classicPlayerNeverShowsSecondGreyFullscreenCompactPlate() {
        val player = source("com/nikhil/yt/ui/player/Player.kt")
        assertTrue(
            "Only generic sheets can paint a compact transition plate",
            player.contains("derivedStateOf { !state.playerMotion && state.visualProgress < 0.5f }"),
        )
        assertFalse(
            "No grey full-screen dummy card while classic artwork is leaving",
            player.contains("(!state.playerMotion || state.classicPlayerPresentation) && state.visualProgress < 0.5f"),
        )
        assertTrue(
            "Real Light backdrop enters before the new photo handoff",
            player.contains("state.isAnimationRunning || state.compactOpenPress ||"),
        )
    }

    @Test fun lyricsMovesOneContiguousCanvasAndOpticsFollowPosition() {
        val player = source("com/nikhil/yt/ui/player/Player.kt")
        val host = player.substringAfter("private fun CapsulePlayerLyricsHost(")
        assertFalse(host.contains("scaleX ="))
        assertFalse(host.contains("scaleY ="))
        assertFalse(host.contains("translationY ="))
        assertTrue(host.contains("BlurEffect(radius, radius, TileMode.Clamp)"))
        assertTrue(host.contains("!video.presentingVideo && !video.needsSurface"))
        assertTrue(host.contains("lyricsOpticalBlurDp(open, incoming = true)"))
        assertTrue(host.contains("capsuleLyricsSoftMatte(source)"))
        val sourceDraw = host.indexOf("if (matteDensity.coverageState(1f - sheetOffset.value) != LyricsDensityLayerState.OPAQUE) drawContent()")
        val matteDraw = host.indexOf("lyricsDensityReveal(matteDensity)")
        val inkDraw = host.indexOf("lyricsDensityReveal(inkDensity)")
        assertTrue(sourceDraw >= 0 && sourceDraw < matteDraw && matteDraw < inkDraw)
        assertTrue(player.contains("CompositingStrategy.Offscreen else CompositingStrategy.Auto"))
        assertTrue(player.contains("targetValue = if (showLyrics) 0f else 1f"))
        assertFalse(host.contains("lyricsPrepared"))
        assertFalse(host.contains("withFrameNanos"))
        val mask = source("com/nikhil/yt/ui/player/LyricsDensityMask.kt")
        assertTrue(mask.contains("RuntimeShader(buildDensityShader())"))
        assertTrue(mask.contains("PorterDuff.Mode.DST_OUT"))
        assertTrue(mask.contains("DensityTexture(ink)"))
        assertFalse(mask.contains("exp(-"))
        assertTrue(mask.contains("float densityRamp(float value)"))
        assertTrue(mask.contains("float bloom(float2 delta, float strength)"))
        assertTrue(mask.contains("LyricsDensityOrigins.forEach"))
        assertTrue(player.contains("coverage == LyricsDensityLayerState.PARTIAL"))
        assertTrue(player.contains("easing = LyricsPanelEasing"))
        assertTrue(player.contains("durationMillis = if (showLyrics) LyricsPanelOpenMs else LyricsPanelCloseMs"))
        assertFalse(player.contains("LocalLyricsReflowSide"))
        assertFalse(player.contains("alpha = capsuleLyricsRetreatAlpha(p)"))
        assertFalse(host.contains("onContentReady ="))
        assertFalse(player.contains("sheetEdge.animateTo("))
        assertTrue(player.contains("instantBackdrop = true"))
        assertFalse(player.contains("lipShade"))
        val backdrop = source("com/nikhil/yt/ui/player/CapsuleLyricsContent.kt")
        // Immersion must paint one stable image while the next artwork
        // prepares; running an outer fullscreen crossfade flashes neutrals.
        assertTrue(backdrop.contains(
            "if (instantBackdrop || lyricsBackdrop == CapsuleLyricsBackdrop.ImmersiveColoring)"))
        assertTrue(backdrop.contains("var retainedBackground by remember"))
        assertTrue(backdrop.contains("fieldBlend.snapTo(0f)"))
        assertTrue(backdrop.contains("renderBackdrop(lyricsBackdrop)"))
        assertFalse(player.contains("val recoil = if (showLyrics)"))
        assertFalse(player.contains("clipPath(aperture)"))
        assertFalse(player.contains("foregroundOpacity.animateTo"))
        assertFalse(player.contains("LyricsForegroundOpenDelayMillis"))
    }

    @Test
    fun playerSheetOpensOnTapAndOnlyAndroidBackClosesIt() {
        val player = source("com/nikhil/yt/ui/player/Player.kt")
        val bottomSheet = source("com/nikhil/yt/ui/component/BottomSheet.kt")
        assertTrue(player.contains("gesturesEnabled = false,"))
        assertTrue(player.contains("compactSwipeDismissEnabled = true,"))
        assertTrue(player.contains("allowSwipeDismiss = false,"))
        assertTrue(player.contains("BackHandler(enabled = state.isExpandedOrExpanding)"))
        assertTrue(bottomSheet.contains("onClick = state::expandSoft"))
        assertTrue("Expanded player must swallow taps outside controls",
            bottomSheet.contains(".pointerInput(renderExpandedContent)"))
    }

    @Test fun bothPlayerSkinsActuallyPrepareTheirLayoutsBeforeOpen() {
        val window = source("com/nikhil/yt/ui/component/PlayerWindow.kt")
        val light = source("com/nikhil/yt/ui/player/CapsulePlayerContent.kt")
        val immersion = source("com/nikhil/yt/ui/player/CapsuleImmersiveContent.kt")
        assertTrue(window.contains("LocalPlayerPreparingContent provides preparingContent"))
        for (skin in listOf(light, immersion)) {
            assertTrue(skin.contains("val preparing = onScreen && LocalPlayerPreparingContent.current"))
            assertTrue(skin.contains("expansionProgress <= 0.001f && !preparing"))
        }
        assertTrue(light.contains("if (lyricLineConfigured && motionActive && open)"))
        assertTrue(immersion.contains("open && capsuleImmersiveNeedsArtworkPreload"))
    }

    @Test
    fun hidingInlineLyricDoesNotPersistTemporaryArtworkHeight() {
        val content = source("com/nikhil/yt/ui/player/CapsulePlayerContent.kt")
        assertTrue(content.contains("val safeArtworkHeightScale ="))
        assertTrue(content.contains("heightScale = safeArtworkHeightScale,"))
        assertFalse(content.contains("onArtworkHeightScaleChange(safeArtworkHeightScale)"))
        // Manual editor resize is still persisted as before.
        assertTrue(content.contains("onArtworkHeightScaleChange(heightScale)"))
    }
    @Test fun lyricsOpeningAndExternalSeekKeepThePlayerStationary() {
        val player = source("com/nikhil/yt/ui/player/Player.kt")
        val lyrics = source("com/nikhil/yt/ui/component/Lyrics.kt")
        val screen = source("com/nikhil/yt/ui/player/LyricsScreen.kt")
        assertTrue(player.contains("LyricsPanelOpenMs = 425"))
        assertTrue(player.contains("LyricsPanelCloseMs = 410"))
        assertTrue(lyrics.contains("initialFirstVisibleItemIndex = currentLineIndex.coerceAtLeast(0)"))
        assertTrue(lyrics.contains("if (!anchored) {"))
        assertTrue(lyrics.contains("playbackClock.reset(newPosition.positionMs)"))
        assertTrue(lyrics.contains("newPosition.mediaItem?.mediaId == id"))
        assertTrue(screen.contains("isPlaying, positionRevision)"))
    }
}
