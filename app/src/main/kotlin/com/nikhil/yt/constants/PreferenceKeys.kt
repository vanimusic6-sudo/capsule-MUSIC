/*
 * Velune - by Nikhil
 * Nikhil
 * Licensed Under GPL-3.0
 */


package com.nikhil.yt.constants

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.LocalDateTime
import java.time.ZoneOffset

val DynamicThemeKey = booleanPreferencesKey("dynamicTheme")
val CustomThemeColorKey = stringPreferencesKey("customThemeColor")
val DarkModeKey = stringPreferencesKey("darkMode")
val PureBlackKey = booleanPreferencesKey("pureBlack")
val DefaultOpenTabKey = stringPreferencesKey("defaultOpenTab")
val SlimNavBarKey = booleanPreferencesKey("slimNavBar")
val GridItemsSizeKey = stringPreferencesKey("gridItemSize")
val SwipeToSongKey = booleanPreferencesKey("SwipeToSong")
val UseNewLibraryDesignKey = booleanPreferencesKey("useNewLibraryDesign")
val HidePlayerThumbnailKey = booleanPreferencesKey("hidePlayerThumbnail")
val CropThumbnailToSquareKey = booleanPreferencesKey("cropThumbnailToSquare")
val DisableBlurKey = booleanPreferencesKey("disableBlur")

const val SYSTEM_DEFAULT = "SYSTEM_DEFAULT"
val AppLanguageKey = stringPreferencesKey("appLanguage")
val ContentLanguageKey = stringPreferencesKey("contentLanguage")
val ContentCountryKey = stringPreferencesKey("contentCountry")
val DebugLoggingEnabledKey = booleanPreferencesKey("debugLoggingEnabled")
val EnableLrcLibKey = booleanPreferencesKey("enableLrclib")
val EnableBetterLyricsKey = booleanPreferencesKey("enableBetterLyrics")
val EnableBetterLyricsPortatoKey = booleanPreferencesKey("enableBetterLyricsPortato")
val EnableYouTubeSyncedLyricsKey = booleanPreferencesKey("enableYouTubeSyncedLyrics")
val EnableYouTubePlainLyricsKey = booleanPreferencesKey("enableYouTubePlainLyrics")
val EnableBinimumLyricsKey = booleanPreferencesKey("enableBinimumLyrics")
val EnableSimpMusicKey = booleanPreferencesKey("enableSimpMusic")
val EnableKuGouLyricsKey = booleanPreferencesKey("enableKuGouLyrics")
val EnableLyricsPlusKey = booleanPreferencesKey("enableLyricsPlus")

/**
 * On by default: it asks nothing of anybody and answers for tracks the western sources do not have.
 */
val EnableNetEaseKey = booleanPreferencesKey("enableNetEase")

/**
 * Enabled for new installations by release preference. Existing users keep
 * their saved choice; relay and retrieval logic are unchanged.
 */
/** UI-only choice: never changes playback or rewrites other preferences. */
val SettingsAdvancedModeKey = booleanPreferencesKey("settingsAdvancedModeV1")
/** Set only when the first developer-mode warning is acknowledged. */
val SettingsAdvancedWarningSeenKey = booleanPreferencesKey("settingsAdvancedWarningSeenV1")
val HideExplicitKey = booleanPreferencesKey("hideExplicit")
/** Global opt-in kill switch: when false no experimental provider is queried or shown. */
val ExperimentalSourcesEnabledKey = booleanPreferencesKey("experimentalSourcesEnabledV1")
/** Independent of the experimental opt-in: a user controls what feeds their Home. */
val HomeFeedSourcesKey = stringPreferencesKey("capsuleHomeFeedSourcesV1")
val ProxyEnabledKey = booleanPreferencesKey("proxyEnabled")
val ProxyUrlKey = stringPreferencesKey("proxyUrl")
val ProxyTypeKey = stringPreferencesKey("proxyType")
val StreamBypassProxyKey = booleanPreferencesKey("streamBypassProxy")
val YtmSyncKey = booleanPreferencesKey("ytmSync")
val SelectedYtmPlaylistsKey = stringPreferencesKey("ytm_selected_playlists")

val TogetherDisplayNameKey = stringPreferencesKey("together_display_name")
val TogetherClientIdKey = stringPreferencesKey("together_client_id")
val TogetherDefaultPortKey = intPreferencesKey("together_default_port")
val TogetherAllowGuestsToAddTracksKey = booleanPreferencesKey("together_allow_guests_add_tracks")
val TogetherAllowGuestsToControlPlaybackKey = booleanPreferencesKey("together_allow_guests_control_playback")
val TogetherRequireHostApprovalToJoinKey = booleanPreferencesKey("together_require_host_approval_to_join")
val TogetherLastJoinLinkKey = stringPreferencesKey("together_last_join_link")
val TogetherWelcomeShownKey = booleanPreferencesKey("together_welcome_shown")

// ListenBrainz scrobbling
val ListenBrainzEnabledKey = booleanPreferencesKey("listenbrainz_enabled")
val ListenBrainzTokenKey = stringPreferencesKey("listenbrainz_token")

// Last.fm scrobbling
val LastFMSessionKey = stringPreferencesKey("lastfmSession")
val LastFMUsernameKey = stringPreferencesKey("lastfmUsername")
val EnableLastFMScrobblingKey = booleanPreferencesKey("lastfmScrobblingEnable")
val LastFMUseNowPlaying = booleanPreferencesKey("lastfmUseNowPlaying")
val ScrobbleDelayPercentKey = floatPreferencesKey("scrobbleDelayPercent")
val ScrobbleMinSongDurationKey = intPreferencesKey("scrobbleMinSongDuration")
val ScrobbleDelaySecondsKey = intPreferencesKey("scrobbleDelaySeconds")

val AudioQualityKey = stringPreferencesKey("audioQuality")

val NetworkMeteredKey = booleanPreferencesKey("networkMetered")

enum class AudioQuality {
    AUTO,
    HIGH,
    HIGHEST,
    LOW,
    // Legacy saved value/internal MP4 compatibility override; never exposed as a quality tier.
    AAC,
}

val PlayerStreamClientKey = stringPreferencesKey("playerStreamClient")

enum class PlayerStreamClient {
    ANDROID_VR,
    WEB_REMIX,
    IOS,
    MOBILE,
    TVHTML5,
    ANDROID_MUSIC,
}

val PersistentQueueKey = booleanPreferencesKey("persistentQueue")
val PermanentShuffleKey = booleanPreferencesKey("permanentShuffle")
val SkipSilenceKey = booleanPreferencesKey("skipSilence")
val SponsorBlockAudioKey = booleanPreferencesKey("sponsorBlockAudioV1")
val AudioNormalizationKey = booleanPreferencesKey("audioNormalization")
/** Adds an uncalibrated *software* output ceiling when headphones are used. */
val SafeListeningEnabledKey = booleanPreferencesKey("safeListeningEnabled")
/** Short, voluntary accessibility override. Never used as an acoustic dBA value. */
val SafeListeningOverrideUntilMsKey = longPreferencesKey("safeListeningOverrideUntilMs")
val AudioOffload = booleanPreferencesKey("audioOffload")
val PreferAacAudioKey = booleanPreferencesKey("preferAacAudio")
val AudioCrossfadeDurationKey = intPreferencesKey("audioCrossfadeDuration")
val AutoLoadMoreKey = booleanPreferencesKey("autoLoadMore")
val AutoDownloadOnLikeKey = booleanPreferencesKey("autoDownloadOnLike")
val AutoSkipNextOnErrorKey = booleanPreferencesKey("autoSkipNextOnError")
val PauseOnDeviceMuteKey = booleanPreferencesKey("pauseOnDeviceMute")
val AutoStartOnBluetoothKey = booleanPreferencesKey("autoStartOnBluetooth")
val StopMusicOnTaskClearKey = booleanPreferencesKey("stopMusicOnTaskClear")
val ArtistSeparatorsKey = stringPreferencesKey("artistSeparators")
val PlaylistTagsFilterKey = stringPreferencesKey("playlistTagsFilter")
val ShowTagsInLibraryKey = booleanPreferencesKey("showTagsInLibrary")

val EqualizerEnabledKey = booleanPreferencesKey("equalizerEnabled")
val CapsuleKaraokeEnabledKey = booleanPreferencesKey("capsuleKaraokeEnabledV1")
val SoundStudioSpeedKey = floatPreferencesKey("soundStudioSpeed")
val SoundStudioPitchKey = floatPreferencesKey("soundStudioPitch")
val SoundStudioTempoVariantKey = stringPreferencesKey("soundStudioTempoVariant")
val SoundStudioMixerKey = stringPreferencesKey("soundStudioMixer")
val EqualizerBandLevelsMbKey = stringPreferencesKey("equalizerBandLevelsMb")
val EqualizerCurveIntensityPercentKey = intPreferencesKey("equalizerCurveIntensityPercent")
val EqualizerMusicalBalanceKey = booleanPreferencesKey("equalizerMusicalBalance")
val EqualizerOutputGainEnabledKey = booleanPreferencesKey("equalizerOutputGainEnabled")
val EqualizerOutputGainMbKey = intPreferencesKey("equalizerOutputGainMb")
val EqualizerBassBoostEnabledKey = booleanPreferencesKey("equalizerBassBoostEnabled")
val EqualizerBassBoostStrengthKey = intPreferencesKey("equalizerBassBoostStrength")
val EqualizerVirtualizerEnabledKey = booleanPreferencesKey("equalizerVirtualizerEnabled")
val EqualizerVirtualizerStrengthKey = intPreferencesKey("equalizerVirtualizerStrength")
val EqualizerSelectedProfileIdKey = stringPreferencesKey("equalizerSelectedProfileId")
val EqualizerCustomProfilesJsonKey = stringPreferencesKey("equalizerCustomProfilesJson")

val MaxImageCacheSizeKey = intPreferencesKey("maxImageCacheSize")
val SmartTrimmerKey = booleanPreferencesKey("smartTrimmer")
val MaxSongCacheSizeKey = intPreferencesKey("maxSongCacheSize")
val PauseListenHistoryKey = booleanPreferencesKey("pauseListenHistory")
val PauseSearchHistoryKey = booleanPreferencesKey("pauseSearchHistory")
val DisableScreenshotKey = booleanPreferencesKey("disableScreenshot")

val DiscordTokenKey = stringPreferencesKey("discordToken")
val DiscordInfoDismissedKey = booleanPreferencesKey("discordInfoDismissed")
val DiscordUsernameKey = stringPreferencesKey("discordUsername")
val DiscordNameKey = stringPreferencesKey("discordName")
val EnableDiscordRPCKey = booleanPreferencesKey("discordRPCEnable")
// Discord activity customization keys
val DiscordActivityNameKey = stringPreferencesKey("discordActivityName")
val DiscordActivityDetailsKey = stringPreferencesKey("discordActivityDetails")
val DiscordActivityStateKey = stringPreferencesKey("discordActivityState")
// Custom button labels and urls for Discord activity buttons
val DiscordActivityButton1LabelKey = stringPreferencesKey("discordActivityButton1Label")
val DiscordActivityButton1UrlSourceKey = stringPreferencesKey("discordActivityButton1UrlSource")
val DiscordActivityButton1CustomUrlKey = stringPreferencesKey("discordActivityButton1CustomUrl")
val DiscordActivityButton2LabelKey = stringPreferencesKey("discordActivityButton2Label")
val DiscordActivityButton2UrlSourceKey = stringPreferencesKey("discordActivityButton2UrlSource")
val DiscordActivityButton2CustomUrlKey = stringPreferencesKey("discordActivityButton2CustomUrl")
val DiscordActivityButton1EnabledKey = booleanPreferencesKey("discordActivityButton1Enabled")
val DiscordActivityButton2EnabledKey = booleanPreferencesKey("discordActivityButton2Enabled")
val DiscordShowWhenPausedKey = booleanPreferencesKey("discordShowWhenPaused")
// Activity type for Discord presence (PLAYING, STREAMING, LISTENING, WATCHING, COMPETING)
val DiscordActivityTypeKey = stringPreferencesKey("discordActivityType")
val DiscordPresenceIntervalValueKey = intPreferencesKey("discordPresenceIntervalValue")
val DiscordPresenceIntervalUnitKey = stringPreferencesKey("discordPresenceIntervalUnit") // "S", "M", "H"
val DiscordPresenceStatusKey = stringPreferencesKey("discordPresenceStatus") // "ONLINE", "IDLE", "DND", "INVISIBLE"

// Discord image selection keys
// Values for type keys: "thumbnail", "artist", "appicon", "custom"
val DiscordLargeImageTypeKey = stringPreferencesKey("discordLargeImageType")
val DiscordLargeTextSourceKey = stringPreferencesKey("discordLargeTextSource")
val DiscordLargeTextCustomKey = stringPreferencesKey("discordLargeTextCustom")
val DiscordLargeImageCustomUrlKey = stringPreferencesKey("discordLargeImageCustomUrl")
val DiscordSmallImageTypeKey = stringPreferencesKey("discordSmallImageType")
val DiscordSmallImageCustomUrlKey = stringPreferencesKey("discordSmallImageCustomUrl")
// Activity platform (discord client platform) selection
val DiscordActivityPlatformKey = stringPreferencesKey("discordActivityPlatform")

val TranslatorContextsKey = stringPreferencesKey("translatorContexts")
val TranslatorTargetLangKey = stringPreferencesKey("translatorTargetLang")
val EnableTranslatorKey = booleanPreferencesKey("enableTranslator")

val ChipSortTypeKey = stringPreferencesKey("chipSortType")
val SongSortTypeKey = stringPreferencesKey("songSortType")
val SongSortDescendingKey = booleanPreferencesKey("songSortDescending")
val PlaylistSongSortTypeKey = stringPreferencesKey("playlistSongSortType")
val PlaylistSongSortDescendingKey = booleanPreferencesKey("playlistSongSortDescending")
val AutoPlaylistSongSortTypeKey = stringPreferencesKey("autoPlaylistSongSortType")
val AutoPlaylistSongSortDescendingKey = booleanPreferencesKey("autoPlaylistSongSortDescending")
val ArtistSortTypeKey = stringPreferencesKey("artistSortType")
val ArtistSortDescendingKey = booleanPreferencesKey("artistSortDescending")
val AlbumSortTypeKey = stringPreferencesKey("albumSortType")
val AlbumSortDescendingKey = booleanPreferencesKey("albumSortDescending")
val PlaylistSortTypeKey = stringPreferencesKey("playlistSortType")
val PlaylistSortDescendingKey = booleanPreferencesKey("playlistSortDescending")
val ArtistSongSortTypeKey = stringPreferencesKey("artistSongSortType")
val ArtistSongSortDescendingKey = booleanPreferencesKey("artistSongSortDescending")
val MixSortTypeKey = stringPreferencesKey("mixSortType")
val MixSortDescendingKey = booleanPreferencesKey("albumSortDescending")

val SongFilterKey = stringPreferencesKey("songFilter")
val ArtistFilterKey = stringPreferencesKey("artistFilter")
val AlbumFilterKey = stringPreferencesKey("albumFilter")

val ArtistViewTypeKey = stringPreferencesKey("artistViewType")
val AlbumViewTypeKey = stringPreferencesKey("albumViewType")
val PlaylistViewTypeKey = stringPreferencesKey("playlistViewType")

val PlaylistEditLockKey = booleanPreferencesKey("playlistEditLock")
val QuickPicksKey = stringPreferencesKey("discover")
/** The old single-choice setting. Still read once, to seed the order on upgrade. */
val PreferredLyricsProviderKey = stringPreferencesKey("lyricsProvider")

/** The order providers are tried in, comma separated. See [LyricsProviderOrder]. */
val LyricsProviderOrderKey = stringPreferencesKey("lyricsProviderOrder")

/**
 * Milliseconds added to the playback position before a lyric line is chosen.
 *
 * Positive shows lines earlier, which is the correction for a file that lags; negative shows them
 * later, for one that runs ahead. Synced lyrics are pinned to timestamps, so there is no scroll
 * speed to change — a whole file being early or late is a constant offset, and this is it.
 */
val LyricsSyncOffsetKey = intPreferencesKey("lyricsSyncOffsetMs")
val QueueEditLockKey = booleanPreferencesKey("queueEditLock")

val ShowLikedPlaylistKey = booleanPreferencesKey("show_liked_playlist")
val ShowDownloadedPlaylistKey = booleanPreferencesKey("show_downloaded_playlist")
val ShowTopPlaylistKey = booleanPreferencesKey("show_top_playlist")
val ShowCachedPlaylistKey = booleanPreferencesKey("show_cached_playlist")

enum class LibraryViewType {
    LIST,
    GRID,
    ;

    fun toggle() =
        when (this) {
            LIST -> GRID
            GRID -> LIST
        }
}

enum class SongFilter {
    LIBRARY,
    LIKED,
    DOWNLOADED
}

enum class ArtistFilter {
    LIBRARY,
    LIKED
}

enum class AlbumFilter {
    LIBRARY,
    LIKED,
    DOWNLOADED,
    DOWNLOADED_FULL
}

enum class SongSortType {
    CREATE_DATE,
    NAME,
    ARTIST,
    PLAY_TIME,
}

enum class PlaylistSongSortType {
    CUSTOM,
    CREATE_DATE,
    NAME,
    ARTIST,
    PLAY_TIME,
}

enum class AutoPlaylistSongSortType {
    CREATE_DATE,
    NAME,
    ARTIST,
    PLAY_TIME,
}

enum class ArtistSortType {
    CREATE_DATE,
    NAME,
    SONG_COUNT,
    PLAY_TIME,
}

enum class ArtistSongSortType {
    CREATE_DATE,
    NAME,
    PLAY_TIME,
}

enum class AlbumSortType {
    CREATE_DATE,
    NAME,
    ARTIST,
    YEAR,
    SONG_COUNT,
    LENGTH,
    PLAY_TIME,
}

enum class PlaylistSortType {
    CREATE_DATE,
    NAME,
    SONG_COUNT,
    LAST_UPDATED,
    CUSTOM,
}

enum class MixSortType {
    CREATE_DATE,
    NAME,
    LAST_UPDATED,
}

enum class GridItemSize {
    BIG,
    SMALL,
}

enum class MyTopFilter {
    ALL_TIME,
    DAY,
    WEEK,
    MONTH,
    YEAR,
    ;

    fun toTimeMillis(): Long =
        when (this) {
            DAY ->
                LocalDateTime
                    .now()
                    .minusDays(1)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()

            WEEK ->
                LocalDateTime
                    .now()
                    .minusWeeks(1)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()

            MONTH ->
                LocalDateTime
                    .now()
                    .minusMonths(1)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()

            YEAR ->
                LocalDateTime
                    .now()
                    .minusMonths(12)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()

            ALL_TIME -> 0
        }
}

enum class QuickPicks {
    QUICK_PICKS,
    LAST_LISTEN,
}

enum class PreferredLyricsProvider {
    LRCLIB,
    BETTER_LYRICS,
}

enum class CapsulePlayerDesign {
    LIGHT,

    /** Artwork edge to edge, controls that leave after four idle seconds and return on a touch. */
    IMMERSIVE,
}

enum class PlayerBackgroundStyle {
    CAPSULE_STAR,
    GLOW_ANIMATED,
    NEBULA,
    DEFAULT,
    GRADIENT,
    COLORING,
    GLOW,
    CAPSULE_GLOW,
    SCENE_LIGHT,
}

enum class MiniPlayerBackgroundStyle {
    CAPSULE_STAR,
    COLOR_FLOW,
    NEBULA,
    GRADIENT,
    GLASS,
    THEME,
    CAPSULE_GLOW,
}


val LyricsBackgroundStyleKey = stringPreferencesKey("lyricsBackgroundStyle")
val LyricsUsePlayerThemeKey = booleanPreferencesKey("lyricsUsePlayerTheme")
/** Optional Spotify-like scrollable lyrics card below the player, default off. */
val CapsuleScrollToLyricsKey = booleanPreferencesKey("capsuleScrollToLyricsV1")
enum class LyricsBackgroundStyle {
    SOLID,
    CAPSULE_STAR,
    CAPSULE_GLOW,
    NEBULA,
    ARTWORK_GRADIENT,
    /** Runtime-only style used by Lyrics when the full player is Immersive/Coloring. */
    COLORING,
}

val LyricsAnimationStyleKey = stringPreferencesKey("lyricsAnimationStyle")
enum class LyricsAnimationStyle {
    NONE,
    FADE,
    GLOW,
    SLIDE,
    KARAOKE,
    APPLE,
    ARCHIVE_TUNE,
    BRACCATO,
}

val LyricsTextSizeKey = floatPreferencesKey("lyricsTextSize")
val LyricsLineSpacingKey = floatPreferencesKey("lyricsLineSpacing")

val TopSize = stringPreferencesKey("topSize")
val HistoryDuration = floatPreferencesKey("historyDuration")

val PlayerBackgroundStyleKey = stringPreferencesKey("playerBackgroundStyle")
/** False by default: video frame readback is an optional battery trade-off. */
val CapsuleVideoAmbientBackgroundKey = booleanPreferencesKey("capsuleVideoAmbientBackgroundV1")
val CapsulePlayerDesignKey = stringPreferencesKey("capsulePlayerDesign")
val CapsuleLightLyricLineKey = booleanPreferencesKey("capsuleLightLyricLine")
/** Enables long-press block reordering only on the Capsule Light full player. */
val CapsuleLightEditEnabledKey = booleanPreferencesKey("capsuleLightEditEnabled")

/** Comma-separated Light container names. Kept as a string so migrations stay trivial. */
val CapsuleLightLayoutOrderKey = stringPreferencesKey("capsuleLightLayoutOrder")

/**
 * Persistent crash guard for an unfinished editing session.
 *
 * If a fresh process sees this bit while the editor is still enabled, the previous process ended
 * before the user finished editing and the Light layout is restored to its base order.
 */
val CapsuleLightEditSessionActiveKey = booleanPreferencesKey("capsuleLightEditSessionActive")

/** Order of elements inside the original Light containers. */
val CapsuleLightMetadataOrderKey = stringPreferencesKey("capsuleLightMetadataOrder")
val CapsuleLightModeOrderKey = stringPreferencesKey("capsuleLightModeOrder")
val CapsuleLightAvOrderKey = stringPreferencesKey("capsuleLightAvOrder")
val CapsuleLightTransportOrderKey = stringPreferencesKey("capsuleLightTransportOrder")

/** Relative artwork size. 1f is the untouched Light artwork. */
val CapsuleLightArtworkWidthScaleKey = floatPreferencesKey("capsuleLightArtworkWidthScale")
val CapsuleLightArtworkHeightScaleKey = floatPreferencesKey("capsuleLightArtworkHeightScale")
/** Per-container free vertical spacing for the Light clay editor. */
val CapsuleLightBlockGapsKey = stringPreferencesKey("capsuleLightBlockGaps")
/** Position-based v2 canvas. Distinct key so the old gap editor cannot corrupt it. */
val CapsuleLightCanvasPositionsKey = stringPreferencesKey("capsuleLightCanvasPositionsV2")

/** Immersive editor state is intentionally independent from Light. */
val CapsuleImmersiveEditEnabledKey = booleanPreferencesKey("capsuleImmersiveEditEnabled")
val CapsuleImmersiveLayoutOrderKey = stringPreferencesKey("capsuleImmersiveLayoutOrder")
val CapsuleImmersiveCanvasPositionsKey = stringPreferencesKey("capsuleImmersiveCanvasPositionsV2")
val CapsuleImmersiveMetadataOrderKey = stringPreferencesKey("capsuleImmersiveMetadataOrder")
val CapsuleImmersiveModeOrderKey = stringPreferencesKey("capsuleImmersiveModeOrder")
val CapsuleImmersiveAvOrderKey = stringPreferencesKey("capsuleImmersiveAvOrder")
val CapsuleImmersiveTransportOrderKey = stringPreferencesKey("capsuleImmersiveTransportOrder")

/** Which Capsule screen the customization hub is editing. */
val CapsuleCustomizeTargetKey = stringPreferencesKey("capsuleCustomizeTarget")

enum class CapsuleCustomizeTarget {
    LIGHT,
    IMMERSIVE,
}

/**
 * False until the welcome flow has been finished or skipped once.
 *
 * Lives in DataStore, which a clean install starts empty, so the flow appears on a genuinely first
 * launch and never again — not on an update, not on a restart, not when the caches are cleared.
 */
val OnboardingCompletedKey = booleanPreferencesKey("onboardingCompleted")
val MiniPlayerBackgroundStyleKey = stringPreferencesKey("capsuleMiniPlayerBackgroundStyle")
val LyricsTextPositionKey = stringPreferencesKey("lyricsTextPosition")
val LyricsClickKey = booleanPreferencesKey("lyricsClick")
val LyricsScrollKey = booleanPreferencesKey("lyricsScrollKey")
val LyricsRomanizeJapaneseKey = booleanPreferencesKey("lyricsRomanizeJapanese")
val LyricsRomanizeKoreanKey = booleanPreferencesKey("lyricsRomanizeKorean")
val LyricsRussianReadingKey = booleanPreferencesKey("lyricsRussianReadingV1")
val LyricsRussianTranslationKey = booleanPreferencesKey("lyricsRussianTranslationV1")
// Migration only: prevent an offline-only user from silently switching to network translation.
val RetiredLyricsTranslationEngineKey = stringPreferencesKey("lyricsTranslationEngineV1")
// Read only for migration; never silently enable online translation for local-only users.
val RetiredLyricsLocalKey = booleanPreferencesKey("lyricsOpusLocalV1")
val LyricsCt2LocalKey = booleanPreferencesKey("lyricsCt2LocalV1")
val LyricsLanguageOrderKey = stringPreferencesKey("lyricsLanguageOrderV1")

// Queue lyrics pre-load settings
val PreloadQueueLyricsEnabledKey = booleanPreferencesKey("preload_queue_lyrics_enabled")
val QueueLyricsPreloadCountKey = intPreferencesKey("queue_lyrics_preload_count")

val PlayerVolumeKey = floatPreferencesKey("playerVolume")
val RepeatModeKey = intPreferencesKey("repeatMode")

val SearchSourceKey = stringPreferencesKey("searchSource")
val SwipeThumbnailKey = booleanPreferencesKey("swipeThumbnail")
val SwipeSensitivityKey = floatPreferencesKey("swipeSensitivity")

enum class SearchSource {
    LOCAL,
    ONLINE,
    ;

    fun toggle() =
        when (this) {
            LOCAL -> ONLINE
            ONLINE -> LOCAL
        }
}

val VisitorDataKey = stringPreferencesKey("visitorData")
val DataSyncIdKey = stringPreferencesKey("dataSyncId")
val InnerTubeCookieKey = stringPreferencesKey("innerTubeCookie")
val PoTokenKey = stringPreferencesKey("poToken")
val AccountNameKey = stringPreferencesKey("accountName")
val AccountEmailKey = stringPreferencesKey("accountEmail")
val AccountChannelHandleKey = stringPreferencesKey("accountChannelHandle")
val UseLoginForBrowse = booleanPreferencesKey("useLoginForBrowse")

val WebClientPoTokenEnabledKey = booleanPreferencesKey("webClientPoTokenEnabled")
val PoTokenGvsKey = stringPreferencesKey("poTokenGvs")
val PoTokenPlayerKey = stringPreferencesKey("poTokenPlayer")
val UseVisitorDataKey = booleanPreferencesKey("useVisitorData")
val PoTokenSourceUrlKey = stringPreferencesKey("poTokenSourceUrl")

val LanguageCodeToName =
    mapOf(
        "en" to "English (US)",
        "en-GB" to "English (UK)",
        "ja" to "日本語",
        "ko" to "한국어",
        "vi" to "Tiếng Việt",
        "zh" to "中文",
        "zh-CN" to "简体中文",
        "zh-TW" to "繁體中文",
        "fr" to "Français",
        "de" to "Deutsch",
        "es" to "Español",
        "pt" to "Português",
        "pt-BR" to "Português (Brasil)",
        "ru" to "Русский",
        "it" to "Italiano",
        "nl" to "Nederlands",
        "pl" to "Polski",
        "tr" to "Türkçe",
        "ar" to "العربية",
        "hi" to "हिन्दी",
        "th" to "ไทย",
        "id" to "Bahasa Indonesia",
        "ms" to "Bahasa Melayu",
        "uk" to "Українська",
        "cs" to "Čeština",
        "el" to "Ελληνικά",
        "he" to "עברית",
        "hu" to "Magyar",
        "ro" to "Română",
        "fi" to "Suomi",
        "da" to "Dansk",
        "no" to "Norsk",
        "sv" to "Svenska",
        "sk" to "Slovenčina",
        "bg" to "Български",
        "hr" to "Hrvatski",
        "sr" to "Срpsки",
        "lt" to "Lietuvių",
        "lv" to "Latviešu",
        "et" to "Eesti",
    )

val CountryCodeToName =
    mapOf(
        "JP" to "Japan",
        "KR" to "South Korea",
        "US" to "United States",
        "GB" to "United Kingdom",
        "CN" to "China",
        "TW" to "Taiwan",
        "HK" to "Hong Kong",
        "FR" to "France",
        "DE" to "Germany",
        "ES" to "Spain",
        "MX" to "Mexico",
        "BR" to "Brazil",
        "RU" to "Russia",
        "IT" to "Italy",
        "NL" to "Netherlands",
        "PL" to "Poland",
        "TR" to "Turkey",
        "AU" to "Australia",
        "CA" to "Canada",
        "IN" to "India",
        "ID" to "Indonesia",
        "TH" to "Thailand",
        "VN" to "Vietnam",
        "PH" to "Philippines",
        "MY" to "Malaysia",
        "SG" to "Singapore",
        "AR" to "Argentina",
        "CL" to "Chile",
        "CO" to "Colombia",
        "PE" to "Peru",
        "ZA" to "South Africa",
        "EG" to "Egypt",
        "SA" to "Saudi Arabia",
        "AE" to "United Arab Emirates",
    )

// App rating / star prompt preferences
val LaunchCountKey = intPreferencesKey("launch_count")
val HasPressedStarKey = booleanPreferencesKey("has_pressed_star")
val RemindAfterKey = intPreferencesKey("remind_after")

// Update settings
val EnableUpdateNotificationKey = booleanPreferencesKey("enableUpdateNotification")
val LastUpdateCheckKey = longPreferencesKey("lastUpdateCheck")
val LastNotifiedVersionKey = stringPreferencesKey("lastNotifiedVersion")
