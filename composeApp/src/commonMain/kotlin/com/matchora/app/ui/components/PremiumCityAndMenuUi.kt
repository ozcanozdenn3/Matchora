package com.matchora.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.matchora.app.state.LocalAppLanguage
import com.matchora.app.state.countryProvinces
import com.matchora.app.state.matchesTurkishPlace
import com.matchora.app.state.regionSearchKey
import com.matchora.app.ui.theme.MColors

/**
 * Kompakt ekran başlığı ve sağ kenar birincil aksiyon alanı; dikey kalabalığı azaltır.
 */
@Composable
fun MCompactHeroStrip(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    accent: Color = Color(0xFFFFB68F),
    trailingAction: (@Composable () -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MColors.Ink900,
        border = BorderStroke(1.dp, Color(0xFF283A52)),
        shadowElevation = 4.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF18263A), Color(0xFF0F1826))
                    )
                )
                .heightIn(min = 66.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.18f))
                    .clickable(enabled = false) {},
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFFD0DCEF),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (trailingAction != null) Box(Modifier.widthIn(max = 150.dp)) { trailingAction() }
        }
    }
}

/**
 * Koyu başlık şeridi içinde yüksek kontrastlı, okunaklı ve dikkat çekici premium aksiyon butonu.
 */
@Composable
fun MHeroActionButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isUtility: Boolean = false
) {
    val gradient = when {
        !enabled -> Brush.horizontalGradient(listOf(Color(0xFF253549), Color(0xFF1E2C3E)))
        isUtility -> Brush.horizontalGradient(listOf(Color(0xFF243750), Color(0xFF1B2B40)))
        else -> Brush.horizontalGradient(listOf(Color(0xFFFF6B2B), Color(0xFFE04812)))
    }
    val borderColor = when {
        !enabled -> Color(0xFF3A4E68)
        isUtility -> Color(0xFF4B6587)
        else -> Color(0xFFFFA076)
    }
    val badgeBg = when {
        isUtility -> Color(0xFFFFB68F).copy(alpha = 0.20f)
        else -> Color.White.copy(alpha = 0.22f)
    }
    val iconTint = when {
        !enabled -> Color(0xFFCBD5E1)
        isUtility -> Color(0xFFFFC29E)
        else -> Color.White
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(13.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = if (enabled && !isUtility) 5.dp else 2.dp,
        modifier = modifier.height(40.dp)
    ) {
        Row(
            modifier = Modifier
                .background(gradient)
                .padding(start = 8.dp, end = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = text,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
}

/**
 * Derli toplu 3 seçenekli il filtresi:
 * - Konuma göre (currentCity)
 * - İl seç (listeden seçilen özel il)
 * - Tüm iller
 */
@Composable
fun MCityFilterBar(
    currentCity: String,
    selectedCity: String?,
    useAllCities: Boolean,
    onSelectCurrentCity: () -> Unit,
    onSelectAllCities: () -> Unit,
    onOpenCityPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedIndex = when { useAllCities -> 2; selectedCity != null -> 1; else -> 0 }
    SegmentTrack(
        items = listOf(
            SegmentTrackItem(currentCity.ifBlank { "Konum" }, Icons.Rounded.NearMe, onClick = onSelectCurrentCity),
            SegmentTrackItem(selectedCity ?: "İl seç", trailingIcon = Icons.Rounded.KeyboardArrowDown, onClick = onOpenCityPicker),
            SegmentTrackItem("Tüm iller", Icons.Rounded.Public, onClick = onSelectAllCities)
        ),
        selectedIndex = selectedIndex,
        modifier = modifier
    )
}

private class SegmentTrackItem(
    val label: String,
    val icon: ImageVector? = null,
    val emoji: String? = null,
    val trailingIcon: ImageVector? = null,
    val onClick: () -> Unit
)

/** Tüm filtre şeritlerinin ortak görünümü: eşit bölmeler ve seçimin altında kayan koyu kapsül. */
@Composable
private fun SegmentTrack(
    items: List<SegmentTrackItem>,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    heightDp: Int = 40,
    fontSizeSp: Float = 12f
) {
    if (items.isEmpty()) return
    val shape = RoundedCornerShape(13.dp)
    BoxWithConstraints(
        modifier.fillMaxWidth().height(heightDp.dp).clip(shape).background(Color(0xFFF3F5F9))
            .border(1.dp, Color(0xFFE6EAF1), shape).padding(3.dp)
    ) {
        val segmentWidth = maxWidth / items.size
        if (selectedIndex in items.indices) {
            val offset by androidx.compose.animation.core.animateDpAsState(
                segmentWidth * selectedIndex,
                androidx.compose.animation.core.spring(dampingRatio = .85f, stiffness = 400f),
                label = "segment_track_capsule"
            )
            Box(
                Modifier.offset(x = offset).width(segmentWidth).fillMaxHeight()
                    .shadow(2.dp, RoundedCornerShape(10.dp))
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF1F2D42), MColors.Ink900)))
                    .border(1.dp, Color(0xFF40516A), RoundedCornerShape(10.dp))
            )
        }
        Row(Modifier.fillMaxSize()) {
            items.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                val contentColor by animateColorAsState(if (selected) Color.White else MColors.Ink600, tween(180), label = "segment_track_label")
                Row(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).clickable(onClick = item.onClick)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (item.emoji != null) {
                        Text(item.emoji, fontSize = fontSizeSp.sp)
                        Spacer(Modifier.width(4.dp))
                    } else if (item.icon != null) {
                        Icon(item.icon, null, Modifier.size(13.dp), tint = if (selected) Color(0xFFFFB37B) else MColors.Ink400)
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = item.label,
                        fontSize = fontSizeSp.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        color = contentColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (item.trailingIcon != null) {
                        Spacer(Modifier.width(2.dp))
                        Icon(item.trailingIcon, null, Modifier.size(15.dp), tint = contentColor)
                    }
                }
            }
        }
    }
}

/**
 * Tekil bir sekment veya filtre hapı seçeneği; `MSegmentPillBar` içinde tek tip görünüm sağlar.
 */
data class MSegmentPillOption<T>(
    val value: T,
    val label: String,
    val icon: ImageVector? = null,
    val emoji: String? = null,
    val weight: Float = 1f
)

/**
 * Ekranlar ve alt sayfalarda dağınık duran sekmentli seçicileri `MCityFilterBar` ile aynı çizgide birleştirir.
 */
@Composable
fun <T> MSegmentPillBar(
    options: List<MSegmentPillOption<T>>,
    selectedValue: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    pillHeightDp: Int = 35,
    fontSizeSp: Float = 11.5f,
    containerColor: Color = Color(0xFFF4F6F9),
    borderColor: Color = Color.Transparent
) {
    SegmentTrack(
        items = options.map { option -> SegmentTrackItem(option.label, option.icon, option.emoji, onClick = { onSelect(option.value) }) },
        selectedIndex = options.indexOfFirst { it.value == selectedValue },
        modifier = modifier,
        heightDp = pillHeightDp + 6,
        fontSizeSp = fontSizeSp.coerceAtLeast(12f)
    )
}

/**
 * Tesisler sekmesi için km yarıçapı ve il kapsamını `MCityFilterBar` çizgisinde sunan şık filtre çubuğu.
 */
@Composable
fun MRadiusFilterBar(
    currentCity: String,
    selectedRadiusKm: Int?,
    onSelectRadiusKm: (Int?) -> Unit,
    radiiKm: List<Int?> = listOf(5, 10, 25, 50, null),
    modifier: Modifier = Modifier
) {
    SegmentTrack(
        items = radiiKm.map { km ->
            SegmentTrackItem(if (km == null) "Tümü" else "$km km", if (km == null) Icons.Rounded.Public else null, onClick = { onSelectRadiusKm(km) })
        },
        selectedIndex = radiiKm.indexOf(selectedRadiusKm),
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CityFilterPickerSheet(
    selectedCity: String?,
    currentCity: String,
    title: String = "İl seç",
    subtitle: String = "Listeden seç veya adını yaz",
    availableCities: List<String> = emptyList(),
    onSelectCity: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val languageTag = LocalAppLanguage.current.tag
    // The list below the active places is the provinces of the country the user is in.
    val country by RegionCountryState.current.collectAsState()
    val countryName = remember(country, languageTag) { localizedCountryName(country, languageTag) }
    val provinces = remember(country) { countryProvinces(country) }
    val needle = regionSearchKey(query)
    fun List<String>.matching() = if (needle.isBlank()) this else filter { regionSearchKey(it).contains(needle) }
    val current = listOf(currentCity.trim()).filter { it.isNotBlank() }.matching()
    val featured = remember(availableCities, currentCity) {
        availableCities.map { it.trim() }.filter { it.isNotBlank() && !matchesTurkishPlace(it, currentCity) }
            .distinctBy { regionSearchKey(it) }.sortedBy { regionSearchKey(it) }
    }.matching()
    val national = remember(country, currentCity, availableCities, needle) {
        // Searching also finds a province by its other spellings ("Bavaria" for Bayern).
        (if (needle.isBlank()) provinces?.names.orEmpty().sortedBy { regionSearchKey(it) } else provinces?.search(query).orEmpty())
            .filter { city -> !matchesTurkishPlace(city, currentCity) && availableCities.none { matchesTurkishPlace(it, city) } }
    }
    val typed = query.trim()
    val offerTyped = typed.length >= 2 && provinces?.canonical(typed) == null &&
        (current + featured + national).none { regionSearchKey(it) == needle }
    val pick: (String) -> Unit = { onSelectCity(it); onDismiss() }

    ModalBottomSheet(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        tonalElevation = 0.dp,
        scrimColor = Color(0xFF0B1220).copy(alpha = 0.48f),
        dragHandle = { MPremiumSheetHandle() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFFF6F7FA),
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .imePadding()
                .padding(horizontal = 20.dp)
        ) {
            MSheetHeading(title = title, subtitle = subtitle, icon = Icons.Rounded.LocationCity, onDismiss = onDismiss)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                colors = premiumTextFieldColors(),
                textStyle = MaterialTheme.typography.bodyMedium,
                placeholder = { Text("Şehir veya bölge ara") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = if (query.isNotEmpty()) {
                    { IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, appText("Temizle")) } }
                } else null,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (offerTyped) item(key = "typed") {
                    CityPickerGroup(null) {
                        CityPickerRow(typed, "Bu yeri kullan", Icons.Rounded.Search, selected = false, showDivider = false) { pick(typed) }
                    }
                }
                if (current.isNotEmpty()) item(key = "current") {
                    CityPickerGroup("Konumun") {
                        CityPickerRow(current.first(), null, Icons.Rounded.NearMe,
                            selected = selectedCity != null && matchesTurkishPlace(selectedCity, current.first()), showDivider = false) { pick(current.first()) }
                    }
                }
                if (featured.isNotEmpty()) item(key = "featured") {
                    CityPickerGroup("İçerik olan yerler") {
                        featured.forEachIndexed { index, city ->
                            CityPickerRow(city, null, null, selected = selectedCity != null && matchesTurkishPlace(selectedCity, city),
                                showDivider = index < featured.lastIndex) { pick(city) }
                        }
                    }
                }
                if (national.isNotEmpty()) item(key = "national") {
                    CityPickerGroup("${com.matchora.app.state.countryFlag(country)} $countryName") {
                        national.forEachIndexed { index, city ->
                            CityPickerRow(city, null, null, selected = selectedCity != null && matchesTurkishPlace(selectedCity, city),
                                showDivider = index < national.lastIndex) { pick(city) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * A place name in a picker. Turkish provinces keep their catalog spelling ("Istanbul" in English);
 * any other name is shown as written, so a province called "Sal" is never read as a weekday.
 */
@Composable
internal fun RegionNameText(
    name: String,
    fontSize: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    color: Color = Color.Unspecified
) {
    if (countryProvinces(com.matchora.app.state.HomeCountryCode)?.canonical(name) != null) {
        Text(name, fontSize = fontSize, fontWeight = fontWeight, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    } else {
        UserText(name, fontSize = fontSize, fontWeight = fontWeight, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CityPickerGroup(label: String?, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label != null) Text(label, Modifier.padding(start = 4.dp), fontSize = 11.sp, letterSpacing = .6.sp,
            fontWeight = FontWeight.Bold, color = MColors.Ink500)
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Color.White,
            border = BorderStroke(1.dp, MColors.Line)) { Column(content = content) }
    }
}

@Composable
private fun CityPickerRow(name: String, detail: String?, icon: ImageVector?, selected: Boolean, showDivider: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (icon != null) Icon(icon, null, Modifier.size(17.dp), tint = MColors.BrandDeep)
            Column(Modifier.weight(1f)) {
                RegionNameText(name, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MColors.BrandDeep else MColors.Ink900)
                if (detail != null) Text(detail, fontSize = 11.sp, color = MColors.Ink500)
            }
            if (selected) Icon(Icons.Rounded.Check, appText("Seçili"), Modifier.size(18.dp), tint = MColors.BrandDeep)
        }
        if (showDivider) Box(Modifier.fillMaxWidth().padding(start = 14.dp).height(1.dp).background(MColors.LineSoft))
    }
}

enum class MPillTone { NEUTRAL, BRAND, DARK, DANGER }

@Composable
fun MPillActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tone: MPillTone = MPillTone.BRAND,
    enabled: Boolean = true,
    compact: Boolean = false
) {
    val container = when {
        !enabled -> Color(0xFFE2E8F0)
        tone == MPillTone.BRAND -> MColors.Brand
        tone == MPillTone.DARK -> MColors.Ink900
        tone == MPillTone.DANGER -> Color(0xFFFFF1F2)
        else -> Color(0xFFF8FAFC)
    }
    val border = when {
        !enabled -> Color(0xFFCBD5E1)
        tone == MPillTone.BRAND -> Color(0xFFFF8552)
        tone == MPillTone.DARK -> MColors.Ink900
        tone == MPillTone.DANGER -> Color(0xFFFECDD3)
        else -> Color(0xFFCBD5E1)
    }
    val fg = when {
        !enabled -> MColors.Ink600
        tone == MPillTone.BRAND -> Color.White
        tone == MPillTone.DARK -> Color.White
        tone == MPillTone.DANGER -> MColors.Rose
        else -> MColors.Ink900
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(if (compact) 11.dp else 13.dp),
        color = container,
        border = BorderStroke(1.dp, border),
        shadowElevation = if (enabled && (tone == MPillTone.BRAND || tone == MPillTone.DARK)) 2.dp else 0.dp,
        modifier = modifier.height(if (compact) 36.dp else 42.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (compact) 12.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(if (compact) 15.dp else 17.dp)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                fontSize = if (compact) 12.sp else 13.sp,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun MPremiumMenuRow(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    destructive: Boolean = false
) {
    val accent = if (destructive) MColors.Rose else MColors.Ink800
    val iconBg = if (destructive) Color(0xFFFFF1F2) else Color(0xFFF1F5F9)
    val iconTint = if (destructive) MColors.Rose else MColors.BrandDeep
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(13.dp),
        color = Color(0xFFF8FAFC),
        border = BorderStroke(1.dp, if (destructive) Color(0xFFFECDD3) else Color(0xFFE2E8F0)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(17.dp)
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = MColors.Ink500,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MColors.Ink400,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

