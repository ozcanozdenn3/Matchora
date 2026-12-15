package com.matchora.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlin.math.cos
import kotlin.math.ln

internal fun validMapCoordinate(latitude: Double, longitude: Double): Boolean =
    latitude.isFinite() && longitude.isFinite() && latitude in -90.0..90.0 && longitude in -180.0..180.0

/** Converts a ground span to MapLibre's 512-pixel zoom scale. */
internal fun mapZoomForMeters(latitude: Double, spanMeters: Double, viewportDp: Double): Double {
    val safeLatitude = latitude.takeIf { it.isFinite() }?.coerceIn(-85.0, 85.0) ?: 39.0
    val span = spanMeters.takeIf { it.isFinite() && it > 0 } ?: 4200.0
    val size = viewportDp.takeIf { it.isFinite() && it > 0 } ?: 256.0
    return (ln(40075016.68557849 * cos(safeLatitude * kotlin.math.PI / 180.0) * size / (512.0 * span)) / ln(2.0)).coerceIn(0.0, 20.0)
}

data class MapPinData(
    val id: String,
    val title: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double,
    val sportEmoji: String,
    /** The viewer is on this listing's roster (or hosts it): the map marks it so it is easy to find among the others. */
    val joined: Boolean = false
)

/** What a map is showing right now: its centre and how many degrees it spans. */
data class MapRegion(val latitude: Double, val longitude: Double, val latitudeSpan: Double, val longitudeSpan: Double)

/** A box on the map. Listings are loaded for it and matched against it. */
data class MapArea(val south: Double, val west: Double, val north: Double, val east: Double) {
    fun contains(latitude: Double, longitude: Double): Boolean = latitude in south..north && longitude in west..east
    fun contains(other: MapArea): Boolean = other.south >= south && other.north <= north && other.west >= west && other.east <= east

    /** The same box with half its size added on every side, so that small moves stay inside what was already loaded. */
    fun grown(): MapArea {
        val latitude = (north - south) / 2
        val longitude = (east - west) / 2
        return MapArea((south - latitude).coerceAtLeast(-90.0), (west - longitude).coerceAtLeast(-180.0),
            (north + latitude).coerceAtMost(90.0), (east + longitude).coerceAtMost(180.0))
    }
}

/** A place is never smaller than this around the map's centre, however far the map is zoomed in. */
private const val MAP_PLACE_MIN_KM = 15.0

/** The place a map is looking at: everything on screen, and at least [MAP_PLACE_MIN_KM] around its centre. */
fun MapRegion.area(): MapArea? {
    if (!validMapCoordinate(latitude, longitude) || !latitudeSpan.isFinite() || !longitudeSpan.isFinite()) return null
    val kmPerLongitudeDegree = 111.32 * cos(latitude * kotlin.math.PI / 180.0).coerceAtLeast(0.1)
    val halfLatitude = maxOf(latitudeSpan / 2, MAP_PLACE_MIN_KM / 111.32)
    val halfLongitude = maxOf(longitudeSpan / 2, MAP_PLACE_MIN_KM / kmPerLongitudeDegree)
    return MapArea((latitude - halfLatitude).coerceAtLeast(-90.0), (longitude - halfLongitude).coerceAtLeast(-180.0),
        (latitude + halfLatitude).coerceAtMost(90.0), (longitude + halfLongitude).coerceAtMost(180.0))
}

@Composable
expect fun NativeMapView(
    modifier: Modifier = Modifier,
    latitude: Double,
    longitude: Double,
    zoomMeters: Double,
    pins: List<MapPinData>,
    selectedPinId: String?,
    onPinSelected: (String) -> Unit,
    interactive: Boolean = true,
    /** Called when the map comes to rest after being moved or zoomed, by the athlete or by the app. */
    onRegionChanged: ((MapRegion) -> Unit)? = null
)
