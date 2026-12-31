package com.calendarcallmereminder.app.call

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import androidx.core.app.NotificationCompat
import com.calendarcallmereminder.app.MainActivity
import com.calendarcallmereminder.app.R
import com.calendarcallmereminder.app.data.ReminderEngine
import com.calendarcallmereminder.app.data.model.MissedReason
import com.calendarcallmereminder.app.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ActiveCallPhase {
    IDLE,
    RINGING,
    ATTENDED,
    DECLINED,
    TIMED_OUT
}

data class ActiveCallState(
    val phase: ActiveCallPhase = ActiveCallPhase.IDLE,
    val reminderId: Long = CallConstants.TEST_REMINDER_ID,
    val title: String = "Test Reminder Call",
    val note: String = "",
    val screenStateLabel: String = ""
)

class IncomingCallService : Service() {

    companion object {
        private val _callState = MutableStateFlow(ActiveCallState())
        val callState: StateFlow<ActiveCallState> = _callState.asStateFlow()

        fun markUiClosed() {
            if (_callState.value.phase != ActiveCallPhase.RINGING) {
                _callState.value = ActiveCallState(phase = ActiveCallPhase.IDLE)
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val handler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var partialWakeLock: PowerManager.WakeLock? = null
    private var screenWakeLock: PowerManager.WakeLock? = null

    private var activeReminderId: Long = CallConstants.TEST_REMINDER_ID
    private var activeTitle: String = "Test Reminder Call"
    private var activeNote: String = ""
    private var handledTerminalAction = false

    private val timeoutRunnable = Runnable {
        handleUnanswered(ActiveCallPhase.TIMED_OUT, MissedReason.NO_ANSWER, "No answer (stopped after 1 minute)")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            CallConstants.ACTION_START_CALL -> {
                val reminderId = intent.getLongExtra(CallConstants.EXTRA_REMINDER_ID, CallConstants.TEST_REMINDER_ID)
                val title = intent.getStringExtra(CallConstants.EXTRA_TITLE) ?: "Reminder Call"
                val note = intent.getStringExtra(CallConstants.EXTRA_NOTE) ?: ""
                startRinging(reminderId, title, note)
            }

            CallConstants.ACTION_ATTEND_CALL -> {
                handleAttended()
            }

            CallConstants.ACTION_DECLINE_CALL -> {
                handleUnanswered(ActiveCallPhase.DECLINED, MissedReason.DECLINED, "Declined")
            }

            CallConstants.ACTION_TIMEOUT_CALL -> {
                handleUnanswered(ActiveCallPhase.TIMED_OUT, MissedReason.NO_ANSWER, "No answer (stopped after 1 minute)")
            }

            CallConstants.ACTION_SNOOZE_CALL -> {
                val minutes = intent.getIntExtra(CallConstants.EXTRA_SNOOZE_MINUTES, 5)
                handleSnooze(minutes)
            }

            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startRinging(reminderId: Long, title: String, note: String) {
        NotificationHelper.ensureAllChannels(this)
        handledTerminalAction = false
        activeReminderId = reminderId
        activeTitle = title
        activeNote = note

        val phoneState = ForegroundDetector.detect(this)
        val screenLabel = when (phoneState) {
            PhoneScreenState.LOCKED_OR_OFF -> "Screen off / locked"
            PhoneScreenState.HOME_SCREEN -> "Home screen"
            PhoneScreenState.OUR_APP -> "Inside app"
            PhoneScreenState.OTHER_APP -> "Using another app"
        }

        _callState.value = ActiveCallState(
            phase = ActiveCallPhase.RINGING,
            reminderId = reminderId,
            title = title,
            note = note,
            screenStateLabel = screenLabel
        )

        acquireWakeLocks(wakeScreen = phoneState == PhoneScreenState.LOCKED_OR_OFF)

        val fullScreenIntent = Intent(this, IncomingCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(CallConstants.EXTRA_REMINDER_ID, reminderId)
            putExtra(CallConstants.EXTRA_TITLE, title)
            putExtra(CallConstants.EXTRA_NOTE, note)
            putExtra(CallConstants.EXTRA_OPENED_FROM_ATTEND, false)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            3001,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val attendIntent = Intent(this, IncomingCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(CallConstants.EXTRA_REMINDER_ID, reminderId)
            putExtra(CallConstants.EXTRA_TITLE, title)
            putExtra(CallConstants.EXTRA_NOTE, note)
            putExtra(CallConstants.EXTRA_OPENED_FROM_ATTEND, true)
        }
        val attendPendingIntent = PendingIntent.getActivity(
            this,
            3002,
            attendIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val declineIntent = Intent(this, CallActionReceiver::class.java).apply {
            action = CallConstants.ACTION_DECLINE_CALL
        }
        val declinePendingIntent = PendingIntent.getBroadcast(
            this,
            3003,
            declineIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val attendLabel = coloredLabel("Attend", 0xFF15803D.toInt())
        val declineLabel = coloredLabel("Decline", 0xFFDC2626.toInt())

        val notification = NotificationCompat.Builder(this, CallConstants.CALL_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(title)
            .setSubText("Incoming reminder call")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setTimeoutAfter(CallConstants.CALL_RING_TIMEOUT_MS)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .addAction(R.drawable.ic_stat_call, declineLabel, declinePendingIntent)
            .addAction(R.drawable.ic_stat_call, attendLabel, attendPendingIntent)
            .setColor(0xFF1D4ED8.toInt())
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                CallConstants.CALL_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(CallConstants.CALL_NOTIFICATION_ID, notification)
        }

        // Preserve exact Step 1 behavior verified on OPPO CPH2251 Android 13:
        // Locked/off, Home screen, or inside our app -> launch full screen call.
        // Using another app -> stay strictly as heads-up popup notification with Attend/Decline.
        val shouldLaunchFullScreen = phoneState == PhoneScreenState.LOCKED_OR_OFF ||
            phoneState == PhoneScreenState.HOME_SCREEN ||
            phoneState == PhoneScreenState.OUR_APP

        if (shouldLaunchFullScreen) {
            val canOverlay = Settings.canDrawOverlays(this)
            if (canOverlay || phoneState == PhoneScreenState.LOCKED_OR_OFF || phoneState == PhoneScreenState.OUR_APP) {
                try {
                    startActivity(fullScreenIntent)
                } catch (_: Exception) {
                    // Notification fullScreenIntent acts as fallback
                }
            }
        }

        val settings = SettingsRepository(this).getCurrent()
        startRingtone(settings.ringtoneUri)
        if (settings.vibrationEnabled) {
            startVibration()
        }

        handler.removeCallbacks(timeoutRunnable)
        handler.postDelayed(timeoutRunnable, CallConstants.CALL_RING_TIMEOUT_MS)
    }

    private fun handleAttended() {
        if (handledTerminalAction) return
        handledTerminalAction = true

        handler.removeCallbacks(timeoutRunnable)
        stopRingtone()
        stopVibration()

        val timeText = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        CallScheduler.saveLastCallResult(this, "Attended at $timeText")

        val prev = _callState.value
        _callState.value = prev.copy(phase = ActiveCallPhase.ATTENDED)

        clearForegroundAndNotification()
        releaseWakeLocks()

        val remId = activeReminderId
        if (remId > 0L) {
            serviceScope.launch {
                ReminderEngine.handleCallAttended(applicationContext, remId)
                stopSelf()
            }
        } else {
            stopSelf()
        }
    }

    private fun handleUnanswered(targetPhase: ActiveCallPhase, reason: MissedReason, summary: String) {
        if (handledTerminalAction) return
        handledTerminalAction = true

        handler.removeCallbacks(timeoutRunnable)
        stopRingtone()
        stopVibration()

        val timeText = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        CallScheduler.saveLastCallResult(this, "$summary at $timeText")

        val prev = _callState.value
        _callState.value = prev.copy(phase = targetPhase)

        clearForegroundAndNotification()
        releaseWakeLocks()

        val remId = activeReminderId
        val title = activeTitle
        if (remId > 0L) {
            serviceScope.launch {
                val statusMsg = ReminderEngine.handleUnansweredOrDeclined(applicationContext, remId, reason)
                postRetryStatusNotification(title, statusMsg)
                stopSelf()
            }
        } else {
            stopSelf()
        }
    }

    private fun handleSnooze(minutes: Int) {
        handler.removeCallbacks(timeoutRunnable)
        stopRingtone()
        stopVibration()
        clearForegroundAndNotification()
        releaseWakeLocks()

        val remId = activeReminderId
        val title = activeTitle
        val note = activeNote
        serviceScope.launch {
            ReminderEngine.handleSnooze(applicationContext, remId, minutes, title, note)
            postRetryStatusNotification(title, "Snoozed for $minutes minutes")
            stopSelf()
        }
    }

    private fun clearForegroundAndNotification() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.cancel(CallConstants.CALL_NOTIFICATION_ID)
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun postRetryStatusNotification(title: String, message: String) {
        NotificationHelper.ensureRetryInfoChannel(this)
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            9001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CallConstants.RETRY_INFO_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(title)
            .setContentText(message)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setColor(0xFF1D4ED8.toInt())
            .build()
        getSystemService(NotificationManager::class.java).notify(
            90_000 + (System.currentTimeMillis().toInt() and 0xFFF),
            notification
        )
    }

    private fun acquireWakeLocks(wakeScreen: Boolean) {
        val powerManager = getSystemService(PowerManager::class.java)
        if (partialWakeLock == null) {
            partialWakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "CalendarCallMeReminder:CallService"
            ).apply { setReferenceCounted(false) }
        }
        partialWakeLock?.acquire(CallConstants.CALL_RING_TIMEOUT_MS + 10_000L)

        if (wakeScreen) {
            @Suppress("DEPRECATION")
            val flags = PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                PowerManager.ACQUIRE_CAUSES_WAKEUP or
                PowerManager.ON_AFTER_RELEASE
            screenWakeLock = powerManager.newWakeLock(
                flags,
                "CalendarCallMeReminder:WakeScreen"
            ).apply {
                setReferenceCounted(false)
                acquire(12_000L)
            }
        }
    }

    private fun releaseWakeLocks() {
        runCatching { if (screenWakeLock?.isHeld == true) screenWakeLock?.release() }
        runCatching { if (partialWakeLock?.isHeld == true) partialWakeLock?.release() }
    }

    private fun startRingtone(customUriString: String?) {
        stopRingtone()
        val uris = buildList {
            customUriString?.takeIf { it.isNotBlank() }?.let { add(Uri.parse(it)) }
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)?.let { add(it) }
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?.let { add(it) }
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)?.let { add(it) }
        }
        for (uri in uris) {
            try {
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(this@IncomingCallService, uri)
                    isLooping = true
                    prepare()
                    start()
                }
                mediaPlayer = player
                return
            } catch (_: Exception) {
                // Fall back to next URI
            }
        }
    }

    private fun stopRingtone() {
        runCatching {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.reset()
                it.release()
            }
        }
        mediaPlayer = null
    }

    private fun startVibration() {
        stopVibration()
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        if (!vib.hasVibrator()) return
        vibrator = vib

        val pattern = longArrayOf(0, 800, 600)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } else {
            @Suppress("DEPRECATION")
            vib.vibrate(pattern, 0)
        }
    }

    private fun stopVibration() {
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    private fun coloredLabel(text: String, color: Int): CharSequence {
        return SpannableString(text).apply {
            setSpan(ForegroundColorSpan(color), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(timeoutRunnable)
        stopRingtone()
        stopVibration()
        releaseWakeLocks()
        serviceScope.cancel()
        super.onDestroy()
    }
}
