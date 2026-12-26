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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.graphics.drawscope.rotate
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
import kotlin.math.abs
import kotlin.math.cos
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
    var frameTime by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(motionAllowed) {
        if (!motionAllowed) return@LaunchedEffect
        var startNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (startNanos == 0L) startNanos = now
                frameTime = (now - startNanos) / 1_000_000_000f
            }
        }
    }

    val shakeOffset = remember { Animatable(0f) }
    LaunchedEffect(state, motionAllowed) {
        if (state == JarvisOrbState.BLOCKED && motionAllowed) {
            shakeOffset.snapTo(0f)
            listOf(-12f, 12f, -8f, 8f, -4f, 0f).forEach { x ->
                shakeOffset.animateTo(x, animationSpec = tween(durationMillis = 48))
            }
        } else {
            shakeOffset.snapTo(0f)
        }
    }

    val palette = orbPalette(state)
    val c1 = palette.first
    val c2 = palette.second
    val c3 = palette.third
    val timerFraction = (remainingSeconds.toFloat() / totalSeconds.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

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
                val t = frameTime
                val side = this.size.minDimension
                val cx = this.size.width / 2f
                val cy = this.size.height / 2f
                val center = Offset(cx, cy)
                val baseR = side * 0.34f
                val amp = audioLevel.coerceIn(0f, 1f)
                val speed = when (state) {
                    JarvisOrbState.THINKING -> 2.4f
                    JarvisOrbState.LISTENING, JarvisOrbState.SPEAKING -> 1.8f
                    else -> 0.8f
                }
                val pulse = 1f + sin(t * speed * 2f) * (if (state == JarvisOrbState.IDLE) 0.03f else 0.06f + amp * 0.08f)

                // 1. Yumshoq tashqi glow
                val glowRadius = side * 0.49f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            c1.copy(alpha = 0.27f),
                            c2.copy(alpha = 0.13f),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = glowRadius,
                    ),
                    radius = glowRadius,
                    center = center,
                )

                // 2. Aylanadigan 3 bo'lakli tashqi halqa
                val ringDegrees = (t * (if (state == JarvisOrbState.THINKING) 1.4f else 0.35f)) * 180f / PI.toFloat()
                rotate(degrees = ringDegrees, pivot = center) {
                    val ringR = baseR * 1.18f * pulse
                    val topLeft = Offset(cx - ringR, cy - ringR)
                    val ringSize = Size(ringR * 2f, ringR * 2f)
                    val stroke = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                    for (i in 0 until 3) {
                        drawArc(
                            color = when (i) {
                                0 -> c1.copy(alpha = 0.80f)
                                1 -> c2.copy(alpha = 0.67f)
                                else -> c3.copy(alpha = 0.67f)
                            },
                            startAngle = i * 120f + 8.6f,
                            sweepAngle = 83.1f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = ringSize,
                            style = stroke,
                        )
                    }
                }

                // 3. Yadro shari
                val coreR = baseR * 0.84f * pulse
                drawCircle(color = Color(0xFF0E121B), radius = coreR, center = center)
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(c3.copy(alpha = 0.9f), c2.copy(alpha = 0.9f), c1.copy(alpha = 0.9f)),
                        start = Offset(cx - coreR, cy - coreR),
                        end = Offset(cx + coreR, cy + coreR),
                    ),
                    radius = coreR,
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )

                // 4. Yadro ichidagi 24 ta to'lqin chizig'i
                val bars = 24
                val waveSpeed = if (state == JarvisOrbState.SPEAKING || state == JarvisOrbState.LISTENING) 8f else 3f
                val rInner = baseR * 0.36f
                val lengthBoost = (replyLength.coerceIn(0, 600) / 600f) * 4f
                for (i in 0 until bars) {
                    val angle = (i / bars.toFloat()) * (2f * PI.toFloat()) + t * 0.6f
                    val wave = sin(i * 1.5f + t * waveSpeed) *
                        (if (state == JarvisOrbState.IDLE) 3f else 7f + amp * 10f + lengthBoost)
                    val rOuter = rInner + abs(wave) + 3f
                    drawLine(
                        color = if (i % 2 == 0) c1 else c2,
                        start = Offset(cx + cos(angle) * rInner, cy + sin(angle) * rInner),
                        end = Offset(cx + cos(angle) * rOuter, cy + sin(angle) * rOuter),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                // 5. Markaziy nuqta
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White, c1, c2.copy(alpha = 0f)),
                        center = center,
                        radius = baseR * 0.24f,
                    ),
                    radius = baseR * 0.24f,
                    center = center,
                )

                // 6. Tasdiq kutilayotganda taymer halqasi
                if (state == JarvisOrbState.AWAITING_CONFIRMATION) {
                    val timerR = baseR * 1.55f
                    drawArc(
                        color = c1.copy(alpha = 0.25f),
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(cx - timerR, cy - timerR),
                        size = Size(timerR * 2f, timerR * 2f),
                        style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = c1,
                        startAngle = -90f,
                        sweepAngle = 360f * timerFraction,
                        useCenter = false,
                        topLeft = Offset(cx - timerR, cy - timerR),
                        size = Size(timerR * 2f, timerR * 2f),
                        style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round),
                    )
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

private fun orbPalette(state: JarvisOrbState): Triple<Color, Color, Color> = when (state) {
    JarvisOrbState.IDLE -> Triple(Color(0xFF38D3D8), Color(0xFF8B7CFF), Color(0xFFE09153))
    JarvisOrbState.LISTENING -> Triple(Color(0xFF2DD4BF), Color(0xFF38D3D8), Color(0xFF8B7CFF))
    JarvisOrbState.THINKING -> Triple(Color(0xFF8B7CFF), Color(0xFFE09153), Color(0xFF38D3D8))
    JarvisOrbState.SPEAKING -> Triple(Color(0xFFE09153), Color(0xFF8B7CFF), Color(0xFF38D3D8))
    JarvisOrbState.AWAITING_CONFIRMATION -> Triple(Color(0xFFE09153), Color(0xFFF59E0B), Color(0xFFC87B46))
    JarvisOrbState.BLOCKED -> Triple(Color(0xFFFF5A67), Color(0xFF991B1B), Color(0xFF7A2D36))
    JarvisOrbState.ERROR -> Triple(Color(0xFFFF5A67), Color(0xFF7B879B), Color(0xFF4A232B))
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
