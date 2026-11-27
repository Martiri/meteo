package it.franco.meteo.widget

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import it.franco.meteo.domain.WeatherRepository
import it.franco.meteo.domain.model.WmoCodeMapper
import it.franco.meteo.ui.MainActivity
import kotlin.math.roundToInt

class MeteoWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MeteoGlanceWidget()
}

class MeteoGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = WeatherRepository(context)
        val bundle = repo.getLatestCachedBundle()

        provideContent {
            val bg = ColorProvider(Color(0xFF0E1F38))
            val textPrimary = ColorProvider(Color(0xFFFAFAFA))
            val textMuted = ColorProvider(Color(0xFFCBD5E1))
            val accent = ColorProvider(Color(0xFF38BDF8))

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(bg)
                    .clickable(actionStartActivity<MainActivity>())
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (bundle == null) {
                    Text(
                        text = "Meteo",
                        style = TextStyle(color = textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "Tocca per aggiornare",
                        style = TextStyle(color = textMuted, fontSize = 12.sp)
                    )
                } else {
                    val today = bundle.daily.firstOrNull()
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.Horizontal.Start,
                        verticalAlignment = Alignment.Vertical.CenterVertically
                    ) {
                        Text(
                            text = bundle.location.name,
                            style = TextStyle(color = textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        )
                    }
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Text(
                        text = "${bundle.current.temperatureC.roundToInt()}°",
                        style = TextStyle(color = textPrimary, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = WmoCodeMapper.formatHeroSubtitle(
                            weatherCode = bundle.current.weatherCode,
                            precipProb = bundle.current.precipitationProbability,
                            precipMm = bundle.current.precipitationMm,
                            snowfallCm = bundle.current.snowfallCm,
                            temperatureC = bundle.current.temperatureC
                        ),
                        style = TextStyle(color = accent, fontSize = 12.sp)
                    )
                    if (today != null) {
                        Text(
                            text = "Max ${today.tempMaxC.roundToInt()}° · Min ${today.tempMinC.roundToInt()}°",
                            style = TextStyle(color = textMuted, fontSize = 11.sp)
                        )
                    }
                }
            }
        }
    }
}
