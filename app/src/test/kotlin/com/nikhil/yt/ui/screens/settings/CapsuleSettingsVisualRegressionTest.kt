package com.nikhil.yt.ui.screens.settings

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class CapsuleSettingsVisualRegressionTest {
    private fun root() = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }
    @Test fun allNewSettingsGlyphReferencesResolveToOriginalVectorResources() {
        val root = root()
        val source = File(root, "kotlin/com/nikhil/yt/ui/screens/settings")
        val glyphs = source.walkTopDown().filter { it.extension == "kt" }.flatMap {
            Regex("R\\.drawable\\.(capsule_setting_[a-z_]+)").findAll(it.readText()).map { it.groupValues[1] }
        }.toSet()
        assertTrue(glyphs.size >= 35)
        glyphs.forEach { name ->
            val xml = File(root, "res/drawable/$name.xml")
            val alias = File(root, "res/values/capsule_icon_aliases.xml").readText()
            if (xml.isFile) {
                val vector = xml.readText()
                assertTrue(vector.contains("android:viewportWidth=\"24\""))
                assertTrue(vector.contains("android:strokeLineCap=\"round\""))
            } else {
                val match = Regex("name=\"$name\">@drawable/([a-z_]+)</item>").find(alias)
                assertTrue("Missing settings glyph $name", match != null)
                assertTrue(File(root, "res/drawable/${match!!.groupValues[1]}.xml").isFile)
            }
        }
    }

    @Test fun settingPreviewsHaveBoundedVisibleEntryMotionWithoutInfiniteAnimation() {
        val text = File(root(), "kotlin/com/nikhil/yt/ui/screens/settings/CapsulePreviewPreference.kt").readText()
        assertTrue(text.contains("boundsInWindow()"))
        assertTrue(text.contains("if (visible && moving && !played && motionEnabled)"))
        assertTrue(text.contains("PreviewStyle.tween(1100"))
        assertTrue(text.contains("animateFloatAsState(target"))
        assertFalse(text.contains("effect.snapTo(target)"))
        assertFalse(text.contains("if (moving) phase.value"))
        assertFalse(text.contains("rememberInfiniteTransition"))
        assertFalse(text.contains("while (true)"))
        val settings = File(root(), "kotlin/com/nikhil/yt/ui/screens/settings")
        assertTrue(File(settings, "AppearanceSettings.kt").readText().contains("CapsulePreviewPreference(SettingPreviewKind.SWIPE"))
        assertTrue(File(settings, "PlayerSettings.kt").readText().contains("CapsulePreviewPreference(SettingPreviewKind.CROSSFADE"))
        assertFalse(settings.walkTopDown().filter { it.extension == "kt" }.any { it.readText().contains("CapsuleSettingsBanner(") })
    }
    @Test fun visualPreviewsReusePlayerMaterialAndOnlyRealGestures() {
        val settings = File(root(), "kotlin/com/nikhil/yt/ui/screens/settings")
        val audio = File(settings, "CapsulePreviewPreference.kt").readText()
        val visual = File(settings, "CapsuleVisualSettingPreview.kt").readText()
        assertTrue(visual.contains("PlayerBackground(background"))
        assertTrue(visual.contains("LayoutMarker(if(value==\"IMMERSIVE\")"))
        assertTrue(visual.contains("LayoutMarker(0f,"))
        assertTrue(visual.contains("if(!immersion && background!=PlayerBackgroundStyle.DEFAULT)"))
        assertTrue(audio.contains("PreviewChoiceStack("))
        assertTrue(audio.contains("exchange.animateTo(1f"))
        assertTrue(audio.contains(".zIndex(layer)"))
        assertTrue(audio.contains("previewStickerPose(p,old,direction,cardWidth.value"))
        assertFalse(audio.contains("HorizontalPager("))
        assertTrue(visual.contains("animateFloatAsState(target"))
        assertFalse(visual.contains("state.snapTo(target)"))
        assertFalse(visual.contains("private fun DemoPlayer("))
        assertTrue(audio.contains("LocalSettingsMarker provides"))
        assertTrue(visual.contains("MiniPlayerSurface("))
        assertTrue(visual.contains("if(kind==SettingPreviewKind.LYRIC_SEEK && enabled)"))
        assertTrue(visual.contains("clipPath(stickerMask(crop))"))
        assertTrue(visual.contains("markerHome(ink,70f,y)"))
        assertTrue(visual.contains("lyricPreviewPose(kind,"))
        assertFalse(visual.contains("R.drawable.home_filled"))
        assertFalse(visual.contains("R.drawable.library_outlined"))
        assertTrue(visual.contains("detectHorizontalDragGestures("))
        assertFalse(audio.contains("detectHorizontalDragGestures("))
        assertFalse(audio.contains("onChoice"))
        assertTrue(audio.contains("snapshotFlow { currentValue }.collect"))
        assertTrue(audio.contains("back=shown"))
        assertTrue(visual.contains("markerCenteredPlay(ink,56f,cy,12f)"))
        assertTrue(visual.contains("markerSkip(ink.copy(alpha=.65f)"))
        assertTrue(visual.contains("playerPreviewLayout(immersion)"))
        for (source in listOf(audio, visual)) {
            assertFalse(source.contains("replay++"))
            assertFalse(source.contains("capsule_preview_replay"))
            assertFalse(source.contains("rememberInfiniteTransition"))
            assertFalse(source.contains("LocalPlayerConnection"))
        }
        val brand = File(settings, "CapsuleAboutBrandCard.kt").readText()
        assertTrue(brand.contains("R.drawable.ic_capsule_monochrome"))
        assertFalse(brand.contains("getApplicationIcon"))
        assertFalse(visual.contains("R.drawable.capsule_demo_"))
        assertTrue(visual.contains("rotationZ"))
        assertTrue(visual.contains("StickerCanvas"))
        assertTrue(File(settings,"CapsuleStickerInk.kt").readText().contains("markerWash"))
        assertTrue(visual.contains("queueSwipePreviewPose(progress)"))
        assertTrue(visual.contains("DemoQueueSwipe(target>0f,state.value,motionEnabled)"))
        assertTrue(visual.contains("inlineLyricsPreviewPose(state)"))
        assertTrue(visual.contains("markerSticker"))
        assertFalse(visual.contains("markerHatch"))
        assertFalse(brand.contains("Alignment.CenterEnd"))
        assertTrue(brand.contains("Modifier.align(Alignment.Center).requiredSize(markSize)"))
        assertTrue(brand.contains("rotate(-40f,origin)"))
        assertTrue(visual.contains("softCoverArt(StickerBounds"))
        val categories = File(settings, "VeluneSettingsScreen.kt").readText().substringAfter("private fun SettingsItemScreenshotStyle(")
        assertFalse(categories.contains("background(MaterialTheme.colorScheme.surfaceContainerLow)"))
        val preference = File(root(), "kotlin/com/nikhil/yt/ui/component/Preference.kt").readText()
        assertTrue(preference.contains("interactionSource = markerInteraction"))
        assertTrue(preference.contains("onClick = onClick ?: {}"))
        assertTrue(preference.contains("onClick = { showDialog = true }"))
        assertTrue(preference.contains("closeSelection {\n                                showDialog = false\n                                onValueSelected(value)"))
        assertTrue(File(settings, "VeluneSettingsScreen.kt").readText().contains("Column(horizontalAlignment=Alignment.CenterHorizontally, verticalArrangement=Arrangement.spacedBy(1.dp)"))
    }
    @Test fun contextualPreviewsAndSharedHeadersAreWiredToRealScreens() {
        val settings = File(root(), "kotlin/com/nikhil/yt/ui/screens/settings")
        val appearance = File(settings, "AppearanceSettings.kt").readText()
        val playback = File(settings, "PlayerSettings.kt").readText()
        val preview = File(settings, "CapsulePreviewPreference.kt").readText()
        assertTrue(Regex("CapsulePreviewPreference\\(").findAll(appearance + playback).count() == 20)
        assertTrue(appearance.contains("this preference belongs to Light only"))
        assertFalse(appearance.contains("onChoice ="))
        assertTrue(File(settings, "CapsuleVisualSettingPreview.kt").readText().contains("detectHorizontalDragGestures("))
        assertTrue(File(settings, "CapsuleVisualSettingPreview.kt").readText().contains("detectTapGestures"))
        assertFalse(preview.contains("LocalPlayerConnection"))
        assertTrue(File(settings, "AboutScreen.kt").readText().contains("CapsuleAboutBrandCard()"))
        for (page in listOf("AppearanceSettings", "PlayerSettings", "ContentSettings", "PrivacySettings",
            "VideoPlaybackSettings", "StorageSettings", "AboutScreen", "VeluneSettingsScreen")) {
            assertTrue(page, File(settings, "$page.kt").readText().contains("CapsuleSettingsTopBar("))
        }
    }

}
