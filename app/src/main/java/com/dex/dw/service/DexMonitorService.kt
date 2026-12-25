package com.dex.dw.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import android.graphics.Color
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.dex.dw.assistant.Safety
import kotlin.coroutines.resume
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityEvent
import com.dex.dw.DexApplication
import com.dex.dw.domain.blocking.ForegroundDecision
import com.dex.dw.ui.intervention.AppBlockedActivity
import com.dex.dw.ui.intervention.MindfulInterventionActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Observes only TYPE_WINDOW_STATE_CHANGED events to detect foreground app switches.
 * Screen content is read only while running a tap, type or scroll command the user gave Mr. Dex.
 */
class DexMonitorService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var lastHandledPackage: String = ""

    @Volatile
    private var lastHandledTimestamp: Long = 0L

    @Volatile
    private var lastLaunchedInterventionPkg: String = ""

    @Volatile
    private var lastLaunchedInterventionAt: Long = 0L

    @Volatile
    private var lastLaunchedBlockPkg: String = ""

    @Volatile
    private var lastLaunchedBlockAt: Long = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        blockShortVideos(event.packageName?.toString())
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return

        val app = application as? DexApplication ?: return
        val container = app.container

        if (pkg == "android" || container.essentialPackages.isExempt(pkg)) {
            return
        }

        val now = System.currentTimeMillis()
        if (pkg == lastHandledPackage && now - lastHandledTimestamp < 700L) {
            return
        }
        lastHandledPackage = pkg
        lastHandledTimestamp = now

        serviceScope.launch {
            container.usageRepository.syncTodayIfStale(minIntervalMs = 45_000L, nowMillis = now)

            val decision = container.rulesRepository.evaluateForegroundApp(pkg, nowMillis = now)
            when (decision) {
                ForegroundDecision.Allow -> Unit

                is ForegroundDecision.Block -> {
                    if (pkg == lastLaunchedBlockPkg && now - lastLaunchedBlockAt < 1_500L) {
                        return@launch
                    }
                    lastLaunchedBlockPkg = pkg
                    lastLaunchedBlockAt = now

                    val appName = container.installedAppsProvider.getAppName(pkg)
                    val intent = AppBlockedActivity.createIntent(
                        context = this@DexMonitorService,
                        packageName = pkg,
                        appName = appName,
                        title = decision.title,
                        detail = decision.detail,
                        strictMode = decision.strictMode,
                        emergencyAllowed = decision.emergencyAllowed
                    )
                    runCatching { startActivity(intent) }
                }

                is ForegroundDecision.MindfulIntervention -> {
                    if (pkg == lastLaunchedInterventionPkg && now - lastLaunchedInterventionAt < 3_000L) {
                        return@launch
                    }
                    lastLaunchedInterventionPkg = pkg
                    lastLaunchedInterventionAt = now

                    val appName = container.installedAppsProvider.getAppName(pkg)
                    val todayUsage = container.usageRepository.getTodayUsageForPackage(pkg)
                    val intent = MindfulInterventionActivity.createIntent(
                        context = this@DexMonitorService,
                        packageName = pkg,
                        appName = appName,
                        delaySeconds = decision.delaySeconds,
                        graceMinutes = decision.graceMinutes,
                        todayUsageMillis = todayUsage
                    )
                    runCatching { startActivity(intent) }
                }
            }
        }
    }

    override fun onServiceConnected() {
        instance = this
    }

    private var lastShortsCheck = 0L

    /** Leaves YouTube Shorts or Instagram Reels, but keeps the rest of the app usable. */
    private fun blockShortVideos(pkg: String?) {
        val feeds = when (pkg) {
            "com.google.android.youtube" -> listOf("reel_recycler", "reel_watch_player", "reel_player_page_container")
            "com.instagram.android" -> listOf("clips_viewer_view_pager")
            else -> return
        }
        val now = System.currentTimeMillis()
        if (now - lastShortsCheck < 800) return
        lastShortsCheck = now
        if (!getSharedPreferences("dex_assistant", MODE_PRIVATE).getBoolean("block_shorts", false)) return
        val root = rootInActiveWindow ?: return
        val screen = resources.displayMetrics.heightPixels
        // Only a full player counts, not the small Shorts shelf on the home page.
        val fullScreen = feeds.any { id ->
            root.findAccessibilityNodeInfosByViewId("$pkg:id/$id").any {
                it.isVisibleToUser && Rect().also(it::getBoundsInScreen).height() >= screen * 0.6
            }
        }
        if (fullScreen) {
            performGlobalAction(GLOBAL_ACTION_BACK)
            Toast.makeText(this, "Dex: no doomscrolling, boss.", Toast.LENGTH_SHORT).show()
        }
    }

    fun global(key: String): Boolean = if (key == "enter") enter() else performGlobalAction(
        when (key) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents" -> GLOBAL_ACTION_RECENTS
            "quick" -> GLOBAL_ACTION_QUICK_SETTINGS
            else -> GLOBAL_ACTION_NOTIFICATIONS
        }
    )

    private fun enter(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val field = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        return field.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
    }

    /** A real finger tap, for views that ignore accessibility clicks. */
    private fun gesture(node: AccessibilityNodeInfo): Boolean {
        val box = Rect().also(node::getBoundsInScreen)
        if (box.isEmpty) return false
        val path = Path().apply { moveTo(box.exactCenterX(), box.exactCenterY()) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 60)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    /** Yes/No card over any app. No answer in 20 seconds means no. */
    suspend fun confirm(question: String): Boolean = withTimeoutOrNull(20_000) {
        suspendCancellableCoroutine { answer ->
            val windows = getSystemService(WindowManager::class.java)
            val card = LinearLayout(this@DexMonitorService).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(48, 48, 48, 48)
                setBackgroundColor(Color.parseColor("#121214"))
                addView(TextView(context).apply {
                    text = question
                    textSize = 18f
                    setTextColor(Color.WHITE)
                })
            }
            fun close() {
                if (card.isAttachedToWindow) windows.removeView(card)
            }
            for ((name, value) in listOf("Yes" to true, "No" to false)) {
                card.addView(Button(this@DexMonitorService).apply {
                    text = name
                    setOnClickListener {
                        close()
                        if (answer.isActive) answer.resume(value)
                    }
                })
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.BOTTOM }
            windows.addView(card, params)
            answer.invokeOnCancellation { card.post { close() } }
        }
    } == true

    /** Returns as soon as the screen stops changing, instead of waiting a fixed time. */
    suspend fun settle() {
        delay(500)
        var previous = describeScreen()
        repeat(10) {
            delay(150)
            val current = describeScreen()
            if (current == previous) return
            previous = current
        }
    }

    fun tap(label: String): Boolean {
        fun labels(n: AccessibilityNodeInfo) = listOfNotNull(n.text?.toString(), n.contentDescription?.toString())
        val root = rootInActiveWindow
        var node = find(root) { n -> labels(n).any { it.equals(label, ignoreCase = true) } }
            ?: find(root) { n -> labels(n).any { it.contains(label, ignoreCase = true) } }
        val target = node ?: return false
        while (node != null && !node.isClickable) node = node.parent
        return node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true || gesture(target)
    }

    private var numbered = emptyList<AccessibilityNodeInfo>()

    private fun labelOf(n: AccessibilityNodeInfo) = (n.text ?: n.contentDescription)?.toString()?.take(60)

    /** The visible label behind "#n", so safety rules can judge what would be pressed. */
    fun labelAt(index: Int): String? = numbered.getOrNull(index)?.let { labelOf(it) ?: "" }

    fun tapAt(index: Int): Boolean {
        val target = numbered.getOrNull(index)?.takeIf { it.refresh() } ?: return false
        var node: AccessibilityNodeInfo? = target
        while (node != null && !node.isClickable) node = node.parent
        return node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true || gesture(target)
    }

    /** Numbered items of the current window, without password fields. */
    fun describeScreen(): String {
        val root = rootInActiveWindow
        numbered = emptyList()
        // Do not let the planner read or press Mr. Dex's own chat.
        if (root?.packageName == packageName) return "Dex's own chat. Open the app you need."
        if (Safety.isPrivate(root?.packageName?.toString().orEmpty())) {
            return "Private screen, hidden. Open another app or go back."
        }
        val nodes = mutableListOf<AccessibilityNodeInfo>()
        val lines = mutableListOf<String>()
        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null || nodes.size >= 100) return
            val label = labelOf(n)
            val tag = when {
                n.isCheckable -> if (n.isChecked) " [switch on]" else " [switch off]"
                n.isEditable -> " [field]"
                n.isClickable -> " [button]"
                else -> ""
            }
            if (n.isVisibleToUser && !n.isPassword && (tag.isNotEmpty() || !label.isNullOrBlank())) {
                lines += "#${nodes.size} ${label ?: n.hintText ?: ""}$tag"
                nodes += n
            }
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(root)
        numbered = nodes
        return "app ${root?.packageName}\n" + lines.joinToString("\n")
    }

    /** The switch in the same row as a label containing [label], or null. */
    private fun findSwitch(label: String): AccessibilityNodeInfo? {
        fun switches(n: AccessibilityNodeInfo?, out: MutableList<AccessibilityNodeInfo>) {
            if (n == null) return
            if (n.isCheckable && n.isVisibleToUser) out += n
            for (i in 0 until n.childCount) switches(n.getChild(i), out)
        }
        val labels = mutableListOf<AccessibilityNodeInfo>()
        find(rootInActiveWindow) { n ->
            val text = (n.text ?: n.contentDescription)?.toString().orEmpty()
            if (text.contains(label, ignoreCase = true)) labels += n
            false
        }
        for (start in labels) {
            var row: AccessibilityNodeInfo? = start
            repeat(5) {
                val found = mutableListOf<AccessibilityNodeInfo>()
                switches(row, found)
                if (found.size == 1) return found.first()
                row = row?.parent
            }
        }
        return null
    }

    fun switchState(label: String): Boolean? = findSwitch(label)?.isChecked

    fun clickSwitch(label: String): Boolean {
        var node = findSwitch(label)
        while (node != null && !node.isClickable) node = node.parent
        return node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    fun type(text: String): Boolean {
        val field = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: find(rootInActiveWindow) { it.isEditable } ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun scroll(down: Boolean): Boolean = find(rootInActiveWindow) { it.isScrollable }?.performAction(
        if (down) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
    ) == true

    private fun find(
        node: AccessibilityNodeInfo?,
        test: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isVisibleToUser && test(node)) return node
        for (i in 0 until node.childCount) find(node.getChild(i), test)?.let { return it }
        return null
    }

    companion object {
        @Volatile
        var instance: DexMonitorService? = null
            private set
    }

    override fun onInterrupt() {
        // Nothing to clean up synchronously
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
        serviceScope.cancel()
    }
}
