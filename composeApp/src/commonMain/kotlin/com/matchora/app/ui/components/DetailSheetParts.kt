package com.matchora.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.matchora.app.ui.theme.MColors

// Shared parts of the detail sheets (listing, venue, club, tournament, community).
// They keep a sheet calm: few boxes, one text size per role, details as tags instead of dotted lines.

/** A short fact: a quiet label over its value. Put a few side by side with `Modifier.weight`. */
@Composable
fun MFact(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MColors.Ink900,
    valueMaxLines: Int = 1
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MColors.Ink400, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = valueMaxLines,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** A secondary detail as a borderless tag, readable at normal size. */
@Composable
fun MDetailTag(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    textColor: Color = MColors.Ink700,
    backgroundColor: Color = MColors.SurfaceMuted
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(backgroundColor)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(14.dp), tint = textColor)
            Spacer(Modifier.width(5.dp))
        }
        Text(text, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = textColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Tags that wrap onto as many lines as they need. Empty and blank entries are skipped. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MDetailTags(
    tags: List<String>,
    modifier: Modifier = Modifier,
    textColor: Color = MColors.Ink700,
    backgroundColor: Color = MColors.SurfaceMuted
) {
    val shown = tags.filter { it.isNotBlank() }
    if (shown.isEmpty()) return
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        shown.forEach { MDetailTag(it, textColor = textColor, backgroundColor = backgroundColor) }
    }
}

/** A few centred figures side by side in one card, divided by hairlines instead of a box each. */
@Composable
fun MDetailFigures(modifier: Modifier = Modifier, figures: List<MDetailFigure>) {
    if (figures.isEmpty()) return
    MCard(modifier = modifier.fillMaxWidth(), elevation = 1.dp) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            figures.forEachIndexed { index, figure ->
                if (index > 0) Spacer(Modifier.width(1.dp).height(28.dp).background(MColors.LineSoft))
                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(figure.value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = figure.color, maxLines = 1)
                        if (figure.icon != null) {
                            Spacer(Modifier.width(2.dp))
                            Icon(figure.icon, null, tint = figure.color, modifier = Modifier.size(13.dp))
                        }
                    }
                    Text(figure.label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MColors.Ink500, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

data class MDetailFigure(val value: String, val label: String, val color: Color = MColors.Ink900, val icon: ImageVector? = null)

/** A notice inside a sheet: tinted and borderless, so it informs without becoming one more box. */
@Composable
fun MDetailNotice(
    title: String,
    icon: ImageVector,
    tint: Color,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    detail: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(backgroundColor)
            .padding(start = 12.dp, end = if (trailing != null) 4.dp else 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = tint)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, color = tint)
            if (!detail.isNullOrBlank()) Text(detail, fontSize = 12.sp, lineHeight = 16.sp, color = MColors.Ink600)
        }
        trailing?.invoke()
    }
}

/** A section title with a quiet note on the right, for example a count. */
@Composable
fun MDetailSectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    note: String? = null,
    noteColor: Color = MColors.Ink500
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            modifier = Modifier.weight(1f),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = MColors.Ink900,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!note.isNullOrBlank()) Text(note, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = noteColor, maxLines = 1)
    }
}

/** One card holding a list of rows separated by hairlines, instead of one card per row. */
@Composable
fun <T> MDetailRows(
    rows: List<T>,
    modifier: Modifier = Modifier,
    dividerInset: androidx.compose.ui.unit.Dp = 62.dp,
    row: @Composable ColumnScope.(T) -> Unit
) {
    if (rows.isEmpty()) return
    MCard(modifier = modifier.fillMaxWidth(), elevation = 1.dp) {
        rows.forEachIndexed { index, item ->
            if (index > 0) HorizontalDivider(Modifier.padding(start = dividerInset), color = MColors.LineSoft)
            row(item)
        }
    }
}

/** A small figure at the end of a list row, such as reliability: an icon that names it and the value. */
@Composable
fun MRowStat(icon: ImageVector, value: String, tint: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = appText(label), tint = tint, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(3.dp))
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MColors.Ink700, maxLines = 1)
    }
}

/** A quiet capital label that opens a block inside a card. */
@Composable
fun MDetailLabel(text: String, modifier: Modifier = Modifier, color: Color = MColors.Ink400) {
    Text(text, modifier = modifier, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** One secondary action of a detail sheet. [count] shows next to the icon when above zero. */
class MDetailAction(
    val label: String,
    val icon: ImageVector,
    val tint: Color = MColors.BrandDeep,
    val labelColor: Color = MColors.Ink800,
    val count: Int = 0,
    val onClick: () -> Unit
)

/** A secondary action as a quiet tile: an icon over a one-word label. */
@Composable
fun MDetailActionTile(action: MDetailAction, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFFF4F6FA))
            .clickable(role = Role.Button, onClick = action.onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(action.icon, null, Modifier.size(20.dp), tint = action.tint)
            if (action.count > 0) UserText(action.count.toString(), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = action.tint)
        }
        Text(action.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = action.labelColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The secondary actions of a detail sheet in one row of equal tiles, instead of buttons of different shapes. */
@Composable
fun MDetailActions(actions: List<MDetailAction>, modifier: Modifier = Modifier) {
    if (actions.isEmpty()) return
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        actions.forEach { MDetailActionTile(it, Modifier.weight(1f)) }
    }
}
