/*
 * Capsule MUSIC
 * Video playback settings.
 * Licensed under GPL-3.0.
 */

package com.nikhil.yt.ui.screens.settings
import com.nikhil.yt.ui.component.StandardChrome
import com.nikhil.yt.ui.component.capsuleTopBarHairline
import com.nikhil.yt.ui.utils.rememberCapsuleFlingBehavior

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.nikhil.yt.LocalPlayerAwareWindowInsets
import com.nikhil.yt.R
import androidx.compose.ui.res.stringResource
import com.nikhil.yt.constants.CapsuleVideoQuality
import com.nikhil.yt.constants.CapsuleVideoQualityKey
import com.nikhil.yt.ui.component.IconButton
import com.nikhil.yt.ui.component.PreferenceGroupTitle
import com.nikhil.yt.ui.utils.backToMain
import com.nikhil.yt.utils.rememberEnumPreference

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPlaybackSettings(
    navController: NavController,
) {
    val (videoQuality, onVideoQualityChange) =
        rememberEnumPreference(
            CapsuleVideoQualityKey,
            defaultValue = CapsuleVideoQuality.AUTO,
        )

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


        PreferenceGroupTitle(title = stringResource(R.string.capsule_video_quality_title))

        Surface(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(Modifier.selectableGroup()) {
                CapsuleVideoQuality.entries.forEachIndexed { index, quality ->
                    VideoQualityRow(
                        quality = quality,
                        selected = quality == videoQuality,
                        onClick = { onVideoQualityChange(quality) },
                    )

                    if (index != CapsuleVideoQuality.entries.lastIndex) {
                        Spacer(
                            Modifier
                                .fillMaxWidth()
                                .height(1.dp),
                        )
                    }
                }
            }
        }

    }

    CapsuleSettingsTopBar(navController, stringResource(R.string.capsule_video_settings_title))
}

@Composable
private fun VideoQualityRow(
    quality: CapsuleVideoQuality,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .selectable(selected=selected,role=Role.RadioButton,onClick=onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
        )

        Column(
            Modifier.padding(start = 14.dp),
        ) {
            Text(
                text =
                    when (quality) {
                        CapsuleVideoQuality.AUTO -> stringResource(R.string.capsule_video_auto)
                        CapsuleVideoQuality.P360 -> "360p"
                        CapsuleVideoQuality.P480 -> "480p"
                        CapsuleVideoQuality.P720 -> "720p"
                    },
                style = MaterialTheme.typography.titleMedium,
            )

        }
    }
}
