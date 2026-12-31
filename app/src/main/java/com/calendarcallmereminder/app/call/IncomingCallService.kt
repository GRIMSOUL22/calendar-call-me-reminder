package com.calendarcallmereminder.app.call

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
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
import com.calendarcallmereminder.app.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    val title: String = "Test Reminder Call",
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

    private val handler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var partialWakeLock: PowerManager.WakeLock? = null
    private var screenWakeLock: PowerManager.WakeLock? = null

    private val timeoutRunnable = Runnable {
        finishCall(ActiveCallPhase.TIMED_OUT, "No answer (stopped after 1 minute)")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            CallConstants.ACTION_START_CALL -> {
                val title = intent.getStringExtra(CallConstants.EXTRA_TITLE) ?: "Test Reminder Call"
                startRinging(title)
            }

            CallConstants.ACTION_ATTEND_CALL -> {
                finishCall(ActiveCallPhase.ATTENDED, "Attended")
            }

            CallConstants.ACTION_DECLINE_CALL -> {
                finishCall(ActiveCallPhase.DECLINED, "Declined")
            }

            CallConstants.ACTION_TIMEOUT_CALL -> {
                finishCall(ActiveCallPhase.TIMED_OUT, "No answer (stopped after 1 minute)")
            }

            else -> {
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startRinging(title: String) {
        NotificationHelper.ensureCallChannel(this)

        val phoneState = ForegroundDetector.detect(this)
        val screenLabel = when (phoneState) {
            PhoneScreenState.LOCKED_OR_OFF -> "Screen off / locked"
            PhoneScreenState.HOME_SCREEN -> "Home screen"
            PhoneScreenState.OUR_APP -> "Inside Calendar Call Me Reminder"
            PhoneScreenState.OTHER_APP -> "Using another app"
        }

        _callState.value = ActiveCallState(
            phase = ActiveCallPhase.RINGING,
            title = title,
            screenStateLabel = screenLabel
        )

        acquireWakeLocks(wakeScreen = phoneState == PhoneScreenState.LOCKED_OR_OFF)

        val fullScreenIntent = Intent(this, IncomingCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(CallConstants.EXTRA_TITLE, title)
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
            putExtra(CallConstants.EXTRA_TITLE, title)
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

        val attendLabel = coloredLabel("Attend", 0xFF16A34A.toInt())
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

        // Launch full-screen call activity directly for locked screen, home screen, or own app.
        // When another app is open, keep ONLY the high-priority top popup notification.
        val shouldLaunchFullScreen = phoneState == PhoneScreenState.LOCKED_OR_OFF ||
            phoneState == PhoneScreenState.HOME_SCREEN ||
            phoneState == PhoneScreenState.OUR_APP

        if (shouldLaunchFullScreen) {
            val canOverlay = Settings.canDrawOverlays(this)
            if (canOverlay || phoneState == PhoneScreenState.LOCKED_OR_OFF || phoneState == PhoneScreenState.OUR_APP) {
                try {
                    startActivity(fullScreenIntent)
                } catch (_: Exception) {
                    // Fallback: fullScreenIntent on the notification will handle launch
                }
            }
        }

        startRingtone()
        startVibration()

        handler.removeCallbacks(timeoutRunnable)
        handler.postDelayed(timeoutRunnable, CallConstants.CALL_RING_TIMEOUT_MS)
    }

    private fun finishCall(targetPhase: ActiveCallPhase, summary: String) {
        handler.removeCallbacks(timeoutRunnable)
        stopRingtone()
        stopVibration()

        val timeText = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val prevState = _callState.value
        val modeNote = if (prevState.screenStateLabel.isNotBlank()) {
            " (${prevState.screenStateLabel})"
        } else {
            ""
        }
        CallScheduler.saveLastCallResult(this, "$summary at $timeText$modeNote")

        _callState.value = prevState.copy(phase = targetPhase)

        val nm = getSystemService(NotificationManager::class.java)
        nm.cancel(CallConstants.CALL_NOTIFICATION_ID)
        stopForeground(STOP_FOREGROUND_REMOVE)
        releaseWakeLocks()
        stopSelf()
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
        try {
            if (screenWakeLock?.isHeld == true) screenWakeLock?.release()
        } catch (_: Exception) {
        }
        try {
            if (partialWakeLock?.isHeld == true) partialWakeLock?.release()
        } catch (_: Exception) {
        }
    }

    private fun startRingtone() {
        stopRingtone()
        val uris = listOfNotNull(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        )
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
                // Try the next default system sound URI
            }
        }
    }

    private fun stopRingtone() {
        try {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.reset()
                it.release()
            }
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }

    private fun startVibration() {
        stopVibration()
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(VibratorManager::class.java)
            vm.defaultVibrator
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
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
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
        super.onDestroy()
    }
}
