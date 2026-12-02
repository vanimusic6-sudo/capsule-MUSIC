/*
 * Velune - by Nikhil
 * Licensed Under GPL-3.0
 */

package com.nikhil.yt.ui.screens.settings
import com.nikhil.yt.ui.component.StandardChrome
import com.nikhil.yt.ui.component.capsuleTopBarHairline
import com.nikhil.yt.ui.utils.rememberCapsuleFlingBehavior

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.nikhil.yt.LocalPlayerAwareWindowInsets
import com.nikhil.yt.R
import com.nikhil.yt.db.entities.Song
import com.nikhil.yt.ui.component.IconButton
import com.nikhil.yt.ui.menu.AddToPlaylistDialogOnline
import com.nikhil.yt.ui.menu.LoadingScreen
import com.nikhil.yt.ui.utils.backToMain
import com.nikhil.yt.viewmodels.BackupRestoreViewModel
import com.nikhil.yt.viewmodels.BackupEncryption
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val CSV_MIME_TYPES =
    arrayOf(
        "text/csv",
        "text/x-csv",
        "text/comma-separated-values",
        "text/x-comma-separated-values",
        "application/csv",
        "application/x-csv",
        "application/vnd.ms-excel",
        "text/plain",
        "text/*",
        "application/octet-stream",
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupAndRestore(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: BackupRestoreViewModel = hiltViewModel(),
) {
    var importedTitle by remember { mutableStateOf("") }
    var showUnencryptedBackupWarning by rememberSaveable { mutableStateOf(false) }
    var showEncryptedBackupDialog by remember { mutableStateOf(false) }
    var showRestorePasswordDialog by remember { mutableStateOf(false) }
    var backupPassword by remember { mutableStateOf("") }
    var backupConfirmation by remember { mutableStateOf("") }
    var restorePassword by remember { mutableStateOf("") }
    // Never retain backup passwords in saved instance state or DataStore.
    // Null means the request was lost (e.g. activity recreated); fail CLOSED
    // instead of accidentally falling back to exporting a plaintext ZIP.
    var pendingBackupPassword by remember { mutableStateOf<String?>(null) }
    var pendingRestorePassword by remember { mutableStateOf<String?>(null) }
    val importedSongs = remember { mutableStateListOf<Song>() }
    var showChoosePlaylistDialogOnline by rememberSaveable { mutableStateOf(false) }
    var isProgressStarted by rememberSaveable { mutableStateOf(false) }
    var progressStatus by remember { mutableStateOf("") }
    var progressPercentage by rememberSaveable { mutableIntStateOf(0) }
    
    val backupRestoreProgress by viewModel.backupRestoreProgress.collectAsState()
    val context = LocalContext.current
    val resources = LocalResources.current
    val coroutineScope = rememberCoroutineScope()
    
    val backupLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            val password = pendingBackupPassword
            pendingBackupPassword = null
            if (uri != null && password != null) {
                viewModel.backup(context, uri, password.ifEmpty { null })
            }
        }
        
    val restoreLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val password = pendingRestorePassword
            pendingRestorePassword = null
            if (uri != null && password != null) {
                viewModel.restore(context, uri, password.ifEmpty { null })
            }
        }
        
    val importPlaylistFromCsv =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            coroutineScope.launch {
                val result = viewModel.importPlaylistFromCsv(context, uri)
                importedSongs.clear()
                importedSongs.addAll(result)

                if (importedSongs.isNotEmpty()) {
                    showChoosePlaylistDialogOnline = true
                }
            }
        }
        
    val importM3uLauncherOnline = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val result = viewModel.loadM3UOnline(context, uri)
            importedSongs.clear()
            importedSongs.addAll(result)

            if (importedSongs.isNotEmpty()) {
                showChoosePlaylistDialogOnline = true
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
            modifier = Modifier.capsuleTopBarHairline(StandardChrome.muted),
                title = { Text(stringResource(R.string.backup_restore)) },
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
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            overscrollEffect = null,
            flingBehavior = rememberSettingsFlingBehavior(),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal)
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = settingsBottomContentPadding(extra = 16.dp),
            ),
        ) {
            item(key = "capsule-settings-visual") { CapsuleSettingsBanner(SettingsBannerKind.BACKUP, modifier = Modifier, horizontalInset = 0.dp) }

            item {
                BackupSettingsItemStyle(
                    icon = painterResource(R.drawable.capsule_setting_backup),
                    title = "Backup",
                    onClick = { showEncryptedBackupDialog = true }
                )
            }
            
            item {
                BackupSettingsItemStyle(
                    icon = painterResource(R.drawable.capsule_setting_restore),
                    title = "Restore",
                    onClick = { showRestorePasswordDialog = true }
                )
            }
            
            item {
                BackupSettingsItemStyle(
                    icon = painterResource(R.drawable.capsule_setting_queue),
                    title = "Import a \"m3u\" playlists",
                    onClick = { importM3uLauncherOnline.launch(arrayOf("audio/*")) }
                )
            }
            
            item {
                BackupSettingsItemStyle(
                    icon = painterResource(R.drawable.capsule_setting_queue),
                    title = "Import a \"csv\" playlist",
                    onClick = { importPlaylistFromCsv.launch(CSV_MIME_TYPES) }
                )
            }
        }
    }

    if (showEncryptedBackupDialog) {
        AlertDialog(
            onDismissRequest = {
                showEncryptedBackupDialog = false
                backupPassword = ""
                backupConfirmation = ""
            },
            title = { Text("Зашифрованная резервная копия") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "AES-256-GCM защитит историю и библиотеку. " +
                            "Пароль потребуется и на другом устройстве; восстановить забытый пароль нельзя."
                    )
                    OutlinedTextField(
                        value = backupPassword,
                        onValueChange = { backupPassword = it.take(200) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        label = { Text("Пароль (не менее 10 символов)") },
                    )
                    OutlinedTextField(
                        value = backupConfirmation,
                        onValueChange = { backupConfirmation = it.take(200) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        label = { Text("Повторите пароль") },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = BackupEncryption.isValidPassword(backupPassword) &&
                        backupPassword == backupConfirmation,
                    onClick = {
                        pendingBackupPassword = backupPassword
                        backupPassword = ""
                        backupConfirmation = ""
                        showEncryptedBackupDialog = false
                        val formatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
                        backupLauncher.launch(
                            "${resources.getString(R.string.app_name)}_${LocalDateTime.now().format(formatter)}.cbackup"
                        )
                    },
                ) { Text("Создать защищённую копию") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showEncryptedBackupDialog = false
                    backupPassword = ""
                    backupConfirmation = ""
                    showUnencryptedBackupWarning = true
                }) { Text("Без шифрования") }
            },
        )
    }

    if (showRestorePasswordDialog) {
        AlertDialog(
            onDismissRequest = {
                showRestorePasswordDialog = false
                restorePassword = ""
            },
            title = { Text("Восстановление резервной копии") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Для защищённой копии введите пароль. Для старого ZIP оставьте поле пустым.")
                    OutlinedTextField(
                        value = restorePassword,
                        onValueChange = { restorePassword = it.take(200) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        label = { Text("Пароль (если есть)") },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestorePassword = restorePassword
                    restorePassword = ""
                    showRestorePasswordDialog = false
                    restoreLauncher.launch(arrayOf("application/octet-stream", "application/zip"))
                }) { Text("Выбрать архив") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showRestorePasswordDialog = false
                    restorePassword = ""
                }) { Text("Отмена") }
            },
        )
    }

    if (showUnencryptedBackupWarning) {
        AlertDialog(
            onDismissRequest = { showUnencryptedBackupWarning = false },
            title = { Text(stringResource(R.string.capsule_backup_privacy_warning_title)) },
            text = { Text(stringResource(R.string.capsule_backup_privacy_warning_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showUnencryptedBackupWarning = false
                    pendingBackupPassword = "" // Explicit legacy plaintext choice only.
                    val formatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
                    backupLauncher.launch(
                        "${resources.getString(R.string.app_name)}_${
                            LocalDateTime.now().format(formatter)
                        }.backup"
                    )
                }) {
                    Text(stringResource(R.string.capsule_backup_privacy_warning_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnencryptedBackupWarning = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    AddToPlaylistDialogOnline(
        isVisible = showChoosePlaylistDialogOnline,
        allowSyncing = false,
        initialTextFieldValue = importedTitle,
        songs = importedSongs,
        onDismiss = { showChoosePlaylistDialogOnline = false },
        onProgressStart = { newVal -> isProgressStarted = newVal },
        onPercentageChange = { newPercentage -> progressPercentage = newPercentage },
        onStatusChange = { progressStatus = it }
    )

    LaunchedEffect(progressPercentage, isProgressStarted) {
        if (isProgressStarted && progressPercentage == 99) {
            delay(10000)
            if (progressPercentage == 99) {
                isProgressStarted = false
                progressPercentage = 0
            }
        }
    }

    LoadingScreen(
        isVisible = backupRestoreProgress != null || isProgressStarted,
        value = backupRestoreProgress?.percent ?: progressPercentage,
        title = backupRestoreProgress?.title,
        stepText = backupRestoreProgress?.step ?: progressStatus,
        indeterminate = backupRestoreProgress?.indeterminate ?: false,
    )
}

@Composable
private fun BackupSettingsItemStyle(
    icon: Painter,
    title: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 20.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(20.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
