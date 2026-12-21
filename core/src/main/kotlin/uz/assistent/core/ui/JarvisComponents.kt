package uz.assistent.core.ui

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import uz.assistent.core.ui.theme.JarvisColors
import uz.assistent.core.ui.theme.JarvisDimens

enum class JarvisOrbState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    AWAITING_CONFIRMATION,
    BLOCKED,
    ERROR,
}

@Composable
private fun rememberMotionAllowed(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    var animationsEnabled by remember { mutableStateOf(true) }

    DisposableEffect(lifecycleOwner, context) {
        val checkScale = {
            animationsEnabled = runCatching {
                Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f,
                ) > 0f
            }.getOrDefault(true)
        }
        checkScale()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isResumed = true
                    checkScale()
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    isResumed = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return isResumed && animationsEnabled
}

/**
 * Markaziy JARVIS Orb — sokin, ishonchli, yumshoq glow bilan.
 * Fon rejimida va "reduce motion" yoqilganda animatsiyalar avtomatik to'xtaydi.
 */
@Composable
fun JarvisOrb(
    state: JarvisOrbState,
    modifier: Modifier = Modifier,
    size: Dp = 180.dp,
    audioLevel: Float = 0f,
    replyLength: Int = 0,
    remainingSeconds: Int = 60,
    totalSeconds: Int = 60,
    errorReason: String? = null,
    contentDescriptionText: String = "UzAssistent holati",
    onClick: (() -> Unit)? = null,
) {
    val motionAllowed = rememberMotionAllowed()

    val accentColor = when (state) {
        JarvisOrbState.IDLE -> JarvisColors.Accent.copy(alpha = 0.55f)
        JarvisOrbState.LISTENING -> JarvisColors.Accent
        JarvisOrbState.THINKING -> JarvisColors.Accent
        JarvisOrbState.SPEAKING -> JarvisColors.Success
        JarvisOrbState.AWAITING_CONFIRMATION -> JarvisColors.Warning
        JarvisOrbState.BLOCKED -> JarvisColors.Error
        JarvisOrbState.ERROR -> JarvisColors.OrbErrorMuted
    }

    val breathe = if (motionAllowed && state == JarvisOrbState.IDLE) {
        rememberInfiniteTransition(label = "jarvis_idle").animateFloat(
            initialValue = 0.94f,
            targetValue = 1.04f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "idle_scale",
        ).value
    } else {
        1f
    }

    val rotation = if (motionAllowed && state == JarvisOrbState.THINKING) {
        rememberInfiniteTransition(label = "jarvis_think").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "think_angle",
        ).value
    } else {
        0f
    }

    val wavePhase = if (motionAllowed && state == JarvisOrbState.SPEAKING) {
        rememberInfiniteTransition(label = "jarvis_speak").animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "speak_wave",
        ).value
    } else {
        0f
    }

    val listeningPulse by animateFloatAsState(
        targetValue = if (state == JarvisOrbState.LISTENING) {
            1.02f + (audioLevel.coerceIn(0f, 1f) * 0.24f)
        } else {
            1f
        },
        animationSpec = tween(durationMillis = if (motionAllowed) 110 else 0),
        label = "listen_pulse",
    )

    // Faqat bir marta qisqa silkinish (blocked)
    val shakeOffset = remember { Animatable(0f) }
    LaunchedEffect(state, motionAllowed) {
        if (state == JarvisOrbState.BLOCKED && motionAllowed) {
            shakeOffset.snapTo(0f)
            val offsets = listOf(-12f, 12f, -8f, 8f, -4f, 0f)
            for (x in offsets) {
                shakeOffset.animateTo(x, animationSpec = tween(durationMillis = 48))
            }
        } else {
            shakeOffset.snapTo(0f)
        }
    }

    val timerFraction = (remainingSeconds.toFloat() / totalSeconds.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val waveStrength = ((replyLength.coerceIn(0, 600)) / 600f).coerceIn(0.25f, 1f)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .graphicsLayer { translationX = shakeOffset.value }
                .clip(CircleShape)
                .semantics {
                    contentDescription = contentDescriptionText
                    if (onClick != null) role = Role.Button
                }
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val maxR = this.size.minDimension / 2f
                val coreR = maxR * 0.42f * when (state) {
                    JarvisOrbState.IDLE -> breathe
                    JarvisOrbState.LISTENING -> listeningPulse
                    else -> 1f
                }

                // Yumshoq radial glow (blur 12-20dp hissi, qattiq neon emas)
                val glowAlpha = when (state) {
                    JarvisOrbState.IDLE -> JarvisDimens.SoftGlowAlphaIdle
                    JarvisOrbState.ERROR -> 0.08f
                    else -> JarvisDimens.SoftGlowAlphaActive
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentColor.copy(alpha = glowAlpha), Color.Transparent),
                        center = center,
                        radius = maxR * 0.98f,
                    ),
                    radius = maxR * 0.98f,
                    center = center,
                )

                // Tashqi tinch halqa
                drawCircle(
                    color = accentColor.copy(alpha = if (state == JarvisOrbState.IDLE) 0.20f else 0.32f),
                    radius = maxR * 0.72f,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx()),
                )

                // Holatga xos elementlar
                when (state) {
                    JarvisOrbState.THINKING -> {
                        drawArc(
                            color = accentColor,
                            startAngle = rotation,
                            sweepAngle = 110f,
                            useCenter = false,
                            topLeft = Offset(center.x - maxR * 0.72f, center.y - maxR * 0.72f),
                            size = Size(maxR * 1.44f, maxR * 1.44f),
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                        )
                        drawCircle(
                            color = accentColor,
                            radius = maxR * 0.08f,
                            center = center,
                        )
                    }

                    JarvisOrbState.SPEAKING -> {
                        val barCount = 5
                        val spacing = maxR * 0.16f
                        val startX = center.x - ((barCount - 1) * spacing) / 2f
                        for (i in 0 until barCount) {
                            val sinVal = sin(wavePhase + i * 0.9f)
                            val normalized = (sinVal + 1f) / 2f
                            val barH = maxR * (0.14f + normalized * 0.42f * waveStrength)
                            val x = startX + i * spacing
                            drawLine(
                                color = accentColor,
                                start = Offset(x, center.y - barH / 2f),
                                end = Offset(x, center.y + barH / 2f),
                                strokeWidth = 4.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                    }

                    JarvisOrbState.AWAITING_CONFIRMATION -> {
                        drawArc(
                            color = JarvisColors.Warning.copy(alpha = 0.22f),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(center.x - maxR * 0.78f, center.y - maxR * 0.78f),
                            size = Size(maxR * 1.56f, maxR * 1.56f),
                            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                        )
                        drawArc(
                            color = JarvisColors.Warning,
                            startAngle = -90f,
                            sweepAngle = 360f * timerFraction,
                            useCenter = false,
                            topLeft = Offset(center.x - maxR * 0.78f, center.y - maxR * 0.78f),
                            size = Size(maxR * 1.56f, maxR * 1.56f),
                            style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round),
                        )
                        drawCircle(
                            color = JarvisColors.Warning.copy(alpha = 0.18f),
                            radius = coreR,
                            center = center,
                        )
                        drawCircle(
                            color = JarvisColors.Warning,
                            radius = coreR * 0.55f,
                            center = center,
                        )
                    }

                    JarvisOrbState.BLOCKED -> {
                        drawCircle(
                            color = JarvisColors.Error,
                            radius = maxR * 0.72f,
                            center = center,
                            style = Stroke(width = 3.dp.toPx()),
                        )
                        drawCircle(
                            color = JarvisColors.Error.copy(alpha = 0.20f),
                            radius = coreR * 1.12f,
                            center = center,
                        )
                        drawCircle(
                            color = JarvisColors.Error,
                            radius = coreR * 0.65f,
                            center = center,
                        )
                    }

                    JarvisOrbState.ERROR -> {
                        drawCircle(
                            color = JarvisColors.OrbErrorMuted.copy(alpha = 0.18f),
                            radius = coreR * 1.05f,
                            center = center,
                        )
                        drawCircle(
                            color = JarvisColors.OrbErrorMuted,
                            radius = coreR * 0.55f,
                            center = center,
                        )
                    }

                    JarvisOrbState.LISTENING -> {
                        drawCircle(
                            color = accentColor.copy(alpha = 0.16f),
                            radius = coreR * 1.32f,
                            center = center,
                        )
                        drawCircle(
                            color = accentColor.copy(alpha = 0.85f),
                            radius = coreR * 0.92f,
                            center = center,
                        )
                    }

                    JarvisOrbState.IDLE -> {
                        drawCircle(
                            color = accentColor.copy(alpha = 0.16f),
                            radius = coreR * 1.12f,
                            center = center,
                        )
                        drawCircle(
                            color = accentColor,
                            radius = coreR * 0.78f,
                            center = center,
                        )
                    }
                }
            }
        }

        if (state == JarvisOrbState.ERROR && !errorReason.isNullOrBlank()) {
            Text(
                text = errorReason,
                style = MaterialTheme.typography.bodySmall,
                color = JarvisColors.OrbErrorMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 280.dp),
            )
        }
    }
}

/**
 * Xavfli amal tasdig'i uchun pastdan chiqadigan kartochka.
 * Ikkala tugma bir xil balandlikda, "Ha" tugmasi tasodifiy bosishni kamaytirish uchun uzunroq.
 */
@Composable
fun DangerousActionSheetCard(
    title: String,
    message: String,
    yesLabel: String,
    noLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    timeoutSeconds: Int = 60,
    yesTestTag: String = "confirm_dangerous_yes",
    noTestTag: String = "confirm_dangerous_no",
) {
    var remaining by remember(message) { mutableIntStateOf(timeoutSeconds) }
    LaunchedEffect(message) {
        remaining = timeoutSeconds
        while (remaining > 0) {
            delay(1_000L)
            remaining -= 1
        }
        onDismiss()
    }

    val fraction = (remaining.toFloat() / timeoutSeconds.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(onClick = onDismiss)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            shape = RoundedCornerShape(JarvisDimens.SheetRadius),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, JarvisColors.Warning.copy(alpha = 0.55f)),
            shadowElevation = 12.dp,
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .clickable(enabled = false) {}
                .testTag("dangerous_action_sheet"),
        ) {
            Column(
                Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Yuqorida 60 soniyalik halqa taymeri
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(56.dp)) {
                    Canvas(Modifier.fillMaxSize()) {
                        val stroke = 4.dp.toPx()
                        drawArc(
                            color = JarvisColors.Warning.copy(alpha = 0.22f),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                        drawArc(
                            color = JarvisColors.Warning,
                            startAngle = -90f,
                            sweepAngle = 360f * fraction,
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                    }
                    Text(
                        text = "${remaining}s",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = JarvisColors.Warning,
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = JarvisColors.Warning,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = JarvisColors.Warning,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                }

                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag(noTestTag),
                    ) {
                        Text(
                            noLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(Modifier.width(20.dp))
                    Button(
                        onClick = onConfirm,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JarvisColors.Warning,
                            contentColor = Color(0xFF1F1400),
                        ),
                        modifier = Modifier
                            .weight(1.45f)
                            .height(54.dp)
                            .testTag(yesTestTag),
                    ) {
                        Text(
                            yesLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Agent ishlayotganda pastda doim ko'rinadigan sokin kulrang-qizil STOP tugmasi.
 */
@Composable
fun JarvisStopButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "jarvis_stop_button",
) {
    Surface(
        shape = CircleShape,
        color = JarvisColors.StopMuted,
        border = BorderStroke(1.dp, JarvisColors.StopMutedBorder),
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(CircleShape)
            .testTag(testTag)
            .clickable(onClick = onClick),
    ) {
        Row(
            Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                Icons.Default.Stop,
                contentDescription = label,
                tint = JarvisColors.StopMutedText,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = JarvisColors.StopMutedText,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

/**
 * Xavfsizlik/holat uchun kichik indikator chipi.
 */
@Composable
fun JarvisStatusPill(
    label: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
    icon: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(CircleShape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                },
            ),
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            icon?.invoke()
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
