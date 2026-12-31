package com.calendarcallmereminder.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DeleteOutline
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendarcallmereminder.app.data.db.ReminderEntity
import com.calendarcallmereminder.app.data.model.ReminderSourceType
import com.calendarcallmereminder.app.data.model.RepeatType
import com.calendarcallmereminder.app.domain.RepeatCalculator
import com.calendarcallmereminder.app.ui.components.AppCard
import com.calendarcallmereminder.app.ui.components.AppDatePickerDialog
import com.calendarcallmereminder.app.ui.components.PrimaryAppButton
import com.calendarcallmereminder.app.ui.components.SecondaryAppButton
import com.calendarcallmereminder.app.ui.components.SelectablePillChip
import com.calendarcallmereminder.app.ui.components.formatDateFull
import com.calendarcallmereminder.app.ui.components.formatTime
import com.calendarcallmereminder.app.ui.components.showSystemTimePicker
import com.calendarcallmereminder.app.ui.theme.AppBackground
import com.calendarcallmereminder.app.ui.theme.AppSpacing
import com.calendarcallmereminder.app.ui.theme.AppTextStyles
import com.calendarcallmereminder.app.ui.theme.BorderColor
import com.calendarcallmereminder.app.ui.theme.CardSurface
import com.calendarcallmereminder.app.ui.theme.DangerBg
import com.calendarcallmereminder.app.ui.theme.DangerRed
import com.calendarcallmereminder.app.ui.theme.MainText
import com.calendarcallmereminder.app.ui.theme.PrimaryBlue
import com.calendarcallmereminder.app.ui.theme.SecondaryText
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditReminderScreen(
    existing: ReminderEntity?,
    initialSourceType: ReminderSourceType,
    initialDate: LocalDate,
    onBack: () -> Unit,
    onSave: (ReminderEntity) -> Unit,
    onDelete: (Long) -> Unit
) {
    val context = LocalContext.current
    val isEditing = existing != null

    val defaultTime = remember(existing) {
        if (existing != null) {
            LocalTime.of(existing.timeHour, existing.timeMinute)
        } else {
            LocalTime.now().plusMinutes(10).withSecond(0).withNano(0)
        }
    }

    val defaultDate = remember(existing, initialDate) {
        if (existing != null) {
            Instant.ofEpochMilli(existing.scheduledAtMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        } else {
            initialDate
        }
    }

    var title by remember(existing) { mutableStateOf(existing?.title ?: "") }
    var note by remember(existing) { mutableStateOf(existing?.note ?: "") }
    var selectedDate by remember(existing, initialDate) { mutableStateOf(defaultDate) }
    var selectedHour by remember(existing) { mutableIntStateOf(defaultTime.hour) }
    var selectedMinute by remember(existing) { mutableIntStateOf(defaultTime.minute) }
    var repeatType by remember(existing) {
        mutableStateOf(if (existing != null) RepeatType.fromName(existing.repeatType) else RepeatType.ONCE)
    }
    var repeatDaysMask by remember(existing) { mutableIntStateOf(existing?.repeatDaysMask ?: 0) }
    // Blueprint rule: Home reminders default ON, Calendar reminders default OFF
    var callStyle by remember(existing, initialSourceType) {
        mutableStateOf(
            existing?.callStyle ?: (initialSourceType == ReminderSourceType.HOME)
        )
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = AppBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Bar (64dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = AppSpacing.TopBarHeight)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(AppSpacing.MinTouchTarget)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MainText
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isEditing) "Edit reminder" else "Add reminder",
                        style = AppTextStyles.ScreenTitle
                    )
                }

                if (isEditing) {
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.size(AppSpacing.MinTouchTarget)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete reminder",
                            tint = DangerRed
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = AppSpacing.ScreenSide, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.CardGap)
            ) {
                // Title & Note
                AppCard {
                    OutlinedTextField(
                        value = title,
                        onValueChange = {
                            title = it
                            errorMessage = null
                        },
                        label = { Text("Title") },
                        placeholder = { Text("e.g. Submit record notebook") },
                        singleLine = true,
                        shape = RoundedCornerShape(AppSpacing.InputRadius),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PrimaryBlue,
                            unfocusedBorderColor = BorderColor,
                            focusedContainerColor = CardSurface,
                            unfocusedContainerColor = CardSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = AppSpacing.InputHeight)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Note (optional)") },
                        placeholder = { Text("Read aloud after Attend") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(AppSpacing.InputRadius),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PrimaryBlue,
                            unfocusedBorderColor = BorderColor,
                            focusedContainerColor = CardSurface,
                            unfocusedContainerColor = CardSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = AppSpacing.InputHeight)
                    )
                }

                // Date & Time
                AppCard {
                    Text(text = "Schedule", style = AppTextStyles.CardTitle)
                    Spacer(modifier = Modifier.height(12.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SecondaryAppButton(
                            text = formatDateFull(selectedDate),
                            icon = Icons.Outlined.CalendarToday,
                            borderColor = BorderColor,
                            contentColor = MainText,
                            onClick = { showDatePicker = true }
                        )
                        SecondaryAppButton(
                            text = formatTime(selectedHour, selectedMinute),
                            icon = Icons.Outlined.AccessTime,
                            borderColor = BorderColor,
                            contentColor = MainText,
                            onClick = {
                                showSystemTimePicker(context, selectedHour, selectedMinute) { h, m ->
                                    selectedHour = h
                                    selectedMinute = m
                                    errorMessage = null
                                }
                            }
                        )
                    }
                }

                // Repeat
                AppCard {
                    Text(text = "Repeat", style = AppTextStyles.CardTitle)
                    Spacer(modifier = Modifier.height(12.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RepeatType.entries.forEach { option ->
                            SelectablePillChip(
                                text = option.label,
                                selected = repeatType == option,
                                onClick = {
                                    repeatType = option
                                    if (option == RepeatType.CUSTOM_DAYS && repeatDaysMask == 0) {
                                        repeatDaysMask = RepeatCalculator.dayBit(selectedDate.dayOfWeek)
                                    }
                                    errorMessage = null
                                }
                            )
                        }
                    }

                    if (repeatType == RepeatType.CUSTOM_DAYS) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Choose days", style = AppTextStyles.Caption)
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RepeatCalculator.ORDERED_DAYS.forEach { (day, shortLabel) ->
                                SelectablePillChip(
                                    text = shortLabel,
                                    selected = RepeatCalculator.isDaySelected(repeatDaysMask, day),
                                    onClick = {
                                        repeatDaysMask = RepeatCalculator.toggleDay(repeatDaysMask, day)
                                        errorMessage = null
                                    }
                                )
                            }
                        }
                    }
                }

                // Call Style switch
                AppCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = AppSpacing.MinTouchTarget),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Call style reminder", style = AppTextStyles.CardTitle)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (callStyle) {
                                    "Rings like a call with Attend / Decline and voice."
                                } else {
                                    "Sends a normal notification with sound."
                                },
                                style = AppTextStyles.Caption
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = callStyle,
                            onCheckedChange = { callStyle = it },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = PrimaryBlue,
                                checkedThumbColor = Color.White
                            )
                        )
                    }
                }

                if (errorMessage != null) {
                    Surface(
                        color = DangerBg,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage!!,
                            color = DangerRed,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                PrimaryAppButton(
                    text = if (isEditing) "Save changes" else "Save reminder",
                    onClick = {
                        val trimmedTitle = title.trim()
                        if (trimmedTitle.isEmpty()) {
                            errorMessage = "Please enter a reminder title."
                            return@PrimaryAppButton
                        }
                        if (repeatType == RepeatType.CUSTOM_DAYS && repeatDaysMask == 0) {
                            errorMessage = "Please choose at least one day for Custom days."
                            return@PrimaryAppButton
                        }

                        val now = System.currentTimeMillis()
                        val scheduledMillis = RepeatCalculator.computeInitialScheduledMillis(
                            selectedDate = selectedDate,
                            hour = selectedHour,
                            minute = selectedMinute,
                            repeatType = repeatType,
                            repeatDaysMask = repeatDaysMask,
                            nowMillis = now
                        )

                        if (scheduledMillis == null || RepeatCalculator.isInPast(scheduledMillis, now)) {
                            errorMessage = "Please choose a future date and time."
                            return@PrimaryAppButton
                        }

                        val source = existing?.sourceType ?: initialSourceType.name
                        val calDate = if (source == ReminderSourceType.CALENDAR.name) {
                            selectedDate.toString()
                        } else {
                            existing?.calendarDateIso
                        }

                        onSave(
                            ReminderEntity(
                                id = existing?.id ?: 0L,
                                title = trimmedTitle,
                                note = note.trim(),
                                sourceType = source,
                                scheduledAtMillis = scheduledMillis,
                                timeHour = selectedHour,
                                timeMinute = selectedMinute,
                                repeatType = repeatType.name,
                                repeatDaysMask = if (repeatType == RepeatType.CUSTOM_DAYS) repeatDaysMask else 0,
                                callStyle = callStyle,
                                linkedCalendarItemId = existing?.linkedCalendarItemId,
                                calendarDateIso = calDate,
                                createdAtMillis = existing?.createdAtMillis ?: now
                            )
                        )
                    }
                )

                if (isEditing) {
                    SecondaryAppButton(
                        text = "Delete reminder",
                        borderColor = DangerRed,
                        contentColor = DangerRed,
                        onClick = { showDeleteConfirm = true }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showDatePicker) {
        AppDatePickerDialog(
            initialDate = selectedDate,
            onDismiss = { showDatePicker = false },
            onDateSelected = {
                selectedDate = it
                errorMessage = null
                showDatePicker = false
            }
        )
    }

    if (showDeleteConfirm && existing != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete reminder?", fontWeight = FontWeight.SemiBold) },
            text = { Text("This will cancel its alarm and remove \"${existing.title}\".") },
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
