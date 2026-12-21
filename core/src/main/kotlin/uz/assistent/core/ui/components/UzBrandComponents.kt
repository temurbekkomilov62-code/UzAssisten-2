package uz.assistent.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uz.assistent.core.R
import uz.assistent.core.ui.AvatarStorage
import uz.assistent.core.ui.theme.UzAccents

/**
 * UzAssistent rasmiy logotipi (foydalanuvchi taqdim etgan asl rasm).
 */
@Composable
fun UzStarLogo(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    @Suppress("UNUSED_PARAMETER") showOrbitRing: Boolean = true,
    contentDesc: String? = "UzAssistent",
) {
    Image(
        painter = painterResource(id = R.drawable.uz_assistent_logo),
        contentDescription = contentDesc,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.23f)),
    )
}

/**
 * Obsidian fonda nozik amber -> binafsha -> moviy gradient hoshiyali karta.
 */
@Composable
fun ObsidianGradientCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    borderAlpha: Float = 0.65f,
    backgroundColor: Color = UzAccents.ObsidianCard,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor, shape)
            .border(
                border = BorderStroke(1.dp, UzAccents.triBorderBrush(alpha = borderAlpha)),
                shape = shape,
            ),
        content = content,
    )
}

/**
 * Mis -> binafsha gradientli asosiy harakat tugmasi (48.dp+ touch target).
 */
@Composable
fun GradientPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    cornerRadius: Dp = 16.dp,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val fillBrush = if (enabled) {
        UzAccents.amberVioletBrush(alpha = 0.38f)
    } else {
        Brush.horizontalGradient(
            listOf(
                MaterialTheme.colorScheme.surfaceContainerHigh,
                MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
        )
    }
    val borderBrush = if (enabled) {
        UzAccents.triBorderBrush(alpha = 0.85f)
    } else {
        Brush.horizontalGradient(
            listOf(
                MaterialTheme.colorScheme.outlineVariant,
                MaterialTheme.colorScheme.outlineVariant,
            ),
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(shape)
            .background(fillBrush, shape)
            .border(1.dp, borderBrush, shape)
            .clickable(enabled = enabled && !loading, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(20.dp),
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                leadingIcon?.invoke()
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (enabled) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Foydalanuvchi dumaloq avatari: avatarPath mavjud bo'lsa rasm ko'rsatadi,
 * aks holda gradient halqa ichida ism bosh harflarini chiqaradi.
 */
@Composable
fun UserInitialsAvatar(
    initials: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    avatarPath: String? = null,
    contentDesc: String? = null,
) {
    val avatarBitmap by produceState<ImageBitmap?>(initialValue = null, key1 = avatarPath) {
        value = if (avatarPath.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                AvatarStorage.decodeAvatarBitmap(avatarPath)?.asImageBitmap()
            }
        }
    }

    Surface(
        shape = CircleShape,
        color = UzAccents.ObsidianDeep,
        border = BorderStroke(1.5.dp, UzAccents.triBorderBrush(alpha = 0.85f)),
        modifier = modifier.size(size),
    ) {
        val bmp = avatarBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = contentDesc,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                UzAccents.Amber.copy(alpha = 0.22f),
                                UzAccents.Violet.copy(alpha = 0.26f),
                                UzAccents.Cyan.copy(alpha = 0.20f),
                            ),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val fontSize = (size.value * 0.36f).coerceIn(11f, 26f).sp
                Text(
                    text = initials.ifBlank { "U" }.take(2).uppercase(),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = fontSize,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                )
            }
        }
    }
}
