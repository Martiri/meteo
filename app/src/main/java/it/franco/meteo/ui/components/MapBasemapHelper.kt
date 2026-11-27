package it.franco.meteo.ui.components

import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import java.util.Locale

const val OPEN_FREE_MAP_DARK_STYLE_URL = "https://tiles.openfreemap.org/styles/dark"
const val RADAR_INSERT_BELOW_LAYER_ID = "place_other"
const val USER_LOCATION_SOURCE_ID = "user-location-source"
const val USER_LOCATION_HALO_LAYER_ID = "user-location-halo"
const val USER_LOCATION_DOT_LAYER_ID = "user-location-dot"

fun upsertUserLocationMarker(style: Style, latitude: Double, longitude: Double) {
    val geoJson = String.format(
        Locale.US,
        """{"type":"Feature","geometry":{"type":"Point","coordinates":[%.6f,%.6f]},"properties":{}}""",
        longitude,
        latitude
    )
    val existingSource = style.getSourceAs<GeoJsonSource>(USER_LOCATION_SOURCE_ID)
    if (existingSource != null) {
        existingSource.setGeoJson(geoJson)
    } else {
        style.addSource(GeoJsonSource(USER_LOCATION_SOURCE_ID, geoJson))
    }

    if (style.getLayer(USER_LOCATION_HALO_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(USER_LOCATION_HALO_LAYER_ID, USER_LOCATION_SOURCE_ID).withProperties(
                PropertyFactory.circleRadius(13f),
                PropertyFactory.circleColor("#38BDF8"),
                PropertyFactory.circleOpacity(0.28f)
            )
        )
    }
    if (style.getLayer(USER_LOCATION_DOT_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(USER_LOCATION_DOT_LAYER_ID, USER_LOCATION_SOURCE_ID).withProperties(
                PropertyFactory.circleRadius(6f),
                PropertyFactory.circleColor("#38BDF8"),
                PropertyFactory.circleStrokeColor("#FFFFFF"),
                PropertyFactory.circleStrokeWidth(2f)
            )
        )
    }
}
