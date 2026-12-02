/*
 * Capsule MUSIC
 * Based on Velune by Nikhil
 * Licensed Under GPL-3.0
 */

package com.nikhil.yt.ui.screens.settings
import com.nikhil.yt.ui.component.capsuleTopBarHairline
import com.nikhil.yt.ui.component.StandardChrome
import com.nikhil.yt.ui.utils.rememberCapsuleFlingBehavior

import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import com.nikhil.yt.constants.SafeListeningEnabledKey
import com.nikhil.yt.constants.SafeListeningOverrideUntilMsKey
import com.nikhil.yt.playback.SAFE_LISTENING_OVERRIDE_MS
import com.nikhil.yt.playback.safeListeningOverrideActive
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.nikhil.yt.LocalDatabase
import com.nikhil.yt.LocalPlayerConnection
import com.nikhil.yt.LocalPlayerAwareWindowInsets
import com.nikhil.yt.R
import com.nikhil.yt.constants.ArtistSeparatorsKey
import com.nikhil.yt.constants.AudioClientOrder
import com.nikhil.yt.constants.AudioClientOrderKey
import com.nikhil.yt.constants.ReleasePlaybackDefaults
import com.nikhil.yt.constants.SettingsAdvancedModeKey
import com.nikhil.yt.constants.AudioCrossfadeDurationKey
import com.nikhil.yt.constants.AudioNormalizationKey
import com.nikhil.yt.constants.PreferAacAudioKey
import com.nikhil.yt.playback.audio.prefersAacAudio
import androidx.compose.runtime.collectAsState
import androidx.datastore.preferences.core.emptyPreferences
import com.nikhil.yt.playback.audio.selectAudioQuality
import com.nikhil.yt.utils.dataStore
import com.nikhil.yt.constants.AudioOffload
import com.nikhil.yt.constants.AudioQuality
import com.nikhil.yt.constants.AudioQualityKey
import com.nikhil.yt.constants.AudioStreamPolicy
import com.nikhil.yt.constants.AudioStreamPolicyKey
import com.nikhil.yt.constants.AutoDownloadOnLikeKey
import com.nikhil.yt.constants.AutoSkipNextOnErrorKey
import com.nikhil.yt.constants.AutoStartOnBluetoothKey
import com.nikhil.yt.constants.HistoryDuration
import com.nikhil.yt.constants.NetworkMeteredKey
import com.nikhil.yt.constants.PauseOnDeviceMuteKey
import com.nikhil.yt.constants.PermanentShuffleKey
import com.nikhil.yt.constants.PersistentQueueKey
import com.nikhil.yt.constants.SkipSilenceKey
import com.nikhil.yt.constants.StopMusicOnTaskClearKey
import com.nikhil.yt.innertube.models.YouTubeClientUpstream
import com.nikhil.yt.extensions.CapsuleAudioOffloadAvailability
import com.nikhil.yt.extensions.currentAudioOffloadAvailability
import com.nikhil.yt.ui.component.ArtistSeparatorsDialog
import com.nikhil.yt.ui.component.CrossfadeSliderPreference
import com.nikhil.yt.ui.component.ListPreference
import com.nikhil.yt.ui.component.IconButton
import com.nikhil.yt.ui.component.ListDialog
import com.nikhil.yt.ui.component.PreferenceEntry
import com.nikhil.yt.ui.component.PreferenceGroupTitle
import com.nikhil.yt.ui.component.SliderPreference
import com.nikhil.yt.ui.component.SwitchPreference
import com.nikhil.yt.ui.component.TagsManagementDialog
import com.nikhil.yt.ui.utils.backToMain
import com.nikhil.yt.utils.rememberEnumPreference
import com.nikhil.yt.utils.rememberPreference
import com.nikhil.yt.utils.PreferenceStore

@Composable
private fun AudioStreamPolicy.localizedTitle(): String =
    when (this) {
        AudioStreamPolicy.AUTO_SAFE ->
            stringResource(R.string.audio_stream_policy_auto)
        AudioStreamPolicy.VISIONOS ->
            stringResource(
                R.string.audio_stream_policy_visionos,
                YouTubeClientUpstream.VISIONOS_VERSION,
            )
        AudioStreamPolicy.WEB_EMBEDDED ->
            stringResource(R.string.audio_stream_policy_web_embedded)
        AudioStreamPolicy.WEB ->
            stringResource(R.string.audio_stream_policy_web)
        AudioStreamPolicy.MWEB ->
            stringResource(
                R.string.audio_stream_policy_mweb,
                YouTubeClientUpstream.MWEB_VERSION,
            )
        AudioStreamPolicy.IOS ->
            stringResource(
                R.string.audio_stream_policy_ios,
                YouTubeClientUpstream.IOS_VERSION,
            )
        AudioStreamPolicy.IOS_MUSIC ->
            stringResource(R.string.audio_stream_policy_ios_music)
        AudioStreamPolicy.TV_DOWNGRADED ->
            stringResource(
                R.string.audio_stream_policy_tv_compatibility,
                YouTubeClientUpstream.TV_DOWNGRADED_VERSION,
            )
        AudioStreamPolicy.TVHTML5 ->
            stringResource(
                R.string.audio_stream_policy_tv,
                YouTubeClientUpstream.TV_VERSION,
            )
    }

@Composable
private fun AudioStreamPolicy.localizedDescription(): String =
    when (this) {
        AudioStreamPolicy.AUTO_SAFE ->
            stringResource(R.string.audio_stream_policy_auto_description)

        AudioStreamPolicy.VISIONOS ->
            stringResource(R.string.audio_stream_policy_visionos_description)

        AudioStreamPolicy.WEB_EMBEDDED ->
            stringResource(R.string.audio_stream_policy_web_embedded_description)

        AudioStreamPolicy.WEB ->
            stringResource(R.string.audio_stream_policy_web_description)

        AudioStreamPolicy.MWEB ->
            stringResource(R.string.audio_stream_policy_mweb_description)

        AudioStreamPolicy.IOS ->
            stringResource(R.string.audio_stream_policy_ios_description)

        AudioStreamPolicy.IOS_MUSIC ->
            stringResource(R.string.audio_stream_policy_ios_music_description)

        AudioStreamPolicy.TV_DOWNGRADED ->
            stringResource(R.string.audio_stream_policy_tv_compatibility_description)

        AudioStreamPolicy.TVHTML5 ->
            stringResource(R.string.audio_stream_policy_tv_description)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val (advancedSettings, _) = rememberPreference(SettingsAdvancedModeKey, false)
    val (audioQuality, _) =
        rememberEnumPreference(
            AudioQualityKey,
            defaultValue = ReleasePlaybackDefaults.audioQuality,
        )
    // Retain legacy values on disk, while exposing only quality tiers here.
    // AAC is now controlled by the separate compatibility preference.
    val effectiveAudioQuality =
        if (audioQuality in listOf(AudioQuality.HIGHEST, AudioQuality.AAC)) AudioQuality.HIGH else audioQuality

    /*
     * This is intentionally a new setting key.
     *
     * Old and retired client values are kept only as migration tombstones and
     * normalize to AUTO_SAFE at the playback boundary. They are never shown to
     * users again.
     */
    val (audioStreamPolicy, _) =
        rememberEnumPreference(
            AudioStreamPolicyKey,
            defaultValue = AudioStreamPolicy.VISIONOS,
        )

    val (rawAudioClientOrder, onAudioClientOrderChange) =
        rememberPreference(
            AudioClientOrderKey,
            defaultValue = "",
        )
    val audioClientOrder =
        AudioClientOrder.resolve(
            raw = rawAudioClientOrder,
            legacyPolicy = audioStreamPolicy,
            legacyPreferenceExplicit = PreferenceStore.get(AudioStreamPolicyKey) != null,
        )

    val (networkMetered, onNetworkMeteredChange) =
        rememberPreference(
            NetworkMeteredKey,
            defaultValue = ReleasePlaybackDefaults.metered,
        )
    val (persistentQueue, onPersistentQueueChange) =
        rememberPreference(
            PersistentQueueKey,
            defaultValue = ReleasePlaybackDefaults.persistentQueue,
        )
    val (permanentShuffle, onPermanentShuffleChange) =
        rememberPreference(
            PermanentShuffleKey,
            defaultValue = false,
        )
    val (skipSilence, onSkipSilenceChange) =
        rememberPreference(
            SkipSilenceKey,
            defaultValue = false,
        )
    val (audioNormalization, onAudioNormalizationChange) =
        rememberPreference(
            AudioNormalizationKey,
            defaultValue = ReleasePlaybackDefaults.normalization,
        )
    val (safeListeningEnabled, setSafeListeningEnabled) =
        rememberPreference(SafeListeningEnabledKey, true)
    val (safeListeningOverrideUntil, setSafeListeningOverrideUntil) =
        rememberPreference(SafeListeningOverrideUntilMsKey, 0L)
    var showHearingCareOverrideDialog by remember { mutableStateOf(false) }
    val isHearingCareTemporarilyOverridden = safeListeningOverrideActive(
        safeListeningOverrideUntil, System.currentTimeMillis(),
    )
    val (audioOffload, onAudioOffloadChange) =
        rememberPreference(
            AudioOffload,
            defaultValue = ReleasePlaybackDefaults.audioOffloadUntilVerified,
        )
    val (autoDownloadOnLike, onAutoDownloadOnLikeChange) =
        rememberPreference(
            AutoDownloadOnLikeKey,
            defaultValue = false,
        )
    val (autoSkipNextOnError, onAutoSkipNextOnErrorChange) =
        rememberPreference(
            AutoSkipNextOnErrorKey,
            defaultValue = ReleasePlaybackDefaults.autoSkipOnError,
        )
    val (pauseOnDeviceMute, onPauseOnDeviceMuteChange) =
        rememberPreference(
            PauseOnDeviceMuteKey,
            defaultValue = ReleasePlaybackDefaults.pauseOnMute,
        )
    val (autoStartOnBluetooth, onAutoStartOnBluetoothChange) =
        rememberPreference(
            AutoStartOnBluetoothKey,
            defaultValue = false,
        )
    val (stopMusicOnTaskClear, onStopMusicOnTaskClearChange) =
        rememberPreference(
            StopMusicOnTaskClearKey,
            defaultValue = false,
        )
    val (historyDuration, onHistoryDurationChange) =
        rememberPreference(
            HistoryDuration,
            defaultValue = 30f,
        )
    val (audioCrossfadeSeconds, onAudioCrossfadeSecondsChange) =
        rememberPreference(
            AudioCrossfadeDurationKey,
            defaultValue = 0,
        )
    val (artistSeparators, onArtistSeparatorsChange) =
        rememberPreference(
            ArtistSeparatorsKey,
            defaultValue = ",;/&",
        )

    var showArtistSeparatorsDialog by remember { mutableStateOf(false) }
    var showTagsManagementDialog by remember { mutableStateOf(false) }
    var showAudioClientPriorityDialog by remember { mutableStateOf(false) }
    val database = LocalDatabase.current
    val context = LocalContext.current
    val formatPreferences by context.dataStore.data.collectAsState(
        initial = PreferenceStore.snapshot() ?: emptyPreferences(),
    )
    val preferAacAudio = formatPreferences.prefersAacAudio()
    val onPreferAacAudioChange: (Boolean) -> Unit = { preferred ->
        PreferenceStore.launchEdit(context.dataStore) { this[PreferAacAudioKey] = preferred }
    }
    val resources = LocalResources.current
    val playerConnection = LocalPlayerConnection.current

    if (advancedSettings && showArtistSeparatorsDialog) {
        ArtistSeparatorsDialog(
            currentSeparators = artistSeparators,
            onDismiss = { showArtistSeparatorsDialog = false },
            onSave = { newSeparators ->
                onArtistSeparatorsChange(newSeparators)
                showArtistSeparatorsDialog = false
            },
        )
    }

    if (advancedSettings && showTagsManagementDialog) {
        TagsManagementDialog(
            database = database,
            onDismiss = { showTagsManagementDialog = false },
        )
    }

    if (advancedSettings && showAudioClientPriorityDialog) {
        AudioClientPriorityDialog(
            currentOrder = audioClientOrder,
            resetOrder = AudioClientOrder.releaseDefaultOrder,
            onDismiss = { showAudioClientPriorityDialog = false },
            onOrderChange = { newOrder ->
                onAudioClientOrderChange(AudioClientOrder.encode(newOrder))
            },
        )
    }

    if (showHearingCareOverrideDialog) {
        AlertDialog(
            onDismissRequest = { showHearingCareOverrideDialog = false },
            title = { Text(stringResource(R.string.hearing_care_override_title)) },
            text = { Text(stringResource(R.string.hearing_care_override_explanation)) },
            confirmButton = {
                Column {
                    TextButton(onClick = {
                        setSafeListeningOverrideUntil(
                            System.currentTimeMillis() + SAFE_LISTENING_OVERRIDE_MS,
                        )
                        showHearingCareOverrideDialog = false
                    }) {
                        Text(stringResource(R.string.hearing_care_override_20m))
                    }
                    TextButton(onClick = {
                        // Permanent disable is explicitly requested, never silent.
                        setSafeListeningEnabled(false)
                        setSafeListeningOverrideUntil(0L)
                        showHearingCareOverrideDialog = false
                    }) {
                        Text(stringResource(R.string.hearing_care_disable))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showHearingCareOverrideDialog = false }) {
                    Text(stringResource(R.string.hearing_care_cancel))
                }
            },
        )
    }

    Column(
        Modifier
            .windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal),
            )
            .settingsPinnedHeaderPadding()
            .verticalScroll(rememberScrollState(), flingBehavior = rememberSettingsFlingBehavior(),
            overscrollEffect = null)
            .padding(bottom = settingsBottomContentPadding()),
    ) {


        PreferenceGroupTitle(
            title = stringResource(R.string.player),
        )

        ListPreference(
            title = { Text(stringResource(R.string.audio_quality)) },
            icon = {
                Icon(
                    painterResource(R.drawable.capsule_setting_wave),
                    null,
                )
            },
            selectedValue = effectiveAudioQuality,
            values =
                listOf(
                    AudioQuality.AUTO,
                    AudioQuality.HIGH,
                    AudioQuality.LOW,
                ),
            onValueSelected = { quality ->
                PreferenceStore.launchEdit(context.dataStore) { selectAudioQuality(quality) }
            },
            valueText = {
                when (it) {
                    AudioQuality.HIGHEST,
                    AudioQuality.HIGH,
                    -> stringResource(R.string.audio_quality_high)
                    AudioQuality.AAC -> stringResource(R.string.audio_quality_high)
                    AudioQuality.AUTO ->
                        stringResource(R.string.audio_quality_auto)
                    AudioQuality.LOW ->
                        stringResource(R.string.audio_quality_low)
                }
            },
        )

        if (advancedSettings) {
        PreferenceEntry(
            title = { Text(stringResource(R.string.audio_client_priority_title)) },
            description =
                stringResource(
                    R.string.audio_client_priority_summary,
                    audioClientOrder.firstOrNull() ?: AudioClientOrder.VISIONOS,
                    audioClientOrder.size,
                ),
            icon = {
                Icon(
                    painterResource(R.drawable.capsule_setting_route),
                    null,
                )
            },
            onClick = {
                showAudioClientPriorityDialog = true
            },
        )
        }

        Text(
            text = stringResource(R.string.audio_client_priority_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary,
            modifier =
                Modifier.padding(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = 8.dp,
                ),
        )

        SwitchPreference(
            title = { Text(stringResource(R.string.hearing_care_title)) },
            description = stringResource(R.string.hearing_care_description),
            icon = {
                Icon(painterResource(R.drawable.capsule_setting_volume), null)
            },
            checked = safeListeningEnabled,
            onCheckedChange = { newValue ->
                if (newValue) {
                    setSafeListeningEnabled(true)
                    setSafeListeningOverrideUntil(0L)
                } else {
                    showHearingCareOverrideDialog = true
                }
            },
        )
        if (safeListeningEnabled && isHearingCareTemporarilyOverridden) {
            PreferenceEntry(
                title = { Text(stringResource(R.string.hearing_care_resume)) },
                description = stringResource(R.string.hearing_care_override_active),
                icon = { Icon(painterResource(R.drawable.capsule_setting_volume), null) },
                onClick = { setSafeListeningOverrideUntil(0L) },
            )
        }

        SwitchPreference(
            title = {
                Text(stringResource(R.string.network_metered_title))
            },
            description =
                stringResource(
                    R.string.network_metered_description,
                ),
            icon = {
                Icon(
                    painterResource(R.drawable.capsule_setting_network),
                    null,
                )
            },
            checked = networkMetered,
            onCheckedChange = onNetworkMeteredChange,
        )

        if (advancedSettings) {
        SliderPreference(
            title = {
                Text(stringResource(R.string.history_duration))
            },
            icon = {
                Icon(
                    painterResource(R.drawable.capsule_setting_history),
                    null,
                )
            },
            value = historyDuration,
            onValueChange = onHistoryDurationChange,
        )
        }

        if (advancedSettings) {
        CapsulePreviewPreference(SettingPreviewKind.CROSSFADE, audioCrossfadeSeconds.toString(), enabled = !audioOffload) {
            CrossfadeSliderPreference(
                value = audioCrossfadeSeconds,
                onValueChange = onAudioCrossfadeSecondsChange,
                isEnabled = !audioOffload,
            )
        }
        }

        if (advancedSettings) {
        CapsulePreviewPreference(SettingPreviewKind.SILENCE, skipSilence.toString(), enabled = !audioOffload) {
            SwitchPreference(
                title = {
                    Text(stringResource(R.string.skip_silence))
                },
                icon = {
                    Icon(
                        painterResource(R.drawable.capsule_setting_wave),
                        null,
                    )
                },
                checked = skipSilence,
                onCheckedChange = onSkipSilenceChange,
                isEnabled = !audioOffload,
            )
        }
        }

        if (advancedSettings) {
        CapsulePreviewPreference(SettingPreviewKind.NORMALIZATION, audioNormalization.toString(), enabled = true) {
            SwitchPreference(
                title = {
                    Text(stringResource(R.string.audio_normalization))
                },
                icon = {
                    Icon(
                        painterResource(R.drawable.capsule_setting_wave),
                        null,
                    )
                },
                checked = audioNormalization,
                onCheckedChange = onAudioNormalizationChange,
            )
        }
        }

        if (advancedSettings) {
        SwitchPreference(
            title = {
                Text(stringResource(R.string.audio_offload))
            },
            description =
                stringResource(R.string.audio_offload_desc),
            icon = {
                Icon(
                    painterResource(R.drawable.capsule_setting_wave),
                    null,
                )
            },
            checked = audioOffload,
            onCheckedChange = { enabled ->
                if (!enabled) {
                    onAudioOffloadChange(false)
                    return@SwitchPreference
                }

                val availability =
                    playerConnection?.player?.currentAudioOffloadAvailability()
                        ?: CapsuleAudioOffloadAvailability.UNKNOWN

                when (availability) {
                    CapsuleAudioOffloadAvailability.SUPPORTED -> {
                        // Both features require software processing. Do not let
                        // the UI say offload is enabled while runtime policy has
                        // silently disabled it because of an old crossfade value.
                        onAudioCrossfadeSecondsChange(0)
                        onSkipSilenceChange(false)
                        onAudioOffloadChange(true)
                        Toast.makeText(
                            context,
                            resources.getString(R.string.audio_offload_supported),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                    CapsuleAudioOffloadAvailability.UNSUPPORTED -> {
                        onAudioOffloadChange(false)
                        Toast.makeText(
                            context,
                            resources.getString(R.string.audio_offload_unsupported),
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                    CapsuleAudioOffloadAvailability.UNKNOWN -> {
                        onAudioOffloadChange(false)
                        Toast.makeText(
                            context,
                            resources.getString(R.string.audio_offload_unknown),
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            },
        )
        }

        if (advancedSettings) {
            SwitchPreference(
                title = { Text(stringResource(R.string.prefer_aac_audio)) },
                description = stringResource(R.string.prefer_aac_audio_description),
                icon = { Icon(painterResource(R.drawable.capsule_setting_wave), null) },
                checked = preferAacAudio,
                onCheckedChange = onPreferAacAudioChange,
            )
        }

        CapsulePreviewPreference(SettingPreviewKind.MUTE_PAUSE, pauseOnDeviceMute.toString()) {
            SwitchPreference(
                title = {
                    Text(
                        stringResource(
                            R.string.pause_on_device_mute,
                        ),
                    )
                },
                description =
                    stringResource(
                        R.string.pause_on_device_mute_desc,
                    ),
                icon = {
                    Icon(
                        painterResource(R.drawable.capsule_setting_mute),
                        null,
                    )
                },
                checked = pauseOnDeviceMute,
                onCheckedChange = onPauseOnDeviceMuteChange,
            )
        }

        SwitchPreference(
            title = {
                Text(
                    stringResource(
                        R.string.auto_start_on_bluetooth,
                    ),
                )
            },
            description =
                stringResource(
                    R.string.auto_start_on_bluetooth_desc,
                ),
            icon = {
                Icon(
                    painterResource(R.drawable.capsule_setting_bluetooth),
                    null,
                )
            },
            checked = autoStartOnBluetooth,
            onCheckedChange = onAutoStartOnBluetoothChange,
        )

        if (advancedSettings) {
        PreferenceGroupTitle(
            title = stringResource(R.string.queue),
        )
        }

        if (advancedSettings) {
        CapsulePreviewPreference(SettingPreviewKind.QUEUE_SAVE, persistentQueue.toString()) {
            SwitchPreference(
                title = {
                    Text(stringResource(R.string.persistent_queue))
                },
                description =
                    stringResource(R.string.persistent_queue_desc),
                icon = {
                    Icon(
                        painterResource(R.drawable.capsule_setting_queue),
                        null,
                    )
                },
                checked = persistentQueue,
                onCheckedChange = onPersistentQueueChange,
            )
        }
        }

        if (advancedSettings) {
        SwitchPreference(
            title = {
                Text(stringResource(R.string.permanent_shuffle))
            },
            description =
                stringResource(R.string.permanent_shuffle_desc),
            icon = {
                Icon(
                    painterResource(R.drawable.capsule_setting_shuffle),
                    null,
                )
            },
            checked = permanentShuffle,
            onCheckedChange = onPermanentShuffleChange,
        )
        }

        SwitchPreference(
            title = {
                Text(stringResource(R.string.auto_download_on_like))
            },
            description =
                stringResource(
                    R.string.auto_download_on_like_desc,
                ),
            icon = {
                Icon(
                    painterResource(R.drawable.capsule_setting_download),
                    null,
                )
            },
            checked = autoDownloadOnLike,
            onCheckedChange = onAutoDownloadOnLikeChange,
        )

        if (advancedSettings) {
        SwitchPreference(
            title = {
                Text(
                    stringResource(
                        R.string.auto_skip_next_on_error,
                    ),
                )
            },
            description =
                stringResource(
                    R.string.auto_skip_next_on_error_desc,
                ),
            icon = {
                Icon(
                    painterResource(R.drawable.capsule_setting_skip),
                    null,
                )
            },
            checked = autoSkipNextOnError,
            onCheckedChange = onAutoSkipNextOnErrorChange,
        )
        }

        if (advancedSettings) {
        PreferenceGroupTitle(
            title = stringResource(R.string.misc),
        )
        }

        if (advancedSettings) {
        SwitchPreference(
            title = {
                Text(
                    stringResource(
                        R.string.stop_music_on_task_clear,
                    ),
                )
            },
            icon = {
                Icon(
                    painterResource(R.drawable.capsule_setting_delete),
                    null,
                )
            },
            checked = stopMusicOnTaskClear,
            onCheckedChange = onStopMusicOnTaskClearChange,
        )
        }

        if (advancedSettings) {
        PreferenceEntry(
            title = {
                Text(stringResource(R.string.artist_separators))
            },
            description =
                artistSeparators
                    .map { "\"$it\"" }
                    .joinToString("  "),
            icon = {
                Icon(
                    painterResource(R.drawable.capsule_setting_tag),
                    null,
                )
            },
            onClick = {
                showArtistSeparatorsDialog = true
            },
        )
        }

        if (advancedSettings) {
        PreferenceEntry(
            title = {
                Text(
                    stringResource(
                        R.string.manage_playlist_tags,
                    ),
                )
            },
            description =
                stringResource(
                    R.string.manage_playlist_tags_desc,
                ),
            icon = {
                Icon(
                    painterResource(R.drawable.capsule_setting_tag),
                    null,
                )
            },
            onClick = {
                showTagsManagementDialog = true
            },
        )
        }
    }

    CapsuleSettingsTopBar(navController, stringResource(R.string.player_and_audio))
}
