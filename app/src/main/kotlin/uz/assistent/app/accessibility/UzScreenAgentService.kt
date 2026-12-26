package uz.assistent.app.accessibility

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
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import uz.assistent.domain.model.Attachment
import uz.assistent.domain.model.AttachmentKind
import uz.assistent.domain.ai.ScreenAgentBridge
import uz.assistent.domain.ai.ScreenAgentDriver
import uz.assistent.domain.ai.ScreenNodeInfo
import uz.assistent.domain.ai.ScreenSnapshot
import uz.assistent.domain.core.JarvisEventType
import uz.assistent.domain.core.SharedEventBus
import uz.assistent.domain.skydive.SkydiveAnnotation
import uz.assistent.domain.skydive.SkydiveRuntime
import uz.assistent.domain.tools.BlockedAppsPolicy
import uz.assistent.domain.tools.BlockedAppsRuntimeGuard
import uz.assistent.domain.tools.HighlightBounds
import uz.assistent.domain.tools.OverlayHighlightPolicy
import uz.assistent.domain.tools.ScreenOverlayRuntimeGuard
import uz.assistent.domain.ultron.UltronSafetyShield

class UzScreenAgentService : AccessibilityService(), ScreenAgentDriver {

    private var overlayController: OverlayHighlightController? = null
    private val screenshotExecutor by lazy { Executors.newSingleThreadExecutor() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        overlayController = OverlayHighlightController(this)
        ScreenAgentBridge.attach(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val type = event?.eventType ?: return
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString().orEmpty()
            if (BlockedAppsPolicy.isBlockedPackage(pkg, BlockedAppsRuntimeGuard.blockedPackages)) {
                overlayController?.hide()
            }
            ScreenAgentBridge.notifyScreenChanged()
        } else if (type == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            val pkg = event.packageName?.toString().orEmpty()
            if (pkg.isNotBlank() && pkg != packageName) {
                val tookOver = SkydiveRuntime.coordinator.takeoverGuard.onUserInteraction("user_screen_touch")
                if (tookOver) {
                    overlayController?.hide()
                }
            }
            ScreenAgentBridge.notifyScreenChanged()
        } else if (type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            ScreenAgentBridge.notifyScreenChanged()
        }
    }

    override fun onInterrupt() {
        overlayController?.hide()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        overlayController?.release()
        overlayController = null
        ScreenAgentBridge.detach(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        overlayController?.release()
        overlayController = null
        runCatching { screenshotExecutor.shutdown() }
        ScreenAgentBridge.detach(this)
        super.onDestroy()
    }

    override fun readScreen(): ScreenSnapshot {
        val root = rootInActiveWindow ?: return ScreenSnapshot()
        val activePkg = root.packageName?.toString().orEmpty()
        val collected = ArrayList<ScreenNodeInfo>()
        collectDisplayNodes(root, collected)
        return ScreenSnapshot(
            activePackage = activePkg,
            nodes = collected,
        )
    }

    override fun highlightTarget(query: String, dangerous: Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        val activePkg = root.packageName?.toString().orEmpty()
        if (BlockedAppsPolicy.isBlockedPackage(activePkg, BlockedAppsRuntimeGuard.blockedPackages)) {
            overlayController?.hide()
            return false
        }
        val target = findTargetNode(root, query) ?: return false
        val rect = Rect()
        target.getBoundsInScreen(rect)
        val bounds = HighlightBounds.fromRaw(rect.left, rect.top, rect.right, rect.bottom)
        if (!OverlayHighlightPolicy.shouldShow(
                overlayEnabled = ScreenOverlayRuntimeGuard.enabled,
                activePackage = activePkg,
                blockedPackages = BlockedAppsRuntimeGuard.blockedPackages,
                bounds = bounds,
            )
        ) {
            return false
        }
        val displayTarget = nodeLabel(target).ifBlank { query.trim() }
        val tone = OverlayHighlightPolicy.resolveTone(displayTarget, explicitDangerous = dangerous)
        val label = OverlayHighlightPolicy.formatLabel(displayTarget, tone)
        overlayController?.show(bounds!!, label, tone)
        return true
    }

    override fun showAnnotations(annotations: List<SkydiveAnnotation>, durationMs: Long): Boolean {
        val root = rootInActiveWindow ?: return false
        val activePkg = root.packageName?.toString().orEmpty()
        if (!ScreenOverlayRuntimeGuard.enabled ||
            BlockedAppsPolicy.isBlockedPackage(activePkg, BlockedAppsRuntimeGuard.blockedPackages)
        ) {
            overlayController?.hide()
            return false
        }
        val valid = annotations.filter { it.bounds.isValid }
        if (valid.isEmpty()) return false
        overlayController?.showAnnotations(valid, durationMs)
        return true
    }

    override fun hideHighlight() {
        overlayController?.hide()
    }

    override fun tap(query: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val activePkg = root.packageName?.toString().orEmpty()
        if (BlockedAppsPolicy.isBlockedPackage(activePkg, BlockedAppsRuntimeGuard.blockedPackages)) {
            overlayController?.hide()
            SharedEventBus.instance.publish(
                JarvisEventType.SECURITY_ALERT,
                source = "ultron",
                payload = mapOf("action" to "tap", "package" to activePkg, "reason" to "blocked_app"),
            )
            return false
        }
        val target = findTargetNode(root, query) ?: return false
        SkydiveRuntime.coordinator.takeoverGuard.beginAgentAction()
        return try {
            if (clickNodeOrParent(target)) {
                true
            } else {
                // Ba'zi Flutter/Unity/WebView tugmalari ACTION_CLICK qabul qilmaydi: koordinata bilan bosamiz.
                val rect = Rect()
                target.getBoundsInScreen(rect)
                val bounds = HighlightBounds.fromRaw(rect.left, rect.top, rect.right, rect.bottom) ?: return false
                tapAtInternal(bounds.centerX.toFloat(), bounds.centerY.toFloat())
            }
        } finally {
            SkydiveRuntime.coordinator.takeoverGuard.endAgentAction()
        }
    }

    override fun tapAt(x: Float, y: Float): Boolean {
        val root = rootInActiveWindow ?: return false
        val activePkg = root.packageName?.toString().orEmpty()
        if (BlockedAppsPolicy.isBlockedPackage(activePkg, BlockedAppsRuntimeGuard.blockedPackages)) {
            overlayController?.hide()
            SharedEventBus.instance.publish(
                JarvisEventType.SECURITY_ALERT,
                source = "ultron",
                payload = mapOf("action" to "tap_at", "package" to activePkg, "reason" to "blocked_app"),
            )
            return false
        }
        SkydiveRuntime.coordinator.takeoverGuard.beginAgentAction()
        return try {
            tapAtInternal(x, y)
        } finally {
            SkydiveRuntime.coordinator.takeoverGuard.endAgentAction()
        }
    }

    private fun tapAtInternal(x: Float, y: Float): Boolean {
        val dm = resources.displayMetrics
        val safeX = x.coerceIn(0f, (dm.widthPixels - 1).coerceAtLeast(1).toFloat())
        val safeY = y.coerceIn(0f, (dm.heightPixels - 1).coerceAtLeast(1).toFloat())
        val path = Path().apply { moveTo(safeX, safeY) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 60L))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    private fun findTargetNode(root: AccessibilityNodeInfo, query: String): AccessibilityNodeInfo? {
        val clean = query.trim()
        if (clean.isEmpty()) return null

        if (clean.startsWith("#")) {
            val idx = clean.drop(1).toIntOrNull()
            if (idx != null) {
                val allNodes = ArrayList<AccessibilityNodeInfo>()
                collectDisplayNodesRaw(root, allNodes)
                val target = allNodes.getOrNull(idx)
                if (target != null) return target
            }
        }

        val needle = clean.lowercase()
        val candidates = ArrayList<AccessibilityNodeInfo>()
        findMatchingNodes(root, needle, candidates)
        return candidates.firstOrNull { nodeLabel(it).lowercase() == needle && it.isEnabled && it.isClickable }
            ?: candidates.firstOrNull { nodeLabel(it).lowercase() == needle && it.isEnabled }
            ?: candidates.firstOrNull { it.isEnabled && it.isClickable }
            ?: candidates.firstOrNull { it.isEnabled }
            ?: candidates.firstOrNull()
    }

    override fun typeText(text: String, targetFieldQuery: String, submitAfter: Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        val activePkg = root.packageName?.toString().orEmpty()
        if (BlockedAppsPolicy.isBlockedPackage(activePkg, BlockedAppsRuntimeGuard.blockedPackages)) {
            return false
        }
        val editables = ArrayList<AccessibilityNodeInfo>()
        collectEditableNodes(root, editables)
        if (editables.isEmpty()) return false

        val needle = targetFieldQuery.trim().lowercase()
        val chosen = when {
            needle.isNotEmpty() -> editables.firstOrNull { node ->
                nodeLabel(node).lowercase().contains(needle)
            } ?: editables.firstOrNull { it.isFocused } ?: editables.first()
            else -> editables.firstOrNull { it.isFocused } ?: editables.first()
        }

        chosen.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        chosen.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val typed = chosen.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!typed) return false

        if (submitAfter) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val imeDone = chosen.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
                if (imeDone) return true
            }
            val sendLabels = listOf("send", "yuborish", "jo'natish", "отправить", "search", "qidirish", "найти", "go")
            for (lbl in sendLabels) {
                if (tap(lbl)) break
            }
        }
        return true
    }

    override fun scroll(forward: Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        val action = if (forward) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        val scrollable = findScrollableNode(root)
        if (scrollable?.performAction(action) == true) return true
        // Ba'zi ilovalar ACTION_SCROLL'ni qo'llamaydi: barmoq harakati (gesture) bilan aylantiramiz.
        val dm = resources.displayMetrics
        val cx = dm.widthPixels / 2f
        val startY = if (forward) dm.heightPixels * 0.74f else dm.heightPixels * 0.30f
        val endY = if (forward) dm.heightPixels * 0.30f else dm.heightPixels * 0.74f
        val path = Path().apply {
            moveTo(cx, startY)
            lineTo(cx, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 280L))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    override fun pressBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    override fun pressHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    override suspend fun captureScreenshot(): Attachment? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val root = rootInActiveWindow ?: return null
        val activePkg = root.packageName?.toString().orEmpty()
        if (BlockedAppsPolicy.isBlockedPackage(activePkg, BlockedAppsRuntimeGuard.blockedPackages)) return null
        val risk = UltronSafetyShield.inspect(readScreen(), BlockedAppsRuntimeGuard.blockedPackages)
        if (risk.isBlockedApp || risk.isSensitiveScreen) {
            SharedEventBus.instance.publish(
                JarvisEventType.SECURITY_ALERT,
                source = "ultron",
                payload = mapOf(
                    "action" to "screenshot_blocked",
                    "package" to activePkg,
                    "signals" to risk.matchedSignals.joinToString(","),
                ),
            )
            return null
        }
        return suspendCancellableCoroutine { cont ->
            runCatching {
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    screenshotExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            val att = runCatching {
                                val hw = Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, screenshot.colorSpace)
                                val sw = hw?.copy(Bitmap.Config.ARGB_8888, false)
                                hw?.recycle()
                                screenshot.hardwareBuffer.close()
                                if (sw == null) return@runCatching null
                                val maxDim = 1080
                                val scaled = if (sw.width <= maxDim && sw.height <= maxDim) {
                                    sw
                                } else {
                                    val ratio = maxDim.toFloat() / maxOf(sw.width, sw.height).toFloat()
                                    val s = Bitmap.createScaledBitmap(
                                        sw,
                                        (sw.width * ratio).toInt().coerceAtLeast(1),
                                        (sw.height * ratio).toInt().coerceAtLeast(1),
                                        true,
                                    )
                                    if (s !== sw) sw.recycle()
                                    s
                                }
                                val out = ByteArrayOutputStream()
                                scaled.compress(Bitmap.CompressFormat.JPEG, 75, out)
                                scaled.recycle()
                                val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                                Attachment(
                                    id = UUID.randomUUID().toString(),
                                    name = "screen_${System.currentTimeMillis()}.jpg",
                                    mimeType = "image/jpeg",
                                    kind = AttachmentKind.IMAGE,
                                    base64Data = b64,
                                )
                            }.getOrNull()
                            if (cont.isActive) cont.resume(att)
                        }

                        override fun onFailure(errorCode: Int) {
                            if (cont.isActive) cont.resume(null)
                        }
                    },
                )
            }.onFailure { if (cont.isActive) cont.resume(null) }
        }
    }

    private fun shouldDisplayNode(node: AccessibilityNodeInfo, label: String): Boolean =
        label.isNotBlank() || node.isEditable

    private fun collectDisplayNodes(
        node: AccessibilityNodeInfo,
        out: MutableList<ScreenNodeInfo>,
    ) {
        if (out.size >= 60 || node.isPassword) return
        val label = nodeLabel(node)
        val viewId = node.viewIdResourceName?.substringAfterLast('/').orEmpty()
        if (shouldDisplayNode(node, label)) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val bounds = HighlightBounds.fromRaw(rect.left, rect.top, rect.right, rect.bottom)
            out += ScreenNodeInfo(
                index = out.size,
                label = label.ifBlank { "Kiritish maydoni" }.take(120),
                className = node.className?.toString()?.substringAfterLast('.').orEmpty(),
                clickable = node.isClickable,
                editable = node.isEditable,
                scrollable = node.isScrollable,
                focused = node.isFocused,
                viewId = viewId,
                bounds = bounds,
            )
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectDisplayNodes(child, out)
        }
    }

    private fun collectDisplayNodesRaw(
        node: AccessibilityNodeInfo,
        out: MutableList<AccessibilityNodeInfo>,
    ) {
        if (out.size >= 60 || node.isPassword) return
        val label = nodeLabel(node)
        if (shouldDisplayNode(node, label)) {
            out += node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectDisplayNodesRaw(child, out)
        }
    }

    private fun collectEditableNodes(
        node: AccessibilityNodeInfo,
        out: MutableList<AccessibilityNodeInfo>,
    ) {
        if (node.isPassword) return
        if (node.isEditable) out += node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectEditableNodes(child, out)
        }
    }

    private fun findMatchingNodes(
        node: AccessibilityNodeInfo,
        needle: String,
        out: MutableList<AccessibilityNodeInfo>,
    ) {
        if (node.isPassword) return
        val lbl = nodeLabel(node).lowercase()
        if (lbl.isNotBlank() && lbl.contains(needle)) {
            out += node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            findMatchingNodes(child, needle, out)
        }
    }

    private fun findScrollableNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findScrollableNode(child)
            if (found != null) return found
        }
        return null
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        var depth = 0
        while (cur != null && depth < 5) {
            if (cur.isClickable && cur.isEnabled) {
                if (cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            }
            cur = cur.parent
            depth++
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private fun nodeLabel(node: AccessibilityNodeInfo): String {
        val text = node.text?.toString()?.trim().orEmpty()
        if (text.isNotBlank()) return text
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        if (desc.isNotBlank()) return desc
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val hint = node.hintText?.toString()?.trim().orEmpty()
            if (hint.isNotBlank()) return hint
        }
        return ""
    }
}
