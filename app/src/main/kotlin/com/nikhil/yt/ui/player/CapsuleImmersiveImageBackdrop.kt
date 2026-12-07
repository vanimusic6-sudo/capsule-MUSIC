/*
 * Capsule MUSIC — image-backed Immersion, GPL-3.0.
 * Composition adapted from ArchiveTune's ImmersiveBackdrop:
 * rukamori/ArchiveTune@0c15cc3b468841b72f6b8ddfaa940844830aa957
 * app/src/main/kotlin/moe/rukamori/archivetune/ui/player/immersive/ImmersivePlayerScreen.kt
 *
 * ArchiveTune combines the stage photo and a rotated continuation beneath a
 * blurred source, then overlays the sharp stage with a mask and scrim. Here
 * the still-photo backdrop is prepared once off-main instead of live Haze.
 */
package com.nikhil.yt.ui.player

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.PI

internal const val IMMERSIVE_VISIBLE_SAMPLE_END = 0.82f
private const val COVER_COLUMNS = 32
private const val COVER_ROWS = 24
private const val PAGE_COLUMNS = 32
private const val PAGE_ROWS = 48
private const val PAINT_WIDTH = 192
private const val PAINT_HEIGHT = 304

/** The same centre crop/overscan as the sharp photo; hidden bottom pixels never enter it. */
internal fun Bitmap.capsuleImmersiveVisibleField(aspect: Float, landscape: Boolean): CapsuleColorField {
    val target = aspect.coerceIn(0.55f, 2.2f)
    val natural = width.toFloat() / height
    val cropWidth = if (natural > target) height * target else width.toFloat()
    val cropHeight = if (natural < target) width / target else height.toFloat()
    val left = (width - cropWidth) * 0.5f
    val top = (height - cropHeight) * 0.5f
    val zoom = if (landscape) 1.06f else 1f
    val pixels = IntArray(width * height)
    getPixels(pixels, 0, width, 0, 0, width, height)
    val cells = List(COVER_COLUMNS * COVER_ROWS) { index ->
        var r = 0f; var g = 0f; var b = 0f; var count = 0
        for (sy in 0..3) for (sx in 0..3) {
            val x = (index % COVER_COLUMNS + (sx + 0.5f) / 4f) / COVER_COLUMNS
            val y = (index / COVER_COLUMNS + (sy + 0.5f) / 4f) / COVER_ROWS * IMMERSIVE_VISIBLE_SAMPLE_END
            val px = (left + cropWidth * ((x - 0.5f) / zoom + 0.5f)).toInt().coerceIn(0, width - 1)
            val py = (top + cropHeight * ((y - 0.5f) / zoom + 0.5f)).toInt().coerceIn(0, height - 1)
            val pixel = pixels[py * width + px]
            if (pixel ushr 24 < 128) continue
            r += (pixel ushr 16 and 255) / 255f
            g += (pixel ushr 8 and 255) / 255f
            b += (pixel and 255) / 255f
            count++
        }
        if (count == 0) IMMERSIVE_NEUTRAL_COLOR else Color(r / count, g / count, b / count)
    }
    return capsuleImmersiveKeepTrueDarkBackground(
        capsuleImmersiveRejectSmallMarks(CapsuleColorField(COVER_COLUMNS, COVER_ROWS, cells)),
    )
}

/**
 * Correct the low-resolution ambient colour *extraction*, not the renderer.
 * Some sleeves have a broad solid black background and very bright foreground
 * subjects. Blurring that foreground into the lower screen invents a muddy
 * colour which was never in the background.
 *
 * Require both whole-image and border evidence before modifying the palette:
 * a fire-filled photograph with a dark coat must remain vividly coloured.
 * Full-resolution cover artwork is not touched. This runs only on decode.
 */
internal fun capsuleImmersiveKeepTrueDarkBackground(field: CapsuleColorField): CapsuleColorField {
    if (field.width < 2 || field.height < 2 || field.cells.isEmpty()) return field
    fun dark(c: Color) = maxOf(c.red, c.green, c.blue) < 0.12f
    val darkPixels = field.cells.filter(::dark)
    if (darkPixels.size < field.cells.size * 0.55f) return field
    val edge = field.cells.filterIndexed { index, _ ->
        val x = index % field.width
        val y = index / field.width
        x < (field.width / 7).coerceAtLeast(1) ||
            x >= field.width - (field.width / 7).coerceAtLeast(1) ||
            y >= field.height * 3 / 4
    }
    if (edge.isEmpty() || edge.count(::dark) < edge.size * 0.72f) return field
    val darkMedian = darkPixels.map { maxOf(it.red, it.green, it.blue) }
        .sorted()[darkPixels.size / 2].coerceIn(0f, 0.07f)
    val canvas = Color(darkMedian, darkMedian, darkMedian)
    return field.copy(cells = field.cells.mapIndexed { index, original ->
        val y = index / field.width
        // Keep the bright upper artwork details visible. Only the AMBIENT
        // field progressively adopts its genuine black background toward
        // the lower artwork, which the renderer reuses for the floor.
        // This alters colour extraction, never the existing warp/blur geometry.
        val fraction = y.toFloat() / (field.height - 1)
        // Preserve details through the middle of the visible crop. The old
        // fade reached the black floor at 56% of the extraction grid and
        // erased red details before the actual photo dissolve began.
        val fade = ((fraction - 0.52f) / 0.25f).coerceIn(0f, 1f)
        val ease = fade * fade * (3f - 2f * fade)
        val remaining = 0.65f - 0.57f * ease
        androidx.compose.ui.graphics.lerp(canvas, original, remaining)
    })
}

/** Reject isolated pale labels, but retain broad white paper and saturated real lights. */
private fun capsuleImmersiveRejectSmallMarks(field: CapsuleColorField): CapsuleColorField {
    val light = field.cells.map { maxOf(it.red, it.green, it.blue) }.sorted()
    val median = light[light.size / 2]
    val whiteArea = field.cells.count {
        maxOf(it.red, it.green, it.blue) > 0.80f &&
            maxOf(it.red, it.green, it.blue) - minOf(it.red, it.green, it.blue) < 0.15f
    }.toFloat() / field.cells.size
    if (whiteArea >= 0.20f || median >= 0.65f) return field
    // Preserve the proven pale-label detector from the previous renderer.
    // Boundary pixels of white text on dark art are often < 0.55f after
    // sampling, and should not bloom into ambient highlights.
    val markThreshold = maxOf(0.35f, median + 0.04f)
    val marks = field.cells.map { c ->
        val high = maxOf(c.red, c.green, c.blue)
        high > markThreshold && high - minOf(c.red, c.green, c.blue) < 0.22f
    }
    val material = field.cells.filterIndexed { index, _ -> !marks[index] }
    if (material.isEmpty()) return field
    fun medianColor(colours: List<Color>): Color {
        val mid = colours.size / 2
        return Color(colours.map { it.red }.sorted()[mid],
            colours.map { it.green }.sorted()[mid], colours.map { it.blue }.sorted()[mid])
    }
    val fallback = medianColor(material)
    return field.copy(cells = field.cells.mapIndexed { index, color ->
        if (!marks[index]) color else {
            val neighbours = ArrayList<Color>(25)
            for (dy in -2..2) for (dx in -2..2) {
                val x = index % field.width + dx; val y = index / field.width + dy
                if (x !in 0 until field.width || y !in 0 until field.height) continue
                if (!marks[y * field.width + x]) neighbours += field.cell(x, y)
            }
            // Preserve a little of the real highlight, but use surrounding
            // RGB material, not a grey exposure cap that creates a pale lamp.
            val local = if (neighbours.isEmpty()) fallback else medianColor(neighbours)
            // For the AMBIENT field, sparse white glyphs must inherit the
            // surrounding material exactly. Even a 10% white residual became
            // a false bright lamp after the new 2D blur (9/255 pixel error).
            // The original, sharp album artwork is never modified.
            local
        }
    })
}

/**
 * Population-based background selection, inspired by the palette principle of
 * Metrolist's PlayerColorExtractor (GPL-3.0), independently implemented here.
 * Require both broad coverage and agreement around the visible artwork perimeter.
 * A vivid face, logo or isolated stripe cannot recolour a neutral/solid sleeve.
 */
internal fun capsuleImmersiveDominantGround(field: CapsuleColorField): Color? {
    if (field.width < 2 || field.height < 2 || field.cells.isEmpty()) return null
    val buckets = IntArray(4096)
    val borderBuckets = IntArray(4096)
    val edge = BooleanArray(field.cells.size)
    var edgeCount = 0
    val rim = IntArray(field.cells.size)
    val rimTotals = IntArray(3)
    fun bucket(c: Color): Int =
        ((c.red * 15f + 0.5f).toInt().coerceIn(0, 15) shl 8) or
            ((c.green * 15f + 0.5f).toInt().coerceIn(0, 15) shl 4) or
            (c.blue * 15f + 0.5f).toInt().coerceIn(0, 15)
    for ((index, c) in field.cells.withIndex()) {
        val x = index % field.width
        val y = index / field.width
        val isEdge = x < (field.width / 6).coerceAtLeast(1) ||
            x >= field.width - (field.width / 6).coerceAtLeast(1) ||
            y >= field.height * 3 / 4 || y < field.height / 8
        // Narrow upper border zones catch a studio backdrop behind a large
        // central subject even when the subject covers most of the image.
        val zone = when {
            y < (field.height / 8).coerceAtLeast(1) -> 1
            y < field.height * 3 / 5 && x < (field.width / 12).coerceAtLeast(1) -> 2
            y < field.height * 3 / 5 && x >= field.width - (field.width / 12).coerceAtLeast(1) -> 3
            else -> 0
        }
        rim[index] = zone
        if (zone > 0) rimTotals[zone - 1]++
        val key = bucket(c)
        buckets[key]++
        if (isEdge) {
            edge[index] = true
            edgeCount++
            borderBuckets[key]++
        }
    }
    val candidates = buckets.indices.filter { borderBuckets[it] > 0 }
        .sortedByDescending { buckets[it] + borderBuckets[it] * 2 }.take(6)
    var bestScore = 0f
    var best: Color? = null
    for (key in candidates) {
        val r = (key shr 8 and 15) / 15f
        val g = (key shr 4 and 15) / 15f
        val b = (key and 15) / 15f
        var count = 0
        var border = 0
        val rimMatches = IntArray(3)
        var sumR = 0f; var sumG = 0f; var sumB = 0f
        for ((index, c) in field.cells.withIndex()) {
            val dr = c.red - r; val dg = c.green - g; val db = c.blue - b
            if (dr * dr + dg * dg + db * db > 0.0196f) continue
            count++
            if (edge[index]) border++
            if (rim[index] > 0) rimMatches[rim[index] - 1]++
            sumR += c.red; sumG += c.green; sumB += c.blue
        }
        val coverage = count.toFloat() / field.cells.size
        val edgeCoverage = border.toFloat() / edgeCount.coerceAtLeast(1)
        val broad = coverage >= 0.55f && edgeCoverage >= 0.70f
        val framed = coverage >= 0.20f && rimTotals.indices.all { i ->
            rimTotals[i] > 0 && rimMatches[i].toFloat() / rimTotals[i] >= 0.65f
        }
        if (!broad && !framed) continue
        val score = coverage + 2f * edgeCoverage + if (framed) 1f else 0f
        if (score > bestScore) {
            bestScore = score
            best = Color(sumR / count, sumG / count, sumB / count)
        }
    }
    return best
}

/** Broad visible-image colour, used only as a loading/base tone, never as a seam scanline. */
internal fun capsuleImmersiveVisibleMean(field: CapsuleColorField): Color {
    if (field.cells.isEmpty()) return IMMERSIVE_NEUTRAL_COLOR
    capsuleImmersiveDominantGround(field)?.let { return it }
    var r = 0f; var g = 0f; var b = 0f
    for (c in field.cells) { r += c.red; g += c.green; b += c.blue }
    return Color(r / field.cells.size, g / field.cells.size, b / field.cells.size)
}

/**
 * Actual photo blur, not a colour-field approximation. The original decoded
 * artwork is centre-cropped into a small texture once on the worker. Three
 * separable box passes approximate a Gaussian without a live GPU blur.
 * Metrolist's progressive artwork blur is the visual reference; this is an
 * independent CPU implementation with no reflection or new dependencies.
 */
internal const val IMMERSIVE_BLUR_STRIP_START = 0.64f

internal fun Bitmap.capsuleImmersivePhotoBlur(aspect: Float, landscape: Boolean): ImageBitmap {
    val target = if (aspect.isFinite()) aspect.coerceIn(0.55f, 2.2f) else 1f
    val natural = width.toFloat() / height.coerceAtLeast(1)
    val zoom = if (landscape) 1.06f else 1f
    val cropWidth = (if (natural > target) height * target else width.toFloat()) / zoom
    val cropHeight = (if (natural < target) width / target else height.toFloat()) / zoom
    val w = 192
    val fullH = (w / target).toInt().coerceIn(88, 350)
    // Only decode the lower half into the working texture, with padding above
    // the visible strip so the convolution never clamps at the fade boundary.
    val stripH = (fullH * (1f - IMMERSIVE_BLUR_STRIP_START)).toInt().coerceAtLeast(2)
    val h = (fullH * 0.72f).toInt().coerceAtLeast(stripH + 1)
    val left = ((width - cropWidth) * 0.5f).toInt().coerceIn(0, width - 1)
    val cropTop = (height - cropHeight) * 0.5f
    val top = (cropTop + cropHeight * (1f - h.toFloat() / fullH)).toInt().coerceIn(0, height - 1)
    val right = (left + cropWidth.toInt()).coerceIn(left + 1, width)
    val bottom = (cropTop + cropHeight).toInt().coerceIn(top + 1, height)
    val scaled = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val source = IntArray(w * h)
    try {
        scaled.eraseColor(android.graphics.Color.BLACK)
        android.graphics.Canvas(scaled).drawBitmap(
            this, android.graphics.Rect(left, top, right, bottom),
            android.graphics.Rect(0, 0, w, h),
            android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG),
        )
        scaled.getPixels(source, 0, w, 0, 0, w, h)
    } finally { scaled.recycle() }

    // Two reusable buffers. No full-artwork blur or per-pass allocation.
    val scratch = IntArray(source.size)
    fun pass(input: IntArray, output: IntArray, horizontal: Boolean, radius: Int) {
        val lines = if (horizontal) h else w
        val length = if (horizontal) w else h
        val stride = if (horizontal) 1 else w
        val divisor = radius * 2 + 1
        for (line in 0 until lines) {
            val start = if (horizontal) line * w else line
            fun pixel(pos: Int) = input[start + pos.coerceIn(0, length - 1) * stride]
            var r = 0; var g = 0; var b = 0
            for (i in -radius..radius) {
                val p = pixel(i)
                r += p ushr 16 and 255; g += p ushr 8 and 255; b += p and 255
            }
            for (i in 0 until length) {
                output[start + i * stride] = 0xFF000000.toInt() or
                    ((r / divisor) shl 16) or ((g / divisor) shl 8) or (b / divisor)
                val remove = pixel(i - radius)
                val add = pixel(i + radius + 1)
                r += (add ushr 16 and 255) - (remove ushr 16 and 255)
                g += (add ushr 8 and 255) - (remove ushr 8 and 255)
                b += (add and 255) - (remove and 255)
            }
        }
    }
    // Start with a light diffusion so the transition does not abruptly
    // exchange the sharp image for a uniformly blurred copy.
    repeat(2) {
        pass(source, scratch, true, 2)
        pass(scratch, source, false, 2)
    }
    val offset = h - stripH
    val soft = source.copyOfRange(offset * w, source.size)
    // Intermediate optical level: interpolate neighbouring blur strengths
    // instead of crossfading two very different images at the join.
    pass(source, scratch, true, 10)
    pass(scratch, source, false, 10)
    val medium = source.copyOfRange(offset * w, source.size)
    pass(source, scratch, true, 23)
    pass(scratch, source, false, 23)
    val result = IntArray(w * stripH)
    for (y in 0 until stripH) {
        val fraction = IMMERSIVE_BLUR_STRIP_START +
            (1f - IMMERSIVE_BLUR_STRIP_START) * y / (stripH - 1)
        // Build the optical softness before the cover reaches its edge.
        // The fully diffused image, not a partially readable duplicate,
        // meets our existing spatial colour field.
        val firstMix = immersiveContactFrostMix(fraction, deep = false)
        val secondMix = immersiveContactFrostMix(fraction, deep = true)
        val alpha = (immersiveBlurredPhotoAlpha(fraction) * 255f + 0.5f).toInt().coerceIn(0, 255)
        for (x in 0 until w) {
            val i = y * w + x
            fun channel(shift: Int): Int {
                val a = soft[i] ushr shift and 255
                val m = medium[i] ushr shift and 255
                val b = source[(y + offset) * w + x] ushr shift and 255
                val intermediate = a + (m - a) * firstMix
                return (intermediate + (b - intermediate) * secondMix + 0.5f)
                    .toInt().coerceIn(0, 255)
            }
            // Bake the opacity into the small strip. Compose can draw it
            // directly; no separate full-height GPU masking layer.
            result[i] = (alpha shl 24) or (channel(16) shl 16) or
                (channel(8) shl 8) or channel(0)
        }
    }
    return Bitmap.createBitmap(result, w, stripH, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** Single C2-continuous fade envelope: no intermediate opacity shelves. */
private fun immersiveSmootherStep(start: Float, end: Float, value: Float): Float {
    val t = ((value - start) / (end - start)).coerceIn(0f, 1f)
    return t * t * t * (t * (t * 6f - 15f) + 10f)
}

/**
 * Progressive contact frost, independently implemented using the existing
 * three precomputed blur levels. Both ramps have zero endpoint derivatives.
 * Visual reference: Mochy Music, CoverFrost / BlurredCover / CoverReflection
 * (realidkroo/Mochy-Music, GPL-3.0, 5edfcfb808de8311f105b30d29208f0351a72ccb).
 * Unlike a reflection, this keeps Capsule's non-mirrored spatial colour field.
 */
internal fun immersiveContactFrostMix(fraction: Float, deep: Boolean): Float {
    if (!fraction.isFinite()) return 0f
    return if (deep) immersiveSmootherStep(0.72f, 0.89f, fraction)
    else immersiveSmootherStep(0.65f, 0.77f, fraction)
}

internal fun immersivePhotoFeatherAlpha(fraction: Float): Float {
    if (!fraction.isFinite()) return 0f
    return 1f - immersiveSmootherStep(0.66f, 0.91f, fraction)
}

/** Total contribution of the sharp and blurred artwork over the colour field. */
internal fun immersivePhotoCombinedAlpha(fraction: Float): Float {
    if (!fraction.isFinite()) return 0f
    return 1f - immersiveSmootherStep(0.76f, 1f, fraction)
}

/**
 * Derive the underlay mask from the desired combined opacity, rather than
 * independently fading two overlapping images. Source-over compositing is
 * sharp + (1 - sharp) * blurred; using that equation avoids a visible shelf
 * when the sharp image disappears and the blurred image starts fading.
 */
internal fun immersiveBlurredPhotoAlpha(fraction: Float): Float {
    if (!fraction.isFinite() || fraction <= 0.66f || fraction >= 1f) return 0f
    val sharp = immersivePhotoFeatherAlpha(fraction)
    val total = immersivePhotoCombinedAlpha(fraction)
    val remainder = 1f - sharp
    if (remainder <= 0.000001f) return 1f
    return ((total - sharp) / remainder).coerceIn(0f, 1f)
}

private fun gaussianWeights(size: Int, sigma: Float) = FloatArray(size * size).also { weights ->
    for (out in 0 until size) {
        var sum = 0f
        for (source in 0 until size) {
            val d = (source - out) / sigma
            val weight = exp(-0.5f * d * d)
            weights[out * size + source] = weight; sum += weight
        }
        for (source in 0 until size) weights[out * size + source] /= sum
    }
}

// Slightly wider kernels on the existing field, without changing sampling
// coordinates, texture size, or the sharp-photo feather.
private val backdropHorizontalWeights = gaussianWeights(PAGE_COLUMNS, PAGE_COLUMNS * 0.18f)
private val backdropVerticalWeights = gaussianWeights(PAGE_ROWS, PAGE_ROWS * 0.14f)
private val legacyBackdropVerticalWeights = gaussianWeights(PAGE_ROWS, PAGE_ROWS * 0.12f)
// A second, softer optical scale retains broad silhouettes rather than
// reducing every lower-crop feature to a single colour. Both kernels are static.
private val frostDetailHorizontalWeights = gaussianWeights(PAGE_COLUMNS, PAGE_COLUMNS * 0.095f)
private val frostDetailVerticalWeights = gaussianWeights(PAGE_ROWS, PAGE_ROWS * 0.065f)

internal fun immersiveFrostDetailWeight(pageY: Float, stageFraction: Float): Float {
    if (!pageY.isFinite() || !stageFraction.isFinite()) return 0f
    val stage = stageFraction.coerceIn(0.35f, 0.75f)
    val rise = immersiveSmootherStep(stage * 0.70f, stage, pageY)
    val fall = immersiveSmootherStep(stage, stage + (1f - stage) * 0.86f, pageY)
    return 0.62f * rise * (1f - fall)
}

private class SplineAxis(output: Int, source: Int) {
    val indices = IntArray(output * 4)
    val weights = FloatArray(output * 4)
    init {
        for (p in 0 until output) {
            val position = (p + 0.5f) / output * source - 0.5f
            val base = floor(position).toInt(); val t = position - base
            val t2 = t * t; val t3 = t2 * t
            val w = floatArrayOf((1f - t) * (1f - t) * (1f - t) / 6f,
                (3f * t3 - 6f * t2 + 4f) / 6f,
                (-3f * t3 + 3f * t2 + 3f * t + 1f) / 6f, t3 / 6f)
            for (i in 0..3) { indices[p * 4 + i] = (base + i - 1).coerceIn(0, source - 1); weights[p * 4 + i] = w[i] }
        }
    }
}
private val backdropSplineX = SplineAxis(PAINT_WIDTH, PAGE_COLUMNS)
private val backdropSplineY = SplineAxis(PAINT_HEIGHT, PAGE_ROWS)

/**
 * Keep the generated, blurred continuation horizontally aligned with the actual
 * centre-cropped photo at the seam. The old implementation instantaneously
 * narrowed the sample to stageFraction at pageY == stageFraction, introducing
 * an image-dependent horizontal jump (visible as a stripe on busy covers).
 *
 * Ease the narrowing ONLY below the artwork boundary. The sharp cover and
 * sampled source colour are untouched; no extra GPU layer or frame loop.
 */
internal fun capsuleImmersiveBackdropSourceX(
    pageX: Float,
    pageY: Float,
    stageFraction: Float,
): Float {
    val stage = stageFraction.coerceIn(0.35f, 0.75f)
    val progress = ((pageY - stage) / (1f - stage)).coerceIn(0f, 1f)
    val eased = progress * progress * (3f - 2f * progress)
    val widthScale = 1f - (1f - stage) * eased
    // The old affine X map created long, ruler-straight colour columns
    // regardless of the artwork. A bounded two-dimensional displacement
    // bends the *precomputed* colour field, not the sharp photograph.
    // It is exactly zero at the cover seam and bottom, so neither boundary
    // acquires a new mismatch. No frame-clock, GPU blur or allocations.
    val envelope = sin(PI.toFloat() * progress).let { it * it }
    // A broad, elliptical colour-cloud drift rather than a tiny pixel wiggle.
    // The original 5.5% warp vanished into the horizontal Gaussian blur;
    // this low-frequency 13% displacement remains visible after smoothing.
    val flow = sin(2f * PI.toFloat() *
        (pageY * 1.15f + pageX * 0.25f + 0.21f))
    val bend = 0.13f * envelope * flow
    return (0.5f + (pageX - 0.5f) * widthScale + bend).coerceIn(0f, 1f)
}

/**
 * Diffuse the original coarse colour field through the continuation (not the photograph).
 * The previous source Y stayed pinned at 0.82 over a large region, forming
 * a perfectly horizontal flat band. Both halves now join at 0.82 without
 * any clamped plateau, then diffuse deeper into the picture.
 */
internal fun capsuleImmersiveBackdropSourceY(
    pageX: Float, pageY: Float, stageFraction: Float,
): Float {
    val stage = stageFraction.coerceIn(0.35f, 0.75f)
    if (pageY <= stage) {
        return ((pageY / stage).coerceIn(0f, 1f) * IMMERSIVE_VISIBLE_SAMPLE_END)
    }
    val progress = ((pageY - stage) / (1f - stage)).coerceIn(0f, 1f)
    val envelope = sin(PI.toFloat() * progress).let { it * it }
    val curved = 0.045f * envelope * cos(
        2f * PI.toFloat() * (pageX * 0.93f + pageY * 0.43f)
    )
    return (IMMERSIVE_VISIBLE_SAMPLE_END - progress * 0.43f + curved)
        .coerceIn(0f, IMMERSIVE_VISIBLE_SAMPLE_END)
}

/**
 * Keep the generated, blurred continuation horizontally aligned with the actual
 * centre-cropped photo at the seam. The old implementation instantaneously
 * narrowed the sample to stageFraction at pageY == stageFraction, introducing
 * an image-dependent horizontal jump (visible as a stripe on busy covers).
 *
 * Ease the narrowing ONLY below the artwork boundary. The sharp cover and
 * sampled source colour are untouched; no extra GPU layer or frame loop.
 */
private fun solidImmersiveBackdropSourceX(
    pageX: Float,
    pageY: Float,
    stageFraction: Float,
): Float {
    val stage = stageFraction.coerceIn(0.35f, 0.75f)
    val progress = ((pageY - stage) / (1f - stage)).coerceIn(0f, 1f)
    val eased = progress * progress * (3f - 2f * progress)
    val widthScale = 1f - (1f - maxOf(stage, 0.78f)) * eased
    // The old affine X map created long, ruler-straight colour columns
    // regardless of the artwork. A bounded two-dimensional displacement
    // bends the *precomputed* colour field, not the sharp photograph.
    // It is exactly zero at the cover seam. Below it the field keeps
    // broad lateral color regions; no frame-clock or GPU blur.
    val envelope = immersiveSmootherStep(0f, 0.55f, progress)
    // A broad, elliptical colour-cloud drift rather than a tiny pixel wiggle.
    // The original 5.5% warp vanished into the horizontal Gaussian blur;
    // this low-frequency 13% displacement remains visible after smoothing.
    val flow = sin(2f * PI.toFloat() *
        (pageY * 1.15f + pageX * 0.25f + 0.21f))
    val crossFlow = cos(2f * PI.toFloat() * (pageY * 0.68f - pageX * 0.36f + 0.13f))
    // Maintain a gentle off-centre drift all the way down instead of
    // returning to a symmetrical central column at the bottom.
    val bend = envelope * (0.13f * flow + 0.035f * crossFlow) -
        0.045f * immersiveSmootherStep(0.62f, 1f, progress)
    return (0.5f + (pageX - 0.5f) * widthScale + bend).coerceIn(0f, 1f)
}

/**
 * Extend the lower colour field without reflecting the photograph.
 * Sample a narrow band of the actual edge with a bounded spatial variation;
 * never sweep back through the face or other upper artwork content.
 */
private fun solidImmersiveBackdropSourceY(
    pageX: Float, pageY: Float, stageFraction: Float,
): Float {
    val stage = stageFraction.coerceIn(0.35f, 0.75f)
    if (pageY <= stage) {
        return ((pageY / stage).coerceIn(0f, 1f) * IMMERSIVE_VISIBLE_SAMPLE_END)
    }
    val progress = ((pageY - stage) / (1f - stage)).coerceIn(0f, 1f)
    val envelope = sin(PI.toFloat() * progress).let { it * it }
    val spread = 0.065f * envelope * (0.55f + 0.45f * cos(
        2f * PI.toFloat() * (pageX * 0.93f + pageY * 0.43f)
    ))
    return (IMMERSIVE_VISIBLE_SAMPLE_END - spread)
        .coerceIn(0f, IMMERSIVE_VISIBLE_SAMPLE_END)
}

// Ordered sub-LSB dithering is baked into the texture once. A shared
// RGB offset preserves hue; no animated grain or shader is needed.
private val immersiveDither4x4 = intArrayOf(
    0, 8, 2, 10,
    12, 4, 14, 6,
    3, 11, 1, 9,
    15, 7, 13, 5,
)

internal fun immersiveGradientDither(x: Int, y: Int): Float =
    (immersiveDither4x4[(y and 3) * 4 + (x and 3)] + 0.5f) / 16f - 0.5f

/** Round the original exposure curve's two slope changes within a narrow window. */
internal fun immersiveLegacyScrim(y: Float): Float {
    val p = y.coerceIn(0f, 1f)
    val a = 0.03f / 0.38f
    val b = 0.11f / 0.30f
    val c = 0.26f / 0.32f
    fun roundedHinge(edge: Float): Float {
        val radius = 0.025f
        val t = p - edge
        if (t <= -radius) return 0f
        if (t >= radius) return t
        return (t + radius) * (t + radius) / (4f * radius)
    }
    return a * p + (b - a) * roundedHinge(0.38f) +
        (c - b) * roundedHinge(0.68f)
}

/**
 * Matte glass is a local optical tone response, not a grey translucent sheet.
 * Gentle diffusion lowers chromatic contrast and lifts midtones without
 * adding light to black or shifting a neutral cover towards an artificial hue.
 * All of it is baked into the existing backdrop texture.
 */
internal fun immersiveMatteChannel(channel: Float, luminance: Float, strength: Float): Float {
    val s = strength.coerceIn(0f, 1f)
    val diffuse = channel + (luminance - channel) * (0.055f * s)
    return (diffuse + 0.10f * s * diffuse * (1f - diffuse)).coerceIn(0f, 1f)
}

/**
 * A subtle coloured glass reflection baked into the diffuse field. A single
 * RGB gain preserves hue; black has no emitted light and bright colours have
 * limited headroom. The solid-ground path remains horizontally uniform.
 */
internal fun immersiveGlossGain(luminance: Float, peak: Float, strength: Float): Float {
    val l = luminance.coerceIn(0f, 1f)
    val headroom = 1f - peak.coerceIn(0f, 1f)
    return 1f + 0.15f * strength.coerceIn(0f, 1f) * (4f * l * (1f - l)) * headroom
}

/** Broad, feathered reflection with no visible contour or stripe. */
internal fun immersiveGlossSheen(pageX: Float, pageY: Float, stage: Float): Float {
    val x = (pageX - 0.38f) / 0.82f
    val y = (pageY - (stage + 0.10f)) / 0.42f
    val lobe = (1f - x * x - y * y).coerceIn(0f, 1f)
    return lobe * lobe
}

/** Full photographic continuation, baked once on a worker. */
internal fun capsuleImmersiveImageBackdropBitmap(field: CapsuleColorField, stageFraction: Float): ImageBitmap {
    val stage = stageFraction.coerceIn(0.35f, 0.75f)
    val raw = FloatArray(PAGE_COLUMNS * PAGE_ROWS * 3)
    val ground = capsuleImmersiveDominantGround(field)
    // Preserve the established solid-sleeve path exactly: neither white
    // paper nor black studio backgrounds should acquire a ghost of a subject.
    val frost = if (ground == null) FloatArray(raw.size) else null
    fun sample(x: Float, y: Float): Color {
        val px = (x * field.width - 0.5f).coerceIn(0f, field.width - 1f)
        val py = (y * field.height - 0.5f).coerceIn(0f, field.height - 1f)
        val x0 = px.toInt(); val y0 = py.toInt(); val fx = px - x0; val fy = py - y0
        return androidx.compose.ui.graphics.lerp(
            androidx.compose.ui.graphics.lerp(field.cell(x0, y0), field.cell(x0 + 1, y0), fx),
            androidx.compose.ui.graphics.lerp(field.cell(x0, y0 + 1), field.cell(x0 + 1, y0 + 1), fx), fy)
    }
    // Metrolist's useful visual idea is progressive photographic diffusion.
    // Unlike its reflected bleed, our continuation has no reversed Y mapping:
    // lower crop colours feed broad, curved gradient lobes, not another photo.
    // Preserve the cleaned surround extraction for black/white and solid sleeves.
    for (y in 0 until PAGE_ROWS) for (x in 0 until PAGE_COLUMNS) {
        val pageY = (y + 0.5f) / PAGE_ROWS
        val pageX = (x + 0.5f) / PAGE_COLUMNS
        val progress = immersiveSmootherStep(stage * 0.70f, 1f, pageY)
        val flow = sin(2f * PI.toFloat() * (pageY * 1.12f + pageX * 0.38f + 0.16f))
        val cross = cos(2f * PI.toFloat() * (pageY * 0.61f - pageX * 0.27f))
        val center = (pageX + progress * (0.10f * flow + 0.025f * cross))
            .coerceIn(0f, 1f)
        // Fixed lower-crop neighbourhood: no return to upper subjects/logos.
        // Grow the lateral footprint with depth, while retaining left/right hue.
        val spread = 0.045f + 0.11f * progress
        val near = sample(center, 0.94f)
        val middle = sample(center - spread, 0.80f)
        val far = sample(center + spread, 0.69f)
        val tail = androidx.compose.ui.graphics.lerp(
            near, androidx.compose.ui.graphics.lerp(middle, far, 0.5f),
            0.28f + 0.32f * progress,
        )
        // The extraction grid ends at 82% of the real crop; account for that
        // when aligning the diffuse underlay to the actual sharp photograph.
        val photo = sample(pageX,
            (pageY / stage / IMMERSIVE_VISIBLE_SAMPLE_END).coerceIn(0f, 1f))
        val color = androidx.compose.ui.graphics.lerp(
            photo, tail, immersiveSmootherStep(stage * 0.70f, stage, pageY),
        )
        val i = (y * PAGE_COLUMNS + x) * 3
        raw[i] = color.red; raw[i + 1] = color.green; raw[i + 2] = color.blue
        if (frost != null) {
            // Extend only the cleaned lower crop. The bounded, curved
            // projection changes in both axes, so there are no repeated
            // scanlines or recognisable upside-down duplicate photographs.
            // Near the contact it shares the exact colour of the photo map.
            val depth = ((pageY - stage) / (1f - stage)).coerceIn(0f, 1f)
            val drift = sin(PI.toFloat() * depth)
            val xSource = center + 0.075f * drift *
                sin(2f * PI.toFloat() * (pageX * 0.65f + depth * 0.52f))
            val ySource = 0.96f - 0.23f * depth + 0.035f * drift * cross
            val local = sample(xSource, ySource.coerceIn(0.68f, 0.98f))
            val contact = androidx.compose.ui.graphics.lerp(
                photo, local, immersiveSmootherStep(stage * 0.76f, stage, pageY),
            )
            frost[i] = contact.red
            frost[i + 1] = contact.green
            frost[i + 2] = contact.blue
        }
    }
    val horizontal = FloatArray(raw.size)
    val blurred = FloatArray(raw.size)
    val verticalWeights = if (ground == null) legacyBackdropVerticalWeights else backdropVerticalWeights
    for (y in 0 until PAGE_ROWS) for (x in 0 until PAGE_COLUMNS) for (sx in 0 until PAGE_COLUMNS) {
        val weight = backdropHorizontalWeights[x * PAGE_COLUMNS + sx]
        for (c in 0..2) horizontal[(y * PAGE_COLUMNS + x) * 3 + c] += raw[(y * PAGE_COLUMNS + sx) * 3 + c] * weight
    }
    for (y in 0 until PAGE_ROWS) for (x in 0 until PAGE_COLUMNS) for (sy in 0 until PAGE_ROWS) {
        val weight = verticalWeights[y * PAGE_ROWS + sy]
        for (c in 0..2) blurred[(y * PAGE_COLUMNS + x) * 3 + c] += horizontal[(sy * PAGE_COLUMNS + x) * 3 + c] * weight
    }
    if (frost != null) {
        // Reuse the two existing scratch buffers. Blend the intermediate
        // optical scale into the broad diffusion BEFORE spline reconstruction,
        // tone response and dithering. Only one immutable texture is rendered.
        horizontal.fill(0f)
        raw.fill(0f)
        for (y in 0 until PAGE_ROWS) for (x in 0 until PAGE_COLUMNS) for (sx in 0 until PAGE_COLUMNS) {
            val weight = frostDetailHorizontalWeights[x * PAGE_COLUMNS + sx]
            for (c in 0..2) horizontal[(y * PAGE_COLUMNS + x) * 3 + c] +=
                frost[(y * PAGE_COLUMNS + sx) * 3 + c] * weight
        }
        for (y in 0 until PAGE_ROWS) for (x in 0 until PAGE_COLUMNS) for (sy in 0 until PAGE_ROWS) {
            val weight = frostDetailVerticalWeights[y * PAGE_ROWS + sy]
            for (c in 0..2) raw[(y * PAGE_COLUMNS + x) * 3 + c] +=
                horizontal[(sy * PAGE_COLUMNS + x) * 3 + c] * weight
        }
        for (y in 0 until PAGE_ROWS) {
            val weight = immersiveFrostDetailWeight((y + 0.5f) / PAGE_ROWS, stage)
            for (i in y * PAGE_COLUMNS * 3 until (y + 1) * PAGE_COLUMNS * 3) {
                blurred[i] += (raw[i] - blurred[i]) * weight
            }
        }
    }
    // Resolve a confidently detected solid surround AFTER spatial diffusion.
    // Otherwise the vertical convolution pulls the foreground's blue/brown
    // pixels back into the controls floor, creating a second horizontal band.
    val groundChannels = ground?.let { floatArrayOf(it.red, it.green, it.blue) }
    // Separable cubic reconstruction: cache horizontal interpolation once
    // per low-resolution row, instead of 16 products for every output pixel.
    val reconstructed = FloatArray(PAINT_WIDTH * PAGE_ROWS * 3)
    for (y in 0 until PAGE_ROWS) for (x in 0 until PAINT_WIDTH) {
        val dst = (y * PAINT_WIDTH + x) * 3
        for (dx in 0..3) {
            val sx = backdropSplineX.indices[x * 4 + dx]
            val w = backdropSplineX.weights[x * 4 + dx]
            val src = (y * PAGE_COLUMNS + sx) * 3
            for (c in 0..2) reconstructed[dst + c] += blurred[src + c] * w
        }
    }
    val pixels = IntArray(PAINT_WIDTH * PAINT_HEIGHT)
    for (y in 0 until PAINT_HEIGHT) {
        val pageY = (y + 0.5f) / PAINT_HEIGHT
        // Preserve the old darkness at the top, middle and bottom, but
        // eliminate changes of slope at hard-coded horizontal boundaries.
        val scrim = if (ground != null) 0.40f * Math.pow(pageY.toDouble(), 2.7).toFloat()
        else immersiveLegacyScrim(pageY)
        val groundMix = if (groundChannels != null)
            immersiveSmootherStep(stage * 0.72f, stage * 0.98f, pageY)
        else 0f
        // Keep the original contact area. The matte response only appears
        // inside the existing photo dissolve and remains stable below it.
        val matte = immersiveSmootherStep(stage * 0.76f, stage, pageY)
        for (x in 0 until PAINT_WIDTH) {
            if (groundChannels != null && groundMix >= 1f) {
                val luma = 0.2126f * groundChannels[0] + 0.7152f * groundChannels[1] +
                    0.0722f * groundChannels[2]
                val gain = immersiveGlossGain(luma, groundChannels.maxOrNull() ?: 0f, matte * 0.55f)
                fun channel(c: Int) = (immersiveMatteChannel(groundChannels[c], luma, matte) *
                    gain * (1f - scrim) * 255f + 0.5f).toInt().coerceIn(0, 255)
                pixels[y * PAINT_WIDTH + x] = 0xFF000000.toInt() or
                    (channel(0) shl 16) or (channel(1) shl 8) or channel(2)
                continue
            }
            var pixel = -0x1000000
            val dither = if (groundChannels == null) immersiveGradientDither(x, y) else 0f
            fun reconstructedChannel(c: Int): Float {
                var value = 0f
                for (dy in 0..3) {
                    val sy = backdropSplineY.indices[y * 4 + dy]
                    value += reconstructed[(sy * PAINT_WIDTH + x) * 3 + c] *
                        backdropSplineY.weights[y * 4 + dy]
                }
                return if (groundChannels != null)
                    value + (groundChannels[c] - value) * groundMix else value
            }
            val r = reconstructedChannel(0)
            val g = reconstructedChannel(1)
            val b = reconstructedChannel(2)
            val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
            val sheen = immersiveGlossSheen((x + 0.5f) / PAINT_WIDTH, pageY, stage)
            // Fade into the uniform solid-ground finish before its exact
            // boundary, so a solid sleeve cannot develop a lateral stripe.
            val glossStrength = matte * (sheen * (1f - groundMix) + 0.55f * groundMix)
            val gain = immersiveGlossGain(luma, maxOf(r, g, b), glossStrength)
            fun channel(value: Float) = (immersiveMatteChannel(value, luma, matte) *
                gain * (1f - scrim) * 255f + 0.5f + dither).toInt().coerceIn(0, 255)
            pixel = pixel or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
            pixels[y * PAINT_WIDTH + x] = pixel
        }
    }
    return Bitmap.createBitmap(pixels, PAINT_WIDTH, PAINT_HEIGHT, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/**
 * A second, text-only diffusion of the player's prepared photographic matte.
 * Three separable box passes on a tiny RGB texture approximate a Gaussian.
 * Called off the UI thread. No live full-screen blur or retained source copy.
 */
internal fun capsuleLyricsSoftMatte(source: ImageBitmap): ImageBitmap {
    val w = 48
    val h = 96
    val original = source.asAndroidBitmap()
    val scaled = Bitmap.createScaledBitmap(original, w, h, true)
    val pixels = IntArray(w * h)
    try {
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
    } finally {
        if (scaled !== original) scaled.recycle()
    }
    val scratch = IntArray(pixels.size)
    fun pass(input: IntArray, output: IntArray, horizontal: Boolean, radius: Int) {
        val length = if (horizontal) w else h
        val lines = if (horizontal) h else w
        val stride = if (horizontal) 1 else w
        val divisor = radius * 2 + 1
        for (line in 0 until lines) {
            val base = if (horizontal) line * w else line
            fun sample(pos: Int) = input[base + pos.coerceIn(0, length - 1) * stride]
            var red = 0; var green = 0; var blue = 0
            for (j in -radius..radius) {
                val pixel = sample(j)
                red += pixel ushr 16 and 255
                green += pixel ushr 8 and 255
                blue += pixel and 255
            }
            for (j in 0 until length) {
                output[base + j * stride] = 0xFF000000.toInt() or
                    ((red / divisor) shl 16) or ((green / divisor) shl 8) or (blue / divisor)
                val remove = sample(j - radius)
                val add = sample(j + radius + 1)
                red += (add ushr 16 and 255) - (remove ushr 16 and 255)
                green += (add ushr 8 and 255) - (remove ushr 8 and 255)
                blue += (add and 255) - (remove and 255)
            }
        }
    }
    repeat(3) {
        pass(pixels, scratch, true, 5)
        pass(scratch, pixels, false, 8)
    }
    return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
}
