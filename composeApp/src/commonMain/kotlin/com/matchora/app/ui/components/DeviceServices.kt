package com.matchora.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.*
import androidx.compose.runtime.*

data class DeviceLocation(val latitude: Double, val longitude: Double, val city: String?, val district: String?, val capturedAt: Long = kotlinx.datetime.Clock.System.now().toEpochMilliseconds())
object DeviceLocationState {
    val current = kotlinx.coroutines.flow.MutableStateFlow<DeviceLocation?>(null)
}

internal fun freshLocationFix(latitude: Double, longitude: Double, ageMillis: Double, accuracyMeters: Double): Boolean =
    validMapCoordinate(latitude, longitude) && ageMillis.isFinite() && ageMillis in -5000.0..120000.0 &&
        accuracyMeters.isFinite() && accuracyMeters >= 0

/** Native geocoders can return an English spelling even when the app uses Turkish city/district names. */
internal fun canonicalRegionCity(value: String?): String? =
    value?.trim()?.takeIf { it.isNotBlank() }?.let { com.matchora.app.state.canonicalTurkishCityName(it) }

internal fun canonicalRegionDistrict(value: String?): String? =
    value?.trim()?.takeIf { it.isNotBlank() }?.let { com.matchora.app.state.canonicalTurkishDistrictName(it) }

fun approximateDistanceKm(from: DeviceLocation, latitude: Double, longitude: Double): Float {
    val radians = kotlin.math.PI / 180.0
    val dLat = (latitude - from.latitude) * radians
    val dLon = (longitude - from.longitude) * radians
    val a = kotlin.math.sin(dLat / 2).let { it * it } + kotlin.math.cos(from.latitude * radians) * kotlin.math.cos(latitude * radians) * kotlin.math.sin(dLon / 2).let { it * it }
    return (6371.0 * 2 * kotlin.math.asin(kotlin.math.sqrt(a.coerceIn(0.0, 1.0)))).toFloat()
}
sealed class LocationOutcome {
    data class Located(val value: DeviceLocation) : LocationOutcome()
    /** [servicesDisabled]: the device-wide location switch is off, so the app permission page cannot fix it. */
    data class Failed(val message: String, val settingsAvailable: Boolean = false, val servicesDisabled: Boolean = false) : LocationOutcome()
}

/** Opens the exact settings page that can resolve this failure. */
fun LocationOutcome.Failed.openRecoverySettings() {
    if (servicesDisabled) openLocationServicesSettings() else openApplicationSettings()
}

@Composable
expect fun rememberLocationRequester(requestPermission: Boolean = true, onResult: (LocationOutcome) -> Unit): () -> Unit

/** Resolves a manually chosen region without requesting device location permission. */
@Composable
expect fun rememberRegionCenter(city: String, district: String): DeviceLocation?

@Composable
expect fun rememberNotificationPermissionRequester(onResult: (Boolean) -> Unit): () -> Unit

expect fun openApplicationSettings()

/** Device-wide location services page where the platform allows it; otherwise the app settings page. */
expect fun openLocationServicesSettings()

/** The app's notification settings page where the platform allows it; otherwise the app settings page. */
expect fun openNotificationSettings()

expect fun shareAccountExport(content: String)

@Composable
expect fun rememberAppActive(): Boolean

@Composable
fun NotificationPermissionButton() {
    var dialogState by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val request = rememberNotificationPermissionRequester { granted ->
        val text = if (granted) "Bildirim izni açık. Bildirim tercihlerini bu ekrandan yönetebilirsin."
        else "Bildirim izni kapalı. İstersen cihaz ayarlarından Matchora bildirimlerini açabilirsin."
        dialogState = granted to text
    }
    MPremiumMenuRow(
        text = "Cihaz bildirim iznini kontrol et",
        subtitle = "Maç, kadro ve sohbet bildirimleri için sistem izni",
        icon = Icons.Rounded.NotificationsActive,
        onClick = request
    )
    dialogState?.let { (granted, text) -> AlertDialog(onDismissRequest = { dialogState = null },
        title = { Text("Bildirim izni") }, text = { Text(text) },
        confirmButton = {
            if (!granted) {
                TextButton(onClick = { dialogState = null; openNotificationSettings() }) { Text("Ayarları aç") }
            } else {
                TextButton(onClick = { dialogState = null }) { Text("Tamam") }
            }
        },
        dismissButton = if (!granted) {
            { TextButton(onClick = { dialogState = null }) { Text("Vazgeç") } }
        } else null) }
}

expect fun hasForegroundLocationPermission(): Boolean

expect fun hasPromptedInitialNotificationPermission(): Boolean
expect fun markInitialNotificationPermissionPrompted()
expect fun hasPromptedInitialLocationPermission(): Boolean
expect fun markInitialLocationPermissionPrompted()

data class PersistedRegionSelection(
    val city: String,
    val district: String,
    val isGps: Boolean,
    val manualNonGps: Boolean,
    val latitude: Double? = null,
    val longitude: Double? = null
)

expect fun loadPersistedRegionSelection(): PersistedRegionSelection?
expect fun savePersistedRegionSelection(selection: PersistedRegionSelection)

expect fun loadPreferredAppLanguage(): String?
expect fun savePreferredAppLanguage(languageTag: String)
expect fun deviceAppLanguageTag(): String
expect fun refreshSystemNotificationLanguage(languageTag: String)

fun DeviceLocation.matchesSelectedRegion(city: String, district: String, isGpsActive: Boolean = false): Boolean {
    if (isGpsActive) return true
    if (this.city.isNullOrBlank() || !com.matchora.app.state.matchesTurkishPlace(this.city, city)) return false
    val cleanDistrict = district.trim()
    if (cleanDistrict.isBlank() || com.matchora.app.state.matchesTurkishPlace(cleanDistrict, "Merkez")) return true
    val gpsDistrict = this.district?.trim()?.takeIf { it.isNotBlank() } ?: return false
    return com.matchora.app.state.matchesTurkishPlace(gpsDistrict, cleanDistrict)
}

/** Refresh only an already granted foreground location; never opens a permission dialog. */
@Composable
fun rememberForegroundLocationRefresh(active: Boolean) {
    if (!active) return
    val location by DeviceLocationState.current.collectAsState()
    if (location == null) return
    val request = rememberLocationRequester(requestPermission = false) { result ->
        DeviceLocationState.current.value = when (result) {
            is LocationOutcome.Located -> result.value
            is LocationOutcome.Failed -> if (hasForegroundLocationPermission()) DeviceLocationState.current.value else null
        }
    }
    LaunchedEffect(active, location != null) {
        if (active && location != null) {
            while (true) {
                if (!hasForegroundLocationPermission()) { DeviceLocationState.current.value = null; break }
                val point = DeviceLocationState.current.value ?: break
                if (kotlinx.datetime.Clock.System.now().toEpochMilliseconds() - point.capturedAt >= 60000) request()
                kotlinx.coroutines.delay(60000)
            }
        }
    }
}
