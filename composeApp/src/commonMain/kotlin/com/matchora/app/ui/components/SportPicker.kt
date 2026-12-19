package com.matchora.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sports
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.matchora.app.domain.Sport
import com.matchora.app.state.*
import com.matchora.app.ui.theme.MColors

/*
 * The one branch picker of the app: SportPickerField (form field), MCompactSportPill (filter pill) and
 * SportPickerSheet (the sheet both of them open).
 *
 * Filter callers pass nothing extra: the sheet lists `sports`, and "Özel / Diğer" stays a plain option.
 *
 * Create/edit callers pass `onManualName`. Each tab then ends with "Listede yok mu? Adını yaz", which opens an
 * inline name field. Confirming it calls onManualName(name, typedInGameTab) INSTEAD of onSelect and closes the
 * sheet: store Sport.CUSTOM together with the name (already trimmed, 2–60 characters) and, where the record has a
 * game flag, set it when the second argument is true. Hand the stored name back as `customName` (and the flag as
 * `customIsGame`) so the field or pill shows the name instead of "Özel / Diğer" and the sheet reopens on the right
 * tab. A caller with its own name field simply leaves `onManualName` out.
 *
 * A form that collects a branch list (community, venue, passport) sets `addsToList` on the field: every pick and
 * every typed name is one more entry, so the sheet offers no current name to rename.
 */

/** A branch label for display: a typed name as it was written, a catalog label in the app language. */
@Composable
fun sportLabelText(sport: Sport, customName: String?): String = typedSportName(sport, customName) ?: appText(sport.label)

/** "emoji label" of one entry of a branch list; see [sportLabelText]. */
@Composable
fun sportBadgeText(badge: SportBadge): String = "${badge.emoji} ${if (badge.typed) badge.label else appText(badge.label)}"

/**
 * Full-width branch field for forms and filters.
 *
 * @param customName typed name shown instead of "Özel / Diğer" when [selectedSport] is [Sport.CUSTOM].
 * @param customIsGame whether that typed branch is a game; the sheet then opens on the game tab.
 * @param onManualName create/edit screens only: enables "Listede yok mu? Adını yaz" and receives the typed name
 * and whether it was typed in the game tab. It replaces [onSelect] for that pick; the caller sets [Sport.CUSTOM].
 * @param addsToList the form keeps a branch list: the field shows [customName], the sheet does not offer it for renaming.
 */
@Composable
fun SportPickerField(
    selectedSport: Sport?,
    onSelect: (Sport?) -> Unit,
    sports: List<Sport> = Sport.entries,
    allowAll: Boolean = true,
    modifier: Modifier = Modifier,
    customName: String? = null,
    customIsGame: Boolean = false,
    onManualName: ((name: String, isGame: Boolean) -> Unit)? = null,
    addsToList: Boolean = false
) {
    var expanded by remember { mutableStateOf(false) }
    val requireAccount = LocalRequireAccount.current
    val typed = typedSportName(selectedSport, customName)
    Surface(
        onClick = { requireAccount { expanded = true } },
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = RoundedCornerShape(13.dp),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        color = Color(0xFFF8FAFC),
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = Color(0xFF203B35)
            ) {
                Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                    if (selectedSport != null) Text(selectedSport.emoji, fontSize = 16.sp)
                    else Icon(Icons.Rounded.Sports, null, Modifier.size(17.dp), tint = Color.White)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                if (typed != null) UserText(
                    typed,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MColors.Ink900,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                ) else Text(
                    selectedSport?.label ?: "Tüm sporları keşfet",
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MColors.Ink900,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${activeBranchCount(sports)} aktif branş",
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    color = MColors.Ink500,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(18.dp), tint = MColors.Ink500)
        }
    }
    if (expanded) SportPickerSheet(
        selectedSport, sports, allowAll,
        onDismiss = { expanded = false },
        onSelect = { onSelect(it); expanded = false },
        customName = customName.takeUnless { addsToList },
        customIsGame = customIsGame && !addsToList,
        onManualName = onManualName?.let { manual -> { name, isGame -> manual(name, isGame); expanded = false } }
    )
}

/**
 * Akış ve filtre kartları içinde yer kaplamayan kompakt branş seçici kapsülü.
 * [customName], [customIsGame] and [onManualName] work as in [SportPickerField].
 */
@Composable
fun MCompactSportPill(
    selectedSport: Sport?,
    onSelect: (Sport?) -> Unit,
    modifier: Modifier = Modifier,
    sports: List<Sport> = Sport.entries,
    allowAll: Boolean = true,
    emptyLabel: String = "Tüm branşlar",
    customName: String? = null,
    customIsGame: Boolean = false,
    onManualName: ((name: String, isGame: Boolean) -> Unit)? = null
) {
    var expanded by remember { mutableStateOf(false) }
    val requireAccount = LocalRequireAccount.current
    val isFiltered = selectedSport != null
    val typed = typedSportName(selectedSport, customName)
    Surface(
        onClick = { requireAccount { expanded = true } },
        shape = RoundedCornerShape(11.dp),
        color = if (isFiltered) MColors.BrandTint else Color(0xFFF8FAFC),
        border = BorderStroke(1.dp, if (isFiltered) MColors.Brand.copy(alpha = 0.35f) else Color(0xFFE2E8F0)),
        modifier = modifier.height(38.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (selectedSport != null) {
                Text(selectedSport.emoji, fontSize = 14.sp)
            } else {
                Icon(
                    imageVector = Icons.Rounded.Sports,
                    contentDescription = null,
                    tint = Color(0xFF203B35),
                    modifier = Modifier.size(16.dp)
                )
            }
            if (typed != null) UserText(
                text = typed,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = MColors.BrandDeep,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            ) else Text(
                text = selectedSport?.label ?: emptyLabel,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (isFiltered) MColors.BrandDeep else MColors.Ink900,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isFiltered && allowAll) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = appText("Branşı temizle"),
                    tint = MColors.BrandDeep,
                    modifier = Modifier
                        .size(17.dp)
                        .clickable { onSelect(null) }
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = if (isFiltered) MColors.BrandDeep else MColors.Ink400,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
    if (expanded) {
        SportPickerSheet(
            selectedSport = selectedSport,
            sports = sports,
            allowAll = allowAll,
            onDismiss = { expanded = false },
            onSelect = { onSelect(it); expanded = false },
            customName = customName,
            customIsGame = customIsGame,
            onManualName = onManualName?.let { manual -> { name, isGame -> manual(name, isGame); expanded = false } }
        )
    }
}

/**
 * The picker sheet: tabs "Spor" / "E-spor & Oyun" (hidden when [sports] holds one kind), a search over both
 * tabs, family chips, "Popüler" first and then one block per family.
 *
 * @param customName the current typed name, shown as the selected manual branch and used to prefill the field.
 * @param customIsGame whether that typed branch is a game.
 * @param onManualName see [SportPickerField]. Null (filters) hides the manual row.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SportPickerSheet(
    selectedSport: Sport?,
    sports: List<Sport> = Sport.entries,
    allowAll: Boolean = true,
    onDismiss: () -> Unit,
    onSelect: (Sport?) -> Unit,
    customName: String? = null,
    customIsGame: Boolean = false,
    onManualName: ((name: String, isGame: Boolean) -> Unit)? = null
) {
    val languageTag = LocalAppLanguage.current.tag
    val manual = onManualName != null
    // With the manual row, typing a name replaces the plain "Özel / Diğer" option.
    val offered = remember(sports, manual) { if (manual) sports - Sport.CUSTOM else sports }
    val tabs = remember(offered) { sportPickerTabs(offered) }
    val typed = typedSportName(selectedSport, customName)
    // A typed game opens on the game tab, so confirming its name again keeps it a game.
    var tab by remember(tabs) { mutableStateOf(sportPickerStartTab(offered, selectedSport, typed != null && customIsGame)) }
    var family by remember(tab) { mutableStateOf<SportFamily?>(null) }
    var query by remember { mutableStateOf("") }
    var manualOpen by remember { mutableStateOf(false) }
    var manualText by remember { mutableStateOf("") }
    val searching = query.isNotBlank()
    val families = remember(offered, tab) { sportPickerSections(offered, tab).mapNotNull { it.family } }
    val sections = remember(offered, tab, family) { sportPickerSections(offered, tab, family) }
    // Labels in the app language are looked up once per sheet, not on every keystroke.
    val catalog = appUiCatalog
    val translated = remember(languageTag, catalog) { mutableMapOf<String, String>() }
    // Search covers both tabs; the open tab's matches come first.
    val results = remember(offered, query, tab, translated) {
        if (!searching) emptyList()
        else groupSportsByTab(searchSports(offered, query) { text -> translated.getOrPut(text) { appUiText(text, languageTag) } }, tab)
    }
    val plainCustom = Sport.CUSTOM in offered
    val openManual = {
        manualText = (typed ?: query.trim()).take(MANUAL_SPORT_NAME_MAX)
        manualOpen = true
    }
    val listState = rememberLazyListState()
    LaunchedEffect(tab, family, query) { listState.scrollToItem(0) }

    ModalBottomSheet(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        tonalElevation = 0.dp,
        scrimColor = Color(0xFF0B1220).copy(alpha = .48f),
        dragHandle = { MPremiumSheetHandle() },
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFFF6F7FA)
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f).imePadding()) {
            // One quiet title row; the old dark banner took a quarter of the screen.
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Sporunu bul", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = MColors.Ink900,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, appText("Kapat"), tint = MColors.Ink500) }
            }
            if (tabs.size > 1) {
                SportTabBar(tabs, tab, { tab = it }, Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            }
            if (onManualName != null && manualOpen) {
                // The name field takes the place of the list, so it never ends up under the keyboard.
                Box(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    ManualNamePanel(
                        value = manualText,
                        onValueChange = { manualText = it.take(MANUAL_SPORT_NAME_MAX) },
                        onCancel = { manualOpen = false },
                        onConfirm = { name -> onManualName(name, tab == SportTab.GAME) }
                    )
                }
            } else {
                SportSearchField(query, { query = it.take(60) }, Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
                if (!searching && families.size > 1) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp)) {
                        item { MChip("Tümü", family == null, { family = null }) }
                        items(families, key = { it.name }) { item -> MChip(item.label, family == item, { family = item }) }
                    }
                }
                LazyColumn(
                    Modifier.weight(1f),
                    state = listState,
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (searching) {
                        results.forEach { (group, found) ->
                            item(key = "found:${group?.name}") {
                                SportGroup(group?.label?.takeIf { tabs.size > 1 }, found.size) {
                                    found.forEachIndexed { index, sport ->
                                        SportRow(sport.emoji, sport.label, selectedSport == sport && typed == null, index < found.lastIndex) { onSelect(sport) }
                                    }
                                }
                            }
                        }
                        if (results.isEmpty()) item(key = "empty") {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Bu aramada branş bulunamadı.", fontSize = 14.sp, color = MColors.Ink500)
                                if (!manual && Sport.CUSTOM in sports) MButton("Özel / Diğer seç", { onSelect(Sport.CUSTOM) }, isPrimary = false)
                            }
                        }
                    } else {
                        if (manual && typed != null) item(key = "typed") {
                            SportGroup(null, 0) { SportRow(Sport.CUSTOM.emoji, typed, true, false, typedByUser = true, onClick = openManual) }
                        }
                        val allInline = allowAll && family == null && sections.isNotEmpty()
                        if (allowAll && family == null && !allInline) item(key = "all") {
                            SportGroup(null, 0) { SportRow("✦", "Tüm branşlar", selectedSport == null, false) { onSelect(null) } }
                        }
                        sections.forEachIndexed { sectionIndex, section ->
                            item(key = "section:${section.title}") {
                                SportGroup(section.title, section.sports.size) {
                                    if (allInline && sectionIndex == 0) SportRow("✦", "Tüm branşlar", selectedSport == null, true) { onSelect(null) }
                                    section.sports.forEachIndexed { index, sport ->
                                        SportRow(sport.emoji, sport.label, selectedSport == sport, index < section.sports.lastIndex) { onSelect(sport) }
                                    }
                                }
                            }
                        }
                        if (plainCustom && family == null) item(key = "custom") {
                            SportGroup(SportFamily.OTHER.label, 0) {
                                SportRow(Sport.CUSTOM.emoji, Sport.CUSTOM.label, selectedSport == Sport.CUSTOM, false) { onSelect(Sport.CUSTOM) }
                            }
                        }
                    }
                }
                // Pinned under the list so a branch that is not listed can always be typed, without scrolling to the end.
                if (manual) ManualEntryBar(openManual)
            }
        }
    }
}

/** Two quiet tabs on one grey track; the open one is a white pill. */
@Composable
private fun SportTabBar(tabs: List<SportTab>, selected: SportTab, onSelect: (SportTab) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(Color(0xFFE8EBF1)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        tabs.forEach { item ->
            val active = item == selected
            Box(
                Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (active) Color.White else Color.Transparent)
                    .selectable(selected = active, role = Role.Tab, onClick = { onSelect(item) }),
                contentAlignment = Alignment.Center
            ) {
                Text(item.label, fontSize = 13.5.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = if (active) MColors.Ink900 else MColors.Ink500, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp))
            }
        }
    }
}

/** One compact search line: no floating label, the placeholder says it. */
@Composable
private fun SportSearchField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(13.dp), color = Color.White, border = BorderStroke(1.dp, MColors.Line)) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Search, null, Modifier.size(19.dp), tint = MColors.Ink400)
            Spacer(Modifier.width(10.dp))
            androidx.compose.foundation.text.BasicTextField(
                value = value, onValueChange = onValueChange, singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MColors.Ink900),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(MColors.BrandDeep),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) Text("Spor ara", style = MaterialTheme.typography.bodyMedium, color = MColors.Ink400, maxLines = 1)
                        inner()
                    }
                }
            )
            if (value.isNotEmpty()) IconButton(onClick = { onValueChange("") }, Modifier.size(40.dp)) {
                Icon(Icons.Rounded.Close, appText("Aramayı temizle"), Modifier.size(18.dp), tint = MColors.Ink500)
            }
        }
    }
}

/** A titled block of flat rows on one white card with a hairline border. */
@Composable
private fun SportGroup(title: String?, count: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (title != null) Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, Modifier.weight(1f, fill = false), fontSize = 11.sp, letterSpacing = .6.sp, fontWeight = FontWeight.Bold,
                color = MColors.Ink500, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (count > 0) Text("$count", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MColors.Ink400)
        }
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Color.White,
            border = BorderStroke(1.dp, MColors.Line)) { Column(content = content) }
    }
}

@Composable
private fun SportRow(
    emoji: String, label: String, selected: Boolean, showDivider: Boolean,
    typedByUser: Boolean = false, onClick: () -> Unit
) {
    Column(Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().background(if (selected) MColors.BrandTint else Color.Transparent)
                .heightIn(min = 46.dp).padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.width(26.dp), contentAlignment = Alignment.Center) { Text(emoji, fontSize = 18.sp) }
            val weight = if (selected) FontWeight.Bold else FontWeight.Medium
            val color = if (selected) MColors.BrandDeep else MColors.Ink900
            // A typed name is shown as written; catalog labels are translated.
            if (typedByUser) UserText(label, Modifier.weight(1f), fontSize = 14.sp, fontWeight = weight, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
            else Text(label, Modifier.weight(1f), fontSize = 14.sp, fontWeight = weight, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (selected) Icon(Icons.Rounded.Check, appText("Seçili"), Modifier.size(18.dp), tint = MColors.BrandDeep)
        }
        if (showDivider) Box(Modifier.fillMaxWidth().padding(start = 52.dp).height(1.dp).background(MColors.LineSoft))
    }
}

/** Always-visible way out for a branch that is not listed: pinned under the list. */
@Composable
private fun ManualEntryBar(onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Color.White)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(MColors.Line))
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 46.dp)
                .padding(horizontal = 20.dp, vertical = 6.dp).navigationBarsPadding(),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.size(28.dp).clip(RoundedCornerShape(9.dp)).background(MColors.BrandTint), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Edit, null, Modifier.size(15.dp), tint = MColors.BrandDeep)
            }
            Text("Listede yok mu? Adını yaz", Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MColors.BrandDeep,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp), tint = MColors.BrandDeep)
        }
    }
}

/** The inline name field for a branch that is not in the list. */
@Composable
private fun ManualNamePanel(value: String, onValueChange: (String) -> Unit, onCancel: () -> Unit, onConfirm: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    val name = manualSportName(value)
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Color.White, border = BorderStroke(1.dp, MColors.Line)) {
        Column(Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Listede yok mu? Adını yaz", Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MColors.Ink900,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, appText("Vazgeç"), Modifier.size(18.dp), tint = MColors.Ink500) }
            }
            Row(Modifier.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = value, onValueChange = onValueChange, singleLine = true,
                    label = { Text("Branş adı") },
                    colors = premiumTextFieldColors(),
                    textStyle = MaterialTheme.typography.bodyMedium,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { name?.let(onConfirm) }),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).focusRequester(focus)
                )
                MPillActionButton("Tamam", { name?.let(onConfirm) }, enabled = name != null)
            }
        }
    }
}
