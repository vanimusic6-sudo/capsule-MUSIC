package com.nikhil.yt.ui.component

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class CapsuleGlyphSystemRegressionTest {
    private fun root() = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }
    @Test fun legacyAndSettingsActionsResolveToTheSameCanonicalArtwork() {
        val xml = File(root(), "res/values/capsule_icon_aliases.xml").readText()
        val aliases = Regex("name=\"([^\"]+)\">@drawable/([^<]+)</item>").findAll(xml)
            .associate { it.groupValues[1] to it.groupValues[2] }
        for ((name, target) in aliases) {
            assertFalse("Duplicate resource $name", File(root(), "res/drawable/$name.xml").exists())
            assertTrue("Unresolved canonical glyph $target", File(root(), "res/drawable/$target.xml").exists())
        }
        assertTrue(aliases["download"] == aliases["capsule_setting_download"])
        assertTrue(aliases["download"] == aliases["ic_download"])
        assertTrue(aliases["shuffle"] == aliases["capsule_setting_shuffle"])
    }
    @Test fun downloadAnimationKeepsItsActionGlyphInAllSharedSurfaces() {
        val dir = File(root(), "kotlin/com/nikhil/yt/ui")
        for (p in listOf("menu/CapsuleDownloadAction.kt", "menu/CapsuleDownloadComet.kt",
            "component/PlaylistHero.kt", "component/Items.kt")) {
            assertTrue(p, File(dir, p).readText().contains("CapsuleDownloadingIcon("))
        }
    }
}
