package com.calendarcallmereminder.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.calendarcallmereminder.app.call.CallScheduler
import com.calendarcallmereminder.app.call.NotificationHelper
import com.calendarcallmereminder.app.permissions.PermissionHelper
import com.calendarcallmereminder.app.ui.theme.AppBackground
import com.calendarcallmereminder.app.ui.theme.CalendarCallMeReminderTheme
import com.calendarcallmereminder.app.ui.theme.CardBorder
import com.calendarcallmereminder.app.ui.theme.CardSurface
import com.calendarcallmereminder.app.ui.theme.MainBlue
import com.calendarcallmereminder.app.ui.theme.MainBlueSoft
import com.calendarcallmereminder.app.ui.theme.MainText
import com.calendarcallmereminder.app.ui.theme.SecondaryText
import com.calendarcallmereminder.app.ui.theme.StatusOkBg
import com.calendarcallmereminder.app.ui.theme.StatusOkText
import com.calendarcallmereminder.app.ui.theme.StatusWarnBg
import com.calendarcallmereminder.app.ui.theme.StatusWarnText
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationHelper.ensureCallChannel(this)

        setContent {
            CalendarCallMeReminderTheme {
                StepOneTestScreen()
            }
        }
    }
}

@Composable
private fun StepOneTestScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var permissions by remember { mutableStateOf(PermissionHelper.checkAll(context)) }
    var scheduledTimeMs by remember { mutableLongStateOf(CallScheduler.getScheduledTestCallTime(context)) }
    var remainingSeconds by remember { mutableLongStateOf(0L) }
    var lastResult by remember { mutableStateOf(CallScheduler.getLastCallResult(context)) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        permissions = PermissionHelper.checkAll(context)
    }

    // Re-check permissions and last call result whenever user returns from Settings or Call screen
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissions = PermissionHelper.checkAll(context)
                scheduledTimeMs = CallScheduler.getScheduledTestCallTime(context)
                lastResult = CallScheduler.getLastCallResult(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Live countdown while a 1-minute test call is scheduled
    LaunchedEffect(scheduledTimeMs) {
        while (scheduledTimeMs > 0L) {
            val leftMs = scheduledTimeMs - System.currentTimeMillis()
            if (leftMs <= 0L) {
                remainingSeconds = 0L
                scheduledTimeMs = 0L
                break
            }
            remainingSeconds = (leftMs + 999L) / 1000L
            delay(500L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(MainBlue, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Call,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = "Calendar Call Me Reminder",
                    color = MainText,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Step 1 • Call Screen Test (Offline)",
                    color = SecondaryText,
                    fontSize = 13.sp
                )
            }
        }

        // Primary Call Test Card with the ONE button requested
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = CardSurface,
            border = BorderStroke(1.dp, CardBorder),
            shadowElevation = 2.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Test Incoming Call",
                    color = MainText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Tap the button below, then try:\n1. Locking the screen (full screen call)\n2. Going to Home screen (full screen call)\n3. Opening another app (popup with Attend / Decline)",
                    color = SecondaryText,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )

                Button(
                    onClick = {
                        scheduledTimeMs = CallScheduler.scheduleTestCallInOneMinute(context)
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MainBlue,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Call,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Test call in 1 minute",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (scheduledTimeMs > 0L && remainingSeconds > 0L) {
                    val formattedTime = SimpleDateFormat("hh:mm:ss a", Locale.getDefault())
                        .format(Date(scheduledTimeMs))
                    Surface(
                        color = MainBlueSoft,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Test call scheduled for $formattedTime (${remainingSeconds}s left)",
                            color = MainBlue,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                if (!lastResult.isNullOrBlank()) {
                    Text(
                        text = "Last test: $lastResult",
                        color = SecondaryText,
                        fontSize = 13.sp
                    )
                }
            }
        }

        // Permissions Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = CardSurface,
            border = BorderStroke(1.dp, CardBorder),
            shadowElevation = 2.dp
        ) {
            Column(modifier = Modifier.padding(vertical = 14.dp)) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                    Text(
                        text = "Required Permissions (OPPO Android 13)",
                        color = MainText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Allow each setting below so calls ring properly when locked, on Home screen, or in another app.",
                        color = SecondaryText,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                PermissionRow(
                    title = "Notifications",
                    subtitle = "Needed for incoming call popup & alerts",
                    isAllowed = permissions.notificationsAllowed,
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !permissions.notificationsAllowed) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            PermissionHelper.openNotificationSettings(context)
                        }
                    }
                )
                HorizontalDivider(color = CardBorder)

                PermissionRow(
                    title = "Exact alarms",
                    subtitle = "Alarms & reminders — ring at exact minute",
                    isAllowed = permissions.exactAlarmAllowed,
                    onClick = { PermissionHelper.openExactAlarmSettings(context) }
                )
                HorizontalDivider(color = CardBorder)

                PermissionRow(
                    title = "Full-screen & banner alert",
                    subtitle = "Turn ON Banner, Lock screen & Sound",
                    isAllowed = permissions.fullScreenAlertAllowed,
                    onClick = { PermissionHelper.openCallChannelSettings(context) }
                )
                HorizontalDivider(color = CardBorder)

                PermissionRow(
                    title = "Display over other apps",
                    subtitle = "Required for full-screen call on Home screen",
                    isAllowed = permissions.overlayAllowed,
                    onClick = { PermissionHelper.openOverlaySettings(context) }
                )
                HorizontalDivider(color = CardBorder)

                PermissionRow(
                    title = "Usage access",
                    subtitle = "Detects Home screen vs another app",
                    isAllowed = permissions.usageAccessAllowed,
                    onClick = { PermissionHelper.openUsageAccessSettings(context) }
                )
                HorizontalDivider(color = CardBorder)

                PermissionRow(
                    title = "Background battery use",
                    subtitle = "Set to Unrestricted / Don't optimize",
                    isAllowed = permissions.batteryUnrestricted,
                    onClick = { PermissionHelper.openBatteryOptimizationSettings(context) }
                )
                HorizontalDivider(color = CardBorder)

                PermissionRow(
                    title = "OPPO Auto-start",
                    subtitle = "Manual toggle in OPPO app settings",
                    isAllowed = null,
                    onClick = { PermissionHelper.openOppoAutoStartSettings(context) }
                )
                HorizontalDivider(color = CardBorder)

                PermissionRow(
                    title = "Install unknown apps",
                    subtitle = "Needed later for in-app APK updates",
                    isAllowed = permissions.installUnknownAppsAllowed,
                    onClick = { PermissionHelper.openInstallUnknownAppsSettings(context) }
                )
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    isAllowed: Boolean?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    color = MainText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (isAllowed != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        color = if (isAllowed) StatusOkBg else StatusWarnBg,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = if (isAllowed) "Allowed" else "Needed",
                            color = if (isAllowed) StatusOkText else StatusWarnText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = SecondaryText,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, MainBlue),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            modifier = Modifier.height(36.dp)
        ) {
            Text(
                text = "Open",
                color = MainBlue,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
