package com.calendarcallmereminder.app.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.calendarcallmereminder.app.domain.VoiceCommand
import com.calendarcallmereminder.app.domain.VoiceCommandParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class VoiceListenPhase {
    IDLE,
    PREPARING,
    LISTENING,
    TIMEOUT,
    PERMISSION_MISSING,
    ERROR
}

data class VoiceListenState(
    val phase: VoiceListenPhase = VoiceListenPhase.IDLE,
    val remainingSeconds: Int = 15,
    val lastHeard: String = "",
    val errorMessage: String? = null
)

/**
 * Fully offline Vosk voice-command listener for the After Attend screen.
 * - Uses bundled assets/model-en-us unpacked once into internal filesDir.
 * - Never requests RECORD_AUDIO permission during a call.
 * - Automatically stops microphone after 15 seconds, on command match, or on release().
 */
class OfflineVoiceCommandController(
    context: Context,
    private val onCommand: (VoiceCommand) -> Unit
) {
    companion object {
        const val SAMPLE_RATE = 16000.0f
        const val LISTEN_TIMEOUT_MS = 15_000L
        const val ASSET_MODEL_DIR = "model-en-us"
        private const val LOCAL_MODEL_DIR = "vosk-model-en-us"
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    private val _state = MutableStateFlow(VoiceListenState())
    val state: StateFlow<VoiceListenState> = _state.asStateFlow()

    @Volatile
    private var released = false

    @Volatile
    private var model: Model? = null

    @Volatile
    private var speechService: SpeechService? = null

    @Volatile
    private var recognizer: Recognizer? = null

    private val commandDispatched = AtomicBoolean(false)
    private var sessionId = 0
    private var listenDeadlineMs = 0L

    private val countdownRunnable = object : Runnable {
        override fun run() {
            if (released || _state.value.phase != VoiceListenPhase.LISTENING) return
            val leftMs = listenDeadlineMs - System.currentTimeMillis()
            if (leftMs <= 0L) {
                stopListening(finalPhase = VoiceListenPhase.TIMEOUT)
                return
            }
            val secs = ((leftMs + 999L) / 1000L).toInt().coerceIn(1, 15)
            _state.value = _state.value.copy(remainingSeconds = secs)
            mainHandler.postDelayed(this, 250L)
        }
    }

    fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun startListening() {
        if (released) return
        if (!hasMicPermission()) {
            _state.value = VoiceListenState(phase = VoiceListenPhase.PERMISSION_MISSING)
            return
        }

        stopInternal(updatePhase = null)
        commandDispatched.set(false)
        val mySession = ++sessionId
        _state.value = VoiceListenState(
            phase = VoiceListenPhase.PREPARING,
            remainingSeconds = 15
        )

        executor.execute {
            try {
                if (released || mySession != sessionId) return@execute

                val loadedModel = model ?: run {
                    val dir = unpackBundledModelIfNeeded()
                    Model(dir.absolutePath).also { model = it }
                }

                if (released || mySession != sessionId) return@execute

                val rec = Recognizer(loadedModel, SAMPLE_RATE, VoiceCommandParser.VOSK_GRAMMAR_JSON)
                val svc = SpeechService(rec, SAMPLE_RATE)

                recognizer = rec
                speechService = svc

                val listener = object : RecognitionListener {
                    override fun onPartialResult(hypothesis: String?) {
                        handleHypothesis(mySession, hypothesis, isFinal = false)
                    }

                    override fun onResult(hypothesis: String?) {
                        handleHypothesis(mySession, hypothesis, isFinal = true)
                    }

                    override fun onFinalResult(hypothesis: String?) {
                        handleHypothesis(mySession, hypothesis, isFinal = true)
                    }

                    override fun onError(exception: Exception?) {
                        if (released || mySession != sessionId) return
                        mainHandler.post {
                            if (released || mySession != sessionId) return@post
                            stopInternal(updatePhase = null)
                            _state.value = VoiceListenState(
                                phase = VoiceListenPhase.ERROR,
                                errorMessage = "Voice recognition unavailable"
                            )
                        }
                    }

                    override fun onTimeout() {
                        if (released || mySession != sessionId) return
                        mainHandler.post {
                            if (released || mySession != sessionId) return@post
                            stopListening(finalPhase = VoiceListenPhase.TIMEOUT)
                        }
                    }
                }

                mainHandler.post {
                    if (released || mySession != sessionId) {
                        runCatching { svc.stop(); svc.shutdown() }
                        runCatching { rec.close() }
                        return@post
                    }
                    listenDeadlineMs = System.currentTimeMillis() + LISTEN_TIMEOUT_MS
                    _state.value = VoiceListenState(
                        phase = VoiceListenPhase.LISTENING,
                        remainingSeconds = 15
                    )
                    svc.startListening(listener, LISTEN_TIMEOUT_MS.toInt())
                    mainHandler.removeCallbacks(countdownRunnable)
                    mainHandler.postDelayed(countdownRunnable, 250L)
                }
            } catch (e: Exception) {
                if (released || mySession != sessionId) return@execute
                mainHandler.post {
                    _state.value = VoiceListenState(
                        phase = VoiceListenPhase.ERROR,
                        errorMessage = "Could not start offline mic"
                    )
                }
            }
        }
    }

    private fun handleHypothesis(mySession: Int, json: String?, isFinal: Boolean) {
        if (released || mySession != sessionId) return
        val heard = VoiceCommandParser.extractTextFromVoskJson(json)
        if (heard.isNotBlank() && heard != "[unk]") {
            mainHandler.post {
                if (!released && mySession == sessionId && _state.value.phase == VoiceListenPhase.LISTENING) {
                    _state.value = _state.value.copy(lastHeard = heard)
                }
            }
        }

        val cmd = VoiceCommandParser.parse(heard) ?: return
        if (commandDispatched.compareAndSet(false, true)) {
            mainHandler.post {
                if (released || mySession != sessionId) return@post
                stopInternal(updatePhase = VoiceListenPhase.IDLE)
                onCommand(cmd)
            }
        }
    }

    fun stopListening(finalPhase: VoiceListenPhase = VoiceListenPhase.IDLE) {
        sessionId++
        stopInternal(updatePhase = finalPhase)
    }

    private fun stopInternal(updatePhase: VoiceListenPhase?) {
        mainHandler.removeCallbacks(countdownRunnable)
        val svc = speechService
        val rec = recognizer
        speechService = null
        recognizer = null

        runCatching { svc?.stop() }
        runCatching { svc?.shutdown() }
        runCatching { rec?.close() }

        if (updatePhase != null) {
            _state.value = _state.value.copy(
                phase = updatePhase,
                remainingSeconds = if (updatePhase == VoiceListenPhase.TIMEOUT) 0 else _state.value.remainingSeconds
            )
        }
    }

    fun release() {
        if (released) return
        released = true
        sessionId++
        stopInternal(updatePhase = VoiceListenPhase.IDLE)
        val m = model
        model = null
        executor.execute {
            runCatching { m?.close() }
        }
        executor.shutdown()
    }

    private fun unpackBundledModelIfNeeded(): File {
        val targetDir = File(appContext.filesDir, LOCAL_MODEL_DIR)
        val assetManager = appContext.assets
        val bundledUuid = runCatching {
            assetManager.open("$ASSET_MODEL_DIR/uuid").bufferedReader().use { it.readText().trim() }
        }.getOrNull() ?: error("Bundled Vosk model is missing from assets/$ASSET_MODEL_DIR")

        val localUuidFile = File(targetDir, "uuid")
        if (localUuidFile.exists() && localUuidFile.readText().trim() == bundledUuid) {
            return targetDir
        }

        if (targetDir.exists()) {
            targetDir.deleteRecursively()
        }
        targetDir.mkdirs()

        copyAssetFolder(ASSET_MODEL_DIR, targetDir)
        return targetDir
    }

    private fun copyAssetFolder(assetPath: String, destDir: File) {
        val assetManager = appContext.assets
        val children = assetManager.list(assetPath) ?: return
        if (children.isEmpty()) {
            // Leaf file
            destDir.parentFile?.mkdirs()
            assetManager.open(assetPath).use { input ->
                destDir.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            return
        }
        destDir.mkdirs()
        for (child in children) {
            copyAssetFolder("$assetPath/$child", File(destDir, child))
        }
    }
}
