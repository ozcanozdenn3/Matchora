package com.matchora.app.ui.components

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text as MaterialText
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import com.matchora.app.state.LocalAppLanguage
import com.matchora.app.state.appUiCatalog
import com.matchora.app.state.appUiText

@Composable
fun appText(text: String): String = appUiText(text, LocalAppLanguage.current.tag)

@Composable
fun appText(text: AnnotatedString): AnnotatedString = appUiText(text, LocalAppLanguage.current.tag)

@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current
) {
    LocalizedText(
        AnnotatedString(text), modifier, color, fontSize, fontStyle, fontWeight, fontFamily, letterSpacing, textDecoration,
        textAlign, lineHeight, overflow, softWrap, maxLines, minLines, onTextLayout, style
    )
}

@Composable
fun Text(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current
) {
    LocalizedText(
        text, modifier, color, fontSize, fontStyle, fontWeight, fontFamily, letterSpacing, textDecoration,
        textAlign, lineHeight, overflow, softWrap, maxLines, minLines, onTextLayout, style
    )
}

/**
 * Text a person typed (chat messages, captions, comments): shown exactly as written. The catalog must never
 * touch it, or a one-word message such as "Ara" would reach the reader as "Search".
 */
@Composable
fun UserText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    maxLines: Int = Int.MAX_VALUE,
    style: TextStyle = LocalTextStyle.current
) {
    MaterialText(
        text = text, modifier = modifier, color = color, fontSize = fontSize, fontWeight = fontWeight,
        lineHeight = lineHeight, overflow = overflow, maxLines = maxLines, style = style
    )
}

/**
 * The app's single text sink: localizes [text] and, when the translation replaced the Turkish
 * source, lets it shrink instead of clipping, being ellipsized or wrapping onto more lines than the
 * source needs. Layouts are sized for the Turkish copy, so a longer translation must not make a card
 * taller; untranslated text (Turkish UI, user content, numbers) keeps the stock Material behaviour.
 */
@Composable
internal fun LocalizedText(
    text: AnnotatedString,
    modifier: Modifier,
    color: Color,
    fontSize: TextUnit,
    fontStyle: FontStyle?,
    fontWeight: FontWeight?,
    fontFamily: FontFamily?,
    letterSpacing: TextUnit,
    textDecoration: TextDecoration?,
    textAlign: TextAlign?,
    lineHeight: TextUnit,
    overflow: TextOverflow,
    softWrap: Boolean,
    maxLines: Int,
    minLines: Int,
    onTextLayout: (TextLayoutResult) -> Unit,
    style: TextStyle
) {
    val languageTag = LocalAppLanguage.current.tag
    val catalog = appUiCatalog
    val localized = remember(text, languageTag, catalog) { appUiText(text, languageTag) }
    if (localized.text == text.text) {
        MaterialText(
            localized, modifier, color, fontSize, fontStyle, fontWeight, fontFamily, letterSpacing, textDecoration,
            textAlign, lineHeight, overflow, softWrap, maxLines, minLines, onTextLayout = onTextLayout, style = style
        )
        return
    }

    // Same style resolution as material3.Text.
    val textColor = color.takeOrElse { style.color.takeOrElse { LocalContentColor.current } }
    val merged = style.merge(
        color = textColor,
        fontSize = fontSize,
        fontWeight = fontWeight,
        textAlign = textAlign ?: TextAlign.Unspecified,
        lineHeight = lineHeight,
        fontFamily = fontFamily,
        textDecoration = textDecoration,
        fontStyle = fontStyle,
        letterSpacing = letterSpacing
    )
    val designSize = if (merged.fontSize.isSpecified && merged.fontSize.isSp) merged.fontSize else DefaultFontSize
    // Keep the line spacing proportional so a smaller font also needs less height.
    val scalable = if (merged.lineHeight.isSpecified && merged.lineHeight.isSp) {
        merged.copy(lineHeight = (merged.lineHeight.value / designSize.value).em)
    } else merged
    BasicText(
        text = localized,
        modifier = modifier,
        style = scalable,
        onTextLayout = onTextLayout,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        minLines = minLines,
        autoSize = remember(designSize, text) { ShrinkToFit(designSize, text) }
    )
}

private val DefaultFontSize = 14.sp
private const val MinFontScale = 0.6f
private const val MinParagraphScale = 0.78f
private const val MinFontSizeSp = 7f
private const val MaxExtraLines = 2

/**
 * Keeps a translation inside the space its Turkish [source] was designed for. The translation may use as
 * many lines as the source needs at the same width and shrinks until it does; only when even the smallest
 * size cannot manage that does it take one more line, and when nothing fits it stays at the smallest size.
 * Every path ends by laying out the real text.
 */
private class ShrinkToFit(private val designSize: TextUnit, private val source: AnnotatedString) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        val design = designSize.value
        val atDesign = performLayout(constraints, text, designSize)
        val clipped = atDesign.overflows()
        if (!clipped && atDesign.lineCount <= 1) return designSize
        val budget = if (atDesign.lineCount <= 1) 1 else performLayout(constraints, source, designSize).lineCount.coerceAtLeast(1)
        fun fits(size: Float, lines: Int): Boolean =
            performLayout(constraints, text, size.sp).let { !it.overflows() && it.lineCount <= lines }
        if (!clipped && atDesign.lineCount <= budget) {
            performLayout(constraints, text, designSize)
            return designSize
        }
        val scale = if (budget == 1) MinFontScale else MinParagraphScale
        val floor = minOf(design, maxOf(design * scale, MinFontSizeSp))
        for (extra in 0..MaxExtraLines) {
            val lines = budget + extra
            if (extra > 0 && fits(design, lines)) return designSize
            if (!fits(floor, lines)) continue
            var ok = floor
            var tooBig = design
            repeat(4) {
                val candidate = (ok + tooBig) / 2f
                if (fits(candidate, lines)) ok = candidate else tooBig = candidate
            }
            performLayout(constraints, text, ok.sp)
            return ok.sp
        }
        // Nothing fits: the smallest size shows the most of it before the caller's overflow rule applies.
        performLayout(constraints, text, floor.sp)
        return floor.sp
    }

    override fun equals(other: Any?): Boolean = other is ShrinkToFit && other.designSize == designSize && other.source == source
    override fun hashCode(): Int = 31 * designSize.hashCode() + source.hashCode()
}

private fun TextLayoutResult.overflows(): Boolean =
    didOverflowWidth || didOverflowHeight || (lineCount > 0 && isLineEllipsized(lineCount - 1))
