/*
 * Velune - by Nikhil
 * Nikhil
 * Licensed Under GPL-3.0
 */



package com.nikhil.yt.ui.screens.settings
import com.nikhil.yt.ui.component.StandardChrome
import com.nikhil.yt.ui.component.capsuleTopBarHairline
import com.nikhil.yt.ui.utils.rememberCapsuleFlingBehavior

import android.annotation.TargetApi
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.provider.Settings
import android.os.LocaleList
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.nikhil.yt.lyrics.MlKitLyricsBridge
import com.nikhil.yt.lyrics.MlKitPackState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.capitalize
import androidx.compose.ui.text.toLowerCase
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.navigation.NavController
import com.nikhil.yt.innertube.YouTube
import com.nikhil.yt.LocalPlayerAwareWindowInsets
import com.nikhil.yt.R
import com.nikhil.yt.constants.*
import com.nikhil.yt.lyrics.LyricLanguageOrder
import com.nikhil.yt.ui.component.*
import com.nikhil.yt.ui.utils.backToMain
import com.nikhil.yt.utils.rememberEnumPreference
import com.nikhil.yt.utils.rememberPreference
import com.nikhil.yt.utils.setAppLocale
import java.net.Proxy
import java.util.Locale
import androidx.core.net.toUri

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContentSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val (advancedSettings, _) = rememberPreference(SettingsAdvancedModeKey, false)
    val context = LocalContext.current

    // Used only before Android 13
    val (appLanguage, onAppLanguageChange) = rememberPreference(key = AppLanguageKey, defaultValue = SYSTEM_DEFAULT)

    val (contentLanguage, onContentLanguageChange) = rememberPreference(key = ContentLanguageKey, defaultValue = "system")
    val (contentCountry, onContentCountryChange) = rememberPreference(key = ContentCountryKey, defaultValue = "system")
    val (hideExplicit, onHideExplicitChange) = rememberPreference(key = HideExplicitKey, defaultValue = false)
    val (experimentalSourcesEnabled, setExperimentalSourcesEnabled) =
        rememberPreference(ExperimentalSourcesEnabledKey, false)
    val (proxyEnabled, onProxyEnabledChange) = rememberPreference(key = ProxyEnabledKey, defaultValue = false)
    val (proxyType, onProxyTypeChange) = rememberEnumPreference(key = ProxyTypeKey, defaultValue = Proxy.Type.HTTP)
    val (proxyUrl, onProxyUrlChange) = rememberPreference(key = ProxyUrlKey, defaultValue = "host:port")
    val (streamBypassProxy, onStreamBypassProxyChange) = rememberPreference(key = StreamBypassProxyKey, defaultValue = false)
    val (enablePortato, onEnablePortatoChange) =
        rememberPreference(key = EnableBetterLyricsPortatoKey, defaultValue = true)
    val (enableBetterLyrics, onEnableBetterLyricsChange) =
        rememberPreference(key = EnableBetterLyricsKey, defaultValue = true)
    val (enableLrcLib, onEnableLrcLibChange) =
        rememberPreference(key = EnableLrcLibKey, defaultValue = true)
    val (enableYoutubeSynced, onEnableYoutubeSyncedChange) =
        rememberPreference(key = EnableYouTubeSyncedLyricsKey, defaultValue = true)
    val (enableYoutubePlain, onEnableYoutubePlainChange) =
        rememberPreference(key = EnableYouTubePlainLyricsKey, defaultValue = true)
    val (enableKugou, onEnableKugouChange) =
        rememberPreference(key = EnableKuGouLyricsKey, defaultValue = true)
    val (enableBinimum, onEnableBinimumChange) =
        rememberPreference(key = EnableBinimumLyricsKey, defaultValue = true)
    val (enableYouLyPlus, onEnableYouLyPlusChange) =
        rememberPreference(key = EnableLyricsPlusKey, defaultValue = true)
    val (rawLyricsProviderOrder, onLyricsProviderOrderChange) =
        rememberPreference(key = LyricsProviderOrderKey, defaultValue = "")
    val (legacyPreferredProvider, _) =
        rememberPreference(key = PreferredLyricsProviderKey, defaultValue = "")
    val lyricsProviderOrder =
        LyricsProviderOrder.resolve(
            raw = rawLyricsProviderOrder,
            legacyPreferred = legacyPreferredProvider,
        )
    var showLyricsProviderPriorityDialog by remember { mutableStateOf(false) }

    val (languageOrder, onLanguageOrderChange) = rememberEnumPreference(LyricsLanguageOrderKey, LyricLanguageOrder.ORIGINAL)
    val (russianReading, onRussianReadingChange) = rememberPreference(LyricsRussianReadingKey, Locale.getDefault().language == "ru")
    val (russianTranslation, onRussianTranslationChange) = rememberPreference(LyricsRussianTranslationKey, false)
    val (mlKitLocal, onMlKitLocalChange) = rememberPreference(LyricsMlKitLocalKey, false)
    val mlKitPackState by MlKitLyricsBridge.state.collectAsState()
    val mlKitScope = rememberCoroutineScope()
    LaunchedEffect(mlKitLocal) {
        if (mlKitLocal) {
            MlKitLyricsBridge.refresh(context.applicationContext)
            while (mlKitLocal && MlKitLyricsBridge.state.value == MlKitPackState.DOWNLOADING) {
                kotlinx.coroutines.delay(1000)
                MlKitLyricsBridge.refresh(context.applicationContext)
            }
        }
    }
    LaunchedEffect(mlKitLocal, mlKitPackState) {
        if (mlKitLocal && mlKitPackState == MlKitPackState.DOWNLOADING) {
            kotlinx.coroutines.delay(1500)
            MlKitLyricsBridge.refresh(context.applicationContext)
        }
    }
    val (lyricsRomanizeJapanese, onLyricsRomanizeJapaneseChange) = rememberPreference(LyricsRomanizeJapaneseKey, defaultValue = true)
    val (lyricsRomanizeKorean, onLyricsRomanizeKoreanChange) = rememberPreference(LyricsRomanizeKoreanKey, defaultValue = true)
    val (preloadQueueLyricsEnabled, onPreloadQueueLyricsEnabledChange) = rememberPreference(PreloadQueueLyricsEnabledKey, defaultValue = true)
    val (queueLyricsPreloadCount, onQueueLyricsPreloadCountChange) = rememberPreference(QueueLyricsPreloadCountKey, defaultValue = 1)
    val (lengthTop, onLengthTopChange) = rememberPreference(key = TopSize, defaultValue = "50")
    val (quickPicks, onQuickPicksChange) = rememberEnumPreference(key = QuickPicksKey, defaultValue = QuickPicks.QUICK_PICKS)

    Column(
        Modifier
            .windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(
                    WindowInsetsSides.Horizontal,
                ),
            )
            .settingsPinnedHeaderPadding()
            .verticalScroll(rememberScrollState(), flingBehavior = rememberSettingsFlingBehavior(),
            overscrollEffect = null)
            .padding(bottom = settingsBottomContentPadding()),
    ) {

        PreferenceGroupTitle(title = stringResource(R.string.general))
        ListPreference(
            title = { Text(stringResource(R.string.content_language)) },
            icon = { Icon(painterResource(R.drawable.capsule_setting_language), null) },
            selectedValue = contentLanguage,
            values = listOf(SYSTEM_DEFAULT) + LanguageCodeToName.keys.toList(),
            valueText = {
                LanguageCodeToName.getOrElse(it) { stringResource(R.string.system_default) }
            },
            onValueSelected = { newValue ->
                val locale = Locale.getDefault()
                val languageTag = locale.toLanguageTag().replace("-Hant", "")
 
                YouTube.locale = YouTube.locale.copy(
                    hl = newValue.takeIf { it != SYSTEM_DEFAULT }
                        ?: locale.language.takeIf { it in LanguageCodeToName }
                        ?: languageTag.takeIf { it in LanguageCodeToName }
                        ?: "en"
                )
 
                onContentLanguageChange(newValue)
            }
        )
        ListPreference(
            title = { Text(stringResource(R.string.content_country)) },
            icon = { Icon(painterResource(R.drawable.capsule_setting_language), null) },
            selectedValue = contentCountry,
            values = listOf(SYSTEM_DEFAULT) + CountryCodeToName.keys.toList(),
            valueText = {
                CountryCodeToName.getOrElse(it) { stringResource(R.string.system_default) }
            },
            onValueSelected = { newValue ->
                val locale = Locale.getDefault()
 
                YouTube.locale = YouTube.locale.copy(
                    gl = newValue.takeIf { it != SYSTEM_DEFAULT }
                        ?: locale.country.takeIf { it in CountryCodeToName }
                        ?: "US"
                )
 
                onContentCountryChange(newValue)
           }
        )

        SwitchPreference(
            title = { Text(stringResource(R.string.hide_explicit)) },
            icon = { Icon(painterResource(R.drawable.capsule_setting_shield), null) },
            checked = hideExplicit,
            onCheckedChange = onHideExplicitChange,
        )


        if (advancedSettings || experimentalSourcesEnabled) {
            PreferenceGroupTitle(title = stringResource(R.string.capsule_discovery_experimental))
            SwitchPreference(
                title = { Text(stringResource(R.string.capsule_discovery_toggle)) },
                icon = { Icon(painterResource(R.drawable.capsule_setting_music), null) },
                checked = experimentalSourcesEnabled,
                onCheckedChange = setExperimentalSourcesEnabled,
            )
        }

        PreferenceGroupTitle(title = stringResource(R.string.app_language))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            PreferenceEntry(
                title = { Text(stringResource(R.string.app_language)) },
                icon = { Icon(painterResource(R.drawable.capsule_setting_language), null) },
                onClick = {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APP_LOCALE_SETTINGS,
                            "package:${context.packageName}".toUri()
                        )
                    )
                }
            )
        }
        // Support for Android versions before Android 13
        else {
            ListPreference(
                title = { Text(stringResource(R.string.app_language)) },
                icon = { Icon(painterResource(R.drawable.capsule_setting_language), null) },
                selectedValue = appLanguage,
                values = listOf(SYSTEM_DEFAULT) + LanguageCodeToName.keys.toList(),
                valueText = {
                    LanguageCodeToName.getOrElse(it) { stringResource(R.string.system_default) }
                },
                onValueSelected = { langTag ->
                    val newLocale = langTag
                        .takeUnless { it == SYSTEM_DEFAULT }
                        ?.let { Locale.forLanguageTag(it) }
                        ?: Locale.getDefault()

                    onAppLanguageChange(langTag)
                    setAppLocale(context, newLocale)

                }
            )
        }

            PreferenceGroupTitle(title = stringResource(R.string.proxy))
        SwitchPreference(
            title = { Text(stringResource(R.string.enable_proxy)) },
            icon = { Icon(painterResource(R.drawable.capsule_setting_network), null) },
            checked = proxyEnabled,
            onCheckedChange = onProxyEnabledChange,
        )
        if (proxyEnabled) {
            Column {
                ListPreference(
                    icon = { androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(R.drawable.capsule_setting_network), contentDescription = null) },
                    title = { Text(stringResource(R.string.proxy_type)) },
                    selectedValue = proxyType,
                    values = listOf(Proxy.Type.HTTP, Proxy.Type.SOCKS),
                    valueText = { it.name },
                    onValueSelected = onProxyTypeChange,
                )
                EditTextPreference(
                    icon = { androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(R.drawable.capsule_setting_network), contentDescription = null) },
                    title = { Text(stringResource(R.string.proxy_url)) },
                    value = proxyUrl,
                    onValueChange = onProxyUrlChange,
                )
                SwitchPreference(
                    title = { Text(stringResource(R.string.stream_bypass_proxy)) },
                    description = stringResource(R.string.stream_bypass_proxy_desc),
                    icon = { Icon(painterResource(R.drawable.capsule_setting_network), null) },
                    checked = streamBypassProxy,
                    onCheckedChange = {
                        onStreamBypassProxyChange(it)
                        YouTube.streamBypassProxy = it
                    },
                )
            }
        }


        PreferenceGroupTitle(title = stringResource(R.string.lyrics))
        ListPreference(
            title = { Text(stringResource(R.string.lyrics_language_order)) },
            icon = { Icon(painterResource(R.drawable.capsule_setting_text), null) },
            selectedValue = languageOrder,
            values = LyricLanguageOrder.entries.toList(),
            valueText = { value ->
                stringResource(when (value) {
                    LyricLanguageOrder.ORIGINAL -> R.string.lyrics_language_original
                    LyricLanguageOrder.TRANSLATION -> R.string.lyrics_language_translation
                    LyricLanguageOrder.PRONUNCIATION -> R.string.lyrics_language_pronunciation
                })
            },
            onValueSelected = { value ->
                onLanguageOrderChange(value)
                if (value == LyricLanguageOrder.PRONUNCIATION) onRussianReadingChange(true)
            },
        )
        SwitchPreference(
            title = { Text(stringResource(R.string.lyrics_russian_reading)) },
            description = stringResource(R.string.lyrics_russian_reading_description),
            icon = { Icon(painterResource(R.drawable.capsule_setting_text), null) },
            checked = russianReading,
            onCheckedChange = onRussianReadingChange,
        )
        if (MlKitLyricsBridge.supportedBuild || mlKitLocal) {
        SwitchPreference(
            title = { Text(stringResource(R.string.lyrics_mlkit_local)) },
            description = stringResource(R.string.lyrics_mlkit_description),
            icon = { Icon(painterResource(R.drawable.translate), null) },
            checked = mlKitLocal,
            onCheckedChange = onMlKitLocalChange,
        )
        if (mlKitLocal && MlKitLyricsBridge.supportedBuild) {
            TextButton(
                onClick = {
                    mlKitScope.launch {
                        if (mlKitPackState == MlKitPackState.READY) {
                            MlKitLyricsBridge.remove(context.applicationContext)
                        } else if (mlKitPackState == MlKitPackState.NOT_INSTALLED) {
                            MlKitLyricsBridge.refresh(context.applicationContext)
                        } else {
                            MlKitLyricsBridge.install(context.applicationContext)
                        }
                    }
                },
                enabled = mlKitPackState != MlKitPackState.DOWNLOADING,
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                Text(stringResource(when (mlKitPackState) {
                    MlKitPackState.NOT_INSTALLED -> R.string.lyrics_mlkit_check_companion
                    MlKitPackState.DOWNLOADING -> R.string.lyrics_mlkit_downloading
                    MlKitPackState.READY -> R.string.lyrics_mlkit_remove
                    else -> R.string.lyrics_mlkit_download
                }))
            }
            if (mlKitPackState == MlKitPackState.NOT_INSTALLED) {
                Text(
                    stringResource(R.string.lyrics_mlkit_install_companion),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                )
            }
            if (mlKitPackState == MlKitPackState.READY || mlKitPackState == MlKitPackState.FAILED) {
                Text(
                    stringResource(if (mlKitPackState == MlKitPackState.READY)
                        R.string.lyrics_mlkit_ready else R.string.lyrics_mlkit_download_failed),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                )
            }
        }
        }
        SwitchPreference(
            title = { Text(stringResource(if (mlKitLocal) R.string.lyrics_mlkit_translate_action else R.string.lyrics_russian_translation)) },
            description = stringResource(if (mlKitLocal) R.string.lyrics_mlkit_description else R.string.lyrics_russian_translation_privacy),
            icon = { Icon(painterResource(R.drawable.translate), null) },
            checked = russianTranslation,
            onCheckedChange = onRussianTranslationChange,
        )
        if (advancedSettings) {
                SwitchPreference(
                    title = { Text("Better Lyrics · Portato (QQ)") },

                    icon = { Icon(painterResource(R.drawable.capsule_setting_lyrics), null) },
                    checked = enablePortato,
                    onCheckedChange = onEnablePortatoChange,
                )
                SwitchPreference(
                    title = { Text("Better Lyrics (TTML)") },

                    icon = { Icon(painterResource(R.drawable.capsule_setting_lyrics), null) },
                    checked = enableBetterLyrics,
                    onCheckedChange = onEnableBetterLyricsChange,
                )
                SwitchPreference(
                    title = { Text("LRCLIB") },

                    icon = { Icon(painterResource(R.drawable.capsule_setting_lyrics), null) },
                    checked = enableLrcLib,
                    onCheckedChange = onEnableLrcLibChange,
                )
                SwitchPreference(
                    title = { Text("YouTube · с синхронизацией") },

                    icon = { Icon(painterResource(R.drawable.capsule_setting_lyrics), null) },
                    checked = enableYoutubeSynced,
                    onCheckedChange = onEnableYoutubeSyncedChange,
                )
                SwitchPreference(
                    title = { Text("KuGou · LRC") },

                    icon = { Icon(painterResource(R.drawable.capsule_setting_lyrics), null) },
                    checked = enableKugou,
                    onCheckedChange = onEnableKugouChange,
                )
                SwitchPreference(
                    title = { Text("BiniLyrics · TTML") },

                    icon = { Icon(painterResource(R.drawable.capsule_setting_lyrics), null) },
                    checked = enableBinimum,
                    onCheckedChange = onEnableBinimumChange,
                )
                SwitchPreference(
                    title = { Text("YouLyPlus") },
                    icon = { Icon(painterResource(R.drawable.capsule_setting_lyrics), null) },
                    checked = enableYouLyPlus,
                    onCheckedChange = onEnableYouLyPlusChange,
                )
                SwitchPreference(
                    title = { Text("YouTube · без синхронизации") },

                    icon = { Icon(painterResource(R.drawable.capsule_setting_lyrics), null) },
                    checked = enableYoutubePlain,
                    onCheckedChange = onEnableYoutubePlainChange,
                )
                PreferenceEntry(
                    title = { Text(stringResource(R.string.lyrics_provider_priority_title)) },
                    description = stringResource(
                        R.string.lyrics_provider_priority_summary,
                        lyricsProviderOrder.size,
                    ),
                    icon = { Icon(painterResource(R.drawable.capsule_setting_lyrics), null) },
                    onClick = { showLyricsProviderPriorityDialog = true },
                )
        }

        if (advancedSettings && !russianReading) {
            SwitchPreference(
                title = { Text(stringResource(R.string.lyrics_romanize_japanese)) },
                icon = { Icon(painterResource(R.drawable.capsule_setting_text), null) },
                checked = lyricsRomanizeJapanese,
                onCheckedChange = onLyricsRomanizeJapaneseChange,
            )

            SwitchPreference(
                title = { Text(stringResource(R.string.lyrics_romanize_korean)) },
                icon = { Icon(painterResource(R.drawable.capsule_setting_text), null) },
                checked = lyricsRomanizeKorean,
                onCheckedChange = onLyricsRomanizeKoreanChange,
            )
        }
        if (advancedSettings) {
            // Queue lyrics pre-load settings
            SwitchPreference(
                title = { Text(stringResource(R.string.preload_queue_lyrics)) },
                icon = { Icon(painterResource(R.drawable.capsule_setting_lyrics), null) },
                checked = preloadQueueLyricsEnabled,
                onCheckedChange = onPreloadQueueLyricsEnabledChange,
            )
            if (preloadQueueLyricsEnabled) {
                NumberPickerPreference(
                    title = { Text(stringResource(R.string.queue_lyrics_preload_count)) },
                    icon = { Icon(painterResource(R.drawable.capsule_setting_lyrics), null) },
                    value = queueLyricsPreloadCount,
                    onValueChange = onQueueLyricsPreloadCountChange,
                    minValue = 0,
                    maxValue = 10,
                    valueText = { if (it == 0) "Off" else it.toString() },
                )
            }
        }

            PreferenceGroupTitle(title = stringResource(R.string.misc))
        EditTextPreference(
            title = { Text(stringResource(R.string.top_length)) },
            icon = { Icon(painterResource(R.drawable.capsule_setting_trend), null) },
            value = lengthTop,
            isInputValid = { it.toIntOrNull()?.let { num -> num > 0 } == true },
            onValueChange = onLengthTopChange,
        )
        ListPreference(
            title = { Text(stringResource(R.string.set_quick_picks)) },
            icon = { Icon(painterResource(R.drawable.capsule_setting_home), null) },
            selectedValue = quickPicks,
            values = listOf(QuickPicks.QUICK_PICKS, QuickPicks.LAST_LISTEN),
            valueText = {
                when (it) {
                    QuickPicks.QUICK_PICKS -> stringResource(R.string.quick_picks)
                    QuickPicks.LAST_LISTEN -> stringResource(R.string.last_song_listened)
                }
            },
            onValueSelected = onQuickPicksChange,
        )
    }

    if (advancedSettings && showLyricsProviderPriorityDialog) {
        LyricsProviderPriorityDialog(
            currentOrder = lyricsProviderOrder,
            onDismiss = { showLyricsProviderPriorityDialog = false },
            onOrderChange = { newOrder ->
                onLyricsProviderOrderChange(LyricsProviderOrder.encode(newOrder))
            },
        )
    }

    CapsuleSettingsTopBar(navController, stringResource(R.string.content))

}
