/*
 * Velune - by Nikhil
 * Nikhil
 * Licensed Under GPL-3.0
 */

package com.nikhil.yt.ui.screens.settings
import com.nikhil.yt.ui.component.capsuleTopBarHairline
import com.nikhil.yt.ui.component.StandardChrome
import com.nikhil.yt.ui.utils.rememberCapsuleFlingBehavior

import com.nikhil.yt.ui.motion.LocalCapsuleModalClose

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.nikhil.yt.LocalPlayerAwareWindowInsets
import com.nikhil.yt.R
import com.nikhil.yt.constants.CapsuleLightLyricLineKey
import com.nikhil.yt.constants.CapsulePlayerDesign
import com.nikhil.yt.constants.ReleaseAppearanceDefaults
import com.nikhil.yt.constants.SettingsAdvancedModeKey
import com.nikhil.yt.constants.CapsulePlayerDesignKey
import com.nikhil.yt.constants.ChipSortTypeKey
import com.nikhil.yt.constants.CropThumbnailToSquareKey
import com.nikhil.yt.constants.DarkModeKey
import com.nikhil.yt.constants.DefaultOpenTabKey
import com.nikhil.yt.constants.DisableBlurKey
import com.nikhil.yt.constants.DynamicThemeKey
import com.nikhil.yt.constants.GridItemSize
import com.nikhil.yt.constants.GridItemsSizeKey
import com.nikhil.yt.constants.HidePlayerThumbnailKey
import com.nikhil.yt.constants.LibraryFilter
import com.nikhil.yt.constants.LyricsAnimationStyle
import com.nikhil.yt.constants.LyricsAnimationStyleKey
import com.nikhil.yt.constants.LyricsClickKey
import com.nikhil.yt.constants.LyricsLineSpacingKey
import com.nikhil.yt.constants.LyricsUsePlayerThemeKey
import com.nikhil.yt.constants.CapsuleScrollToLyricsKey
import com.nikhil.yt.constants.LyricsScrollKey
import com.nikhil.yt.constants.LyricsTextPositionKey
import com.nikhil.yt.constants.LyricsTextSizeKey
import com.nikhil.yt.constants.MiniPlayerBackgroundStyle
import com.nikhil.yt.constants.MiniPlayerBackgroundStyleKey
import com.nikhil.yt.constants.PlayerBackgroundStyle
import com.nikhil.yt.constants.PlayerBackgroundStyleKey
import com.nikhil.yt.constants.CapsuleVideoAmbientBackgroundKey
import com.nikhil.yt.constants.PureBlackKey
import com.nikhil.yt.constants.ShowCachedPlaylistKey
import com.nikhil.yt.constants.ShowDownloadedPlaylistKey
import com.nikhil.yt.constants.ShowLikedPlaylistKey
import com.nikhil.yt.constants.ShowTagsInLibraryKey
import com.nikhil.yt.constants.ShowTopPlaylistKey
import com.nikhil.yt.constants.SlimNavBarKey
import com.nikhil.yt.constants.SwipeSensitivityKey
import com.nikhil.yt.constants.SwipeThumbnailKey
import com.nikhil.yt.constants.SwipeToSongKey
import com.nikhil.yt.ui.component.DefaultDialog
import com.nikhil.yt.ui.component.EnumListPreference
import com.nikhil.yt.ui.component.IconButton
import com.nikhil.yt.ui.component.ListPreference
import com.nikhil.yt.ui.component.PreferenceEntry
import com.nikhil.yt.ui.component.PreferenceGroupTitle
import com.nikhil.yt.ui.component.SwitchPreference
import com.nikhil.yt.ui.theme.CapsuleThemeEnabledKey
import com.nikhil.yt.ui.utils.backToMain
import com.nikhil.yt.utils.rememberEnumPreference
import com.nikhil.yt.utils.rememberPreference
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val (advancedSettings, _) = rememberPreference(SettingsAdvancedModeKey, false)
    val (playerDesign, onPlayerDesignChange) = rememberEnumPreference(
        CapsulePlayerDesignKey,
        defaultValue = ReleaseAppearanceDefaults.playerDesign,
    )

    val (lyricLineEnabled, onLyricLineEnabledChange) =
        rememberPreference(
            CapsuleLightLyricLineKey,
            defaultValue = ReleaseAppearanceDefaults.lightLyricLine,
        )
    val (scrollToLyrics, onScrollToLyricsChange) =
        rememberPreference(CapsuleScrollToLyricsKey, defaultValue = false)


    /*
     * =========================
     * Capsule
     * =========================
     */

    val (
        capsuleThemeEnabled,
        onCapsuleThemeEnabledChange,
    ) =
        rememberPreference(
            CapsuleThemeEnabledKey,
            defaultValue = ReleaseAppearanceDefaults.capsuleTheme,
        )


    /*
     * =========================
     * Existing Velune settings
     * =========================
     */

    val (
        dynamicTheme,
        onDynamicThemeChange,
    ) =
        rememberPreference(
            DynamicThemeKey,
            defaultValue = ReleaseAppearanceDefaults.dynamicTheme,
        )


    val (
        darkMode,
        onDarkModeChange,
    ) =
        rememberEnumPreference(
            DarkModeKey,
            defaultValue = DarkMode.ON,
        )

    val (
        useNewLibraryDesign,
        onUseNewLibraryDesignChange,
    ) =
        rememberPreference(
            key =
                com.nikhil.yt.constants
                    .UseNewLibraryDesignKey,
            defaultValue = true,
        )

    val (
        hidePlayerThumbnail,
        onHidePlayerThumbnailChange,
    ) =
        rememberPreference(
            HidePlayerThumbnailKey,
            defaultValue = false,
        )

    val (
        cropThumbnailToSquare,
        onCropThumbnailToSquareChange,
    ) =
        rememberPreference(
            CropThumbnailToSquareKey,
            defaultValue = ReleaseAppearanceDefaults.cropThumbnail,
        )

    val (
        playerBackground,
        onPlayerBackgroundChange,
    ) =
        rememberEnumPreference(
            PlayerBackgroundStyleKey,
            defaultValue =
                ReleaseAppearanceDefaults.playerBackground,
        )

    // One preference appears in both regular and Developer > Appearance modes.
    val (videoAmbientEnabled, onVideoAmbientEnabledChange) =
        rememberPreference(CapsuleVideoAmbientBackgroundKey, defaultValue = false)

    val (
        miniPlayerBackground,
        onMiniPlayerBackgroundChange,
    ) =
        rememberEnumPreference(
            MiniPlayerBackgroundStyleKey,
            defaultValue = ReleaseAppearanceDefaults.miniPlayerBackground,
        )

    val (
        pureBlack,
        onPureBlackChange,
    ) =
        rememberPreference(
            PureBlackKey,
            defaultValue = ReleaseAppearanceDefaults.pureBlack,
        )

    val (
        disableBlur,
        onDisableBlurChange,
    ) =
        rememberPreference(
            DisableBlurKey,
            defaultValue = ReleaseAppearanceDefaults.disableBlur,
        )


    val (
        defaultOpenTab,
        onDefaultOpenTabChange,
    ) =
        rememberEnumPreference(
            DefaultOpenTabKey,
            defaultValue = NavigationTab.HOME,
        )

    val (
        lyricsPosition,
        onLyricsPositionChange,
    ) =
        rememberEnumPreference(
            LyricsTextPositionKey,
            defaultValue = LyricsPosition.LEFT,
        )

    val (
        lyricsUsePlayerTheme,
        onLyricsUsePlayerThemeChange,
    ) =
        rememberPreference(
            LyricsUsePlayerThemeKey,
            defaultValue = ReleaseAppearanceDefaults.usePlayerThemeInLyrics,
        )

    val (
        lyricsAnimation,
        onLyricsAnimationChange,
    ) =
        rememberEnumPreference<LyricsAnimationStyle>(
            key = LyricsAnimationStyleKey,
            defaultValue =
                ReleaseAppearanceDefaults.lyricsAnimation,
        )

    val (
        lyricsClick,
        onLyricsClickChange,
    ) =
        rememberPreference(
            LyricsClickKey,
            defaultValue = true,
        )

    val (
        lyricsScroll,
        onLyricsScrollChange,
    ) =
        rememberPreference(
            LyricsScrollKey,
            defaultValue = true,
        )

    val (
        lyricsTextSize,
        onLyricsTextSizeChange,
    ) =
        rememberPreference(
            LyricsTextSizeKey,
            defaultValue = 26f,
        )

    val (
        lyricsLineSpacing,
        onLyricsLineSpacingChange,
    ) =
        rememberPreference(
            LyricsLineSpacingKey,
            defaultValue = 1.3f,
        )

    val (
        swipeThumbnail,
        onSwipeThumbnailChange,
    ) =
        rememberPreference(
            SwipeThumbnailKey,
            defaultValue = true,
        )

    val (
        swipeSensitivity,
        onSwipeSensitivityChange,
    ) =
        rememberPreference(
            SwipeSensitivityKey,
            defaultValue = 0.73f,
        )

    val (
        gridItemSize,
        onGridItemSizeChange,
    ) =
        rememberEnumPreference(
            GridItemsSizeKey,
            defaultValue = GridItemSize.SMALL,
        )

    val (
        slimNav,
        onSlimNavChange,
    ) =
        rememberPreference(
            SlimNavBarKey,
            defaultValue = false,
        )

    val (
        swipeToSong,
        onSwipeToSongChange,
    ) =
        rememberPreference(
            SwipeToSongKey,
            defaultValue = false,
        )

    val (
        showLikedPlaylist,
        onShowLikedPlaylistChange,
    ) =
        rememberPreference(
            ShowLikedPlaylistKey,
            defaultValue = true,
        )

    val (
        showDownloadedPlaylist,
        onShowDownloadedPlaylistChange,
    ) =
        rememberPreference(
            ShowDownloadedPlaylistKey,
            defaultValue = true,
        )

    val (
        showTopPlaylist,
        onShowTopPlaylistChange,
    ) =
        rememberPreference(
            ShowTopPlaylistKey,
            defaultValue = true,
        )

    val (
        showCachedPlaylist,
        onShowCachedPlaylistChange,
    ) =
        rememberPreference(
            ShowCachedPlaylistKey,
            defaultValue = true,
        )

    val (
        showTagsInLibrary,
        onShowTagsInLibraryChange,
    ) =
        rememberPreference(
            ShowTagsInLibraryKey,
            defaultValue = true,
        )

    val isSystemInDarkTheme =
        isSystemInDarkTheme()

    val useDarkTheme =
        remember(
            darkMode,
            isSystemInDarkTheme,
        ) {
            if (darkMode == DarkMode.AUTO) {
                isSystemInDarkTheme
            } else {
                darkMode == DarkMode.ON
            }
        }

    val (
        defaultChip,
        onDefaultChipChange,
    ) =
        rememberEnumPreference(
            key = ChipSortTypeKey,
            defaultValue = LibraryFilter.LIBRARY,
        )

    val playerAwareInsets = LocalPlayerAwareWindowInsets.current
    val playerAwareBottomPadding = playerAwareInsets.asPaddingValues().calculateBottomPadding()

    Column(
        Modifier
            // Keep only the top/horizontal safe area on the scrolling viewport. The bottom safe
            // area is a trailing spacer so rows can travel behind liquid glass while scrolling.
            .windowInsetsPadding(
                playerAwareInsets.only(
                    WindowInsetsSides.Horizontal,
                ),
            )
            .settingsPinnedHeaderPadding()
            .verticalScroll(rememberScrollState(), flingBehavior = rememberSettingsFlingBehavior(),
            overscrollEffect = null),
    ) {
        /*
         * =========================
         * Capsule
         * =========================
         */



        /*
         * =========================
         * Theme
         * =========================
         */


        PreferenceGroupTitle(
            title =
                stringResource(
                    R.string.theme,
                ),
        )

        SwitchPreference(
            title = {
                Text(
                    stringResource(R.string.capsule_theme),
                )
            },
            description =
                stringResource(R.string.capsule_theme_description),
            icon = {
                Icon(
                    painterResource(
                        R.drawable.capsule_setting_theme,
                    ),
                    null,
                )
            },
            checked =
                capsuleThemeEnabled,
            onCheckedChange =
                onCapsuleThemeEnabledChange,
        )

        SwitchPreference(
            title = {
                Text(
                    stringResource(
                        R.string.enable_dynamic_theme,
                    ),
                )
            },
            icon = {
                Icon(
                    painterResource(
                        R.drawable.capsule_setting_theme,
                    ),
                    null,
                )
            },
            checked = dynamicTheme,
            onCheckedChange =
                onDynamicThemeChange,
        )


        AnimatedVisibility(
            visible =
                !dynamicTheme ||
                    Build.VERSION.SDK_INT <
                    Build.VERSION_CODES.S,
        ) {
            PreferenceEntry(
                title = {
                    Text(
                        stringResource(
                            R.string.color_palette,
                        ),
                    )
                },
                description =
                    stringResource(
                        R.string.customize_theme_colors,
                    ),
                icon = {
                    Icon(
                        painterResource(
                            R.drawable.capsule_setting_color,
                        ),
                        null,
                    )
                },
                onClick = {
                    navController.navigate(
                        "settings/appearance/palette_picker",
                    )
                },
            )
        }

        EnumListPreference(
            title = {
                Text(
                    stringResource(
                        R.string.dark_theme,
                    ),
                )
            },
            icon = {
                Icon(
                    painterResource(
                        R.drawable.capsule_setting_moon,
                    ),
                    null,
                )
            },
            selectedValue = darkMode,
            onValueSelected =
                onDarkModeChange,
            valueText = {
                when (it) {
                    DarkMode.ON ->
                        stringResource(
                            R.string.dark_theme_on,
                        )

                    DarkMode.OFF ->
                        stringResource(
                            R.string.dark_theme_off,
                        )

                    DarkMode.AUTO ->
                        stringResource(
                            R.string.dark_theme_follow_system,
                        )
                }
            },
        )

        if (advancedSettings) {
        AnimatedVisibility(
            visible =
                useDarkTheme ||
                    capsuleThemeEnabled,
        ) {
            SwitchPreference(
                title = {
                    Text(
                        stringResource(
                            R.string.pure_black,
                        ),
                    )
                },
                icon = {
                    Icon(
                        painterResource(
                            R.drawable.capsule_setting_theme,
                        ),
                        null,
                    )
                },
                checked = pureBlack,
                onCheckedChange =
                    onPureBlackChange,
            )
        }
        }

        if (advancedSettings) {
        CapsulePreviewPreference(SettingPreviewKind.BLUR, disableBlur.toString()) {
            SwitchPreference(
                title = {
                    Text(
                        stringResource(
                            R.string.disable_blur,
                        ),
                    )
                },
                description =
                    stringResource(
                        R.string.disable_blur_desc,
                    ),
                icon = {
                    Icon(
                        painterResource(
                            R.drawable.capsule_setting_blur,
                        ),
                        null,
                    )
                },
                checked = disableBlur,
                onCheckedChange =
                    onDisableBlurChange,
            )
        }
        }


        /*
         * =========================
         * Library
         * =========================
         */

        if (advancedSettings) {
        PreferenceGroupTitle(
            title =
                stringResource(
                    R.string.filter_library,
                ),
        )
        }

        if (advancedSettings) {
        SwitchPreference(
            title = {
                Text(
                    stringResource(
                        R.string.new_library_design,
                    ),
                )
            },
            description =
                stringResource(
                    R.string.new_library_design_description,
                ),
            icon = {
                Icon(
                    painterResource(
                        R.drawable.capsule_setting_library,
                    ),
                    null,
                )
            },
            checked =
                useNewLibraryDesign,
            onCheckedChange =
                onUseNewLibraryDesignChange,
        )
        }

        /*
         * =========================
         * Player
         * =========================
         */

        PreferenceGroupTitle(
            title =
                stringResource(
                    R.string.player,
                ),
        )

        CapsulePreviewPreference(SettingPreviewKind.PLAYER, playerDesign.name, enabled = true,
            choices = CapsulePlayerDesign.entries.map { it.name },
            onChoice = { selected -> onPlayerDesignChange(CapsulePlayerDesign.valueOf(selected)) },
            lightBackground = playerBackground.name,
        ) {
            EnumListPreference(
                title = { Text(stringResource(R.string.capsule_player_design)) },
                icon = { Icon(painterResource(R.drawable.capsule_setting_player), contentDescription = null) },
                selectedValue = playerDesign,
                onValueSelected = onPlayerDesignChange,
                valueText = {
                    stringResource(when (it) {
                        CapsulePlayerDesign.LIGHT -> R.string.capsule_player_light
                        CapsulePlayerDesign.IMMERSIVE -> R.string.capsule_player_immersive
                    })
                },
            )
        }

        CapsulePreviewPreference(SettingPreviewKind.LYRIC_EXPAND, scrollToLyrics.toString()) {
            SwitchPreference(
                title = { Text(stringResource(R.string.capsule_scroll_to_lyrics_title)) },
                description = stringResource(R.string.capsule_scroll_to_lyrics_description),
                icon = { Icon(painterResource(R.drawable.capsule_setting_lyrics), contentDescription = null) },
                checked = scrollToLyrics,
                onCheckedChange = onScrollToLyricsChange,
            )
        }

        // Lyrics are visual appearance. Structural editing lives in "Capsule под себя".
        AnimatedVisibility(visible = playerDesign == CapsulePlayerDesign.LIGHT) {
            CapsulePreviewPreference(SettingPreviewKind.LYRIC_LINE, lyricLineEnabled.toString()) {
                SwitchPreference(
                    title = { Text(stringResource(R.string.capsule_light_lyric_line)) },
                    description = stringResource(R.string.capsule_light_lyric_line_description),
                    icon = { Icon(painterResource(R.drawable.capsule_setting_lyrics), contentDescription = null) },
                    checked = lyricLineEnabled,
                    onCheckedChange = onLyricLineEnabledChange,
                )
            }
        }

        // Immersion owns its artwork-derived backdrop; this preference belongs to Light only.
        AnimatedVisibility(visible = playerDesign == CapsulePlayerDesign.LIGHT) {
            CapsulePreviewPreference(SettingPreviewKind.BACKGROUND, playerBackground.name, enabled = true,
                choices = PlayerBackgroundStyle.entries.map { it.name },
                onChoice = { selected -> onPlayerBackgroundChange(PlayerBackgroundStyle.valueOf(selected)) },
            ) {
                EnumListPreference(
                    title = {
                        Text(
                            stringResource(
                                R.string.player_background_style,
                            ),
                        )
                    },
                    icon = {
                        Icon(
                            painterResource(
                                R.drawable.capsule_setting_color,
                            ),
                            null,
                        )
                    },
                    selectedValue =
                        playerBackground,
                    onValueSelected =
                        onPlayerBackgroundChange,
                    valueText = {
                        when (it) {
                            PlayerBackgroundStyle.DEFAULT ->
                                stringResource(R.string.background_theme_color)
        
                            PlayerBackgroundStyle.GRADIENT ->
                                stringResource(R.string.background_artwork_gradient)
        
                            PlayerBackgroundStyle.COLORING ->
                                stringResource(R.string.background_artwork_color)
        
                            PlayerBackgroundStyle.GLOW ->
                                stringResource(R.string.glow)
        
                            PlayerBackgroundStyle.GLOW_ANIMATED ->
                                stringResource(R.string.background_color_animation)
        
                            PlayerBackgroundStyle.CAPSULE_STAR ->
                                stringResource(R.string.background_capsule_star)
        
                            PlayerBackgroundStyle.NEBULA ->
                                stringResource(R.string.background_nebula)
        
                            PlayerBackgroundStyle.CAPSULE_GLOW ->
                                stringResource(R.string.background_capsule_glow)
        
                            PlayerBackgroundStyle.SCENE_LIGHT ->
                                stringResource(R.string.background_scene_light)
                        }
                    },
                )
            }
        }

        CapsulePreviewPreference(SettingPreviewKind.VIDEO_AMBIENT, videoAmbientEnabled.toString(), enabled = true) {
            SwitchPreference(
                title = { Text(stringResource(R.string.capsule_video_ambient_title)) },
                description = stringResource(R.string.capsule_video_ambient_description),
                icon = { Icon(painterResource(R.drawable.capsule_setting_color), contentDescription = null) },
                checked = videoAmbientEnabled,
                onCheckedChange = onVideoAmbientEnabledChange,
            )
        }

        CapsulePreviewPreference(SettingPreviewKind.MINI_BACKGROUND, miniPlayerBackground.name, enabled = true,
            choices = MiniPlayerBackgroundStyle.entries.map { it.name },
            onChoice = { selected -> onMiniPlayerBackgroundChange(MiniPlayerBackgroundStyle.valueOf(selected)) },
        ) {
            EnumListPreference(
                title = {
                    Text(stringResource(R.string.mini_player_background_style))
                },
                icon = {
                    Icon(
                        painterResource(R.drawable.capsule_setting_color),
                        contentDescription = null,
                    )
                },
                selectedValue = miniPlayerBackground,
                onValueSelected = onMiniPlayerBackgroundChange,
                valueText = { style ->
                    when (style) {
                        MiniPlayerBackgroundStyle.THEME ->
                            stringResource(R.string.background_theme_color)
                        MiniPlayerBackgroundStyle.GRADIENT ->
                            stringResource(R.string.background_artwork_gradient)
                        MiniPlayerBackgroundStyle.COLOR_FLOW ->
                            stringResource(R.string.background_color_animation)
                        MiniPlayerBackgroundStyle.CAPSULE_STAR ->
                            stringResource(R.string.background_capsule_star)
                        MiniPlayerBackgroundStyle.NEBULA ->
                            stringResource(R.string.background_nebula)
                        MiniPlayerBackgroundStyle.GLASS ->
                            stringResource(R.string.background_glass)
                        MiniPlayerBackgroundStyle.CAPSULE_GLOW ->
                            stringResource(R.string.background_capsule_glow)
                    }
                },
            )
        }

        if (advancedSettings) {
        SwitchPreference(
            title = {
                Text(
                    stringResource(
                        R.string.hide_player_thumbnail,
                    ),
                )
            },
            description =
                stringResource(
                    R.string.hide_player_thumbnail_desc,
                ),
            icon = {
                Icon(
                    painterResource(
                        R.drawable.capsule_setting_image,
                    ),
                    null,
                )
            },
            checked =
                hidePlayerThumbnail,
            onCheckedChange =
                onHidePlayerThumbnailChange,
        )
        }

        if (advancedSettings) {
        CapsulePreviewPreference(SettingPreviewKind.CROP, cropThumbnailToSquare.toString(), enabled = true) {
            SwitchPreference(
                title = {
                    Text(
                        stringResource(
                            R.string.crop_thumbnail_to_square,
                        ),
                    )
                },
                description =
                    stringResource(
                        R.string.crop_thumbnail_to_square_desc,
                    ),
                icon = {
                    Icon(
                        painterResource(
                            R.drawable.capsule_setting_crop,
                        ),
                        null,
                    )
                },
                checked =
                    cropThumbnailToSquare,
                onCheckedChange =
                    onCropThumbnailToSquareChange,
            )
        }
        }

        if (advancedSettings) {
        CapsulePreviewPreference(SettingPreviewKind.SWIPE, swipeThumbnail.toString(), enabled = true) {
            SwitchPreference(
                title = {
                    Text(
                        stringResource(
                            R.string.enable_swipe_thumbnail,
                        ),
                    )
                },
                icon = {
                    Icon(
                        painterResource(
                            R.drawable.capsule_setting_gesture,
                        ),
                        null,
                    )
                },
                checked = swipeThumbnail,
                onCheckedChange =
                    onSwipeThumbnailChange,
            )
        }
        }

        if (advancedSettings) {
        AnimatedVisibility(
            swipeThumbnail,
        ) {
            var showSensitivityDialog by
                rememberSaveable {
                    mutableStateOf(false)
                }

            if (showSensitivityDialog) {
                var tempSensitivity by
                    remember {
                        mutableFloatStateOf(
                            swipeSensitivity,
                        )
                    }

                DefaultDialog(
                    onDismiss = {
                        tempSensitivity =
                            swipeSensitivity

                        showSensitivityDialog =
                            false
                    },
                    buttons = {
                        val closeDialog = LocalCapsuleModalClose.current
                        TextButton(
                            onClick = {
                                tempSensitivity =
                                    0.73f
                            },
                        ) {
                            Text(
                                stringResource(
                                    R.string.reset,
                                ),
                            )
                        }

                        Spacer(
                            modifier =
                                Modifier.weight(1f),
                        )

                        TextButton(
                            onClick = { closeDialog {
                                tempSensitivity =
                                    swipeSensitivity

                                showSensitivityDialog =
                                    false
                            } },
                        ) {
                            Text(
                                stringResource(
                                    android.R.string.cancel,
                                ),
                            )
                        }

                        TextButton(
                            onClick = { closeDialog {
                                onSwipeSensitivityChange(
                                    tempSensitivity,
                                )

                                showSensitivityDialog =
                                    false
                            } },
                        ) {
                            Text(
                                stringResource(
                                    android.R.string.ok,
                                ),
                            )
                        }
                    },
                ) {
                    Column(
                        horizontalAlignment =
                            Alignment.CenterHorizontally,
                        modifier =
                            Modifier.padding(16.dp),
                    ) {
                        Text(
                            text =
                                stringResource(
                                    R.string.swipe_sensitivity,
                                ),
                            style =
                                MaterialTheme.typography
                                    .headlineSmall,
                            modifier =
                                Modifier.padding(
                                    bottom = 16.dp,
                                ),
                        )

                        Text(
                            text =
                                stringResource(
                                    R.string.sensitivity_percentage,
                                    (tempSensitivity * 100)
                                        .roundToInt(),
                                ),
                            style =
                                MaterialTheme.typography
                                    .bodyLarge,
                            modifier =
                                Modifier.padding(
                                    bottom = 16.dp,
                                ),
                        )

                        Slider(
                            value = tempSensitivity,
                            onValueChange = {
                                tempSensitivity = it
                            },
                            valueRange = 0f..1f,
                            modifier =
                                Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            PreferenceEntry(
                title = {
                    Text(
                        stringResource(
                            R.string.swipe_sensitivity,
                        ),
                    )
                },
                description =
                    stringResource(
                        R.string.sensitivity_percentage,
                        (swipeSensitivity * 100)
                            .roundToInt(),
                    ),
                icon = {
                    Icon(
                        painterResource(
                            R.drawable.capsule_setting_gesture,
                        ),
                        null,
                    )
                },
                onClick = {
                    showSensitivityDialog = true
                },
            )
        }
        }

        /*
         * =========================
         * Lyrics
         * =========================
         */

        PreferenceGroupTitle(
            title =
                stringResource(
                    R.string.lyrics,
                ),
        )

        CapsulePreviewPreference(SettingPreviewKind.LYRIC_ALIGNMENT, lyricsPosition.name, enabled = true,
            choices = LyricsPosition.entries.map { it.name },
            onChoice = { selected -> onLyricsPositionChange(LyricsPosition.valueOf(selected)) },
        ) {
            EnumListPreference(
                title = {
                    Text(
                        stringResource(
                            R.string.lyrics_text_position,
                        ),
                    )
                },
                icon = {
                    Icon(
                        painterResource(
                            R.drawable.capsule_setting_align,
                        ),
                        null,
                    )
                },
                selectedValue =
                    lyricsPosition,
                onValueSelected =
                    onLyricsPositionChange,
                valueText = {
                    when (it) {
                        LyricsPosition.LEFT ->
                            stringResource(
                                R.string.left,
                            ).replaceFirstChar { it.lowercase() }
    
                        LyricsPosition.CENTER ->
                            stringResource(
                                R.string.center,
                            ).replaceFirstChar { it.lowercase() }
    
                        LyricsPosition.RIGHT ->
                            stringResource(
                                R.string.right,
                            ).replaceFirstChar { it.lowercase() }
                    }
                },
            )
        }

        SwitchPreference(
            title = {
                Text(stringResource(R.string.lyrics_use_player_theme))
            },
            description = stringResource(R.string.lyrics_use_player_theme_description),
            icon = {
                Icon(
                    painterResource(R.drawable.capsule_setting_lyrics),
                    null,
                )
            },
            checked = lyricsUsePlayerTheme,
            onCheckedChange = onLyricsUsePlayerThemeChange,
        )

        CapsulePreviewPreference(SettingPreviewKind.LYRICS, lyricsAnimation.name, enabled = true,
            choices = LyricsAnimationStyle.entries.map { it.name },
            onChoice = { selected -> onLyricsAnimationChange(LyricsAnimationStyle.valueOf(selected)) },
        ) {
            EnumListPreference(
                title = {
                    Text(
                        stringResource(
                            R.string.lyrics_animation_style,
                        ),
                    )
                },
                icon = {
                    Icon(
                        painterResource(
                            R.drawable.capsule_setting_lyrics,
                        ),
                        null,
                    )
                },
                selectedValue =
                    lyricsAnimation,
                onValueSelected =
                    onLyricsAnimationChange,
                valueText = {
                    when (it) {
                        LyricsAnimationStyle.NONE ->
                            stringResource(
                                R.string.none,
                            )
    
                        LyricsAnimationStyle.FADE ->
                            stringResource(
                                R.string.fade,
                            )
    
                        LyricsAnimationStyle.GLOW ->
                            stringResource(
                                R.string.glow,
                            )
    
                        LyricsAnimationStyle.SLIDE ->
                            stringResource(
                                R.string.slide,
                            )
    
                        LyricsAnimationStyle.KARAOKE ->
                            stringResource(
                                R.string.karaoke,
                            )
    
                        LyricsAnimationStyle.APPLE ->
                            stringResource(
                                R.string.apple_music_style,
                            )
    
                        LyricsAnimationStyle.ARCHIVE_TUNE ->
                            stringResource(
                                R.string.archive_tune_style,
                            )
                    }
                },
            )
        }

        if (advancedSettings) {
        CapsulePreviewPreference(SettingPreviewKind.LYRIC_SEEK, lyricsClick.toString(), enabled = true) {
            SwitchPreference(
                title = {
                    Text(
                        stringResource(
                            R.string.lyrics_click_change,
                        ),
                    )
                },
                icon = {
                    Icon(
                        painterResource(
                            R.drawable.capsule_setting_lyrics,
                        ),
                        null,
                    )
                },
                checked = lyricsClick,
                onCheckedChange =
                    onLyricsClickChange,
            )
        }
        }

        if (advancedSettings) {
        CapsulePreviewPreference(SettingPreviewKind.LYRIC_SCROLL, lyricsScroll.toString(), enabled = true) {
            SwitchPreference(
                title = {
                    Text(
                        stringResource(
                            R.string.lyrics_auto_scroll,
                        ),
                    )
                },
                icon = {
                    Icon(
                        painterResource(
                            R.drawable.capsule_setting_lyrics,
                        ),
                        null,
                    )
                },
                checked = lyricsScroll,
                onCheckedChange =
                    onLyricsScrollChange,
            )
        }
        }

        var showLyricsTextSizeDialog by
            rememberSaveable {
                mutableStateOf(false)
            }

        if (advancedSettings && showLyricsTextSizeDialog) {
            var tempTextSize by
                remember {
                    mutableFloatStateOf(
                        lyricsTextSize,
                    )
                }

            DefaultDialog(
                onDismiss = {
                    tempTextSize =
                        lyricsTextSize

                    showLyricsTextSizeDialog =
                        false
                },
                buttons = {
                    val closeDialog = LocalCapsuleModalClose.current
                    TextButton(
                        onClick = {
                            tempTextSize = 24f
                        },
                    ) {
                        Text(
                            stringResource(
                                R.string.reset,
                            ),
                        )
                    }

                    Spacer(
                        modifier =
                            Modifier.weight(1f),
                    )

                    TextButton(
                        onClick = { closeDialog {
                            tempTextSize =
                                lyricsTextSize

                            showLyricsTextSizeDialog =
                                false
                        } },
                    ) {
                        Text(
                            stringResource(
                                android.R.string.cancel,
                            ),
                        )
                    }

                    TextButton(
                        onClick = { closeDialog {
                            onLyricsTextSizeChange(
                                tempTextSize,
                            )

                            showLyricsTextSizeDialog =
                                false
                        } },
                    ) {
                        Text(
                            stringResource(
                                android.R.string.ok,
                            ),
                        )
                    }
                },
            ) {
                Column(
                    horizontalAlignment =
                        Alignment.CenterHorizontally,
                    modifier =
                        Modifier.padding(16.dp),
                ) {
                    Text(
                        text =
                            stringResource(
                                R.string.lyrics_text_size,
                            ),
                        style =
                            MaterialTheme.typography
                                .headlineSmall,
                        modifier =
                            Modifier.padding(
                                bottom = 16.dp,
                            ),
                    )

                    Text(
                        text =
                            "${tempTextSize.roundToInt()} sp",
                        style =
                            MaterialTheme.typography
                                .bodyLarge,
                        modifier =
                            Modifier.padding(
                                bottom = 16.dp,
                            ),
                    )

                    Slider(
                        value = tempTextSize,
                        onValueChange = {
                            tempTextSize = it
                        },
                        valueRange = 16f..36f,
                        steps = 19,
                        modifier =
                            Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (advancedSettings) {
        PreferenceEntry(
            title = {
                Text(
                    stringResource(
                        R.string.lyrics_text_size,
                    ),
                )
            },
            description =
                "${lyricsTextSize.roundToInt()} sp",
            icon = {
                Icon(
                    painterResource(
                        R.drawable.capsule_setting_text,
                    ),
                    null,
                )
            },
            onClick = {
                showLyricsTextSizeDialog = true
            },
        )
        }

        var showLyricsLineSpacingDialog by
            rememberSaveable {
                mutableStateOf(false)
            }

        if (advancedSettings && showLyricsLineSpacingDialog) {
            var tempLineSpacing by
                remember {
                    mutableFloatStateOf(
                        lyricsLineSpacing,
                    )
                }

            DefaultDialog(
                onDismiss = {
                    tempLineSpacing =
                        lyricsLineSpacing

                    showLyricsLineSpacingDialog =
                        false
                },
                buttons = {
                    val closeDialog = LocalCapsuleModalClose.current
                    TextButton(
                        onClick = {
                            tempLineSpacing = 1.3f
                        },
                    ) {
                        Text(
                            stringResource(
                                R.string.reset,
                            ),
                        )
                    }

                    Spacer(
                        modifier =
                            Modifier.weight(1f),
                    )

                    TextButton(
                        onClick = { closeDialog {
                            tempLineSpacing =
                                lyricsLineSpacing

                            showLyricsLineSpacingDialog =
                                false
                        } },
                    ) {
                        Text(
                            stringResource(
                                android.R.string.cancel,
                            ),
                        )
                    }

                    TextButton(
                        onClick = { closeDialog {
                            onLyricsLineSpacingChange(
                                tempLineSpacing,
                            )

                            showLyricsLineSpacingDialog =
                                false
                        } },
                    ) {
                        Text(
                            stringResource(
                                android.R.string.ok,
                            ),
                        )
                    }
                },
            ) {
                Column(
                    horizontalAlignment =
                        Alignment.CenterHorizontally,
                    modifier =
                        Modifier.padding(16.dp),
                ) {
                    Text(
                        text =
                            stringResource(
                                R.string.lyrics_line_spacing,
                            ),
                        style =
                            MaterialTheme.typography
                                .headlineSmall,
                        modifier =
                            Modifier.padding(
                                bottom = 16.dp,
                            ),
                    )

                    Text(
                        text =
                            "${
                                String.format(
                                    "%.1f",
                                    tempLineSpacing,
                                )
                            }x",
                        style =
                            MaterialTheme.typography
                                .bodyLarge,
                        modifier =
                            Modifier.padding(
                                bottom = 16.dp,
                            ),
                    )

                    Slider(
                        value = tempLineSpacing,
                        onValueChange = {
                            tempLineSpacing = it
                        },
                        valueRange = 1.0f..2.0f,
                        steps = 19,
                        modifier =
                            Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (advancedSettings) {
        PreferenceEntry(
            title = {
                Text(
                    stringResource(
                        R.string.lyrics_line_spacing,
                    ),
                )
            },
            description =
                "${
                    String.format(
                        "%.1f",
                        lyricsLineSpacing,
                    )
                }x",
            icon = {
                Icon(
                    painterResource(
                        R.drawable.capsule_setting_text,
                    ),
                    null,
                )
            },
            onClick = {
                showLyricsLineSpacingDialog = true
            },
        )
        }

        /*
         * =========================
         * Misc
         * =========================
         */

        if (advancedSettings) {
        PreferenceGroupTitle(
            title =
                stringResource(
                    R.string.misc,
                ),
        )
        }

        if (advancedSettings) {
        EnumListPreference(
            title = {
                Text(
                    stringResource(
                        R.string.default_open_tab,
                    ),
                )
            },
            icon = {
                Icon(
                    painterResource(
                        R.drawable.capsule_setting_navigation,
                    ),
                    null,
                )
            },
            selectedValue =
                defaultOpenTab,
            onValueSelected =
                onDefaultOpenTabChange,
            valueText = {
                when (it) {
                    NavigationTab.HOME ->
                        stringResource(
                            R.string.home,
                        )

                    NavigationTab.SEARCH ->
                        stringResource(
                            R.string.search,
                        )

                    NavigationTab.LIBRARY ->
                        stringResource(
                            R.string.filter_library,
                        )
                }
            },
        )
        }

        if (advancedSettings) {
        ListPreference(
            title = {
                Text(
                    stringResource(
                        R.string.default_lib_chips,
                    ),
                )
            },
            icon = {
                Icon(
                    painterResource(
                        R.drawable.capsule_setting_library,
                    ),
                    null,
                )
            },
            selectedValue = defaultChip,
            values =
                listOf(
                    LibraryFilter.LIBRARY,
                    LibraryFilter.PLAYLISTS,
                    LibraryFilter.SONGS,
                    LibraryFilter.ALBUMS,
                    LibraryFilter.ARTISTS,
                ),
            valueText = {
                when (it) {
                    LibraryFilter.SONGS ->
                        stringResource(
                            R.string.songs,
                        )

                    LibraryFilter.ARTISTS ->
                        stringResource(
                            R.string.artists,
                        )

                    LibraryFilter.ALBUMS ->
                        stringResource(
                            R.string.albums,
                        )

                    LibraryFilter.PLAYLISTS ->
                        stringResource(
                            R.string.playlists,
                        )

                    LibraryFilter.LIBRARY ->
                        stringResource(
                            R.string.filter_library,
                        )
                }
            },
            onValueSelected =
                onDefaultChipChange,
        )
        }

        if (advancedSettings) {
        SwitchPreference(
            title = {
                Text(
                    stringResource(
                        R.string.show_tags_in_library,
                    ),
                )
            },
            description =
                stringResource(
                    R.string.show_tags_in_library_desc,
                ),
            icon = {
                Icon(
                    painterResource(
                        R.drawable.capsule_setting_library,
                    ),
                    null,
                )
            },
            checked =
                showTagsInLibrary,
            onCheckedChange =
                onShowTagsInLibraryChange,
        )
        }

        if (advancedSettings) {
        CapsulePreviewPreference(SettingPreviewKind.QUEUE_SWIPE, swipeToSong.toString()) {
            SwitchPreference(
                title = {
                    Text(
                        stringResource(
                            R.string.swipe_song_to_add,
                        ),
                    )
                },
                icon = {
                    Icon(
                        painterResource(
                            R.drawable.capsule_setting_gesture,
                        ),
                        null,
                    )
                },
                checked = swipeToSong,
                onCheckedChange =
                    onSwipeToSongChange,
            )
        }
        }

        if (advancedSettings) {
        CapsulePreviewPreference(SettingPreviewKind.NAVIGATION, slimNav.toString(), enabled = true) {
            SwitchPreference(
                title = {
                    Text(
                        stringResource(
                            R.string.slim_navbar,
                        ),
                    )
                },
                icon = {
                    Icon(
                        painterResource(
                            R.drawable.capsule_setting_navigation,
                        ),
                        null,
                    )
                },
                checked = slimNav,
                onCheckedChange =
                    onSlimNavChange,
            )
        }
        }

        if (advancedSettings) {
        EnumListPreference(
            title = {
                Text(
                    stringResource(
                        R.string.grid_cell_size,
                    ),
                )
            },
            icon = {
                Icon(
                    painterResource(
                        R.drawable.capsule_setting_grid,
                    ),
                    null,
                )
            },
            selectedValue = gridItemSize,
            onValueSelected =
                onGridItemSizeChange,
            valueText = {
                when (it) {
                    GridItemSize.BIG ->
                        stringResource(
                            R.string.big,
                        )

                    GridItemSize.SMALL ->
                        stringResource(
                            R.string.small,
                        )
                }
            },
        )
        }

        /*
         * =========================
         * Auto playlists
         * =========================
         */

        if (advancedSettings) {
        PreferenceGroupTitle(
            title =
                stringResource(
                    R.string.auto_playlists,
                ),
        )
        }

        if (advancedSettings) {
        SwitchPreference(
            title = {
                Text(
                    stringResource(
                        R.string.show_liked_playlist,
                    ),
                )
            },
            icon = {
                Icon(
                    painterResource(
                        R.drawable.capsule_setting_heart,
                    ),
                    null,
                )
            },
            checked =
                showLikedPlaylist,
            onCheckedChange =
                onShowLikedPlaylistChange,
        )
        }

        if (advancedSettings) {
        SwitchPreference(
            title = {
                Text(
                    stringResource(
                        R.string.show_downloaded_playlist,
                    ),
                )
            },
            icon = {
                Icon(
                    painterResource(
                        R.drawable.capsule_setting_download,
                    ),
                    null,
                )
            },
            checked =
                showDownloadedPlaylist,
            onCheckedChange =
                onShowDownloadedPlaylistChange,
        )
        }

        if (advancedSettings) {
        SwitchPreference(
            title = {
                Text(
                    stringResource(
                        R.string.show_top_playlist,
                    ),
                )
            },
            icon = {
                Icon(
                    painterResource(
                        R.drawable.capsule_setting_trend,
                    ),
                    null,
                )
            },
            checked =
                showTopPlaylist,
            onCheckedChange =
                onShowTopPlaylistChange,
        )
        }

        if (advancedSettings) {
        SwitchPreference(
            title = {
                Text(
                    stringResource(
                        R.string.show_cached_playlist,
                    ),
                )
            },
            icon = {
                Icon(
                    painterResource(
                        R.drawable.capsule_setting_storage,
                    ),
                    null,
                )
            },
            checked =
                showCachedPlaylist,
            onCheckedChange =
                onShowCachedPlaylistChange,
        )
        }

        // Preserve the old safe scroll range without cutting the backdrop off above the player.
        Spacer(Modifier.height(playerAwareBottomPadding))
    }

    CapsuleSettingsTopBar(navController, stringResource(R.string.appearance))
}

enum class DarkMode {
    ON,
    OFF,
    AUTO,
}

enum class NavigationTab {
    HOME,
    SEARCH,
    LIBRARY,
}

enum class LyricsPosition {
    LEFT,
    CENTER,
    RIGHT,
}
