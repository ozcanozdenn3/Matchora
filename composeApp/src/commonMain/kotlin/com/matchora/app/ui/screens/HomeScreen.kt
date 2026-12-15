package com.matchora.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.matchora.app.domain.*
import com.matchora.app.state.*
import com.matchora.app.data.*
import com.matchora.app.ui.components.*
import com.matchora.app.ui.theme.MColors
import com.matchora.app.ui.theme.MGradients

// ═══════════════════════════════════════════════════════════════════════════════
// REDESIGNED EXECUTIVE HOME SCREEN (Farklı Kart Tipleri, Sıfır Metin Kalabalığı)
// 1) Canlı Radar & Branş Hub'ı (Keşif Kapsülü)
// 2) Hero Spotlight Match Card (Acil / Öne Çıkan Maç — Farklı Görsel Kimlik)
// 3) Sports Chemistry™ Taktiksel Kadro Kartı (Yapay Zeka Vitrini)
// 4) Bento Grid: Takım Challenge & Lig Sıralaması
// ═══════════════════════════════════════════════════════════════════════════════
// AĞ MODLARI (Strateji Belgesi Bölüm 14: Topluluk, Kampüs, Şirket ve Seyahat Modları)
// ═══════════════════════════════════════════════════════════════════════════════
enum class NetworkMode(val label: String, val icon: String, val badge: String) {
    CITY("Saha", "🏟️", "Şehir & Sahalar"),
    CAMPUS("Kampüs", "🎓", "Üniversite Ligleri"),
    COMPANY("Şirket", "🏢", "Kurumsal Wellness Ligi"),
    TRAVEL("Seyahat", "✈️", "Misafir Sporcu Pasaportu")
}

/** What the card under the sports radar shows: the user's own upcoming rosters when there are any, otherwise the feed's pick. */
internal data class HomeSpotlight(val events: List<SportEvent>, val mine: Boolean)

private val liveEventStatuses = setOf(EventStatus.PUBLISHED, EventStatus.FILLING, EventStatus.FULL, EventStatus.IN_PROGRESS)

/** The user is on the roster (or is its host) and the listing has not ended: the server's own idea of an active listing. */
internal fun SportEvent.isMineAndUpcoming(joinedEventIds: Set<String>, currentUserId: String, nowMillis: Long): Boolean {
    if (id !in joinedEventIds && hostId != currentUserId) return false
    if (status !in liveEventStatuses) return false
    val start = startsAtEpochMillis?.takeIf { it > 0 }
    return if (start != null) start + durationMin * 60_000L > nowMillis else (startsInMin ?: 1) + durationMin > 0
}

internal fun homeSpotlight(
    allEvents: List<SportEvent>,
    discoverable: List<SportEvent>,
    joinedEventIds: Set<String>,
    currentUserId: String,
    nowMillis: Long
): HomeSpotlight {
    val mine = allEvents
        .filter { it.isMineAndUpcoming(joinedEventIds, currentUserId, nowMillis) }
        .sortedWith(compareBy<SportEvent> { event ->
            event.startsAtEpochMillis?.takeIf { it > 0 } ?: (nowMillis + (event.startsInMin ?: 0) * 60_000L)
        }.thenBy { it.id })
    if (mine.isNotEmpty()) return HomeSpotlight(mine, true)
    return HomeSpotlight(listOfNotNull(discoverable.firstOrNull { it.emergency } ?: discoverable.firstOrNull()), false)
}

@Composable
fun HomeScreen(
    paddingValues: PaddingValues,
    events: List<SportEvent>,
    currentCity: String,
    onOpenLocation: () -> Unit,
    user: UserProfile,
    currentDistrict: String = user.area,
    currentPlayer: Player,
    players: List<Player> = DemoData.players,
    joinedEventIds: Set<String> = emptySet(),
    waitlistedEventIds: Set<String> = emptySet(),
    pendingRequestEventIds: Set<String> = emptySet(),
    onSelectEvent: (SportEvent) -> Unit,
    onOpenMap: () -> Unit,
    onOpenPlayNow: () -> Unit,
    onFindEventById: (String) -> Unit,
    onNetworkScopeChanged: (EventNetworkScope) -> Unit = {},
    onOpenEmergencyFill: () -> Unit,
    onOpenAutoSquad: (SportEvent?) -> Unit,
    onOpenTeamChallenge: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onOpenWallet: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenCommunities: () -> Unit = onOpenProfile
) {
    val repository = LocalBackendRepository.current
    val backendMode = repository?.enabled == true
    val requireAccount = LocalRequireAccount.current
    val featuresLocked = LocalFeaturesLocked.current
    val wire = if (repository != null) repository.snapshots.collectAsState().value else null
    val myTeamSummary = wire?.a("teams")?.firstOrNull { it.b("isMine") }
    val primarySport = user.skills.firstOrNull()?.sport?.name
    val localRanking = wire?.a("rankings")?.filter { it.s("sport") == primarySport && matchesTurkishPlace(it.s("city"), currentCity) }.orEmpty()
    val rankIndex = localRanking.indexOfFirst { it.s("userId") == repository?.userId }
    val myRanking = localRanking.getOrNull(rankIndex)
    val pendingOffers = wire?.a("challenges")?.count { it.s("status") == "PENDING" } ?: 0
    var selectedSportFilter by remember { mutableStateOf<Sport?>(null) }
    var activeNetworkMode by remember { mutableStateOf(NetworkMode.CITY) }
    var invitationId by remember { mutableStateOf("") }
    var invitationError by remember { mutableStateOf<String?>(null) }

    val joinedCommunityIds = wire?.ss("joinedCommunityIds").orEmpty().toSet()
    val joinedCommunities = wire?.a("communities").orEmpty().filter { it.s("id") in joinedCommunityIds }
    val campusMemberships = joinedCommunities.filter { it.s("type") == "CAMPUS" }
    val companyMemberships = joinedCommunities.filter { it.s("type") == "COMPANY" }
    val scopedEvents = remember(events, activeNetworkMode, user.campus, user.company, currentCity, backendMode) {
        events.filter { event ->
            event.status in setOf(EventStatus.PUBLISHED, EventStatus.FILLING, EventStatus.FULL) &&
            when (activeNetworkMode) {
                NetworkMode.CITY -> event.networkScope == EventNetworkScope.CITY && matchesTurkishPlace(event.city, currentCity)
                NetworkMode.CAMPUS -> event.networkScope == EventNetworkScope.CAMPUS && (backendMode || !user.campus.isNullOrBlank())
                NetworkMode.COMPANY -> event.networkScope == EventNetworkScope.COMPANY && (backendMode || !user.company.isNullOrBlank())
                NetworkMode.TRAVEL -> event.networkScope == EventNetworkScope.TRAVEL
            }
        }
    }
    val networkBadge = when (activeNetworkMode) {
        NetworkMode.CITY -> "$currentCity · spor buluşmaları"
        NetworkMode.CAMPUS -> if (backendMode) {
            campusMemberships.singleOrNull()?.s("name")?.let { "$it Kampüs Ligi" }
                ?: if (campusMemberships.isEmpty()) "Kampüs üyeliği gerekli" else "Kampüs ağların"
        } else user.campus?.let { "$it Kampüs Ligi" } ?: "Kampüs profili ekle"
        NetworkMode.COMPANY -> if (backendMode) {
            companyMemberships.singleOrNull()?.s("name")?.let { "$it Ağı" }
                ?: if (companyMemberships.isEmpty()) "Şirket üyeliği gerekli" else "Şirket ağların"
        } else user.company?.let { "$it Ağı" } ?: "Şirket profili ekle"
        NetworkMode.TRAVEL -> "Seyahat etkinlikleri"
    }
    val missingNetworkProfile = when (activeNetworkMode) {
        NetworkMode.CAMPUS -> if (backendMode) campusMemberships.isEmpty() else user.campus.isNullOrBlank()
        NetworkMode.COMPANY -> if (backendMode) companyMemberships.isEmpty() else user.company.isNullOrBlank()
        else -> false
    }
    val filteredEvents = remember(scopedEvents, selectedSportFilter) {
        scopedEvents.filter { event ->
            selectedSportFilter == null || event.sport == selectedSportFilter
        }
    }
    val noMatchAfterFiltering = scopedEvents.isNotEmpty() && filteredEvents.isEmpty()
    // Under the radar: the rosters the user is in, soonest first; with none, the feed's urgent call or first listing.
    // It reads every loaded event, not only the filtered ones, so a roster in another city or sport never disappears from here.
    val spotlight = remember(events, filteredEvents, joinedEventIds) {
        homeSpotlight(events, filteredEvents, joinedEventIds, DemoData.ME, kotlinx.datetime.Clock.System.now().toEpochMilliseconds())
    }
    var spotlightPage by remember(spotlight.events.map { it.id }) { mutableIntStateOf(0) }
    val spotlightIndex = spotlightPage.coerceIn(0, (spotlight.events.size - 1).coerceAtLeast(0))
    val activeMatch = spotlight.events.getOrNull(spotlightIndex)
    val mineAccent = MColors.Mint
    val listState = rememberLazyListState()
    val scrollToTopTrigger = LocalScrollToTopTrigger.current
    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) {
            listState.animateScrollToItem(0)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = paddingValues.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 10.dp,
                bottom = paddingValues.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ═══════════════════════════════════════════════════════════════════
            // 0. AĞ KAPSAMI SEÇİCİ (Saha · Kampüs · Şirket · Seyahat)
            // ═══════════════════════════════════════════════════════════════════
            item {
                NetworkScopeIsland(activeNetworkMode, { activeNetworkMode = it; onNetworkScopeChanged(EventNetworkScope.valueOf(it.name)) })
            }

            // ═══════════════════════════════════════════════════════════════════
            // KART TİPİ 1: 📍 CANLI SPOR RADARI & BRANŞ KAPSÜLÜ
            // ═══════════════════════════════════════════════════════════════════
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFC4D8D2)),
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.background(Brush.linearGradient(listOf(Color(0xFFFEFFFC), Color(0xFFE3EFEA))))
                        .drawBehind {
                            val origin = Offset(size.width - 18.dp.toPx(), 30.dp.toPx())
                            listOf(24.dp, 42.dp, 60.dp).forEach { radius ->
                                drawCircle(Color(0xFF376B60).copy(alpha = .08f), radius.toPx(), origin, style = Stroke(.8.dp.toPx()))
                            }
                            drawLine(Color(0xFFB79154), Offset(14.dp.toPx(), 1.dp.toPx()), Offset(size.width - 14.dp.toPx(), 1.dp.toPx()), 2.dp.toPx())
                        }.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .shadow(6.dp, RoundedCornerShape(13.dp), ambientColor = Color(0x360B1220), spotColor = Color(0x480B1220))
                                    .background(Brush.linearGradient(listOf(Color(0xFF285B58), MColors.Ink900)), RoundedCornerShape(13.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Radar, null, tint = Color(0xFFADE6D3), modifier = Modifier.size(22.dp))
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(androidx.compose.ui.text.buildAnnotatedString {
                                    pushStyle(androidx.compose.ui.text.SpanStyle(color = Color(0xFF163D35), fontWeight = FontWeight.ExtraBold))
                                    append("Spor ")
                                    pop()
                                    pushStyle(androidx.compose.ui.text.SpanStyle(color = Color(0xFF8A6534), fontWeight = FontWeight.ExtraBold))
                                    append("radarı")
                                    pop()
                                }, style = MaterialTheme.typography.titleLarge)
                                Text(networkBadge, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = Color(0xFF597168), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Surface(
                                onClick = onOpenMap,
                                shape = RoundedCornerShape(11.dp),
                                color = Color.White,
                                shadowElevation = 1.dp,
                                border = BorderStroke(1.dp, Color(0xFFD2E2DB))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(Modifier.size(6.dp).background(MColors.Mint, CircleShape))
                                    Text(
                                        text = "${activeNetworkMode.label} · ${filteredEvents.size} oyun",
                                        color = Color(0xFF213E38),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Mini Radar Harita Vitrini
                        LiveMiniRadarView(
                            events = filteredEvents,
                            currentCity = currentCity,
                            currentDistrict = currentDistrict,
                            scopeLabel = activeNetworkMode.label,
                            joinedEventIds = joinedEventIds,
                            onOpenMap = onOpenMap
                        )

                        Spacer(Modifier.height(14.dp))
                        Box(Modifier.fillMaxWidth()) {
                            fun submitLookup() {
                                requireAccount {
                                    val pasted = invitationId.trim()
                                    val id = eventInvitationId(pasted, preview = true) ?: pasted.removePrefix("#").takeIf { it.isNotBlank() && !it.startsWith("matchora://") }
                                    if (id == null) invitationError = "Geçerli bir ilan, turnuva, kulüp veya tesis ID’si gir."
                                    // A link keeps its type and invitation code, so it is handed over whole.
                                    else { invitationError = null; onFindEventById(if (pasted.startsWith("matchora://")) pasted else id) }
                                }
                            }
                            OutlinedTextField(
                                value = invitationId,
                                onValueChange = { requireAccount { invitationId = it.take(200); invitationError = null } },
                                readOnly = featuresLocked,
                                label = { Text("ID ile bul") },
                                placeholder = { Text("İlan, turnuva, kulüp veya tesis ID’si") },
                                leadingIcon = { Icon(Icons.Rounded.Tag, null, tint = Color(0xFF203B35)) },
                                trailingIcon = { IconButton(onClick = ::submitLookup, enabled = !featuresLocked && invitationId.isNotBlank()) { Icon(Icons.Rounded.Search, "İlan veya turnuvayı bul") } },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { if (!featuresLocked && invitationId.isNotBlank()) submitLookup() }),
                                singleLine = true, isError = invitationError != null,
                                shape = RoundedCornerShape(14.dp), colors = premiumTextFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (featuresLocked) {
                                Box(
                                    Modifier
                                        .matchParentSize()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { requireAccount {} }
                                )
                            }
                        }
                        invitationError?.let { Text(it, color = MColors.Rose, style = MaterialTheme.typography.bodySmall) }
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                onClick = onOpenLocation,
                                shape = RoundedCornerShape(13.dp),
                                color = Color(0xFFF8FAFC),
                                shadowElevation = 1.dp,
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier.height(52.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.LocationOn, null, tint = Color(0xFF203B35), modifier = Modifier.size(16.dp))
                                    Text(currentCity, color = MColors.Ink900, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                            SportPickerField(selectedSportFilter, { selectedSportFilter = it }, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            val emptyStateCard: @Composable () -> Unit = {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, MColors.Line),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                when {
                                    missingNetworkProfile -> if (backendMode) "Ağ üyeliği gerekli" else "Ağ profilini tamamla"
                                    noMatchAfterFiltering -> "Filtreyle eşleşen yok"
                                    else -> "Bu ağda henüz karşılaşma yok"
                                },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MColors.Ink900
                            )
                            Text(
                                when {
                                    missingNetworkProfile -> if (backendMode) "Kampüs ve şirket maçları yalnızca ilgili topluluğun onaylı üyelerine açılır."
                                        else "Kampüs veya şirket bilgini pasaportuna ekleyince sana uygun ilanları gösteririz."
                                    noMatchAfterFiltering -> "Filtreleri temizle veya başka bir branş seç."
                                    else -> "Başka bir kapsam seçebilir veya yeni ilan açabilirsin."
                                },
                                fontSize = 11.sp,
                                color = MColors.Ink500
                            )
                            Spacer(Modifier.height(4.dp))
                            MPillActionButton(
                                text = when {
                                    missingNetworkProfile -> if (backendMode) "Toplulukları keşfet" else "Pasaportu tamamla"
                                    noMatchAfterFiltering -> "Filtreleri temizle"
                                    else -> "İlan oluştur"
                                },
                                icon = when {
                                    missingNetworkProfile -> Icons.Rounded.Groups
                                    noMatchAfterFiltering -> Icons.Rounded.FilterAltOff
                                    else -> Icons.Rounded.AddCircleOutline
                                },
                                tone = MPillTone.BRAND,
                                onClick = when {
                                    missingNetworkProfile -> if (backendMode) onOpenCommunities else onOpenProfile
                                    noMatchAfterFiltering -> {
                                        {
                                            selectedSportFilter = null
                                        }
                                    }
                                    else -> onOpenPlayNow
                                }
                            )
                        }
                    }
            }
            // With a roster of their own the user sees it first; the "nothing here" card moves below it.
            if (filteredEvents.isEmpty() && !spotlight.mine) item { emptyStateCard() }

            // ═══════════════════════════════════════════════════════════════════
            // KART TİPİ 2: ⚡ SPOTLIGHT HERO MAÇ KARTI (TAMAMEN FARKLI TASARIM)
            // ═══════════════════════════════════════════════════════════════════
            if (activeMatch != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, if (spotlight.mine) mineAccent.copy(alpha = 0.55f) else if (activeMatch.emergency) Color(0xFFFF4D00).copy(alpha = 0.35f) else Color(0x18000000)),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectEvent(activeMatch) }
                    ) {
                        Column(
                            modifier = Modifier.feedCardFinish(if (spotlight.mine) MColors.MintTint else Color(0xFFFFF5EA), if (spotlight.mine) mineAccent else if (activeMatch.emergency) MColors.BrandDeep else MColors.Sky, 2)
                        ) {
                            // Üst Vurgu Çubuğu
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.5.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            if (spotlight.mine) listOf(mineAccent, mineAccent.copy(alpha = 0.55f))
                                            else listOf(MColors.Brand, Color(0xFFF97316), Color(0xFFFBBF24))
                                        )
                                    )
                            )

                            Column(modifier = Modifier.padding(14.dp)) {
                                // Several rosters: page through them; each page is tappable like the card itself.
                                if (spotlight.mine && spotlight.events.size > 1) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { spotlightPage = (spotlightIndex - 1 + spotlight.events.size) % spotlight.events.size }, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.ChevronLeft, "Önceki etkinlik") }
                                        Text("${spotlightIndex + 1}/${spotlight.events.size}", style = MaterialTheme.typography.labelSmall, color = MColors.Ink500)
                                        IconButton(onClick = { spotlightPage = (spotlightIndex + 1) % spotlight.events.size }, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.ChevronRight, "Sonraki etkinlik") }
                                    }
                                }
                                // Rozetler ve Zaman
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (spotlight.mine) {
                                            MBadge(if (activeMatch.hostId == DemoData.ME) "İlanın" else "Katıldın", MColors.Mint, MColors.MintTint)
                                        } else if (activeMatch.emergency) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = Color(0xFFFFF1EA),
                                                shadowElevation = 3.dp,
                                                border = BorderStroke(0.8.dp, Color(0xFFFF4D00).copy(alpha = 0.4f)),
                                                modifier = Modifier.shadow(4.dp, RoundedCornerShape(8.dp), ambientColor = Color(0x280B1220), spotColor = Color(0x380B1220))
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Box(Modifier.size(5.dp).background(Color(0xFFEF4444), CircleShape))
                                                    Text(
                                                        text = "ACİL · OYUNCU ARANIYOR",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = MColors.BrandDeep,
                                                        letterSpacing = 0.4.sp
                                                    )
                                                }
                                            }
                                        } else if (activeMatch.score.reasons.isNotEmpty()) {
                                            MChemistryBadge(percent = activeMatch.score.total, label = "Uyum")
                                        } else {
                                            Text("Yeni ilan", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MColors.Ink500)
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color.White,
                                        shadowElevation = 3.dp,
                                        border = BorderStroke(0.8.dp, Color(0xFFE2E8F0)),
                                        modifier = Modifier.shadow(4.dp, RoundedCornerShape(8.dp), ambientColor = Color(0x260B1220), spotColor = Color(0x360B1220))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Rounded.Schedule, null, tint = MColors.Ink600, modifier = Modifier.size(11.dp))
                                            Text(
                                                text = "${activeMatch.day} · ${activeMatch.time}",
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MColors.Ink800,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                // Maç Başlığı & Tesis
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .shadow(6.dp, RoundedCornerShape(13.dp), ambientColor = Color(0x300B1220), spotColor = Color(0x420B1220))
                                            .background(
                                                Brush.linearGradient(listOf(Color(0xFFFFE8CC), Color(0xFFF5CFAD))),
                                                RoundedCornerShape(13.dp)
                                            )
                                            .border(1.dp, Color(0xFFFF4D00).copy(alpha = 0.18f), RoundedCornerShape(13.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(activeMatch.sport.emoji, fontSize = 22.sp)
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = activeMatch.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MColors.Ink900,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f, fill = false)
                                            ) {
                                                Icon(Icons.Rounded.LocationOn, null, tint = MColors.BrandDeep, modifier = Modifier.size(12.dp))
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text(
                                                    text = "${activeMatch.venue}${activeMatch.distanceKm?.let { " · $it km" }.orEmpty()}",
                                                    fontSize = 11.sp,
                                                    color = MColors.Ink600,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color.White,
                                                shadowElevation = 3.dp,
                                                border = BorderStroke(0.8.dp, Color(0xFFE2E8F0)),
                                                modifier = Modifier.shadow(4.dp, RoundedCornerShape(6.dp), ambientColor = Color(0x240B1220), spotColor = Color(0x340B1220))
                                            ) {
                                                Text(
                                                    text = if (activeMatch.pricePerPersonTry == 0) "Ücretsiz" else "₺${activeMatch.pricePerPersonTry}",
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MColors.Ink800,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                HorizontalDivider(color = Color(0xFFEEDAC9), thickness = 1.dp)
                                Spacer(modifier = Modifier.height(9.dp))

                                // Alt Aksiyon: Boş Yerler & Katıl Butonu
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MColors.MintTint,
                                        shadowElevation = 3.dp,
                                        border = BorderStroke(0.8.dp, MColors.Mint.copy(alpha = 0.35f)),
                                        modifier = Modifier.shadow(4.dp, RoundedCornerShape(8.dp), ambientColor = Color(0x260B1220), spotColor = Color(0x360B1220))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(MColors.Mint)
                                            )
                                            Text(
                                                text = if (activeMatch.isFull) "Kontenjan Dolu" else "Son ${activeMatch.freeSpots} Boş Kontenjan",
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFF047857)
                                            )
                                        }
                                    }

                                    val heroActionLabel = when {
                                        activeMatch.hostId == DemoData.ME -> "İlanını Yönet"
                                        activeMatch.status == EventStatus.CANCELLED -> "İptal Edildi"
                                        activeMatch.status == EventStatus.COMPLETED || activeMatch.status == EventStatus.VERIFIED -> "Sonucu Gör"
                                        activeMatch.status == EventStatus.IN_PROGRESS -> "Canlı · Detay"
                                        activeMatch.id in joinedEventIds -> "Katıldın"
                                        activeMatch.id in pendingRequestEventIds -> "Başvurun Bekliyor"
                                        activeMatch.id in waitlistedEventIds -> "Yedek Listedesin"
                                        activeMatch.isFull -> "Yedek Liste"
                                        activeMatch.approvalRequired -> "Kadroya Başvur"
                                        else -> "Kadroya Katıl"
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MColors.Brand,
                                        shadowElevation = 6.dp,
                                        modifier = Modifier
                                            .shadow(7.dp, RoundedCornerShape(10.dp), ambientColor = Color(0x360B1220), spotColor = Color(0x480B1220))
                                            .clickable { onSelectEvent(activeMatch) }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .background(Brush.horizontalGradient(listOf(Color(0xFFB33D15), Color(0xFFE76C32))))
                                                .padding(horizontal = 14.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(heroActionLabel, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Color.White, modifier = Modifier.size(12.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (filteredEvents.isEmpty() && spotlight.mine) item { emptyStateCard() }

            // ═══════════════════════════════════════════════════════════════════
            // ═══════════════════════════════════════════════════════════════════
            // KART TİPİ 4: 🏆 BENTO GRID (TAKIM CHALLENGE & LİDERLİK)
            // ═══════════════════════════════════════════════════════════════════
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Sol Bento: Takım Challenge
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF192B35),
                        border = BorderStroke(1.dp, Brush.linearGradient(listOf(Color(0xFF4C5960), MColors.Brand.copy(alpha = 0.35f), Color(0xFF4C5960)))),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .weight(1f).fillMaxHeight()
                            .clickable(onClick = onOpenTeamChallenge)
                    ) {
                        Column(
                            modifier = Modifier
                                .feedCardFinish(Color(0xFF192B35), Color(0xFFFFAF77), 1, dark = true)
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f).padding(end = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .background(Brush.linearGradient(listOf(Color(0xFF1E293B), Color(0xFF0F172A))), RoundedCornerShape(7.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Shield,
                                            contentDescription = null,
                                            tint = Color(0xFFFFB68F),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = "CHALLENGE",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.4.sp,
                                        color = Color(0xFFF4F7F8),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier
                                        .background(Color(0xFF253F3B), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 5.dp, vertical = 2.dp)
                                ) {
                                    Box(Modifier.size(5.dp).background(MColors.Mint, CircleShape))
                                    Text(
                                        if (backendMode && myTeamSummary == null) "KEŞFET" else "AKTİF",
                                        fontSize = 7.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF9EDDC8),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = if (backendMode) myTeamSummary?.s("name") ?: "Takımını oluştur" else "Kadıköy Utd",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFF4F7F8),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (backendMode) myTeamSummary?.let { "${it.i("rating")} MMR" } ?: "Takım ağı" else "1.640 MMR",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFFBE91),
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text("•", fontSize = 10.sp, color = MColors.Ink300)
                                Text(
                                    text = if (backendMode) "$pendingOffers Açık Teklif" else "1 Açık Teklif",
                                    fontSize = 10.5.sp,
                                    color = Color(0xFFBCCBD2),
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = Color(0xFF34424B),
                                shadowElevation = 5.dp,
                                border = BorderStroke(0.8.dp, MColors.Brand.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .shadow(
                                        elevation = 6.dp,
                                        shape = RoundedCornerShape(9.dp),
                                        ambientColor = Color(0x55000000),
                                        spotColor = Color(0x77000000)
                                    )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Rakip Bul",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFFFBE91),
                                        maxLines = 1,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = Color(0xFFFFBE91),
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Sağ Bento: Lig Sıralaması
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, Brush.linearGradient(listOf(Color(0xFFE4D4B6), Color(0xFFD97706).copy(alpha = 0.35f), Color(0xFFE4D4B6)))),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .weight(1f).fillMaxHeight()
                            .clickable(onClick = onOpenLeaderboard)
                    ) {
                        Column(
                            modifier = Modifier
                                .feedCardFinish(Color(0xFFF8EDDA), Color(0xFFAC7E3D), 0)
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f).padding(end = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .shadow(4.dp, RoundedCornerShape(7.dp), ambientColor = Color(0x280B1220), spotColor = Color(0x380B1220))
                                            .background(Brush.linearGradient(listOf(Color(0xFFD97706), Color(0xFFB45309))), RoundedCornerShape(7.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.EmojiEvents,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = "SIRALAMA",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.4.sp,
                                        color = Color(0xFF493A27),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFFFF7ED),
                                    shadowElevation = 3.dp,
                                    border = BorderStroke(0.5.dp, Color(0xFFF59E0B).copy(alpha = 0.4f)),
                                    modifier = Modifier.shadow(4.dp, RoundedCornerShape(6.dp), ambientColor = Color(0x240B1220), spotColor = Color(0x340B1220))
                                ) {
                                    Text(
                                        text = if (backendMode) if (rankIndex >= 0) "${rankIndex + 1}. Sıra" else "Yeni" else "3. Sıra",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFFB45309),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = if (backendMode) "$currentCity Ligi" else "Kadıköy Ligi",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF493A27),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (backendMode) user.skills.firstOrNull()?.let { "${it.rating} MMR" } ?: "— MMR" else "1.820 MMR",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF795B30),
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text("•", fontSize = 10.sp, color = MColors.Ink300)
                                Text(
                                    text = if (backendMode) "${myRanking?.i("delta") ?: 0} Puan" else "+18 Puan",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MColors.Mint,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = Color(0xFF2D302F),
                                shadowElevation = 5.dp,
                                border = BorderStroke(0.8.dp, Color(0xFF41443C)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .shadow(
                                        elevation = 6.dp,
                                        shape = RoundedCornerShape(9.dp),
                                        ambientColor = Color(0x360B1220),
                                        spotColor = Color(0x480B1220)
                                    )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Tabloyu Gör",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFFFD99B),
                                        maxLines = 1,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = Color(0xFFFFD99B),
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ═══════════════════════════════════════════════════════════════════
            // KART TİPİ 5: 🛡️ NO-SHOW & GÜVENCE ŞERİDİ
            // ═══════════════════════════════════════════════════════════════════
            // ═══════════════════════════════════════════════════════════════════
            // BÖLGENDEKİ TÜM KARŞILAŞMALAR LİSTESİ (Akışta atlanan maç kalmaz!)
            // ═══════════════════════════════════════════════════════════════════
            val remainingEvents = filteredEvents.filter { it.id != activeMatch?.id }
            if (remainingEvents.isNotEmpty()) {
                item {
                    CompactEventDirectory(
                        events = remainingEvents,
                        city = currentCity,
                        selectedSport = selectedSportFilter,
                        joinedEventIds = joinedEventIds,
                        waitlistedEventIds = waitlistedEventIds,
                        pendingRequestEventIds = pendingRequestEventIds,
                        onSelectEvent = onSelectEvent
                    )
                }
            }

            if (backendMode) item { BackendMoreEventsButton() }

            item {
                Spacer(modifier = Modifier.height(80.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartMatchSheet(
    activeFilterKey: String?,
    onSelectFilter: (String?) -> Unit,
    matchingCount: Int,
    bestMatch: SportEvent?,
    onDismiss: () -> Unit,
    onJoinBestMatch: () -> Unit
) {
    val filterOptions = listOf(
        null to "Tüm Uygun Oyunlar",
        "FOOTBALL_TONIGHT" to "Bu akşam",
        "WEEKEND_RACKET" to "Hafta sonu",
        "URGENT_FILL" to "Acil oyuncu",
        "TEAM_MATCH" to "Takım maçı"
    )
    val selectedOption = filterOptions.firstOrNull { it.first == activeFilterKey } ?: filterOptions.first()

    ModalBottomSheet(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        tonalElevation = 0.dp,
        scrimColor = Color(0xFF0B1220).copy(alpha = .48f),
        onDismissRequest = onDismiss,
        containerColor = Color(0xFFF5F6F8),
        dragHandle = { MPremiumSheetHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MSheetHeading(
                title = "Akıllı Eşleşme",
                subtitle = "$matchingCount uygun oyun bulundu",
                icon = Icons.Rounded.Radar,
                onDismiss = onDismiss
            )

            MCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MFloatingDropdownBox(
                        label = "Eşleşme Tercihi",
                        selectedValue = selectedOption,
                        options = filterOptions,
                        optionLabel = { it.second },
                        onSelect = { onSelectFilter(it.first) },
                        icon = Icons.Rounded.Radar
                    )

                // En Uygun Eşleşme Yüzen Kartı
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 2.dp)
                        .shadow(
                            elevation = 8.dp,
                            shape = RoundedCornerShape(16.dp),
                            ambientColor = Color(0x2E0B1220),
                            spotColor = Color(0x400B1220)
                        )
                        .clickable(enabled = bestMatch != null) { onJoinBestMatch() }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(13.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .shadow(5.dp, RoundedCornerShape(11.dp), ambientColor = Color(0x2C0B1220), spotColor = Color(0x3E0B1220))
                                        .background(
                                            Brush.linearGradient(listOf(Color(0xFF283548), MColors.Ink900)),
                                            RoundedCornerShape(11.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = bestMatch?.sport?.emoji ?: "✨",
                                        fontSize = 18.sp
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = bestMatch?.title ?: "Uygun maç bulunamadı",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MColors.Ink900,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (bestMatch != null) {
                                            "${bestMatch.day} · ${bestMatch.time} · ${bestMatch.venue}"
                                        } else {
                                            "Eşleşme tercihini değiştirerek yeni oyunları görebilirsin"
                                        },
                                        fontSize = 11.sp,
                                        color = MColors.Ink500,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (bestMatch != null) {
                                MChemistryBadge(percent = bestMatch.score.total, label = "Uyum")
                            }
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9), thickness = 1.dp)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (activeFilterKey != null) {
                                Surface(
                                    onClick = { onSelectFilter(null) },
                                    shape = RoundedCornerShape(9.dp),
                                    color = Color(0xFFF8FAFC),
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                    shadowElevation = 2.dp
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Rounded.Close, null, tint = MColors.Ink600, modifier = Modifier.size(13.dp))
                                        Text("Sıfırla", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MColors.Ink700)
                                    }
                                }
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (matchingCount > 0) MColors.Mint else MColors.Amber)
                                    )
                                    Text(
                                        text = "$matchingCount uygun oyun",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MColors.Ink600
                                    )
                                }
                            }

                            Surface(
                                onClick = {
                                    if (bestMatch != null) onJoinBestMatch() else onDismiss()
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (bestMatch != null) MColors.BrandDeep else MColors.Ink900,
                                shadowElevation = 4.dp
                            ) {
                                Row(
                                    modifier = Modifier
                                        .background(
                                            if (bestMatch != null) {
                                                Brush.linearGradient(listOf(Color(0xFFDF5E28), Color(0xFFB13D15)))
                                            } else {
                                                Brush.linearGradient(listOf(Color(0xFF283548), MColors.Ink900))
                                            }
                                        )
                                        .padding(horizontal = 13.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = if (bestMatch != null) "Katıl" else "Tamam",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// RADAR MİNİ HARİTA VİTRİNİ (Gerçek Apple Maps Görünümü)
// Kullanıcı dokunduğunda doğrudan interaktif geniş Harita sekmesine yönlendirir
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
private fun LiveMiniRadarView(
    events: List<SportEvent>,
    currentCity: String,
    currentDistrict: String,
    scopeLabel: String,
    joinedEventIds: Set<String> = emptySet(),
    onOpenMap: () -> Unit
) {
    val backendMode = LocalBackendRepository.current?.enabled == true
    val regionCenter = rememberRegionCenter(currentCity, currentDistrict)
    val deviceLocation by DeviceLocationState.current.collectAsState()
    val selectedRegionLocation = deviceLocation?.takeIf {
        it.matchesSelectedRegion(currentCity, currentDistrict)
    }
    val previewPins = remember(events, backendMode, joinedEventIds) {
        events.filterNot { it.area.contains("online", ignoreCase = true) }
            .sortedByDescending { it.hostId == DemoData.ME || it.id in joinedEventIds }
            .take(6)
            .mapNotNull { event ->
                val location = event.mapLocation?.let { it.latitude to it.longitude } ?: if (backendMode) return@mapNotNull null else demoCoordinatesForArea(event.area)
                MapPinData(
                    id = event.id,
                    title = event.title,
                    subtitle = if (event.freeSpots > 0) "${event.freeSpots} boş · ${event.time}" else "Dolu · ${event.time}",
                    latitude = location.first,
                    longitude = location.second,
                    sportEmoji = event.sport.emoji,
                    joined = event.hostId == DemoData.ME || event.id in joinedEventIds
                )
            }
    }
    val mapCenter = previewPins.firstOrNull()
    val selectedCenter = selectedRegionLocation ?: regionCenter

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(154.dp)
            .padding(vertical = 2.dp)
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(16.dp),
                ambientColor = Color(0x320B1220),
                spotColor = Color(0x440B1220)
            )
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, Color(0x22000000), RoundedCornerShape(16.dp))
    ) {
        // Gerçek Harita Katmanı (Harita sekmesindeki gerçek Apple Maps görünümü)
        val fallbackCityCenter = cityMapCenter(currentCity)
        NativeMapView(
            modifier = Modifier.fillMaxSize(),
            latitude = selectedCenter?.latitude ?: if (matchesTurkishPlace(currentCity, "İstanbul")) mapCenter?.latitude ?: fallbackCityCenter.latitude else fallbackCityCenter.latitude,
            longitude = selectedCenter?.longitude ?: if (matchesTurkishPlace(currentCity, "İstanbul")) mapCenter?.longitude ?: fallbackCityCenter.longitude else fallbackCityCenter.longitude,
            zoomMeters = if (selectedCenter != null) 4200.0
                else if (!matchesTurkishPlace(currentCity, "İstanbul")) 24000.0
                else if (currentDistrict.isBlank() || currentDistrict == "Merkez") 60000.0 else 4200.0,
            pins = previewPins,
            selectedPinId = null,
            onPinSelected = { onOpenMap() },
            interactive = false
        )

        // Şeffaf dokunma katmanı — tıklandığı an geniş harita bölümüne yönlendirir
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
                .clickable(onClick = onOpenMap)
        )
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// AÇILIR KART: BÖLGESEL KARŞILAŞMA AKORDEONU (Expandable Match Card)
// Sayfayı doldurup taşırmayan, kompakt başlayıp tıklandıkça açılan lüks kart
private fun demoCoordinatesForArea(area: String): Pair<Double, Double> = when {
    area.contains("Maslak", ignoreCase = true) -> 41.1118 to 29.0225
    area.contains("Çankaya", ignoreCase = true) -> 39.9120 to 32.8597
    area.contains("Kalamış", ignoreCase = true) || area.contains("Fenerbahçe", ignoreCase = true) -> 40.9748 to 29.0430
    area.contains("Caddebostan", ignoreCase = true) -> 40.9628 to 29.0640
    area.contains("Suadiye", ignoreCase = true) -> 40.9584 to 29.0831
    area.contains("Bostancı", ignoreCase = true) -> 40.9514 to 29.0962
    area.contains("Acıbadem", ignoreCase = true) -> 40.9944 to 29.0480
    area.contains("Fikirtepe", ignoreCase = true) -> 40.9897 to 29.0471
    else -> 40.9840 to 29.0260
}

@Composable
private fun CompactEventDirectory(
    events: List<SportEvent>,
    city: String,
    selectedSport: Sport?,
    joinedEventIds: Set<String> = emptySet(),
    waitlistedEventIds: Set<String> = emptySet(),
    pendingRequestEventIds: Set<String> = emptySet(),
    onSelectEvent: (SportEvent) -> Unit
) {
    var page by remember(city, selectedSport, events.map { it.id }) { mutableIntStateOf(0) }
    // The listing shown for each sport is the first of its group, so the user's own rosters go first and their badge is seen.
    val groups = events.sortedByDescending { it.hostId == DemoData.ME || it.id in joinedEventIds }.groupBy { it.sport }.entries.toList()
    val pageCount = ((groups.size + 2) / 3).coerceAtLeast(1)
    val currentPage = page.coerceIn(0, pageCount - 1)
    MCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Spor buluşmaları", style = MaterialTheme.typography.titleLarge, color = MColors.Ink900)
                    Text("$city · ${events.size} etkinlik · ${groups.size} branş", style = MaterialTheme.typography.bodySmall, color = MColors.Ink500)
                }
                MBadge("${currentPage + 1} / $pageCount", MColors.BrandDeep, MColors.BrandTint)
            }
            groups.drop(currentPage * 3).take(3).forEach { (sport, matches) ->
                var matchPage by remember(city, sport, matches.map { it.id }) { mutableIntStateOf(0) }
                val match = matches[matchPage.coerceIn(0, matches.lastIndex)]
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${sport.emoji} ${sport.label}", style = MaterialTheme.typography.titleSmall, color = MColors.Ink800, modifier = Modifier.weight(1f))
                        if (matches.size > 1) {
                            IconButton(onClick = { matchPage = (matchPage - 1 + matches.size) % matches.size }, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.ChevronLeft, "Önceki etkinlik") }
                            Text("${matchPage + 1}/${matches.size}", style = MaterialTheme.typography.labelSmall, color = MColors.Ink500)
                            IconButton(onClick = { matchPage = (matchPage + 1) % matches.size }, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.ChevronRight, "Sonraki etkinlik") }
                        }
                    }
                    Surface(
                        onClick = { onSelectEvent(match) },
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        shadowElevation = 7.dp,
                        border = BorderStroke(1.dp, Color(0xFFE4E9F2)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 3.dp, vertical = 3.dp)
                            .shadow(
                                elevation = 10.dp,
                                shape = RoundedCornerShape(16.dp),
                                ambientColor = Color(0x360B1220),
                                spotColor = Color(0x4A0B1220)
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFFAFBFD))))
                                .premiumSurface()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .width(52.dp)
                                    .shadow(4.dp, RoundedCornerShape(12.dp), ambientColor = Color(0x280B1220), spotColor = Color(0x360B1220))
                                    .background(MColors.Ink900, RoundedCornerShape(12.dp))
                                    .padding(vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(match.day, color = Color(0xFFFFC09C), fontSize = 10.sp, maxLines = 1)
                                Text(match.time, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(match.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MColors.Ink900, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(match.area, style = MaterialTheme.typography.bodySmall, color = MColors.Ink500, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.width(8.dp))
                            val rowStatusBadge = when {
                                match.hostId == DemoData.ME -> Triple("İlanın", MColors.BrandDeep, MColors.BrandTint)
                                match.id in joinedEventIds -> Triple("Katıldın", MColors.Mint, MColors.MintTint)
                                match.id in pendingRequestEventIds -> Triple("Bekliyor", MColors.Amber, MColors.AmberTint)
                                match.id in waitlistedEventIds -> Triple("Yedek", MColors.Lilac, MColors.LilacTint)
                                match.isFull -> Triple("Dolu", MColors.Ink500, MColors.SurfaceMuted)
                                else -> Triple("${match.freeSpots} yer", MColors.BrandDeep, MColors.BrandTint)
                            }
                            MBadge(rowStatusBadge.first, rowStatusBadge.second, rowStatusBadge.third)
                            Icon(Icons.Rounded.ChevronRight, null, tint = MColors.Ink400, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            if (pageCount > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                MPillActionButton(text = "Önceki", icon = Icons.Rounded.ChevronLeft, tone = MPillTone.NEUTRAL, compact = true, enabled = currentPage > 0, onClick = { page = currentPage - 1 })
                Text("Branşlar", style = MaterialTheme.typography.labelSmall, color = MColors.Ink500)
                MPillActionButton(text = "Sonraki", icon = Icons.Rounded.ChevronRight, tone = MPillTone.NEUTRAL, compact = true, enabled = currentPage < pageCount - 1, onClick = { page = currentPage + 1 })
            }
        }
    }
}

@Composable
private fun NetworkScopeIsland(selected: NetworkMode, onSelect: (NetworkMode) -> Unit) {
    Surface(shape = RoundedCornerShape(22.dp), color = Color.White.copy(alpha = 0.97f),
        shadowElevation = 3.dp, border = BorderStroke(1.dp, Color.White), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(5.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            NetworkMode.entries.forEach { mode ->
                val active = mode == selected
                val capsuleColor by animateColorAsState(if (active) MColors.Brand else Color.Transparent, tween(260), label = "network_selection")
                Surface(onClick = { onSelect(mode) }, shape = RoundedCornerShape(17.dp),
                    color = capsuleColor,
                    shadowElevation = if (active) 3.dp else 0.dp, modifier = Modifier.weight(1f)) {
                    Column(Modifier.background(if (active) MGradients.Brand else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))).padding(vertical = 10.dp, horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(when (mode) {
                            NetworkMode.CITY -> Icons.Rounded.SportsSoccer
                            NetworkMode.CAMPUS -> Icons.Rounded.School
                            NetworkMode.COMPANY -> Icons.Rounded.BusinessCenter
                            NetworkMode.TRAVEL -> Icons.Rounded.FlightTakeoff
                        }, null, tint = if (active) Color.White else MColors.Ink400, modifier = Modifier.size(19.dp))
                        Text(mode.label, style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) Color.White else MColors.Ink500, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

// Draw-only finish: preserves the cards' exact layout, hit targets and content size.
private fun Modifier.feedCardFinish(base: Color, accent: Color, pattern: Int, dark: Boolean = false): Modifier = drawBehind {
    drawRect(Brush.linearGradient(listOf(if (dark) Color(0xFF304550) else Color.White, base)))
    val center = Offset(size.width * 1.05f, size.height * .15f)
    when (pattern) {
        0 -> listOf(52.dp, 76.dp, 100.dp).forEach {
            drawCircle(accent.copy(alpha = .12f), it.toPx(), center, style = Stroke(.8.dp.toPx()))
        }
        1 -> repeat(4) { index ->
            val x = size.width - (index * 18 + 12).dp.toPx()
            drawLine(accent.copy(alpha = if (dark) .10f else .07f), Offset(x, 0f), Offset(x + 70.dp.toPx(), size.height), 1.dp.toPx())
        }
        else -> {
            drawCircle(accent.copy(alpha = .035f), 100.dp.toPx(), center)
            drawCircle(accent.copy(alpha = .10f), 76.dp.toPx(), center, style = Stroke(.8.dp.toPx()))
        }
    }
    drawLine(if (dark) Color.White.copy(alpha = .18f) else Color.White, Offset(20.dp.toPx(), 1.dp.toPx()), Offset(size.width - 20.dp.toPx(), 1.dp.toPx()), 1.dp.toPx())
}
