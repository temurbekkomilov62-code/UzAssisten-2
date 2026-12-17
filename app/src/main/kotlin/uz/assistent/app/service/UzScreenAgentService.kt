package uz.assistent.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.util.Base64
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.io.ByteArrayOutputStream
import java.util.ArrayDeque
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import uz.assistent.domain.model.Attachment
import uz.assistent.domain.model.AttachmentKind
import uz.assistent.domain.tools.ScreenAgentBridge
import uz.assistent.domain.tools.ScreenAgentDriver
import uz.assistent.domain.tools.ScreenSnapshot
import uz.assistent.domain.tools.ScreenUiElement

/**
 * Foydalanuvchi ruxsat berganida real vaqtda ekranni o'qish va ilovalar ichida
 * amallarni bajarish (bosish, matn kiritish, aylantirish, orqaga qaytish) xizmati.
 */
class UzScreenAgentService : AccessibilityService(), ScreenAgentDriver {

    private val screenshotExecutor by lazy { Executors.newSingleThreadExecutor() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        ScreenAgentBridge.attachDriver(this)
        refreshSnapshotLight()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            refreshSnapshotLight()
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        ScreenAgentBridge.detachDriver(this)
        runCatching { screenshotExecutor.shutdown() }
        super.onDestroy()
    }

    private fun refreshSnapshotLight() {
        val snap = buildSnapshot()
        if (snap.packageName.isNotBlank() || snap.elements.isNotEmpty()) {
            ScreenAgentBridge.publishSnapshot(snap)
        }
    }

    override suspend fun readScreen(): ScreenSnapshot = withContext(Dispatchers.Main) {
        val snap = buildSnapshot()
        ScreenAgentBridge.publishSnapshot(snap)
        snap
    }

    override suspend fun captureScreenshot(): Attachment? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return suspendCancellableCoroutine { cont ->
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                screenshotExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val att = runCatching {
                            val hwBitmap = Bitmap.wrapHardwareBuffer(
                                screenshot.hardwareBuffer,
                                screenshot.colorSpace,
                            ) ?: return@runCatching null
                            val swBitmap = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                            hwBitmap.recycle()
                            screenshot.hardwareBuffer.close()
                            if (swBitmap == null) return@runCatching null
                            val scaled = scaleBitmap(swBitmap, 1080)
                            if (scaled !== swBitmap) swBitmap.recycle()
                            val out = ByteArrayOutputStream()
                            scaled.compress(Bitmap.CompressFormat.JPEG, 70, out)
                            scaled.recycle()
                            val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                            Attachment(
                                id = UUID.randomUUID().toString(),
                                name = "live_screen.jpg",
                                mimeType = "image/jpeg",
                                kind = AttachmentKind.IMAGE,
                                base64Data = b64,
                            )
                        }.getOrNull()
                        if (cont.isActive) cont.resume(att)
                    }

                    override fun onFailure(errorCode: Int) {
                        runCatching { }.also { if (cont.isActive) cont.resume(null) }
                    }
                },
            )
        }
    }

    override suspend fun tap(query: String): Result<String> = withContext(Dispatchers.Main) {
        val root = rootInActiveWindow ?: return@withContext Result.failure(IllegalStateException("Faol oyna topilmadi"))
        val clean = query.trim().lowercase()
        if (clean.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Element nomi bo'sh"))

        val nodes = collectNodes(root)
        val candidate = nodes.firstOrNull { node ->
            val label = nodeLabel(node).lowercase()
            label == clean
        } ?: nodes.firstOrNull { node ->
            val label = nodeLabel(node).lowercase()
            label.contains(clean)
        } ?: return@withContext Result.failure(IllegalStateException("Ekranda '$query' topilmadi"))

        var target: AccessibilityNodeInfo? = candidate
        while (target != null && !target.isClickable) {
            target = target.parent
        }
        val clicked = (target ?: candidate).performAction(AccessibilityNodeInfo.ACTION_CLICK)
        if (clicked) {
            Result.success("'$query' bosildi")
        } else {
            Result.failure(IllegalStateException("'$query' elementini bosib bo'lmadi"))
        }
    }

    override suspend fun inputText(target: String?, text: String): Result<String> = withContext(Dispatchers.Main) {
        val root = rootInActiveWindow ?: return@withContext Result.failure(IllegalStateException("Faol oyna topilmadi"))
        val nodes = collectNodes(root)
        val targetLower = target?.trim()?.lowercase().orEmpty()

        val editable = if (targetLower.isNotEmpty()) {
            nodes.firstOrNull { it.isEditable && nodeLabel(it).lowercase().contains(targetLower) }
        } else {
            null
        } ?: nodes.firstOrNull { it.isEditable && it.isFocused }
            ?: nodes.firstOrNull { it.isEditable }
            ?: return@withContext Result.failure(IllegalStateException("Matn kiritish maydoni topilmadi"))

        editable.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = editable.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (ok) {
            Result.success("Matn kiritildi: $text")
        } else {
            Result.failure(IllegalStateException("Matn kiritib bo'lmadi"))
        }
    }

    override suspend fun scroll(direction: String): Result<String> = withContext(Dispatchers.Main) {
        val root = rootInActiveWindow ?: return@withContext Result.failure(IllegalStateException("Faol oyna topilmadi"))
        val nodes = collectNodes(root)
        val up = direction.lowercase().let { it.contains("up") || it.contains("yuqori") || it.contains("tepa") || it.contains("вверх") }
        val action = if (up) AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD else AccessibilityNodeInfo.ACTION_SCROLL_FORWARD

        val scrollable = nodes.firstOrNull { it.isScrollable }
        if (scrollable != null && scrollable.performAction(action)) {
            return@withContext Result.success(if (up) "Yuqoriga surildi" else "Pastga surildi")
        }

        // Gesture fallback
        val metrics = resources.displayMetrics
        val cx = metrics.widthPixels / 2f
        val startY = if (up) metrics.heightPixels * 0.35f else metrics.heightPixels * 0.72f
        val endY = if (up) metrics.heightPixels * 0.72f else metrics.heightPixels * 0.35f
        val path = Path().apply {
            moveTo(cx, startY)
            lineTo(cx, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 280L))
            .build()
        val dispatched = dispatchGesture(gesture, null, null)
        if (dispatched) {
            Result.success(if (up) "Yuqoriga surildi" else "Pastga surildi")
        } else {
            Result.failure(IllegalStateException("Ekranni aylantirib bo'lmadi"))
        }
    }

    override suspend fun navigate(action: String): Result<String> = withContext(Dispatchers.Main) {
        val code = when (action.lowercase()) {
            "home", "uyga" -> GLOBAL_ACTION_HOME
            "recents", "recent" -> GLOBAL_ACTION_RECENTS
            "notifications", "bildirishnoma" -> GLOBAL_ACTION_NOTIFICATIONS
            else -> GLOBAL_ACTION_BACK
        }
        val ok = performGlobalAction(code)
        if (ok) Result.success("Bajarildi: $action")
        else Result.failure(IllegalStateException("Tizim amali bajarilmadi"))
    }

    private fun buildSnapshot(): ScreenSnapshot {
        val root = rootInActiveWindow ?: return ScreenSnapshot()
        val pkg = root.packageName?.toString().orEmpty()
        val nodes = collectNodes(root)
        val elements = ArrayList<ScreenUiElement>(60)
        val seen = HashSet<String>()

        for (node in nodes) {
            if (elements.size >= 60) break
            val txt = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                node.hintText?.toString()?.trim().orEmpty()
            } else {
                ""
            }
            val label = txt.ifBlank { desc }.ifBlank { hint }
            if (label.isBlank() && !node.isEditable && !node.isClickable) continue
            val key = "$label|${node.isClickable}|${node.isEditable}"
            if (!seen.add(key)) continue
            if (label.isNotBlank() || node.isEditable) {
                elements += ScreenUiElement(
                    text = label.take(90),
                    hint = hint.take(40),
                    clickable = node.isClickable,
                    editable = node.isEditable,
                    scrollable = node.isScrollable,
                )
            }
        }

        val summary = buildString {
            appendLine("Faol ilova: ${pkg.ifBlank { "noma'lum" }}")
            if (elements.isEmpty()) {
                appendLine("Ekranda matn elementlari aniqlanmadi.")
            } else {
                elements.take(35).forEach { el ->
                    val flags = buildList {
                        if (el.clickable) add("bosish")
                        if (el.editable) add("yozish")
                    }.joinToString(",")
                    val tag = if (flags.isNotEmpty()) " [$flags]" else ""
                    appendLine("- ${el.text.ifBlank { "(kiritish maydoni)" }}$tag")
                }
            }
        }.trim()

        return ScreenSnapshot(
            packageName = pkg,
            summary = summary,
            elements = elements,
            updatedAt = System.currentTimeMillis(),
        )
    }

    private fun collectNodes(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val result = ArrayList<AccessibilityNodeInfo>(120)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && result.size < 180) {
            val cur = queue.removeFirst()
            result += cur
            for (i in 0 until cur.childCount) {
                cur.getChild(i)?.let { queue.add(it) }
            }
        }
        return result
    }

    private fun nodeLabel(node: AccessibilityNodeInfo): String {
        val txt = node.text?.toString()?.trim().orEmpty()
        if (txt.isNotEmpty()) return txt
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        if (desc.isNotEmpty()) return desc
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val hint = node.hintText?.toString()?.trim().orEmpty()
            if (hint.isNotEmpty()) return hint
        }
        return node.viewIdResourceName?.substringAfterLast('/')?.trim().orEmpty()
    }

    private fun scaleBitmap(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxDim && h <= maxDim) return src
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        return Bitmap.createScaledBitmap(
            src,
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
            true,
        )
    }
}
