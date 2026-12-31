package com.calendarcallmereminder.app.call

import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.calendarcallmereminder.app.data.ReminderEngine
import com.calendarcallmereminder.app.data.settings.SettingsRepository
import com.calendarcallmereminder.app.tts.ReminderSpeaker
import com.calendarcallmereminder.app.ui.theme.AppSpacing
import com.calendarcallmereminder.app.ui.theme.CalendarCallMeReminderTheme
import com.calendarcallmereminder.app.ui.theme.DangerRed
import com.calendarcallmereminder.app.ui.theme.PrimaryBlue
import com.calendarcallmereminder.app.ui.theme.PrimaryBlueDark
import com.calendarcallmereminder.app.ui.theme.SuccessGreen
import kotlinx.coroutines.launch

class IncomingCallActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockScreenWindow()

        val initialReminderId = intent.getLongExtra(CallConstants.EXTRA_REMINDER_ID, CallConstants.TEST_REMINDER_ID)
        val initialTitle = intent.getStringExtra(CallConstants.EXTRA_TITLE) ?: "Reminder Call"
        val initialNote = intent.getStringExtra(CallConstants.EXTRA_NOTE) ?: ""
        val openedFromAttend = intent.getBooleanExtra(CallConstants.EXTRA_OPENED_FROM_ATTEND, false)

        if (openedFromAttend) {
            sendAttendAction(initialReminderId, initialTitle, initialNote)
        }

        setContent {
            CalendarCallMeReminderTheme {
                val state by IncomingCallService.callState.collectAsStateWithLifecycle()
                val context = LocalContext.current
                val scope = rememberCoroutineScope()

                LaunchedEffect(state.phase) {
                    if (state.phase == ActiveCallPhase.DECLINED || state.phase == ActiveCallPhase.TIMED_OUT) {
                        IncomingCallService.markUiClosed()
                        finish()
                    }
                }

                val isAttended = openedFromAttend || state.phase == ActiveCallPhase.ATTENDED
                val reminderId = if (state.reminderId != CallConstants.TEST_REMINDER_ID) state.reminderId else initialReminderId
                val title = state.title.ifBlank { initialTitle }
                val note = state.note.ifBlank { initialNote }

                if (isAttended) {
                    AfterAttendVoiceScreen(
                        title = title,
                        note = note,
                        onSnooze = { minutes ->
                            scope.launch {
                                ReminderEngine.handleSnooze(
                                    context = context.applicationContext,
                                    reminderId = reminderId,
                                    minutes = minutes,
                                    fallbackTitle = title,
                                    fallbackNote = note
                                )
                                IncomingCallService.markUiClosed()
                                finish()
                            }
                        },
                        onDone = {
                            IncomingCallService.markUiClosed()
                            finish()
                        }
                    )
                } else {
                    IncomingRingingScreen(
                        title = title,
                        note = note,
                        screenStateLabel = state.screenStateLabel,
                        onAttend = { sendAttendAction(reminderId, title, note) },
                        onDecline = {
                            sendSimpleAction(CallConstants.ACTION_DECLINE_CALL)
                            finish()
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(CallConstants.EXTRA_OPENED_FROM_ATTEND, false)) {
            val remId = intent.getLongExtra(CallConstants.EXTRA_REMINDER_ID, CallConstants.TEST_REMINDER_ID)
            val title = intent.getStringExtra(CallConstants.EXTRA_TITLE) ?: "Reminder Call"
            val note = intent.getStringExtra(CallConstants.EXTRA_NOTE) ?: ""
            sendAttendAction(remId, title, note)
        }
    }

    private fun configureLockScreenWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val km = getSystemService(KeyguardManager::class.java)
            if (km.isKeyguardLocked && intent.getBooleanExtra(CallConstants.EXTRA_OPENED_FROM_ATTEND, false)) {
                km.requestDismissKeyguard(this, null)
            }
        }
    }

    private fun sendAttendAction(reminderId: Long, title: String, note: String) {
        val serviceIntent = Intent(this, IncomingCallService::class.java).apply {
            action = CallConstants.ACTION_ATTEND_CALL
            putExtra(CallConstants.EXTRA_REMINDER_ID, reminderId)
            putExtra(CallConstants.EXTRA_TITLE, title)
            putExtra(CallConstants.EXTRA_NOTE, note)
        }
        startService(serviceIntent)
    }

    private fun sendSimpleAction(action: String) {
        val serviceIntent = Intent(this, IncomingCallService::class.java).apply {
            this.action = action
        }
        startService(serviceIntent)
    }
}

@Composable
private fun IncomingRingingScreen(
    title: String,
    note: String,
    screenStateLabel: String,
    onAttend: () -> Unit,
    onDecline: () -> Unit
) {
    val pulse = rememberInfiniteTransition(label = "ringPulse")
    val outerScale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "outerScale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(colors = listOf(PrimaryBlue, PrimaryBlueDark)))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 32.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(modifier = Modifier.height(24.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "Incoming Reminder Call",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = "Calendar Call Me Reminder",
                    color = Color.White.copy(alpha = 0.86f),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Spec: incoming call title 28sp
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 28.sp,
                    lineHeight = 34.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                if (note.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = note,
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (screenStateLabel.isNotBlank()) {
                        "Rings for 1 minute • $screenStateLabel"
                    } else {
                        "Rings for 1 minute"
                    },
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }

            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(160.dp)
                        .scale(outerScale)
                        .background(Color.White.copy(alpha = 0.14f), CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .background(Color.White.copy(alpha = 0.22f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Call,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(52.dp)
                    )
                }
            }

            // Spec: two round 72dp buttons (green Attend, red Decline) with labels
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onDecline,
                        modifier = Modifier
                            .size(72.dp)
                            .background(DangerRed, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CallEnd,
                            contentDescription = "Decline",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Decline",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onAttend,
                        modifier = Modifier
                            .size(72.dp)
                            .background(SuccessGreen, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Call,
                            contentDescription = "Attend",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Attend",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun AfterAttendVoiceScreen(
    title: String,
    note: String,
    onSnooze: (Int) -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context).getCurrent() }
    val speaker = remember { ReminderSpeaker(context, settings.voiceSpeed) }
    val isSpeaking by speaker.isSpeaking.collectAsStateWithLifecycle()
    val spokenText = remember(title, note) {
        if (note.isNotBlank()) "Reminder: $title. $note" else "Reminder: $title."
    }

    var snoozedBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(spokenText) {
        speaker.speak(spokenText)
    }

    DisposableEffect(Unit) {
        onDispose { speaker.shutdown() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(colors = listOf(PrimaryBlue, PrimaryBlueDark)))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .size(84.dp)
                    .background(Color.White.copy(alpha = 0.2f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.VolumeUp,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(44.dp)
                )
            }

            Text(
                text = if (isSpeaking) "Reading aloud..." else "Reminder",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )

            Text(
                text = title,
                color = Color.White,
                fontSize = 26.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            if (note.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = note,
                        color = Color.White,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            // Replay & Stop buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { speaker.speak(spokenText) },
                    shape = RoundedCornerShape(AppSpacing.ButtonRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = PrimaryBlue
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = AppSpacing.ButtonHeight),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Filled.Replay, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Replay", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                }

                OutlinedButton(
                    onClick = { speaker.stop() },
                    shape = RoundedCornerShape(AppSpacing.ButtonRadius),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = AppSpacing.ButtonHeight),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Stop", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                }
            }

            // Snooze 5 / 10 / 15 minutes (README addition)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Snooze,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Snooze",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(5, 10, 15).forEach { mins ->
                            val isDefault = mins == settings.defaultSnoozeMinutes
                            Button(
                                onClick = {
                                    speaker.stop()
                                    snoozedBanner = "Snoozed for $mins minutes"
                                    onSnooze(mins)
                                },
                                shape = RoundedCornerShape(AppSpacing.ButtonRadius),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isDefault) SuccessGreen else Color.White.copy(alpha = 0.22f),
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = AppSpacing.MinTouchTarget)
                            ) {
                                Text(
                                    text = "$mins min",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    if (snoozedBanner != null) {
                        Text(text = snoozedBanner!!, color = Color.White, fontSize = 13.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    speaker.stop()
                    onDone()
                },
                shape = RoundedCornerShape(AppSpacing.ButtonRadius),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = PrimaryBlue
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = AppSpacing.ButtonHeight)
            ) {
                Text("Done", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
