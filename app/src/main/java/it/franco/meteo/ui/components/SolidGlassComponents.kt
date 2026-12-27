package it.franco.meteo.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.franco.meteo.ui.theme.LocalMeteoPalette
import it.franco.meteo.ui.theme.MeteoPalette

enum class GlassTier {
    HERO,
    STANDARD,
    TINTED,
    WELL
}

fun Modifier.solidGlassSurface(
    cornerRadius: Dp,
    palette: MeteoPalette,
    tintColor: Color? = null,
    elevationTier: GlassTier = GlassTier.STANDARD
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    val bgBrush = when (elevationTier) {
        GlassTier.HERO -> Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.12f), palette.bgSurface.copy(alpha = 0.78f), palette.bgSurfaceLow.copy(alpha = 0.92f))
        )
        GlassTier.STANDARD -> Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.065f), palette.bgSurface.copy(alpha = 0.86f), palette.bgSurfaceLow.copy(alpha = 0.94f))
        )
        GlassTier.TINTED -> {
            val tint = tintColor ?: palette.accent
            Brush.verticalGradient(listOf(tint.copy(alpha = 0.19f), palette.bgSurfaceLow.copy(alpha = 0.88f)))
        }
        GlassTier.WELL -> Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = 0.30f), palette.bgSurfaceLow.copy(alpha = 0.82f))
        )
    }
    val borderBrush = when (elevationTier) {
        GlassTier.HERO -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.08f)))
        GlassTier.STANDARD -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.06f)))
        GlassTier.TINTED -> {
            val tint = tintColor ?: palette.accent
            Brush.verticalGradient(listOf(tint.copy(alpha = 0.56f), tint.copy(alpha = 0.22f)))
        }
        GlassTier.WELL -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.09f), Color.White.copy(alpha = 0.05f)))
    }
    return this
        .clip(shape)
        .background(bgBrush)
        .border(1.dp, borderBrush, shape)
}

@Composable
fun <T> GlassSegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoPalette.current
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .solidGlassSurface(999.dp, palette, elevationTier = GlassTier.WELL)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 34.dp)
                    .then(
                        if (active) {
                            Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(palette.accent.copy(alpha = 0.28f), palette.accent.copy(alpha = 0.15f))
                                    )
                                )
                                .border(1.dp, palette.accent.copy(alpha = 0.58f), RoundedCornerShape(999.dp))
                        } else {
                            Modifier.clip(RoundedCornerShape(999.dp))
                        }
                    )
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(value)
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (active) palette.textPrimary else palette.textMuted,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun GlassPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accentColor: Color? = null,
    onClose: (() -> Unit)? = null
) {
    val palette = LocalMeteoPalette.current
    val haptic = LocalHapticFeedback.current
    val accent = accentColor ?: palette.accent
    val bgBrush = if (selected) {
        Brush.verticalGradient(listOf(accent.copy(alpha = 0.28f), accent.copy(alpha = 0.14f)))
    } else {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.08f), palette.bgSurfaceLow.copy(alpha = 0.78f)))
    }
    val borderColor = if (selected) {
        accent.copy(alpha = 0.62f)
    } else {
        accentColor?.copy(alpha = 0.45f) ?: Color.White.copy(alpha = 0.13f)
    }
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bgBrush)
            .border(1.dp, borderColor, RoundedCornerShape(999.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(start = 12.dp, end = if (onClose != null) 8.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        icon?.let {
            Icon(
                imageVector = it,
                contentDescription = null,
                tint = if (selected) accent else palette.textMuted,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = label,
            color = if (selected) palette.textPrimary else palette.textMuted,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        onClose?.let { close ->
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Elimina $label",
                tint = palette.textMuted,
                modifier = Modifier.size(15.dp).clickable(onClick = close)
            )
        }
    }
}

@Composable
fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoPalette.current
    val haptic = LocalHapticFeedback.current
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 420f),
        label = "glassSwitchOffset"
    )
    val trackBrush = if (checked) {
        Brush.horizontalGradient(listOf(palette.accent.copy(alpha = 0.58f), palette.accent.copy(alpha = 0.36f)))
    } else {
        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), palette.bgSurfaceLow.copy(alpha = 0.85f)))
    }
    Box(
        modifier = modifier
            .width(48.dp)
            .height(28.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(trackBrush)
            .border(
                1.dp,
                if (checked) palette.accent.copy(alpha = 0.70f) else Color.White.copy(alpha = 0.14f),
                RoundedCornerShape(999.dp)
            )
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            }
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(20.dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFCBD5E1))))
        )
    }
}

@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null
) {
    val palette = LocalMeteoPalette.current
    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(40.dp)
            .solidGlassSurface(999.dp, palette, elevationTier = GlassTier.STANDARD)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint ?: palette.textPrimary,
            modifier = Modifier.size(19.dp)
        )
    }
}
