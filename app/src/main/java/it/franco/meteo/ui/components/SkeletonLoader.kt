package it.franco.meteo.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import it.franco.meteo.ui.theme.LocalMeteoPalette

@Composable
fun WeatherSkeletonLoader(modifier: Modifier = Modifier) {
    val palette = LocalMeteoPalette.current
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeleton_alpha"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.45f)
                .height(84.dp)
                .alpha(alpha)
                .clip(RoundedCornerShape(20.dp))
                .background(palette.bgSurface)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .alpha(alpha)
                .clip(RoundedCornerShape(20.dp))
                .background(palette.bgSurface)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(100.dp)
                    .alpha(alpha)
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.bgSurface)
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(100.dp)
                    .alpha(alpha)
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.bgSurface)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}
