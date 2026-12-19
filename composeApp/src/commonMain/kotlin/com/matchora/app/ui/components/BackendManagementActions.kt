package com.matchora.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.matchora.app.data.*
import com.matchora.app.domain.Sport
import com.matchora.app.state.*
import com.matchora.app.ui.theme.MColors
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

val LocalBackendAction = staticCompositionLocalOf<((String, JsonObject) -> Unit)?> { null }

private data class PendingCommand(val operation: String, val payload: JsonObject, val key: String)

@Composable
fun BackendPlayerSafetyActions(player: Player) {
    val backend = LocalBackendRepository.current ?: return
    if (!backend.enabled || player.id == DemoData.ME) return
    val snapshot by backend.snapshots.collectAsState()
    val blocked = player.id in snapshot?.ss("blockedUserIds").orEmpty()
    val command = rememberBackendAction()
    var confirmBlock by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MPillActionButton(
            text = if (blocked) "Engeli kaldır" else "Sporcuyu engelle",
            icon = Icons.Rounded.Block,
            tone = if (blocked) MPillTone.NEUTRAL else MPillTone.DANGER,
            compact = true,
            modifier = Modifier.weight(1f),
            onClick = { confirmBlock = true }
        )
        MPillActionButton(
            text = "Sporcuyu bildir",
            icon = Icons.Rounded.Flag,
            tone = MPillTone.DANGER,
            compact = true,
            modifier = Modifier.weight(1f),
            onClick = { reporting = true }
        )
    }
    if (confirmBlock) AlertDialog(onDismissRequest = { confirmBlock = false }, title = { Text(if (blocked) "Engel kaldırılsın mı?" else "Sporcu engellensin mi?") },
        text = { Text(if (blocked) "Sporcu mesaj tercihlerin izin verdiğinde yeniden iletişim kurabilir." else "Karşılıklı mesajlaşma kapanır ve paylaşımlarınız birbirinizin vitrininden kaldırılır. Mevcut maç ve takım taahhütleri korunur.") },
        confirmButton = { TextButton(onClick = { command("user.block", apiPayload("userId" to backend.serverUserId(player.id), "blocked" to !blocked)); confirmBlock = false }) { Text(if (blocked) "Engeli kaldır" else "Engelle", color = if (blocked) MColors.BrandDeep else MColors.Rose) } },
        dismissButton = { TextButton(onClick = { confirmBlock = false }) { Text("Vazgeç") } })
    if (reporting) AlertDialog(onDismissRequest = { reporting = false }, title = { Text("Sporcuyu bildir") },
        text = { MPremiumTextField(reason, { reason = it.take(1000) }, label = "Bildirim gerekçesi", singleLine = false, minLines = 3, maxLines = 5) },
        confirmButton = { TextButton(enabled = reason.trim().length >= 3, onClick = { command("report.create", apiPayload("targetType" to "user", "targetId" to backend.serverUserId(player.id), "reason" to "Sporcu bildirimi", "details" to reason.trim())); reporting = false; reason = "" }) { Text("Bildir", color = MColors.Rose) } },
        dismissButton = { TextButton(onClick = { reporting = false }) { Text("Vazgeç") } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackendChatMuteAction(thread: ChatThread, modifier: Modifier = Modifier, iconOnly: Boolean = false) {
    val backend = LocalBackendRepository.current ?: return
    if (!backend.enabled || thread.locked) return
    val command = rememberBackendAction()
    val label = if (thread.muted) "Sohbet bildirimlerini aç" else "Sohbeti sessize al"
    val icon = if (thread.muted) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff
    if (iconOnly) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
            tooltip = { PlainTooltip { Text(label) } },
            state = rememberTooltipState()
        ) {
            OutlinedIconButton(
                onClick = { command("chat.mute", apiPayload("threadId" to thread.id, "muted" to !thread.muted)) },
                modifier = modifier.size(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, if (thread.muted) MColors.BrandDeep.copy(alpha = .24f) else MColors.Line),
                colors = IconButtonDefaults.outlinedIconButtonColors(
                    containerColor = if (thread.muted) MColors.BrandTint else MColors.Surface,
                    contentColor = if (thread.muted) MColors.BrandDeep else MColors.Ink600
                )
            ) { Icon(icon, label, Modifier.size(21.dp)) }
        }
        return
    }
    MPillActionButton(
        text = label,
        icon = icon,
        modifier = modifier,
        tone = MPillTone.NEUTRAL,
        compact = true,
        onClick = { command("chat.mute", apiPayload("threadId" to thread.id, "muted" to !thread.muted)) }
    )
}

/** Bu kullanıcıya gelen takım davetlerinin takımları. Davet yoksa boş liste döner. */
@Composable
fun rememberIncomingTeamInviteTeams(teams: List<TeamProfile>): List<TeamProfile> {
    val backend = LocalBackendRepository.current ?: return emptyList()
    if (!backend.enabled) return emptyList()
    val snapshot by backend.snapshots.collectAsState()
    val ids = snapshot?.a("incomingTeamInvites")?.map { it.s("team_id") }.orEmpty()
    return teams.filter { it.id in ids }
}

@Composable
fun IncomingTeamInviteRows(invites: List<TeamProfile>, onOpen: (TeamProfile) -> Unit) {
    invites.forEach { team ->
        MPremiumMenuRow(
            text = "${team.name} · Takım davetini incele",
            subtitle = "Takım kadrosuna katılmak için daveti görüntüle",
            icon = Icons.Rounded.Groups,
            onClick = { onOpen(team) }
        )
    }
}

@Composable
fun BackendIncomingTeamInvites(teams: List<TeamProfile>, onOpen: (TeamProfile) -> Unit) {
    IncomingTeamInviteRows(rememberIncomingTeamInviteTeams(teams), onOpen)
}

@Composable
internal fun rememberBackendAction(): (String, JsonObject) -> Unit {
    LocalBackendAction.current?.let { return it }
    val backend = LocalBackendRepository.current
    val toast = LocalToastNotifier.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<PendingCommand?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val execute: () -> Unit = {
        val command = pending
        if (!busy && command != null && backend != null) scope.launch {
            busy = true
            try {
                backend.command(command.operation, command.payload, command.key)
                pending = null; error = null
                toast?.invoke("İşlem tamamlandı", "✓")
            }
            catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
            catch (failure: Exception) {
                val msg = failure.message ?: "İşlem tamamlanamadı."
                error = msg
                toast?.invoke(msg, "⚠️")
            }
            finally { busy = false }
        }
    }
    error?.let { message -> AlertDialog(onDismissRequest = { error = null }, title = { Text("İşlem tamamlanamadı") }, text = { Text(message) },
        confirmButton = { TextButton(onClick = { error = null; execute() }) { Text("Tekrar dene") } },
        dismissButton = { TextButton(onClick = { error = null; pending = null }) { Text("Kapat") } }) }
    return { operation, payload ->
        if (!busy && backend?.enabled == true) { pending = PendingCommand(operation, payload, backend.requestKey("manage")); execute() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackendTeamActions(team: TeamProfile, players: List<Player>) {
    val backend = LocalBackendRepository.current ?: return
    if (!backend.enabled) return
    val snapshot by backend.snapshots.collectAsState()
    val command = rememberBackendAction()
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmDeclineInvite by remember { mutableStateOf(false) }
    var transfer by remember { mutableStateOf(false) }
    var manageMembers by remember { mutableStateOf(false) }
    var removeMember by remember { mutableStateOf<Player?>(null) }
    var archive by remember { mutableStateOf(false) }
    val invited = snapshot?.a("incomingTeamInvites")?.any { it.s("team_id") == team.id } == true
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (invited) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MPillActionButton(
                text = entryFee().let { if (it > 0) "Takım davetini kabul et · $it TKN" else "Takım davetini kabul et" },
                icon = Icons.Rounded.CheckCircle,
                tone = MPillTone.BRAND,
                compact = true,
                onClick = { command("team.invite.respond", apiPayload("teamId" to team.id, "accept" to true)) }
            )
            MPillActionButton(
                text = "Reddet",
                icon = Icons.Rounded.Close,
                tone = MPillTone.DANGER,
                compact = true,
                onClick = { confirmDeclineInvite = true }
            )
        }
        if (team.isMine) {
            if (team.captainId == DemoData.ME) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MPillActionButton("Takım kadrosunu yönet", { manageMembers = true }, icon = Icons.Rounded.Groups, tone = MPillTone.NEUTRAL, compact = true)
                    MPillActionButton("Kaptanlığı devret", { transfer = true }, icon = Icons.Rounded.SwapHoriz, tone = MPillTone.NEUTRAL, compact = true)
                    MPillActionButton("Takımı kapat", { archive = true }, icon = Icons.Rounded.DeleteOutline, tone = MPillTone.DANGER, compact = true)
                }
            } else {
                MPillActionButton("Takımdan ayrıl", { confirmLeave = true }, icon = Icons.Rounded.Logout, tone = MPillTone.DANGER, compact = true)
            }
        }
    }
    if (confirmDeclineInvite) AlertDialog(
        onDismissRequest = { confirmDeclineInvite = false },
        title = { Text("Takım daveti reddedilsin mi?") },
        text = { Text("${team.name} takımına ait daveti reddedeceksin.") },
        confirmButton = {
            TextButton(onClick = {
                confirmDeclineInvite = false
                command("team.invite.respond", apiPayload("teamId" to team.id, "accept" to false))
            }) { Text("Reddet", color = MColors.Rose) }
        },
        dismissButton = { TextButton(onClick = { confirmDeclineInvite = false }) { Text("Vazgeç") } }
    )
    if (manageMembers) AlertDialog(onDismissRequest = { manageMembers = false }, title = { Text("Takım kadrosu") }, text = {
        Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
            players.filter { (it.id in team.memberIds || it.id in team.substituteIds || it.id == team.coCaptainId) && it.id != DemoData.ME }.forEach { player ->
                val isCoCaptain = player.id == team.coCaptainId
                val isSubstitute = player.id in team.substituteIds
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UserText(player.name, Modifier.weight(1f))
                    TextButton(onClick = { removeMember = player }) { Text("Çıkar", color = MColors.Rose) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(isCoCaptain, {
                        command("team.update", apiPayload("teamId" to team.id, "expectedVersion" to team.version, "coCaptainId" to if (isCoCaptain) null else player.id))
                    }, label = { Text("⭐ Yardımcı Kaptan") })
                    FilterChip(isSubstitute, {
                        command("team.update", apiPayload("teamId" to team.id, "expectedVersion" to team.version,
                            "substituteIds" to if (isSubstitute) team.substituteIds - player.id else team.substituteIds + player.id))
                    }, label = { Text("Yedek") })
                }
            }
            if (team.memberIds.size < 2) Text("Takımda başka sporcu yok.")
            val removed = snapshot?.a("removedTeamMembers")?.filter { it.s("team_id") == team.id }.orEmpty()
            if (removed.isNotEmpty()) Text("Çıkarılan sporcular", style = MaterialTheme.typography.titleSmall)
            removed.forEach { member -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(snapshot?.a("players")?.firstOrNull { it.s("id") == member.s("user_id") }?.s("name") ?: "Sporcu", Modifier.weight(1f))
                TextButton(onClick = { command("team.invite", apiPayload("teamId" to team.id, "userId" to member.s("user_id"))) }) { Text("Yeniden davet et") }
            } }
        }
    }, confirmButton = { TextButton(onClick = { manageMembers = false }) { Text("Kapat") } })
    removeMember?.let { player -> AlertDialog(onDismissRequest = { removeMember = null }, title = { Text("Sporcu çıkarılsın mı?") }, text = { Text("${player.name} takım kadrosundan ve sohbetinden çıkarılacak. Resmi maç/turnuva taahhüdü varsa önce sonuçlandırılmalıdır.") },
        confirmButton = { TextButton(onClick = { command("team.member.remove", apiPayload("teamId" to team.id, "userId" to backend.serverUserId(player.id))); removeMember = null }) { Text("Takımdan çıkar", color = MColors.Rose) } },
        dismissButton = { TextButton(onClick = { removeMember = null }) { Text("Vazgeç") } }) }
    if (archive) AlertDialog(onDismissRequest = { archive = false }, title = { Text("Takım kapatılsın mı?") }, text = { Text("İlan, başvurular, davetler ve takım üyelikleri kapanacak. Resmi kadro taahhüdü varsa işlem engellenir.") },
        confirmButton = { TextButton(onClick = { command("team.archive", apiPayload("teamId" to team.id)); archive = false; manageMembers = false }) { Text("Takımı kapat", color = MColors.Rose) } },
        dismissButton = { TextButton(onClick = { archive = false }) { Text("Vazgeç") } })
    if (confirmLeave) AlertDialog(onDismissRequest = { confirmLeave = false }, title = { Text("Takımdan ayrıl") }, text = { Text("Takım üyeliğin ve takım sohbetine erişimin kapanacak.") },
        confirmButton = { TextButton(onClick = { confirmLeave = false; command("team.leave", apiPayload("teamId" to team.id)) }) { Text("Ayrıl", color = MColors.Rose) } },
        dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Vazgeç") } })
    if (transfer) AlertDialog(onDismissRequest = { transfer = false }, title = { Text("Yeni kaptanı seç") },
        text = { Column { players.filter { it.id in team.memberIds && it.id != DemoData.ME }.forEach { player ->
            TextButton(onClick = { transfer = false; command("team.transfer", apiPayload("teamId" to team.id, "userId" to backend.serverUserId(player.id))) }) { Text(player.name) }
        }; if (team.memberIds.size < 2) Text("Kaptanlığı devretmek için başka bir takım üyesi gerekiyor.") } },
        confirmButton = { TextButton(onClick = { transfer = false }) { Text("Kapat") } })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackendCommunityActions(community: CommunityInfo, onArchived: () -> Unit = {}) {
    val backend = LocalBackendRepository.current ?: return
    if (!backend.enabled) return
    val snapshot by backend.snapshots.collectAsState()
    val requests = snapshot?.a("communityRequests")?.filter { it.s("community_id") == community.id }.orEmpty()
    val players = snapshot?.a("players").orEmpty()
    val command = rememberBackendAction()
    val invited = snapshot?.a("incomingCommunityInvites")?.any { it.s("community_id") == community.id } == true
    var transfer by remember { mutableStateOf(false) }
    var invite by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf(false) }
    var remove by remember { mutableStateOf(false) }
    var removalTarget by remember { mutableStateOf<String?>(null) }
    var archiveCommunity by remember { mutableStateOf(false) }
    var confirmDeclineInvite by remember { mutableStateOf(false) }
    val owned = snapshot?.a("communities")?.any { it.s("id") == community.id && it.s("ownerId") == backend.userId } == true
    if (invited) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MPillActionButton(communityJoinFee().let { if (it > 0) "Topluluk davetini kabul et · $it TKN" else "Topluluk davetini kabul et" }, { command("community.join", apiPayload("communityId" to community.id)) }, icon = Icons.Rounded.CheckCircle, tone = MPillTone.BRAND, compact = true)
        MPillActionButton("Reddet", { confirmDeclineInvite = true }, icon = Icons.Rounded.Close, tone = MPillTone.DANGER, compact = true)
    }
    if (confirmDeclineInvite) AlertDialog(
        onDismissRequest = { confirmDeclineInvite = false },
        title = { Text("Topluluk daveti reddedilsin mi?") },
        text = { Text("${community.name} topluluğuna ait daveti reddedeceksin.") },
        confirmButton = {
            TextButton(onClick = {
                confirmDeclineInvite = false
                command("community.invite.decline", apiPayload("communityId" to community.id))
            }) { Text("Reddet", color = MColors.Rose) }
        },
        dismissButton = { TextButton(onClick = { confirmDeclineInvite = false }) { Text("Vazgeç") } }
    )
    if (archiveCommunity) AlertDialog(onDismissRequest = { archiveCommunity = false }, title = { Text("Topluluk kapatılsın mı?") }, text = { Text("Üyelikler ve başvurular kapanacak. Gelecekteki özel maçlar iptal edilir. Devam eden özel maç varsa önce sonuçlandırmalısın.") },
        confirmButton = { TextButton(onClick = { command("community.archive", apiPayload("communityId" to community.id)); archiveCommunity = false; onArchived() }) { Text("Topluluğu kapat", color = MColors.Rose) } },
        dismissButton = { TextButton(onClick = { archiveCommunity = false }) { Text("Vazgeç") } })
    if (owned) MSubCard(backgroundColor = Color.White, borderColor = Color(0xFFE2E8F0)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.ManageAccounts, null, Modifier.size(16.dp), tint = MColors.BrandDeep)
                Text("Yönetim ve Moderasyon", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MColors.Ink900)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MPillActionButton("Düzenle", { edit = true }, icon = Icons.Rounded.Edit, tone = MPillTone.NEUTRAL, compact = true)
                MPillActionButton("Üyeler", { remove = true }, icon = Icons.Rounded.Groups, tone = MPillTone.NEUTRAL, compact = true)
                MPillActionButton("Yöneticiliği devret", { transfer = true }, icon = Icons.Rounded.SwapHoriz, tone = MPillTone.NEUTRAL, compact = true)
                MPillActionButton("Sporcu davet et", { invite = true }, icon = Icons.Rounded.PersonAdd, tone = MPillTone.NEUTRAL, compact = true)
                MPillActionButton("Topluluğu kapat", { archiveCommunity = true }, icon = Icons.Rounded.DeleteOutline, tone = MPillTone.DANGER, compact = true)
            }
        }
    }
    if (edit) {
        val original = remember { snapshot?.a("communities")?.firstOrNull { it.s("id") == community.id } }
        var name by remember { mutableStateOf(community.name) }
        var description by remember { mutableStateOf(community.description) }
        var access by remember { mutableStateOf(community.access) }
        var selectedSports by remember { mutableStateOf(community.sports.ifEmpty { listOf(Sport.FOOTBALL) }) }
        // Typed names of the manual branch; it stands in the list once for all of them.
        var customNames by remember { mutableStateOf(community.customSportNames) }
        val toast = LocalToastNotifier.current
        AlertDialog(onDismissRequest = { edit = false }, title = { Text("Topluluğu düzenle") }, text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MPremiumTextField(name, { name = it.take(80) }, label = "Ad")
            MPremiumTextField(description, { description = it.take(1000) }, label = "Açıklama", singleLine = false, minLines = 2, maxLines = 4)
            MFloatingDropdownBox("Katılım", access, CommunityAccess.entries, { it.label }, { access = it })
            Text("Branşlar", style = MaterialTheme.typography.labelMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                popularSports(SportTab.SPORT).take(4).forEach { sp ->
                    val active = sp in selectedSports
                    FilterChip(active, {
                        selectedSports = if (active && selectedSports.size > 1) selectedSports - sp else (selectedSports + sp).distinct()
                    }, label = { Text(sp.emoji) })
                }
            }
            SportPickerField(selectedSports.firstOrNull(), { picked ->
                if (picked != null) {
                    selectedSports = if (picked in selectedSports && selectedSports.size > 1) selectedSports - picked else (listOf(picked) + selectedSports).distinct()
                }
            }, allowAll = false, customName = customNames.firstOrNull(), addsToList = true,
                onManualName = { typed, _ ->
                    val names = addManualSportName(customNames, typed, first = true)
                    if (names == null) toast?.invoke(MANUAL_SPORT_NAMES_FULL, "ℹ️")
                    else { customNames = names; selectedSports = (listOf(Sport.CUSTOM) + selectedSports).distinct() }
                })
            // Every branch is a chip; tapping one removes it while another branch remains.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                sportBadges(selectedSports, customNames).forEach { badge ->
                    MPillActionButton("${sportBadgeText(badge).let { if (it.length > 22) it.take(21) + "…" else it }} ✕", {
                        val nextNames = if (badge.typed) customNames - badge.label else customNames
                        val nextSports = if (badge.typed && nextNames.isNotEmpty()) selectedSports else selectedSports - badge.sport
                        if (nextSports.isNotEmpty()) { customNames = nextNames; selectedSports = nextSports }
                    }, tone = MPillTone.NEUTRAL, compact = true)
                }
            }
        } }, confirmButton = { TextButton(onClick = { command("community.update", communityUpdatePayload(community.id, original?.i("version", 1) ?: 1, name, description, access, selectedSports, customNames)); edit = false }, enabled = name.trim().length >= 3 && selectedSports.isNotEmpty()) { Text("Kaydet") } }, dismissButton = { TextButton(onClick = { edit = false }) { Text("Vazgeç") } })
    }
    if (remove) {
        val members = snapshot?.a("ownedCommunityMembers")?.filter { it.s("community_id") == community.id && it.s("user_id") != backend.userId }.orEmpty()
        AlertDialog(onDismissRequest = { remove = false }, title = { Text("Topluluk üyeleri") }, text = { Column {
            if (members.isEmpty()) Text("Çıkarılabilecek başka üye yok.")
            members.forEach { member -> val id = member.s("user_id")
                TextButton(onClick = { removalTarget = id; remove = false }) { Text("${players.firstOrNull { it.s("id") == id }?.s("name") ?: id.take(8)} · Çıkar") }
            }
        } }, confirmButton = { TextButton(onClick = { remove = false }) { Text("Kapat") } })
    }
    removalTarget?.let { id -> AlertDialog(onDismissRequest = { removalTarget = null }, title = { Text("Üye çıkarılsın mı?") }, text = { Text("Üyelik ve gelecekteki özel maçlara katılımı kapanacak.") }, confirmButton = { TextButton(onClick = { command("community.member.remove", apiPayload("communityId" to community.id, "userId" to id)); removalTarget = null }) { Text("Üyeyi çıkar", color = MColors.Rose) } }, dismissButton = { TextButton(onClick = { removalTarget = null }) { Text("Vazgeç") } }) }
    var transferTarget by remember { mutableStateOf<JsonObject?>(null) }
    var memberQuery by remember(transfer, invite) { mutableStateOf("") }
    var directoryMatches by remember(invite) { mutableStateOf<List<JsonObject>>(emptyList()) }
    LaunchedEffect(invite, memberQuery) {
        val term = memberQuery.trim()
        if (!invite || term.length < 2) { directoryMatches = emptyList(); return@LaunchedEffect }
        kotlinx.coroutines.delay(350)
        directoryMatches = try { backend.searchPlayers(term).a("items") }
        catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
        catch (_: Exception) { emptyList() }
    }
    if (transfer || invite) {
        val members = snapshot?.a("ownedCommunityMembers")?.filter { it.s("community_id") == community.id }?.map { it.s("user_id") }.orEmpty()
        val options = (players.filter {
            it.s("id") != backend.userId &&
                (if (transfer) it.s("id") in members else it.s("id") !in members) &&
                (memberQuery.isBlank() || it.s("name").contains(memberQuery.trim(), ignoreCase = true))
        } + (if (invite) directoryMatches.filter { it.s("id") != backend.userId && it.s("id") !in members } else emptyList())).distinctBy { it.s("id") }
        AlertDialog(onDismissRequest = { transfer = false; invite = false }, title = { Text(if (transfer) "Yeni yöneticiyi seç" else "Sporcu davet et") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MPremiumTextField(memberQuery, { memberQuery = it.take(60) }, label = "Sporcu ara")
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    if (options.isEmpty()) Text(if (invite && memberQuery.trim().length < 2) "Sporcu bulmak için en az 2 harf yaz." else "Uygun sporcu bulunamadı.")
                    options.take(40).forEach { player ->
                        TextButton(onClick = {
                            if (transfer) {
                                transferTarget = player
                                transfer = false
                            } else {
                                command("community.invite", apiPayload("communityId" to community.id, "userId" to player.s("id")))
                                invite = false
                            }
                        }) { UserText(player.s("name")) }
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { transfer = false; invite = false }) { Text("Kapat") } })
    }
    transferTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { transferTarget = null },
            title = { Text("Yöneticilik devredilsin mi?") },
            text = { Text("${target.s("name")} ${community.name} topluluğunun yeni yöneticisi olacak. Onaylıyor musun?") },
            confirmButton = {
                TextButton(onClick = {
                    command("community.transfer", apiPayload("communityId" to community.id, "userId" to target.s("id")))
                    transferTarget = null
                }) { Text("Devret", color = MColors.Rose) }
            },
            dismissButton = { TextButton(onClick = { transferTarget = null }) { Text("Vazgeç") } }
        )
    }
    if (requests.isNotEmpty()) MCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Topluluk üyelik talepleri", style = MaterialTheme.typography.titleSmall)
        requests.forEach { request ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(players.firstOrNull { it.s("id") == request.s("user_id") }?.s("name") ?: "Sporcu", Modifier.weight(1f))
                MPillActionButton("Onayla", { command("community.review", apiPayload("communityId" to community.id, "userId" to request.s("user_id"), "approve" to true)) }, icon = Icons.Rounded.Check, tone = MPillTone.BRAND, compact = true)
                MPillActionButton("Reddet", { command("community.review", apiPayload("communityId" to community.id, "userId" to request.s("user_id"), "approve" to false)) }, icon = Icons.Rounded.Close, tone = MPillTone.DANGER, compact = true)
            }
        }
    } }
}

@Composable
fun BackendTournamentActions(tournament: TournamentInfo) {
    val backend = LocalBackendRepository.current
    if (tournament.creatorId != DemoData.ME || tournament.status in listOf("Tamamlandı", "İptal edildi")) return
    val snapshot by (backend?.snapshots?.collectAsState() ?: remember { mutableStateOf(null) })
    val liveVenueOptions = remember(snapshot, tournament.city) {
        snapshot?.let(::BackendSnapshot)?.venues.orEmpty()
            .filter { tournament.city.isBlank() || matchesTurkishPlace(it.city, tournament.city) }
            .map { "${it.name} · ${it.area}" }
            .distinct()
    }
    var show by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var editName by remember(tournament.id) { mutableStateOf(tournament.name) }
    var editDates by remember(tournament.id) { mutableStateOf(tournament.dates) }
    var editVenue by remember(tournament.id) { mutableStateOf(tournament.venue.orEmpty()) }
    var editRequirement by remember(tournament.id) { mutableStateOf(tournament.requirement) }
    var editFeeNote by remember(tournament.id) { mutableStateOf(tournament.feeNote) }
    var editPrizeToken by remember(tournament.id) { mutableStateOf(tournament.prizeToken.orEmpty()) }
    var editPrizeCash by remember(tournament.id) { mutableStateOf(tournament.prizeCash.orEmpty()) }
    var editCapacity by remember(tournament.id) { mutableIntStateOf(tournament.capacity) }
    // Until fixtures are drawn the team count can follow the teams that actually registered.
    val capacityOpen = tournament.bracket.isEmpty() && tournament.status.contains("açık", true)
    val capacityChoices = ((if (tournament.isLeague) (2..16).toList() else listOf(2, 4, 8, 16, 32)).filter { it >= tournament.participants } + tournament.capacity).distinct().sorted()
    var date by remember { mutableStateOf(kotlinx.datetime.LocalDate.fromEpochDays(todayDate().toEpochDays() + 1)) }
    var hour by remember { mutableIntStateOf(20) }
    var minute by remember { mutableIntStateOf(0) }
    var venue by remember(tournament.id) { mutableStateOf(tournament.venue.orEmpty()) }
    val command = rememberBackendAction()
    val completeLeague = tournament.isLeague && tournament.bracket.isNotEmpty()
    val latest = tournament.bracket.filter { it.round == tournament.bracket.maxOfOrNull { match -> match.round } }
    val finalReady = !tournament.isLeague && latest.size == 1 && latest.all { it.scoreA != null && it.scoreB != null }
    val ready = if (completeLeague) tournament.bracket.all { it.scoreA != null && it.scoreB != null }
        else if (tournament.bracket.isEmpty()) tournament.participants == tournament.capacity else latest.all { it.scoreA != null && it.scoreB != null }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MPillActionButton(
            text = if (completeLeague) "Ligi sonuçlandır" else if (finalReady) "Şampiyonu kesinleştir" else if (tournament.bracket.isEmpty()) "Fikstürü planla" else "Sonraki turu planla",
            icon = Icons.Rounded.EventNote,
            tone = MPillTone.BRAND,
            compact = true,
            enabled = (!completeLeague && !finalReady) || backend != null && ready,
            onClick = {
                if (backend != null && completeLeague) command("tournament.complete", apiPayload("tournamentId" to tournament.id))
                else if (backend != null && finalReady) command("tournament.schedule", apiPayload("tournamentId" to tournament.id, "startsAtEpochMillis" to (kotlinx.datetime.Clock.System.now().toEpochMilliseconds()+3600000), "venue" to latest.first().venue.ifBlank { tournament.venue ?: "Final sahası" }))
                else show = true
            }
        )
        if (backend?.enabled == true) {
            MPillActionButton(
                text = "Turnuvayı düzenle",
                icon = Icons.Rounded.Edit,
                tone = MPillTone.NEUTRAL,
                compact = true,
                onClick = {
                    editName = tournament.name; editDates = tournament.dates; editVenue = tournament.venue.orEmpty()
                    editRequirement = tournament.requirement; editFeeNote = tournament.feeNote
                    editPrizeToken = tournament.prizeToken.orEmpty(); editPrizeCash = tournament.prizeCash.orEmpty()
                    editCapacity = tournament.capacity
                    editing = true
                }
            )
        }
    }
    if (!ready) Text(if (tournament.bracket.isEmpty()) "Fikstür için ${tournament.participants}/${tournament.capacity} takım kaydı tamamlandı." else "İlerlemek için önceki maçların sonuçları doğrulanmalı.", style = MaterialTheme.typography.bodySmall)
    if (!ready && capacityOpen && backend?.enabled == true && tournament.participants >= 2) Text("Kontenjan dolmadıysa turnuvayı düzenleyip takım sayısını düşürebilirsin.", style = MaterialTheme.typography.bodySmall, color = MColors.Ink600)
    if (show) AlertDialog(onDismissRequest = { show = false }, title = { Text("Turnuva planı") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            EventDateTimeField(date, hour, minute) { d, h, m -> date = d; hour = h; minute = m }
            VenueChoiceField("Tesis / saha", venue, { venue = it.take(160) }, liveVenueOptions, tournament.city)
            Text("İlk turda kayıtların dolması, sonraki turda önceki sonuçların doğrulanması gerekiyor.", style = MaterialTheme.typography.bodySmall)
            if (backend == null) Text("Önizleme planı · fikstür yayınlamak için canlı organizatör hesabın gerekir.", style = MaterialTheme.typography.bodySmall)
        } }, confirmButton = { TextButton(onClick = { show = false; command("tournament.schedule", apiPayload("tournamentId" to tournament.id, "venue" to venue, "startsAtEpochMillis" to eventStartMillis(date, hour, minute))) }, enabled = backend?.authenticated == true && ready && venue.trim().length >= 2 && eventStartMillis(date,hour,minute)>kotlinx.datetime.Clock.System.now().toEpochMilliseconds()+60000) { Text("Planla") } },
        dismissButton = { TextButton(onClick = { show = false }) { Text("Vazgeç") } })
    if (editing) AlertDialog(onDismissRequest = { editing = false }, title = { Text("Turnuvayı düzenle") },
        text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MPremiumTextField(editName, { editName = it.take(100) }, label = "Turnuva adı")
            MPremiumTextField(editDates, { editDates = it.take(80) }, label = "Tarih aralığı")
            if (capacityOpen && capacityChoices.size > 1) MFloatingDropdownBox("Takım sayısı", editCapacity, capacityChoices, { "$it Takım" }, { editCapacity = it }, icon = Icons.Rounded.Groups)
            VenueChoiceField("Tesis / saha", editVenue, { editVenue = it.take(160) }, liveVenueOptions, tournament.city)
            MPremiumTextField(editRequirement, { editRequirement = it.take(300) }, label = "Katılım şartı & kurallar")
            MPremiumTextField(editFeeNote, { editFeeNote = it.take(200) }, label = "Ödül & katılım notu")
        } }, confirmButton = { TextButton(enabled = editName.trim().length >= 3 && editDates.trim().length >= 2, onClick = {
            editing = false
            command("tournament.update", apiPayload(
                "tournamentId" to tournament.id,
                "expectedVersion" to tournament.version,
                "name" to editName.trim(),
                "dates" to editDates.trim(),
                "capacity" to editCapacity.takeIf { capacityOpen && it != tournament.capacity },
                // The format line opens with the team count ("16 Takım · Tek Eleme"); keep it in step.
                "format" to tournament.format.takeIf { capacityOpen && editCapacity != tournament.capacity && Regex("^\\d+ ").containsMatchIn(it) }?.replace(Regex("^\\d+"), editCapacity.toString()),
                "venue" to editVenue.trim().ifBlank { null },
                "requirement" to editRequirement.trim(),
                "prizeToken" to editPrizeToken.trim().ifBlank { null },
                "prizeCash" to editPrizeCash.trim().ifBlank { null },
                "feeNote" to editFeeNote.trim()
            ))
        }) { Text("Kaydet") } }, dismissButton = { TextButton(onClick = { editing = false }) { Text("Vazgeç") } })
}

@Composable
fun BackendTournamentRegistrationActions(tournament: TournamentInfo, registration: TournamentRegistration) {
    val backend = LocalBackendRepository.current ?: return
    if (!backend.enabled || tournament.creatorId != DemoData.ME || !tournament.status.contains("açık", true)) return
    var show by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }
    val command = rememberBackendAction()
    val removed = registration.status == "removed"
    if (registration.status in listOf("joined", "removed")) MPillActionButton(
        text = if (removed) "Yeniden kayda izin ver" else "Takım kaydını kaldır",
        icon = if (removed) Icons.Rounded.RestartAlt else Icons.Rounded.RemoveCircleOutline,
        tone = if (removed) MPillTone.NEUTRAL else MPillTone.DANGER,
        compact = true,
        onClick = { show = true }
    )
    if (show) AlertDialog(onDismissRequest = { show = false }, title = { Text(if (removed) "Yeniden kayıt izni" else "Takım kaydı kaldırılsın mı?") }, text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(if (removed) "${registration.name} otomatik kaydolmaz. Kaptan yeniden kadro seçip başvurur." else "${registration.name} turnuvadan çıkarılır. Kulüp üyelikleri korunur; kaptan ve maç kadrosuna bildirim gider.")
        if (!removed) MPremiumTextField(reason, { reason = it.take(500) }, label = "Gerekçe · en az 10 karakter", singleLine = false, minLines = 2, maxLines = 4)
    } }, confirmButton = { TextButton(onClick = {
        command(if (removed) "tournament.registration.restore" else "tournament.registration.remove", if (removed) apiPayload("tournamentId" to tournament.id, "teamId" to registration.teamId) else apiPayload("tournamentId" to tournament.id, "teamId" to registration.teamId, "reason" to reason.trim()))
        show = false
    }, enabled = removed || reason.trim().length >= 10) { Text(if (removed) "İzin ver" else "Kaydı kaldır", color = if (removed) MColors.BrandDeep else MColors.Rose) } }, dismissButton = { TextButton(onClick = { show = false }) { Text("Vazgeç") } })
}
