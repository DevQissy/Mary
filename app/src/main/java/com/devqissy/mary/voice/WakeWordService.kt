package com.devqissy.mary.voice

import ai.picovoice.porcupine.Porcupine
import ai.picovoice.porcupine.PorcupineActivationException
import ai.picovoice.porcupine.PorcupineActivationLimitException
import ai.picovoice.porcupine.PorcupineActivationRefusedException
import ai.picovoice.porcupine.PorcupineException
import ai.picovoice.porcupine.PorcupineInvalidArgumentException
import ai.picovoice.porcupine.PorcupineManager
import ai.picovoice.porcupine.PorcupineManagerCallback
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
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.devqissy.mary.MainActivity
import com.devqissy.mary.R
import com.devqissy.mary.data.SettingsStore
import com.devqissy.mary.model.ApiConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class WakeWordState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val activeKeyword: String = "",
    val errorMessage: String? = null
)

class WakeWordService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var porcupineManager: PorcupineManager? = null
    private var currentKeywordLabel = ""
    private var resumeTask: Runnable? = null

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
        releasePorcupine()
        _state.value = _state.value.copy(isRunning = false, isPaused = false)
        super.onDestroy()
    }

    private fun startDetectorForeground() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            failAndStop("دسترسی میکروفون داده نشده است.")
            return
        }

        val config = SettingsStore(this).load()
        if (config.picovoiceAccessKey.isBlank()) {
            failAndStop("کلید Picovoice AccessKey در بخش تنظیمات وارد نشده است.")
            return
        }

        currentKeywordLabel = config.activeWakeWordLabel
        ensureNotificationChannel()

        try {
            val notification = buildNotification(currentKeywordLabel, paused = false)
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
            failAndStop("امکان اجرای سرویس میکروفون در پس‌زمینه نبود: ${e.message}")
            return
        }

        releasePorcupine()

        try {
            val manager = buildPorcupineManager(config)
            manager.start()
            porcupineManager = manager
            _state.value = WakeWordState(
                isRunning = true,
                isPaused = false,
                activeKeyword = currentKeywordLabel,
                errorMessage = null
            )
            Log.d(TAG, "Porcupine wake-word listening started ($currentKeywordLabel)")
        } catch (e: PorcupineActivationException) {
            Log.e(TAG, "Porcupine activation failed", e)
            failAndStop("کلید Picovoice نامعتبر است.")
        } catch (e: PorcupineActivationLimitException) {
            Log.e(TAG, "Porcupine activation limit reached", e)
            failAndStop("سقف دستگاه‌های مجاز برای این کلید Picovoice پر شده است.")
        } catch (e: PorcupineActivationRefusedException) {
            Log.e(TAG, "Porcupine activation refused", e)
            failAndStop("دسترسی کلید Picovoice رد شد.")
        } catch (e: PorcupineInvalidArgumentException) {
            Log.e(TAG, "Invalid Porcupine config", e)
            failAndStop("تنظیمات یا فایل .ppn برای Porcupine نامعتبر است: ${e.message}")
        } catch (e: PorcupineException) {
            Log.e(TAG, "Porcupine initialization failed", e)
            failAndStop("خطا در راه‌اندازی Porcupine: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected wake-word error", e)
            failAndStop("خطای غیرمنتظره در سرویس بیدارباش: ${e.message}")
        }
    }

    private fun buildPorcupineManager(config: ApiConfig): PorcupineManager {
        val callback = PorcupineManagerCallback { keywordIndex ->
            if (keywordIndex >= 0) {
                mainHandler.post { onWakeWordDetected() }
            }
        }

        val builder = PorcupineManager.Builder()
            .setAccessKey(config.picovoiceAccessKey.trim())
            .setSensitivity(config.wakeWordSensitivity.coerceIn(0.3f, 0.95f))

        val customFile = config.wakeWordCustomPath
            .takeIf { it.isNotBlank() }
            ?.let { File(it) }
            ?.takeIf { it.exists() && it.isFile }

        if (customFile != null) {
            builder.setKeywordPath(customFile.absolutePath)
        } else {
            val builtIn = runCatching {
                Porcupine.BuiltInKeyword.valueOf(config.wakeWordBuiltIn)
            }.getOrDefault(Porcupine.BuiltInKeyword.JARVIS)
            builder.setKeyword(builtIn)
        }

        return builder.build(applicationContext, callback)
    }

    private fun onWakeWordDetected() {
        Log.d(TAG, "Wake word detected: $currentKeywordLabel")
        pauseDetector()
        playWakeTone()
        runCatching {
            startActivity(CommandPromptActivity.createIntent(this, startVoice = true))
        }.onFailure { err ->
            Log.e(TAG, "Failed to launch voice prompt after wake word", err)
            scheduleResume()
        }
    }

    private fun pauseDetector() {
        cancelPendingResume()
        runCatching { porcupineManager?.stop() }
        if (_state.value.isRunning) {
            _state.value = _state.value.copy(isPaused = true)
            updateNotification(paused = true)
        }
    }

    private fun scheduleResume() {
        cancelPendingResume()
        if (porcupineManager == null) return
        val task = Runnable {
            try {
                porcupineManager?.start()
                _state.value = _state.value.copy(isRunning = true, isPaused = false, errorMessage = null)
                updateNotification(paused = false)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to resume Porcupine", e)
                failAndStop("خطا در شروع مجدد گوش دادن: ${e.message}")
            }
        }
        resumeTask = task
        mainHandler.postDelayed(task, 350L)
    }

    private fun cancelPendingResume() {
        resumeTask?.let { mainHandler.removeCallbacks(it) }
        resumeTask = null
    }

    private fun playWakeTone() {
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 130)
            mainHandler.postDelayed({ runCatching { tone.release() } }, 220L)
        }
    }

    private fun failAndStop(message: String) {
        releasePorcupine()
        val store = SettingsStore(this)
        store.save(store.load().copy(wakeWordEnabled = false))
        _state.value = WakeWordState(
            isRunning = false,
            isPaused = false,
            activeKeyword = currentKeywordLabel,
            errorMessage = message
        )
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopAndShutdown() {
        cancelPendingResume()
        releasePorcupine()
        val store = SettingsStore(this)
        store.save(store.load().copy(wakeWordEnabled = false))
        _state.value = WakeWordState(
            isRunning = false,
            isPaused = false,
            activeKeyword = currentKeywordLabel,
            errorMessage = null
        )
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun releasePorcupine() {
        porcupineManager?.let { manager ->
            runCatching { manager.stop() }
            runCatching { manager.delete() }
        }
        porcupineManager = null
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "بیدارباش صوتی Mary",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "گوش دادن آفلاین به کلمه بیدارباش برای فعال‌سازی صوتی Mary"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun updateNotification(paused: Boolean) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(currentKeywordLabel, paused))
    }

    private fun buildNotification(keyword: String, paused: Boolean): Notification {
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

        val content = if (paused) {
            "در حال دریافت فرمان صوتی..."
        } else {
            "در حال گوش دادن برای «$keyword»"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle("Mary آماده است")
            .setContentText(content)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "توقف", stopIntent)
            .build()
    }

    companion object {
        private const val TAG = "MaryWakeWord"
        private const val CHANNEL_ID = "mary_wake_word_channel"
        private const val NOTIFICATION_ID = 4102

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
