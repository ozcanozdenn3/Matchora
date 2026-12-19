package com.matchora.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.matchora.app.data.*
import com.matchora.app.domain.Sport
import com.matchora.app.state.canonicalTurkishKey
import com.matchora.app.state.label
import com.matchora.app.ui.components.*
import com.matchora.app.ui.theme.MColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonObject

private data class AdminPendingEntry(val label: String, val count: Int, val tab: Int, val section: Int)

private data class AdminActionSpec(
    val title: String,
    val operation: String,
    val payload: JsonObject,
    val field: String? = "reason",
    val label: String = "Gerekçe",
    val minimum: Int = 10,
    val presetText: String = "",
    val presets: List<String> = emptyList(),
    val message: String? = null,
    val destructive: Boolean = false
)

@Composable
fun AdminConsoleScreen(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    focus: Pair<Int, Int>? = null,
    onFocusConsumed: () -> Unit = {},
    unreadNotificationsCount: Int,
    refreshSignal: Int,
    onOpenNotifications: () -> Unit,
    onOpenVenueOperator: () -> Unit,
    onSwitchToApp: () -> Unit = {},
    onLogout: () -> Unit
) {
    val backend = LocalBackendRepository.current ?: return
    val wire by backend.snapshots.collectAsState()
    val toast = LocalToastNotifier.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var data by remember { mutableStateOf<JsonObject?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var localFilter by remember(selectedTab) { mutableStateOf("") }
    var subFilterTab0 by remember { mutableIntStateOf(1) }
    var subFilterTab1 by remember { mutableIntStateOf(1) }
    var subFilterTab2 by remember { mutableIntStateOf(1) }
    var systemSection by remember { mutableIntStateOf(0) }
    LaunchedEffect(focus) {
        val target = focus ?: return@LaunchedEffect
        when (target.first) {
            0 -> subFilterTab0 = target.second
            1 -> subFilterTab1 = target.second
            2 -> subFilterTab2 = target.second
            else -> systemSection = target.second
        }
        onFocusConsumed()
    }
    var userRoleFilter by remember { mutableStateOf("all") }
    var visibleUserLimit by remember { mutableIntStateOf(30) }
    var localRefresh by remember { mutableIntStateOf(0) }
    var activeAction by remember { mutableStateOf<AdminActionSpec?>(null) }
    var tokenTarget by remember { mutableStateOf<JsonObject?>(null) }
    var previewUploadId by remember { mutableStateOf<String?>(null) }
    var pendingFlagConfirm by remember { mutableStateOf<Pair<String, String>?>(null) }
    var confirmLogout by remember { mutableStateOf(false) }

    fun copyToClipboard(label: String, value: String) {
        if (value.isBlank()) return
        clipboard.setText(AnnotatedString(value))
        toast?.invoke("$label kopyalandı", "✓")
    }

    LaunchedEffect(backend, backend.userId, refreshSignal, localRefresh, searchQuery) {
        if (searchQuery.isNotBlank()) kotlinx.coroutines.delay(300)
        loading = true
        error = null
        try {
            data = backend.adminInbox(searchQuery)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            error = friendlyErrorMessage(failure, "Yönetim verileri yüklenemedi.")
        } finally {
            loading = false
        }
    }

    val photos = remember(data) { data?.a("photos").orEmpty() }
    val support = remember(data) { data?.a("support").orEmpty() }
    val reports = remember(data) { data?.a("reports").orEmpty() }
    val memories = remember(data) { data?.a("memories").orEmpty() }
    val venueApps = remember(data) { data?.a("venueApplications").orEmpty() }
    val reviews = remember(data) { data?.a("reviews").orEmpty() }
    val results = remember(data) { data?.a("results").orEmpty() }
    val userDirectory = remember(data) { data?.a("userDirectory").orEmpty() }
    val users = userDirectory
    val featureFlags = remember(data) { data?.a("featureFlags").orEmpty() }
    val announcements = remember(data) { data?.a("announcements").orEmpty() }
    val outboxFailures = remember(data) { data?.a("outboxFailures").orEmpty() }
    val identityDeletions = remember(data) { data?.a("identityDeletions").orEmpty() }
    val deletionRequests = remember(data) { data?.a("deletionRequests").orEmpty() }
    val recentAudit = remember(data) { data?.a("recentAudit").orEmpty() }
    val legalDocs = remember(data) { data?.o("legalDocuments") ?: JsonObject(emptyMap()) }

    val needle = remember(localFilter) { canonicalTurkishKey(localFilter) }
    val filteredPhotos = remember(photos, needle) {
        if (needle.isBlank()) photos else photos.filter {
            matchesAdminNeedle(needle, it.s("requesterName"), it.s("requesterCity"), it.s("requesterArea"), it.s("requesterPhone"), it.s("id"))
        }
    }
    val filteredSupport = remember(support, needle) {
        if (needle.isBlank()) support else support.filter {
            matchesAdminNeedle(needle, it.s("subject"), it.s("message"), it.s("category"), it.s("requesterName"), it.s("requesterPhone"), it.s("requesterEmail"))
        }
    }
    val filteredReports = remember(reports, needle) {
        if (needle.isBlank()) reports else reports.filter {
            val ctx = it.o("context")
            matchesAdminNeedle(needle, it.s("reason"), it.s("details"), it.s("target_type"), it.s("reporterName"), ctx.s("title"), ctx.s("description"))
        }
    }
    val filteredMemories = remember(memories, needle) {
        if (needle.isBlank()) memories else memories.filter {
            matchesAdminNeedle(needle, it.s("authorName"), it.s("caption"), it.s("sport"), it.s("venue"), it.s("city"), it.s("area"))
        }
    }
    val filteredVenueApps = remember(venueApps, needle) {
        if (needle.isBlank()) venueApps else venueApps.filter {
            matchesAdminNeedle(needle, it.s("name"), it.s("applicantName"), it.s("applicantPhone"), it.s("city"), it.s("area"), it.s("address"))
        }
    }
    val filteredReviews = remember(reviews, needle) {
        if (needle.isBlank()) reviews else reviews.filter {
            matchesAdminNeedle(needle, it.s("venueName"), it.s("reviewerName"), it.s("comment"))
        }
    }
    val filteredResults = remember(results, needle) {
        if (needle.isBlank()) results else results.filter {
            matchesAdminNeedle(needle, it.s("eventTitle"), it.s("submitterName"), it.s("disputedByName"), it.s("disputeReason"))
        }
    }
    val filteredUsers = remember(users, userRoleFilter) {
        when (userRoleFilter) {
            "active" -> users.filter { it.s("status") == "active" }
            "suspended" -> users.filter { it.s("status") == "suspended" }
            "venue_owner" -> users.filter { it.s("role") == "venue_owner" }
            "admin" -> users.filter { it.s("role") == "admin" }
            else -> users
        }
    }
    val shownUsers = remember(filteredUsers, visibleUserLimit) { filteredUsers.take(visibleUserLimit) }

    val badgeTab0 = photos.size + support.size
    val badgeTab1 = reports.size + memories.size
    val badgeTab2 = venueApps.size + reviews.size + results.size
    val failedIdentityDeletions = identityDeletions.count { it.i("attempts") > 0 }
    val badgeTab3 = outboxFailures.size + failedIdentityDeletions
    val totalPending = badgeTab0 + badgeTab1 + badgeTab2 + badgeTab3
    val pendingBreakdown = listOf(
        AdminPendingEntry("Fotoğraf doğrulama", photos.size, 0, 1),
        AdminPendingEntry("Destek talebi", support.size, 0, 2),
        AdminPendingEntry("Şikâyet", reports.size, 1, 1),
        AdminPendingEntry("Anı incelemesi", memories.size, 1, 2),
        AdminPendingEntry("Tesis başvurusu", venueApps.size, 2, 1),
        AdminPendingEntry("Tesis yorumu", reviews.size, 2, 2),
        AdminPendingEntry("Skor itirazı", results.size, 2, 3),
        AdminPendingEntry("Gönderilemeyen bildirim", outboxFailures.size, 3, 0),
        AdminPendingEntry("Hesap temizleme hatası", failedIdentityDeletions, 3, 0)
    ).filter { it.count > 0 }

    fun toggleFeatureFlag(flagName: String, label: String, target: Boolean) {
        scope.launch {
            try {
                backend.command("admin.feature.set", apiPayload("name" to flagName, "enabled" to target), backend.requestKey("flag-$flagName"))
                toast?.invoke(if (target) "$label açıldı" else "$label kapatıldı", if (target) "✓" else "ℹ️")
                localRefresh++
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: Exception) {
                toast?.invoke(friendlyErrorMessage(e, "Ayar değiştirilemedi."), "⚠️")
            }
        }
    }

    Scaffold(
        containerColor = MColors.Canvas,
        topBar = {
            AdminTopBar(
                totalPending = totalPending,
                pendingBreakdown = pendingBreakdown,
                onOpenPending = { entry ->
                    onSelectTab(entry.tab)
                    when (entry.tab) {
                        0 -> subFilterTab0 = entry.section
                        1 -> subFilterTab1 = entry.section
                        2 -> subFilterTab2 = entry.section
                        else -> systemSection = entry.section
                    }
                },
                unreadNotifications = unreadNotificationsCount,
                loading = loading,
                onSwitchToApp = onSwitchToApp,
                onRefresh = { localRefresh++ },
                onNotifications = onOpenNotifications,
                onVenueOperator = onOpenVenueOperator,
                onLogout = { confirmLogout = true }
            )
        },
        bottomBar = {
            AdminBottomBar(
                selectedTab = selectedTab,
                onSelectTab = onSelectTab,
                badges = listOf(badgeTab0, badgeTab1, badgeTab2, badgeTab3)
            )
        }
    ) { paddingValues ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (loading) {
                item {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = MColors.Brand)
                }
            }
            error?.let { err ->
                item {
                    MCard(borderColor = MColors.Rose.copy(alpha = 0.4f), backgroundColor = Color(0xFFFFF1F2)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(err, color = MColors.Rose, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            MPillActionButton("Tekrar Dene", { localRefresh++ }, icon = Icons.Rounded.Refresh, tone = MPillTone.DANGER, compact = true)
                        }
                    }
                }
            }

            when (selectedTab) {
                // 0. TALEPLER: Fotoğraf Doğrulama + Destek
                0 -> {
                    item {
                        AdminFilterControls(
                            query = localFilter,
                            onQueryChange = { localFilter = it },
                            placeholder = "İsim, telefon, konu veya şehirde ara…",
                            filters = listOf(
                                Triple(1, "Fotoğraf", photos.size),
                                Triple(2, "Destek", support.size)
                            ),
                            selectedFilter = subFilterTab0,
                            onSelectFilter = { subFilterTab0 = it }
                        )
                    }

                    if (subFilterTab0 == 0 || subFilterTab0 == 1) {
                        if (filteredPhotos.isEmpty() && !loading) {
                            item { AdminEmptyState(if (needle.isNotBlank()) "Aramanla eşleşen fotoğraf talebi yok." else "İnceleme bekleyen profil fotoğrafı yok.") }
                        }
                        items(filteredPhotos, key = { "photo_${it.s("id")}" }) { req ->
                            AdminPhotoVerificationCard(
                                req = req,
                                onCopyPhone = { copyToClipboard("Telefon", it) },
                                onZoomPhoto = { previewUploadId = it },
                                onApprove = {
                                    activeAction = AdminActionSpec(
                                        title = "Fotoğraf Doğrulamasını Onayla",
                                        operation = "admin.verification.photo",
                                        payload = apiPayload("userId" to req.s("user_id"), "uploadId" to req.s("uploadId"), "requestId" to req.s("id"), "approved" to true),
                                        label = "Karar gerekçesi",
                                        minimum = 3,
                                        presetText = "Profil fotoğrafın net ve topluluk kurallarına uygun.",
                                        presets = listOf(
                                            "Profil fotoğrafın net ve topluluk kurallarına uygun.",
                                            "Kimlik doğrulama kriterleri sağlandı, rozetin tanımlandı."
                                        )
                                    )
                                },
                                onReject = {
                                    // Without a readable photo id the verification handler cannot run; close the request itself.
                                    val hasPhoto = req.s("uploadId").isNotBlank()
                                    activeAction = AdminActionSpec(
                                        title = "Fotoğraf Doğrulamasını Reddet",
                                        operation = if (hasPhoto) "admin.verification.photo" else "admin.support.resolve",
                                        payload = if (hasPhoto) apiPayload("userId" to req.s("user_id"), "uploadId" to req.s("uploadId"), "requestId" to req.s("id"), "approved" to false)
                                        else apiPayload("requestId" to req.s("id"), "status" to "rejected"),
                                        field = if (hasPhoto) "reason" else "response",
                                        label = "Red gerekçesi",
                                        minimum = 3,
                                        presetText = "Yüzünün net göründüğü aydınlık bir profil fotoğrafı yüklemelisin.",
                                        presets = listOf(
                                            "Yüzünün net göründüğü aydınlık bir profil fotoğrafı yüklemelisin.",
                                            "Güneş gözlüğü, maske veya uzak çekim nedeniyle yüz seçilemiyor.",
                                            "Başka bir kişiye veya gerçek olmayan görsele izin verilmiyor."
                                        ),
                                        destructive = true
                                    )
                                }
                            )
                        }
                    }

                    if (subFilterTab0 == 0 || subFilterTab0 == 2) {
                        if (filteredSupport.isEmpty() && !loading) {
                            item { AdminEmptyState(if (needle.isNotBlank()) "Aramanla eşleşen destek talebi yok." else "Açık destek talebi yok.") }
                        }
                        items(filteredSupport, key = { "support_${it.s("id")}" }) { req ->
                            AdminSupportCard(
                                req = req,
                                onCopyPhone = { copyToClipboard("Telefon", it) },
                                onResolve = {
                                    activeAction = AdminActionSpec(
                                        title = "Destek Talebini Yanıtla",
                                        operation = "admin.support.resolve",
                                        payload = apiPayload("requestId" to req.s("id"), "status" to "resolved"),
                                        field = "response",
                                        label = "Kullanıcıya yanıt",
                                        minimum = 3,
                                        presetText = "Talebin incelendi ve çözüme kavuşturuldu.",
                                        presets = listOf(
                                            "Talebin incelendi ve çözüme kavuşturuldu.",
                                            "İlgili hesap ve işlem kontrol edildi; sorunun giderildi.",
                                            "Geri bildirimin için teşekkürler, gerekli düzenleme yapıldı."
                                        )
                                    )
                                },
                                onReject = {
                                    activeAction = AdminActionSpec(
                                        title = "Destek Talebini Kapat",
                                        operation = "admin.support.resolve",
                                        payload = apiPayload("requestId" to req.s("id"), "status" to "rejected"),
                                        field = "response",
                                        label = "Kapanış gerekçesi",
                                        minimum = 3,
                                        presetText = "Talep kapsamındaki bilgilendirme yapıldı ve kayıt kapatıldı.",
                                        presets = listOf(
                                            "Eksik bilgi nedeniyle işlem yapılamadı; detaylarla yeniden yazabilirsin.",
                                            "Bu konuyla ilgili mevcut aktif kaydın bulunduğu için talep kapatıldı."
                                        ),
                                        destructive = true
                                    )
                                }
                            )
                        }
                    }
                }

                // 1. MODERASYON: Şikayet Bildirimleri + Düzenlenmiş / Bekleyen Anılar
                1 -> {
                    item {
                        AdminFilterControls(
                            query = localFilter,
                            onQueryChange = { localFilter = it },
                            placeholder = "Şikâyet nedeni, bildiren, anı veya sahada ara…",
                            filters = listOf(
                                Triple(1, "Şikâyet", reports.size),
                                Triple(2, "Anılar", memories.size)
                            ),
                            selectedFilter = subFilterTab1,
                            onSelectFilter = { subFilterTab1 = it }
                        )
                    }

                    if (subFilterTab1 == 0 || subFilterTab1 == 1) {
                        if (filteredReports.isEmpty() && !loading) {
                            item { AdminEmptyState(if (needle.isNotBlank()) "Aramanla eşleşen şikâyet yok." else "Açık şikâyet bildirimi bulunmuyor.") }
                        }
                        items(filteredReports, key = { "rep_${it.s("id")}" }) { report ->
                            AdminReportCard(
                                report = report,
                                onZoomPhoto = { previewUploadId = it },
                                onResolve = {
                                    activeAction = AdminActionSpec(
                                        title = "Şikâyeti Onayla & İşleme Al",
                                        operation = "admin.report.resolve",
                                        payload = apiPayload("reportId" to report.s("id"), "status" to "resolved"),
                                        label = "Karar gerekçesi",
                                        minimum = 10,
                                        presetText = "Bildirilen içerik incelendi ve moderasyon işlemi uygulandı.",
                                        presets = listOf(
                                            "Bildirilen içerik incelendi ve moderasyon işlemi uygulandı.",
                                            "Topluluk kurallarına aykırı davranış tespit edildi ve uyarı işlendi."
                                        )
                                    )
                                },
                                onDismissReport = {
                                    activeAction = AdminActionSpec(
                                        title = "Şikâyeti Reddet (İhlal Yok)",
                                        operation = "admin.report.resolve",
                                        payload = apiPayload("reportId" to report.s("id"), "status" to "dismissed"),
                                        label = "Karar gerekçesi",
                                        minimum = 10,
                                        presetText = "İçerik incelendi ancak topluluk kurallarına aykırılık görülmedi.",
                                        presets = listOf(
                                            "İçerik incelendi ancak topluluk kurallarına aykırılık görülmedi.",
                                            "Mevcut kanıtlar ihlal oluşturmadığından bildirim kapatıldı."
                                        ),
                                        destructive = true
                                    )
                                },
                                onRejectMemory = { memoryId ->
                                    activeAction = AdminActionSpec(
                                        title = "Bildirilen Anıyı Yayından Kaldır (Düzenlemeye Düşür)",
                                        operation = "admin.memory.review",
                                        payload = apiPayload("memoryId" to memoryId, "approved" to false),
                                        label = "Kullanıcıya iletilecek red gerekçesi",
                                        minimum = 3,
                                        presetText = "Paylaşım topluluk kuralları gereği reddedildi. Düzenleyip yeniden gönderebilirsin.",
                                        destructive = true
                                    )
                                },
                                selfId = backend.userId.orEmpty(),
                                onSuspendOwner = { ownerId ->
                                    activeAction = AdminActionSpec(
                                        title = "İçerik Sahibini Askıya Al",
                                        operation = "admin.user.status",
                                        payload = apiPayload("userId" to ownerId, "status" to "suspended"),
                                        label = "Askıya alma gerekçesi",
                                        minimum = 10,
                                        presetText = "Topluluk kurallarını ihlal eden içerik nedeniyle geçici askıya alındı.",
                                        presets = listOf(
                                            "Topluluk kurallarını ihlal eden içerik nedeniyle geçici askıya alındı.",
                                            "Tekrarlayan taciz veya hakaret bildirimi sebebiyle erişim kısıtlandı."
                                        ),
                                        destructive = true
                                    )
                                },
                                onRemoveContent = {
                                    activeAction = AdminActionSpec(
                                        title = "Bildirilen İçeriği Kaldır",
                                        operation = "admin.content.remove",
                                        payload = apiPayload("reportId" to report.s("id")),
                                        label = "Moderasyon gerekçesi",
                                        minimum = 10,
                                        message = when (report.s("target_type")) {
                                            "memory" -> "Anı kalıcı olarak silinir, sahibine bildirilir ve şikâyet kapatılır. Bu işlem geri alınamaz."
                                            "message" -> "Mesaj tüm katılımcılardan kaldırılır, sahibine bildirilir ve şikâyet kapatılır."
                                            "thread" -> "Bu sohbetteki tüm mesajlar herkes için silinir. Bu işlem geri alınamaz."
                                            "team" -> "Kulüp arşivlenir, tüm üyeler çıkarılır ve bekleyen teklifler iptal edilir."
                                            "event" -> "İlan iptal edilir ve sahibine bildirilir."
                                            "venue" -> "Tesis yayından kaldırılır ve rezervasyonu olmayan açık saatleri iptal edilir."
                                            "venue_review" -> "Yorum yayından kaldırılır ve sahibine bildirilir."
                                            else -> null
                                        },
                                        presetText = "Topluluk kurallarına aykırı içerik moderasyon ekibince kaldırıldı.",
                                        presets = listOf(
                                            "Topluluk kurallarına aykırı içerik moderasyon ekibince kaldırıldı.",
                                            "Uygunsuz dil veya yanıltıcı bilgi sebebiyle içerik yayından kaldırıldı."
                                        ),
                                        destructive = true
                                    )
                                }
                            )
                        }
                    }

                    if (subFilterTab1 == 0 || subFilterTab1 == 2) {
                        if (filteredMemories.isEmpty() && !loading) {
                            item { AdminEmptyState(if (needle.isNotBlank()) "Aramanla eşleşen saha anısı yok." else "İnceleme bekleyen saha anısı yok.") }
                        }
                        items(filteredMemories, key = { "mem_${it.s("id")}" }) { memory ->
                            AdminPendingMemoryCard(
                                memory = memory,
                                onZoomPhoto = { previewUploadId = it },
                                onApprove = {
                                    activeAction = AdminActionSpec(
                                        title = "Anıyı Onayla & Yayınla",
                                        operation = "admin.memory.review",
                                        payload = apiPayload("memoryId" to memory.s("id"), "approved" to true),
                                        label = "Karar notu",
                                        minimum = 3,
                                        presetText = "Paylaşım kurallara uygun görülerek yayınlandı.",
                                        presets = listOf(
                                            "Paylaşım kurallara uygun görülerek yayınlandı.",
                                            "Düzenleme incelendi ve anı vitrine yeniden eklendi."
                                        )
                                    )
                                },
                                onReject = {
                                    activeAction = AdminActionSpec(
                                        title = "Anıyı Reddet",
                                        operation = "admin.memory.review",
                                        payload = apiPayload("memoryId" to memory.s("id"), "approved" to false),
                                        label = "Red gerekçesi",
                                        minimum = 3,
                                        presetText = "Görsel veya açıklama topluluk kurallarına uygun değil.",
                                        presets = listOf(
                                            "Görsel veya açıklama topluluk kurallarına uygun değil.",
                                            "Net olmayan veya spor dışı görsel tespit edildi."
                                        ),
                                        destructive = true
                                    )
                                },
                                onDelete = {
                                    activeAction = AdminActionSpec(
                                        title = "Anıyı Kalıcı Sil",
                                        operation = "memory.delete",
                                        payload = apiPayload("memoryId" to memory.s("id")),
                                        field = null,
                                        message = "Paylaşım kalıcı olarak silinir.",
                                        destructive = true
                                    )
                                }
                            )
                        }
                    }
                }

                // 2. TESİS & MAÇ: Başvurular, Değerlendirmeler, Skor İtirazları
                2 -> {
                    item {
                        MButton("Tesis Operatör Panelini Aç", onOpenVenueOperator, icon = Icons.Rounded.Storefront, isPrimary = false)
                    }
                    item {
                        AdminFilterControls(
                            query = localFilter,
                            onQueryChange = { localFilter = it },
                            placeholder = "Tesis, başvuran, şehir, maç veya yorum ara…",
                            filters = listOf(
                                Triple(1, "Başvuru", venueApps.size),
                                Triple(2, "Yorum", reviews.size),
                                Triple(3, "Skor", results.size)
                            ),
                            selectedFilter = subFilterTab2,
                            onSelectFilter = { subFilterTab2 = it }
                        )
                    }

                    if (subFilterTab2 == 0 || subFilterTab2 == 1) {
                        if (filteredVenueApps.isEmpty() && !loading) {
                            item { AdminEmptyState(if (needle.isNotBlank()) "Aramanla eşleşen tesis başvurusu yok." else "Bekleyen tesis başvurusu yok.") }
                        }
                        items(filteredVenueApps, key = { "vapp_${it.s("id")}" }) { app ->
                            AdminVenueApplicationCard(
                                app = app,
                                onCopyPhone = { copyToClipboard("Telefon", it) },
                                onZoomPhoto = { previewUploadId = it },
                                onApprove = {
                                    activeAction = AdminActionSpec(
                                        title = "Tesis Başvurusunu Onayla",
                                        operation = "admin.venue.application.review",
                                        payload = apiPayload("applicationId" to app.s("id"), "expectedVersion" to app.i("version", 1), "approve" to true),
                                        field = "response",
                                        label = "Onay yanıtı",
                                        minimum = 3,
                                        presetText = "Tesis bilgileriniz doğrulandı ve yayına alındı.",
                                        presets = listOf(
                                            "Tesis bilgileriniz doğrulandı ve yayına alındı.",
                                            "İşletmeci yetkiniz tanımlandı; saha saatlerinizi ekleyebilirsiniz."
                                        )
                                    )
                                },
                                onReject = {
                                    activeAction = AdminActionSpec(
                                        title = "Tesis Başvurusunu Reddet",
                                        operation = "admin.venue.application.review",
                                        payload = apiPayload("applicationId" to app.s("id"), "expectedVersion" to app.i("version", 1), "approve" to false),
                                        field = "response",
                                        label = "Red yanıtı",
                                        minimum = 3,
                                        presetText = "Tesis adresi veya doğrulama bilgileri eksik.",
                                        presets = listOf(
                                            "Tesis adresi veya doğrulama bilgileri eksik.",
                                            "Görseller veya işletme iletişim bilgileri doğrulanamadı."
                                        ),
                                        destructive = true
                                    )
                                }
                            )
                        }
                    }

                    if (subFilterTab2 == 0 || subFilterTab2 == 2) {
                        if (filteredReviews.isEmpty() && !loading) {
                            item { AdminEmptyState(if (needle.isNotBlank()) "Aramanla eşleşen yorum yok." else "Onay bekleyen tesis değerlendirmesi yok.") }
                        }
                        items(filteredReviews, key = { "rev_${it.s("id")}" }) { review ->
                            AdminVenueReviewCard(
                                review = review,
                                onApprove = {
                                    activeAction = AdminActionSpec(
                                        title = "Değerlendirmeyi Yayınla",
                                        operation = "admin.venue.review",
                                        payload = apiPayload("reviewId" to review.s("id"), "approved" to true),
                                        label = "Karar gerekçesi",
                                        minimum = 10,
                                        presetText = "Doğrulanmış rezervasyon değerlendirmesi yayınlandı.",
                                        presets = listOf(
                                            "Doğrulanmış rezervasyon değerlendirmesi yayınlandı.",
                                            "Yorum topluluk kurallarına uygun görülerek onaylandı."
                                        )
                                    )
                                },
                                onReject = {
                                    activeAction = AdminActionSpec(
                                        title = "Değerlendirmeyi Reddet",
                                        operation = "admin.venue.review",
                                        payload = apiPayload("reviewId" to review.s("id"), "approved" to false),
                                        label = "Red gerekçesi",
                                        minimum = 10,
                                        presetText = "Yorum içerik standartlarına uygun bulunmadı.",
                                        presets = listOf(
                                            "Yorum içerik standartlarına uygun bulunmadı.",
                                            "Hakaret veya spam içermesi nedeniyle değerlendirme reddedildi."
                                        ),
                                        destructive = true
                                    )
                                }
                            )
                        }
                    }

                    if (subFilterTab2 == 0 || subFilterTab2 == 3) {
                        if (filteredResults.isEmpty() && !loading) {
                            item { AdminEmptyState(if (needle.isNotBlank()) "Aramanla eşleşen skor itirazı yok." else "İnceleme bekleyen skor veya itiraz yok.") }
                        }
                        items(filteredResults, key = { "res_${it.s("event_id")}" }) { result ->
                            AdminResultCard(
                                result = result,
                                onApprove = {
                                    activeAction = AdminActionSpec(
                                        title = "Skoru Onayla & Sonuçlandır",
                                        operation = "admin.result.resolve",
                                        payload = apiPayload("eventId" to result.s("event_id"), "approve" to true),
                                        label = "İnceleme gerekçesi",
                                        minimum = 10,
                                        presetText = "Katılım ve skor kayıtları operatör tarafından doğrulandı.",
                                        presets = listOf(
                                            "Katılım ve skor kayıtları operatör tarafından doğrulandı.",
                                            "İtiraz incelendi; girilen maç sonucu geçerli kabul edildi."
                                        )
                                    )
                                },
                                onReject = {
                                    activeAction = AdminActionSpec(
                                        title = "Skoru Reddet (Geçersiz Say)",
                                        operation = "admin.result.resolve",
                                        payload = apiPayload("eventId" to result.s("event_id"), "approve" to false),
                                        label = "Red gerekçesi",
                                        minimum = 10,
                                        presetText = "Skor kanıtları ve taraf beyanları uyuşmuyor.",
                                        presets = listOf(
                                            "Skor kanıtları ve taraf beyanları uyuşmuyor.",
                                            "Maç tamamlanmadığı veya tutarsız bildirim olduğu için geçersiz sayıldı."
                                        ),
                                        destructive = true
                                    )
                                }
                            )
                        }
                    }
                }

                // 3. SİSTEM: Alt sekmeli yapı (Kuyruk & Silme | Kullanıcılar | Ayarlar & Duyuru | Denetim İzi)
                3 -> {
                    item {
                        AdminSubFilterRow(
                            options = listOf(
                                Triple(0, "Kuyruk & Silme", badgeTab3 + deletionRequests.size),
                                Triple(1, "Kullanıcılar", users.size),
                                Triple(2, "Ayarlar & Duyuru", featureFlags.size),
                                Triple(3, "Denetim İzi", recentAudit.size)
                            ),
                            selected = systemSection,
                            onSelect = { systemSection = it }
                        )
                    }

                    when (systemSection) {
                        0 -> {
                            if (deletionRequests.isEmpty() && outboxFailures.isEmpty() && identityDeletions.isEmpty() && !loading) {
                                item { AdminEmptyState("Bekleyen hesap silme talebi, bildirim hatası veya kimlik temizleme işi yok.") }
                            }
                            items(deletionRequests, key = { "delreq_${it.s("userId")}" }) { req ->
                                MCard {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text("Bekleyen hesap silme talebi · ${req.s("name")}", fontWeight = FontWeight.Bold)
                                            Text("İnfaz: ${formatAdminTimestamp(req.l("executeAfter"))} · Talep: ${formatAdminTimestamp(req.l("createdAt"))}", style = MaterialTheme.typography.bodySmall, color = MColors.Ink600)
                                            if (req.s("phone").isNotBlank()) {
                                                Text(req.s("phone"), style = MaterialTheme.typography.labelSmall, color = MColors.Ink500)
                                            }
                                        }
                                        Text("Süre dolduğunda hesap kendiliğinden silinir; işlem yapman gerekmez.", style = MaterialTheme.typography.labelSmall, color = MColors.Ink500)
                                        if (req.s("userId") != backend.userId) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            MPillActionButton(
                                                "Hemen Sil",
                                                {
                                                    activeAction = AdminActionSpec(
                                                        title = "Hesabı Hemen Sil",
                                                        operation = "admin.deletion.resolve",
                                                        payload = apiPayload("userId" to req.s("userId"), "approve" to true),
                                                        minimum = 3,
                                                        presetText = "Kullanıcının talebi üzerine hesap silme süreci hemen tamamlandı.",
                                                        message = "Bekleyen hesap silme talebi bekleme süresi dolmadan hemen işlenir.",
                                                        destructive = true
                                                    )
                                                },
                                                icon = Icons.Rounded.DeleteForever,
                                                tone = MPillTone.DANGER,
                                                compact = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            MPillActionButton(
                                                "Talebi İptal Et",
                                                {
                                                    activeAction = AdminActionSpec(
                                                        title = "Silme Talebini İptal Et",
                                                        operation = "admin.deletion.resolve",
                                                        payload = apiPayload("userId" to req.s("userId"), "approve" to false),
                                                        minimum = 3,
                                                        presetText = "Kullanıcı talebi doğrultusunda hesap silme işlemi iptal edildi.",
                                                        message = "Kullanıcının bekleyen hesap silme talebi iptal edilir."
                                                    )
                                                },
                                                icon = Icons.Rounded.Close,
                                                tone = MPillTone.NEUTRAL,
                                                compact = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                            if (outboxFailures.isNotEmpty()) {
                                item {
                                    MButton("Başarısız Tüm Bildirimleri Yeniden Dene (${outboxFailures.size})", {
                                        activeAction = AdminActionSpec(
                                            title = "Başarısız Bildirimleri Yeniden Kuyruğa Al",
                                            operation = "admin.outbox.retry_all",
                                            payload = apiPayload(),
                                            field = null,
                                            message = "Başarısız durumundaki tüm push bildirimler sıfırlanarak yeniden gönderim sırasına alınır."
                                        )
                                    }, icon = Icons.Rounded.Refresh, isPrimary = false)
                                }
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Bu bildirimler uygulama içi akışta görünüyor; yalnızca telefona anlık gönderim başarısız oldu. Kapatırsan yeniden denenmez.", style = MaterialTheme.typography.labelSmall, color = MColors.Ink500)
                                        MButton("Tümünü Kapat (${outboxFailures.size})", {
                                            activeAction = AdminActionSpec(
                                                title = "Başarısız Bildirimleri Kapat",
                                                operation = "admin.outbox.discard_all",
                                                payload = apiPayload(),
                                                field = null,
                                                message = "Başarısız durumundaki tüm anlık bildirimler listeden kaldırılır ve yeniden gönderilmez.",
                                                destructive = true
                                            )
                                        }, icon = Icons.Rounded.Close, isPrimary = false)
                                    }
                                }
                            }
                            items(outboxFailures, key = { "out_${it.s("id")}" }) { job ->
                                MCard {
                                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text("${job.s("recipientName").ifBlank { job.s("user_id") }} · ${job.s("title").ifBlank { job.s("kind") }}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                            Text("Deneme: ${job.i("attempts")} · Hedef: ${job.s("destination")} · ${formatAdminTimestamp(job.l("createdAt"))}", style = MaterialTheme.typography.bodySmall, color = MColors.Ink500)
                                        }
                                        TextButton(onClick = {
                                            activeAction = AdminActionSpec(
                                                title = "Bildirimi Yeniden Dene",
                                                operation = "admin.outbox.retry",
                                                payload = apiPayload("outboxId" to job.s("id")),
                                                field = null
                                            )
                                        }) { Text("Tekrar dene") }
                                        TextButton(onClick = {
                                            activeAction = AdminActionSpec(
                                                title = "Bildirimi Kapat",
                                                operation = "admin.outbox.discard",
                                                payload = apiPayload("outboxId" to job.s("id")),
                                                field = null,
                                                message = "Bu anlık bildirim listeden kaldırılır ve yeniden gönderilmez.",
                                                destructive = true
                                            )
                                        }) { Text("Kapat", color = MColors.Rose) }
                                    }
                                }
                            }
                            items(identityDeletions, key = { "idel_${it.s("id")}" }) { item ->
                                MCard {
                                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text("Kimlik silme · ${item.s("id").take(12)}...", fontWeight = FontWeight.Bold)
                                            Text("Durum: ${item.s("status")} · Deneme: ${item.i("attempts")} · ${item.s("last_error")}", style = MaterialTheme.typography.bodySmall, color = if (item.i("attempts") > 0) MColors.Rose else MColors.Ink500)
                                        }
                                        if (item.s("status") != "processing") TextButton(onClick = {
                                            activeAction = AdminActionSpec(
                                                title = "Kimlik Silmeyi Yeniden Dene",
                                                operation = "admin.identity.cleanup.retry",
                                                payload = apiPayload("userId" to item.s("id")),
                                                field = null
                                            )
                                        }) { Text("Tekrar dene") }
                                    }
                                }
                            }
                        }

                        1 -> {
                            item {
                                MCard {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it; visibleUserLimit = 30 },
                                            label = { Text("Ad, telefon (+90...), e-posta veya ID ara") },
                                            singleLine = true,
                                            trailingIcon = {
                                                Row {
                                                    if (searchQuery.isNotBlank()) {
                                                        IconButton(onClick = { searchQuery = ""; visibleUserLimit = 30 }) {
                                                            Icon(Icons.Rounded.Close, "Temizle")
                                                        }
                                                    }
                                                    IconButton(onClick = { localRefresh++ }) {
                                                        Icon(Icons.Rounded.Search, "Ara")
                                                    }
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            listOf(
                                                "all" to "Tümü (${users.size})",
                                                "active" to "Aktif (${users.count { it.s("status") == "active" }})",
                                                "suspended" to "Askıda (${users.count { it.s("status") == "suspended" }})",
                                                "venue_owner" to "İşletmeci (${users.count { it.s("role") == "venue_owner" }})",
                                                "admin" to "Yönetici (${users.count { it.s("role") == "admin" }})"
                                            ).forEach { (key, label) ->
                                                val sel = userRoleFilter == key
                                                FilterChip(
                                                    selected = sel,
                                                    onClick = { userRoleFilter = key; visibleUserLimit = 30 },
                                                    label = { Text(label, fontSize = 11.5.sp) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (shownUsers.isEmpty() && !loading) {
                                item { AdminEmptyState("Seçili filtre veya aramada kullanıcı bulunamadı.") }
                            }
                            items(shownUsers, key = { "usr_${it.s("id")}" }) { u ->
                                val isSelf = u.s("id") == wire?.s("userId")
                                val userStatus = u.s("status")
                                val userRole = u.s("role")
                                val phone = u.s("phone")
                                val email = u.s("email")
                                MCard {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(u.s("name").ifBlank { "Yeni hesap" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                val locationLine = listOf(u.s("city"), u.s("area")).filter { it.isNotBlank() }.joinToString(" · ")
                                                if (locationLine.isNotBlank()) {
                                                    Text(locationLine, style = MaterialTheme.typography.bodySmall, color = MColors.Ink500)
                                                }
                                            }
                                            AdminTagChip(
                                                when (userRole) {
                                                    "admin" -> "YÖNETİCİ"
                                                    "venue_owner" -> "İŞLETMECİ"
                                                    else -> "SPORCU"
                                                },
                                                when (userRole) {
                                                    "admin" -> MColors.BrandDeep
                                                    "venue_owner" -> MColors.Amber
                                                    else -> MColors.Ink700
                                                }
                                            )
                                        }
                                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (phone.isNotBlank()) {
                                                AdminCopyChip(phone) { copyToClipboard("Telefon", phone) }
                                            }
                                            if (email.isNotBlank()) {
                                                AdminCopyChip(email) { copyToClipboard("E-posta", email) }
                                            }
                                            AdminCopyChip("ID: ${u.s("id").take(8)}…") { copyToClipboard("Kullanıcı ID", u.s("id")) }
                                        }
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                "Durum: ${if (userStatus == "suspended") "Askıda" else "Aktif"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (userStatus == "suspended") MColors.Rose else MColors.Mint
                                            )
                                            Text(
                                                "${u.i("tokenBalance")} TKN",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MColors.Ink700
                                            )
                                            Text(
                                                "Kayıt: ${formatAdminTimestamp(u.l("createdAt"))}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MColors.Ink400
                                            )
                                        }
                                        if (!isSelf && (userRole != "admin" || userStatus == "suspended")) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                val nextStatus = if (userStatus == "suspended") "active" else "suspended"
                                                MPillActionButton(
                                                    text = if (userStatus == "suspended") "Hesabı Aç" else "Askıya Al",
                                                    tone = if (userStatus == "suspended") MPillTone.BRAND else MPillTone.DANGER,
                                                    compact = true,
                                                    modifier = Modifier.weight(1f),
                                                    onClick = {
                                                        activeAction = AdminActionSpec(
                                                            title = if (nextStatus == "suspended") "Kullanıcıyı Askıya Al" else "Kullanıcıyı Aktif Et",
                                                            operation = "admin.user.status",
                                                            payload = apiPayload("userId" to u.s("id"), "status" to nextStatus),
                                                            label = "Gerekçe",
                                                            minimum = 10,
                                                            presetText = if (nextStatus == "suspended") "Topluluk kuralları ihlali nedeniyle hesap askıya alındı." else "İnceleme tamamlandı; hesap erişimi yeniden açıldı.",
                                                            destructive = nextStatus == "suspended"
                                                        )
                                                    }
                                                )
                                                if (userStatus == "active") {
                                                    MPillActionButton(
                                                        text = "Token",
                                                        tone = MPillTone.NEUTRAL,
                                                        compact = true,
                                                        modifier = Modifier.weight(1f),
                                                        onClick = { tokenTarget = u }
                                                    )
                                                    val nextRole = if (userRole == "venue_owner") "user" else "venue_owner"
                                                    MPillActionButton(
                                                        text = if (userRole == "venue_owner") "Yetkiyi Al" else "İşletmeci Yap",
                                                        tone = MPillTone.NEUTRAL,
                                                        compact = true,
                                                        modifier = Modifier.weight(1f),
                                                        onClick = {
                                                            activeAction = AdminActionSpec(
                                                                title = if (nextRole == "venue_owner") "Tesis İşletmecisi Yetkisi Ver" else "Tesis Yetkisini Kaldır",
                                                                operation = "admin.operator.assign",
                                                                payload = apiPayload("userId" to u.s("id"), "role" to nextRole),
                                                                label = "Gerekçe",
                                                                minimum = 10,
                                                                presetText = if (nextRole == "venue_owner") "Doğrulanmış tesis işletmecisi yetkisi tanımlandı." else "Tesis işletmeci yetkisi yönetici tarafından sonlandırıldı.",
                                                                destructive = nextRole == "user"
                                                            )
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (filteredUsers.size > visibleUserLimit) {
                                item {
                                    MButton(
                                        "Daha Fazla Göster (${shownUsers.size} / ${filteredUsers.size})",
                                        { visibleUserLimit += 30 },
                                        isPrimary = false
                                    )
                                }
                            }
                        }

                        2 -> {
                            item { AdminSectionHeader("Özellik Anahtarları (Kill Switch)", featureFlags.size, Icons.Rounded.ToggleOn) }
                            item {
                                MCard {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        featureFlags.forEach { flagRow ->
                                            val flagName = flagRow.s("name")
                                            val enabled = flagRow.i("enabled", 1) != 0 && flagRow.b("enabled", true)
                                            val label = when (flagName) {
                                                "billing" -> "Ödeme ve Plus Mağazası"
                                                "chat" -> "Sohbet & Mesajlaşma"
                                                "memories" -> "Saha Anıları Vitrini"
                                                "tournaments" -> "Turnuvalar"
                                                "venues" -> "Tesis & Rezervasyon"
                                                else -> flagName
                                            }
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                                    Text(if (enabled) "Yayında" else "Devre dışı (503)", style = MaterialTheme.typography.bodySmall, color = if (enabled) MColors.Mint else MColors.Rose)
                                                }
                                                Switch(
                                                    checked = enabled,
                                                    onCheckedChange = { target ->
                                                        if (!target) {
                                                            pendingFlagConfirm = flagName to label
                                                        } else {
                                                            toggleFeatureFlag(flagName, label, true)
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            item { AdminSectionHeader("Pazarlama & Sistem Duyurusu", announcements.size, Icons.Rounded.Campaign) }
                            item {
                                AdminAnnouncementCard(
                                    announcements = announcements,
                                    onSend = { title, body, city, onSent ->
                                        scope.launch {
                                            try {
                                                val res = backend.command("admin.announcement.send", apiPayload("title" to title, "body" to body, "city" to city), backend.requestKey("announce"))
                                                toast?.invoke("Duyuru ${res.i("recipients")} kullanıcıya iletildi", "📢")
                                                onSent()
                                                localRefresh++
                                            } catch (cancel: CancellationException) { throw cancel }
                                            catch (e: Exception) { toast?.invoke(friendlyErrorMessage(e, "Duyuru gönderilemedi."), "⚠️") }
                                        }
                                    }
                                )
                            }

                            item { AdminSectionHeader("Yasal Belgeler", 0, Icons.Rounded.Description) }
                            item {
                                AdminLegalDocumentsCard(legalDocs = legalDocs, onPublished = { localRefresh++ })
                            }
                        }

                        3 -> {
                            if (recentAudit.isEmpty() && !loading) {
                                item { AdminEmptyState("Henüz kayıtlı yönetim işlemi yok.") }
                            }
                            items(recentAudit, key = { "aud_${it.s("id")}" }) { aud ->
                                MSubCard {
                                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text("${aud.s("actorName")} · ${humanAuditAction(aud.s("action"))}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                            if (aud.s("targetName").isNotBlank()) {
                                                Text("Hesap: ${aud.s("targetName")}", style = MaterialTheme.typography.labelSmall, color = MColors.Ink700)
                                            }
                                            if (aud.s("summary").isNotBlank()) {
                                                Text(aud.s("summary"), style = MaterialTheme.typography.labelSmall, color = MColors.Ink600, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        Text(formatAdminTimestamp(aud.l("createdAt")), style = MaterialTheme.typography.labelSmall, color = MColors.Ink400)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        MCard {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Yönetici Hesabı", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MPillActionButton(
                                        text = "Veri Dışa Aktar",
                                        icon = Icons.Rounded.Download,
                                        tone = MPillTone.NEUTRAL,
                                        compact = true,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            scope.launch {
                                                runCatching { shareAccountExport(backend.exportAccount().toString()) }
                                                    .onSuccess { toast?.invoke("Veri dışa aktarıldı", "✓") }
                                                    .onFailure { toast?.invoke(friendlyErrorMessage(it, "Dışa aktarılamadı."), "⚠️") }
                                            }
                                        }
                                    )
                                    MPillActionButton(
                                        text = "Çıkış Yap",
                                        icon = Icons.AutoMirrored.Rounded.Logout,
                                        tone = MPillTone.DANGER,
                                        compact = true,
                                        modifier = Modifier.weight(1f),
                                        onClick = { confirmLogout = true }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    tokenTarget?.let { target ->
        AdminTokenDialog(
            userName = target.s("name").ifBlank { "Yeni hesap" },
            balance = target.i("tokenBalance"),
            userId = target.s("id"),
            onSuccess = { tokenTarget = null; localRefresh++ },
            onDismiss = { tokenTarget = null }
        )
    }
    activeAction?.let { spec ->
        AdminDecisionDialog(
            action = spec,
            onSuccess = {
                activeAction = null
                localRefresh++
            },
            onDismiss = { activeAction = null }
        )
    }

    pendingFlagConfirm?.let { (flagName, label) ->
        AlertDialog(
            onDismissRequest = { pendingFlagConfirm = null },
            title = { Text("Modül kapatılsın mı?") },
            text = { Text("$label geçici olarak tüm kullanıcılara kapatılır ve ilgili işlemler 503 durumuna geçer. İstediğin an yeniden açabilirsin.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingFlagConfirm = null
                    toggleFeatureFlag(flagName, label, false)
                }) { Text("Kapat", color = MColors.Rose, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { pendingFlagConfirm = null }) { Text("Vazgeç") } }
        )
    }

    previewUploadId?.let { uid ->
        Dialog(onDismissRequest = { previewUploadId = null }) {
            Surface(shape = RoundedCornerShape(18.dp), color = Color(0xFF0B1220)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Tam Görsel İnceleme", color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { previewUploadId = null }) { Icon(Icons.Rounded.Close, "Kapat", tint = Color.White) }
                    }
                    Box(Modifier.fillMaxWidth().height(380.dp).clip(RoundedCornerShape(12.dp))) {
                        BackendPhoto(uid, "Tam boyutlu görsel", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    }
                }
            }
        }
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Yönetici oturumu kapatılsın mı?") },
            text = { Text("Çıkış yaptığında uygulama standart giriş/misafir ekranına döner.") },
            confirmButton = { TextButton(onClick = { confirmLogout = false; onLogout() }) { Text("Çıkış Yap", color = MColors.Rose) } },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Vazgeç") } }
        )
    }
}

@Composable
private fun AdminTopBar(
    totalPending: Int,
    pendingBreakdown: List<AdminPendingEntry>,
    onOpenPending: (AdminPendingEntry) -> Unit,
    unreadNotifications: Int,
    loading: Boolean,
    onSwitchToApp: () -> Unit,
    onRefresh: () -> Unit,
    onNotifications: () -> Unit,
    onVenueOperator: () -> Unit,
    onLogout: () -> Unit
) {
    Surface(
        color = Color.White,
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                    Surface(shape = RoundedCornerShape(12.dp), color = MColors.BrandDeep, modifier = Modifier.size(38.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.AdminPanelSettings, null, tint = Color.White, modifier = Modifier.size(21.dp))
                        }
                    }
                    Column {
                        Text("Matchora Yönetim", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = MColors.Ink900, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        var pendingOpen by remember { mutableStateOf(false) }
                        Box {
                            Row(
                                Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !loading && totalPending > 0) { pendingOpen = true },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (loading) "Veriler güncelleniyor…" else if (totalPending > 0) "$totalPending bekleyen işlem" else "Bekleyen işlem yok",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (totalPending > 0) MColors.Rose else MColors.Mint,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (!loading && totalPending > 0) Icon(Icons.Rounded.ExpandMore, "Bekleyen işlemleri göster", tint = MColors.Rose, modifier = Modifier.size(16.dp))
                            }
                            DropdownMenu(expanded = pendingOpen, onDismissRequest = { pendingOpen = false }) {
                                pendingBreakdown.forEach { entry ->
                                    DropdownMenuItem(
                                        text = { Text(entry.label) },
                                        trailingIcon = { Text("${entry.count}", fontWeight = FontWeight.Bold, color = MColors.Rose) },
                                        onClick = { pendingOpen = false; onOpenPending(entry) }
                                    )
                                }
                            }
                        }
                    }
                }
                var menuOpen by remember { mutableStateOf(false) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    AppLanguagePill()
                    BadgedBox(
                        badge = {
                            if (unreadNotifications > 0) {
                                Badge(containerColor = MColors.Rose, contentColor = Color.White) {
                                    Text(if (unreadNotifications > 99) "99+" else "$unreadNotifications", fontSize = 9.sp)
                                }
                            }
                        }
                    ) {
                        IconButton(onClick = onNotifications, modifier = Modifier.size(38.dp)) { Icon(Icons.Rounded.Notifications, "Bildirimler", tint = MColors.Ink700) }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(38.dp)) { Icon(Icons.Rounded.MoreVert, "Menü", tint = MColors.Ink700) }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text("Uygulamaya geç") }, leadingIcon = { Icon(Icons.Rounded.Explore, null) }, onClick = { menuOpen = false; onSwitchToApp() })
                            DropdownMenuItem(text = { Text("Tesis yönetimi") }, leadingIcon = { Icon(Icons.Rounded.Storefront, null) }, onClick = { menuOpen = false; onVenueOperator() })
                            DropdownMenuItem(text = { Text("Yenile") }, leadingIcon = { Icon(Icons.Rounded.Refresh, null) }, onClick = { menuOpen = false; onRefresh() })
                            DropdownMenuItem(text = { Text("Çıkış yap", color = MColors.Rose) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Logout, null, tint = MColors.Rose) }, onClick = { menuOpen = false; onLogout() })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminBottomBar(selectedTab: Int, onSelectTab: (Int) -> Unit, badges: List<Int>) {
    val items = listOf(
        Triple("Talepler", Icons.Rounded.VerifiedUser, badges.getOrElse(0) { 0 }),
        Triple("Moderasyon", Icons.Rounded.Flag, badges.getOrElse(1) { 0 }),
        Triple("Tesis & Maç", Icons.Rounded.Stadium, badges.getOrElse(2) { 0 }),
        Triple("Sistem", Icons.Rounded.Tune, badges.getOrElse(3) { 0 })
    )
    Surface(color = Color.White, shadowElevation = 8.dp, border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 6.dp, horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            items.forEachIndexed { index, (label, icon, badge) ->
                val selected = selectedTab == index
                val tint = if (selected) MColors.BrandDeep else MColors.Ink500
                Column(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { onSelectTab(index) }.padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    BadgedBox(
                        badge = {
                            if (badge > 0) Badge(containerColor = MColors.Rose, contentColor = Color.White) {
                                Text(if (badge > 99) "99+" else "$badge", fontSize = 9.sp)
                            }
                        }
                    ) {
                        Icon(icon, label, tint = tint, modifier = Modifier.size(21.dp))
                    }
                    Text(label, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = tint, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun AdminSubFilterRow(
    options: List<Triple<Int, String, Int>>,
    selected: Int,
    onSelect: (Int) -> Unit
) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (id, label, count) ->
            val isSel = selected == id
            Surface(
                onClick = { onSelect(id) },
                shape = RoundedCornerShape(11.dp),
                color = if (isSel) MColors.Ink900 else Color.White,
                border = BorderStroke(1.dp, if (isSel) MColors.Ink900 else Color(0xFFE2E8F0))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        label,
                        fontSize = 12.sp,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (isSel) Color.White else MColors.Ink700
                    )
                    if (count > 0) {
                        Text(
                            "$count",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSel) Color(0xFFFFB68F) else MColors.BrandDeep
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminFilterControls(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    filters: List<Triple<Int, String, Int>>,
    selectedFilter: Int,
    onSelectFilter: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text(placeholder, fontSize = 13.sp) },
            singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = MColors.Ink500) },
            trailingIcon = if (query.isNotBlank()) {
                { IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Rounded.Close, "Temizle", tint = MColors.Ink500) } }
            } else null,
            shape = RoundedCornerShape(14.dp),
            colors = premiumTextFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
        AdminSubFilterRow(options = filters, selected = selectedFilter, onSelect = onSelectFilter)
    }
}

@Composable
private fun AdminCopyChip(text: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = Color(0xFFF1F5F9),
        border = BorderStroke(0.8.dp, Color(0xFFE2E8F0))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text, fontSize = 11.sp, color = MColors.Ink700, maxLines = 1)
            Icon(Icons.Rounded.ContentCopy, "Kopyala", tint = MColors.Ink500, modifier = Modifier.size(12.dp))
        }
    }
}

private fun matchesAdminNeedle(needle: String, vararg fields: String): Boolean =
    fields.any { it.isNotBlank() && canonicalTurkishKey(it).contains(needle) }

private fun humanAuditAction(action: String): String = when (action) {
    "admin.verification.photo" -> "Fotoğraf Doğrulaması"
    "admin.support.resolve" -> "Destek Talebi Yanıtlandı"
    "admin.report.resolve" -> "Şikâyet Kararı"
    "admin.memory.review" -> "Anı İncelemesi"
    "admin.venue.application.review" -> "Tesis Başvurusu İncelendi"
    "admin.venue.review" -> "Tesis Yorumu İncelendi"
    "admin.result.resolve" -> "Skor Kararı"
    "admin.user.status" -> "Kullanıcı Durumu Güncellendi"
    "admin.operator.assign" -> "Tesis Yetkisi Değiştirildi"
    "admin.feature.set" -> "Özellik Anahtarı Değiştirildi"
    "admin.announcement.send" -> "Duyuru Gönderildi"
    "admin.legal.publish" -> "Yasal Belge Yayınlandı"
    "admin.content.remove" -> "İçerik Kaldırıldı"
    "admin.deletion.resolve" -> "Hesap Silme Talebi"
    "admin.outbox.retry", "admin.outbox.retry_all" -> "Bildirim Kuyruğu Yenilendi"
    "admin.outbox.discard", "admin.outbox.discard_all" -> "Başarısız Bildirim Kapatıldı"
    "admin.wallet.adjust" -> "Token Düzeltmesi"
    "admin.identity.cleanup.retry" -> "Kimlik Temizliği Yenilendi"
    "report.create" -> "Yeni Şikâyet Bildirimi"
    "result.dispute" -> "Maç Skoruna İtiraz"
    "account.deletion.request" -> "Hesap Silme Talebi Alındı"
    "venue.application.create" -> "Yeni Tesis Başvurusu"
    else -> action
}

@Composable
private fun AdminSectionHeader(title: String, count: Int, icon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
        Icon(icon, null, tint = MColors.BrandDeep, modifier = Modifier.size(18.dp))
        Text("$title ($count)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MColors.Ink900)
    }
}

@Composable
private fun AdminEmptyState(text: String) {
    MSubCard {
        Text(text, style = MaterialTheme.typography.bodySmall, color = MColors.Ink500, modifier = Modifier.padding(14.dp))
    }
}

@Composable
private fun AdminTagChip(text: String, color: Color) {
    Surface(shape = RoundedCornerShape(8.dp), color = color.copy(alpha = 0.12f)) {
        Text(text, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = color, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

@Composable
private fun AdminPhotoVerificationCard(
    req: JsonObject,
    onCopyPhone: (String) -> Unit,
    onZoomPhoto: (String) -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    val uploadId = req.s("uploadId")
    val stale = req.b("stale")
    val phone = req.s("requesterPhone")
    val createdAt = req.l("created_at")
    MCard {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(req.s("requesterName").ifBlank { "Sporcu" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    val meta = listOf(req.s("requesterCity"), req.s("requesterArea")).filter { it.isNotBlank() }.joinToString(" · ")
                    if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.bodySmall, color = MColors.Ink600)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    AdminTagChip(if (stale) "ESKİ FOTOĞRAF" else "GÜNCEL", if (stale) MColors.Rose else MColors.Mint)
                    if (createdAt > 0L) Text(formatAdminTimestamp(createdAt), style = MaterialTheme.typography.labelSmall, color = MColors.Ink400)
                }
            }
            if (phone.isNotBlank()) {
                AdminCopyChip(phone) { onCopyPhone(phone) }
            }
            if (uploadId.isNotBlank()) {
                Box(
                    Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(14.dp)).clickable { onZoomPhoto(uploadId) }
                ) {
                    BackendPhoto(uploadId, "Doğrulama fotoğrafı", Modifier.fillMaxSize())
                    Surface(shape = RoundedCornerShape(8.dp), color = Color.Black.copy(alpha = 0.55f), modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)) {
                        Text("Büyüt", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                    }
                }
            }
            if (stale) {
                Text("Kullanıcı bu talepten sonra profil fotoğrafını değiştirmiş. Onay verilemez; kuyruğu temizlemek için reddedebilirsin.", style = MaterialTheme.typography.bodySmall, color = MColors.Rose)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MPillActionButton("Onayla (PHOTO)", onApprove, icon = Icons.Rounded.Verified, tone = MPillTone.BRAND, compact = true, enabled = !stale && uploadId.isNotBlank(), modifier = Modifier.weight(1f))
                MPillActionButton("Reddet", onReject, icon = Icons.Rounded.Close, tone = MPillTone.DANGER, compact = true, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AdminSupportCard(
    req: JsonObject,
    onCopyPhone: (String) -> Unit,
    onResolve: () -> Unit,
    onReject: () -> Unit
) {
    val phone = req.s("requesterPhone")
    val createdAt = req.l("created_at")
    MCard {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(req.s("subject"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                AdminTagChip(req.s("category"), MColors.BrandDeep)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(req.s("requesterName").ifBlank { "Sporcu" }, style = MaterialTheme.typography.labelSmall, color = MColors.Ink600)
                if (createdAt > 0L) Text(formatAdminTimestamp(createdAt), style = MaterialTheme.typography.labelSmall, color = MColors.Ink400)
            }
            if (phone.isNotBlank()) AdminCopyChip(phone) { onCopyPhone(phone) }
            if (req.s("requesterEmail").isNotBlank()) AdminCopyChip(req.s("requesterEmail")) { onCopyPhone(req.s("requesterEmail")) }
            Text(req.s("message"), style = MaterialTheme.typography.bodySmall, color = MColors.Ink700)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MPillActionButton("Yanıtla & Çöz", onResolve, icon = Icons.Rounded.Check, tone = MPillTone.BRAND, compact = true, modifier = Modifier.weight(1f))
                MPillActionButton("Reddet", onReject, icon = Icons.Rounded.Close, tone = MPillTone.DANGER, compact = true, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AdminReportCard(
    report: JsonObject,
    onZoomPhoto: (String) -> Unit,
    onResolve: () -> Unit,
    onDismissReport: () -> Unit,
    onRejectMemory: (String) -> Unit,
    selfId: String,
    onSuspendOwner: (String) -> Unit,
    onRemoveContent: (() -> Unit)? = null
) {
    val context = report.o("context")
    val targetType = report.s("target_type")
    val targetId = report.s("target_id")
    val uploadId = report.s("targetUploadId")
    val ownerId = report.s("targetOwnerId")
    val createdAt = report.l("created_at")
    MCard {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(report.s("reason"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                val targetLabel = when (targetType) {
                    "memory" -> "Anı"
                    "event" -> "İlan"
                    "team" -> "Kulüp"
                    "thread" -> "Sohbet"
                    "message" -> "Mesaj"
                    "user" -> "Sporcu"
                    "venue" -> "Tesis"
                    "venue_review" -> "Yorum"
                    else -> targetType
                }
                AdminTagChip(appText(targetLabel).uppercase(), MColors.Rose)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Bildiren: ${report.s("reporterName").ifBlank { "Sporcu" }}", style = MaterialTheme.typography.labelSmall, color = MColors.Ink600)
                if (createdAt > 0L) Text(formatAdminTimestamp(createdAt), style = MaterialTheme.typography.labelSmall, color = MColors.Ink400)
            }
            if (report.s("details").isNotBlank()) Text(report.s("details"), style = MaterialTheme.typography.bodySmall, color = MColors.Ink700)
            if (context.isNotEmpty()) {
                MSubCard {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(context.s("title").ifBlank { "Bildirilen kayıt" }, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                        if (context.s("description").isNotBlank()) Text(context.s("description"), style = MaterialTheme.typography.bodySmall, color = MColors.Ink600)
                        if (context.s("status").isNotBlank()) Text("Durum: ${context.s("status")}", style = MaterialTheme.typography.labelSmall, color = MColors.Ink500)
                    }
                }
            }
            if (uploadId.isNotBlank()) {
                Box(Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(12.dp)).clickable { onZoomPhoto(uploadId) }) {
                    BackendPhoto(uploadId, "Bildirilen içerik görseli", Modifier.fillMaxSize())
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MPillActionButton("Şikâyeti Onayla", onResolve, icon = Icons.Rounded.Gavel, tone = MPillTone.BRAND, compact = true, modifier = Modifier.weight(1f))
                MPillActionButton("İhlal Yok (Kapat)", onDismissReport, icon = Icons.Rounded.Close, tone = MPillTone.NEUTRAL, compact = true, modifier = Modifier.weight(1f))
            }
            val memoryStatus = if (targetType == "memory") context.s("status") else ""
            val alreadyRemoved = (targetType == "message" && report.b("targetDeleted")) || memoryStatus == "deleted"
            val canRejectMemory = targetType == "memory" && memoryStatus !in setOf("rejected", "deleted")
            val canRemove = onRemoveContent != null && !alreadyRemoved && targetType in setOf("event", "team", "venue", "venue_review", "thread", "memory", "message")
            // The server refuses to suspend yourself, another admin, or an account that is already suspended or deleted.
            val canSuspend = ownerId.isNotBlank() && ownerId != selfId && report.s("targetOwnerRole") != "admin" && report.s("targetOwnerStatus").let { it.isBlank() || it == "active" }
            if (alreadyRemoved) Text("Bu içerik zaten kaldırılmış; şikâyeti kapatabilirsin.", style = MaterialTheme.typography.labelSmall, color = MColors.Ink500)
            if (canRejectMemory || canRemove || canSuspend) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (canRejectMemory) MPillActionButton("Anıyı Reddet", { onRejectMemory(targetId) }, tone = MPillTone.DANGER, compact = true)
                    if (canRemove) MPillActionButton(
                        when (targetType) { "memory" -> "Anıyı Kalıcı Sil"; "message" -> "Mesajı Sil"; else -> "İçeriği Kaldır" },
                        { onRemoveContent?.invoke() }, tone = MPillTone.DANGER, compact = true
                    )
                    if (canSuspend) MPillActionButton("Hesabı Askıya Al", { onSuspendOwner(ownerId) }, tone = MPillTone.DANGER, compact = true)
                }
            }
        }
    }
}

@Composable
private fun AdminPendingMemoryCard(
    memory: JsonObject,
    onZoomPhoto: (String) -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onDelete: () -> Unit
) {
    val uploadId = memory.s("upload_id")
    val createdAt = memory.l("created_at")
    MCard {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${memory.s("authorName").ifBlank { "Sporcu" }} · ${memory.s("customSportName").ifBlank { memory.s("sport") }}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    AdminTagChip("TEKRAR İNCELEME", MColors.Amber)
                    if (createdAt > 0L) Text(formatAdminTimestamp(createdAt), style = MaterialTheme.typography.labelSmall, color = MColors.Ink400)
                }
            }
            if (memory.s("caption").isNotBlank()) Text(memory.s("caption"), style = MaterialTheme.typography.bodySmall)
            Text("${memory.s("venue")} · ${memory.s("city")} / ${memory.s("area")}", style = MaterialTheme.typography.labelSmall, color = MColors.Ink500)
            if (uploadId.isNotBlank()) {
                Box(Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(12.dp)).clickable { onZoomPhoto(uploadId) }) {
                    BackendPhoto(uploadId, "Anı fotoğrafı", Modifier.fillMaxSize())
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MPillActionButton("Onayla", onApprove, icon = Icons.Rounded.Check, tone = MPillTone.BRAND, compact = true, modifier = Modifier.weight(1f))
                MPillActionButton("Reddet", onReject, icon = Icons.Rounded.Close, tone = MPillTone.DANGER, compact = true, modifier = Modifier.weight(1f))
                MPillActionButton("Sil", onDelete, icon = Icons.Rounded.DeleteOutline, tone = MPillTone.DANGER, compact = true)
            }
        }
    }
}

@Composable
private fun AdminVenueApplicationCard(
    app: JsonObject,
    onCopyPhone: (String) -> Unit,
    onZoomPhoto: (String) -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    val photos = app.ss("photoUploadIds").take(4)
    val phone = app.s("applicantPhone")
    val createdAt = app.l("created_at")
    MCard {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(app.s("name"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (createdAt > 0L) Text(formatAdminTimestamp(createdAt), style = MaterialTheme.typography.labelSmall, color = MColors.Ink400)
            }
            Text("Başvuran: ${app.s("applicantName")}", style = MaterialTheme.typography.labelSmall, color = MColors.Ink600)
            if (phone.isNotBlank()) AdminCopyChip(phone) { onCopyPhone(phone) }
            Text("${app.s("city")} · ${app.s("area")} · ${app.i("courts", 1)} saha · ${app.i("cancellationHours", 24)}s iptal", style = MaterialTheme.typography.bodySmall)
            if (app.s("address").isNotBlank()) Text(app.s("address"), style = MaterialTheme.typography.bodySmall, color = MColors.Ink600)
            // The moderator reads what the applicant typed for a branch that is not in the list.
            val typedSports = app.ss("customSportNames")
            val sportNames = app.ss("sports").flatMap { code -> if (code == Sport.CUSTOM.name && typedSports.isNotEmpty()) typedSports else listOf(Sport.entries.firstOrNull { it.name == code }?.let { appText(it.label) } ?: code) }
            if (sportNames.isNotEmpty()) Text("Branşlar: ${sportNames.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = MColors.Ink700)
            if (app.i("hourlyPriceTry") > 0) Text("Saatlik ücret: ${app.i("hourlyPriceTry")} ₺", style = MaterialTheme.typography.bodySmall, color = MColors.Ink700)
            if (app.ss("amenities").isNotEmpty()) Text("Olanaklar: ${app.ss("amenities").joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = MColors.Ink600)
            if (app.s("phone").isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Tesis telefonu:", style = MaterialTheme.typography.labelSmall, color = MColors.Ink600)
                AdminCopyChip(app.s("phone")) { onCopyPhone(app.s("phone")) }
            }
            if (app.s("description").isNotBlank()) Text(app.s("description"), style = MaterialTheme.typography.bodySmall, color = MColors.Ink600)
            Text("Onaylarsan tesis yayına girer ve başvuran tesis işletmecisi yetkisi alır.", style = MaterialTheme.typography.labelSmall, color = MColors.Ink500)
            if (photos.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(photos) { idx, uid ->
                        Box(Modifier.size(width = 104.dp, height = 78.dp).clip(RoundedCornerShape(10.dp)).clickable { onZoomPhoto(uid) }) {
                            BackendPhoto(uid, "Tesis fotoğrafı ${idx + 1}", Modifier.fillMaxSize())
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MPillActionButton("Onayla & Yayınla", onApprove, icon = Icons.Rounded.Check, tone = MPillTone.BRAND, compact = true, modifier = Modifier.weight(1f))
                MPillActionButton("Reddet", onReject, icon = Icons.Rounded.Close, tone = MPillTone.DANGER, compact = true, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AdminVenueReviewCard(review: JsonObject, onApprove: () -> Unit, onReject: () -> Unit) {
    val createdAt = review.l("created_at")
    MCard {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(review.s("venueName").ifBlank { "Tesis" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                AdminTagChip("${review.i("rating", 5)}/5 ★", MColors.BrandDeep)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Yazan: ${review.s("reviewerName").ifBlank { "Sporcu" }}", style = MaterialTheme.typography.labelSmall, color = MColors.Ink600)
                if (createdAt > 0L) Text(formatAdminTimestamp(createdAt), style = MaterialTheme.typography.labelSmall, color = MColors.Ink400)
            }
            if (review.s("comment").isNotBlank()) Text(review.s("comment"), style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MPillActionButton("Yayınla", onApprove, icon = Icons.Rounded.Check, tone = MPillTone.BRAND, compact = true, modifier = Modifier.weight(1f))
                MPillActionButton("Reddet", onReject, icon = Icons.Rounded.Close, tone = MPillTone.DANGER, compact = true, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AdminResultCard(result: JsonObject, onApprove: () -> Unit, onReject: () -> Unit) {
    val createdAt = result.l("created_at")
    MCard {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(result.s("eventTitle").ifBlank { "Maç" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                AdminTagChip("${result.i("homeScore")} – ${result.i("awayScore")}", MColors.Ink900)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Bildiren: ${result.s("submitterName")} · Durum: ${result.s("status")}", style = MaterialTheme.typography.labelSmall, color = MColors.Ink600)
                if (createdAt > 0L) Text(formatAdminTimestamp(createdAt), style = MaterialTheme.typography.labelSmall, color = MColors.Ink400)
            }
            if (result.s("disputeReason").isNotBlank()) {
                MSubCard {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("İtiraz ${result.s("disputedByName").takeIf { it.isNotBlank() }?.let { "($it)" }.orEmpty()}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall, color = MColors.Rose)
                        Text(result.s("disputeReason"), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MPillActionButton("Skoru Onayla", onApprove, icon = Icons.Rounded.Verified, tone = MPillTone.BRAND, compact = true, modifier = Modifier.weight(1f))
                MPillActionButton("Skoru Reddet", onReject, icon = Icons.Rounded.Close, tone = MPillTone.DANGER, compact = true, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AdminAnnouncementCard(announcements: List<JsonObject>, onSend: (String, String, String, () -> Unit) -> Unit) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var showConfirm by remember { mutableStateOf(false) }
    MCard {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MPremiumTextField(title, { title = it.take(120) }, label = "Duyuru başlığı")
            MPremiumTextField(body, { body = it.take(1000) }, label = "Duyuru içeriği (en az 10 karakter)", singleLine = false, minLines = 3, maxLines = 5)
            MPremiumTextField(city, { city = it.take(60) }, label = "Şehir filtresi (tümü için boş bırak)")
            Text("Günde bir duyuru gönderilebilir. Yalnızca kampanya bildirimlerini açan kullanıcılara ulaşır.", style = MaterialTheme.typography.labelSmall, color = MColors.Ink500)
            MButton("Duyuru Gönder", { showConfirm = true }, enabled = title.trim().length >= 3 && body.trim().length >= 10, icon = Icons.Rounded.Campaign)
            if (announcements.isNotEmpty()) {
                Text("Son duyuru: ${announcements.first().i("recipients")} alıcı · ${formatAdminTimestamp(announcements.first().l("createdAt"))}", style = MaterialTheme.typography.labelSmall, color = MColors.Ink500)
            }
        }
    }
    if (showConfirm) {
        val targetCity = city.trim().ifBlank { "Tüm kullanıcılar" }
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("Duyuruyu Gönder?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Hedef: $targetCity", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                    Text("Başlık: ${title.trim()}", fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodySmall)
                    Text(body.trim(), style = MaterialTheme.typography.bodySmall, color = MColors.Ink600)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val t = title.trim(); val b = body.trim(); val c = city.trim()
                    showConfirm = false
                    onSend(t, b, c) { title = ""; body = ""; city = "" }
                }) { Text("Gönder") }
            },
            dismissButton = { TextButton(onClick = { showConfirm = false }) { Text("Vazgeç") } }
        )
    }
}

@Composable
private fun AdminLegalDocumentsCard(legalDocs: JsonObject, onPublished: () -> Unit) {
    val backend = LocalBackendRepository.current ?: return
    val toast = LocalToastNotifier.current
    val scope = rememberCoroutineScope()
    val docs = legalDocs.o("documents")
    var kind by remember { mutableStateOf("privacy") }
    var version by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var confirmPublish by remember { mutableStateOf(false) }
    val kindLabel: (String) -> String = { when (it) { "privacy" -> "Gizlilik Politikası"; "terms" -> "Kullanım Koşulları"; "guidelines" -> "Topluluk Kuralları"; else -> "Hesap Silme" } }
    val publish: () -> Unit = {
        scope.launch {
            busy = true
            try {
                backend.command("admin.legal.publish", apiPayload("kind" to kind, "version" to version.trim(), "url" to url.trim()), backend.requestKey("legal"))
                toast?.invoke("Yasal belge yayınlandı", "✓")
                version = ""; url = ""
                onPublished()
            } catch (cancel: CancellationException) { throw cancel }
            catch (e: Exception) { toast?.invoke(friendlyErrorMessage(e, "Yayınlanamadı."), "⚠️") }
            finally { busy = false }
        }
    }
    if (confirmPublish) AlertDialog(
        onDismissRequest = { confirmPublish = false },
        title = { Text("Yeni sürüm yayınlansın mı?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${appText(kindLabel(kind))} · v${version.trim()}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                Text(url.trim(), style = MaterialTheme.typography.bodySmall, color = MColors.Ink600)
                Text(
                    if (kind == "privacy" || kind == "terms") "Yayınlanan sürüm değiştirilemez. Sen dahil tüm kullanıcılar uygulamayı kullanmaya devam etmeden önce yeni sürümü yeniden onaylamak zorunda kalır."
                    else "Yayınlanan sürüm değiştirilemez; düzeltme için yeni bir sürüm yayınlaman gerekir.",
                    style = MaterialTheme.typography.bodySmall, color = MColors.Rose
                )
            }
        },
        confirmButton = { TextButton(onClick = { confirmPublish = false; publish() }) { Text("Yayınla", color = MColors.Rose) } },
        dismissButton = { TextButton(onClick = { confirmPublish = false }) { Text("Vazgeç") } }
    )

    MCard {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("privacy" to "Gizlilik", "terms" to "Koşullar", "guidelines" to "Topluluk", "deletion" to "Veri Silme").forEach { (k, label) ->
                val d = docs.o(k)
                Text("$label: v${d.s("version").ifBlank { "-" }} · ${d.s("url").ifBlank { "Tanımsız" }}", style = MaterialTheme.typography.labelSmall, color = MColors.Ink600, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            MFloatingDropdownBox("Belge türü", kind, listOf("privacy", "terms", "guidelines", "deletion"), kindLabel, { kind = it })
            MPremiumTextField(version, { version = it.take(80) }, label = "Yeni sürüm (ör. 2026.2)")
            MPremiumTextField(url, { url = it.take(2000) }, label = "HTTPS Bağlantı")
            MButton(if (busy) "Yayınlanıyor…" else "Yeni Sürüm Yayınla", { confirmPublish = true }, enabled = !busy && version.trim().isNotEmpty() && url.trim().let { it.length >= 8 && it.startsWith("https://") && !it.contains("localhost") && !it.contains("127.0.0.1") })
        }
    }
}

@Composable
private fun AdminDecisionDialog(
    action: AdminActionSpec,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    val backend = LocalBackendRepository.current ?: return
    val toast = LocalToastNotifier.current
    val scope = rememberCoroutineScope()
    var input by remember(action) { mutableStateOf(action.presetText) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val valid = action.field == null || input.trim().length >= action.minimum

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(action.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                action.message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MColors.Ink600) }
                action.field?.let {
                    if (action.presets.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Hazır şablonlar:", style = MaterialTheme.typography.labelSmall, color = MColors.Ink500, fontWeight = FontWeight.SemiBold)
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                action.presets.forEachIndexed { idx, preset ->
                                    val localizedPreset = appText(preset)
                                    val selected = input.trim() == preset || input.trim() == localizedPreset
                                    Surface(
                                        onClick = { input = localizedPreset; error = null },
                                        shape = RoundedCornerShape(9.dp),
                                        color = if (selected) MColors.BrandTint else Color(0xFFF1F5F9),
                                        border = BorderStroke(1.dp, if (selected) MColors.Brand.copy(alpha = 0.5f) else Color(0xFFE2E8F0))
                                    ) {
                                        Text(
                                            text = "Şablon ${idx + 1}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected) MColors.BrandDeep else MColors.Ink700,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it; error = null },
                        label = { Text("${action.label} (en az ${action.minimum} karakter)") },
                        singleLine = false,
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "${input.trim().length}/${action.minimum}+ karakter",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (valid) MColors.Mint else MColors.Rose
                    )
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MColors.Rose, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && valid,
                onClick = {
                    scope.launch {
                        busy = true; error = null
                        try {
                            val merged = if (action.field == null) action.payload else JsonObject(action.payload + (action.field to kotlinx.serialization.json.JsonPrimitive(input.trim())))
                            backend.command(action.operation, merged, backend.requestKey("adm"))
                            toast?.invoke("İşlem kaydedildi", "✓")
                            onSuccess()
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (failure: Exception) {
                            error = friendlyErrorMessage(failure, "İşlem kaydedilemedi.")
                        } finally {
                            busy = false
                        }
                    }
                }
            ) {
                Text("Onayla", color = if (action.destructive) MColors.Rose else MColors.BrandDeep, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Vazgeç") } }
    )
}

@Composable
private fun AdminTokenDialog(userName: String, balance: Int, userId: String, onSuccess: () -> Unit, onDismiss: () -> Unit) {
    val backend = LocalBackendRepository.current ?: return
    val toast = LocalToastNotifier.current
    val scope = rememberCoroutineScope()
    var amountText by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val requestKey = remember(amountText.trim(), reason.trim()) { backend.requestKey("adm-wallet") }
    val amount = amountText.trim().removePrefix("+").toIntOrNull()
    val valid = amount != null && amount != 0 && kotlin.math.abs(amount) <= 10000 && reason.trim().length >= 10
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Token düzeltmesi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("$userName · Bakiye: $balance TKN", style = MaterialTheme.typography.bodySmall, color = MColors.Ink600)
                OutlinedTextField(
                    value = amountText, onValueChange = { amountText = it.take(7); error = null },
                    label = { Text("Miktar (ör. 50 ekler, -20 düşer)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reason, onValueChange = { reason = it.take(500); error = null },
                    label = { Text("Gerekçe (en az 10 karakter)") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth()
                )
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MColors.Rose, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && valid, onClick = {
                scope.launch {
                    busy = true; error = null
                    try {
                        backend.command("admin.wallet.adjust", apiPayload("userId" to userId, "amount" to amount, "reason" to reason.trim()), requestKey)
                        toast?.invoke("Bakiye güncellendi", "✓")
                        onSuccess()
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (failure: Exception) {
                        error = friendlyErrorMessage(failure, "Bakiye güncellenemedi.")
                    } finally {
                        busy = false
                    }
                }
            }) { Text("Uygula", color = MColors.BrandDeep, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Vazgeç") } }
    )
}

private fun formatAdminTimestamp(epochMillis: Long): String {
    if (epochMillis <= 0L) return "-"
    val dt = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(TimeZone.of("Europe/Istanbul"))
    return "${dt.dayOfMonth}.${dt.monthNumber} ${dt.hour.toString().padStart(2, '0')}:${dt.minute.toString().padStart(2, '0')}"
}
