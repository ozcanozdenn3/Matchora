package com.matchora.app.ui.components

import com.matchora.app.ui.components.premiumSurface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.matchora.app.state.DemoData
import com.matchora.app.state.Player
import com.matchora.app.state.TeamProfile
import com.matchora.app.state.emoji
import com.matchora.app.state.label
import com.matchora.app.ui.theme.MColors

// ═══════════════════════════════════════════════════════════════════════════════
// TEAM DETAIL & ROSTER SHEET — KULÜP DETAYI, KUPA DOLABI & OYUNCU KADROSU
// Takım istatistikleri, kupa vitrini, AI taktik kimyası, oyuncu listesi, meydan okuma
// ═══════════════════════════════════════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamDetailSheet(
    team: TeamProfile,
    currentPlayer: Player = DemoData.mePlayer,
    players: List<Player> = DemoData.players,
    myTeam: TeamProfile?,
    pendingRequestsCount: Int = 0,
    hasPendingJoinRequest: Boolean = false,
    onDismiss: () -> Unit,
    onOpenChallenge: () -> Unit,
    onApplyToTeam: () -> Unit,
    onManageRequests: () -> Unit,
    onOpenCaptainChat: (Player) -> Unit,
    onChallengePlayer: ((Player) -> Unit)? = null,
    onInvitePlayerToTeam: ((Player) -> Unit)? = null,
    onShareTeam: (() -> Unit)? = null
) {
    val backendMode = LocalBackendRepository.current?.enabled == true
    val feedback = LocalToastNotifier.current
    val fallbackCaptainName = appText("Takım kaptanı")
    val fallbackAthleteName = appText("Takım sporcusu")
    var selectedPlayerProfile by remember { mutableStateOf<Player?>(null) }
    val captainPlayer = remember(team.captainId, currentPlayer, players, fallbackCaptainName) {
        if (team.captainId == DemoData.ME) currentPlayer else players.firstOrNull { it.id == team.captainId } ?: currentPlayer.copy(id = team.captainId, name = fallbackCaptainName, verified = false, rating = 0, verifiedMatches = 0, reliabilityVisible = false, profileAvailable = false)
    }

    val rosterPlayers = remember(team.memberIds, currentPlayer, players, fallbackAthleteName) {
        team.memberIds.map { id -> if (id == DemoData.ME) currentPlayer else players.firstOrNull { it.id == id }
            ?: currentPlayer.copy(id = id, name = fallbackAthleteName, verified = false, rating = 0, verifiedMatches = 0, reliability = 0, position = null, reliabilityVisible = false, profileAvailable = false) }
    }
    val matchCount = team.wins + team.draws + team.losses
    val winRate = if (matchCount > 0) team.wins * 100 / matchCount else 0
    val fairPlayScore = if (team.fairPlay > 0f) (team.fairPlay.coerceIn(0f, 5f) * 20f).toInt() else team.reliability
    val teamFit = if (matchCount > 0) {
        ((winRate + team.reliability + fairPlayScore) / 3).coerceIn(0, 100)
    } else {
        ((team.reliability + fairPlayScore) / 2).coerceIn(0, 100)
    }
    val teamInsight = if (matchCount > 0) {
        "${team.record} · $matchCount maç. Galibiyet oranı %$winRate, güvenilirlik %${team.reliability}."
    } else {
        "Maç kaydı geldikçe takım özeti güncellenecek. Güvenilirlik %${team.reliability}; kadroda ${rosterPlayers.size} oyuncu var."
    }

    ModalBottomSheet(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        tonalElevation = 0.dp,
        scrimColor = androidx.compose.ui.graphics.Color(0xFF0B1220).copy(alpha = .48f),

        onDismissRequest = onDismiss,
        containerColor = Color(0xFFF5F6F7),
        dragHandle = { MPremiumSheetHandle() }
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Kulüp Hero Kartı & Başlık
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MColors.Ink900,
                    border = BorderStroke(1.dp, team.color.copy(alpha = .3f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.background(Brush.linearGradient(listOf(Color(0xFF293D46), MColors.Ink900))).padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(modifier = Modifier.weight(1f).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(58.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(Brush.linearGradient(listOf(team.color, team.color.copy(alpha = .76f)))),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = team.badge,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f, fill = false)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = team.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 17.sp,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (team.isMine) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(MColors.Brand)
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = if (team.captainId == DemoData.ME) "Kaptansın" else "Üyesin",
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    fontSize = 10.sp
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "${team.sport.emoji} ${appText(team.sport.label)} · ${team.area} · ${appText(team.tier.label)}",
                                        fontSize = 11.sp,
                                        color = Color(0xFFCCD8DB),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "KULÜP ID: ${teamDisplayId(team.id)} · ${team.memberIds.size} Lisanslı Sporcu",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.3.sp,
                                        color = Color(0xFFFFD28C),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Surface(
                                onClick = onDismiss,
                                shape = CircleShape,
                                color = Color(0xFF283748),
                                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.16f)),
                                shadowElevation = 4.dp,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Close, "Kapat", tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            // 2. Rakamlar: dört ayrı kutu yerine tek kart
            item {
                MDetailFigures(figures = listOf(
                    MDetailFigure("${team.rating}", "MMR PUANI", MColors.Brand),
                    MDetailFigure(team.record, "G / B / M"),
                    MDetailFigure(if (team.fairPlay > 0) "${team.fairPlay}" else "—", "CENTİLMENLİK", Color(0xFFF59E0B), Icons.Rounded.Star),
                    MDetailFigure("%${team.reliability}", "GÜVENİLİRLİK", MColors.Mint)
                ))
            }

            // 3. Takım özeti: kenarlıksız, yumuşak renkli tek blok
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MColors.MintTint).padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Insights, null, tint = Color(0xFF166534), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        MDetailLabel(if (backendMode) "TAKIM ÖZETİ" else "DEMO · TAKIM ÖZETİ", Modifier.weight(1f), color = Color(0xFF166534))
                        Text(if (matchCount > 0) "Uyum %$teamFit" else "Maç kaydı yok", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF15803D), maxLines = 1)
                    }
                    Text(teamInsight, fontSize = 12.sp, lineHeight = 17.sp, color = Color(0xFF14532D))
                }
            }

            // 4. Kulüp hakkında ve kupa dolabı: tek kart
            item {
                MCard(modifier = Modifier.fillMaxWidth(), elevation = 1.dp) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MDetailLabel("KULÜP HAKKINDA", Modifier.weight(1f))
                            Text(
                                text = if (team.recruitingOpen) "Kadro Alımı Açık" else "Kadro Kapalı",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (team.recruitingOpen) MColors.Mint else MColors.Ink500,
                                maxLines = 1
                            )
                        }
                        if (team.description.isNotBlank()) {
                            Text(team.description, fontSize = 13.sp, lineHeight = 19.sp, color = MColors.Ink700)
                        }
                        MDetailTags(listOfNotNull(
                            "Maç Saatleri: ${team.availability}",
                            "Min Aranan: ${team.requiredMmr} MMR",
                            team.homeVenue?.takeIf { it.isNotBlank() }
                        ))
                    }
                    HorizontalDivider(color = MColors.LineSoft)
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MDetailLabel(if (backendMode) "KUPA DOLABI" else "KUPA DOLABI · DEMO")
                        if (team.achievements.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                team.achievements.take(8).forEach { achievement ->
                                    MDetailTag(achievement, icon = Icons.Rounded.EmojiEvents, textColor = Color(0xFF92400E), backgroundColor = MColors.GoldTint)
                                }
                            }
                        } else {
                            Text("Kazanılan başarılar burada görünecek.", fontSize = 12.sp, color = MColors.Ink500)
                        }
                    }
                }
            }

            // 5. Kadro: her sporcuya ayrı kutu yerine ince çizgilerle ayrılmış tek liste
            item {
                Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    MDetailLabel("TAKIM KADROSU (${rosterPlayers.size} Sporcu)", Modifier.weight(1f))
                    Text("Kaptan: ${captainPlayer.name}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MColors.Brand, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            item {
                MDetailRows(rosterPlayers, dividerInset = 62.dp) { player ->
                    val isCaptain = player.id == team.captainId
                    val isCoCaptain = player.id == team.coCaptainId
                    val isSub = player.id in team.substituteIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = player.profileAvailable && player.id != DemoData.ME) { selectedPlayerProfile = player }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(36.dp).clip(CircleShape).background(player.color.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            val avatar = playerAvatarUploadId(player)
                            if (avatar != null) BackendPhoto(avatar, player.name, Modifier.fillMaxSize())
                            else Text(text = player.name.take(1), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = player.color)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = player.name,
                                    modifier = Modifier.weight(1f, fill = false),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = MColors.Ink900,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isCaptain) {
                                    Spacer(Modifier.width(6.dp))
                                    Text("👑 Kaptan", fontSize = 11.sp, color = MColors.Brand, fontWeight = FontWeight.Bold, maxLines = 1)
                                } else if (isCoCaptain) {
                                    Spacer(Modifier.width(6.dp))
                                    Text("⭐ Yardımcı Kaptan", fontSize = 11.sp, color = MColors.BrandDeep, fontWeight = FontWeight.Bold, maxLines = 1)
                                } else if (isSub) {
                                    Spacer(Modifier.width(6.dp))
                                    Text("Yedek", fontSize = 11.sp, color = MColors.Ink500, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                            Text(
                                text = if (player.profileAvailable) "${player.position?.takeIf { it.isNotBlank() } ?: "Sporcu"} · ${player.rating} MMR" else "Profil bilgisi bu listede bulunmuyor",
                                fontSize = 12.sp,
                                color = MColors.Ink500,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (player.reliabilityLabel != "—") {
                            Spacer(Modifier.width(10.dp))
                            MRowStat(Icons.Rounded.Shield, player.reliabilityLabel, MColors.Mint, "Güvenilirlik")
                        }
                    }
                }
            }

            // Benzersiz Kulüp ID Kartı ve Paylaşım
            item {
                var copiedClubId by remember { mutableStateOf(false) }
                val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                            MDetailLabel("BENZERSİZ KULÜP ID")
                            Text(teamDisplayId(team.id), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = MColors.BrandDeep, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilledTonalButton(
                                onClick = {
                                    clipboard.setText(androidx.compose.ui.text.AnnotatedString(team.id))
                                    copiedClubId = true
                                    feedback?.invoke("Kulüp ID kopyalandı", "🪪")
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(if (copiedClubId) "Kopyalandı" else "Kopyala", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            if (onShareTeam != null) {
                                Button(
                                    onClick = onShareTeam,
                                    colors = ButtonDefaults.buttonColors(containerColor = MColors.Brand),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Rounded.Share, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(if (backendMode) "Paylaş" else "Paylaş (+2 TKN)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // 7. Aksiyon Butonları (Role göre tek birleşik alan)
            item {
                if (team.isMine && team.captainId == DemoData.ME) {
                    MCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Kaptan yönetimi", style = MaterialTheme.typography.titleSmall, color = MColors.Ink900)
                            MButton(
                                text = if (pendingRequestsCount > 0) "Başvuruları İncele ($pendingRequestsCount) 👥" else "Başvuruları Yönet 👥",
                                onClick = onManageRequests,
                                icon = Icons.Rounded.Groups
                            )
                            BackendTeamEditing(team)
                            BackendTeamActions(team, rosterPlayers)
                        }
                    }
                } else if (team.isMine) {
                    MCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Üyelik işlemleri", style = MaterialTheme.typography.titleSmall, color = MColors.Ink900)
                            MButton(
                                text = "Kaptana Mesaj",
                                onClick = { onOpenCaptainChat(captainPlayer) },
                                icon = Icons.Rounded.ChatBubbleOutline,
                                isPrimary = false,
                                height = 44.dp
                            )
                            BackendTeamActions(team, rosterPlayers)
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BackendTeamActions(team, rosterPlayers)
                        BackendTeamEditing(team)
                        MButton("Meydan Oku", onOpenChallenge, icon = Icons.Rounded.SportsKabaddi)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (team.recruitingOpen) {
                                if (hasPendingJoinRequest) {
                                    MButton("Başvurun Bekliyor", {}, Modifier.weight(1f), enabled = false, icon = Icons.Rounded.Schedule, isPrimary = false, height = 44.dp)
                                } else {
                                    MButton("Kadroya Katıl", onApplyToTeam, Modifier.weight(1f), icon = Icons.Rounded.PersonAddAlt1, isPrimary = false, height = 44.dp)
                                }
                            }

                            MButton("Kaptana Mesaj", { onOpenCaptainChat(captainPlayer) }, Modifier.weight(1f), icon = Icons.Rounded.ChatBubbleOutline, isPrimary = false, height = 44.dp)
                        }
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
            isInvitedToTeam = false,
            sport = team.sport,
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
            onDirectMessage = { selectedPlayerProfile = null; onOpenCaptainChat(player) }
        )
    }
}
