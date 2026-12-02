/*
 * Capsule MUSIC
 * Based on Velune by Nikhil
 * Licensed under GPL-3.0.
 */

package com.nikhil.yt.ui.screens.settings
import com.nikhil.yt.ui.component.StandardChrome
import com.nikhil.yt.ui.component.capsuleTopBarHairline
import com.nikhil.yt.ui.utils.rememberCapsuleFlingBehavior

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.nikhil.yt.BuildConfig
import com.nikhil.yt.LocalPlayerAwareWindowInsets
import com.nikhil.yt.R
import com.nikhil.yt.playback.video.CapsuleVideoEngineStatus
import com.nikhil.yt.playback.video.CapsuleVideoEngineUpdater
import com.nikhil.yt.ui.component.IconButton
import com.nikhil.yt.ui.utils.backToMain
import com.nikhil.yt.utils.Updater
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

private data class AboutStatus(val resId: Int, val detail: String? = null)

@Composable
private fun AboutStatus.displayText(): String =
    if (detail == null) stringResource(resId) else stringResource(resId, detail)

private fun normalizeAboutVersion(value: String): String =
    value
        .removePrefix("Capsule ")
        .removePrefix("capsule ")
        .removePrefix("v")
        .trim()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val uriHandler = LocalUriHandler.current
    val coroutineScope = rememberCoroutineScope()

    val currentVersion =
        remember {
            normalizeAboutVersion(BuildConfig.VERSION_NAME)
        }

    var latestVersion by remember { mutableStateOf<String?>(null) }
    var latestReleaseUrl by remember { mutableStateOf<String?>(null) }
    var updateMessage by remember { mutableStateOf(AboutStatus(R.string.capsule_about_checking_updates)) }
    var isCheckingUpdate by remember { mutableStateOf(false) }

    var engineStatus by remember { mutableStateOf<CapsuleVideoEngineStatus?>(null) }
    var engineMessage by remember {
        mutableStateOf(
            AboutStatus(R.string.capsule_about_bundled_extractor, CapsuleVideoEngineUpdater.BUNDLED_EXTRACTOR_VERSION),
        )
    }
    var isCheckingEngine by remember { mutableStateOf(false) }

    val hasUpdate =
        latestVersion
            ?.takeIf { it.isNotBlank() }
            ?.let { normalizeAboutVersion(it) != currentVersion }
            ?: false

    fun checkForUpdates(forceRefresh: Boolean) {
        coroutineScope.launch {
            isCheckingUpdate = true
            updateMessage = AboutStatus(R.string.capsule_about_checking_releases)

            Updater.getAllReleases(forceRefresh = forceRefresh)
                .onSuccess { releases ->
                    /*
                     * VIDEO-engine builds are intentionally published as
                     * prereleases. Never mistake them for normal Capsule app
                     * releases in the main updater.
                     */
                    val release =
                        releases.firstOrNull { candidate ->
                            !CapsuleVideoEngineUpdater.isVideoEngineReleaseTag(
                                candidate.tagName,
                            )
                        }

                    if (release == null) {
                        latestVersion = null
                        latestReleaseUrl = null
                        updateMessage = AboutStatus(R.string.capsule_about_no_release)
                    } else {
                        val resolvedLatest =
                            normalizeAboutVersion(
                                release.name.ifBlank { release.tagName },
                            )

                        latestVersion = resolvedLatest
                        latestReleaseUrl = release.htmlUrl
                        updateMessage =
                            if (resolvedLatest != currentVersion) {
                                AboutStatus(R.string.capsule_about_new_version, resolvedLatest)
                            } else {
                                AboutStatus(R.string.capsule_about_up_to_date)
                            }
                    }
                }
                .onFailure { _ ->
                    updateMessage = AboutStatus(R.string.capsule_about_update_error)
                }

            isCheckingUpdate = false
        }
    }

    fun checkVideoEngine(forceRefresh: Boolean) {
        coroutineScope.launch {
            isCheckingEngine = true
            engineMessage = AboutStatus(R.string.capsule_about_checking_engine)

            CapsuleVideoEngineUpdater.check(forceRefresh = forceRefresh)
                .onSuccess { status ->
                    engineStatus = status

                    engineMessage =
                        when {
                            !status.updateAvailable ->
                                AboutStatus(R.string.capsule_about_engine_latest, status.bundledVersion)

                            status.readyToInstall ->
                                AboutStatus(R.string.capsule_about_engine_ready, status.upstreamVersion)

                            else ->
                                AboutStatus(R.string.capsule_about_engine_preparing, status.upstreamVersion)
                        }
                }
                .onFailure { _ ->
                    engineMessage = AboutStatus(R.string.capsule_about_engine_error)
                }

            isCheckingEngine = false
        }
    }

    LaunchedEffect(Unit) {
        checkForUpdates(forceRefresh = false)
        checkVideoEngine(forceRefresh = false)
    }

    Scaffold(
        // Inset and backdrop for the dock are owned by the host activity.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
            modifier = Modifier.capsuleTopBarHairline(StandardChrome.muted),
                title = { Text(stringResource(R.string.about)) },
                navigationIcon = {
                    IconButton(
                        onClick = navController::navigateUp,
                        onLongClick = navController::backToMain,
                    ) {
                        Icon(
                            painterResource(R.drawable.arrow_back),
                            contentDescription = null,
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                    ),
            )
        },
        containerColor = Color.Transparent,
    ) { innerPadding ->
        LazyColumn(
            overscrollEffect = null,
            flingBehavior = rememberSettingsFlingBehavior(),
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp)
                    .windowInsetsPadding(
                        LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal),
                    ),
            contentPadding = PaddingValues(bottom = settingsBottomContentPadding()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                MaterialTheme.colorScheme.surfaceContainerHighest.copy(
                                    alpha = 0.3f,
                                ),
                            )
                            .padding(vertical = 30.dp, horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(78.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            Color(0xFF2A2A2A),
                                            Color(0xFF151515),
                                        ),
                                    ),
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_capsule_monochrome),
                            contentDescription = stringResource(R.string.app_name),
                            modifier = Modifier.size(70.dp),
                            tint = Color.White,
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    Text(
                        text = "capsule",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                    )

                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier =
                            Modifier
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape,
                                )
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.capsule_setting_info),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text =
                                stringResource(R.string.capsule_about_version_badge, BuildConfig.VERSION_NAME.trim(), stringResource(if (BuildConfig.DEBUG) R.string.capsule_about_debug else R.string.capsule_about_stable)),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))
            }

            item {
                SectionTitle(stringResource(R.string.capsule_about_updates))
                Spacer(Modifier.height(8.dp))

                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier =
                                Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(
                                        MaterialTheme.colorScheme.primary.copy(
                                            alpha = 0.12f,
                                        ),
                                    ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.capsule_setting_sync),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }

                        Spacer(Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text =
                                    if (hasUpdate) {
                                        stringResource(R.string.capsule_about_update_available)
                                    } else {
                                        stringResource(R.string.capsule_about_capsule_updates)
                                    },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = updateMessage.displayText(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Button(
                        onClick = { checkForUpdates(forceRefresh = true) },
                        enabled = !isCheckingUpdate,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (isCheckingUpdate) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.capsule_about_checking))
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.capsule_setting_sync),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.capsule_about_check_updates))
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = {
                            uriHandler.openUri(
                                latestReleaseUrl ?: Updater.getLatestDownloadUrl(),
                            )
                        },
                        enabled = latestVersion != null && !isCheckingUpdate,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.capsule_setting_download),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (hasUpdate) {
                                stringResource(R.string.capsule_about_download_update)
                            } else {
                                stringResource(R.string.capsule_about_open_latest_apk)
                            },
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier =
                                Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(
                                        MaterialTheme.colorScheme.primary.copy(
                                            alpha = 0.12f,
                                        ),
                                    ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.capsule_setting_route),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }

                        Spacer(Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.capsule_about_video_engine),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = engineMessage.displayText(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    val status = engineStatus
                    Text(
                        text =
                            stringResource(R.string.capsule_about_installed_extractor, CapsuleVideoEngineUpdater.BUNDLED_EXTRACTOR_VERSION),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    status?.let {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = stringResource(R.string.capsule_about_latest_upstream, it.upstreamVersion),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    Button(
                        onClick = { checkVideoEngine(forceRefresh = true) },
                        enabled = !isCheckingEngine,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (isCheckingEngine) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.capsule_about_checking))
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.capsule_setting_sync),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.capsule_about_check_video_engine))
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    val readyVersion =
                        status
                            ?.takeIf { it.readyToInstall }
                            ?.readyBuildVersion

                    OutlinedButton(
                        onClick = {
                            readyVersion?.let { version ->
                                /*
                                 * This is a full Capsule APK signed by the same
                                 * release key, not a runtime-loaded JAR/DEX.
                                 * Android/browser handles the actual download and
                                 * package-install confirmation.
                                 */
                                uriHandler.openUri(
                                    CapsuleVideoEngineUpdater.apkDownloadUrl(
                                        version,
                                    ),
                                )
                            }
                        },
                        enabled =
                            readyVersion != null &&
                                !isCheckingEngine,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.capsule_setting_download),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (readyVersion != null) {
                                stringResource(R.string.capsule_about_install_video_engine, readyVersion)
                            } else if (status?.updateAvailable == true) {
                                stringResource(R.string.capsule_about_build_preparing)
                            } else {
                                stringResource(R.string.capsule_about_latest_engine_installed)
                            },
                        )
                    }

                    if (
                        status?.updateAvailable == true &&
                        !status.readyToInstall
                    ) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                uriHandler.openUri(
                                    CapsuleVideoEngineUpdater.buildStatusUrl(),
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.capsule_about_open_build_status))
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
            }

            item {
                SectionTitle(stringResource(R.string.capsule_about_main_developer))
                Spacer(Modifier.height(8.dp))
                AboutItemCard(
                    iconUrl = "https://github.com/vanimusic6-sudo.png",
                    title = "vani",
                    subtitle = stringResource(R.string.capsule_about_vani_credit),
                    onClick = {
                        uriHandler.openUri(
                            "https://github.com/vanimusic6-sudo",
                        )
                    },
                )
                Spacer(Modifier.height(24.dp))
            }

            item {
                SectionTitle(stringResource(R.string.capsule_about_credits))
                Spacer(Modifier.height(8.dp))

                AboutItemCard(
                    iconUrl = "https://github.com/nikhilvishwakarma00.png",
                    title = "Nikhil — Velune",
                    subtitle =
                        stringResource(R.string.capsule_about_nikhil_credit),
                    onClick = {
                        uriHandler.openUri(
                            "https://github.com/nikhilvishwakarma00/Velune",
                        )
                    },
                )

                Spacer(Modifier.height(8.dp))

                AboutItemCard(
                    iconUrl =
                        "https://avatars.githubusercontent.com/u/107134739?v=4",
                    title = "ArchiveTune — koiverse",
                    subtitle = stringResource(R.string.capsule_about_koiverse_credit),
                    onClick = {
                        uriHandler.openUri(
                            "https://github.com/koiverse/ArchiveTune",
                        )
                    },
                )

                Spacer(Modifier.height(8.dp))

                AboutItemCard(
                    iconUrl =
                        "https://avatars.githubusercontent.com/u/80542861?v=4",
                    title = "MO AGAMY — Metrolist",
                    subtitle = stringResource(R.string.capsule_about_metrolist_credit),
                    onClick = {
                        uriHandler.openUri(
                            "https://github.com/mostafaalagamy",
                        )
                    },
                )

                Spacer(Modifier.height(24.dp))
            }

            item {
                SectionTitle(stringResource(R.string.capsule_about_project))
                Spacer(Modifier.height(8.dp))
                AboutItemCard(
                    iconRes = R.drawable.github,
                    title = stringResource(R.string.capsule_about_on_github),
                    subtitle = stringResource(R.string.capsule_about_source_releases),
                    onClick = {
                        uriHandler.openUri(
                            "https://github.com/vanimusic6-sudo/capsule-MUSIC",
                        )
                    },
                )
                Spacer(Modifier.height(24.dp))
            }

            item {
                SectionTitle(stringResource(R.string.capsule_about_app_info))
                Spacer(Modifier.height(8.dp))

                val unknownInstallDate = stringResource(R.string.capsule_about_unknown)
                val installDate =
                    try {
                        val packageInfo =
                            context.packageManager.getPackageInfo(
                                context.packageName,
                                0,
                            )
                        DateFormat
                            .getDateInstance(DateFormat.MEDIUM, locale)
                            .format(Date(packageInfo.firstInstallTime))
                    } catch (_: Exception) {
                        unknownInstallDate
                    }

                AboutItemCard(
                    iconRes = R.drawable.capsule_setting_storage,
                    title = stringResource(R.string.capsule_about_installed_date),
                    subtitle = installDate,
                    onClick = null,
                )
                Spacer(Modifier.height(8.dp))

                AboutItemCard(
                    iconRes = R.drawable.capsule_setting_info,
                    title = stringResource(R.string.capsule_about_version_code),
                    subtitle = "${BuildConfig.VERSION_CODE}",
                    onClick = null,
                )
                Spacer(Modifier.height(8.dp))

                AboutItemCard(
                    iconRes = R.drawable.capsule_setting_shield,
                    title = "GNU General Public License v3.0",
                    subtitle = stringResource(R.string.capsule_about_license_caption),
                    onClick = {
                        uriHandler.openUri(
                            "https://www.gnu.org/licenses/gpl-3.0.html",
                        )
                    },
                )

                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
fun SectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = Color(0xFFB0956E),
        fontWeight = FontWeight.Bold,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
        letterSpacing = 1.sp,
    )
}

@Composable
fun AboutItemCard(
    iconUrl: String? = null,
    iconRes: Int? = null,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)?,
) {
    val clickableModifier =
        if (onClick != null) {
            Modifier.clickable(onClick = onClick)
        } else {
            Modifier
        }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(clickableModifier)
                .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (iconUrl != null) {
            AsyncImage(
                model = iconUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
            )
        } else if (iconRes != null) {
            Box(
                modifier =
                    Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                                alpha = 0.5f,
                            ),
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
