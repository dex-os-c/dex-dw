package com.dex.dw.ui.dex

import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.DisposableEffect
import android.speech.tts.TextToSpeech
import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dex.dw.assistant.Assistant
import com.dex.dw.assistant.GeminiKey
import com.dex.dw.assistant.VoiceInput
import com.dex.dw.core.designsystem.Bento
import com.dex.dw.service.DexMonitorService
import com.dex.dw.service.WakeWordService
import com.dex.dw.core.designsystem.BentoRoundButton
import com.dex.dw.core.designsystem.DexPose
import com.dex.dw.core.designsystem.LocalBentoToast
import com.dex.dw.core.designsystem.bt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

/** Live numbers Mr. Dex can talk about. All values come from the app's real data. */
data class DexContext(
    val hasUsage: Boolean = false,
    val spentMinutes: Long = 0L,
    val goalMinutes: Int = 180,
    val topAppName: String? = null,
    val topAppMinutes: Long = 0L,
    val pickups: Int? = null,
    val level: Int = 1,
    val xp: Int = 0,
    val streakDays: Int = 0
)

private enum class DexMood { IDLE, LISTEN, SPEAK, SLEEP }

private class ChatMsg(val me: Boolean, initial: String) {
    var text by mutableStateOf(initial)
}

private class DexChat {
    val messages = mutableStateListOf<ChatMsg>()
    var mood by mutableStateOf(DexMood.SLEEP)
    var busy by mutableStateOf(false)
    var booted = false

    suspend fun say(t: String) {
        busy = true
        mood = DexMood.SPEAK
        val m = ChatMsg(false, "")
        messages.add(m)
        for (i in 1..t.length) {
            m.text = t.take(i)
            delay(5)
        }
        delay(120)
        busy = false
        if (mood == DexMood.SPEAK) mood = DexMood.IDLE
    }
}

private fun fmtMin(m: Long): String {
    val h = m / 60
    val r = m % 60
    return when {
        h > 0 && r > 0 -> "${h}h ${r}m"
        h > 0 -> "${h}h"
        else -> "${r}m"
    }
}

private val QuickReplies = listOf(
    "How is my day going?" to Cyber.Panel,
    "Lock YouTube" to Bento.Mint,
    "Start a focus session" to Bento.Peach,
    "Tell me a joke" to Bento.Sky,
    "Go to sleep" to Bento.Yellow
)

private data class Gauge(val label: String, val value: String, val color: Color)

private fun readGauges(context: Context, ctx: DexContext): List<Gauge> {
    val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val batteryPct = if (level >= 0 && scale > 0) level * 100 / scale else null
    val tempC = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        ?.takeIf { it != Int.MIN_VALUE }?.let { it / 10 }

    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val ramPct = am?.let {
        val info = ActivityManager.MemoryInfo()
        it.getMemoryInfo(info)
        if (info.totalMem > 0) (100 - info.availMem * 100 / info.totalMem).toInt() else null
    }
    val goalPct = if (ctx.hasUsage && ctx.goalMinutes > 0) {
        (ctx.spentMinutes * 100 / ctx.goalMinutes).toInt()
    } else null

    return listOf(
        Gauge("Battery", batteryPct?.let { "$it%" } ?: "--", Bento.Mint),
        Gauge("Goal used", goalPct?.let { "$it%" } ?: "--", Bento.Peach),
        Gauge("RAM", ramPct?.let { "$it%" } ?: "--", Bento.Sky),
        Gauge("Temp", tempC?.let { "$it°" } ?: "--", Bento.Pink)
    )
}

@Composable
fun MrDexSheet(
    visible: Boolean,
    ctx: DexContext,
    onClose: () -> Unit,
    onOpenFocus: () -> Unit,
    onOpenApps: () -> Unit
) {
    val chat = remember { DexChat() }
    val scope = rememberCoroutineScope()
    val toast = LocalBentoToast.current
    val context = LocalContext.current
    var micActive by remember { mutableStateOf(false) }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) WakeWordService.start(context)
        toast(if (granted) "Say \"Hey Dex\"" else "Microphone permission is needed")
    }

    val phonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        toast("Now ask me again")
    }

    val voice = remember { TextToSpeech(context.applicationContext) {} }
    DisposableEffect(Unit) { onDispose { voice.shutdown() } }

    suspend fun reply(raw: String) {
        val t = raw.lowercase()
        chat.busy = true
        chat.mood = DexMood.LISTEN
        Regex("(?:turn )?(?:wake word|hey dex) (on|off)").matchEntire(t.trim())?.let {
            when {
                it.groupValues[1] == "off" -> {
                    WakeWordService.stop(context)
                    chat.say("Wake word is off.")
                }
                DexMonitorService.instance == null ->
                    chat.say("Turn on Dex DW App Guard in Accessibility settings first.")
                else -> {
                    chat.say("Starting the wake word. It works while its notification is showing.")
                    micPermission.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
            return
        }
        val needed = arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE)
        if (Regex("\\b(call|dial|text|message|sms)\\b").containsMatchIn(t) &&
            needed.any { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        ) {
            chat.say("Allow contacts and calls, then ask me again.")
            phonePermission.launch(needed)
            return
        }
        val done = Assistant(context.applicationContext).handle(raw)
        if (done != null) {
            voice.speak(done, TextToSpeech.QUEUE_FLUSH, null, "dex")
            chat.say(done)
            return
        }
        val left = (ctx.goalMinutes - ctx.spentMinutes).coerceAtLeast(0L)
        when {
            Regex("focus|pomodoro|concentrate").containsMatchIn(t) -> {
                chat.say("Opening Focus. Pick a profile and hit start, I will hold the line.")
                onClose()
                onOpenFocus()
            }
            Regex("\\b(block|lock|limit|unlock|allow)").containsMatchIn(t) -> {
                chat.say("App Guard is where that happens. Flip the switch on the app and I will lock it after its limit.")
                onClose()
                onOpenApps()
            }
            Regex("day|today|screen|usage|how.*(going|am i)").containsMatchIn(t) -> {
                if (!ctx.hasUsage) {
                    chat.say("I cannot see your screen time yet. Grant usage access and I will tell you everything.")
                } else {
                    val top = ctx.topAppName?.let { " Top app: $it at ${fmtMin(ctx.topAppMinutes)}." } ?: ""
                    val pick = ctx.pickups?.let { " $it pickups so far." } ?: ""
                    chat.say("You are at ${fmtMin(ctx.spentMinutes)} of your ${fmtMin(ctx.goalMinutes.toLong())} goal, ${fmtMin(left)} left.$top$pick")
                }
            }
            Regex("goal|xp|level|challenge|streak").containsMatchIn(t) ->
                chat.say("Level ${ctx.level}, ${ctx.xp} XP. Streak: ${ctx.streakDays} day${if (ctx.streakDays == 1) "" else "s"}.")
            Regex("sleep|standby|night|rest|bye|nap").containsMatchIn(t) -> {
                chat.say("Going for a nap. Tap me when you need me.")
                chat.mood = DexMood.SLEEP
            }
            Regex("joke").containsMatchIn(t) ->
                chat.say("Why did the phone go to therapy? Too many unresolved notifications.")
            Regex("who are you|your name|about you").containsMatchIn(t) ->
                chat.say("I am Mr. Dex, Dex for short. Your wellbeing guard dog, in a very stylish cloak.")
            Regex("good boy|best boy|love").containsMatchIn(t) ->
                chat.say("Woof. Tail wag acknowledged.")
            Regex("hello|hi\\b|hey|thanks|thank").containsMatchIn(t) ->
                chat.say("At your service, boss. Ask about your day, lock an app, or start a focus session.")
            else ->
                chat.say("I am still learning that one, boss. Try: lock Instagram, start focus, or how is my day.")
        }
        chat.busy = false
    }

    fun ask(text: String) {
        val t = text.trim()
        if (t.lowercase() in listOf("stop", "dex stop")) {
            Assistant.stop()
            voice.stop()
            return
        }
        if (t.isEmpty() || chat.busy) return
        if (t.startsWith("set key ", ignoreCase = true)) {
            val secret = t.substring(8).trim()
            val groq = secret.startsWith("gsk_")
            if (groq) GeminiKey.save(context, secret, "dex_groq") else GeminiKey.save(context, secret)
            scope.launch { chat.say("${if (groq) "Groq" else "Gemini"} key saved on this phone.") }
            return
        }
        if (chat.mood == DexMood.SLEEP) chat.mood = DexMood.IDLE
        chat.messages.add(ChatMsg(true, t))
        scope.launch { reply(t) }
    }

    fun hear() {
        micActive = true
        chat.mood = DexMood.LISTEN
        VoiceInput.listen(context) { heard ->
            micActive = false
            chat.mood = DexMood.IDLE
            if (heard != null) {
                ask(heard)
            } else toast("I did not catch that")
        }
    }

    val talkPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) hear() else toast("Microphone permission is needed")
    }

    fun listen() {
        if (chat.busy || micActive) return
        talkPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    // Boot greeting the first time the sheet opens.
    LaunchedEffect(visible) {
        if (visible && !chat.booted) {
            chat.booted = true
            chat.mood = DexMood.SLEEP
            delay(900)
            chat.mood = DexMood.IDLE
            val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            val part = if (hour < 12) "morning" else if (hour < 18) "afternoon" else "evening"
            val tail = if (ctx.hasUsage) {
                "You have ${fmtMin((ctx.goalMinutes - ctx.spentMinutes).coerceAtLeast(0L))} left today. What should we handle?"
            } else {
                "What should we handle?"
            }
            chat.say("Good $part, boss. $tail")
        } else if (visible && chat.mood == DexMood.SLEEP) {
            chat.mood = DexMood.IDLE
        }
    }

    // Doze off after 45 quiet seconds.
    LaunchedEffect(chat.mood, chat.busy, visible) {
        if (visible && chat.mood == DexMood.IDLE && !chat.busy) {
            delay(45_000)
            if (chat.mood == DexMood.IDLE && !chat.busy) chat.mood = DexMood.SLEEP
        }
    }

    BackHandler(enabled = visible) { onClose() }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(tween(550, easing = FastOutSlowInEasing)) { it },
        exit = slideOutVertically(tween(450, easing = FastOutSlowInEasing)) { it }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Cyber.Bg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            SheetHeader(mood = chat.mood, onClose = onClose)
            Stage(mood = chat.mood, onClick = {
                if (chat.mood == DexMood.SLEEP) {
                    chat.mood = DexMood.IDLE
                    scope.launch { chat.say("Awake. What do we protect today?") }
                } else {
                    listen()
                }
            })
            StatusPill(mood = chat.mood)
            Waveform(mood = chat.mood)
            if (LocalConfiguration.current.screenHeightDp >= 760) {
                Gauges(visible = visible, ctx = ctx)
            }
            ChatLog(chat = chat, modifier = Modifier.weight(1f))
            QuickChips(onPick = { ask(it) })
            InputBar(
                micActive = micActive,
                onSend = { ask(it) },
                onMic = { listen() }
            )
        }
    }
}

@Composable
private fun SheetHeader(mood: DexMood, onClose: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        BentoRoundButton(
            icon = Icons.Outlined.KeyboardArrowDown,
            contentDescription = "Close Mr. Dex",
            onClick = onClose,
            bordered = false
        )
        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Mr. Dex", style = bt(17f, FontWeight.ExtraBold, color = Cyber.Text))
            Text(
                text = if (mood == DexMood.SLEEP) "Napping" else "Online",
                style = bt(11f, FontWeight.Bold, color = Cyber.Neon)
            )
        }
        Spacer(Modifier.width(44.dp))
    }
}

@Composable
private fun Stage(mood: DexMood, onClick: () -> Unit) {
    val disc by animateColorAsState(
        targetValue = when (mood) {
            DexMood.IDLE -> Bento.Mint
            DexMood.LISTEN -> Bento.Sky
            DexMood.SPEAK -> Bento.Peach
            DexMood.SLEEP -> Bento.Napping
        },
        animationSpec = tween(500),
        label = "dexDisc"
    )
    val breathe = rememberInfiniteTransition(label = "dexBreathe")
    val lift by breathe.animateFloat(
        initialValue = 0f,
        targetValue = -4f,
        animationSpec = infiniteRepeatable(
            tween(if (mood == DexMood.SLEEP) 3000 else 1800, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "dexLift"
    )
    Box(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        contentAlignment = Alignment.Center
    ) {
    Box(
        modifier = Modifier
            .size(260.dp)
            .clickable(
                indication = null,
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        HudRings(Cyber.Neon)
        Box(Modifier.size(196.dp).clip(CircleShape).background(disc.copy(alpha = 0.16f)).border(1.dp, Cyber.Neon.copy(alpha = 0.5f), CircleShape))
        val rippling = mood == DexMood.LISTEN || mood == DexMood.SPEAK
        if (rippling) {
            val period = if (mood == DexMood.LISTEN) 2200 else 3200
            Ripple(period, 0)
            Ripple(period, 700)
            Ripple(period, 1400)
        }
        Crossfade(
            targetState = mood,
            animationSpec = tween(300),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 34.dp)
                .size(200.dp, 182.dp)
                .graphicsLayer { translationY = lift.dp.toPx() },
            label = "dexPose"
        ) { m ->
            val pose = when (m) {
                DexMood.IDLE -> DexPose.IDLE
                DexMood.LISTEN -> DexPose.THINKING
                DexMood.SPEAK -> DexPose.HAPPY
                DexMood.SLEEP -> DexPose.SLEEPY
            }
            Image(
                painter = painterResource(pose.res),
                contentDescription = "Mr. Dex",
                contentScale = ContentScale.Fit,
                alignment = Alignment.BottomCenter,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
    }
}

@Composable
private fun Ripple(periodMs: Int, offsetMs: Int) {
    val t = rememberInfiniteTransition(label = "dexRipple")
    val p by t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(periodMs, easing = LinearEasing),
            initialStartOffset = StartOffset(offsetMs)
        ),
        label = "dexRippleP"
    )
    Box(
        modifier = Modifier
            .size(196.dp)
            .graphicsLayer {
                val s = 1f + 0.32f * p
                scaleX = s
                scaleY = s
                alpha = if (p == 0f) 0f else 0.5f * (1f - p)
            }
            .border(2.dp, Cyber.Neon, CircleShape)
    )
}

@Composable
private fun StatusPill(mood: DexMood) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(Cyber.Panel)
                .padding(start = 11.dp, end = 15.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Bento.Mint))
            Text(
                text = when (mood) {
                    DexMood.IDLE -> "Ready"
                    DexMood.LISTEN -> "Listening"
                    DexMood.SPEAK -> "Speaking"
                    DexMood.SLEEP -> "Napping, tap to wake"
                },
                style = bt(12f, FontWeight.Bold, color = Color.White)
            )
        }
    }
}

@Composable
private fun Waveform(mood: DexMood) {
    val bars = remember { mutableStateListOf<Float>().apply { repeat(26) { add(4f) } } }
    LaunchedEffect(mood) {
        val level = when (mood) {
            DexMood.LISTEN -> 1f
            DexMood.SPEAK -> 0.75f
            DexMood.IDLE -> 0.1f
            DexMood.SLEEP -> 0.03f
        }
        while (true) {
            for (i in 0 until 26) {
                val e = 1f - kotlin.math.abs(i - 12.5f) / 14f
                bars[i] = maxOf(4f, Random.nextFloat() * 28f * level * (0.35f + e))
            }
            delay(110)
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().height(30.dp).padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        bars.forEach { h ->
            Box(
                Modifier
                    .width(4.dp)
                    .height(h.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Cyber.Neon)
            )
        }
    }
}

@Composable
private fun Gauges(visible: Boolean, ctx: DexContext) {
    val context = LocalContext.current
    var gauges by remember { mutableStateOf(readGauges(context, ctx)) }
    LaunchedEffect(visible, ctx) {
        while (visible) {
            gauges = readGauges(context, ctx)
            delay(2600)
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        gauges.forEach { g ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Cyber.Panel)
                    .border(1.dp, g.color, RoundedCornerShape(20.dp))
                    .padding(horizontal = 10.dp, vertical = 9.dp)
            ) {
                Text(g.label, style = bt(10f, FontWeight.Bold, color = g.color))
                Text(g.value, style = bt(17f, FontWeight.ExtraBold, -0.4f, color = Cyber.Text))
            }
        }
    }
}

@Composable
private fun ChatLog(chat: DexChat, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    val lastLen = chat.messages.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(chat.messages.size, lastLen) {
        if (chat.messages.isNotEmpty()) listState.animateScrollToItem(chat.messages.lastIndex)
    }
    val maxBubble = (LocalConfiguration.current.screenWidthDp * 0.84f).dp
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        state = listState,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(chat.messages) { m ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (m.me) Arrangement.End else Arrangement.Start
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(max = maxBubble)
                        .clip(
                            RoundedCornerShape(
                                topStart = 20.dp,
                                topEnd = 20.dp,
                                bottomStart = if (m.me) 20.dp else 6.dp,
                                bottomEnd = if (m.me) 6.dp else 20.dp
                            )
                        )
                        .background(if (m.me) Cyber.Neon else Cyber.Panel)
                        .padding(horizontal = 14.dp, vertical = 11.dp)
                ) {
                    Text(
                        text = m.text,
                        style = bt(13.5f, FontWeight.SemiBold, color = if (m.me) Cyber.Bg else Cyber.Text, lh = 1.38f)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickChips(onPick: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        QuickReplies.forEach { (label, color) ->
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(color)
                    .clickable { onPick(label) }
                    .padding(horizontal = 15.dp, vertical = 9.dp)
            ) {
                Text(label, style = bt(12.5f, FontWeight.Bold))
            }
        }
    }
}

@Composable
private fun InputBar(
    micActive: Boolean,
    onSend: (String) -> Unit,
    onMic: () -> Unit
) {
    var text by remember { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    fun submit() {
        onSend(text)
        text = ""
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BasicTextField(
            value = text,
            onValueChange = { text = it },
            singleLine = true,
            textStyle = bt(14f, FontWeight.SemiBold, color = Cyber.Text),
            cursorBrush = SolidColor(Cyber.Neon),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { submit() }),
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { focused = it.isFocused },
            decorationBox = { inner ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(Cyber.Panel)
                        .border(2.dp, if (focused) Cyber.Neon else Color.Transparent, CircleShape)
                        .padding(horizontal = 20.dp, vertical = 15.dp)
                ) {
                    if (text.isEmpty()) {
                        Text("Talk to Dex", style = bt(14f, FontWeight.SemiBold, color = Bento.Muted))
                    }
                    inner()
                }
            }
        )
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Cyber.Panel)
                .clickable { submit() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = "Send",
                tint = Cyber.Neon,
                modifier = Modifier.size(22.dp)
            )
        }
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(if (micActive) Bento.Mint else Cyber.Neon)
                .clickable { onMic() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Mic,
                contentDescription = "Tap to talk",
                tint = Cyber.Bg,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

private object Cyber {
    val Bg = Color(0xFF050A12)
    val Panel = Color(0xFF0D1828)
    val Neon = Color(0xFF22E1FF)
    val Text = Color(0xFFE6F7FF)
}

/** Counter-rotating arcs around Dex, like a heads-up display. */
@Composable
private fun HudRings(color: Color) {
    val turn by rememberInfiniteTransition(label = "hud").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing)),
        label = "turn"
    )
    Canvas(Modifier.size(250.dp)) {
        fun ring(inset: Float, start: Float, sweep: Float, width: Float) {
            val box = Size(size.width - 2 * inset, size.height - 2 * inset)
            for (i in 0..2) {
                drawArc(color, start + i * 120f, sweep, false, Offset(inset, inset), box,
                    style = Stroke(width.dp.toPx()))
            }
        }
        ring(4.dp.toPx(), turn, 70f, 2f)
        ring(16.dp.toPx(), -turn * 2, 28f, 4f)
    }
}
