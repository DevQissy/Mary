package com.devqissy.mariaagent.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Base64
import android.view.Display
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.devqissy.mariaagent.agent.AgentController
import com.devqissy.mariaagent.data.SettingsStore
import com.devqissy.mariaagent.model.ScreenSnapshot
import com.devqissy.mariaagent.overlay.CursorOverlayController
import com.devqissy.mariaagent.voice.VoicePromptActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

class AgentAccessibilityService : AccessibilityService() {

    var overlayController: CursorOverlayController? = null
        private set

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true

        val settings = SettingsStore(this).load()
        overlayController = CursorOverlayController(
            context = this,
            onRunCommand = { command ->
                AgentController.start(command, applicationContext)
            },
            onVoiceRequested = {
                launchVoicePrompt()
            },
            onStopRequested = {
                AgentController.stop()
            }
        ).also {
            it.attach(showFloatingCursor = settings.showFloatingButton)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Screen snapshots are pulled on demand during the agent loop.
    }

    override fun onInterrupt() {
        AgentController.stop()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        cleanup()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    private fun cleanup() {
        AgentController.stop()
        overlayController?.detach()
        overlayController = null
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
    }

    fun updateFloatingDockPreference(enabled: Boolean) {
        overlayController?.setFloatingDockEnabled(enabled)
    }

    private fun launchVoicePrompt() {
        val intent = Intent(this, VoicePromptActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { startActivity(intent) }
    }

    suspend fun captureScreen(includeScreenshot: Boolean): ScreenSnapshot {
        val (width, height) = getScreenSize()
        val root = findActiveAppRoot()
        val pkg = root?.packageName?.toString().orEmpty()
        val nodes = ScreenReader.collectNodes(root, width, height)
        val screenshot = if (includeScreenshot) captureScreenshotBase64() else null
        return ScreenSnapshot(
            packageName = pkg,
            screenWidth = width,
            screenHeight = height,
            nodes = nodes,
            screenshotBase64 = screenshot
        )
    }

    suspend fun performTap(x: Int, y: Int): Boolean {
        val path = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 65L)
        return dispatchGestureSuspending(
            GestureDescription.Builder().addStroke(stroke).build()
        )
    }

    suspend fun performLongPress(x: Int, y: Int): Boolean {
        val path = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 700L)
        return dispatchGestureSuspending(
            GestureDescription.Builder().addStroke(stroke).build()
        )
    }

    suspend fun performSwipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Long): Boolean {
        val path = Path().apply {
            moveTo(x1.toFloat(), y1.toFloat())
            lineTo(x2.toFloat(), y2.toFloat())
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(120L, 2000L))
        return dispatchGestureSuspending(
            GestureDescription.Builder().addStroke(stroke).build()
        )
    }

    suspend fun performType(text: String, x: Int?, y: Int?, submit: Boolean): Boolean {
        if (x != null && y != null) {
            performTap(x, y)
            delay(350L)
        }

        val root = findActiveAppRoot() ?: return false
        val target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: findEditableNode(root, x, y)
            ?: return false

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val typed = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)

        if (typed && submit && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            delay(200L)
            target.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }
        return typed
    }

    fun performGlobal(action: Int): Boolean = performGlobalAction(action)

    fun openApp(query: String): Boolean {
        val raw = query.trim().lowercase()
        if (raw.isBlank()) return false

        val aliases = APP_ALIASES[raw] ?: listOf(raw)
        val pm = packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launcherIntent, 0)

        val candidates = apps.map { info ->
            val pkg = info.activityInfo.packageName
            val label = info.loadLabel(pm)?.toString().orEmpty()
            Triple(pkg, label.lowercase(), info)
        }

        val match = aliases.firstNotNullOfOrNull { term ->
            candidates.firstOrNull { (_, label, _) -> label == term }
                ?: candidates.firstOrNull { (pkg, _, _) -> pkg.lowercase() == term }
                ?: candidates.firstOrNull { (_, label, _) -> label.contains(term) }
                ?: candidates.firstOrNull { (pkg, _, _) -> pkg.lowercase().contains(term) }
        } ?: return false

        val launch = pm.getLaunchIntentForPackage(match.first) ?: return false
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching {
            startActivity(launch)
            true
        }.getOrDefault(false)
    }

    private fun findActiveAppRoot(): AccessibilityNodeInfo? {
        val primary = rootInActiveWindow
        if (primary != null && primary.packageName?.toString() != packageName) {
            return primary
        }
        val windowRoot = windows
            ?.asSequence()
            ?.filter { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION }
            ?.mapNotNull { it.root }
            ?.firstOrNull { it.packageName?.toString() != packageName }
        return windowRoot ?: primary
    }

    private fun findEditableNode(
        root: AccessibilityNodeInfo,
        x: Int?,
        y: Int?
    ): AccessibilityNodeInfo? {
        val editables = mutableListOf<AccessibilityNodeInfo>()
        fun walk(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 25) return
            if (node.isEditable && node.isVisibleToUser) {
                editables += node
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                walk(child, depth + 1)
            }
        }
        walk(root, 0)
        if (editables.isEmpty()) return null

        if (x != null && y != null) {
            editables.firstOrNull { node ->
                val r = Rect()
                node.getBoundsInScreen(r)
                r.contains(x, y)
            }?.let { return it }
        }
        return editables.firstOrNull { it.isFocused } ?: editables.first()
    }

    private fun getScreenSize(): Pair<Int, Int> {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
    }

    private suspend fun dispatchGestureSuspending(gesture: GestureDescription): Boolean {
        return suspendCancellableCoroutine { cont ->
            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
                null
            )
            if (!dispatched && cont.isActive) {
                cont.resume(false)
            }
        }
    }

    private suspend fun captureScreenshotBase64(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return suspendCancellableCoroutine { cont ->
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(result: ScreenshotResult) {
                        val encoded = runCatching {
                            val hwBitmap = Bitmap.wrapHardwareBuffer(
                                result.hardwareBuffer,
                                result.colorSpace
                            )
                            result.hardwareBuffer.close()
                            if (hwBitmap == null) return@runCatching null
                            val swBitmap = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                            hwBitmap.recycle()
                            val maxH = 720f
                            val scale = (maxH / swBitmap.height).coerceAtMost(1f)
                            val scaled = if (scale < 1f) {
                                Bitmap.createScaledBitmap(
                                    swBitmap,
                                    (swBitmap.width * scale).toInt().coerceAtLeast(1),
                                    (swBitmap.height * scale).toInt().coerceAtLeast(1),
                                    true
                                ).also { swBitmap.recycle() }
                            } else {
                                swBitmap
                            }
                            val baos = ByteArrayOutputStream()
                            scaled.compress(Bitmap.CompressFormat.JPEG, 60, baos)
                            scaled.recycle()
                            Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                        }.getOrNull()
                        if (cont.isActive) cont.resume(encoded)
                    }

                    override fun onFailure(errorCode: Int) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            )
        }
    }

    companion object {
        @Volatile
        var instance: AgentAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val APP_ALIASES = mapOf(
            "تنظیمات" to listOf("settings", "تنظیمات"),
            "کروم" to listOf("chrome", "کروم"),
            "تلگرام" to listOf("telegram", "تلگرام"),
            "واتساپ" to listOf("whatsapp", "واتساپ"),
            "اینستاگرام" to listOf("instagram", "اینستاگرام"),
            "یوتیوب" to listOf("youtube", "یوتیوب"),
            "دوربین" to listOf("camera", "دوربین"),
            "گالری" to listOf("gallery", "photos", "گالری"),
            "پیام" to listOf("messages", "messaging", "پیام"),
            "پیامک" to listOf("messages", "messaging", "پیام"),
            "تلفن" to listOf("phone", "dialer", "تلفن"),
            "مخاطبین" to listOf("contacts", "مخاطبین"),
            "ماشین حساب" to listOf("calculator", "ماشین حساب"),
            "ساعت" to listOf("clock", "ساعت"),
            "تقویم" to listOf("calendar", "تقویم"),
            "نقشه" to listOf("maps", "نقشه"),
            "پلی استور" to listOf("play store", "vending"),
            "جیمیل" to listOf("gmail", "جیمیل")
        )
    }
}
