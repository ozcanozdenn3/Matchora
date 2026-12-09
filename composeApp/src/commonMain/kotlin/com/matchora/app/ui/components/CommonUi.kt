package com.matchora.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import com.matchora.app.data.i
import com.matchora.app.data.o
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.matchora.app.state.Toast
import com.matchora.app.state.ToastKind
import com.matchora.app.ui.theme.MColors
import com.matchora.app.ui.theme.MGradients

// ═══════════════════════════════════════════════════════════════════════════════
// PREMIUM LIGHT ELEVATED CARD
// Beyaz arka plan üzerinde kristal netliğinde, Apple/Nike tarzı minimal derinlik
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
fun MCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    elevation: Dp = 2.dp,
    borderColor: Color = Color(0xFFE2E8F0),
    backgroundColor: Color = Color.White,
    borderWidth: Dp = 1.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interaction = remember { MutableInteractionSource() }
    var cardMod = modifier.pressMotion(interaction)
        .padding(vertical = 2.dp)
        .shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = Color(0x140B1220),
            spotColor = Color(0x1E0B1220)
        )
        .clip(shape)
        .background(backgroundColor)
        .premiumSurface()
        .border(borderWidth, borderColor, shape)

    if (onClick != null) {
        cardMod = cardMod.clickable(
            interactionSource = interaction,
            indication = ripple(),
            onClick = onClick
        )
    }

    Column(
        modifier = cardMod,
        content = content
    )
}

// ═══════════════════════════════════════════════════════════════════════════════
// UNIFIED SCREEN HEADER CARD (Hiçbir Başlık Boşta Kalmasın)
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
fun MScreenHeaderCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    trailingContent: (@Composable () -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        shadowElevation = 5.dp,
        border = BorderStroke(1.dp, Color(0xFFE4E9F2)),
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .shadow(
                elevation = 7.dp,
                shape = RoundedCornerShape(18.dp),
                ambientColor = Color(0x260B1220),
                spotColor = Color(0x360B1220)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = MColors.Ink900,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 12.sp,
                    color = MColors.Ink500,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (trailingContent != null) {
                Spacer(modifier = Modifier.width(10.dp))
                trailingContent()
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// UNIFIED MODULE CONTAINER CARD (Birleşik Modüler Kart)
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
fun MModuleCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    iconEmoji: String? = null,
    badgeText: String? = null,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
    elevation: Dp = 3.dp,
    borderColor: Color = MColors.Line,
    backgroundColor: Color = Color.White,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    MCard(modifier = modifier.fillMaxWidth(), cornerRadius = 24.dp,
        backgroundColor = backgroundColor, elevation = elevation, borderColor = borderColor) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (title != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (iconEmoji != null) {
                            Box(Modifier.size(38.dp).background(MColors.BrandTint, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { Text(text = iconEmoji, fontSize = 20.sp) }
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = MColors.Ink900,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (subtitle != null) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontSize = 12.sp,
                                    color = MColors.Ink500,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (badgeText != null) {
                        MBadge(
                            text = badgeText,
                            textColor = MColors.Brand,
                            backgroundColor = MColors.BrandTint
                        )
                    } else if (actionText != null && onActionClick != null) {
                        Text(
                            text = actionText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MColors.Brand,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable(onClick = onActionClick)
                        )
                    }
                }
                Box(Modifier.padding(horizontal = 18.dp).fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(listOf(MColors.Brand.copy(alpha = .25f), MColors.LineSoft, Color.Transparent))))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// UNIFIED SUB-ITEM TILE (Kart İçi Düzenli Alt Zemin)
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
fun MSubCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color = Color.White,
    borderColor: Color = Color(0xFFE2E8F0),
    cornerRadius: Dp = 14.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    var mod = modifier
        .fillMaxWidth()
        .padding(vertical = 2.dp)
        .shadow(
            elevation = 1.dp,
            shape = shape,
            ambientColor = Color(0x100B1220),
            spotColor = Color(0x140B1220)
        )
        .clip(shape)
        .background(backgroundColor)
        .border(1.dp, borderColor, shape)

    if (onClick != null) {
        mod = mod.clickable(onClick = onClick)
    }

    Column(
        modifier = mod.padding(13.dp),
        content = content
    )
}

// ═══════════════════════════════════════════════════════════════════════════════
// SECTION HEADER
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
fun MSectionHeader(
    title: String,
    subtitle: String? = null,
    actionText: String? = null,
    actionIcon: ImageVector? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MColors.Ink900,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MColors.Ink500,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (actionText != null && onActionClick != null) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = actionText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MColors.Brand,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                if (actionIcon != null) {
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(
                        imageVector = actionIcon,
                        contentDescription = null,
                        tint = MColors.Brand,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// BADGE & TAGS
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
fun MBadge(
    text: String,
    textColor: Color,
    backgroundColor: Color,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(backgroundColor)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        Text(
            text = text,
            color = textColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// CHEMISTRY & COMPATIBILITY PILL (Guaranteed single line, never drops label below number)
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
fun MChemistryBadge(
    percent: Int,
    label: String = "Uyum",
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color(0xFFF0FDF4),
        border = BorderStroke(1.dp, Color(0x3515803D)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = "%$percent",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF15803D),
                softWrap = false,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF15803D),
                softWrap = false,
                maxLines = 1
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// FILTER CHIP (Executive Light Luxury Pill)
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
fun MChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emoji: String? = null
) {
    val chipColor by animateColorAsState(
        targetValue = if (selected) MColors.Ink900 else Color(0xFFF8FAFC),
        label = "filter_color"
    )
    Surface(
        shape = RoundedCornerShape(11.dp),
        color = chipColor,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MColors.Ink900 else Color(0xFFE2E8F0)
        ),
        shadowElevation = if (selected) 1.dp else 0.dp,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.heightIn(min = 36.dp).padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (emoji != null) {
                Text(text = emoji, fontSize = 13.sp)
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = text,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (selected) Color.White else MColors.Ink700,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// BUTTONS
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
fun MButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isPrimary: Boolean = true,
    isDestructive: Boolean = false,
    enabled: Boolean = true,
    height: Dp = 46.dp
) {
    val interaction = remember { MutableInteractionSource() }
    val bg = when {
        !enabled -> MColors.Ink200
        isDestructive -> MColors.Rose
        isPrimary -> MColors.BrandDeep
        else -> MColors.Surface
    }
    val contentColor = when {
        !enabled -> MColors.Ink400
        isPrimary || isDestructive -> Color.White
        else -> MColors.Ink900
    }
    val borderCol = if (!isPrimary && !isDestructive && enabled) MColors.Line else Color.Transparent
    val backgroundBrush = if (isPrimary && enabled && !isDestructive) {
        MGradients.Brand
    } else {
        Brush.linearGradient(listOf(bg, bg))
    }

    Box(
        modifier = modifier.pressMotion(interaction)
            .fillMaxWidth()
            .heightIn(min = height)
            .shadow(
                elevation = if (isPrimary && enabled) 2.dp else 0.dp,
                shape = RoundedCornerShape(14.dp),
                ambientColor = if (isPrimary) MColors.Brand.copy(alpha = 0.25f) else Color.Transparent,
                spotColor = if (isPrimary) MColors.Brand.copy(alpha = 0.35f) else Color.Transparent
            )
            .clip(RoundedCornerShape(14.dp))
            .background(backgroundBrush)
            .border(1.dp, borderCol, RoundedCornerShape(14.dp))
            .clickable(interactionSource = interaction, indication = ripple(), enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                color = contentColor,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = true,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// GLOBAL TOP APP BAR (Action Center, Token Pill, Menu, Notifications, Avatar)
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
fun MTopBar(
    currentCity: String,
    currentDistrict: String = "Kadıköy",
    isGpsActive: Boolean = false,
    tokenBalance: Int,
    unreadNotifications: Int,
    isLoggedIn: Boolean = true,
    onOpenAuth: () -> Unit = {},
    onOpenWallet: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenProfile: () -> Unit,
    onCityClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MColors.Surface,
            shadowElevation = 7.dp,
            border = BorderStroke(1.dp, Brush.linearGradient(listOf(Color.White, Color(0xFFF1DCD0), Color.White)))
        ) {
            Row(
                Modifier.fillMaxWidth()
                    .background(Brush.linearGradient(listOf(Color.White, Color(0xFFFFF7F1), Color.White)))
                    .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Sol Logo / Profil Avatar
                Box(
                    Modifier.size(42.dp)
                        .shadow(3.dp, RoundedCornerShape(14.dp))
                        .clip(RoundedCornerShape(14.dp))
                        .background(MGradients.Brand)
                        .clickable(onClick = if (isLoggedIn) onOpenProfile else onOpenAuth),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Explore, "Matchora pusulası", tint = Color.White, modifier = Modifier.size(25.dp))
                }
                Spacer(Modifier.width(10.dp))

                // Marka & İlçe
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "MATCHORA",
                        modifier = Modifier.clickable(onClick = if (isLoggedIn) onOpenProfile else onOpenAuth),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.5.sp,
                        color = MColors.Ink900
                    )
                }

                // Sağ Taraf: Giriş Yapıldıysa Premium Token Kapsülü; Misafir ise Eşleşen Giriş Kapsülü
                if (isLoggedIn) {
                    Surface(
                        onClick = onOpenWallet,
                        shape = RoundedCornerShape(14.dp),
                        color = MColors.Ink900,
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, Color(0xFFFFB68F).copy(alpha = 0.42f))
                    ) {
                        Row(
                            modifier = Modifier
                                .background(Brush.linearGradient(listOf(Color(0xFF1F2D42), MColors.Ink900)))
                                .height(38.dp)
                                .padding(start = 7.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .background(Color(0xFFFFB68F).copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                                    .border(1.dp, Color(0xFFFFB68F).copy(alpha = 0.35f), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Toll,
                                    contentDescription = null,
                                    tint = Color(0xFFFFC599),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "$tokenBalance",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "TKN",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.4.sp,
                                    color = Color(0xFFFFB68F),
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(bottom = 1.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .background(Color(0xFF283A54), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = Color(0xFFFFC599),
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                } else {
                    Surface(
                        onClick = onOpenAuth,
                        shape = RoundedCornerShape(14.dp),
                        color = MColors.Brand,
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier
                                .background(MGradients.Brand)
                                .height(38.dp)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.PersonOutline, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Text("Giriş", style = MaterialTheme.typography.titleSmall, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }

                IconButton(onClick = onOpenNotifications, modifier = Modifier.size(40.dp)) {
                    BadgedBox(badge = { if (unreadNotifications > 0) Badge(containerColor = MColors.BrandDeep) }) {
                        Icon(Icons.Rounded.NotificationsNone, "Bildirimler", tint = MColors.Ink700, modifier = Modifier.size(23.dp))
                    }
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// KEŞFET MENÜSÜ BOTTOM SHEET (Yarış & Ağ)
// ═══════════════════════════════════════════════════════════════════════════════
/** What club admission or a team's tournament registration costs when the server's schedule is not loaded yet. */
internal const val ENTRY_FEE = 5
/** What joining a match or a community costs when the server's schedule is not loaded yet. */
internal const val EVENT_JOIN_FEE = 5
/** What publishing a listing costs when the server's schedule is not loaded yet. */
internal const val LISTING_FEE = 10
/** What the emergency player call adds to a listing when the server's schedule is not loaded yet. */
internal const val EMERGENCY_CALL_FEE = 20

@Composable
private fun serverFee(key: String, fallback: Int): Int = LocalBackendRepository.current?.configurations?.collectAsState()?.value?.o("fees")?.i(key, fallback) ?: fallback

/** What this athlete's next club or community costs: the server charges `firstTeam`/`firstCommunity` for the first one. */
@Composable
private fun myFee(key: String, fallback: Int): Int {
    val base = serverFee(key, fallback)
    return LocalBackendRepository.current?.snapshots?.collectAsState()?.value?.o("myFees")?.i(key, base) ?: base
}

@Composable
internal fun listingFee(): Int = serverFee("listing", LISTING_FEE)

@Composable
internal fun eventJoinFee(): Int = serverFee("eventJoin", EVENT_JOIN_FEE)

@Composable
internal fun communityJoinFee(): Int = serverFee("communityJoin", EVENT_JOIN_FEE)

@Composable
internal fun entryFee(): Int = serverFee("join", ENTRY_FEE)

@Composable
internal fun tournamentEntryFee(): Int = serverFee("tournamentEntry", ENTRY_FEE)

/** Booking a venue slot is free unless the server's schedule says otherwise. */
@Composable
internal fun bookingFee(): Int = serverFee("booking", 0)

/** Tournaments published while registration was free carry "entry is free" in their note; it is dropped once registration costs tokens. */
internal fun tournamentFeeNote(note: String, registrationFee: Int): String = if (registrationFee > 0) note.removePrefix("Katılım ücretsiz · ") else note

@Composable
internal fun emergencyCallFee(): Int = serverFee("emergency", EMERGENCY_CALL_FEE)

@Composable
internal fun teamCreationFee(): Int = myFee("team", TEAM_CREATION_FEE)

@Composable
internal fun communityCreationFee(): Int = myFee("community", COMMUNITY_CREATION_FEE)

@Composable
internal fun venueApplicationFee(): Int = serverFee("venueApplication", VENUE_APPLICATION_FEE)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreMenuSheet(
    selectedTab: Int,
    onDismiss: () -> Unit,
    onSelectTab: (Int) -> Unit
) {
    val fees = LocalBackendRepository.current?.configurations?.collectAsState()?.value?.o("fees")
    val teamFee = teamCreationFee()
    val venueFee = venueApplicationFee()
    val communityFee = communityCreationFee()
    val tournamentFee = fees?.i("tournament", 20) ?: 20
    ModalBottomSheet(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        tonalElevation = 0.dp,
        scrimColor = Color(0xFF0B1220).copy(alpha = .48f),
        onDismissRequest = onDismiss,
        containerColor = Color(0xFFF6F7FA),
        dragHandle = { MPremiumSheetHandle() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            MSheetHeading(
                title = "Matchora'da keşfet",
                subtitle = "Spor hayatının diğer alanları",
                icon = Icons.Rounded.GridView,
                onDismiss = onDismiss
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExploreMenuCard(
                    tab = 2,
                    selected = selectedTab == 2,
                    badge = "REKABET & LİG",
                    title = "Yarış",
                    description = "Sıralamalar, turnuvalar ve takımlar",
                    icon = Icons.Rounded.EmojiEvents,
                    tags = listOf(if (teamFee > 0) "Kulüp kur · $teamFee" else "Kulüp kur · Ücretsiz", "Turnuva kur · $tournamentFee"),
                    onClick = {
                        onDismiss()
                        onSelectTab(2)
                    }
                )
                ExploreMenuCard(
                    tab = 3,
                    selected = selectedTab == 3,
                    badge = "KULÜP & TESİS",
                    title = "Ağ",
                    description = "Topluluklar, kulüpler ve tesisler",
                    icon = Icons.Rounded.Groups,
                    tags = listOf(if (venueFee > 0) "Tesis kur · $venueFee" else "Tesis kur · Ücretsiz", if (communityFee > 0) "Topluluk aç · $communityFee" else "Topluluk aç · Ücretsiz"),
                    onClick = {
                        onDismiss()
                        onSelectTab(3)
                    }
                )
                ExploreMenuCard(
                    tab = 4,
                    selected = selectedTab == 4,
                    badge = "MESAJ & ANI",
                    title = "Sohbet",
                    description = "Takım sohbetleri, kişisel mesajlar ve saha anıları",
                    icon = Icons.Rounded.Forum,
                    tags = listOf("Takım sohbetleri", "Kişisel mesajlar", "Saha anıları"),
                    onClick = {
                        onDismiss()
                        onSelectTab(4)
                    }
                )
            }
        }
    }
}

@Composable
private fun ExploreMenuCard(
    tab: Int,
    selected: Boolean,
    badge: String,
    title: String,
    description: String,
    icon: ImageVector,
    tags: List<String>,
    onClick: () -> Unit
) {
    val goldWarm = Color(0xFFD5B488)
    val goldSoft = Color(0xFFE5DDD0)
    val goldRim = Color(0xFFC8A273)
    val bronze = Color(0xFF96704D)
    val bronzeDark = Color(0xFF7A5838)

    val borderBrush = Brush.linearGradient(
        if (selected) {
            listOf(goldWarm, bronze.copy(alpha = 0.72f), Color(0xFFF0D7B0), goldRim)
        } else {
            listOf(goldWarm.copy(alpha = 0.85f), bronze.copy(alpha = 0.42f), goldSoft, goldRim.copy(alpha = 0.75f))
        }
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = Color.White,
        shadowElevation = if (selected) 9.dp else 7.dp,
        border = BorderStroke(if (selected) 2.dp else 1.1.dp, if (selected) MGradients.Mint else borderBrush),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(Color.White, Color(0xFFFDFAF5))))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .shadow(2.dp, RoundedCornerShape(12.dp))
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFFC89D66), bronze, Color(0xFF6A4B2F))
                                )
                            )
                            .border(1.dp, Color(0xFFF3DEC0), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = Color(0xFFF7F0E4),
                                border = BorderStroke(0.9.dp, Color(0xFFDDC5A2))
                            ) {
                                Text(
                                    text = badge,
                                    fontSize = 9.5.sp,
                                    letterSpacing = 0.6.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = bronzeDark,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                                )
                            }
                            if (selected) {
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = bronzeDark
                                ) {
                                    Text(
                                        text = "AÇIK",
                                        fontSize = 9.sp,
                                        letterSpacing = 0.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = title,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MColors.Ink900,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = description,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = Color(0xFF475569),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = Color(0xFFF8F2E8),
                        border = BorderStroke(1.dp, Color(0xFFD8C09A)),
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = bronzeDark,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.8.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(goldWarm.copy(alpha = 0.48f), Color(0xFFEAE2D6), Color.Transparent)
                            )
                        )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tags.forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFFAF6F0),
                            border = BorderStroke(0.9.dp, Color(0xFFE4D5BF))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = tag,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF334155),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

val LocalToastNotifier = staticCompositionLocalOf<((String, String) -> Unit)?> { null }

private fun cleanToastMessage(raw: String): String =
    raw.trim().removePrefix("✓ ").removePrefix("⚠️ ").removePrefix("✕ ").removePrefix("ℹ️ ").removePrefix("✅ ").trim()

// ═══════════════════════════════════════════════════════════════════════════════
// TOAST BANNER (Minimal, Sleek Floating Status Pill)
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
fun MToastBanner(
    toast: Toast?,
    busyMessage: String? = null,
    onRetry: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val activeToast = toast
    val activeBusy = if (activeToast == null) busyMessage else null
    AnimatedVisibility(
        visible = activeToast != null || activeBusy != null,
        enter = slideInVertically(
            animationSpec = androidx.compose.animation.core.spring(
                dampingRatio = 0.8f,
                stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
            )
        ) { -it * 2 } + fadeIn(),
        exit = slideOutVertically { -it * 2 } + fadeOut(),
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        if (activeToast != null || activeBusy != null) {
            val rawMessage = activeToast?.message ?: activeBusy.orEmpty()
            val messageText = cleanToastMessage(rawMessage)
            val kind = when {
                activeBusy != null -> ToastKind.INFO
                else -> activeToast?.kind ?: ToastKind.SUCCESS
            }
            val borderTint = when {
                activeBusy != null -> Color.White.copy(alpha = 0.14f)
                kind == ToastKind.OFFLINE -> MColors.Amber.copy(alpha = 0.42f)
                kind == ToastKind.ERROR -> MColors.Rose.copy(alpha = 0.44f)
                else -> Color.White.copy(alpha = 0.12f)
            }
            val badgeBg = when {
                activeBusy != null -> MColors.Brand.copy(alpha = 0.18f)
                kind == ToastKind.OFFLINE -> MColors.Amber.copy(alpha = 0.18f)
                kind == ToastKind.ERROR -> MColors.Rose.copy(alpha = 0.20f)
                kind == ToastKind.INFO -> Color(0xFFE5C89E).copy(alpha = 0.16f)
                else -> MColors.Mint.copy(alpha = 0.20f)
            }
            val showRetry = activeToast != null &&
                (kind == ToastKind.OFFLINE || kind == ToastKind.ERROR) &&
                onRetry != null

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 6.dp, start = 16.dp, end = 16.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFF141D28),
                    border = BorderStroke(1.dp, borderTint),
                    shadowElevation = 10.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .wrapContentWidth()
                        .widthIn(max = 372.dp)
                        .then(
                            if (activeToast != null && onDismiss != null && !showRetry) {
                                Modifier.clickable { onDismiss() }
                            } else Modifier
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(
                            start = 10.dp,
                            end = if (showRetry) 8.dp else 14.dp,
                            top = 8.dp,
                            bottom = 8.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(badgeBg),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                activeBusy != null -> CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = MColors.BrandLight
                                )
                                kind == ToastKind.OFFLINE -> Icon(
                                    imageVector = Icons.Rounded.WifiOff,
                                    contentDescription = null,
                                    tint = MColors.Amber,
                                    modifier = Modifier.size(15.dp)
                                )
                                kind == ToastKind.ERROR -> Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = Color(0xFFFB7185),
                                    modifier = Modifier.size(16.dp)
                                )
                                kind == ToastKind.INFO -> Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = Color(0xFFF0D7B0),
                                    modifier = Modifier.size(15.dp)
                                )
                                else -> Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color(0xFF34D399),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Text(
                            text = messageText,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )

                        if (showRetry) {
                            Surface(
                                onClick = { onRetry?.invoke() },
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "Tekrar",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


/** A single, consistent tab treatment without nested badges or competing accent colors. */
@Composable
fun MSegmentedControl(labels: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    if (labels.isEmpty()) return
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(17.dp), color = Color.White,
        border = BorderStroke(1.dp, MColors.Line), shadowElevation = 3.dp) {
        BoxWithConstraints(Modifier.padding(4.dp)) {
            val segmentWidth = maxWidth / labels.size
            val offset by animateDpAsState(segmentWidth * selectedIndex.coerceIn(0, labels.lastIndex),
                spring(dampingRatio = .85f, stiffness = 400f), label = "menu_capsule")
            Box(Modifier.matchParentSize()) {
                Box(Modifier.offset(x = offset).width(segmentWidth).fillMaxHeight()
                    .clip(RoundedCornerShape(12.dp)).background(MGradients.Ink)
                    .border(1.dp, Color(0xFF40516A), RoundedCornerShape(12.dp)))
            }
            Row(Modifier.fillMaxWidth()) {
                labels.forEachIndexed { index, label ->
                    val color by animateColorAsState(if (selectedIndex == index) Color.White else MColors.Ink500, label = "menu_label")
                    Box(Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(12.dp))
                        .selectable(selected = selectedIndex == index, role = Role.Tab, onClick = { onSelect(index) }).padding(horizontal = 4.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                            color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
fun AppLanguagePill(modifier: Modifier = Modifier, darkSurface: Boolean = false) {
    val currentLanguage = com.matchora.app.state.LocalAppLanguage.current
    val onLanguageChange = com.matchora.app.state.LocalOnAppLanguageChange.current
    var expanded by remember { mutableStateOf(false) }
    val bgColor = if (darkSurface) Color.White.copy(alpha = 0.10f) else Color(0xFFF1F5F9)
    val borderColor = if (darkSurface) Color(0xFFE1C49D).copy(alpha = 0.38f) else Color(0xFFE2E8F0)
    val contentTint = if (darkSurface) Color(0xFFE1C49D) else MColors.Ink800
    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(10.dp),
            color = bgColor,
            border = BorderStroke(0.9.dp, borderColor)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val languageLabel = appText("Uygulama Dili")
                UserText(currentLanguage.flag, Modifier.semantics { contentDescription = languageLabel }, fontSize = 13.sp, maxLines = 1)
                Text(
                    text = currentLanguage.tag.substringBefore('-').uppercase(),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = contentTint,
                    maxLines = 1
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.widthIn(min = 190.dp).heightIn(max = 380.dp)
        ) {
            com.matchora.app.state.supportedAppLanguages.forEach { language ->
                val isSelected = language.tag == currentLanguage.tag
                DropdownMenuItem(
                    leadingIcon = { UserText(language.flag, fontSize = 17.sp) },
                    text = {
                        Text(
                            text = language.label,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MColors.BrandDeep else MColors.Ink900
                        )
                    },
                    onClick = {
                        expanded = false
                        onLanguageChange(language.tag)
                    },
                    trailingIcon = if (isSelected) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, tint = MColors.BrandDeep, modifier = Modifier.size(16.dp)) }
                    } else null
                )
            }
        }
    }
}

/** Yarış ve Ağ ekranlarındaki filtreleri tek, bütün bir panelde toplar; sekme çubuğuyla aynı yüzeyi kullanır. */
@Composable
fun MFilterPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(17.dp), color = Color.White,
        border = BorderStroke(1.dp, MColors.Line), shadowElevation = 3.dp) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

/** Sekme menüsü ve filtrelerin tek, yüzen beyaz kartı. Altındaki kartlar bunun ayrı bir parçasıdır. */
@Composable
fun MSegmentMergedPanel(
    segment: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(17.dp), color = Color.White,
        border = BorderStroke(1.dp, MColors.Line), shadowElevation = 3.dp) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            segment()
            content()
        }
    }
}

/** Liste öğesi olarak kullanılır: kalan liste yüksekliğini tamamen doldurur. */
@Composable
fun LazyItemScope.MEmptyStateFill(icon: ImageVector, title: String, hint: String? = null) =
    MEmptyState(icon, title, hint, modifier = Modifier.fillParentMaxHeight(), centered = true)

/** Liste boşken gösterilen tek tip, sakin durum kartı. */
@Composable
fun MEmptyState(icon: ImageVector, title: String, hint: String? = null, modifier: Modifier = Modifier, centered: Boolean = false) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = Color.White, border = BorderStroke(1.dp, MColors.Line)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 26.dp).then(if (centered) Modifier.fillMaxHeight() else Modifier),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (centered) Arrangement.spacedBy(10.dp, Alignment.CenterVertically) else Arrangement.spacedBy(10.dp)
        ) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(MColors.BrandTint), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(22.dp), tint = MColors.BrandDeep)
            }
            Text(title, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, color = MColors.Ink800,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            if (hint != null) Text(hint, fontSize = 12.sp, lineHeight = 17.sp, color = MColors.Ink500,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

/** Uzun formları okunur bölümlere ayıran sade başlık. */
@Composable
fun MFormSectionLabel(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(width = 3.dp, height = 13.dp).clip(RoundedCornerShape(2.dp)).background(MColors.Brand))
        Text(text, fontSize = 12.sp, letterSpacing = .4.sp, fontWeight = FontWeight.Bold, color = MColors.Ink800)
        Box(Modifier.weight(1f).height(1.dp).background(MColors.Line))
    }
}

/** İsteğe bağlı alanları varsayılan olarak kapalı tutan bölüm; form ilk açıldığında yalnızca gerekli alanlar görünür. */
@Composable
fun MCollapsibleSection(
    icon: ImageVector,
    title: String,
    summary: String = "İsteğe bağlı · varsayılanlar hazır",
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initiallyExpanded) }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = Color.White, border = BorderStroke(1.dp, MColors.Line)) {
        Column {
            Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(MColors.BrandTint), contentAlignment = Alignment.Center) {
                    Icon(icon, null, Modifier.size(16.dp), tint = MColors.BrandDeep)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MColors.Ink900, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(summary, fontSize = 11.5.sp, color = MColors.Ink500, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, Modifier.size(22.dp), tint = MColors.Ink500)
            }
            androidx.compose.animation.AnimatedVisibility(visible = expanded) {
                Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp), content = content)
            }
        }
    }
}
