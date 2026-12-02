/*
 * Velune - by Nikhil
 * Nikhil
 * Licensed Under GPL-3.0
 */

package com.nikhil.yt.ui.screens.settings
import com.nikhil.yt.ui.component.StandardChrome
import com.nikhil.yt.ui.component.capsuleTopBarHairline
import com.nikhil.yt.ui.utils.rememberCapsuleFlingBehavior

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import com.nikhil.yt.BuildConfig
import com.nikhil.yt.LocalPlayerAwareWindowInsets
import com.nikhil.yt.R
import com.nikhil.yt.constants.EnableUpdateNotificationKey
import com.nikhil.yt.ui.component.IconButton
import com.nikhil.yt.ui.component.SwitchPreference
import com.nikhil.yt.ui.utils.backToMain
import com.nikhil.yt.utils.GitCommit
import com.nikhil.yt.utils.ReleaseApkVerifier
import com.nikhil.yt.utils.UpdateNotificationManager
import com.nikhil.yt.utils.Updater
import com.nikhil.yt.utils.rememberPreference
import kotlinx.coroutines.launch

private fun normalizeCapsuleVersion(value: String): String =
    value
        .removePrefix("Capsule ")
        .removePrefix("capsule ")
        .removePrefix("v")
        .trim()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val coroutineScope = rememberCoroutineScope()

    val (enableUpdateNotification, onEnableUpdateNotificationChange) = rememberPreference(
        EnableUpdateNotificationKey,
        defaultValue = false,
    )

    var latestVersion by remember { mutableStateOf<String?>(null) }
    var commits by remember { mutableStateOf<List<GitCommit>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var signatureStatus by remember { mutableStateOf<String?>(null) }
    var signatureCheckRunning by remember { mutableStateOf(false) }

    var hasNotificationPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED,
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { isGranted ->
        hasNotificationPermission = isGranted
        if (isGranted) {
            onEnableUpdateNotificationChange(true)
            UpdateNotificationManager.schedulePeriodicUpdateCheck(context)
        }
    }

    val apkVerifierLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            signatureCheckRunning = true
            signatureStatus = "Проверяю сертификат издателя…"
            coroutineScope.launch {
                val outcome = ReleaseApkVerifier.inspect(context, uri)
                signatureStatus = outcome.fold(
                    onSuccess = { result ->
                        "✅ Сертификат Capsule совпадает с официальным. " +
                            "Версия: ${result.version}. Android дополнительно проверит " +
                            "целостность APK при установке. SHA-256: ${result.sha256}"
                    },
                    onFailure = { error ->
                        "⛔ APK не подтверждён: ${error.message ?: "ошибка проверки"}. " +
                            "Не устанавливайте неизвестные сборки."
                    },
                )
                signatureCheckRunning = false
            }
        }
    }

    fun refresh(force: Boolean) {
        coroutineScope.launch {
            isLoading = true
            errorMessage = null

            Updater.getAllReleases(forceRefresh = force)
                .onSuccess { releases ->
                    latestVersion = releases.firstOrNull()?.let { release ->
                        release.name.ifBlank { release.tagName }
                    }
                    if (releases.isEmpty()) {
                        errorMessage = "No capsule releases have been published yet."
                    }
                }
                .onFailure { error ->
                    errorMessage = error.message ?: "Failed to check capsule releases."
                }

            Updater.getCommitHistory(20)
                .onSuccess { commits = it }
                .onFailure { commits = emptyList() }

            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        refresh(force = false)
    }

    val currentVersion = normalizeCapsuleVersion(BuildConfig.VERSION_NAME)
    val normalizedLatest = latestVersion?.let(::normalizeCapsuleVersion)
    val hasUpdate = normalizedLatest != null && normalizedLatest.isNotBlank() && normalizedLatest != currentVersion

    Scaffold(
        topBar = {
            TopAppBar(
            modifier = Modifier.capsuleTopBarHairline(StandardChrome.muted),
                title = { Text("capsule updates") },
                navigationIcon = {
                    IconButton(
                        onClick = navController::navigateUp,
                        onLongClick = navController::backToMain,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back),
                            contentDescription = "Back",
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { paddingValues ->
        LazyColumn(
            overscrollEffect = null,
            flingBehavior = rememberSettingsFlingBehavior(),
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                    ),
                )
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Spacer(Modifier.height(4.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.capsule_setting_sync),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp),
                            )
                        }

                        Spacer(Modifier.width(16.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Current version",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = currentVersion,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )

                            Spacer(Modifier.height(4.dp))

                            Text(
                                text = when {
                                    isLoading -> "Checking vanimusic6-sudo/capsule-MUSIC…"
                                    normalizedLatest == null -> "No release found"
                                    hasUpdate -> "Latest: $normalizedLatest"
                                    else -> "You are up to date"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (hasUpdate) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }

            errorMessage?.let { message ->
                item {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { refresh(force = true) },
                        modifier = Modifier.weight(1f),
                        enabled = !isLoading,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.capsule_setting_sync),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Check now")
                    }

                    Button(
                        onClick = { uriHandler.openUri(Updater.getLatestDownloadUrl()) },
                        modifier = Modifier.weight(1f),
                        enabled = normalizedLatest != null,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.capsule_setting_download),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (hasUpdate) "Download" else "Release APK")
                    }
                }
            }

            item {
                Button(
                    onClick = { apkVerifierLauncher.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*")) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !signatureCheckRunning,
                ) {
                    Text("Проверить подпись скачанного APK")
                }
                Text(
                    "Проверяется сертификат официального разработчика, а не имя файла или ссылка GitHub. " +
                        "Это предварительная проверка; финальную криптографическую проверку делает Android.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                signatureStatus?.let { status ->
                    Text(status, style = MaterialTheme.typography.bodySmall)
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                ) {
                    Column(modifier = Modifier.padding(4.dp)) {
                        SwitchPreference(
                            title = { Text("Update notifications") },
                            description = "Check stable capsule releases from vanimusic6-sudo/capsule-MUSIC every 6 hours",
                            icon = { Icon(painterResource(R.drawable.capsule_setting_spark), null) },
                            checked = enableUpdateNotification,
                            onCheckedChange = { enabled ->
                                if (!enabled) {
                                    onEnableUpdateNotificationChange(false)
                                    UpdateNotificationManager.cancelPeriodicUpdateCheck(context)
                                } else if (
                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !hasNotificationPermission
                                ) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onEnableUpdateNotificationChange(true)
                                    UpdateNotificationManager.schedulePeriodicUpdateCheck(context)
                                    UpdateNotificationManager.checkForUpdates(context)
                                }
                            },
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Recent commits",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Text(
                    text = "main • vanimusic6-sudo/capsule-MUSIC",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            if (commits.isEmpty() && !isLoading) {
                item {
                    Text(
                        text = "Commit history is unavailable right now.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(4.dp),
                    )
                }
            } else {
                items(
                    items = commits,
                    key = { "${it.sha}-${it.date}" },
                ) { commit ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = commit.url.isNotBlank()) {
                                uriHandler.openUri(commit.url)
                            }
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = commit.sha,
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = commit.author,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = commit.message,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    HorizontalDivider()
                }
            }

            item {
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
