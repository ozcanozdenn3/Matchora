package com.matchora.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.matchora.app.data.*
import kotlinx.coroutines.launch
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.*
import com.matchora.app.domain.EventStatus
import com.matchora.app.state.*
import com.matchora.app.ui.theme.MColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ActivitySheet(title: String, subtitle: String, onDismiss: () -> Unit, icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.ManageAccounts, confirmDismiss: () -> Boolean = { true }, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { it != SheetValue.Hidden || confirmDismiss() }),
        modifier = Modifier.statusBarsPadding().padding(top = 12.dp), containerColor = MColors.Canvas,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), dragHandle = { MPremiumSheetHandle() }) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            MSheetHeading(title, subtitle, icon, onDismiss)
            content()
        }
    }
}

@Composable
fun AccountSettingsSheet(privacy: PrivacyPrefs, onPrivacy: (PrivacyPrefs) -> Unit,
    notifications: NotificationPrefs, onNotifications: (NotificationPrefs) -> Unit,
    blockedChats: List<ChatThread>, onUnblock: (String) -> Unit,
    supportRequests: List<SupportRequest>, reports: List<ModerationReport>,
    appLanguageTag: String, onAppLanguageChange: (String) -> Unit,
    onSupport: (String, String, String) -> Unit, onLogout: () -> Unit,
    onRequestDeletion: () -> Unit, onDismiss: () -> Unit) {
    var section by remember { mutableIntStateOf(0) }
    var showModeration by remember { mutableStateOf(false) }
    var showVenueOperator by remember { mutableStateOf(false) }
    var subject by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Teknik sorun") }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
    var deletionRequested by remember { mutableStateOf(false) }
    val repository = LocalBackendRepository.current
    val toastNotifier = LocalToastNotifier.current
    val snapshot by (repository?.snapshots ?: kotlinx.coroutines.flow.MutableStateFlow<kotlinx.serialization.json.JsonObject?>(null)).collectAsState()
    val blockedPeople = remember(snapshot) { snapshot?.let(::blockedPlayerEntries).orEmpty() }
    val command = rememberBackendAction()
    val deletionRequest = snapshot?.get("deletionRequest") as? JsonObject
    val pendingDeletion = deletionRequest?.s("status") == "pending"
    // The day the server will carry the request out; until then it can be withdrawn below.
    val deletionDay = deletionRequest?.l("execute_after")?.takeIf { pendingDeletion && it > 0 }?.let { stamp ->
        com.matchora.app.state.eventDateLabel(kotlinx.datetime.Instant.fromEpochMilliseconds(stamp).toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault()).date)
    }
    var deletionError by remember { mutableStateOf<String?>(null) }
    val deletionScope = rememberCoroutineScope()
    var exporting by remember { mutableStateOf(false) }
    var sessions by remember { mutableStateOf<List<JsonObject>?>(null) }
    ActivitySheet("Hesap ve tercihler", "Spor hayatının kontrolü sende", onDismiss) {
        SettingsGroup("Dil / Language") {
            var languageMenuExpanded by remember { mutableStateOf(false) }
            val selectedLanguage = appLanguageFor(appLanguageTag)
            Text(
                "Uygulamanın görüntüleme dilini seç",
                style = MaterialTheme.typography.bodySmall,
                color = MColors.Ink500
            )
            Box {
                OutlinedButton(
                    onClick = { languageMenuExpanded = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    UserText(selectedLanguage.flag, Modifier.padding(end = 10.dp), style = MaterialTheme.typography.titleMedium)
                    Text(selectedLanguage.label, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ExpandMore, contentDescription = null)
                }
                DropdownMenu(
                    expanded = languageMenuExpanded,
                    onDismissRequest = { languageMenuExpanded = false },
                    modifier = Modifier.heightIn(max = 420.dp)
                ) {
                    supportedAppLanguages.forEach { language ->
                        DropdownMenuItem(
                            text = { Text(language.label) },
                            leadingIcon = { UserText(language.flag, style = MaterialTheme.typography.titleMedium) },
                            onClick = {
                                languageMenuExpanded = false
                                onAppLanguageChange(language.tag)
                            },
                            trailingIcon = if (language.tag == appLanguageTag) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, tint = MColors.BrandDeep) }
                            } else null
                        )
                    }
                }
            }
        }
        MSegmentedControl(listOf("Gizlilik", "Bildirim", "Destek"), section, { section = it })
        when (section) {
            0 -> {
                SettingsSection("Görünürlük", footnote = "Konumun ilçe düzeyinde paylaşılır; canlı kesin konumun profilinde gösterilmez.") {
                    PreferenceRow("Sıralamada görün", "Yerel lig tablolarındaki sporcu kartın", privacy.showInRankings) { onPrivacy(privacy.copy(showInRankings = it)) }
                    SettingsDivider()
                    PreferenceRow("Güvenilirlik puanı", "Sporcu kartında göster", privacy.showReliability) { onPrivacy(privacy.copy(showReliability = it)) }
                    SettingsDivider()
                    PreferenceRow("Puan geçmişi", "Maçlarla oluşan gelişimini paylaş", privacy.showRatingHistory) { onPrivacy(privacy.copy(showRatingHistory = it)) }
                    SettingsDivider()
                    PreferenceRow("Akıllı eşleşme sinyalleri", "Oyun tercihlerini eşleşmede kullan", privacy.chemistrySignals) { onPrivacy(privacy.copy(chemistrySignals = it)) }
                    SettingsDivider()
                    SettingsChoiceRow("Mesaj istekleri", privacy.dmPolicy, listOf("Ortak etkinlik sonrası", "Herkes", "Kapalı"), { it }) { onPrivacy(privacy.copy(dmPolicy = it)) }
                }
                SettingsSection(if (repository?.enabled == true) "Engellenen sporcular" else "Engellenen sohbetler") {
                    if (repository?.enabled == true) {
                        if (blockedPeople.isEmpty()) SettingsEmptyRow("Engellediğin sporcu yok.")
                        blockedPeople.forEachIndexed { index, player ->
                            if (index > 0) SettingsDivider()
                            SettingsActionRow(player.name, "Engeli kaldır") { command("user.block", apiPayload("userId" to player.userId, "blocked" to false)) }
                        }
                    } else {
                        if (blockedChats.isEmpty()) SettingsEmptyRow("Engellediğin sohbet yok.")
                        blockedChats.forEachIndexed { index, thread ->
                            if (index > 0) SettingsDivider()
                            SettingsActionRow(thread.title, "Engeli kaldır") { onUnblock(thread.id) }
                        }
                    }
                }
            }
            1 -> {
                SettingsSection("Bildirim izni") { SettingsNotificationPermissionRow() }
                // The call radius sits under its switch; its note is the footnote of the same card.
                SettingsSection("Maçlar", footnote = if (notifications.emergencyFill) "Güncel yaklaşık konumun varsa bu mesafe uygulanır. Konum yoksa seçtiğin ilçedeki çağrılar gösterilir." else null) {
                    PreferenceRow("Maç hatırlatmaları", "Yaklaşan maçlar ve kadro güncellemeleri", notifications.upcomingMatch) { onNotifications(notifications.copy(upcomingMatch = it)) }
                    SettingsDivider()
                    PreferenceRow("Bekleme listesi", "Açılan kontenjanlar", notifications.waitlist) { onNotifications(notifications.copy(waitlist = it)) }
                    SettingsDivider()
                    PreferenceRow("Acil oyuncu çağrıları", "Yakınındaki eksik kadrolar", notifications.emergencyFill) { onNotifications(notifications.copy(emergencyFill = it)) }
                    if (notifications.emergencyFill) {
                        SettingsDivider()
                        SettingsChoiceRow("Yakındaki acil çağrılar", notifications.emergencyRadiusKm, (listOf(1, 3, 5, 10, 25, 50) + notifications.emergencyRadiusKm).distinct().sorted(), { "En fazla $it km" }) { onNotifications(notifications.copy(emergencyRadiusKm = it)) }
                    }
                }
                SettingsSection("Takım ve sosyal") {
                    PreferenceRow("Meydan okumalar", "Takımın için gelen teklifler", notifications.challenges) { onNotifications(notifications.copy(challenges = it)) }
                    SettingsDivider()
                    PreferenceRow("Sosyal bildirimler", "Mesajlar ve saha anıları", notifications.social) { onNotifications(notifications.copy(social = it)) }
                    SettingsDivider()
                    PreferenceRow("Yeniden maç önerileri", "İkinizin de tekrar oynamak istediği sporcular", notifications.rematch) { onNotifications(notifications.copy(rematch = it)) }
                }
                SettingsSection("Özet ve duyurular") {
                    PreferenceRow("Haftalık spor özeti", "Doğrulanmış maçların ve MMR değişimin", notifications.weeklyDigest) { onNotifications(notifications.copy(weeklyDigest = it)) }
                    SettingsDivider()
                    PreferenceRow("Kampanyalar", "İsteğe bağlı duyuru ve teklifler", notifications.marketing) { onNotifications(notifications.copy(marketing = it)) }
                }
                val quietTimes = remember { (0 until 48).map { slot -> "${(slot / 2).toString().padStart(2, '0')}:${if (slot % 2 == 0) "00" else "30"}" } }
                SettingsSection("Zamanlama", footnote = if (notifications.quietHours && notifications.quietFrom == notifications.quietTo) "Başlangıç ve bitiş aynı olduğunda sessiz saat uygulanmaz." else null) {
                    PreferenceRow("Sessiz saatler", "${notifications.quietFrom} – ${notifications.quietTo}", notifications.quietHours) { onNotifications(notifications.copy(quietHours = it)) }
                    if (notifications.quietHours) {
                        SettingsDivider()
                        SettingsChoiceRow("Sessiz saat başlangıcı", notifications.quietFrom, (quietTimes + notifications.quietFrom).distinct().sorted(), { it }) { onNotifications(notifications.copy(quietFrom = it)) }
                        SettingsDivider()
                        SettingsChoiceRow("Sessiz saat bitişi", notifications.quietTo, (quietTimes + notifications.quietTo).distinct().sorted(), { it }) { onNotifications(notifications.copy(quietTo = it)) }
                    }
                }
            }
            2 -> {
                // The form is one unit: its card, then its button right under it (outside, so no shadow sits inside a card).
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSection("Yeni destek talebi") {
                        SettingsChoiceRow("Konu", category, listOf("Teknik sorun", "Hesap", "Ödeme", "Maç ve güvenlik"), { it }) { category = it }
                        SettingsDivider()
                        SettingsFieldRow("Başlık", subject, { subject = it.take(100) }, placeholder = "Kısaca konuyu belirt")
                        SettingsDivider()
                        SettingsFieldRow("Nasıl yardımcı olalım?", message, { message = it.take(1000) }, placeholder = "Yaşadığın durumu veya talebini detaylıca yaz...", singleLine = false, minLines = 3, maxLines = 5)
                    }
                    MButton("Destek talebini kaydet", { onSupport(subject.trim(), message.trim(), category); subject = ""; message = "" }, enabled = subject.trim().length >= 3 && message.trim().length >= 10)
                }
                SettingsSection("Taleplerin") {
                    if (supportRequests.isEmpty() && reports.isEmpty()) SettingsEmptyRow("Henüz bir talep yok.")
                    supportRequests.forEachIndexed { index, request ->
                        if (index > 0) SettingsDivider()
                        val state = when (request.status) { "resolved" -> "Yanıtlandı"; "rejected" -> "Kapandı"; else -> "İnceleniyor" }
                        SettingsRecordRow(request.subject, request.category, state, request.response)
                    }
                    reports.forEachIndexed { index, report ->
                        if (index > 0 || supportRequests.isNotEmpty()) SettingsDivider()
                        val state = when (report.status) { "resolved" -> "İşlendi"; "dismissed" -> "Kapandı"; else -> "İnceleniyor" }
                        SettingsRecordRow(report.target, report.reason, state, report.resolutionReason)
                    }
                }
                // The history sheets need the server, exactly as the buttons they replace did.
                if (repository != null) SettingsSection("Geçmiş") {
                    SettingsHistoryRow("support", "Tüm destek geçmişi", Icons.Rounded.SupportAgent)
                    SettingsDivider()
                    SettingsHistoryRow("reports", "Tüm şikâyet geçmişi", Icons.Rounded.Flag)
                }
            }
        }
        SettingsSection("Hesap") {
            if (snapshot?.s("role") in listOf("admin", "venue_owner")) {
                SettingsNavRow(
                    title = "Tesis yönetimi",
                    detail = "Saha saatleri, rezervasyonlar ve tesis bilgileri",
                    icon = Icons.Rounded.Stadium,
                    onClick = { showVenueOperator = true }
                )
                SettingsDivider()
            }
            if (repository?.enabled == true) {
                SettingsNavRow(
                    title = if (exporting) "Hazırlanıyor…" else "Verilerimi dışa aktar",
                    icon = Icons.Rounded.Download,
                    onClick = {
                        if (!exporting) deletionScope.launch {
                            exporting = true
                            try {
                                shareAccountExport(repository.exportAccount().toString())
                                toastNotifier?.invoke("Veri dışa aktarıldı", "✓")
                            }
                            catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                            catch (error: Exception) {
                                val msg = (error as? BackendFailure)?.message ?: "Verilerin dışa aktarılamadı."
                                deletionError = msg
                                toastNotifier?.invoke(msg, "⚠️")
                            }
                            finally { exporting = false }
                        }
                    }
                )
                SettingsDivider()
                SettingsNavRow(
                    title = "Açık oturumlarım",
                    icon = Icons.Rounded.Devices,
                    onClick = {
                        deletionScope.launch {
                            runCatching { repository.activeSessions().a("items") }
                                .onSuccess { sessions = it }
                                .onFailure {
                                    val msg = (it as? BackendFailure)?.message ?: "Oturumlar yüklenemedi."
                                    deletionError = msg
                                    toastNotifier?.invoke(msg, "⚠️")
                                }
                        }
                    }
                )
                SettingsDivider()
            }
            SettingsNavRow(
                title = "Oturumu kapat",
                icon = Icons.AutoMirrored.Rounded.Logout,
                onClick = { confirmLogout = true }
            )
        }
        // The destructive row stands alone at the end; withdrawing the request stays attached to it.
        val deletionLocked = if (repository?.enabled == true) pendingDeletion else deletionRequested
        SettingsSection(label = null) {
            SettingsNavRow(
                title = if (deletionLocked) "Hesap silme talebi kaydedildi" else "Hesabımı sil",
                detail = if (deletionLocked) deletionDay?.let { "Silinme tarihi: $it" } else "Hesabın ve kişisel verilerin kalıcı olarak silinir",
                icon = Icons.Rounded.DeleteOutline,
                onClick = { if (!deletionLocked) confirmDelete = true },
                destructive = true,
                enabled = !deletionLocked
            )
            if (pendingDeletion) Row(Modifier.fillMaxWidth().padding(start = SettingsRowTextStart - 8.dp, end = 8.dp, bottom = 8.dp)) {
                SettingsLink("Silme talebini geri çek") { deletionScope.launch {
                    runCatching { repository?.command("account.delete.cancel", com.matchora.app.data.apiPayload(), repository.requestKey("cancel-deletion")) }
                        .onSuccess { toastNotifier?.invoke("Hesap silme talebi geri çekildi", "↩️") }
                        .onFailure {
                            val msg = (it as? BackendFailure)?.message ?: "Silme talebi geri çekilemedi."
                            deletionError = msg
                            toastNotifier?.invoke(msg, "⚠️")
                        }
                } }
            }
        }
    }
    if (showModeration) ModerationSheet { showModeration = false }
    if (showVenueOperator) VenueOperatorSheet { showVenueOperator = false }
    if (confirmLogout) AlertDialog(
        onDismissRequest = { confirmLogout = false },
        title = { Text("Oturum kapatılsın mı?") },
        text = { Text("Tekrar giriş yaparak hesabına ve verilerine erişebilirsin.") },
        confirmButton = { TextButton(onClick = { confirmLogout = false; onLogout() }) { Text("Çıkış Yap", color = MColors.Rose) } },
        dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Vazgeç") } }
    )
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Hesap silme talebi") },
        text = { Text(if (repository?.enabled == true) "Hesabın ve kişisel verilerin sunucuda silinmek üzere sıraya alınır. İşlem tamamlanmadan bu ekrandan talebini geri çekebilirsin. Saklanması gereken işlem kayıtları anonim hesap kimliğiyle tutulur." else "Önizlemede yalnızca talep kaydı oluşturulur.") },
        confirmButton = { TextButton(onClick = { onRequestDeletion(); deletionRequested = true; confirmDelete = false }) { Text("Talep oluştur", color = MColors.Rose) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Vazgeç") } })
    deletionError?.let { error -> AlertDialog(onDismissRequest = { deletionError = null }, title = { Text("İşlem tamamlanamadı") }, text = { Text(error) }, confirmButton = { TextButton(onClick = { deletionError = null }) { Text("Tamam") } }) }
    sessions?.let { items -> AlertDialog(onDismissRequest = { sessions = null }, title = { Text("Açık oturumlar") },
        text = { Column { items.forEach { session -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (session.b("current")) "Bu cihaz" else "Diğer oturum", Modifier.weight(1f))
            if (!session.b("current")) TextButton(onClick = { deletionScope.launch {
                runCatching { repository?.command("account.session.revoke", apiPayload("sessionId" to session.s("id")), repository.requestKey("revoke")) }
                    .onSuccess {
                        sessions = items.filter { it.s("id") != session.s("id") }
                        toastNotifier?.invoke("Oturum kapatıldı", "✓")
                    }.onFailure {
                        val msg = (it as? BackendFailure)?.message ?: "Oturum kapatılamadı."
                        deletionError = msg
                        toastNotifier?.invoke(msg, "⚠️")
                    }
            } }) { Text("Kapat", color = MColors.Rose) }
        } } } }, confirmButton = { TextButton(onClick = { sessions = null }) { Text("Tamam") } }) }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    MCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { Text(title, style = MaterialTheme.typography.titleMedium); content() } }
}

// Every settings row below shares one inset, one gap, one minimum height and one hairline.
private val SettingsRowInset = 16.dp
private val SettingsRowGap = 12.dp
private val SettingsRowIconSize = 32.dp
private val SettingsRowMinHeight = 58.dp
/** Where the text of a row with a leading icon starts. */
private val SettingsRowTextStart = SettingsRowInset + SettingsRowIconSize + SettingsRowGap

/**
 * A quiet label, one card of flat rows and, only where needed, one grey footnote under the card.
 * Label and footnote sit on the same left edge as the row text. The card is the same MCard as the language group.
 */
@Composable
private fun SettingsSection(label: String?, footnote: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label != null) Text(label, Modifier.padding(start = SettingsRowInset, top = 4.dp, end = SettingsRowInset), style = MaterialTheme.typography.labelMedium, color = MColors.Ink500, maxLines = 1, overflow = TextOverflow.Ellipsis)
        MCard(Modifier.fillMaxWidth(), content = content)
        if (footnote != null) Text(footnote, Modifier.padding(horizontal = SettingsRowInset), style = MaterialTheme.typography.bodySmall, color = MColors.Ink500)
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(modifier = Modifier.padding(horizontal = SettingsRowInset), color = MColors.Line)
}

/** Row text: the title stays on one line, the grey detail on at most two. */
@Composable
private fun SettingsRowText(title: String, detail: String?, modifier: Modifier = Modifier, titleColor: Color = MColors.Ink900) {
    Column(modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!detail.isNullOrBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = MColors.Ink500, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Switch row. */
@Composable
private fun PreferenceRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = SettingsRowMinHeight).padding(horizontal = SettingsRowInset),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SettingsRowGap)) {
        SettingsRowText(title, detail, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = MColors.BrandDeep,
                uncheckedThumbColor = MColors.Ink300, uncheckedTrackColor = MColors.SurfaceSunken, uncheckedBorderColor = MColors.Ink200))
    }
}

/** Label on the left, the current choice and a chevron on the right; a tap opens the choices. */
@Composable
private fun <T> SettingsChoiceRow(label: String, selected: T, options: List<T>, optionLabel: (T) -> String, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val requireAccount = LocalRequireAccount.current
    Row(Modifier.fillMaxWidth().clickable { requireAccount { expanded = true } }.heightIn(min = SettingsRowMinHeight).padding(horizontal = SettingsRowInset),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SettingsRowGap)) {
        SettingsRowText(label, null, Modifier.weight(1f))
        Box {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(optionLabel(selected), Modifier.widthIn(max = 160.dp), style = MaterialTheme.typography.titleSmall, color = MColors.BrandDeep, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = MColors.Ink400, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.widthIn(min = 200.dp).heightIn(max = 320.dp)
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(optionLabel(option)) },
                        onClick = {
                            expanded = false
                            onSelect(option)
                        },
                        trailingIcon = if (option == selected) {
                            { Icon(Icons.Rounded.Check, contentDescription = null, tint = MColors.BrandDeep) }
                        } else null
                    )
                }
            }
        }
    }
}

/** Navigation row: icon in a soft tinted square, title, optional detail, chevron. */
@Composable
private fun SettingsNavRow(title: String, icon: ImageVector, onClick: () -> Unit, detail: String? = null, destructive: Boolean = false, enabled: Boolean = true) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).heightIn(min = SettingsRowMinHeight).padding(horizontal = SettingsRowInset),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SettingsRowGap)) {
        Box(Modifier.size(SettingsRowIconSize).clip(RoundedCornerShape(10.dp)).background(if (destructive) MColors.RoseTint else MColors.BrandTint), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = if (destructive) MColors.Rose else MColors.BrandDeep, modifier = Modifier.size(17.dp))
        }
        SettingsRowText(title, detail, Modifier.weight(1f), titleColor = if (destructive) MColors.Rose else MColors.Ink900)
        if (enabled) Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MColors.Ink400, modifier = Modifier.size(18.dp))
    }
}

/** The one link style of the sheet. */
@Composable
private fun SettingsLink(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 8.dp)) {
        Text(text, style = MaterialTheme.typography.titleSmall, color = MColors.BrandDeep, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A name on the left with one text action on the right. */
@Composable
private fun SettingsActionRow(title: String, action: String, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = SettingsRowMinHeight).padding(start = SettingsRowInset, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MColors.Ink900, maxLines = 1, overflow = TextOverflow.Ellipsis)
        SettingsLink(action, onAction)
    }
}

/** Empty state of a group: one grey sentence, no extra box. */
@Composable
private fun SettingsEmptyRow(text: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = SettingsRowMinHeight).padding(horizontal = SettingsRowInset, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MColors.Ink500, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** A support request or report: title with its status as a quiet label, one grey line, then the reply. */
@Composable
private fun SettingsRecordRow(title: String, meta: String, status: String, reply: String?) {
    Column(Modifier.fillMaxWidth().padding(horizontal = SettingsRowInset, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MColors.Ink900, maxLines = 2, overflow = TextOverflow.Ellipsis)
            MBadge(status, textColor = MColors.Ink600, backgroundColor = MColors.SurfaceSunken)
        }
        if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.bodySmall, color = MColors.Ink500, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (reply != null) Text(reply, style = MaterialTheme.typography.bodySmall, color = MColors.Ink700)
    }
}

/** Form field as a flat row: the label, then a borderless input under it. A tap anywhere focuses it. */
@Composable
private fun SettingsFieldRow(label: String, value: String, onValueChange: (String) -> Unit, placeholder: String, singleLine: Boolean = true, minLines: Int = 1, maxLines: Int = 1) {
    val focusRequester = remember { FocusRequester() }
    val interaction = remember { MutableInteractionSource() }
    Column(Modifier.fillMaxWidth().clickable(interactionSource = interaction, indication = null) { focusRequester.requestFocus() }
        .padding(horizontal = SettingsRowInset, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MColors.Ink900, maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MColors.Ink900),
            cursorBrush = SolidColor(MColors.BrandDeep),
            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            decorationBox = { innerTextField ->
                Box(Modifier.fillMaxWidth()) {
                    if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = MColors.Ink400, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
                    innerTextField()
                }
            }
        )
    }
}

/** Opens the full account history; same behaviour as AccountHistoryButton, drawn as a row. */
@Composable
private fun SettingsHistoryRow(kind: String, label: String, icon: ImageVector) {
    val backend = LocalBackendRepository.current ?: return
    val requireAccount = LocalRequireAccount.current
    var open by remember(backend.userId) { mutableStateOf(false) }
    SettingsNavRow(label, icon, onClick = { requireAccount { open = true } })
    if (open) AccountHistorySheet(kind) { open = false }
}

/** Device notification permission check; same behaviour as NotificationPermissionButton, drawn as a row. */
@Composable
private fun SettingsNotificationPermissionRow() {
    var dialogState by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val request = rememberNotificationPermissionRequester { granted ->
        val text = if (granted) "Bildirim izni açık. Bildirim tercihlerini bu ekrandan yönetebilirsin."
        else "Bildirim izni kapalı. İstersen cihaz ayarlarından Matchora bildirimlerini açabilirsin."
        dialogState = granted to text
    }
    SettingsNavRow(
        title = "Cihaz bildirim iznini kontrol et",
        detail = "Maç, kadro ve sohbet bildirimleri için sistem izni",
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MyActivitySheet(events: List<SportEvent>, joinedIds: Set<String>, waitlistedIds: Set<String>,
    pendingRequests: List<JoinRequest>, reservations: List<VenuePayment>, onOpenEvent: (SportEvent) -> Unit,
    onCancelReservation: (VenuePayment) -> Unit, onDismiss: () -> Unit,
    onCreateListingForReservation: ((VenuePayment) -> Unit)? = null, initialSection: Int = 0) {
    val hasServerHistory = LocalBackendRepository.current != null
    var review by remember { mutableStateOf<VenuePayment?>(null) }
    var section by remember { mutableIntStateOf(initialSection.coerceIn(0, 2)) }
    var cancel by remember { mutableStateOf<VenuePayment?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MColors.Canvas, dragHandle = { MPremiumSheetHandle() }) {
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { MSheetHeading("Oyun takvimim", "Maçlar, başvurular ve rezervasyonlar", Icons.Rounded.CalendarMonth, onDismiss) }
            item { MSegmentedControl(listOf("Maçlarım", "Başvurular", "Sahalar"), section, { section = it }) }
            val myEvents = events.filter { if (section == 0) it.id in joinedIds || it.hostId == DemoData.ME else it.id in waitlistedIds || pendingRequests.any { request -> request.eventId == it.id } }
            if (section < 2) {
                if (myEvents.isEmpty()) item { Text(if (section == 0) "Katıldığın maçlar burada görünecek." else "Bekleyen başvurun veya sıra kaydın yok.", color = MColors.Ink500) }
                items(myEvents, key = { it.id }) { event -> MCard(Modifier.fillMaxWidth(), onClick = { onOpenEvent(event) }) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) { Text("${event.displaySportEmoji} ${event.title}", style = MaterialTheme.typography.titleMedium); Text("${event.day} · ${event.time} · ${event.venue}", style = MaterialTheme.typography.bodySmall, color = MColors.Ink500); Text(if (event.id in waitlistedIds) "Bekleme listesi" else if (section == 1) "Kadro yanıtı bekleniyor" else event.status.label, style = MaterialTheme.typography.labelSmall, color = MColors.BrandDeep) }
                        Icon(Icons.Rounded.ChevronRight, "Maçı aç", tint = MColors.Ink500)
                    }
                } }
            } else {
                if (hasServerHistory) item { AccountHistoryButton("reservations", "Tüm rezervasyon geçmişi") }
                if (reservations.isEmpty()) item { Text("Saha rezervasyonların burada görünecek.", color = MColors.Ink500) }
                items(reservations, key = { it.id }) { payment -> MCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(payment.venue, style = MaterialTheme.typography.titleMedium)
                        Text(payment.description, style = MaterialTheme.typography.bodySmall, color = MColors.Ink500)
                        // Until a payment is recorded, what matters is whether the venue has answered.
                        val reservationState = when {
                            payment.status != PaymentStatus.PENDING -> payment.status.label
                            payment.bookingStatus == "confirmed" -> "Onaylandı · tesiste ödenecek"
                            else -> "Tesis onayı bekleniyor"
                        }
                        Text("₺${payment.amountLabel} · ${payment.method} · ${appText(reservationState)}", color = MColors.BrandDeep, style = MaterialTheme.typography.labelMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (payment.bookingStatus == "completed" && payment.status == PaymentStatus.PAID) {
                                MPillActionButton("Tesisi değerlendir", icon = Icons.Rounded.StarOutline, tone = MPillTone.NEUTRAL, compact = true, onClick = { review = payment })
                            }
                            if (payment.status != PaymentStatus.CANCELLED && payment.status != PaymentStatus.REFUNDED && payment.bookingStatus != "completed" && onCreateListingForReservation != null) {
                                MPillActionButton("Bu saat için maç ilanı aç", icon = Icons.Rounded.Add, tone = MPillTone.BRAND, compact = true, onClick = { onCreateListingForReservation(payment) })
                            }
                            if (payment.status == PaymentStatus.PENDING) {
                                MPillActionButton("Rezervasyonu iptal et", icon = Icons.Rounded.Close, tone = MPillTone.DANGER, compact = true, onClick = { cancel = payment })
                            }
                        }
                    }
                } }
            }
        }
    }
    review?.let { VenueReviewEditorSheet(it) { review = null } }
    cancel?.let { payment -> AlertDialog(onDismissRequest = { cancel = null }, title = { Text("Rezervasyon iptal edilsin mi?") }, text = { Text("${payment.venue} rezervasyonunu iptal edeceksin.") }, confirmButton = { TextButton(onClick = { onCancelReservation(payment); cancel = null }) { Text("İptal et", color = MColors.Rose) } }, dismissButton = { TextButton(onClick = { cancel = null }) { Text("Vazgeç") } }) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MatchResultSheet(event: SportEvent, result: MatchResultDraft?, canSubmit: Boolean,
    onSubmit: (MatchResultDraft) -> Unit, onDispute: (String) -> Unit, onDismiss: () -> Unit,
    onConfirm: (() -> Unit)? = null, onOpenFeedback: (() -> Unit)? = null, players: List<Player> = emptyList(), isCheckedIn: Boolean = true) {
    var home by remember(result) { mutableStateOf(result?.homeScore?.toString().orEmpty()) }
    var away by remember(result) { mutableStateOf(result?.awayScore?.toString().orEmpty()) }
    var note by remember(result) { mutableStateOf(result?.note.orEmpty()) }
    var fairPlay by remember(result) { mutableIntStateOf(result?.fairPlay ?: 5) }
    var reason by remember { mutableStateOf("") }
    var editingPending by remember(result) { mutableStateOf(false) }
    val backendMode = LocalBackendRepository.current?.enabled == true
    var homeIds by remember(event.id, result) { mutableStateOf((result?.homeParticipantIds?.takeIf { it.isNotEmpty() } ?: event.homeParticipantIds).toSet()) }
    var awayIds by remember(event.id, result) { mutableStateOf((result?.awayParticipantIds?.takeIf { it.isNotEmpty() } ?: event.awayParticipantIds).toSet()) }
    val sidesReady = homeIds.isNotEmpty() && awayIds.isNotEmpty() && homeIds.size + awayIds.size == event.participantIds.distinct().size
    val submitterOnHome = result?.submittedBy in result?.homeParticipantIds.orEmpty()
    val submitterOnAway = result?.submittedBy in result?.awayParticipantIds.orEmpty()
    val meOnOpposingSide = when {
        submitterOnHome -> DemoData.ME in result?.awayParticipantIds.orEmpty()
        submitterOnAway -> DemoData.ME in result?.homeParticipantIds.orEmpty()
        else -> result?.submittedBy != DemoData.ME
    }
    ActivitySheet("Maç sonucu", event.title, onDismiss, Icons.Rounded.Scoreboard) {
        RatingStatusCard(event.id)
        if (result != null && !editingPending) {
            MFeatureHeader("${result.homeScore} – ${result.awayScore}", when { result.status == "verified" -> "Sonuç doğrulandı"; result.status == "rejected" -> "Sonuç reddedildi"; result.disputed -> "İtiraz kaydı var · inceleme bekleniyor"; else -> "Sonuç bildirildi · doğrulama bekleniyor" }, Icons.Rounded.Scoreboard)
            if (onConfirm != null && result.status == "pending" && result.submittedBy != DemoData.ME && meOnOpposingSide && isCheckedIn && (result.disputeUntil == null || kotlinx.datetime.Clock.System.now().toEpochMilliseconds() <= result.disputeUntil)) MButton("Skoru onaylıyorum", onConfirm, icon = Icons.Rounded.Verified)
            if (backendMode && result.status == "pending" && result.disputeUntil != null && kotlinx.datetime.Clock.System.now().toEpochMilliseconds() > result.disputeUntil)
                Text("Onay süresi doldu; sonuç operatör incelemesini bekliyor.", style = MaterialTheme.typography.bodySmall, color = MColors.Ink500)
            if (result.status == "pending" && result.submittedBy == DemoData.ME && canSubmit) {
                MPillActionButton("Skoru düzenle", { editingPending = true }, icon = Icons.Rounded.Edit, tone = MPillTone.NEUTRAL, compact = true)
            }
            if (isCheckedIn && event.status in setOf(EventStatus.COMPLETED, EventStatus.VERIFIED)) onOpenFeedback?.let { action -> MButton("Saha deneyimini değerlendir", action, isPrimary = false, icon = Icons.Rounded.StarOutline) }
            Text(result.note.ifBlank { "Sonuç notu eklenmedi." }, color = MColors.Ink500)
            if (!backendMode) Text("Fair play değerlendirmen: ${result.fairPlay}/5", style = MaterialTheme.typography.bodySmall)
            if (!result.disputed && result.status == "pending" && (result.disputeUntil == null || kotlinx.datetime.Clock.System.now().toEpochMilliseconds() < result.disputeUntil)) {
                MPremiumTextField(reason, { reason = it.take(500) }, label = "İtiraz gerekçen", singleLine = false, minLines = 2, maxLines = 4)
                MButton("Sonuca itiraz et", { onDispute(reason.trim()) }, enabled = reason.trim().length >= 10, isPrimary = false)
            }
        } else if (canSubmit) {
            Text("Skoru ve iki tarafın kadrosunu kaydet. Maç sayısı, seri ve görevler katılımı doğrulanmış sonuçla güncellenir. Rekabetçi maçta MMR da hesaplanır.", style = MaterialTheme.typography.bodySmall, color = MColors.Ink500)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MPremiumTextField(home, { home = it.filter(Char::isDigit).take(3) }, label = "Ev sahibi", modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                MPremiumTextField(away, { away = it.filter(Char::isDigit).take(3) }, label = "Rakip", modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
            if (backendMode) {
                Text("Maç tarafları", style = MaterialTheme.typography.titleSmall)
                event.participantIds.distinct().forEach { id -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(players.firstOrNull { it.id == id }?.name ?: if (id == DemoData.ME) "Sen" else "Sporcu", Modifier.weight(1f))
                    FilterChip(id in homeIds, { homeIds = homeIds + id; awayIds = awayIds - id }, enabled = !event.isTeamEvent, label = { Text("Ev") })
                    Spacer(Modifier.width(6.dp))
                    FilterChip(id in awayIds, { awayIds = awayIds + id; homeIds = homeIds - id }, enabled = !event.isTeamEvent, label = { Text("Rakip") })
                } }
            } else {
                Text("Fair play", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { (1..5).forEach { score -> FilterChip(fairPlay == score, { fairPlay = score }, label = { Text("$score ★") }, colors = premiumChoiceChipColors()) } }
            }
            MPremiumTextField(note, { note = it.take(500) }, label = "Maç notu · isteğe bağlı", singleLine = false, minLines = 2, maxLines = 4)
            MButton(if (editingPending) "Skoru güncelle" else "Sonucu bildir", { editingPending = false; onSubmit(MatchResultDraft(event.id, home.toInt(), away.toInt(), note.trim(), fairPlay, homeParticipantIds = homeIds.toList(), awayParticipantIds = awayIds.toList())) }, enabled = home.toIntOrNull() != null && away.toIntOrNull() != null && (!backendMode || sidesReady))
            if (editingPending) MPillActionButton("Vazgeç", { editingPending = false }, icon = Icons.Rounded.Close, tone = MPillTone.NEUTRAL, compact = true)
        } else Text(if (backendMode && !isCheckedIn) "Bu maçta saha check-in kaydın bulunmuyor. Sonuç bildirmek ve pasaportuna maç eklenmesi için maç oynanırken katılımını doğrulamalısın." else "Sonuç kaydı tamamlanan veya devam eden maçlarda açılır.", color = MColors.Ink500)
    }
}

@Composable
fun PhotoVerificationSheet(profile: UserProfile, onPhotoRequest: (androidx.compose.ui.graphics.ImageBitmap?, (Boolean) -> Unit) -> Unit, onDismiss: () -> Unit) {
    val backend = LocalBackendRepository.current
    val wire = if (backend != null) backend.snapshots.collectAsState().value else null
    val existingAvatarUploadId = wire?.o("profile")?.s("avatarUploadId")?.ifBlank { null }
    val photoRequests = wire?.a("supportRequests").orEmpty().filter { it.s("category") == "Fotoğraf doğrulaması" }
    val openRequest = photoRequests.firstOrNull { it.s("status") == "open" }
    val rejectedRequest = photoRequests.firstOrNull { it.s("status") == "rejected" }
    var photo by remember { mutableStateOf(profile.avatar) }
    var pickedNewPhoto by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val pick = rememberGalleryPhotoPicker { photo = it; pickedNewPhoto = true; submitted = false }
    val hasPhotoSource = photo != null || existingAvatarUploadId != null
    val blockedByPendingSamePhoto = openRequest != null && !pickedNewPhoto
    ActivitySheet("Fotoğraf doğrulaması", "Sporcu kartını güvenle tamamla", onDismiss, Icons.Rounded.VerifiedUser) {
        Text("Yüzünün net göründüğü, tek başına olduğun bir fotoğraf seç. Seçimin profil fotoğrafın olarak kaydedilir. İnceleme tamamlanmadan doğrulama rozeti verilmez.", style = MaterialTheme.typography.bodySmall, color = MColors.Ink500)
        if (openRequest != null && !pickedNewPhoto) {
            MSubCard {
                Text("Mevcut profil fotoğrafın için doğrulama talebi inceleme bekliyor. Farklı bir fotoğraf yüklemek istersen aşağıdan seçebilirsin.", style = MaterialTheme.typography.bodySmall, color = MColors.BrandDeep, modifier = Modifier.padding(12.dp))
            }
        } else if (rejectedRequest != null && !pickedNewPhoto) {
            MSubCard {
                val reason = rejectedRequest.s("response").ifBlank { null }
                Text("Son doğrulama talebi reddedildi${reason?.let { ": $it" }.orEmpty()}. Yeni bir fotoğraf seçip gönderebilirsin.", style = MaterialTheme.typography.bodySmall, color = MColors.Rose, modifier = Modifier.padding(12.dp))
            }
        }
        val localPhoto = photo
        if (localPhoto != null) {
            androidx.compose.foundation.Image(localPhoto, "İncelemeye eklenecek fotoğraf", Modifier.fillMaxWidth().height(200.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
        } else if (existingAvatarUploadId != null) {
            BackendPhoto(existingAvatarUploadId, "Mevcut profil fotoğrafı", Modifier.fillMaxWidth().height(200.dp))
        }
        MPremiumMenuRow(
            text = if (!hasPhotoSource) "Fotoğraf seç" else "Fotoğrafı değiştir",
            subtitle = "Kamerayla çek veya galeriden net bir portre seç",
            icon = Icons.Rounded.AddAPhoto,
            onClick = { if (!busy) pick() }
        )
        MButton(
            when {
                busy -> "Gönderiliyor…"
                submitted -> "İnceleme talebi kaydedildi"
                blockedByPendingSamePhoto -> "İnceleme bekleniyor"
                else -> "İnceleme talebi oluştur"
            },
            {
                if (hasPhotoSource) {
                    busy = true
                    onPhotoRequest(if (pickedNewPhoto) photo else profile.avatar ?: null) { success ->
                        submitted = success
                        busy = false
                    }
                }
            },
            enabled = hasPhotoSource && !blockedByPendingSamePhoto && !submitted && !busy
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerFeedbackSheet(players: List<Player>, onSubmit: (String, Int, Boolean) -> Unit, onDismiss: () -> Unit) {
    var targetId by remember(players) { mutableStateOf(players.firstOrNull()?.id) }
    var rating by remember(targetId) { mutableIntStateOf(5) }
    var again by remember(targetId) { mutableStateOf(true) }
    ActivitySheet("Saha deneyimin", "Ortak maçtaki sporcuları değerlendir", onDismiss, Icons.Rounded.StarOutline) {
        if (players.isEmpty()) Text("Değerlendirilebilecek başka katılımcı yok.", color = MColors.Ink500)
        else {
            MFloatingDropdownBox("Sporcu", targetId, players.map { it.id }, { userId -> players.firstOrNull { it.id == userId }?.name.orEmpty() }, { targetId = it })
            Text("Fair play", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { (1..5).forEach { score -> FilterChip(rating == score, { rating = score }, label = { Text("$score ★") }, colors = premiumChoiceChipColors()) } }
            Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(again, { again = it }); Text("Tekrar birlikte oynamak isterim") }
            MButton("Değerlendirmeyi kaydet", { targetId?.let { onSubmit(it, rating, again) } }, enabled = targetId != null)
        }
    }
}
