package uz.assistent.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import uz.assistent.domain.ai.ScreenAgentBridge
import uz.assistent.domain.ai.ScreenAgentDriver
import uz.assistent.domain.ai.ScreenNodeInfo
import uz.assistent.domain.ai.ScreenSnapshot
import uz.assistent.domain.tools.BlockedAppsPolicy
import uz.assistent.domain.tools.BlockedAppsRuntimeGuard
import uz.assistent.domain.tools.HighlightBounds
import uz.assistent.domain.tools.OverlayHighlightPolicy
import uz.assistent.domain.tools.ScreenOverlayRuntimeGuard

class UzScreenAgentService : AccessibilityService(), ScreenAgentDriver {

    private var overlayController: OverlayHighlightController? = null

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

    override fun hideHighlight() {
        overlayController?.hide()
    }

    override fun tap(query: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val activePkg = root.packageName?.toString().orEmpty()
        if (BlockedAppsPolicy.isBlockedPackage(activePkg, BlockedAppsRuntimeGuard.blockedPackages)) {
            overlayController?.hide()
            return false
        }
        val target = findTargetNode(root, query) ?: return false
        return clickNodeOrParent(target)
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
        return candidates.firstOrNull { it.isEnabled } ?: candidates.firstOrNull()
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
        val scrollable = findScrollableNode(root) ?: return false
        val action = if (forward) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        return scrollable.performAction(action)
    }

    override fun pressBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    override fun pressHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    private fun collectDisplayNodes(
        node: AccessibilityNodeInfo,
        out: MutableList<ScreenNodeInfo>,
    ) {
        if (out.size >= 60 || node.isPassword) return
        val label = nodeLabel(node)
        val viewId = node.viewIdResourceName?.substringAfterLast('/').orEmpty()
        val interesting = label.isNotBlank() || node.isEditable || node.isClickable
        if (interesting && label.isNotBlank()) {
            out += ScreenNodeInfo(
                index = out.size,
                label = label.take(120),
                className = node.className?.toString()?.substringAfterLast('.').orEmpty(),
                clickable = node.isClickable,
                editable = node.isEditable,
                scrollable = node.isScrollable,
                focused = node.isFocused,
                viewId = viewId,
            )
        } else if (node.isEditable && label.isBlank()) {
            out += ScreenNodeInfo(
                index = out.size,
                label = "Kiritish maydoni",
                className = node.className?.toString()?.substringAfterLast('.').orEmpty(),
                clickable = node.isClickable,
                editable = true,
                scrollable = node.isScrollable,
                focused = node.isFocused,
                viewId = viewId,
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
        if (label.isNotBlank() || node.isEditable) {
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
