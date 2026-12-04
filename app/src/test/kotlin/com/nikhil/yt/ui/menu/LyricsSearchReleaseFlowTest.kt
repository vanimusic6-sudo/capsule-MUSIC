package com.nikhil.yt.ui.menu

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LyricsSearchReleaseFlowTest {
    private fun source(relative: String): String =
        listOf(File("src/main/kotlin/com/nikhil/yt/$relative"), File("app/src/main/kotlin/com/nikhil/yt/$relative"))
            .first { it.isFile }.readText()

    @Test fun oneModalOwnsAllSearchPages() {
        val dialog = source("ui/menu/CapsuleLyricsSearchDialog.kt")
        val menu = source("ui/menu/LyricsMenu.kt")
        assertTrue(Regex("CapsuleMotionDialog\\(").findAll(dialog).count() == 1)
        assertTrue(dialog.contains("LyricsSearchPage.FORM"))
        assertTrue(dialog.contains("LyricsSearchPage.SOURCES"))
        assertTrue(dialog.contains("LyricsSearchPage.RESULTS"))
        assertTrue(Regex("AnimatedContent\\(").findAll(dialog).count() == 2)
        assertTrue(dialog.contains("Box(Modifier.weight(1f).heightIn(min = 48.dp).clipToBounds()"))
        assertTrue(dialog.contains("drawRect(feather, blendMode = BlendMode.DstIn)"))
        assertTrue(dialog.contains("LyricsSearchPageMotionMs = 280"))
        val titleMotion = dialog.substringBefore("label = \"lyricsSearchTitle\"").substringAfterLast("transitionSpec = {")
        assertTrue(titleMotion.contains("slideInVertically("))
        assertTrue(titleMotion.contains("slideOutVertically("))
        assertFalse(titleMotion.contains("fadeIn("))
        assertFalse(titleMotion.contains("fadeOut("))
        assertTrue(dialog.contains("lyricsSearchTitleOptics"))
        assertTrue(dialog.contains("BlurEffect(radius, radius, TileMode.Clamp)"))
        assertTrue(dialog.contains("alpha = 1f - eased"))
        assertTrue(titleMotion.contains("direction * it / 3"))
        assertTrue(dialog.contains("6.5f * progress * progress"))
        assertTrue(dialog.contains("Box(Modifier.width(48.dp)"))
        assertTrue(dialog.contains("Modifier.weight(1f).heightIn(min = 48.dp).clipToBounds()"))
        assertFalse(dialog.contains("expandHorizontally("))
        assertTrue(dialog.contains("label = \"lyricsSearchPage\""))
        assertFalse(dialog.contains("animateResize = !listState.isScrollInProgress"))
        assertTrue(dialog.substringAfter("private fun LyricsResultRow(").contains("verticalAlignment = Alignment.Top"))
        assertFalse(dialog.substringBefore("private fun LyricsResultRow(").contains(".animateContentSize("))
        assertFalse(dialog.substringAfter("private fun LyricsResultRow(").contains(".animateContentSize("))
        assertTrue(dialog.contains("progress = { expansion.value }"))
        assertFalse(dialog.contains("else snap()"))
        assertTrue(dialog.contains("spring(dampingRatio = 1f, stiffness = 180f, visibilityThreshold = 0.001f)"))
        assertTrue(dialog.contains("Box(Modifier.size(24.dp)"))
        assertTrue(dialog.substringAfter("private fun LyricsResultRow(").contains(".background(ink.copy(alpha = 0.045f))"))
        assertTrue(dialog.contains("verticalArrangement = Arrangement.spacedBy(7.dp)"))
        val preview = dialog.substringAfter("private fun LyricsResultRow(")
        assertTrue(preview.contains("minLines = 2, maxLines = 2"))
        assertTrue(preview.contains("minLines = 2, maxLines = 100"))
        assertTrue(preview.contains("overflow = TextOverflow.Ellipsis"))
        assertTrue(preview.contains("SubcomposeLayout(modifier.clipToBounds())"))
        assertTrue(preview.contains("if (fraction == 0f)"))
        assertTrue(preview.contains("full.placeRelative(0, 0)"))
        assertTrue(preview.contains("lyricsResultPreviewHeight(compact.height, full.height, fraction)"))
        assertFalse(preview.contains("collapsedHeightPx"))
        assertFalse(preview.contains("maxHeight = Constraints.Infinity"))
        assertTrue(dialog.contains("target == page && !closing"))
        assertFalse(menu.contains("ListDialog("))
        assertTrue(menu.contains("onReturnToForm = {"))
        assertTrue(menu.contains("viewModel.updateLyrics(searchMediaMetadata, result.lyrics)"))
    }

    @Test fun previewsAndLateProviderResultsAreBounded() {
        val dialog = source("ui/menu/CapsuleLyricsSearchDialog.kt")
        val vm = source("viewmodels/LyricsMenuViewModel.kt")
        assertTrue(dialog.contains("raw.length > 256_000"))
        assertTrue(dialog.contains("withContext(Dispatchers.Default)"))
        assertTrue(vm.contains("synchronized(searchLock)"))
        assertTrue(vm.contains("generation != searchGeneration"))
    }
    @Test fun collapseHeightFollowsTheDocumentWithoutJumpingToCompact() {
        val compact = 53
        val full = 1437
        assertEquals(full, lyricsResultPreviewHeight(compact, full, 1f))
        assertEquals(compact, lyricsResultPreviewHeight(compact, full, 0f))
        assertEquals(745, lyricsResultPreviewHeight(compact, full, 0.5f))
        var previous = full
        for (step in 1000 downTo 0) {
            val height = lyricsResultPreviewHeight(compact, full, step / 1000f)
            assertTrue(height in compact..previous)
            assertTrue(previous - height <= 2)
            previous = height
        }
        assertEquals(compact, previous)
        assertEquals(compact, lyricsResultPreviewHeight(compact, 30, 0.8f))
        assertEquals(full, lyricsResultPreviewHeight(compact, full, 1.2f))
    }
}
