package com.calendarcallmereminder.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.calendarcallmereminder.app.data.db.CalendarItemEntity
import com.calendarcallmereminder.app.data.db.ReminderEntity
import com.calendarcallmereminder.app.data.model.CalendarItemType
import com.calendarcallmereminder.app.ui.components.AppCard
import com.calendarcallmereminder.app.ui.components.AppDatePickerDialog
import com.calendarcallmereminder.app.ui.components.EmptyStateCard
import com.calendarcallmereminder.app.ui.components.PrimaryAppButton
import com.calendarcallmereminder.app.ui.components.SecondaryAppButton
import com.calendarcallmereminder.app.ui.components.SectionHeader
import com.calendarcallmereminder.app.ui.components.SelectablePillChip
import com.calendarcallmereminder.app.ui.components.StatusChip
import com.calendarcallmereminder.app.ui.components.formatDateFull
import com.calendarcallmereminder.app.ui.components.formatDateRange
import com.calendarcallmereminder.app.ui.theme.AppSpacing
import com.calendarcallmereminder.app.ui.theme.AppTextStyles
import com.calendarcallmereminder.app.ui.theme.BorderColor
import com.calendarcallmereminder.app.ui.theme.CardSurface
import com.calendarcallmereminder.app.ui.theme.DangerRed
import com.calendarcallmereminder.app.ui.theme.MainText
import com.calendarcallmereminder.app.ui.theme.PrimaryBlue
import com.calendarcallmereminder.app.ui.theme.PrimaryContainerBlue
import com.calendarcallmereminder.app.ui.theme.SecondaryText
import com.calendarcallmereminder.app.ui.theme.SuccessBg
import com.calendarcallmereminder.app.ui.theme.SuccessGreen
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarScreen(
    calendarItems: List<CalendarItemEntity>,
    activeReminders: List<ReminderEntity>,
    onAddReminderForDate: (LocalDate) -> Unit,
    onEditReminder: (ReminderEntity) -> Unit,
    onSaveCalendarItem: (CalendarItemEntity) -> Unit,
    onDeleteCalendarItem: (Long) -> Unit
) {
    val today = remember { LocalDate.now() }
    var displayedMonth by remember { mutableStateOf(YearMonth.from(today)) }
    var selectedDate by remember { mutableStateOf(today) }

    var editingItem by remember { mutableStateOf<CalendarItemEntity?>(null) }
    var showAddItemDialog by remember { mutableStateOf(false) }

    // Build quick lookup sets of dates with events, holidays, or reminders in the displayed month
    val monthEventDates = remember(calendarItems, displayedMonth) {
        buildDateSetForMonth(calendarItems, displayedMonth, CalendarItemType.EVENT)
    }
    val monthHolidayDates = remember(calendarItems, displayedMonth) {
        buildDateSetForMonth(calendarItems, displayedMonth, CalendarItemType.HOLIDAY)
    }
    val monthReminderDates = remember(activeReminders, displayedMonth) {
        activeReminders.mapNotNull { r ->
            val d = Instant.ofEpochMilli(r.nextRetryAtMillis ?: r.scheduledAtMillis)
                .atZone(ZoneId.systemDefault()).toLocalDate()
            if (YearMonth.from(d) == displayedMonth) d else null
        }.toSet()
    }

    val selectedDateIso = selectedDate.toString()
    val selectedDayItems = remember(calendarItems, selectedDateIso) {
        calendarItems.filter { it.startDateIso <= selectedDateIso && it.endDateIso >= selectedDateIso }
    }
    val selectedDayReminders = remember(activeReminders, selectedDate) {
        activeReminders.filter { r ->
            val d = Instant.ofEpochMilli(r.nextRetryAtMillis ?: r.scheduledAtMillis)
                .atZone(ZoneId.systemDefault()).toLocalDate()
            d == selectedDate
        }
    }

    val monthLabel = remember(displayedMonth) {
        displayedMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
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
            Text("Calendar", style = AppTextStyles.ScreenTitle)
        }

        // Month grid card
        item {
            AppCard(contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp)) {
                // Previous / Month / Next header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { displayedMonth = displayedMonth.minusMonths(1) },
                        modifier = Modifier.size(AppSpacing.MinTouchTarget)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Previous month",
                            tint = MainText
                        )
                    }

                    Text(
                        text = monthLabel,
                        style = AppTextStyles.SectionTitle,
                        textAlign = TextAlign.Center
                    )

                    IconButton(
                        onClick = { displayedMonth = displayedMonth.plusMonths(1) },
                        modifier = Modifier.size(AppSpacing.MinTouchTarget)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Next month",
                            tint = MainText
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Weekday headers (Mon..Sun)
                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach { label ->
                        Text(
                            text = label,
                            color = if (label == "Sun") DangerRed.copy(alpha = 0.75f) else SecondaryText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Calendar weeks (46dp cells)
                val firstOfMonth = displayedMonth.atDay(1)
                val leadingEmpty = (firstOfMonth.dayOfWeek.value - 1) // Monday = 1 -> 0
                val daysInMonth = displayedMonth.lengthOfMonth()
                val totalSlots = leadingEmpty + daysInMonth
                val weeks = (totalSlots + 6) / 7

                for (week in 0 until weeks) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (col in 0 until 7) {
                            val slotIndex = week * 7 + col
                            val dayNumber = slotIndex - leadingEmpty + 1
                            if (dayNumber !in 1..daysInMonth) {
                                Spacer(modifier = Modifier.weight(1f).defaultMinSize(minHeight = 46.dp))
                            } else {
                                val cellDate = displayedMonth.atDay(dayNumber)
                                val isToday = cellDate == today
                                val isSelected = cellDate == selectedDate
                                val hasEvent = cellDate in monthEventDates
                                val hasHoliday = cellDate in monthHolidayDates
                                val hasReminder = cellDate in monthReminderDates

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 46.dp)
                                        .padding(2.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isSelected) PrimaryBlue else Color.Transparent)
                                        .then(
                                            if (isToday && !isSelected) {
                                                Modifier.border(1.5.dp, PrimaryBlue, RoundedCornerShape(12.dp))
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable { selectedDate = cellDate },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = dayNumber.toString(),
                                            color = when {
                                                isSelected -> Color.White
                                                isToday -> PrimaryBlue
                                                else -> MainText
                                            },
                                            fontSize = 14.sp,
                                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                            if (hasEvent || hasReminder) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .background(
                                                            if (isSelected) Color.White else PrimaryBlue,
                                                            CircleShape
                                                        )
                                                )
                                            }
                                            if (hasHoliday) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .background(
                                                            if (isSelected) Color(0xFFBBF7D0) else SuccessGreen,
                                                            CircleShape
                                                        )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Legend
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LegendDot(color = PrimaryBlue, label = "Event / Reminder")
                    LegendDot(color = SuccessGreen, label = "Holiday")
                }
            }
        }

        // Selected date header + actions
        item {
            Spacer(modifier = Modifier.height(4.dp))
            SectionHeader(title = formatDateFull(selectedDate))
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrimaryAppButton(
                    text = "Add reminder",
                    icon = Icons.Outlined.Add,
                    onClick = { onAddReminderForDate(selectedDate) },
                    modifier = Modifier.weight(1f)
                )
                SecondaryAppButton(
                    text = "Add event",
                    icon = Icons.Outlined.Add,
                    onClick = {
                        editingItem = null
                        showAddItemDialog = true
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (selectedDayItems.isEmpty() && selectedDayReminders.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.CalendarMonth,
                    title = "Nothing on this date",
                    subtitle = "Tap Add reminder or Add event to schedule something for ${formatDateFull(selectedDate)}."
                )
            }
        }

        // Events & Holidays on selected date (including editable/deletable preloaded college dates!)
        items(selectedDayItems, key = { "cal_${it.id}" }) { item ->
            val isHoliday = item.itemType == CalendarItemType.HOLIDAY.name
            AppCard(
                onClick = {
                    editingItem = item
                    showAddItemDialog = true
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(text = item.title, style = AppTextStyles.CardTitle)
                        Text(
                            text = formatDateRange(item.startDateIso, item.endDateIso),
                            style = AppTextStyles.Caption
                        )
                        if (item.note.isNotBlank()) {
                            Text(
                                text = item.note,
                                style = AppTextStyles.Body,
                                color = SecondaryText
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Edit date",
                        tint = PrimaryBlue,
                        modifier = Modifier.size(20.dp)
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
                            text = if (item.isUserEdited) "College (edited)" else "College",
                            backgroundColor = Color(0xFFF1F5F9),
                            contentColor = SecondaryText
                        )
                    }
                    StatusChip(
                        text = if (item.notificationsEnabled) {
                            if (item.callStyle) "Call alert" else "Notify ON"
                        } else {
                            "Notify OFF"
                        },
                        backgroundColor = Color(0xFFF1F5F9),
                        contentColor = SecondaryText
                    )
                }
            }
        }

        // Reminders scheduled on selected date
        items(selectedDayReminders, key = { "cal_rem_${it.id}" }) { reminder ->
            ReminderListCard(
                reminder = reminder,
                isToday = false,
                onClick = { onEditReminder(reminder) }
            )
        }
    }

    if (showAddItemDialog) {
        AddEditCalendarItemDialog(
            existing = editingItem,
            defaultDate = selectedDate,
            onDismiss = { showAddItemDialog = false },
            onSave = { item ->
                showAddItemDialog = false
                onSaveCalendarItem(item)
            },
            onDelete = { id ->
                showAddItemDialog = false
                onDeleteCalendarItem(id)
            }
        )
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(8.dp).background(color, CircleShape))
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = label, style = AppTextStyles.Caption)
    }
}

private fun buildDateSetForMonth(
    items: List<CalendarItemEntity>,
    month: YearMonth,
    type: CalendarItemType
): Set<LocalDate> {
    val result = mutableSetOf<LocalDate>()
    val first = month.atDay(1)
    val last = month.atEndOfMonth()

    for (item in items) {
        if (item.itemType != type.name) continue
        val start = runCatching { LocalDate.parse(item.startDateIso) }.getOrNull() ?: continue
        val end = runCatching { LocalDate.parse(item.endDateIso) }.getOrNull() ?: start
        var d = if (start.isBefore(first)) first else start
        val stop = if (end.isAfter(last)) last else end
        while (!d.isAfter(stop)) {
            result.add(d)
            d = d.plusDays(1)
        }
    }
    return result
}

@Composable
private fun AddEditCalendarItemDialog(
    existing: CalendarItemEntity?,
    defaultDate: LocalDate,
    onDismiss: () -> Unit,
    onSave: (CalendarItemEntity) -> Unit,
    onDelete: (Long) -> Unit
) {
    val isEditing = existing != null
    var title by remember(existing) { mutableStateOf(existing?.title ?: "") }
    var note by remember(existing) { mutableStateOf(existing?.note ?: "") }
    var itemType by remember(existing) {
        mutableStateOf(
            if (existing != null) CalendarItemType.fromName(existing.itemType) else CalendarItemType.EVENT
        )
    }
    var startDate by remember(existing, defaultDate) {
        mutableStateOf(existing?.let { runCatching { LocalDate.parse(it.startDateIso) }.getOrNull() } ?: defaultDate)
    }
    var endDate by remember(existing, defaultDate) {
        mutableStateOf(existing?.let { runCatching { LocalDate.parse(it.endDateIso) }.getOrNull() } ?: defaultDate)
    }
    var notificationsEnabled by remember(existing) { mutableStateOf(existing?.notificationsEnabled ?: true) }
    // Blueprint rule: calendar reminders default Call Style OFF
    var callStyle by remember(existing) { mutableStateOf(existing?.callStyle ?: false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = CardSurface,
            border = BorderStroke(1.dp, BorderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isEditing) "Edit date" else "Add calendar date",
                    style = AppTextStyles.SectionTitle
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        errorText = null
                    },
                    label = { Text("Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(AppSpacing.InputRadius),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PrimaryBlue,
                        unfocusedBorderColor = BorderColor
                    ),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = AppSpacing.InputHeight)
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    minLines = 2,
                    shape = RoundedCornerShape(AppSpacing.InputRadius),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PrimaryBlue,
                        unfocusedBorderColor = BorderColor
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CalendarItemType.entries.forEach { option ->
                        SelectablePillChip(
                            text = option.label,
                            selected = itemType == option,
                            onClick = { itemType = option }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SecondaryAppButton(
                        text = "Start: ${startDate.format(DateTimeFormatter.ofPattern("d MMM"))}",
                        borderColor = BorderColor,
                        contentColor = MainText,
                        onClick = { showStartPicker = true },
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryAppButton(
                        text = "End: ${endDate.format(DateTimeFormatter.ofPattern("d MMM"))}",
                        borderColor = BorderColor,
                        contentColor = MainText,
                        onClick = { showEndPicker = true },
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = if (itemType == CalendarItemType.EVENT) {
                        "Notifies previous day at 5:00 PM & same day at 7:00 AM (skips Sundays)."
                    } else {
                        "Notifies daily at 5:00 PM from 2 days before through the last holiday (skips Sundays)."
                    },
                    style = AppTextStyles.Caption
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Notifications", style = AppTextStyles.Body, fontWeight = FontWeight.Medium)
                    Switch(
                        checked = notificationsEnabled,
                        onCheckedChange = { notificationsEnabled = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = PrimaryBlue, checkedThumbColor = Color.White)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Call style", style = AppTextStyles.Body, fontWeight = FontWeight.Medium)
                        Text("Default OFF for calendar dates", style = AppTextStyles.Caption)
                    }
                    Switch(
                        checked = callStyle,
                        onCheckedChange = { callStyle = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = PrimaryBlue, checkedThumbColor = Color.White)
                    )
                }

                if (errorText != null) {
                    Text(text = errorText!!, color = DangerRed, fontSize = 13.sp)
                }

                PrimaryAppButton(
                    text = if (isEditing) "Save changes" else "Save date",
                    onClick = {
                        val trimmed = title.trim()
                        if (trimmed.isEmpty()) {
                            errorText = "Please enter a name."
                            return@PrimaryAppButton
                        }
                        val safeEnd = if (endDate.isBefore(startDate)) startDate else endDate
                        onSave(
                            CalendarItemEntity(
                                id = existing?.id ?: 0L,
                                title = trimmed,
                                note = note.trim(),
                                startDateIso = startDate.toString(),
                                endDateIso = safeEnd.toString(),
                                itemType = itemType.name,
                                callStyle = callStyle,
                                notificationsEnabled = notificationsEnabled,
                                seedKey = existing?.seedKey,
                                isUserEdited = existing?.seedKey != null || existing?.isUserEdited == true
                            )
                        )
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isEditing) Arrangement.SpaceBetween else Arrangement.End
                ) {
                    if (isEditing && existing != null) {
                        TextButton(onClick = { showDeleteConfirm = true }) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = DangerRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Delete", color = DangerRed, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = SecondaryText)
                    }
                }
            }
        }
    }

    if (showStartPicker) {
        AppDatePickerDialog(
            initialDate = startDate,
            onDismiss = { showStartPicker = false },
            onDateSelected = {
                startDate = it
                if (endDate.isBefore(it)) endDate = it
                showStartPicker = false
            }
        )
    }

    if (showEndPicker) {
        AppDatePickerDialog(
            initialDate = if (endDate.isBefore(startDate)) startDate else endDate,
            onDismiss = { showEndPicker = false },
            onDateSelected = {
                endDate = if (it.isBefore(startDate)) startDate else it
                showEndPicker = false
            }
        )
    }

    if (showDeleteConfirm && existing != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete date?", fontWeight = FontWeight.SemiBold) },
            text = { Text("Delete \"${existing.title}\"? Even if preloaded, it will NOT come back after app updates.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDelete(existing.id)
                }) {
                    Text("Delete", color = DangerRed, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = SecondaryText)
                }
            }
        )
    }
}
