/*
 * Velune - by Nikhil
 * Nikhil
 * Licensed Under GPL-3.0
 */



package com.nikhil.yt.ui.screens.settings
import com.nikhil.yt.ui.component.StandardChrome
import com.nikhil.yt.ui.component.capsuleTopBarHairline
import com.nikhil.yt.ui.utils.rememberCapsuleFlingBehavior

import com.nikhil.yt.BuildConfig
import com.nikhil.yt.innertube.CapsuleVideoRequestGuard
import com.nikhil.yt.playback.audio.AudioCdnSessionStats
import com.nikhil.yt.playback.video.CapsuleVideoGuardStore
import android.content.Intent
import android.text.format.DateFormat
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.media3.common.Player
import androidx.navigation.NavController
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.nikhil.yt.LocalPlayerAwareWindowInsets
import com.nikhil.yt.LocalPlayerConnection
import com.nikhil.yt.R
import com.nikhil.yt.constants.DebugLoggingEnabledKey
import com.nikhil.yt.constants.ForceSabrAudioKey
import com.nikhil.yt.ui.component.IconButton
import com.nikhil.yt.ui.component.PreferenceGroupTitle
import com.nikhil.yt.ui.component.SwitchPreference
import com.nikhil.yt.ui.utils.backToMain
import com.nikhil.yt.utils.GlobalLog
import com.nikhil.yt.utils.LogEntry
import com.nikhil.yt.utils.makeTimeString
import com.nikhil.yt.utils.rememberPreference
import kotlin.math.roundToInt
import com.nikhil.yt.ui.motion.CapsuleStandardEasing
import com.nikhil.yt.ui.motion.CapsuleEnterEasing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebugSettings(
    navController: NavController
) {
    val (debugLoggingEnabled, onDebugLoggingEnabledChange) = rememberPreference(
        key = DebugLoggingEnabledKey,
        defaultValue = false
    )

    val (forceSabrAudio, onForceSabrAudioChange) = rememberPreference(
        key = ForceSabrAudioKey,
        defaultValue = false
    )

    val (showDevDebug, onShowDevDebugChange) = rememberPreference(
        key = booleanPreferencesKey("dev_show_discord_debug"),
        defaultValue = false
    )

    val (showNerdStats, onShowNerdStatsChange) = rememberPreference(
        key = booleanPreferencesKey("dev_show_nerd_stats"),
        defaultValue = false
    )

    val (showCodecOnPlayer, onShowCodecOnPlayerChange) = rememberPreference(
        key = booleanPreferencesKey("show_codec_on_player"),
        defaultValue = false
    )

    val playerConnection = LocalPlayerConnection.current

    Scaffold(
        // Draw settings all the way behind the floating player; safe clearance is part of the
        // scroll content instead of cutting the backdrop source off at the viewport edge.
        contentWindowInsets =
            LocalPlayerAwareWindowInsets.current
                .only(WindowInsetsSides.Horizontal),
        topBar = {
            CapsuleSettingsTopBar(navController, stringResource(R.string.experiment_settings))
        }
    ) { innerPadding: PaddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState(), flingBehavior = rememberSettingsFlingBehavior(),
            overscrollEffect = null)
                .padding(bottom = settingsBottomContentPadding()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {

            PreferenceGroupTitle(
                title = stringResource(R.string.experimental_features)
            )

            // Recover an unshared crash report after restarting the app.
            // The crash handler writes it privately before process death.
            val crashContext = LocalContext.current
            val lastCrash = remember { java.io.File(crashContext.filesDir, "capsule-last-crash.txt") }
            if (lastCrash.isFile) {
                FilledTonalButton(
                    onClick = {
                        crashContext.startActivity(
                            Intent(crashContext, com.nikhil.yt.DebugActivity::class.java),
                        )
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                    Text(stringResource(R.string.capsule_last_crash))
                }
            }

            SwitchPreference(
                title = { Text(stringResource(R.string.enable_debug_logging)) },
                icon = { Icon(painterResource(R.drawable.capsule_setting_lab), null) },
                checked = debugLoggingEnabled,
                onCheckedChange = onDebugLoggingEnabledChange
            )

            SwitchPreference(
                title = { Text(stringResource(R.string.show_discord_debug_ui)) },

                icon = { Icon(painterResource(R.drawable.discord), null) },
                checked = showDevDebug,
                onCheckedChange = onShowDevDebugChange
            )

            SwitchPreference(
                title = { Text(stringResource(R.string.show_nerd_stats)) },

                icon = { Icon(painterResource(R.drawable.capsule_setting_lab), null) },
                checked = showNerdStats,
                onCheckedChange = onShowNerdStatsChange
            )

            SwitchPreference(
                title = { Text(stringResource(R.string.display_codec_on_player)) },

                icon = { Icon(painterResource(R.drawable.capsule_setting_wave), null) },
                checked = showCodecOnPlayer,
                onCheckedChange = onShowCodecOnPlayerChange
            )

            SwitchPreference(
                title = { Text(stringResource(R.string.dev_force_sabr_audio)) },
                icon = { Icon(painterResource(R.drawable.capsule_setting_lab), null) },
                checked = forceSabrAudio,
                onCheckedChange = onForceSabrAudioChange
            )

            // All QuickJS diagnostics are explicit local operations, never startup work.
            if (com.nikhil.yt.playback.audio.QuickJsIsolatedProbe.AVAILABLE && debugLoggingEnabled) {
                val context = LocalContext.current
                val scope = rememberCoroutineScope()
                var running by remember { mutableStateOf(false) }
                var finished by remember { mutableStateOf(false) }
                var qualification by remember { mutableStateOf<String?>(null) }
                var shadow by remember { mutableStateOf<String?>(null) }
                var samples by remember { mutableStateOf(listOf(0,0,0,0)) }
                var completedSteps by remember { mutableStateOf(0) }
                var diagnosticJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

                fun launchDiagnostic(mode: Int) {
                    if (running) return
                    running = true
                    finished = false
                    completedSteps = 0
                    shadow = if (mode == 4) "RUNNING" else null
                    samples = listOf(0,0,0,0)
                    qualification = if (mode == 3) "RUNNING" else null
                    diagnosticJob = scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                        try {
                            when (mode) {
                                4 -> shadow = if (playerConnection == null) "NO_AUDIO" else
                                    com.nikhil.yt.playback.audio.QuickJsIsolatedProbe.monitorPrefetch(
                                        context.applicationContext, playerConnection.player,
                                    ) { n, active, ready, failed -> samples = listOf(n,active,ready,failed) }
                                0 -> com.nikhil.yt.playback.audio.QuickJsIsolatedProbe.logSelfTest(context.applicationContext)
                                1 -> com.nikhil.yt.playback.audio.QuickJsIsolatedProbe.logWatchdogRegression(context.applicationContext)
                                2 -> com.nikhil.yt.playback.audio.QuickJsIsolatedProbe.logLifecycleStress(context.applicationContext)
                                3 -> qualification = com.nikhil.yt.playback.audio.QuickJsIsolatedProbe.qualifyCandidate(
                                    context.applicationContext,
                                ) { completedSteps = it }
                            }
                            finished = mode < 3
                        } finally {
                            if (shadow == "RUNNING") shadow = "CANCELLED"
                            if (qualification == "RUNNING") qualification = "CANCELLED"
                            running = false
                        }
                    }
                }

                FilledTonalButton(
                    onClick = { launchDiagnostic(4) },
                    enabled = !running && playerConnection != null,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) { Text(stringResource(R.string.quickjs_prefetch)) }
                Text(
                    text = when (val status = shadow) {
                        null -> stringResource(R.string.quickjs_prefetch_hint)
                        "NO_AUDIO" -> stringResource(R.string.quickjs_no_audio)
                        "CANCELLED" -> stringResource(R.string.quickjs_cancelled)
                        "PASS", "RUNNING", "MISMATCH" -> stringResource(
                            R.string.quickjs_prefetch_stats, samples[0], samples[1], samples[2], samples[3],
                        )
                        else -> stringResource(R.string.quickjs_prefetch_error, status.orEmpty())
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
                FilledTonalButton(
                    onClick = { launchDiagnostic(3) },
                    enabled = !running,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                    Text(stringResource(R.string.quickjs_qualification))
                }
                qualification?.let { status ->
                    Text(
                        text = when (status) {
                            "RUNNING" -> stringResource(R.string.quickjs_progress, completedSteps)
                            "PASS" -> stringResource(R.string.quickjs_passed)
                            "CANCELLED" -> stringResource(R.string.quickjs_cancelled)
                            else -> stringResource(R.string.quickjs_stopped, completedSteps, status)
                        },
                        modifier = Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                FilledTonalButton(
                    onClick = { launchDiagnostic(0) },
                    enabled = !running,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                    Text(stringResource(R.string.quickjs_diagnostic_check))
                }
                FilledTonalButton(
                    onClick = { launchDiagnostic(1) },
                    enabled = !running,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                    Text(stringResource(R.string.quickjs_diagnostic_watchdog))
                }
                FilledTonalButton(
                    onClick = { launchDiagnostic(2) },
                    enabled = !running,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                    Text(stringResource(R.string.quickjs_diagnostic_stress))
                }
                if (running) {
                    FilledTonalButton(
                        onClick = { diagnosticJob?.cancel() },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    ) {
                        Text(stringResource(R.string.quickjs_diagnostic_cancel))
                    }
                }
                if (finished) {
                    Text(
                        stringResource(R.string.quickjs_diagnostic_finished),
                        modifier = Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            VideoTimeoutSettings()

            AnimatedVisibility(
                visible = showDevDebug,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Spacer(modifier = Modifier.height(8.dp))
                    DiscordDebugSection()
                }
            }

            AnimatedVisibility(
                visible = showNerdStats && playerConnection != null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Spacer(modifier = Modifier.height(8.dp))
                    NerdStatsSection(playerConnection = playerConnection)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun VideoTimeoutSettings() {
    val context = LocalContext.current
    val connection = LocalPlayerConnection.current
    val guard by CapsuleVideoGuardStore.state.collectAsState()
    val onScreen = com.nikhil.yt.ui.player.appIsOnScreen()
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(context) { CapsuleVideoGuardStore.initialize(context) }
    LaunchedEffect(guard.blockedUntilMs, onScreen) {
        now = System.currentTimeMillis()
        if (!onScreen) return@LaunchedEffect
        while (guard.blockedUntilMs > now) {
            delay(minOf(60_000L, guard.blockedUntilMs - now))
            now = System.currentTimeMillis()
        }
    }
    val remaining = (guard.blockedUntilMs - now).coerceAtLeast(0L)
    OutlinedCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.video_timeout_title), style = MaterialTheme.typography.titleMedium)
            Text(
                if (remaining > 0L) stringResource(R.string.video_timeout_active, (remaining + 59_999L) / 60_000L)
                else stringResource(R.string.video_timeout_inactive),
                style = MaterialTheme.typography.bodyMedium,
            )
            FilledTonalButton(onClick = {
                val service = connection?.service
                if (service != null) service.resetYouTubeVideoTimeout() else CapsuleVideoGuardStore.reset(context)
                Toast.makeText(context, R.string.video_timeout_reset_done, Toast.LENGTH_SHORT).show()
            }) {
                Text(stringResource(R.string.video_timeout_reset))
            }
        }
    }
}

@Composable
private fun DiscordDebugSection() {
    val lastStartTs: Long? by DiscordPresenceManager.lastRpcStartTimeFlow.collectAsState(initial = null)
    val lastEndTs: Long? by DiscordPresenceManager.lastRpcEndTimeFlow.collectAsState(initial = null)
    val lastStart: String = lastStartTs?.let { makeTimeString(it) } ?: "—"
    val lastEnd: String = lastEndTs?.let { makeTimeString(it) } ?: "—"
    val isRunning = DiscordPresenceManager.isRunning()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isRunning)
                            MaterialTheme.colorScheme.primaryContainer
                        else
                            MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.discord),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                                tint = if (isRunning)
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                else
                                    MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.discord_integration),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isRunning)
                                stringResource(R.string.presence_manager_running)
                            else
                                stringResource(R.string.presence_manager_stopped),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isRunning)
                                MaterialTheme.colorScheme.primary
                            else
                                MaterialTheme.colorScheme.error
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isRunning)
                        Color(0xFF43B581).copy(alpha = 0.2f)
                    else
                        MaterialTheme.colorScheme.error.copy(alpha = 0.2f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(
                                    color = if (isRunning) Color(0xFF43B581) else MaterialTheme.colorScheme.error,
                                    shape = CircleShape
                                )
                        )
                        Text(
                            text = if (isRunning) stringResource(R.string.status_active) else stringResource(R.string.status_inactive),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isRunning) Color(0xFF43B581) else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                DebugTimestampItem(
                    label = stringResource(R.string.last_start),
                    value = lastStart,
                    icon = R.drawable.capsule_setting_player
                )
                DebugTimestampItem(
                    label = stringResource(R.string.last_end),
                    value = lastEnd,
                    icon = R.drawable.pause
                )
            }
        }
    }

    LogViewerPanel()
}

@Composable
private fun DebugTimestampItem(
    label: String,
    value: String,
    icon: Int
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogViewerPanel() {
    val allLogs by GlobalLog.logs.collectAsState()

    /*
     * The buffer only publishes while someone is watching, so ask for a
     * snapshot as soon as this panel appears.
     */
    LaunchedEffect(Unit) { GlobalLog.refresh() }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current
    val clipboard = LocalClipboardManager.current
    var pendingLogExportText by remember { mutableStateOf("") }
    val saveLogsLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("text/plain")
        ) { uri ->
            if (uri != null) {
                val saved =
                    runCatching {
                        context.contentResolver.openOutputStream(uri)
                            ?.bufferedWriter(Charsets.UTF_8)
                            ?.use { writer -> writer.write(pendingLogExportText) }
                            ?: error("Unable to open selected log export destination")
                    }.isSuccess
                Toast.makeText(
                    context,
                    resources.getString(
                        if (saved) R.string.logs_saved_to_file else R.string.logs_save_failed
                    ),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

    /*
     * 0 = Discord, 1 = YouTube core, 2 = everything.
     * Defaults to the YouTube core because that is what field runs measure.
     */
    var filterMode by remember { mutableStateOf(1) }
    var selectedLevels by remember {
        mutableStateOf(setOf(Log.INFO, Log.WARN, Log.ERROR))
    }
    var levelsMenuExpanded by remember { mutableStateOf(false) }

    val filtered = remember(allLogs, filterMode, selectedLevels) {
        allLogs.filter { com.nikhil.yt.utils.matchesDebugLogFilter(it, filterMode, selectedLevels) }
    }

    val listState = rememberLazyListState()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.capsule_setting_search),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.debug_logs),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "${filtered.size}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                Box {
                    FilledTonalIconButton(
                        onClick = { levelsMenuExpanded = true }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.capsule_setting_filter),
                            contentDescription = stringResource(R.string.filter_levels)
                        )
                    }

                    DropdownMenu(
                        expanded = levelsMenuExpanded,
                        onDismissRequest = { levelsMenuExpanded = false }
                    ) {
                        LogLevelMenuItem(
                            label = stringResource(R.string.log_level_verbose),
                            level = Log.VERBOSE,
                            selectedLevels = selectedLevels,
                            onToggle = { level ->
                                selectedLevels = if (selectedLevels.contains(level))
                                    selectedLevels - level
                                else
                                    selectedLevels + level
                            }
                        )
                        LogLevelMenuItem(
                            label = stringResource(R.string.log_level_debug),
                            level = Log.DEBUG,
                            selectedLevels = selectedLevels,
                            onToggle = { level ->
                                selectedLevels = if (selectedLevels.contains(level))
                                    selectedLevels - level
                                else
                                    selectedLevels + level
                            }
                        )
                        LogLevelMenuItem(
                            label = stringResource(R.string.log_level_info),
                            level = Log.INFO,
                            selectedLevels = selectedLevels,
                            onToggle = { level ->
                                selectedLevels = if (selectedLevels.contains(level))
                                    selectedLevels - level
                                else
                                    selectedLevels + level
                            }
                        )
                        LogLevelMenuItem(
                            label = stringResource(R.string.log_level_warning),
                            level = Log.WARN,
                            selectedLevels = selectedLevels,
                            onToggle = { level ->
                                selectedLevels = if (selectedLevels.contains(level))
                                    selectedLevels - level
                                else
                                    selectedLevels + level
                            }
                        )
                        LogLevelMenuItem(
                            label = stringResource(R.string.log_level_error),
                            level = Log.ERROR,
                            selectedLevels = selectedLevels,
                            onToggle = { level ->
                                selectedLevels = if (selectedLevels.contains(level))
                                    selectedLevels - level
                                else
                                    selectedLevels + level
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DropdownMenuItem(
                            onClick = {
                                selectedLevels = setOf(Log.INFO, Log.WARN, Log.ERROR)
                                levelsMenuExpanded = false
                            },
                            text = {
                                Text(
                                    text = stringResource(R.string.reset_to_default_levels),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.capsule_setting_restore),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        )
                    }
                }
            }

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth()
            ) {
                SegmentedButton(
                    selected = filterMode == 0,
                    onClick = { filterMode = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                    icon = { }
                ) {
                    Text(stringResource(R.string.filter_discord_only))
                }
                SegmentedButton(
                    selected = filterMode == 1,
                    onClick = { filterMode = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                    icon = { }
                ) {
                    Text(stringResource(R.string.filter_youtube_only))
                }
                SegmentedButton(
                    selected = filterMode == 2,
                    onClick = { filterMode = 2 },
                    shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                    icon = { }
                ) {
                    Text(stringResource(R.string.filter_all_logs))
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 200.dp, max = 400.dp)
            ) {
                if (filtered.isEmpty()) {
                    EmptyLogPlaceholder()
                } else {
                    LazyColumn(
            overscrollEffect = null,
            flingBehavior = rememberSettingsFlingBehavior(),
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .nestedScroll(rememberNestedScrollInteropConnection())
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(filtered) { _, entry ->
                            LogEntryItem(
                                entry = entry,
                                clipboard = clipboard,
                                coroutineScope = coroutineScope
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = { GlobalLog.clear() },
                    enabled = filtered.isNotEmpty(),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.capsule_setting_delete),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.clear))
                }

                FilledTonalButton(
                    onClick = {
                        val export = GlobalLog.snapshot().filter {
                            com.nikhil.yt.utils.matchesDebugLogFilter(it, filterMode, selectedLevels)
                        }
                        if (export.isEmpty()) return@FilledTonalButton
                        val sb = StringBuilder()
                        export.forEach { sb.appendLine(GlobalLog.format(it)) }
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, sb.toString())
                        }
                        context.startActivity(Intent.createChooser(send, resources.getString(R.string.share_logs)))
                    },
                    enabled = filtered.isNotEmpty(),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.capsule_setting_share),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.share))
                }
            }

            FilledTonalButton(
                onClick = {
                    val export = GlobalLog.snapshot().filter {
                        com.nikhil.yt.utils.matchesDebugLogFilter(it, filterMode, selectedLevels)
                    }
                    if (export.isEmpty()) return@FilledTonalButton
                    val exportedAt = System.currentTimeMillis()
                    pendingLogExportText =
                        buildString {
                            appendLine("=== Capsule Debug Logs ===")
                            appendLine(
                                "Exported: ${DateFormat.format("yyyy-MM-dd HH:mm:ss", exportedAt)}"
                            )
                            appendLine(
                                "Filter: ${when (filterMode) { 0 -> "Discord"; 1 -> "YouTube core"; else -> "All" }}"
                            )
                            appendLine("Count: ${export.size}")
                            val videoGuard = CapsuleVideoRequestGuard.snapshot()
                            appendLine("video-guard reason=${videoGuard.reason ?: "none"} " +
                                "untilMs=${videoGuard.blockedUntilMs} remainingMs=${(videoGuard.blockedUntilMs - exportedAt).coerceAtLeast(0L)} " +
                                "escalation=${videoGuard.escalationLevel} lastTripMs=${videoGuard.lastTripAtMs}")
                            /*
                             * Which build produced this capture.
                             *
                             * Every previous export was anonymous, and it has already cost an
                             * answer: a capture showing exactly the improvement a change
                             * predicted could not be credited to it, because nothing in the file
                             * said whether that change was in the build. One line, written once
                             * per export, ends that for good.
                             */
                            appendLine(
                                "Build: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) " +
                                    "${BuildConfig.GIT_COMMIT} ${BuildConfig.BUILD_TYPE} " +
                                    BuildConfig.ARCHITECTURE,
                            )
                            /*
                             * How the CDN treated this session, as one line.
                             *
                             * Every refusal rate in this investigation was counted by hand out of
                             * a log, and three refusals in twelve opens reads exactly like three
                             * in a hundred while meaning something completely different. Twice a
                             * change could not be credited because before and after were
                             * eyeballed from captures of different lengths.
                             */
                            AudioCdnSessionStats.summary()?.let(::appendLine)
                            appendLine("==========================")
                            appendLine()
                            export.forEach { entry -> appendLine(GlobalLog.format(entry)) }
                        }
                    val fileStamp =
                        DateFormat.format("yyyy-MM-dd_HH-mm-ss", exportedAt).toString()
                    saveLogsLauncher.launch("capsule-logs-$fileStamp.txt")
                },
                enabled = filtered.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.save_logs_to_file))
            }
        }
    }

    LaunchedEffect(filtered.size) {
        if (filtered.isNotEmpty()) listState.animateScrollToItem(filtered.size - 1)
    }
}

@Composable
private fun LogLevelMenuItem(
    label: String,
    level: Int,
    selectedLevels: Set<Int>,
    onToggle: (Int) -> Unit
) {
    DropdownMenuItem(
        onClick = { onToggle(level) },
        text = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Checkbox(
                    checked = selectedLevels.contains(level),
                    onCheckedChange = { onToggle(level) }
                )
                Text(label)
            }
        },
        leadingIcon = {
            LogLevelBadge(level = level, compact = true)
        }
    )
}

@Composable
private fun EmptyLogPlaceholder() {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(durationMillis = 400, easing = CapsuleEnterEasing))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(R.drawable.anime_blank),
                contentDescription = null,
                modifier = Modifier.size(120.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.no_logs),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.logs_empty_message),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun LogEntryItem(
    entry: LogEntry,
    clipboard: androidx.compose.ui.platform.ClipboardManager,
    coroutineScope: kotlinx.coroutines.CoroutineScope
) {
    var isExpanded by remember { mutableStateOf(false) }
    val copiedMessage = stringResource(R.string.copied_to_clipboard)
    val levelColor = when (entry.level) {
        Log.ERROR -> MaterialTheme.colorScheme.error
        Log.WARN -> MaterialTheme.colorScheme.tertiary
        Log.INFO -> MaterialTheme.colorScheme.primary
        Log.DEBUG -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.outline
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = levelColor.copy(alpha = 0.08f),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { isExpanded = !isExpanded },
                onLongClick = {
                    clipboard.setText(AnnotatedString(entry.message))
                    coroutineScope.launch {
                        GlobalLog.append(Log.INFO, "DebugSettings", copiedMessage)
                    }
                }
            )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LogLevelBadge(level = entry.level)
                    Text(
                        text = DateFormat.format("HH:mm:ss", entry.time).toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!entry.tag.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                    ) {
                        Text(
                            text = entry.tag,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Text(
                text = if (isExpanded) entry.message else entry.message.lines().firstOrNull() ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = levelColor,
                maxLines = if (isExpanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun LogLevelBadge(level: Int, compact: Boolean = false) {
    val (color, label) = when (level) {
        Log.VERBOSE -> MaterialTheme.colorScheme.outline to "V"
        Log.DEBUG -> MaterialTheme.colorScheme.secondary to "D"
        Log.INFO -> MaterialTheme.colorScheme.primary to "I"
        Log.WARN -> MaterialTheme.colorScheme.tertiary to "W"
        Log.ERROR -> MaterialTheme.colorScheme.error to "E"
        else -> MaterialTheme.colorScheme.outline to "?"
    }

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color,
        modifier = Modifier.size(if (compact) 20.dp else 24.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface,
                fontSize = if (compact) 10.sp else 12.sp
            )
        }
    }
}

@Composable
private fun NerdStatsSection(playerConnection: com.nikhil.yt.playback.PlayerConnection?) {
    if (playerConnection == null) return
    val onScreen = com.nikhil.yt.ui.player.appIsOnScreen()

    val currentFormat by playerConnection.currentFormat.collectAsState(initial = null)
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val player = playerConnection.player

    var bufferPercentage by remember { mutableStateOf(0) }
    var bufferedPosition by remember { mutableStateOf(0L) }
    var currentPosition by remember { mutableStateOf(0L) }
    var playbackSpeed by remember { mutableStateOf(1.0f) }

    LaunchedEffect(player, onScreen) {
        if (!onScreen) return@LaunchedEffect
        while (isActive) {
            bufferPercentage = player.bufferedPercentage
            bufferedPosition = player.bufferedPosition
            currentPosition = player.currentPosition
            playbackSpeed = player.playbackParameters.speed
            delay(500)
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.capsule_setting_wave),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Column {
                    Text(
                        text = stringResource(R.string.nerd_stats),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.real_time_playback_stats),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (mediaMetadata != null) {
                NerdStatCard(
                    icon = R.drawable.capsule_setting_music,
                    label = stringResource(R.string.track_label),
                    value = mediaMetadata?.title ?: stringResource(R.string.no_track_playing),
                    accentColor = MaterialTheme.colorScheme.primary
                )

                if (currentFormat != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        NerdStatChip(
                            icon = R.drawable.capsule_setting_wave,
                            label = stringResource(R.string.codec_label),
                            value = currentFormat?.mimeType?.substringAfter("/")?.uppercase()
                                ?: stringResource(R.string.unknown_codec),
                            modifier = Modifier.weight(1f)
                        )

                        val bitrateKbps = currentFormat?.bitrate?.let { it / 1000 } ?: 0
                        NerdStatChip(
                            icon = R.drawable.capsule_setting_speed,
                            label = stringResource(R.string.bitrate_label),
                            value = if (bitrateKbps > 0) "$bitrateKbps kbps" else stringResource(R.string.unknown_bitrate),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val sampleRateKhz = currentFormat?.sampleRate?.let { (it / 1000.0).roundToInt() } ?: 0
                        NerdStatChip(
                            icon = R.drawable.capsule_setting_wave,
                            label = stringResource(R.string.sample_rate_label),
                            value = if (sampleRateKhz > 0) "$sampleRateKhz kHz" else stringResource(R.string.unknown_sample_rate),
                            modifier = Modifier.weight(1f)
                        )

                        NerdStatChip(
                            icon = R.drawable.capsule_setting_storage,
                            label = stringResource(R.string.content_length_label),
                            value = currentFormat?.contentLength?.let {
                                if (it > 0) "${String.format("%.2f", it / 1024.0 / 1024.0)} MB"
                                else stringResource(R.string.unknown_content_length)
                            } ?: stringResource(R.string.unknown_content_length),
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LinearProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
                            )
                            Text(
                                text = stringResource(R.string.loading_format),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                val bufferDuration = ((bufferedPosition - currentPosition) / 1000.0).roundToInt()
                val bufferProgress by animateFloatAsState(
                    targetValue = bufferPercentage / 100f,
                    animationSpec = tween(300, easing = CapsuleStandardEasing),
                    label = "buffer"
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.buffer_health_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "$bufferPercentage% ($bufferDuration sec ahead)",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    LinearProgressIndicator(
                        progress = { bufferProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = when {
                            bufferPercentage > 70 -> Color(0xFF43B581)
                            bufferPercentage > 30 -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.error
                        },
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val playbackStateText = when (player.playbackState) {
                        Player.STATE_IDLE -> stringResource(R.string.playback_state_idle)
                        Player.STATE_BUFFERING -> stringResource(R.string.playback_state_buffering)
                        Player.STATE_READY -> stringResource(R.string.playback_state_ready)
                        Player.STATE_ENDED -> stringResource(R.string.playback_state_ended)
                        else -> stringResource(R.string.playback_state_unknown)
                    }

                    val stateColor = when (player.playbackState) {
                        Player.STATE_READY -> Color(0xFF43B581)
                        Player.STATE_BUFFERING -> MaterialTheme.colorScheme.tertiary
                        Player.STATE_IDLE -> MaterialTheme.colorScheme.outline
                        else -> MaterialTheme.colorScheme.error
                    }

                    NerdStatChip(
                        icon = R.drawable.capsule_setting_network,
                        label = stringResource(R.string.state_label),
                        value = playbackStateText,
                        modifier = Modifier.weight(1f),
                        valueColor = stateColor
                    )

                    NerdStatChip(
                        icon = R.drawable.capsule_setting_video,
                        label = stringResource(R.string.playback_speed_label),
                        value = "${playbackSpeed}x",
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.capsule_setting_key),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = stringResource(R.string.media_id_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = mediaMetadata?.id?.take(16)?.plus("...") ?: "N/A",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.capsule_setting_music),
                            contentDescription = null,
                            modifier = Modifier
                                .size(48.dp)
                                .alpha(0.5f),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.no_track_playing),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NerdStatCard(
    icon: Int,
    label: String,
    value: String,
    accentColor: Color
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accentColor.copy(alpha = 0.1f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = accentColor.copy(alpha = 0.2f),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(icon),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = accentColor
                    )
                }
            }
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun NerdStatChip(
    icon: Int,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
