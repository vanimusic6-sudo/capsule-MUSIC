/*
 * Capsule MUSIC — release lyrics search flow.
 * GPL-3.0. One modal window, three coordinated pages and stable result identity.
 */
package com.nikhil.yt.ui.menu

import androidx.compose.ui.text.style.TextAlign
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.layout.SubcomposeLayout
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.window.DialogProperties
import com.nikhil.yt.R
import com.nikhil.yt.constants.LyricsProviderOrder
import com.nikhil.yt.lyrics.LyricsResult
import com.nikhil.yt.lyrics.LyricsSyncQuality
import com.nikhil.yt.lyrics.lyricsSyncQuality
import com.nikhil.yt.lyrics.LyricsUtils.isTtml
import com.nikhil.yt.lyrics.LyricsUtils.parseLyrics
import com.nikhil.yt.lyrics.LyricsUtils.parseTtml
import com.nikhil.yt.ui.component.CapsuleSoftSwitch
import com.nikhil.yt.ui.component.VeluneLoader
import com.nikhil.yt.ui.component.capsulePressClickable
import com.nikhil.yt.ui.motion.CapsuleMotionDialog
import com.nikhil.yt.ui.motion.CapsuleStandardEasing
import com.nikhil.yt.ui.motion.LocalCapsuleModalClosing
import com.nikhil.yt.ui.motion.capsuleDialogEntrance
import com.nikhil.yt.ui.player.CapsuleLightPanelShape
import com.nikhil.yt.ui.utils.rememberCapsuleFlingBehavior
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun lyricsSearchSourceTitle(id: String?): String? = when (id) {
    null -> null
    LyricsProviderOrder.BETTER_LYRICS_PORTATO -> "BL Portato · QQ"
    LyricsProviderOrder.BETTER_LYRICS -> "Better Lyrics"
    LyricsProviderOrder.LRCLIB -> "LRCLIB"
    LyricsProviderOrder.YOUTUBE_SYNCED -> "YouTube Sync"
    LyricsProviderOrder.KUGOU -> "KuGou"
    LyricsProviderOrder.BINIMUM -> "BiniLyrics"
    LyricsProviderOrder.YOULYPLUS -> "YouLyPlus"
    LyricsProviderOrder.PAXSENIX_APPLE_MUSIC -> "Paxsenix · Apple Music"
    LyricsProviderOrder.PAXSENIX_SPOTIFY -> "Paxsenix · Spotify"
    LyricsProviderOrder.PAXSENIX -> "Paxsenix · Musixmatch"
    LyricsProviderOrder.YOUTUBE -> "YouTube Plain"
    else -> null
}

@Composable
private fun lyricsSourceLabel(id: String?): String =
    lyricsSearchSourceTitle(id) ?: stringResource(R.string.capsule_lyrics_all_sources)

private enum class LyricsSearchPage { FORM, SOURCES, RESULTS }

// Local row motion only; the dialog keeps its original body-only transition.
private val LyricsSearchPageEasing = CubicBezierEasing(0.24f, 0.12f, 0.26f, 1f)
private const val LyricsSearchPageMotionMs = 280

@Composable
internal fun CapsuleLyricsSearchDialog(
    titleField: TextFieldValue,
    onTitleChange: (TextFieldValue) -> Unit,
    artistField: TextFieldValue,
    onArtistChange: (TextFieldValue) -> Unit,
    sourceId: String?,
    onSourceChange: (String?) -> Unit,
    syncedOnly: Boolean,
    onSyncedOnlyChange: (Boolean) -> Unit,
    showingResults: Boolean,
    results: List<LyricsResult>,
    isLoading: Boolean,
    isNetworkAvailable: Boolean,
    searchFailed: Boolean,
    onReturnToForm: () -> Unit,
    onApply: (LyricsResult) -> Unit,
    onDismiss: () -> Unit,
    onSearch: () -> Unit,
    onWebSearch: () -> Unit,
) {
    var showSources by remember { mutableStateOf(false) }
    val page = when {
        showingResults -> LyricsSearchPage.RESULTS
        showSources -> LyricsSearchPage.SOURCES
        else -> LyricsSearchPage.FORM
    }
    val ink = MaterialTheme.colorScheme.onSurface
    val canSearch = titleField.text.isNotBlank() && artistField.text.isNotBlank()

    CapsuleMotionDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = false),
    ) { close ->
        val closing = LocalCapsuleModalClosing.current
        val focus = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        val goBack: () -> Unit = {
            if (!closing) when (page) {
                LyricsSearchPage.FORM -> close(onDismiss)
                LyricsSearchPage.SOURCES -> showSources = false
                LyricsSearchPage.RESULTS -> onReturnToForm()
            }
        }
        val submit: () -> Unit = {
            if (!closing && canSearch && !isLoading) {
                focus.clearFocus()
                keyboard?.hide()
                onSearch()
            }
        }
        BackHandler(enabled = true, onBack = goBack)
        BoxWithConstraints(
            Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)
                .imePadding().navigationBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            val available = maxHeight
            Surface(
                modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth().heightIn(max = available)
                    .capsuleDialogEntrance(),
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
            ) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                    // Fixed, non-overlapping slots for navigation, title and close.
                    // The text never slides under a button, even on a narrow phone.
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(48.dp), contentAlignment = Alignment.Center) {
                            androidx.compose.animation.AnimatedVisibility(page != LyricsSearchPage.FORM,
                                enter = fadeIn(tween(150)), exit = fadeOut(tween(100))) {
                                IconButton(onClick = goBack, enabled = page != LyricsSearchPage.FORM && !closing) {
                                    Icon(painterResource(R.drawable.arrow_back), stringResource(R.string.back))
                                }
                            }
                        }
                        // Optical roll inside a fixed title slot. Only the edge
                        // of the slot attenuates ink; the departing glyphs
                        // gently defocus and dim at the end of their travel.
                        Box(Modifier.weight(1f).heightIn(min = 48.dp).clipToBounds()
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithCache {
                                val feather = Brush.verticalGradient(
                                    0f to Color.Transparent, 0.10f to Color.Black,
                                    0.90f to Color.Black, 1f to Color.Transparent,
                                )
                                onDrawWithContent {
                                    drawContent()
                                    drawRect(feather, blendMode = BlendMode.DstIn)
                                }
                            }, contentAlignment = Alignment.Center) {
                        AnimatedContent(
                            targetState = page,
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                            transitionSpec = {
                                val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                                slideInVertically(tween(LyricsSearchPageMotionMs, easing = LyricsSearchPageEasing)) { direction * it / 3 }
                                    .togetherWith(slideOutVertically(tween(LyricsSearchPageMotionMs, easing = LyricsSearchPageEasing)) { -direction * it / 3 })
                                    .using(null)
                            },
                            label = "lyricsSearchTitle",
                        ) { target ->
                            val opticalProgress by transition.animateFloat(
                                transitionSpec = { tween(LyricsSearchPageMotionMs, easing = LyricsSearchPageEasing) },
                                label = "lyricsSearchTitleOptics",
                            ) { state -> if (state == EnterExitState.Visible) 0f else 1f }
                            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                contentAlignment = Alignment.Center) {
                            Text(
                                stringResource(when (target) {
                                    LyricsSearchPage.FORM -> R.string.search_lyrics
                                    LyricsSearchPage.SOURCES -> R.string.capsule_lyrics_sources
                                    LyricsSearchPage.RESULTS -> R.string.capsule_lyrics_results
                                }),
                                modifier = Modifier.fillMaxWidth().graphicsLayer {
                                    val progress = opticalProgress.coerceIn(0f, 1f)
                                    // Complementary ink weights maintain a readable
                                    // title through the handoff; short travel avoids
                                    // the empty middle of the previous full-height roll.
                                    val eased = progress * progress * (3f - 2f * progress)
                                    alpha = 1f - eased
                                    val radius = (6.5f * progress * progress).dp.toPx()
                                    renderEffect = if (android.os.Build.VERSION.SDK_INT >= 31 && radius >= 0.5f)
                                        BlurEffect(radius, radius, TileMode.Clamp) else null
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                            }
                        }
                        }
                        IconButton(onClick = { close(onDismiss) }, enabled = !closing) {
                            Icon(painterResource(R.drawable.close), stringResource(R.string.cancel_button))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    AnimatedContent(
                        targetState = page,
                        modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
                        transitionSpec = {
                            fadeIn(tween(LyricsSearchPageMotionMs, easing = LyricsSearchPageEasing))
                                .togetherWith(fadeOut(tween(190, easing = LyricsSearchPageEasing)))
                                .using(SizeTransform(clip = true) { _, _ ->
                                    tween(LyricsSearchPageMotionMs, easing = LyricsSearchPageEasing)
                                })
                        },
                        label = "lyricsSearchPage",
                    ) { target ->
                        val pageInteractive = target == page && !closing
                        when (target) {
                            LyricsSearchPage.FORM -> Column(
                                Modifier.fillMaxWidth().verticalScroll(rememberScrollState(),
                                    flingBehavior = rememberCapsuleFlingBehavior(), overscrollEffect = null),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                SearchLyricsField(titleField, onTitleChange, stringResource(R.string.song_title),
                                    ImeAction.Next, enabled = pageInteractive)
                                SearchLyricsField(artistField, onArtistChange, stringResource(R.string.song_artists),
                                    ImeAction.Search, enabled = pageInteractive, onSubmit = submit)
                                Row(
                                    Modifier.fillMaxWidth().clip(CapsuleLightPanelShape)
                                        .background(ink.copy(alpha = 0.045f))
                                        .border(1.dp, ink.copy(alpha = 0.12f), CapsuleLightPanelShape)
                                        .capsulePressClickable(enabled = pageInteractive, inset = 0.dp, radius = 18.dp) {
                                            focus.clearFocus()
                                            keyboard?.hide()
                                            showSources = true
                                        }.padding(horizontal = 14.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(stringResource(R.string.capsule_lyrics_sources),
                                            color = ink.copy(alpha = 0.65f), style = MaterialTheme.typography.labelMedium)
                                        Text(lyricsSourceLabel(sourceId),
                                            fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Icon(painterResource(R.drawable.expand_more), null, Modifier.size(22.dp))
                                }
                                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text(stringResource(R.string.capsule_lyrics_synced_only),
                                        Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                    CapsuleSoftSwitch(checked = syncedOnly, onCheckedChange = onSyncedOnlyChange,
                                        isEnabled = pageInteractive)
                                }
                            }
                            LyricsSearchPage.SOURCES -> Column(
                                Modifier.fillMaxWidth().verticalScroll(rememberScrollState(),
                                    flingBehavior = rememberCapsuleFlingBehavior(), overscrollEffect = null),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                (listOf<String?>(null) + LyricsProviderOrder.supportedProviders).forEach { id ->
                                    val chosen = id == sourceId
                                    Row(Modifier.fillMaxWidth().clip(CapsuleLightPanelShape)
                                        .background(ink.copy(alpha = if (chosen) 0.085f else 0.025f))
                                        .selectable(selected = chosen, enabled = pageInteractive, role = Role.RadioButton,
                                            interactionSource = remember { MutableInteractionSource() }, indication = null,
                                            onClick = {
                                                onSourceChange(id)
                                                showSources = false
                                            }).heightIn(min = 48.dp).padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        Text(lyricsSourceLabel(id), Modifier.weight(1f),
                                            fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                                            androidx.compose.animation.AnimatedVisibility(chosen, enter = fadeIn(tween(150)), exit = fadeOut(tween(100))) {
                                                Icon(painterResource(R.drawable.check), null, Modifier.size(20.dp), tint = ink)
                                            }
                                        }
                                    }
                                }
                            }
                            LyricsSearchPage.RESULTS -> {
                                var expandedIndex by remember(results.firstOrNull()) { mutableStateOf(-1) }
                                val listState = rememberLazyListState()
                                // A fixed, bounded viewport prevents incoming provider results,
                                // loading state and expanded rows from resizing the dialog.
                                LazyColumn(
                                    Modifier.fillMaxWidth().height((available - 166.dp).coerceIn(0.dp, 360.dp)),
                                    state = listState,
                                    verticalArrangement = Arrangement.spacedBy(7.dp),
                                    flingBehavior = rememberCapsuleFlingBehavior(), overscrollEffect = null,
                                ) {
                                    itemsIndexed(results, key = { index, entry -> "${index}:${entry.providerName}" }) { index, entry ->
                                        LyricsResultRow(
                                            result = entry, enabled = pageInteractive,
                                            expanded = expandedIndex == index,
                                            onExpand = { expandedIndex = if (expandedIndex == index) -1 else index },
                                            onApply = { close { onApply(entry) } },
                                        )
                                    }
                                    if (isLoading) item(key = "loading") {
                                        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                            contentAlignment = Alignment.Center) {
                                            VeluneLoader()
                                        }
                                    }
                                    if (!isLoading && results.isEmpty()) item(key = "empty") {
                                        Column(Modifier.fillMaxWidth().padding(vertical = 24.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(stringResource(when {
                                                !isNetworkAvailable -> R.string.error_no_internet
                                                searchFailed -> R.string.capsule_lyrics_search_failed
                                                else -> R.string.lyrics_not_found
                                            }), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                                            TextButton(onClick = submit, enabled = pageInteractive && isNetworkAvailable) {
                                                Text(stringResource(R.string.retry), color = ink)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    // Only ink fades in this reserved footer, never its horizontal position.
                    Crossfade(targetState = page,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clipToBounds(),
                        animationSpec = tween(150, easing = LyricsSearchPageEasing),
                        label = "lyricsSearchActions",
                    ) { target ->
                        if (target == LyricsSearchPage.FORM) {
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(onClick = { close(onWebSearch) }, enabled = target == page && !closing,
                                    modifier = Modifier.weight(1f)) {
                                    Text(stringResource(R.string.search_online), color = ink,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                Button(onClick = submit, enabled = canSearch && !isLoading && target == page && !closing,
                                    shape = CapsuleLightPanelShape, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = ink.copy(alpha = 0.13f),
                                        contentColor = ink, disabledContainerColor = ink.copy(alpha = 0.045f),
                                        disabledContentColor = ink.copy(alpha = 0.38f))) {
                                    Text(stringResource(R.string.search), maxLines = 1)
                                }
                            }
                        } else {
                            TextButton(onClick = goBack, enabled = target == page && !closing,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                Text(stringResource(R.string.back), color = ink)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchLyricsField(
    value: TextFieldValue,
    onChange: (TextFieldValue) -> Unit,
    label: String,
    imeAction: ImeAction,
    enabled: Boolean,
    onSubmit: (() -> Unit)? = null,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    OutlinedTextField(
        value = value, onValueChange = onChange, enabled = enabled, singleLine = true,
        label = { Text(label) }, modifier = Modifier.fillMaxWidth(),
        shape = CapsuleLightPanelShape,
        keyboardOptions = KeyboardOptions(imeAction = imeAction),
        keyboardActions = if (onSubmit == null) KeyboardActions.Default
            else KeyboardActions(onSearch = { onSubmit() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = ink.copy(alpha = 0.045f), unfocusedContainerColor = ink.copy(alpha = 0.045f),
            focusedBorderColor = ink.copy(alpha = 0.32f), unfocusedBorderColor = ink.copy(alpha = 0.12f),
            cursorColor = ink, focusedLabelColor = ink,
        ),
        trailingIcon = {
            AnimatedVisibility(value.text.isNotEmpty(), enter = fadeIn(tween(130)), exit = fadeOut(tween(90))) {
                IconButton(onClick = { onChange(TextFieldValue("")) }, enabled = enabled) {
                    Icon(painterResource(R.drawable.close), stringResource(R.string.clear))
                }
            }
        },
    )
}

@Composable
private fun LyricsResultRow(
    result: LyricsResult,
    enabled: Boolean,
    expanded: Boolean,
    onExpand: () -> Unit,
    onApply: () -> Unit,
) {
    // Keep the compact text-first layout and its tap-to-apply behavior.
    // Only this row animates its height; the surrounding list stays fixed.
    val ink = MaterialTheme.colorScheme.onSurface
    // One shared progress controls both the actual text viewport and chevron.
    // Reversing a tap preserves the spring's current position and velocity.
    val expansion = animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 180f, visibilityThreshold = 0.001f),
        label = "lyricsResultExpansion",
    )
    val preview by produceState<String?>(null, result.lyrics) {
        value = null
        value = withContext(Dispatchers.Default) {
            val raw = result.lyrics
            try {
                when {
                    raw.length > 256_000 -> ""
                    isTtml(raw) -> parseTtml(raw).asSequence().map { it.text }.take(100).joinToString("\n")
                    lyricsSyncQuality(raw) != LyricsSyncQuality.PLAIN ->
                        parseLyrics(raw).asSequence().map { it.text }.take(100).joinToString("\n")
                    else -> raw
                }.trim().take(16_000)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                ""
            }
        }
    }
    val synced = remember(result.lyrics) {
        val raw = result.lyrics
        raw.length <= 256_000 && (isTtml(raw) || raw.startsWith("["))
    }
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(CapsuleLightPanelShape)
            .background(ink.copy(alpha = 0.045f))
            .border(1.dp, ink.copy(alpha = 0.10f), CapsuleLightPanelShape)
            .clickable(enabled = enabled, onClick = onApply)
            // The text viewport owns the animation, not a second outer
            // height animation. The card follows its actual measured height.
            .padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            // Provider and sync badge are anchored at the top just like the
            // chevron. Expanding text must never carry them down the card.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(result.providerName, style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (synced) Icon(painterResource(R.drawable.capsule_soft_sync), null,
                    tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(start = 4.dp).size(18.dp))
            }
            LyricsResultPreview(
                text = preview?.takeIf { it.isNotBlank() } ?: stringResource(
                    if (preview == null) R.string.loading else R.string.capsule_lyrics_preview_unavailable),
                progress = { expansion.value },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        }
        IconButton(onClick = onExpand, enabled = enabled && !preview.isNullOrBlank()) {
            Icon(painterResource(R.drawable.expand_more),
                stringResource(R.string.capsule_lyrics_preview),
                Modifier.graphicsLayer { rotationZ = 180f * expansion.value.coerceIn(0f, 1f) })
        }
    }
}

/** Use actual compact/full measurements, not an estimated two-line height. */
internal fun lyricsResultPreviewHeight(compact: Int, full: Int, progress: Float): Int {
    val start = compact.coerceAtLeast(0)
    val end = full.coerceAtLeast(start)
    return (start + (end - start) * progress.coerceIn(0f, 1f)).roundToInt().coerceIn(start, end)
}

/**
 * Keep the expanded document as the drawing source until the closing
 * animation actually finishes. The compact measurement supplies the exact
 * target height, including wrapped lines, font scaling and ellipsis.
 * Clipping belongs to this viewport, inside the card's bottom padding.
 */
@Composable
internal fun LyricsResultPreview(
    text: String,
    progress: () -> Float,
    modifier: Modifier = Modifier,
) {
    val style = MaterialTheme.typography.bodyMedium
    SubcomposeLayout(modifier.clipToBounds()) { constraints ->
        val childConstraints = constraints.copy(minHeight = 0)
        val compact = subcompose("compact") {
            Text(text = text, style = style, minLines = 2, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
        }.single().measure(childConstraints)
        val fraction = progress().coerceIn(0f, 1f)
        // At rest, do not even compose/measure the long transcript.
        if (fraction == 0f) {
            layout(compact.width, constraints.constrainHeight(compact.height)) {
                compact.placeRelative(0, 0)
            }
        } else {
            val full = subcompose("full") {
                Text(text = text, style = style, minLines = 2, maxLines = 100,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
            }.single().measure(childConstraints)
            val height = constraints.constrainHeight(
                lyricsResultPreviewHeight(compact.height, full.height, fraction),
            )
            layout(full.width, height) {
                // Never replace the full text with a two-line Text while
                // there is still a visible expanded region below it.
                full.placeRelative(0, 0)
            }
        }
    }
}
