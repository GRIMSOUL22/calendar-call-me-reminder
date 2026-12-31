package com.calendarcallmereminder.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.calendarcallmereminder.app.call.NotificationHelper
import com.calendarcallmereminder.app.data.ReminderEngine
import com.calendarcallmereminder.app.data.db.CallMeDatabase
import com.calendarcallmereminder.app.data.db.ReminderEntity
import com.calendarcallmereminder.app.data.model.ReminderSourceType
import com.calendarcallmereminder.app.data.settings.SettingsRepository
import com.calendarcallmereminder.app.permissions.PermissionHelper
import com.calendarcallmereminder.app.ui.screens.AddEditReminderScreen
import com.calendarcallmereminder.app.ui.screens.CalendarScreen
import com.calendarcallmereminder.app.ui.screens.HomeScreen
import com.calendarcallmereminder.app.ui.screens.MissedScreen
import com.calendarcallmereminder.app.ui.screens.SettingsScreen
import com.calendarcallmereminder.app.ui.theme.AppBackground
import com.calendarcallmereminder.app.ui.theme.AppSpacing
import com.calendarcallmereminder.app.ui.theme.BorderColor
import com.calendarcallmereminder.app.ui.theme.CalendarCallMeReminderTheme
import com.calendarcallmereminder.app.ui.theme.CardSurface
import com.calendarcallmereminder.app.ui.theme.DangerRed
import com.calendarcallmereminder.app.ui.theme.PrimaryBlue
import com.calendarcallmereminder.app.ui.theme.PrimaryContainerBlue
import com.calendarcallmereminder.app.ui.theme.SecondaryText
import kotlinx.coroutines.launch
import java.time.LocalDate

private enum class AppTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Outlined.Home),
    CALENDAR("Calendar", Icons.Outlined.CalendarMonth),
    MISSED("Missed", Icons.Outlined.NotificationsOff),
    SETTINGS("Settings", Icons.Outlined.Settings)
}

private data class EditorState(
    val existing: ReminderEntity? = null,
    val sourceType: ReminderSourceType = ReminderSourceType.HOME,
    val initialDate: LocalDate = LocalDate.now()
)

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationHelper.ensureAllChannels(this)

        setContent {
            CalendarCallMeReminderTheme {
                CalendarCallMeApp()
            }
        }
    }
}

@Composable
private fun CalendarCallMeApp() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val database = remember { CallMeDatabase.getInstance(context) }
    val settingsRepository = remember { SettingsRepository(context) }

    val activeReminders by database.reminderDao().observeActive()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val calendarItems by database.calendarItemDao().observeAll()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val missedItems by database.missedReminderDao().observeAll()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var permissions by remember { mutableStateOf(PermissionHelper.checkAll(context)) }
    var currentTab by remember { mutableStateOf(AppTab.HOME) }
    var editorState by remember { mutableStateOf<EditorState?>(null) }

    // Initial seed + reschedule + phone-off missed detection
    LaunchedEffect(Unit) {
        ReminderEngine.syncAndRescheduleAll(context.applicationContext)
    }

    // Refresh permissions whenever returning from Android/OPPO Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissions = PermissionHelper.checkAll(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val missingPermissionCount = remember(permissions) {
        listOf(
            permissions.notificationsAllowed,
            permissions.exactAlarmAllowed,
            permissions.fullScreenAlertAllowed,
            permissions.overlayAllowed,
            permissions.usageAccessAllowed,
            permissions.batteryUnrestricted
        ).count { !it }
    }

    if (editorState != null) {
        val state = editorState!!
        AddEditReminderScreen(
            existing = state.existing,
            initialSourceType = state.sourceType,
            initialDate = state.initialDate,
            onBack = { editorState = null },
            onSave = { reminder ->
                scope.launch {
                    ReminderEngine.saveReminder(context.applicationContext, reminder)
                    editorState = null
                }
            },
            onDelete = { id ->
                scope.launch {
                    ReminderEngine.deleteReminder(context.applicationContext, id)
                    editorState = null
                }
            }
        )
        return
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = AppBackground,
        floatingActionButton = {
            if (currentTab == AppTab.HOME) {
                ExtendedFloatingActionButton(
                    onClick = {
                        editorState = EditorState(
                            existing = null,
                            sourceType = ReminderSourceType.HOME,
                            initialDate = LocalDate.now()
                        )
                    },
                    containerColor = PrimaryBlue,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.height(AppSpacing.FabSize),
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(AppSpacing.IconSize)
                        )
                    },
                    text = {
                        Text(text = "Add", fontWeight = FontWeight.SemiBold)
                    }
                )
            }
        },
        bottomBar = {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier.navigationBarsPadding()
            ) {
                HorizontalDivider(color = BorderColor)
                NavigationBar(
                    containerColor = CardSurface,
                    tonalElevation = 0.dp,
                    modifier = Modifier.height(AppSpacing.BottomBarHeight)
                ) {
                    AppTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { currentTab = tab },
                            icon = {
                                if (tab == AppTab.MISSED && missedItems.isNotEmpty()) {
                                    BadgedBox(
                                        badge = {
                                            Badge(containerColor = DangerRed, contentColor = Color.White) {
                                                Text(missedItems.size.coerceAtMost(99).toString())
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = tab.label,
                                            modifier = Modifier.size(AppSpacing.IconSize)
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.label,
                                        modifier = Modifier.size(AppSpacing.IconSize)
                                    )
                                }
                            },
                            label = {
                                Text(
                                    text = tab.label,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = PrimaryBlue,
                                selectedTextColor = PrimaryBlue,
                                indicatorColor = PrimaryContainerBlue,
                                unselectedIconColor = SecondaryText,
                                unselectedTextColor = SecondaryText
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                AppTab.HOME -> HomeScreen(
                    activeReminders = activeReminders,
                    missingPermissionCount = missingPermissionCount,
                    onOpenSettings = { currentTab = AppTab.SETTINGS },
                    onReminderClick = { reminder ->
                        editorState = EditorState(
                            existing = reminder,
                            sourceType = ReminderSourceType.fromName(reminder.sourceType)
                        )
                    }
                )

                AppTab.CALENDAR -> CalendarScreen(
                    calendarItems = calendarItems,
                    activeReminders = activeReminders,
                    onAddReminderForDate = { date ->
                        editorState = EditorState(
                            existing = null,
                            sourceType = ReminderSourceType.CALENDAR,
                            initialDate = date
                        )
                    },
                    onEditReminder = { reminder ->
                        editorState = EditorState(
                            existing = reminder,
                            sourceType = ReminderSourceType.fromName(reminder.sourceType)
                        )
                    },
                    onSaveCalendarItem = { item ->
                        scope.launch {
                            ReminderEngine.saveCalendarItem(context.applicationContext, item)
                        }
                    },
                    onDeleteCalendarItem = { id ->
                        scope.launch {
                            ReminderEngine.deleteCalendarItem(context.applicationContext, id)
                        }
                    }
                )

                AppTab.MISSED -> MissedScreen(
                    missedItems = missedItems,
                    onReschedule = { missedId, newMillis ->
                        scope.launch {
                            ReminderEngine.rescheduleMissed(context.applicationContext, missedId, newMillis)
                        }
                    },
                    onDelete = { missedId ->
                        scope.launch {
                            ReminderEngine.deleteMissed(context.applicationContext, missedId)
                        }
                    }
                )

                AppTab.SETTINGS -> SettingsScreen(
                    permissions = permissions,
                    settingsRepository = settingsRepository,
                    onPermissionsChanged = { permissions = PermissionHelper.checkAll(context) }
                )
            }
        }
    }
}
