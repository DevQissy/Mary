package com.devqissy.mary.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.devqissy.mary.MainActivity
import com.devqissy.mary.R
import com.devqissy.mary.agent.AgentController
import com.devqissy.mary.data.SettingsStore
import com.devqissy.mary.service.AgentAccessibilityService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.File
import java.util.Locale

data class WakeWordState(
    val isRunning: Boolean = false,
    val isLoading: Boolean = false,
    val isPaused: Boolean = false,
    val activeKeyword: String = "",
    val errorMessage: String? = null
)

class WakeWordService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var initJob: Job? = null
    private var model: Model? = null
    private var speechService: SpeechService? = null
    private var commandVoiceManager: VoiceInputManager? = null
    private var currentPhrase = "هی مری"
    private var resumeTask: Runnable? = null
    private var lastTriggerRealtimeMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopAndShutdown()
                return START_NOT_STICKY
            }

            ACTION_PAUSE -> {
                pauseDetector()
                return START_STICKY
            }

            ACTION_RESUME -> {
                scheduleResume()
                return START_STICKY
            }

            else -> {
                startDetectorForeground()
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        cancelPendingResume()
        stopCommandVoiceCapture(hideOverlay = true)
        initJob?.cancel()
        releaseSpeechService()
        releaseModel()
        serviceScope.cancel()
        _state.value = _state.value.copy(isRunning = false, isLoading = false, isPaused = false)
        super.onDestroy()
    }

    private fun startDetectorForeground() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            failAndStop(getString(R.string.wake_err_mic_denied))
            return
        }

        val config = SettingsStore(this).load()
        currentPhrase = config.activeWakeWordLabel
        ensureNotificationChannel()

        try {
            val notification = buildNotification(currentPhrase, loading = true, paused = false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start foreground microphone service", e)
            failAndStop(getString(R.string.wake_err_fg_failed, e.message.orEmpty()))
            return
        }

        initJob?.cancel()
        releaseSpeechService()
        _state.value = WakeWordState(
            isRunning = false,
            isLoading = true,
            isPaused = false,
            activeKeyword = currentPhrase,
            errorMessage = null
        )

        initJob = serviceScope.launch {
            try {
                val loadedModel = model ?: withContext(Dispatchers.IO) {
                    LibVosk.setLogLevel(LogLevel.WARNINGS)
                    val modelDir = ensureBundledModelUnpacked()
                    Model(modelDir.absolutePath)
                }.also { model = it }

                startVoskListener(loadedModel)
                _state.value = WakeWordState(
                    isRunning = true,
                    isLoading = false,
                    isPaused = false,
                    activeKeyword = currentPhrase,
                    errorMessage = null
                )
                updateNotification(loading = false, paused = false)
                Log.d(TAG, "Vosk offline wake-word listening started ($currentPhrase)")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize Vosk wake word", e)
                failAndStop(getString(R.string.wake_err_vosk_init, e.message.orEmpty()))
            }
        }
    }

    private fun startVoskListener(voskModel: Model) {
        releaseSpeechService()
        val grammar = WakeWordMatcher.buildGrammarJson(currentPhrase)
        val recognizer = Recognizer(voskModel, SAMPLE_RATE, grammar)
        val listener = object : RecognitionListener {
            override fun onPartialResult(hypothesis: String?) {
                handleHypothesis(hypothesis)
            }

            override fun onResult(hypothesis: String?) {
                handleHypothesis(hypothesis)
            }

            override fun onFinalResult(hypothesis: String?) {
                handleHypothesis(hypothesis)
            }

            override fun onError(exception: Exception?) {
                Log.e(TAG, "Vosk recognition error", exception)
                if (_state.value.isRunning && !_state.value.isPaused) {
                    scheduleResume()
                }
            }

            override fun onTimeout() {
                if (_state.value.isRunning && !_state.value.isPaused) {
                    scheduleResume()
                }
            }
        }

        val service = SpeechService(recognizer, SAMPLE_RATE)
        speechService = service
        service.startListening(listener)
    }

    private fun handleHypothesis(hypothesisJson: String?) {
        if (!_state.value.isRunning || _state.value.isPaused) return
        if (!WakeWordMatcher.matchesHypothesisJson(hypothesisJson, currentPhrase)) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastTriggerRealtimeMs < TRIGGER_COOLDOWN_MS) return
        lastTriggerRealtimeMs = now

        mainHandler.post { onWakeWordDetected() }
    }

    private fun onWakeWordDetected() {
        Log.d(TAG, "Wake word detected: $currentPhrase")
        pauseDetector()
        playWakeTone()

        val overlay = AgentAccessibilityService.instance?.overlayController
        if (overlay != null) {
            overlay.showVoiceListening {
                stopCommandVoiceCapture(hideOverlay = true)
                scheduleResume()
            }
            mainHandler.postDelayed({ startInlineCommandVoiceCapture() }, 180L)
        } else {
            runCatching {
                startActivity(CommandPromptActivity.createIntent(this, startVoice = true))
            }.onFailure { err ->
                Log.e(TAG, "Failed to launch voice prompt after wake word", err)
                scheduleResume()
            }
        }
    }

    private fun startInlineCommandVoiceCapture() {
        val manager = commandVoiceManager ?: VoiceInputManager(this).also { commandVoiceManager = it }
        val overlay = AgentAccessibilityService.instance?.overlayController
        val langTag = if (Locale.getDefault().language == "fa") "fa-IR" else Locale.getDefault().toLanguageTag()

        manager.startListening(
            languageTag = langTag,
            onRmsChanged = { rms -> overlay?.updateVoiceRms(rms) },
            onResult = { finalText ->
                stopCommandVoiceCapture(hideOverlay = false)
                overlay?.hideVoiceListening(keepActiveForAgent = true)
                AgentController.start(finalText, applicationContext, minimizeOwnApp = false)
                scheduleResume()
            },
            onError = { err ->
                Log.w(TAG, "Inline wake voice capture ended with error: $err")
                stopCommandVoiceCapture(hideOverlay = true)
                scheduleResume()
            }
        )
    }

    private fun stopCommandVoiceCapture(hideOverlay: Boolean) {
        commandVoiceManager?.stop()
        if (hideOverlay) {
            AgentAccessibilityService.instance?.overlayController?.hideVoiceListening(keepActiveForAgent = false)
        }
    }

    private fun pauseDetector() {
        cancelPendingResume()
        releaseSpeechService()
        if (_state.value.isRunning) {
            _state.value = _state.value.copy(isPaused = true)
            updateNotification(loading = false, paused = true)
        }
    }

    private fun scheduleResume() {
        cancelPendingResume()
        val voskModel = model ?: return
        val task = Runnable {
            try {
                startVoskListener(voskModel)
                _state.value = _state.value.copy(
                    isRunning = true,
                    isLoading = false,
                    isPaused = false,
                    errorMessage = null
                )
                updateNotification(loading = false, paused = false)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to resume Vosk", e)
                failAndStop(getString(R.string.wake_err_vosk_resume, e.message.orEmpty()))
            }
        }
        resumeTask = task
        mainHandler.postDelayed(task, 420L)
    }

    private fun cancelPendingResume() {
        resumeTask?.let { mainHandler.removeCallbacks(it) }
        resumeTask = null
    }

    private fun ensureBundledModelUnpacked(): File {
        val targetDir = File(filesDir, MODEL_ASSET_DIR)
        val readyMarker = File(targetDir, READY_MARKER_NAME)
        if (readyMarker.exists()) {
            return targetDir
        }

        if (targetDir.exists()) {
            targetDir.deleteRecursively()
        }
        targetDir.mkdirs()

        copyAssetTree(MODEL_ASSET_DIR, targetDir)
        readyMarker.writeText("ok")
        return targetDir
    }

    private fun copyAssetTree(assetPath: String, targetDir: File) {
        val entries = assets.list(assetPath).orEmpty()
        if (entries.isEmpty()) {
            assets.open(assetPath).use { input ->
                targetDir.outputStream().use { output -> input.copyTo(output) }
            }
            return
        }

        if (!targetDir.exists()) {
            targetDir.mkdirs()
        }
        for (entry in entries) {
            val childAsset = "$assetPath/$entry"
            val childTarget = File(targetDir, entry)
            val subEntries = assets.list(childAsset).orEmpty()
            if (subEntries.isNotEmpty()) {
                copyAssetTree(childAsset, childTarget)
            } else {
                assets.open(childAsset).use { input ->
                    childTarget.outputStream().use { output -> input.copyTo(output) }
                }
            }
        }
    }

    private fun playWakeTone() {
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 130)
            mainHandler.postDelayed({ runCatching { tone.release() } }, 220L)
        }
    }

    private fun failAndStop(message: String) {
        cancelPendingResume()
        releaseSpeechService()
        val store = SettingsStore(this)
        store.save(store.load().copy(wakeWordEnabled = false))
        _state.value = WakeWordState(
            isRunning = false,
            isLoading = false,
            isPaused = false,
            activeKeyword = currentPhrase,
            errorMessage = message
        )
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopAndShutdown() {
        cancelPendingResume()
        stopCommandVoiceCapture(hideOverlay = true)
        initJob?.cancel()
        releaseSpeechService()
        releaseModel()
        val store = SettingsStore(this)
        store.save(store.load().copy(wakeWordEnabled = false))
        _state.value = WakeWordState(
            isRunning = false,
            isLoading = false,
            isPaused = false,
            activeKeyword = currentPhrase,
            errorMessage = null
        )
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun releaseSpeechService() {
        speechService?.let { svc ->
            runCatching { svc.stop() }
            runCatching { svc.shutdown() }
        }
        speechService = null
    }

    private fun releaseModel() {
        model?.let { m -> runCatching { m.close() } }
        model = null
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.wake_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.wake_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun updateNotification(loading: Boolean, paused: Boolean) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(currentPhrase, loading, paused))
    }

    private fun buildNotification(keyword: String, loading: Boolean, paused: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, WakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val content = when {
            loading -> getString(R.string.wake_notif_loading)
            paused -> getString(R.string.wake_notif_paused)
            else -> getString(R.string.wake_notif_listening, keyword)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle(getString(R.string.wake_notif_title))
            .setContentText(content)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .addAction(0, getString(R.string.wake_notif_stop), stopIntent)
            .build()
    }

    companion object {
        private const val TAG = "MaryWakeWord"
        private const val CHANNEL_ID = "mary_wake_word_channel"
        private const val NOTIFICATION_ID = 4102
        private const val SAMPLE_RATE = 16000.0f
        private const val TRIGGER_COOLDOWN_MS = 2500L
        private const val MODEL_ASSET_DIR = "vosk-model-fa"
        private const val READY_MARKER_NAME = ".unpacked_v042"

        private const val ACTION_START = "com.devqissy.mary.action.WAKE_START"
        private const val ACTION_PAUSE = "com.devqissy.mary.action.WAKE_PAUSE"
        private const val ACTION_RESUME = "com.devqissy.mary.action.WAKE_RESUME"
        private const val ACTION_STOP = "com.devqissy.mary.action.WAKE_STOP"

        private val _state = MutableStateFlow(WakeWordState())
        val state: StateFlow<WakeWordState> = _state.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, WakeWordService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, WakeWordService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
        }

        fun pauseIfRunning(context: Context) {
            if (!_state.value.isRunning) return
            val intent = Intent(context, WakeWordService::class.java).setAction(ACTION_PAUSE)
            runCatching { context.startService(intent) }
        }

        fun resumeIfRunning(context: Context) {
            if (!_state.value.isRunning) return
            val intent = Intent(context, WakeWordService::class.java).setAction(ACTION_RESUME)
            runCatching { context.startService(intent) }
        }
    }
}
