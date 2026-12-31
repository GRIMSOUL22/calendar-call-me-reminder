package com.calendarcallmereminder.app.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.calendarcallmereminder.app.BuildConfig
import com.calendarcallmereminder.app.call.CallScheduler
import com.calendarcallmereminder.app.data.backup.BackupManager
import com.calendarcallmereminder.app.data.settings.SettingsRepository
import com.calendarcallmereminder.app.permissions.PermissionHelper
import com.calendarcallmereminder.app.permissions.PermissionStatus
import com.calendarcallmereminder.app.tts.ReminderSpeaker
import com.calendarcallmereminder.app.ui.components.AppCard
import com.calendarcallmereminder.app.ui.components.PrimaryAppButton
import com.calendarcallmereminder.app.ui.components.SecondaryAppButton
import com.calendarcallmereminder.app.ui.components.SectionHeader
import com.calendarcallmereminder.app.ui.components.SelectablePillChip
import com.calendarcallmereminder.app.ui.components.StatusChip
import com.calendarcallmereminder.app.ui.theme.AppSpacing
import com.calendarcallmereminder.app.ui.theme.AppTextStyles
import com.calendarcallmereminder.app.ui.theme.BorderColor
import com.calendarcallmereminder.app.ui.theme.DangerBg
import com.calendarcallmereminder.app.ui.theme.DangerRed
import com.calendarcallmereminder.app.ui.theme.PrimaryBlue
import com.calendarcallmereminder.app.ui.theme.PrimaryContainerBlue
import com.calendarcallmereminder.app.ui.theme.SecondaryText
import com.calendarcallmereminder.app.ui.theme.SuccessBg
import com.calendarcallmereminder.app.ui.theme.SuccessGreen
import com.calendarcallmereminder.app.ui.theme.WarningBg
import com.calendarcallmereminder.app.ui.theme.WarningText
import com.calendarcallmereminder.app.update.ApkUpdater
import com.calendarcallmereminder.app.update.UpdateLaunchResult
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    permissions: PermissionStatus,
    settingsRepository: SettingsRepository,
    onPermissionsChanged: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by settingsRepository.settings.collectAsStateWithLifecycle()

    val previewSpeaker = remember { ReminderSpeaker(context, settings.voiceSpeed) }
    DisposableEffect(Unit) {
        onDispose { previewSpeaker.shutdown() }
    }

    var statusBanner by remember { mutableStateOf<Pair<String, Boolean>?>(null) } // (message, isError)
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var testCallScheduledText by remember { mutableStateOf<String?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { onPermissionsChanged() }

    val microphonePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onPermissionsChanged()
        statusBanner = if (granted) {
            "Microphone enabled for offline voice commands after Attend." to false
        } else {
            "Microphone permission denied. You can enable it in App Info if you want voice commands." to true
        }
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri: Uri? = result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            val title = if (uri != null) {
                runCatching { RingtoneManager.getRingtone(context, uri)?.getTitle(context) }.getOrNull()
                    ?: "Custom ringtone"
            } else {
                "System default"
            }
            settingsRepository.setRingtone(uri?.toString(), title)
            statusBanner = "Ringtone saved: $title" to false
        }
    }

    val backupCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = BackupManager.exportToUri(context, uri)
                statusBanner = res.fold(
                    onSuccess = { s ->
                        "Backup saved (${s.reminderCount} reminders, ${s.calendarItemCount} dates, ${s.missedCount} missed)." to false
                    },
                    onFailure = { e -> "Backup failed: ${e.message}" to true }
                )
            }
        }
    }

    val restoreOpenLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
        }
    }

    val apkPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                when (val outcome = ApkUpdater.launchUpdateFromUri(context, uri)) {
                    UpdateLaunchResult.LaunchedInstaller -> {
                        statusBanner = "Opened Android installer." to false
                    }
                    UpdateLaunchResult.NeedsInstallPermission -> {
                        statusBanner = "Allow 'Install unknown apps' first, then pick the APK again." to true
                        ApkUpdater.openInstallUnknownAppsSettings(context)
                    }
                    is UpdateLaunchResult.Error -> {
                        statusBanner = outcome.message to true
                    }
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = AppSpacing.ScreenSide,
            end = AppSpacing.ScreenSide,
            top = 16.dp,
            bottom = 32.dp
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.CardGap)
    ) {
        item {
            Text("Settings", style = AppTextStyles.ScreenTitle)
        }

        statusBanner?.let { (message, isError) ->
            item {
                AppCard(
                    containerColor = if (isError) DangerBg else SuccessBg,
                    borderColor = (if (isError) DangerRed else SuccessGreen).copy(alpha = 0.25f)
                ) {
                    Text(
                        text = message,
                        color = if (isError) DangerRed else SuccessGreen,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // Sound & Voice
        item {
            Spacer(modifier = Modifier.height(4.dp))
            SectionHeader("Sound & Voice")
        }

        item {
            AppCard {
                // Ringtone
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ringtone", style = AppTextStyles.CardTitle)
                        Text(settings.ringtoneTitle, style = AppTextStyles.Caption)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    OutlinedButton(
                        onClick = {
                            val picker = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Choose reminder ringtone")
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                val existing = settings.ringtoneUri?.let { Uri.parse(it) }
                                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existing)
                            }
                            runCatching { ringtonePickerLauncher.launch(picker) }
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, PrimaryBlue),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.defaultMinSize(minHeight = AppSpacing.MinTouchTarget)
                    ) {
                        Text(
                            text = "Choose",
                            color = PrimaryBlue,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = BorderColor)
                Spacer(modifier = Modifier.height(12.dp))

                // Vibration
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Vibration", style = AppTextStyles.CardTitle)
                        Text("Vibrate during incoming reminder calls", style = AppTextStyles.Caption)
                    }
                    Switch(
                        checked = settings.vibrationEnabled,
                        onCheckedChange = { settingsRepository.setVibrationEnabled(it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = PrimaryBlue, checkedThumbColor = Color.White)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = BorderColor)
                Spacer(modifier = Modifier.height(12.dp))

                // Voice speed
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Voice speed",
                        style = AppTextStyles.CardTitle,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    StatusChip(
                        text = String.format(Locale.US, "%.2fx", settings.voiceSpeed),
                        backgroundColor = PrimaryContainerBlue,
                        contentColor = PrimaryBlue
                    )
                }
                Slider(
                    value = settings.voiceSpeed,
                    onValueChange = {
                        settingsRepository.setVoiceSpeed(it)
                        previewSpeaker.setSpeechRate(it)
                    },
                    valueRange = 0.75f..1.5f,
                    steps = 2,
                    colors = SliderDefaults.colors(
                        thumbColor = PrimaryBlue,
                        activeTrackColor = PrimaryBlue
                    )
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0.75f to "Slow", 1.0f to "Normal", 1.25f to "Fast", 1.5f to "Faster").forEach { (rate, lbl) ->
                        SelectablePillChip(
                            text = lbl,
                            selected = kotlin.math.abs(settings.voiceSpeed - rate) < 0.08f,
                            onClick = {
                                settingsRepository.setVoiceSpeed(rate)
                                previewSpeaker.setSpeechRate(rate)
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                SecondaryAppButton(
                    text = "Test English voice",
                    icon = Icons.Outlined.VolumeUp,
                    onClick = {
                        previewSpeaker.setSpeechRate(settings.voiceSpeed)
                        previewSpeaker.speak("Reminder: Submit your college record notebook at 5 PM.")
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = BorderColor)
                Spacer(modifier = Modifier.height(12.dp))

                // Default Snooze
                Text("Default snooze", style = AppTextStyles.CardTitle)
                Spacer(modifier = Modifier.height(4.dp))
                Text("Highlighted on the voice screen after Attend", style = AppTextStyles.Caption)
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(5, 10, 15).forEach { mins ->
                        SelectablePillChip(
                            text = "$mins min",
                            selected = settings.defaultSnoozeMinutes == mins,
                            onClick = { settingsRepository.setDefaultSnoozeMinutes(mins) }
                        )
                    }
                }
            }
        }

        // Permissions (moved from Home per spec)
        item {
            Spacer(modifier = Modifier.height(8.dp))
            SectionHeader("Permissions (OPPO Android 13)")
        }

        item {
            AppCard(contentPadding = PaddingValues(vertical = 8.dp)) {
                PermissionSettingRow(
                    title = "Notifications",
                    subtitle = "Incoming call popups and calendar alerts",
                    isAllowed = permissions.notificationsAllowed,
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !permissions.notificationsAllowed) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            PermissionHelper.openNotificationSettings(context)
                        }
                    }
                )
                HorizontalDivider(color = BorderColor)
                PermissionSettingRow(
                    title = "Exact alarms",
                    subtitle = "Ring at the exact reminder minute",
                    isAllowed = permissions.exactAlarmAllowed,
                    onClick = { PermissionHelper.openExactAlarmSettings(context) }
                )
                HorizontalDivider(color = BorderColor)
                PermissionSettingRow(
                    title = "Full-screen & banner alert",
                    subtitle = "Turn ON Banner, Lock screen & Sound",
                    isAllowed = permissions.fullScreenAlertAllowed,
                    onClick = { PermissionHelper.openCallChannelSettings(context) }
                )
                HorizontalDivider(color = BorderColor)
                PermissionSettingRow(
                    title = "Display over other apps",
                    subtitle = "Full-screen call on Home screen",
                    isAllowed = permissions.overlayAllowed,
                    onClick = { PermissionHelper.openOverlaySettings(context) }
                )
                HorizontalDivider(color = BorderColor)
                PermissionSettingRow(
                    title = "Usage access",
                    subtitle = "Detects Home screen vs another app",
                    isAllowed = permissions.usageAccessAllowed,
                    onClick = { PermissionHelper.openUsageAccessSettings(context) }
                )
                HorizontalDivider(color = BorderColor)
                PermissionSettingRow(
                    title = "Background battery use",
                    subtitle = "Set to Unrestricted / Don't optimize",
                    isAllowed = permissions.batteryUnrestricted,
                    onClick = { PermissionHelper.openBatteryOptimizationSettings(context) }
                )
                HorizontalDivider(color = BorderColor)
                PermissionSettingRow(
                    title = "OPPO Auto-start",
                    subtitle = "Allow auto-launch in OPPO app settings",
                    isAllowed = null,
                    onClick = { PermissionHelper.openOppoAutoStartSettings(context) }
                )
                HorizontalDivider(color = BorderColor)
                PermissionSettingRow(
                    title = "Microphone (voice commands)",
                    subtitle = "Offline commands after Attend (never asked during a call)",
                    isAllowed = permissions.microphoneAllowed,
                    onClick = {
                        if (!permissions.microphoneAllowed) {
                            microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            PermissionHelper.openAppDetails(context)
                        }
                    }
                )
                HorizontalDivider(color = BorderColor)
                PermissionSettingRow(
                    title = "Install unknown apps",
                    subtitle = "Required for Settings > Update APK install",
                    isAllowed = permissions.installUnknownAppsAllowed,
                    onClick = { PermissionHelper.openInstallUnknownAppsSettings(context) }
                )

                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    SecondaryAppButton(
                        text = "Test call in 1 minute",
                        icon = Icons.Outlined.Call,
                        onClick = {
                            val ts = CallScheduler.scheduleTestCallInOneMinute(context)
                            val timeStr = SimpleDateFormat("hh:mm:ss a", Locale.getDefault()).format(Date(ts))
                            testCallScheduledText = "Test call scheduled for $timeStr"
                        }
                    )
                    if (testCallScheduledText != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(testCallScheduledText!!, color = PrimaryBlue, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        // Backup & Restore
        item {
            Spacer(modifier = Modifier.height(8.dp))
            SectionHeader("Backup & Restore")
        }

        item {
            AppCard {
                Text(
                    text = "Save all reminders, calendar dates (including edited/deleted college dates), missed list, and settings to a file.",
                    style = AppTextStyles.Caption
                )
                Spacer(modifier = Modifier.height(12.dp))
                PrimaryAppButton(
                    text = "Backup to file",
                    icon = Icons.Outlined.Backup,
                    onClick = {
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
                        backupCreateLauncher.launch("calendar_call_me_backup_$stamp.json")
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))
                SecondaryAppButton(
                    text = "Restore from file",
                    icon = Icons.Outlined.Restore,
                    onClick = {
                        restoreOpenLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }
                )
            }
        }

        // Update
        item {
            Spacer(modifier = Modifier.height(8.dp))
            SectionHeader("Update")
        }

        item {
            AppCard {
                Text(
                    text = "Take a backup first. Do not uninstall the old app before updating — choose the new Calendar Call Me Reminder APK to keep all data.",
                    style = AppTextStyles.Caption
                )
                Spacer(modifier = Modifier.height(12.dp))
                PrimaryAppButton(
                    text = "Choose APK & install",
                    icon = Icons.Outlined.SystemUpdate,
                    onClick = {
                        apkPickerLauncher.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
                    }
                )
            }
        }

        // Version & App Info
        item {
            Spacer(modifier = Modifier.height(8.dp))
            AppCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Calendar Call Me Reminder", style = AppTextStyles.CardTitle)
                        Text("Version ${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})", style = AppTextStyles.Caption)
                        Text("App ID: ${BuildConfig.APPLICATION_ID}", style = AppTextStyles.Caption)
                        Text("Offline only • No INTERNET permission", color = SuccessGreen, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }

    pendingRestoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestoreUri = null },
            title = { Text("Restore backup?", fontWeight = FontWeight.SemiBold) },
            text = { Text("Current reminders, calendar dates, missed list, and settings will be replaced by the selected backup file.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestoreUri = null
                    scope.launch {
                        val res = BackupManager.importFromUri(context, uri)
                        statusBanner = res.fold(
                            onSuccess = { s ->
                                "Restored ${s.reminderCount} reminders, ${s.calendarItemCount} dates, ${s.missedCount} missed." to false
                            },
                            onFailure = { e -> "Restore failed: ${e.message}" to true }
                        )
                    }
                }) {
                    Text("Restore", color = PrimaryBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreUri = null }) {
                    Text("Cancel", color = SecondaryText)
                }
            }
        )
    }
}

@Composable
private fun PermissionSettingRow(
    title: String,
    subtitle: String,
    isAllowed: Boolean?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = AppTextStyles.Body,
                fontWeight = FontWeight.SemiBold
            )
            if (isAllowed != null) {
                StatusChip(
                    text = if (isAllowed) "Allowed" else "Needed",
                    backgroundColor = if (isAllowed) SuccessBg else WarningBg,
                    contentColor = if (isAllowed) SuccessGreen else WarningText
                )
            }
            Text(
                text = subtitle,
                style = AppTextStyles.Caption
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, PrimaryBlue),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            modifier = Modifier.defaultMinSize(minHeight = AppSpacing.MinTouchTarget)
        ) {
            Text(
                text = "Open",
                color = PrimaryBlue,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
