package com.matchora.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.matchora.app.domain.Sport
import com.matchora.app.state.*
import com.matchora.app.ui.theme.MColors

// ═══════════════════════════════════════════════════════════════════════════════
// KADROYA KATILMA / BAŞVURU ÇEKMECESİ (POZİSYON SEÇİMİ & TAAHHÜT KİLİDİ)
// ═══════════════════════════════════════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubmitJoinRequestSheet(
    event: SportEvent,
    tokenBalance: Int,
    onDismiss: () -> Unit,
    onSubmitRequest: (position: String, note: String) -> Unit,
    onOpenTopUp: () -> Unit
) {
    val suggestedPositions = remember(event.id, event.sport, event.neededRoles) {
        val defaults = when (event.sport) {
            Sport.FOOTBALL -> listOf("Orta Saha (MID)", "Forvet (FWD)", "Defans (DEF)", "Kaleci (GK)", "Kanat")
            Sport.BASKETBALL -> listOf("Point Guard", "Shooting Guard", "Small Forward", "Power Forward", "Center")
            Sport.VOLLEYBALL -> listOf("Smaçör", "Pasör", "Orta Oyuncu", "Libero", "Pasör Çaprazı")
            Sport.TENNIS, Sport.PADEL -> listOf("Tekler Oyuncusu", "Çiftler (Sol)", "Çiftler (Sağ)")
            Sport.ESPORTS_VALORANT, Sport.ESPORTS_CS2 -> listOf("Duelist / Entry", "Initiator / Öncü", "Controller / Smoke", "Sentinel / Anchor", "IGL (Kaptan)")
            Sport.ESPORTS_LOL -> listOf("Mid Laner", "ADC / Carry", "Support / Destek", "Top Laner", "Jungler")
            Sport.ESPORTS_FC -> listOf("1v1 Standart", "2v2 Co-Op")
            else -> listOf("Oyuncu", "Yedek", "Kaptan")
        }
        (event.neededRoles + defaults).map { it.trim() }.filter { it.isNotBlank() }.distinct()
    }

    var selectedPosition by remember(event.id) { mutableStateOf(suggestedPositions.first()) }
    var applicantNote by remember { mutableStateOf("") }
    val hasEnoughTokens = tokenBalance >= event.commitmentTokens

    ModalBottomSheet(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        tonalElevation = 0.dp,
        scrimColor = androidx.compose.ui.graphics.Color(0xFF0B1220).copy(alpha = .48f),

        onDismissRequest = onDismiss,
        containerColor = Color(0xFFF5F6F8),
        dragHandle = { MPremiumSheetHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Başlık
            MSheetHeading(
                title = "Kadroya katıl",
                subtitle = "${event.title} · Son ${event.freeSpots} boş yer",
                icon = Icons.Rounded.Sports,
                onDismiss = onDismiss
            )

            // Pozisyon / Rol Seçimi
            MFloatingDropdownBox(
                label = "Oynamak İstediğin Rol",
                selectedValue = selectedPosition,
                options = suggestedPositions,
                optionLabel = { it },
                onSelect = { selectedPosition = it },
                icon = Icons.Rounded.Sports
            )

            // Kaptana / Organizatöre Not
            MFloatingInputBox(
                label = "Organizatöre Kısa Not",
                value = applicantNote,
                onValueChange = { applicantNote = it.take(500) },
                placeholder = "Örn: Moda'dayım, forma hazır, zamanında gelirim.",
                subtitle = "Kaptana katılım durumunla ilgili kısa bir bilgi bırak.",
                icon = Icons.Rounded.EditNote,
                badgeText = "Opsiyonel",
                singleLine = false,
                minLines = 2,
                maxLines = 3
            )

            // Taahhüt Kilidi Bilgilendirme Kapsülü
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                shadowElevation = 1.dp,
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MColors.BrandTint,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Lock, null, tint = MColors.BrandDeep, modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (event.commitmentTokens > 0) "${event.commitmentTokens} TKN Taahhüt Kilidi" else "Ücretsiz katılım",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MColors.Ink900
                        )
                        Text(
                            text = if (event.commitmentTokens > 0) "Maça gidip check-in yaptığında token hesabına iade edilir ve +2 Güven puanı kazanırsın." else "Maça gidip check-in yaptığında +2 Güven puanı kazanırsın.",
                            fontSize = 10.5.sp,
                            color = MColors.Ink600,
                            lineHeight = 14.sp
                        )
                    }
                }
            }

            // Bakiye ve Aksiyon Butonu
            if (!hasEnoughTokens) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFEF2F2),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Yetersiz Bakiye: Mevcut $tokenBalance TKN",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MColors.Rose
                        )
                        TextButton(onClick = onOpenTopUp) {
                            Text("Token Yükle →", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MColors.Rose)
                        }
                    }
                }
            }

            MButton(
                text = if (!hasEnoughTokens) "Önce Token Yükle" else if (event.commitmentTokens > 0) "Katılım İsteğini Gönder (${event.commitmentTokens} TKN Kilitlensin)" else "Katılım İsteğini Gönder",
                onClick = {
                    if (hasEnoughTokens) {
                        onSubmitRequest(selectedPosition, applicantNote)
                        onDismiss()
                    } else {
                        onOpenTopUp()
                    }
                },
                icon = Icons.Rounded.Send,
                isPrimary = hasEnoughTokens
            )
        }
    }
}
