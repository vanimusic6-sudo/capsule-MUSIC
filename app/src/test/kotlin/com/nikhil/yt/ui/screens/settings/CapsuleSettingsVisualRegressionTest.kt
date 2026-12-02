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
        assertTrue(text.contains("if (visible && moving && !played)"))
        assertTrue(text.contains("tween(1100"))
        assertFalse(text.contains("rememberInfiniteTransition"))
        assertFalse(text.contains("while (true)"))
        val settings = File(root(), "kotlin/com/nikhil/yt/ui/screens/settings")
        assertTrue(File(settings, "AppearanceSettings.kt").readText().contains("CapsulePreviewPreference(SettingPreviewKind.SWIPE"))
        assertTrue(File(settings, "PlayerSettings.kt").readText().contains("CapsulePreviewPreference(SettingPreviewKind.CROSSFADE"))
        assertFalse(settings.walkTopDown().filter { it.extension == "kt" }.any { it.readText().contains("CapsuleSettingsBanner(") })
    }
}
