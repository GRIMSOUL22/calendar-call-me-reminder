package com.calendarcallmereminder.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendarcallmereminder.app.data.db.MissedReminderEntity
import com.calendarcallmereminder.app.data.model.MissedReason
import com.calendarcallmereminder.app.domain.RepeatCalculator
import com.calendarcallmereminder.app.ui.components.AppCard
import com.calendarcallmereminder.app.ui.components.AppDatePickerDialog
import com.calendarcallmereminder.app.ui.components.EmptyStateCard
import com.calendarcallmereminder.app.ui.components.PrimaryAppButton
import com.calendarcallmereminder.app.ui.components.SecondaryAppButton
import com.calendarcallmereminder.app.ui.components.StatusChip
import com.calendarcallmereminder.app.ui.components.formatMillisDateTime
import com.calendarcallmereminder.app.ui.components.showSystemTimePicker
import com.calendarcallmereminder.app.ui.theme.AppSpacing
import com.calendarcallmereminder.app.ui.theme.AppTextStyles
import com.calendarcallmereminder.app.ui.theme.DangerBg
import com.calendarcallmereminder.app.ui.theme.DangerRed
import com.calendarcallmereminder.app.ui.theme.SecondaryText
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun MissedScreen(
    missedItems: List<MissedReminderEntity>,
    onReschedule: (Long, Long) -> Unit,
    onDelete: (Long) -> Unit
) {
    val context = LocalContext.current
    var pendingDelete by remember { mutableStateOf<MissedReminderEntity?>(null) }
    var rescheduleTarget by remember { mutableStateOf<MissedReminderEntity?>(null) }
    var pickError by remember { mutableStateOf<String?>(null) }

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
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Missed", style = AppTextStyles.ScreenTitle)
                Text(
                    text = "Unanswered calls after 3 retries or while phone was off.",
                    style = AppTextStyles.Body,
                    color = SecondaryText
                )
            }
        }

        if (pickError != null) {
            item {
                AppCard(containerColor = DangerBg, borderColor = DangerRed.copy(alpha = 0.25f)) {
                    Text(pickError!!, color = DangerRed, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        if (missedItems.isEmpty()) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                EmptyStateCard(
                    icon = Icons.Outlined.CheckCircleOutline,
                    title = "No missed reminders",
                    subtitle = "You're all caught up."
                )
            }
        } else {
            items(missedItems, key = { it.id }) { item ->
                val reason = MissedReason.fromName(item.reason)
                AppCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = formatMillisDateTime(item.originalScheduledAtMillis),
                                style = AppTextStyles.ReminderTime,
                                color = DangerRed,
                                fontSize = 16.sp
                            )
                            Text(text = item.title, style = AppTextStyles.CardTitle)
                            if (item.note.isNotBlank()) {
                                Text(text = item.note, style = AppTextStyles.Body, color = SecondaryText)
                            }
                            Text(
                                text = "Missed: ${formatMillisDateTime(item.missedAtMillis)}",
                                style = AppTextStyles.Caption
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusChip(
                            text = reason.label,
                            backgroundColor = DangerBg,
                            contentColor = DangerRed
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PrimaryAppButton(
                            text = "Reschedule",
                            icon = Icons.Outlined.Schedule,
                            onClick = {
                                pickError = null
                                rescheduleTarget = item
                            },
                            modifier = Modifier.weight(1.3f)
                        )
                        SecondaryAppButton(
                            text = "Delete",
                            icon = Icons.Outlined.DeleteOutline,
                            borderColor = DangerRed,
                            contentColor = DangerRed,
                            onClick = { pendingDelete = item },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    rescheduleTarget?.let { target ->
        AppDatePickerDialog(
            initialDate = LocalDate.now(),
            onDismiss = { rescheduleTarget = null },
            onDateSelected = { pickedDate ->
                rescheduleTarget = null
                val suggestedTime = LocalTime.now().plusMinutes(10)
                showSystemTimePicker(context, suggestedTime.hour, suggestedTime.minute) { h, m ->
                    val candidate = RepeatCalculator.toEpochMillis(pickedDate, h, m)
                    if (RepeatCalculator.isInPast(candidate, System.currentTimeMillis())) {
                        pickError = "Please pick a future time to reschedule \"${target.title}\"."
                    } else {
                        pickError = null
                        onReschedule(target.id, candidate)
                    }
                }
            }
        )
    }

    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete missed reminder?", fontWeight = FontWeight.SemiBold) },
            text = { Text("Remove \"${item.title}\" from the missed list?") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    onDelete(item.id)
                }) {
                    Text("Delete", color = DangerRed, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = SecondaryText)
                }
            }
        )
    }
}
