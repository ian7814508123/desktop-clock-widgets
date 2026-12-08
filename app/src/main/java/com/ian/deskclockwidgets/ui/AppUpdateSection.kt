package com.ian.deskclockwidgets.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ian.deskclockwidgets.R
import com.ian.deskclockwidgets.config.AuthorConfig
import com.ian.deskclockwidgets.data.AppUpdateManager
import com.ian.deskclockwidgets.data.ReleaseInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

private sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data object UpToDate : UpdateUiState
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateUiState
    data class Downloading(val release: ReleaseInfo, val progress: Int) : UpdateUiState
    data class ReadyToInstall(val release: ReleaseInfo, val apkFile: File, val needsPermission: Boolean) : UpdateUiState
    data class Error(val message: String?) : UpdateUiState
}

@Composable
fun AppUpdateSection(currentVersionName: String) {
    if (!AuthorConfig.hasGithubRepo) return

    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    var uiState by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Idle) }
    var showDialog by remember { mutableStateOf(false) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    fun triggerCheck() {
        if (uiState is UpdateUiState.Checking || uiState is UpdateUiState.Downloading) return
        uiState = UpdateUiState.Checking
        scope.launch {
            val result = AppUpdateManager.fetchLatestRelease()
            result.onSuccess { release ->
                if (AppUpdateManager.isNewerVersion(currentVersionName, release.versionName)) {
                    uiState = UpdateUiState.UpdateAvailable(release)
                    showDialog = true
                } else {
                    uiState = UpdateUiState.UpToDate
                }
            }.onFailure { err ->
                uiState = UpdateUiState.Error(err.localizedMessage)
            }
        }
    }

    fun startDownload(release: ReleaseInfo) {
        val downloadUrl = release.apkDownloadUrl
        if (downloadUrl.isNullOrBlank()) {
            uriHandler.openUri(release.htmlUrl)
            return
        }
        downloadJob?.cancel()
        uiState = UpdateUiState.Downloading(release, 0)
        downloadJob = scope.launch {
            try {
                val result = AppUpdateManager.downloadApk(
                    context = context,
                    downloadUrl = downloadUrl,
                    fileName = release.apkFileName,
                    onProgress = { pct ->
                        uiState = UpdateUiState.Downloading(release, pct)
                    }
                )
                result.onSuccess { apkFile ->
                    if (AppUpdateManager.canInstallPackages(context)) {
                        uiState = UpdateUiState.ReadyToInstall(release, apkFile, needsPermission = false)
                        AppUpdateManager.launchApkInstaller(context, apkFile)
                    } else {
                        uiState = UpdateUiState.ReadyToInstall(release, apkFile, needsPermission = true)
                    }
                }.onFailure { err ->
                    if (err is CancellationException) {
                        uiState = UpdateUiState.UpdateAvailable(release)
                    } else {
                        uiState = UpdateUiState.Error(err.localizedMessage)
                    }
                }
            } catch (_: CancellationException) {
                uiState = UpdateUiState.UpdateAvailable(release)
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val isBusy = uiState is UpdateUiState.Checking || uiState is UpdateUiState.Downloading
            Surface(
                onClick = {
                    when (val state = uiState) {
                        is UpdateUiState.UpdateAvailable,
                        is UpdateUiState.Downloading,
                        is UpdateUiState.ReadyToInstall -> showDialog = true
                        else -> triggerCheck()
                    }
                },
                enabled = !isBusy || showDialog.not(),
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFF2C2C34)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (uiState is UpdateUiState.Checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFF81C7D4)
                        )
                    }
                    val buttonLabel = when (val state = uiState) {
                        is UpdateUiState.Checking -> stringResource(R.string.update_checking)
                        is UpdateUiState.UpdateAvailable -> stringResource(R.string.update_found_badge, state.release.versionName)
                        is UpdateUiState.Downloading -> if (state.progress >= 0) {
                            stringResource(R.string.update_downloading_percent, state.progress)
                        } else {
                            stringResource(R.string.update_downloading)
                        }
                        is UpdateUiState.ReadyToInstall -> stringResource(R.string.update_install_now)
                        else -> stringResource(R.string.update_check_button)
                    }
                    Text(
                        text = buttonLabel,
                        color = if (uiState is UpdateUiState.UpdateAvailable || uiState is UpdateUiState.ReadyToInstall) {
                            Color(0xFF5DAC81)
                        } else {
                            Color(0xFF81C7D4)
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            when (val state = uiState) {
                is UpdateUiState.UpToDate -> {
                    Text(
                        text = stringResource(R.string.update_up_to_date),
                        fontSize = 12.sp,
                        color = Color(0xFF5DAC81)
                    )
                }
                is UpdateUiState.Error -> {
                    Text(
                        text = stringResource(R.string.update_check_failed),
                        fontSize = 12.sp,
                        color = Color(0xFFE57373)
                    )
                }
                else -> Unit
            }
        }
    }

    if (showDialog) {
        val activeState = uiState
        val release = when (activeState) {
            is UpdateUiState.UpdateAvailable -> activeState.release
            is UpdateUiState.Downloading -> activeState.release
            is UpdateUiState.ReadyToInstall -> activeState.release
            else -> null
        }

        if (release != null) {
            Dialog(
                onDismissRequest = {
                    if (activeState !is UpdateUiState.Downloading) {
                        showDialog = false
                    }
                },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth(0.9f)
                        .padding(16.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF1E1E22)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.update_dialog_title, release.versionName),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )

                        if (release.releaseNotes.isNotBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 200.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(
                                    text = release.releaseNotes,
                                    fontSize = 13.sp,
                                    color = Color(0xFFC4C4CC),
                                    lineHeight = 19.sp
                                )
                            }
                        }

                        when (activeState) {
                            is UpdateUiState.Downloading -> {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (activeState.progress >= 0) {
                                        LinearProgressIndicator(
                                            progress = { activeState.progress / 100f },
                                            modifier = Modifier.fillMaxWidth(),
                                            color = Color(0xFF5DAC81),
                                            trackColor = Color(0xFF2C2C34)
                                        )
                                        Text(
                                            text = stringResource(R.string.update_downloading_percent, activeState.progress),
                                            fontSize = 12.sp,
                                            color = Color(0xFF81C7D4)
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            modifier = Modifier.fillMaxWidth(),
                                            color = Color(0xFF5DAC81),
                                            trackColor = Color(0xFF2C2C34)
                                        )
                                        Text(
                                            text = stringResource(R.string.update_downloading),
                                            fontSize = 12.sp,
                                            color = Color(0xFF81C7D4)
                                        )
                                    }
                                }
                            }
                            is UpdateUiState.ReadyToInstall -> {
                                val canInstallNow = AppUpdateManager.canInstallPackages(context)
                                Text(
                                    text = if (!canInstallNow) {
                                        stringResource(R.string.update_permission_needed)
                                    } else {
                                        stringResource(R.string.update_download_complete)
                                    },
                                    fontSize = 13.sp,
                                    color = if (!canInstallNow) Color(0xFFFFB74D) else Color(0xFF5DAC81)
                                )
                            }
                            else -> Unit
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            when (activeState) {
                                is UpdateUiState.Downloading -> {
                                    Surface(
                                        onClick = {
                                            downloadJob?.cancel()
                                            downloadJob = null
                                            uiState = UpdateUiState.UpdateAvailable(release)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFF2C2C34)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.update_cancel),
                                            color = Color(0xFFE57373),
                                            fontSize = 13.sp,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                                is UpdateUiState.ReadyToInstall -> {
                                    Surface(
                                        onClick = { showDialog = false },
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFF2C2C34)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.update_later),
                                            color = Color(0xFFA0A0AA),
                                            fontSize = 13.sp,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.size(8.dp))
                                    val canInstallNow = AppUpdateManager.canInstallPackages(context)
                                    Surface(
                                        onClick = {
                                            if (AppUpdateManager.canInstallPackages(context)) {
                                                AppUpdateManager.launchApkInstaller(context, activeState.apkFile)
                                            } else {
                                                AppUpdateManager.openInstallPermissionSettings(context)
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFF5DAC81)
                                    ) {
                                        Text(
                                            text = if (!canInstallNow) {
                                                stringResource(R.string.update_open_permission)
                                            } else {
                                                stringResource(R.string.update_install_now)
                                            },
                                            color = Color(0xFF041E49),
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                                else -> {
                                    Surface(
                                        onClick = { showDialog = false },
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFF2C2C34)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.update_later),
                                            color = Color(0xFFA0A0AA),
                                            fontSize = 13.sp,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Surface(
                                        onClick = { startDownload(release) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFF5DAC81)
                                    ) {
                                        Text(
                                            text = if (release.apkDownloadUrl != null) {
                                                stringResource(R.string.update_download_now)
                                            } else {
                                                stringResource(R.string.update_open_github)
                                            },
                                            color = Color(0xFF041E49),
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
