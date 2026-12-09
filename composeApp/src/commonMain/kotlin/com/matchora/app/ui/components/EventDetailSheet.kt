package com.matchora.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.matchora.app.domain.EventStatus
import com.matchora.app.state.*
import com.matchora.app.ui.theme.MColors

// ═══════════════════════════════════════════════════════════════════════════════
// EVENT DETAIL SHEET (Strateji Dokümanı §08, §12)
// Durum makinesi, katılımcı kadrosu, Match Score açıklaması, QR/Geofence check-in,
// taahhüt kilidi, katılma başvurusu ve organizatör onay akışı.
// ═══════════════════════════════════════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EventDetailSheet(
    event: SportEvent,
    currentPlayer: Player = DemoData.mePlayer,
    players: List<Player> = DemoData.players,
    isJoined: Boolean,
    isCheckedIn: Boolean,
    isOnWaitlist: Boolean = false,
    waitlistOfferUntil: Long? = null,
    isHost: Boolean = false,
    pendingRequest: JoinRequest? = null,
    pendingRequestsCount: Int = 0,
    invitedPlayerIds: Set<String> = emptySet(),
    onDismiss: () -> Unit,
    onToggleJoin: () -> Unit,
    onToggleWaitlist: () -> Unit = {},
    onAcceptWaitlistOffer: () -> Unit = {},
    onRequestJoin: () -> Unit = {},
    onCancelRequest: () -> Unit = {},
    onOpenManageRequests: () -> Unit = {},
    onDirectMessageHost: () -> Unit = {},
    onDirectMessagePlayer: (Player) -> Unit = {},
    onCheckIn: () -> Unit,
    onOpenChat: () -> Unit,
    onReportEvent: () -> Unit,
    onStartEvent: () -> Unit = {},
    onCompleteEvent: () -> Unit = {},
    onCancelEvent: () -> Unit = {},
    hasResult: Boolean = false,
    onOpenResult: () -> Unit = {},
    isRemovedByHost: Boolean = false,
    removedPlayers: List<Player> = emptyList(),
    onRemoveParticipant: (Player) -> Unit = {},
    onRestoreParticipant: (Player) -> Unit = {},
    isDirectInvited: Boolean = false,
    onChallengePlayer: ((Player) -> Unit)? = null,
    onInvitePlayerToTeam: ((Player) -> Unit)? = null,
    onShare: () -> Unit
) {
    var showMatchScoreDetail by remember { mutableStateOf(false) }
    var hostAction by remember { mutableStateOf<String?>(null) }
    var confirmMemberAction by remember { mutableStateOf<String?>(null) }
    var directionsError by remember { mutableStateOf(false) }
    var calendarError by remember { mutableStateOf(false) }
    var removalTarget by remember { mutableStateOf<Player?>(null) }
    var showRemoved by remember { mutableStateOf(false) }
    var selectedPlayerProfile by remember { mutableStateOf<Player?>(null) }
    val backendMode = LocalBackendRepository.current?.enabled == true
    val now = kotlinx.datetime.Clock.System.now().toEpochMilliseconds()
    val preStart = if (backendMode) event.startsAtEpochMillis?.let { it > now } ?: false else (event.startsInMin ?: 1) > 0
    val active = event.status in setOf(EventStatus.PUBLISHED, EventStatus.FILLING, EventStatus.FULL)
    val canManageRoster = active && preStart && !event.isTeamEvent
    val checkInOpen = !backendMode || event.startsAtEpochMillis?.let { now >= it - 30 * 60000 && now <= it + event.durationMin * 60000 } == true
    val mayCheckIn = checkInOpen && (active || event.status == EventStatus.IN_PROGRESS)
    removalTarget?.let { player -> AlertDialog(onDismissRequest = { removalTarget = null }, title = { Text("Kadrodan çıkarılsın mı?") },
        text = { Text("${player.name} kadrodan çıkarılacak. Bu işlem güvenilirlik cezası vermez. Yeniden katılabilmesi için izin vermen gerekir.") },
        confirmButton = { TextButton(onClick = { removalTarget = null; onRemoveParticipant(player) }) { Text("Kadrodan çıkar", color = MColors.Rose) } },
        dismissButton = { TextButton(onClick = { removalTarget = null }) { Text("Vazgeç") } }) }
    if (showRemoved) AlertDialog(onDismissRequest = { showRemoved = false }, title = { Text("Çıkarılan katılımcılar") }, text = {
        Column { if (removedPlayers.isEmpty()) Text("Çıkarılmış katılımcı yok.")
            removedPlayers.forEach { player -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(player.name, Modifier.weight(1f))
                TextButton(onClick = { onRestoreParticipant(player) }) { Text("Yeniden izin ver") }
            } }
            Text("İzin vermek sporcuyu otomatik katmaz ve Token harcatmaz.", style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = { TextButton(onClick = { showRemoved = false }) { Text("Kapat") } })
    val displayedParticipantIds = if (isJoined) {
        (event.participantIds + DemoData.ME).distinct()
    } else {
        event.participantIds.distinct()
    }
    val displayedFreeSpots = (event.capacity - displayedParticipantIds.size).coerceAtLeast(0)

    hostAction?.let { action ->
        val actionIcon = when (action) {
            "start" -> Icons.Rounded.PlayArrow
            "complete" -> Icons.Rounded.CheckCircle
            else -> Icons.Rounded.Cancel
        }
        val actionLabel = when (action) {
            "start" -> "Maçı başlat"
            "complete" -> "Maçı tamamla"
            else -> "Maçı iptal et"
        }
        val actionColor = if (action == "cancel") MColors.Rose else MColors.BrandDeep
        AlertDialog(
            onDismissRequest = { hostAction = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = MColors.Surface,
            tonalElevation = 0.dp,
            icon = { Icon(actionIcon, null, Modifier.size(28.dp), tint = actionColor) },
            title = { Text(when (action) { "start" -> "Maç başlatılsın mı?"; "complete" -> "Maç tamamlansın mı?"; else -> "Maç iptal edilsin mi?" }) },
            text = { Text(when (action) { "start" -> "Katılımcı kadrosunu ve oyuncuların check-in kayıtlarını kontrol ederek maçı başlat."; "complete" -> "Maçın oynanması sona erer. Pasaport istatistikleri için skoru bildirmen, rakip onayı ve sonuç doğrulamasının tamamlanması gerekir."; else -> "Harcanan token iade edilmez." }) },
            confirmButton = {
                Button(
                    onClick = {
                        hostAction = null
                        when (action) { "start" -> onStartEvent(); "complete" -> onCompleteEvent(); else -> onCancelEvent() }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = actionColor),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Icon(actionIcon, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(actionLabel, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { hostAction = null }) { Text("Vazgeç", color = MColors.Ink600) } }
        )
    }
    confirmMemberAction?.let { action ->
        AlertDialog(
            onDismissRequest = { confirmMemberAction = null },
            title = {
                Text(
                    when (action) {
                        "cancel_request" -> "Başvuru iptal edilsin mi?"
                        "leave_event" -> "Maç kadrosundan ayrıl?"
                        else -> "Bekleme listesinden ayrıl?"
                    }
                )
            },
            text = {
                Text(
                    when (action) {
                        "cancel_request" -> "Katılım başvurun iptal edilir. Ödediğin ücret varsa iade edilir."
                        "leave_event" -> if (!backendMode || (event.startsInMin ?: 0) >= 180) {
                            if (event.commitmentTokens > 0) "Kadrodan ayrılacaksın." else "Kadrodan ayrılacaksın."
                        } else {
                            if (event.commitmentTokens > 0) "Başlangıca 3 saatten az kaldığı için geç iptal sayılır ve taahhüt iade edilmez." else "Başlangıca 3 saatten az kaldığı için geç iptal sayılır."
                        }
                        else -> "Bekleme sıranı bırakacaksın; yer açılırsa tekrar sıraya girmen gerekir."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmMemberAction = null
                        when (action) {
                            "cancel_request" -> onCancelRequest()
                            "leave_event" -> onToggleJoin()
                            else -> onToggleWaitlist()
                        }
                    }
                ) {
                    Text(
                        when (action) {
                            "cancel_request" -> "Başvuruyu İptal Et"
                            "leave_event" -> "Kadrodan Ayrıl"
                            else -> "Listeden Ayrıl"
                        },
                        color = MColors.Rose
                    )
                }
            },
            dismissButton = { TextButton(onClick = { confirmMemberAction = null }) { Text("Vazgeç") } }
        )
    }
    if (directionsError) {
        AlertDialog(
            onDismissRequest = { directionsError = false },
            title = { Text("Yol tarifi açılamadı") },
            text = { Text("Harita uygulaması açılamadı. Tesis adresini elle arayabilirsin.") },
            confirmButton = { TextButton(onClick = { directionsError = false }) { Text("Tamam") } }
        )
    }

    if (calendarError) AlertDialog(
        onDismissRequest = { calendarError = false },
        title = { Text("Cihaz bağlantısı") },
        text = { Text("Takvim açılamadı. Cihazında bir takvim uygulaması bulunduğunu kontrol et.") },
        confirmButton = { TextButton(onClick = { calendarError = false }) { Text("Tamam") } }
    )

    ModalBottomSheet(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        tonalElevation = 0.dp,
        scrimColor = androidx.compose.ui.graphics.Color(0xFF0B1220).copy(alpha = .48f),

        onDismissRequest = onDismiss,
        containerColor = MColors.Surface,
        dragHandle = { MPremiumSheetHandle() }
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            contentPadding = PaddingValues(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Başlık & Spor
            item {
                MSheetHeading(
                    title = event.title,
                    subtitle = "${event.displaySportLabel} · ${event.mode.label} · ${event.status.label}",
                    icon = Icons.Rounded.Sports,
                    onDismiss = onDismiss
                )
            }

            if ((isJoined || isHost) && (hasResult || event.status in setOf(EventStatus.IN_PROGRESS, EventStatus.COMPLETED, EventStatus.VERIFIED, EventStatus.DISPUTED))) {
                item { MButton(if (hasResult) "Maç sonucu ve değerlendirme" else "Sonuç bildir ve değerlendir", onOpenResult, icon = Icons.Rounded.Scoreboard, isPrimary = false) }
            }

            val isActiveHostEvent = isHost && event.status in setOf(EventStatus.PUBLISHED, EventStatus.FILLING, EventStatus.FULL, EventStatus.IN_PROGRESS)
            if (isActiveHostEvent) {
                item {
                    MCard(Modifier.fillMaxWidth(), cornerRadius = 18.dp, elevation = 2.dp) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(shape = RoundedCornerShape(12.dp), color = MColors.BrandTint) {
                                    Icon(Icons.Rounded.Tune, null, Modifier.padding(10.dp).size(20.dp), tint = MColors.BrandDeep)
                                }
                                Text("İlan yönetimi", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MColors.Ink900)
                                MBadge("Kaptan", MColors.BrandDeep, MColors.BrandTint)
                            }
                            if (event.status == EventStatus.IN_PROGRESS || !backendMode || event.startsAtEpochMillis?.let { now >= it - 30 * 60000 && now < it + event.durationMin * 60000 } == true) {
                                val needsCheckIn = backendMode && isJoined && !isCheckedIn && event.status == EventStatus.IN_PROGRESS
                                MButton(
                                    text = if (needsCheckIn) "Önce saha check-in yap" else if (event.status == EventStatus.IN_PROGRESS) "Maçı tamamla" else "Maçı başlat",
                                    icon = if (event.status == EventStatus.IN_PROGRESS) Icons.Rounded.CheckCircle else Icons.Rounded.PlayArrow,
                                    height = 48.dp,
                                    enabled = !backendMode || !needsCheckIn || mayCheckIn,
                                    onClick = {
                                        if (needsCheckIn) onCheckIn()
                                        else hostAction = if (event.status == EventStatus.IN_PROGRESS) "complete" else "start"
                                    }
                                )
                            }
                            // Everything else the organiser can do, side by side. A lone "cancel" reads better as a quiet line.
                            // One fixture cannot be cancelled on its own: its tournament could then neither continue nor close.
                            val cancellable = event.tournamentId == null
                            val tools = listOf(canManageRoster, mayCheckIn, backendMode && isEventEditable(event), cancellable).count { it }
                            if (tools == 1 && cancellable) TextButton(
                                onClick = { hostAction = "cancel" },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                                colors = ButtonDefaults.textButtonColors(contentColor = MColors.Rose)
                            ) {
                                Icon(Icons.Rounded.Cancel, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Maçı iptal et", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            } else if (tools > 0) Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (canManageRoster) MDetailActionTile(
                                    MDetailAction("Başvurular", Icons.Rounded.ManageAccounts, count = pendingRequestsCount, onClick = onOpenManageRequests),
                                    Modifier.weight(1f)
                                )
                                if (mayCheckIn) MDetailActionTile(MDetailAction("Check-in", Icons.Rounded.QrCode, onClick = onCheckIn), Modifier.weight(1f))
                                BackendEventEditing(event, Modifier.weight(1f)) { tileModifier, open ->
                                    MDetailActionTile(MDetailAction("Düzenle", Icons.Rounded.Edit, onClick = open), tileModifier)
                                }
                                if (cancellable) MDetailActionTile(
                                    MDetailAction("İptal", Icons.Rounded.Cancel, tint = MColors.Rose, labelColor = MColors.Rose, onClick = { hostAction = "cancel" }),
                                    Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            } else if (isHost) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFFF7ED),
                        border = BorderStroke(1.dp, MColors.Brand.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("👑", fontSize = 18.sp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Bu İlanın Kaptanısın", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MColors.Brand)
                                Text("Maçın durumunu, sonucunu ve katılımcıları buradan takip edebilirsin.", fontSize = 11.sp, color = MColors.Ink600)
                            }
                        }
                    }
                }
                // A fixture that passed unplayed would hold its tournament up; the organiser gives it a new time.
                if (event.tournamentId != null && event.status == EventStatus.COMPLETED && !hasResult) item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MDetailNotice("Maç oynanmadıysa yeni bir saat ver", Icons.Rounded.Schedule, MColors.BrandDeep, MColors.BrandTint, detail = "Turnuva, bu maçın sonucu girilmeden ilerleyemez.")
                        BackendEventEditing(event, Modifier.fillMaxWidth())
                    }
                }
            }

            // Son dakika çağrısı: tek satırlık sakin bir şerit. Gün, saat ve aranan roller aşağıda zaten yazıyor.
            if (event.emergency) {
                item { MDetailNotice("Son dakika oyuncu çağrısı", Icons.Rounded.Bolt, MColors.BrandDeep, MColors.BrandTint) }
            }

            // Ne zaman, ne kadar, nerede: tek kartta
            item {
                MCard(modifier = Modifier.fillMaxWidth(), elevation = 1.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MFact("BAŞLANGIÇ", "${event.day} ${event.time}", Modifier.weight(1.5f), valueMaxLines = 2)
                        MFact("SÜRE", "${event.durationMin} dk", Modifier.weight(1f))
                        MFact("KİŞİ BAŞI", if (event.pricePerPersonTry > 0) "₺${event.pricePerPersonTry}" else "Ücretsiz", Modifier.weight(1f), valueColor = MColors.BrandDeep)
                    }
                    HorizontalDivider(color = MColors.LineSoft)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.LocationOn, null, tint = MColors.Brand, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f).padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                event.venue,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MColors.Ink900,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${event.area}${event.distanceKm?.let { " · $it km" }.orEmpty()}",
                                fontSize = 12.sp,
                                color = MColors.Ink500,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!isOnlineMeeting(event)) {
                            TextButton(
                                onClick = { if (!openEventDirections(event)) directionsError = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Rounded.Directions, null, Modifier.size(16.dp), tint = MColors.BrandDeep)
                                Spacer(Modifier.width(5.dp))
                                Text("Yol Tarifi", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MColors.BrandDeep, maxLines = 1)
                            }
                        }
                    }
                }
            }

            event.mapLocation?.let { point ->
                item {
                    NativeMapView(Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(18.dp)),
                        point.latitude, point.longitude, 1000.0,
                        listOf(MapPinData(event.id, event.venue, event.area, point.latitude, point.longitude, event.displaySportEmoji)),
                        null, {}, interactive = true)
                }
            }

            // Ek bilgiler: noktalı tek satır yerine okunaklı etiketler, ardından açıklamanın tamamı
            val detailTags = listOfNotNull(
                event.format?.takeIf { it.isNotBlank() },
                if (event.listingType == EventListingType.SEEK_PLAYERS) "Oyuncu aranıyor" else null,
                event.neededRoles.takeIf { it.isNotEmpty() }?.joinToString(" / ")?.let { "Aranan: $it" },
                event.networkName?.takeIf { it.isNotBlank() }?.let { "Ağ: $it" },
                event.gamePlatform?.takeIf { it.isNotBlank() },
                event.gameServer?.takeIf { it.isNotBlank() },
                event.voiceChannel?.takeIf { it.isNotBlank() }?.let { "Ses: $it" },
                event.hostGameTag?.takeIf { it.isNotBlank() }?.let { "Oyuncu ID: $it" },
                event.networkScope.label,
                if (event.score.reasons.isEmpty()) "Yeni ilan" else null
            )
            if (detailTags.isNotEmpty() || event.description.isNotBlank()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        MDetailTags(detailTags)
                        if (event.description.isNotBlank()) {
                            Text(event.description, fontSize = 13.sp, lineHeight = 19.sp, color = MColors.Ink700)
                        }
                    }
                }
            }

            // Match Score açıklaması yalnızca öneri motoru girdisi mevcutsa gösterilir.
            if (event.score.reasons.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MColors.BrandTint)
                            .clickable { showMatchScoreDetail = !showMatchScoreDetail }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = MColors.BrandDeep, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Match Score™: %${event.score.total} Uyum",
                                modifier = Modifier.weight(1f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MColors.BrandDeep,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = if (showMatchScoreDetail) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MColors.BrandDeep,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (showMatchScoreDetail) {
                            Spacer(Modifier.height(10.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    Pair("Zaman", "%${event.score.time}"),
                                    Pair("Mesafe", "%${event.score.distance}"),
                                    Pair("Seviye", "%${event.score.level}"),
                                    Pair("Güven", "%${event.score.reliability}")
                                ).forEach { (k, v) ->
                                    Column(
                                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color.White).padding(vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(v, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MColors.BrandDeep)
                                        Text(k, fontSize = 11.sp, color = MColors.Ink500, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Kadro: her oyuncuya ayrı kart yerine ince çizgilerle ayrılmış tek liste
            val otherPlayers = displayedParticipantIds.filter { !isJoined || it != DemoData.ME }.mapNotNull { pid ->
                (if (pid == DemoData.ME) currentPlayer else players.firstOrNull { it.id == pid })?.let { pid to it }
            }
            item {
                MDetailSectionTitle(
                    "Oyuncu Kadrosu (${displayedParticipantIds.size} / ${event.capacity})",
                    Modifier.padding(top = 2.dp),
                    note = "$displayedFreeSpots Boş Yer",
                    noteColor = MColors.Mint
                )
            }
            if (otherPlayers.isNotEmpty() || isJoined) {
                item {
                    MCard(modifier = Modifier.fillMaxWidth(), elevation = 1.dp) {
                        otherPlayers.forEachIndexed { index, (pid, p) ->
                            if (index > 0) HorizontalDivider(Modifier.padding(start = 62.dp), color = MColors.LineSoft)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = p.id != DemoData.ME) { selectedPlayerProfile = p }
                                    .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatar(userId = p.id, name = p.name, modifier = Modifier.size(36.dp), fallbackColor = p.color)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            p.name,
                                            modifier = Modifier.weight(1f, fill = false),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MColors.Ink900,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (p.verified) {
                                            Spacer(Modifier.width(4.dp))
                                            Icon(Icons.Rounded.Verified, null, tint = MColors.Mint, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                    Text(
                                        "${p.level.label} · ${p.position?.takeIf { it.isNotBlank() } ?: "Oyuncu"}",
                                        fontSize = 12.sp,
                                        color = MColors.Ink500,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (pid in event.checkedInParticipantIds) {
                                    Spacer(Modifier.width(8.dp))
                                    MBadge(text = "✓ Check-in", textColor = MColors.Mint, backgroundColor = MColors.MintTint)
                                }
                                if (p.reliabilityLabel != "—") {
                                    Spacer(Modifier.width(10.dp))
                                    MRowStat(Icons.Rounded.Shield, p.reliabilityLabel, MColors.Mint, "Güven")
                                }
                                if (p.chemistry != null) {
                                    Spacer(Modifier.width(10.dp))
                                    MRowStat(Icons.Rounded.AutoAwesome, "%${p.chemistry}", MColors.Lilac, "Uyum")
                                }
                                if (isHost && canManageRoster && pid != event.hostId) {
                                    IconButton(onClick = { removalTarget = p }, modifier = Modifier.padding(start = 4.dp).size(36.dp)) {
                                        Icon(Icons.Rounded.PersonRemove, contentDescription = appText("${p.name} kadrodan çıkar"), tint = MColors.Rose, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                        // Sen katıldıysan kendi satırın
                        if (isJoined) {
                            if (otherPlayers.isNotEmpty()) HorizontalDivider(color = MColors.LineSoft)
                            Row(
                                modifier = Modifier.fillMaxWidth().background(MColors.MintTint).padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatar(userId = currentPlayer.id, name = currentPlayer.name, modifier = Modifier.size(36.dp), fallbackColor = MColors.Brand)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text("Sen · ${currentPlayer.name}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MColors.Ink900, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(if (event.commitmentTokens > 0) "Maça katılım · ${event.commitmentTokens} TKN" else "Ücretsiz katılım", fontSize = 12.sp, color = MColors.Ink600, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Spacer(Modifier.width(8.dp))
                                MBadge(
                                    text = if (isCheckedIn || DemoData.ME in event.checkedInParticipantIds) "✓ Check-in" else "Kadroda",
                                    textColor = MColors.Mint,
                                    backgroundColor = Color.White
                                )
                            }
                        }
                    }
                }
            }

            if (isHost && canManageRoster && removedPlayers.isNotEmpty()) item {
                TextButton(onClick = { showRemoved = true }) { Text("Çıkarılan katılımcılar (${removedPlayers.size})") }
            }

            // Bekleyen Başvuru Varsa
            if (pendingRequest != null) {
                item {
                    MDetailNotice(
                        title = "Başvurun bekliyor",
                        icon = Icons.Rounded.HourglassTop,
                        tint = MColors.BrandDeep,
                        backgroundColor = MColors.AmberTint,
                        detail = "Rol: ${pendingRequest.requestedPosition ?: "Oyuncu"}",
                        trailing = {
                            TextButton(onClick = { confirmMemberAction = "cancel_request" }) {
                                Text("İptal Et", fontSize = 12.sp, color = MColors.Rose, fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                }
            }

            // The main action for this viewer, then every secondary action in one row.
            item {
                val joinOpen = !isHost && !isJoined && !isRemovedByHost && active && preStart && !event.isTeamEvent &&
                    pendingRequest == null && !isOnWaitlist && event.status != EventStatus.FULL && displayedFreeSpots > 0
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (isHost) {
                        // The organiser's controls are in the management card at the top.
                    } else if (isJoined) {
                        if (!isCheckedIn && mayCheckIn) {
                            MButton(
                                text = "Check-in yap",
                                icon = Icons.Rounded.LocationOn,
                                onClick = onCheckIn,
                                isPrimary = true
                            )
                        }
                    } else if (isRemovedByHost) {
                        Text("Organizatör katılımını sonlandırdı. Yeniden katılım için organizatörün izin vermesi gerekiyor.", style = MaterialTheme.typography.bodySmall, color = MColors.Ink600)
                    } else if (!active || !preStart || event.isTeamEvent) {
                        Text(if (event.isTeamEvent) "Bu resmi maçın kadrosu takım kaydından belirlenir." else "Bu karşılaşma artık katılım almıyor.", style = MaterialTheme.typography.bodySmall)
                    } else if (pendingRequest != null) {
                        // BAŞVURUSU BEKLEYEN KULLANICI
                        MButton(
                            text = "💬 Kaptana / Organizatöre Mesaj Gönder",
                            onClick = onDirectMessageHost,
                            isPrimary = true
                        )
                    } else if (isOnWaitlist) {
                        if (waitlistOfferUntil != null && waitlistOfferUntil > now) {
                            Text("Bekleme sırasında yer açıldı. Teklif süresi dolmadan yanıtla.", style = MaterialTheme.typography.bodySmall, color = MColors.Ink600)
                            MButton(text = if (event.approvalRequired) "Kadro başvurusu gönder · organizatör onayı gerekir" else if (event.commitmentTokens > 0) "Açılan yeri kabul et · ${event.commitmentTokens} TKN" else "Açılan yeri kabul et", onClick = onAcceptWaitlistOffer)
                        }
                        MButton(text = "Bekleme listesinden ayrıl", onClick = { confirmMemberAction = "leave_waitlist" }, isPrimary = false)
                    } else if (event.status == EventStatus.FULL || displayedFreeSpots == 0) {
                        MButton(text = "Bekleme listesine katıl", onClick = onToggleWaitlist, isPrimary = true)
                    } else if (event.status in setOf(EventStatus.PUBLISHED, EventStatus.FILLING)) {
                        // YENİ KATILACAK KULLANICI: Doğrudan Davetli veya Standart
                        if (isDirectInvited) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFF0FDF4),
                                border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                                modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.size(34.dp).background(Color(0xFFDCFCE7), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.ConfirmationNumber, null, tint = Color(0xFF16A34A), modifier = Modifier.size(18.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Özel Davet Kodu Doğrulandı", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF14532D))
                                        Text("İlan sahibinin doğrudan davetlisisin · Ev sahibi onayı gerekmeden anında katılabilirsin.", fontSize = 11.sp, color = Color(0xFF166534), lineHeight = 15.sp)
                                    }
                                }
                            }
                            MButton(
                                text = if (event.commitmentTokens > 0) "⚡ Doğrudan Kadroya Katıl · ${event.commitmentTokens} TKN" else "⚡ Doğrudan Kadroya Katıl",
                                onClick = onRequestJoin,
                                isPrimary = true
                            )
                        } else {
                            MButton(
                                text = if (event.commitmentTokens > 0) { if (event.approvalRequired) "Kadroya başvur · ${event.commitmentTokens} TKN" else "Kadroya katıl · ${event.commitmentTokens} TKN" } else if (event.approvalRequired) "Kadroya başvur" else "Kadroya katıl",
                                onClick = onRequestJoin,
                                isPrimary = true
                            )
                        }
                    } else {
                        Text("Bu karşılaşma artık katılım almıyor.", fontSize = 12.sp, color = MColors.Ink500)
                    }


                    // The listing code, for the organiser only: their copy carries the private suffix that lets invitees skip approval.
                    if (isHost) {
                        val shareCode = eventDisplayId(event.id) + (event.inviteCode?.let { "-${it.uppercase()}" } ?: "")
                        val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                        val toast = LocalToastNotifier.current
                        var copied by remember { mutableStateOf(false) }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f).padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("BENZERSİZ İLAN ID", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MColors.Ink500, letterSpacing = 0.5.sp)
                                        UserText(shareCode, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = MColors.BrandDeep, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(onClick = {
                                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(shareCode))
                                        copied = true
                                        toast?.invoke("İlan kodu kopyalandı", "✓")
                                    }) {
                                        Icon(if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy, "Kopyala", Modifier.size(20.dp), tint = MColors.BrandDeep)
                                    }
                                }
                                if (event.inviteCode != null && event.approvalRequired) Text(
                                    "Bu kodu verdiğin kişiler onay beklemeden kadroya katılır. Yalnızca davet etmek istediklerinle paylaş.",
                                    Modifier.padding(end = 10.dp, bottom = 8.dp), fontSize = 11.sp, color = MColors.Ink500, lineHeight = 15.sp
                                )
                            }
                        }
                    }

                    MDetailActions(buildList {
                        if (isHost || isJoined) add(MDetailAction("Sohbet", Icons.Rounded.Forum, onClick = onOpenChat))
                        else if (joinOpen) add(MDetailAction("Mesaj", Icons.Rounded.ChatBubbleOutline, onClick = onDirectMessageHost))
                        if (event.startsAtEpochMillis != null && (active || event.status == EventStatus.IN_PROGRESS)) {
                            add(MDetailAction("Takvim", Icons.Rounded.EventAvailable, onClick = { if (!openEventCalendar(event, false)) calendarError = true }))
                        }
                        if (active) add(MDetailAction("Paylaş", Icons.Rounded.Share, onClick = onShare))
                        add(MDetailAction("Bildir", Icons.Rounded.Flag, tint = MColors.Ink500, labelColor = MColors.Ink600, onClick = onReportEvent))
                    })

                    if (isJoined && !isHost && canManageRoster && !isCheckedIn) TextButton(
                        onClick = { confirmMemberAction = "leave_event" },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                        colors = ButtonDefaults.textButtonColors(contentColor = MColors.Rose)
                    ) {
                        Text(
                            if (!backendMode || (event.startsInMin ?: 0) >= 180) "Maç kadrosundan ayrıl" else "Maç kadrosundan ayrıl · geç iptal",
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
    selectedPlayerProfile?.let { player ->
        PlayerProfileSheet(
            name = player.name,
            initials = player.initials,
            rating = player.rating,
            rank = 0,
            player = player,
            isInvitedToTeam = player.id in invitedPlayerIds,
            sport = event.sport,
            onDismiss = { selectedPlayerProfile = null },
            onChallenge = onChallengePlayer?.let { cb ->
                {
                    val target = player
                    selectedPlayerProfile = null
                    cb(target)
                }
            },
            onInviteTeam = onInvitePlayerToTeam?.let { cb ->
                {
                    val target = player
                    selectedPlayerProfile = null
                    cb(target)
                }
            },
            onDirectMessage = { selectedPlayerProfile = null; onDirectMessagePlayer(player) }
        )
    }
}
