package com.calendarcallmereminder.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendarcallmereminder.app.data.db.CalendarItemEntity
import com.calendarcallmereminder.app.data.db.ReminderEntity
import com.calendarcallmereminder.app.data.model.CalendarItemType
import com.calendarcallmereminder.app.data.model.RepeatType
import com.calendarcallmereminder.app.domain.RepeatCalculator
import com.calendarcallmereminder.app.ui.components.AppCard
import com.calendarcallmereminder.app.ui.components.EmptyStateCard
import com.calendarcallmereminder.app.ui.components.SectionHeader
import com.calendarcallmereminder.app.ui.components.StatusChip
import com.calendarcallmereminder.app.ui.components.formatDateFull
import com.calendarcallmereminder.app.ui.components.formatDateRange
import com.calendarcallmereminder.app.ui.components.formatMillisDateTime
import com.calendarcallmereminder.app.ui.components.formatMillisTime
import com.calendarcallmereminder.app.ui.theme.AppSpacing
import com.calendarcallmereminder.app.ui.theme.AppTextStyles
import com.calendarcallmereminder.app.ui.theme.PrimaryBlue
import com.calendarcallmereminder.app.ui.theme.PrimaryContainerBlue
import com.calendarcallmereminder.app.ui.theme.SecondaryText
import com.calendarcallmereminder.app.ui.theme.SuccessBg
import com.calendarcallmereminder.app.ui.theme.SuccessGreen
import com.calendarcallmereminder.app.ui.theme.WarningBg
import com.calendarcallmereminder.app.ui.theme.WarningText
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@Composable
fun HomeScreen(
    activeReminders: List<ReminderEntity>,
    calendarItems: List<CalendarItemEntity>,
    onReminderClick: (ReminderEntity) -> Unit,
    onCalendarItemClick: (CalendarItemEntity) -> Unit
) {
    val today = remember { LocalDate.now() }
    val todayIso = remember(today) { today.toString() }
    val greeting = remember {
        when (LocalTime.now().hour) {
            in 0..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    val sorted = remember(activeReminders) {
        activeReminders.sortedBy { it.nextRetryAtMillis ?: it.scheduledAtMillis }
    }
    val nextReminder = sorted.firstOrNull()
    val todayReminders = remember(sorted, today) {
        sorted.filter { r ->
            val due = r.nextRetryAtMillis ?: r.scheduledAtMillis
            Instant.ofEpochMilli(due).atZone(ZoneId.systemDefault()).toLocalDate() == today
        }
    }
    val upcomingReminders = remember(sorted, today) {
        sorted.filter { r ->
            val due = r.nextRetryAtMillis ?: r.scheduledAtMillis
            Instant.ofEpochMilli(due).atZone(ZoneId.systemDefault()).toLocalDate().isAfter(today)
        }
    }

    // Next 5 college events and holidays (display only — never creates call reminders)
    val upcomingCalendarItems = remember(calendarItems, todayIso) {
        calendarItems
            .filter { it.endDateIso >= todayIso }
            .sortedWith(compareBy<CalendarItemEntity> { it.startDateIso }.thenBy { it.title })
            .take(5)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = AppSpacing.ScreenSide,
            end = AppSpacing.ScreenSide,
            top = 16.dp,
            bottom = 136.dp // ensures the last card always scrolls clear above the + Add FAB
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.CardGap)
    ) {
        // Greeting + Date header
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = greeting, style = AppTextStyles.ScreenTitle)
                Text(
                    text = formatDateFull(today),
                    style = AppTextStyles.Body,
                    color = SecondaryText
                )
            }
        }

        // Next Reminder Hero Card (compact empty card when none exist)
        item {
            Spacer(modifier = Modifier.height(4.dp))
            if (nextReminder != null) {
                NextReminderHeroCard(
                    reminder = nextReminder,
                    onClick = { onReminderClick(nextReminder) }
                )
            } else {
                EmptyStateCard(
                    icon = Icons.Outlined.Alarm,
                    title = "No upcoming reminders",
                    subtitle = "Tap + Add to schedule a reminder.",
                    compact = true
                )
            }
        }

        // Today section
        if (todayReminders.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                SectionHeader(title = "Today (${todayReminders.size})")
            }
            items(todayReminders, key = { "today_${it.id}" }) { reminder ->
                ReminderListCard(
                    reminder = reminder,
                    isToday = true,
                    onClick = { onReminderClick(reminder) }
                )
            }
        }

        // Upcoming section (upcoming reminders + next 5 calendar events/holidays)
        if (upcomingReminders.isNotEmpty() || upcomingCalendarItems.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                SectionHeader(title = "Upcoming")
            }
            items(upcomingReminders, key = { "up_rem_${it.id}" }) { reminder ->
                ReminderListCard(
                    reminder = reminder,
                    isToday = false,
                    onClick = { onReminderClick(reminder) }
                )
            }
            items(upcomingCalendarItems, key = { "up_cal_${it.id}" }) { calItem ->
                UpcomingCalendarCard(
                    item = calItem,
                    onClick = { onCalendarItemClick(calItem) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpcomingCalendarCard(
    item: CalendarItemEntity,
    onClick: () -> Unit
) {
    val isHoliday = item.itemType == CalendarItemType.HOLIDAY.name
    AppCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = formatDateRange(item.startDateIso, item.endDateIso),
                    style = AppTextStyles.ReminderTime,
                    color = if (isHoliday) SuccessGreen else PrimaryBlue,
                    fontSize = 16.sp
                )
                Text(
                    text = item.title,
                    style = AppTextStyles.CardTitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Icon(
                imageVector = Icons.Outlined.CalendarMonth,
                contentDescription = null,
                tint = if (isHoliday) SuccessGreen else PrimaryBlue,
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatusChip(
                text = if (isHoliday) "Holiday" else "Event",
                backgroundColor = if (isHoliday) SuccessBg else PrimaryContainerBlue,
                contentColor = if (isHoliday) SuccessGreen else PrimaryBlue
            )
            if (item.seedKey != null) {
                StatusChip(
                    text = "College",
                    backgroundColor = Color(0xFFF1F5F9),
                    contentColor = SecondaryText
                )
            }
            StatusChip(
                text = "Calendar alert",
                backgroundColor = Color(0xFFF1F5F9),
                contentColor = SecondaryText
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NextReminderHeroCard(
    reminder: ReminderEntity,
    onClick: () -> Unit
) {
    val dueMillis = reminder.nextRetryAtMillis ?: reminder.scheduledAtMillis
    val repeatSummary = RepeatCalculator.formatRepeatSummary(
        RepeatType.fromName(reminder.repeatType),
        reminder.repeatDaysMask
    )

    AppCard(
        containerColor = PrimaryBlue,
        borderColor = PrimaryBlue,
        onClick = onClick
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Next reminder",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Surface(
                color = Color.White.copy(alpha = 0.18f),
                shape = RoundedCornerShape(50)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (reminder.callStyle) Icons.Outlined.Call else Icons.Outlined.Notifications,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (reminder.callStyle) "Call" else "Notify",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = formatMillisDateTime(dueMillis),
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = reminder.title,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        if (reminder.note.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = reminder.note,
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Repeat,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (reminder.nextRetryAtMillis != null) {
                    "Retry ${reminder.retryCount}/3 • $repeatSummary"
                } else {
                    repeatSummary
                },
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReminderListCard(
    reminder: ReminderEntity,
    isToday: Boolean,
    onClick: () -> Unit
) {
    val dueMillis = reminder.nextRetryAtMillis ?: reminder.scheduledAtMillis
    val repeatSummary = RepeatCalculator.formatRepeatSummary(
        RepeatType.fromName(reminder.repeatType),
        reminder.repeatDaysMask
    )

    AppCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (isToday) formatMillisTime(dueMillis) else formatMillisDateTime(dueMillis),
                    style = AppTextStyles.ReminderTime,
                    fontSize = if (isToday) 20.sp else 16.sp
                )
                Text(
                    text = reminder.title,
                    style = AppTextStyles.CardTitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (reminder.note.isNotBlank()) {
                    Text(
                        text = reminder.note,
                        style = AppTextStyles.Body,
                        color = SecondaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Icon(
                imageVector = if (reminder.callStyle) Icons.Outlined.Call else Icons.Outlined.Notifications,
                contentDescription = null,
                tint = PrimaryBlue,
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatusChip(
                text = if (reminder.callStyle) "Call style" else "Notification",
                backgroundColor = PrimaryContainerBlue,
                contentColor = PrimaryBlue
            )
            StatusChip(
                text = repeatSummary,
                backgroundColor = Color(0xFFF1F5F9),
                contentColor = SecondaryText
            )
            if (reminder.nextRetryAtMillis != null) {
                StatusChip(
                    text = "Retry ${reminder.retryCount}/3",
                    backgroundColor = WarningBg,
                    contentColor = WarningText
                )
            }
        }
    }
}
