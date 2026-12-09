package com.matchora.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.matchora.app.state.HomeCountryCode
import com.matchora.app.state.LocalAppLanguage
import com.matchora.app.state.canonicalProvinceName
import com.matchora.app.state.countryFlag
import com.matchora.app.state.countryOfProvince
import com.matchora.app.state.countryProvinces
import com.matchora.app.state.defaultProvinceOf
import com.matchora.app.state.normalizedCountryCode
import com.matchora.app.state.regionSearchKey
import com.matchora.app.state.worldCountryCodes
import com.matchora.app.ui.theme.MColors

data class DistrictItem(
    val city: String,
    val district: String,
    val venuesCount: Int,
    val matchesCount: Int,
    val tag: String? = null
)

@Composable
fun CityAndLocationSelectorSheet(
    currentCity: String,
    currentDistrict: String,
    isGpsActive: Boolean,
    onDismiss: () -> Unit,
    onSelectLocation: (city: String, district: String, isGps: Boolean) -> Unit
) = RegionSelectorSheet(currentCity, currentDistrict, isGpsActive, adoptCountry = false, onDismiss, onSelectLocation)

/**
 * Country, province and district picker. The province list is the chosen country's own.
 * [adoptCountry]: the chosen country also becomes the one every other region picker lists.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegionSelectorSheet(
    currentCity: String,
    currentDistrict: String,
    isGpsActive: Boolean,
    adoptCountry: Boolean,
    onDismiss: () -> Unit,
    onSelectLocation: (city: String, district: String, isGps: Boolean) -> Unit
) {
    val languageTag = LocalAppLanguage.current.tag
    val homeCountry by RegionCountryState.current.collectAsState()
    var country by remember { mutableStateOf(countryOfProvince(currentCity, homeCountry) ?: homeCountry) }
    var countryExpanded by remember { mutableStateOf(false) }
    var countryQuery by remember { mutableStateOf("") }
    val countries = remember(languageTag) {
        worldCountryCodes.map { code -> localizedCountryName(code, languageTag).let { name -> Triple(code, name, regionSearchKey(name)) } }
            .sortedBy { it.third }
    }
    val countryName = remember(country, languageTag) { localizedCountryName(country, languageTag) }
    val provinces = remember(country) { countryProvinces(country) }
    var city by remember { mutableStateOf(currentCity) }
    var district by remember { mutableStateOf(currentDistrict) }
    var expanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var locating by remember { mutableStateOf(false) }
    var gpsSelected by remember { mutableStateOf(isGpsActive) }
    var locationError by remember { mutableStateOf<LocationOutcome.Failed?>(null) }
    val requestLocation = rememberLocationRequester { result ->
        locating = false
        when (result) {
            is LocationOutcome.Located -> {
                DeviceLocationState.current.value = result.value
                val foundCity = canonicalRegionCity(result.value.city)
                if (foundCity.isNullOrBlank()) locationError = LocationOutcome.Failed("Konum alındı ancak il ve ilçe çözümlenemedi. Bölgeni elle seçebilirsin.")
                else {
                    val foundDistrict = canonicalRegionDistrict(result.value.district) ?: "Merkez"
                    normalizedCountryCode(result.value.countryCode)?.let { found ->
                        country = found
                        if (adoptCountry) RegionCountryState.select(found)
                    }
                    city = foundCity
                    district = foundDistrict
                    gpsSelected = true
                    onSelectLocation(foundCity, foundDistrict, true)
                    onDismiss()
                }
            }
            is LocationOutcome.Failed -> {
                if (!hasForegroundLocationPermission()) DeviceLocationState.current.value = null
                locationError = result
            }
        }
    }
    ModalBottomSheet(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        tonalElevation = 0.dp,
        scrimColor = androidx.compose.ui.graphics.Color(0xFF0B1220).copy(alpha = .48f),
onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MColors.Canvas, dragHandle = { MPremiumSheetHandle() }) {
        Column(Modifier.fillMaxWidth().imePadding().padding(20.dp).padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            MSheetHeading("Şehir ve bölge", "Dünyanın her yerinde spor", Icons.Rounded.LocationCity, onDismiss)
            Surface(
                onClick = { if (!locating) { locating = true; requestLocation() } },
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF203B35),
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, MColors.Mint.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(Color(0xFF22423B), Color(0xFF162B26))))
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = MColors.Mint.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, MColors.Mint.copy(alpha = 0.4f)),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.MyLocation, null, tint = Color(0xFF9EDDC8), modifier = Modifier.size(19.dp))
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (locating) "Konumun bulunuyor…" else "Mevcut Konumu Kullan",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = if (isGpsActive) "Canlı GPS aktif · yenilemek için dokun" else "Bulunduğun ile ve ilçeye tek tıkla geç",
                            fontSize = 11.sp,
                            color = Color(0xFF9EDDC8)
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = Color(0xFF9EDDC8), modifier = Modifier.size(20.dp))
                }
            }
            ExposedDropdownMenuBox(expanded = countryExpanded, onExpandedChange = { countryExpanded = !countryExpanded }) {
                OutlinedTextField(
                    colors = premiumTextFieldColors(),
                    textStyle = MaterialTheme.typography.bodyMedium,
                    value = if (countryExpanded) countryQuery else countryName, onValueChange = { countryQuery = it },
                    readOnly = !countryExpanded, label = { Text("Ülke") }, singleLine = true,
                    leadingIcon = if (countryExpanded) null else ({ UserText(countryFlag(country), fontSize = 20.sp) }),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(countryExpanded) },
                    modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(16.dp))
                ExposedDropdownMenu(expanded = countryExpanded, onDismissRequest = { countryExpanded = false; countryQuery = "" }, modifier = Modifier.heightIn(max = 320.dp)) {
                    val needle = regionSearchKey(countryQuery)
                    countries.filter { needle.isEmpty() || it.third.contains(needle) }.forEach { (code, name, _) ->
                        DropdownMenuItem(text = { UserText(name) }, leadingIcon = { UserText(countryFlag(code), fontSize = 20.sp) }, onClick = {
                            if (code != country) {
                                // A province of one country means nothing in another: start from the new country's own.
                                country = code; city = defaultProvinceOf(code).orEmpty(); district = "Merkez"; gpsSelected = false
                            }
                            countryExpanded = false; countryQuery = ""
                        }, trailingIcon = { if (country == code) Icon(Icons.Rounded.Check, null, tint = MColors.BrandDeep) })
                    }
                }
            }
            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                OutlinedTextField(
                    colors = premiumTextFieldColors(),
                    textStyle = MaterialTheme.typography.bodyMedium,
                    value = if (expanded) query else city, onValueChange = { query = it },
                    readOnly = !expanded, label = { Text("İl seç") }, singleLine = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                    modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(16.dp))
                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false; query = "" }, modifier = Modifier.heightIn(max = 320.dp)) {
                    val typed = query.trim()
                    val pickCity: (String) -> Unit = { name -> city = name; district = "Merkez"; gpsSelected = false; expanded = false; query = "" }
                    // A place the list does not know can still be used as typed.
                    if (typed.length >= 2 && provinces?.canonical(typed) == null) {
                        DropdownMenuItem(text = { UserText(typed) }, onClick = { pickCity(typed) },
                            trailingIcon = { Text("Bu yeri kullan", fontSize = 11.sp, color = MColors.Ink500) })
                    }
                    provinces?.search(query).orEmpty().forEach { name ->
                        DropdownMenuItem(text = { RegionNameText(name) }, onClick = { pickCity(name) },
                            trailingIcon = { if (city == name) Icon(Icons.Rounded.Check, null, tint = MColors.BrandDeep) })
                    }
                }
            }
            val localizedCenter = appText("Merkez")
            OutlinedTextField(
                    colors = com.matchora.app.ui.components.premiumTextFieldColors(),
                    textStyle = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                    value = if (district == "Merkez") localizedCenter else district,
                    onValueChange = { district = if (it == localizedCenter) "Merkez" else it; gpsSelected = false },
                    label = { Text("İlçe / bölge") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
            MButton(if (city.isBlank()) "İl seç" else "$city için uygula", {
                val cleanCity = canonicalProvinceName(city, country)
                val rawDistrict = if (district.trim() == localizedCenter) "Merkez" else district
                val cleanDistrict = (if (country == HomeCountryCode) canonicalRegionDistrict(rawDistrict) else rawDistrict.trim().takeIf { it.isNotBlank() }) ?: "Merkez"
                if (adoptCountry) RegionCountryState.select(country)
                onSelectLocation(cleanCity, cleanDistrict, gpsSelected)
                onDismiss()
            }, icon = Icons.Rounded.Check, enabled = city.isNotBlank())
        }
    }
    locationError?.let { failure -> AlertDialog(onDismissRequest = { locationError = null },
        title = { Text("Konum erişimi") }, text = { Text(failure.message) },
        confirmButton = {
            if (failure.settingsAvailable) {
                TextButton(onClick = { locationError = null; failure.openRecoverySettings() }) { Text("Ayarları aç") }
            } else {
                TextButton(onClick = { locationError = null }) { Text("Tamam") }
            }
        },
        dismissButton = if (failure.settingsAvailable) {
            { TextButton(onClick = { locationError = null }) { Text("Elle seç") } }
        } else null) }
}
