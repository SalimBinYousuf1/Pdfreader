package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.SaWLimColors
import com.example.util.MarkdownBlock
import com.example.util.MarkdownEngine
import com.example.util.MarkdownRun

fun buildCombinedDecoration(underline: Boolean, strikethrough: Boolean): TextDecoration {
    val list = buildList {
        if (underline) add(TextDecoration.Underline)
        if (strikethrough) add(TextDecoration.LineThrough)
    }
    return if (list.isEmpty()) TextDecoration.None else TextDecoration.combine(list)
}

fun buildMarkdownRunsAnnotatedString(
    runs: List<MarkdownRun>,
    baseColor: Color,
    baseBold: Boolean = false,
    baseItalic: Boolean = false,
    baseUnderline: Boolean = false,
    baseStrikethrough: Boolean = false,
    codeBgColor: Color = Color(0x1C64748B)
): AnnotatedString = buildAnnotatedString {
    runs.forEach { run ->
        val effBold = baseBold || run.bold
        val effItalic = baseItalic || run.italic
        val effUnderline = baseUnderline || run.underline
        val effStrike = baseStrikethrough || run.strikethrough
        val start = length
        append(run.text)
        addStyle(
            style = SpanStyle(
                color = baseColor,
                fontWeight = if (effBold) FontWeight.Bold else FontWeight.Normal,
                fontStyle = if (effItalic) FontStyle.Italic else FontStyle.Normal,
                textDecoration = buildCombinedDecoration(effUnderline, effStrike),
                fontFamily = if (run.code) FontFamily.Monospace else null,
                background = if (run.code) codeBgColor else Color.Unspecified
            ),
            start = start,
            end = length
        )
    }
}

@Composable
fun MarkdownRichText(
    source: String,
    color: Color = SaWLimColors.TextPrimary,
    fontSize: TextUnit = 14.sp,
    lineHeight: TextUnit = fontSize * 1.38f,
    baseBold: Boolean = false,
    baseItalic: Boolean = false,
    baseUnderline: Boolean = false,
    baseStrikethrough: Boolean = false,
    textAlign: TextAlign = TextAlign.Start,
    accentColor: Color = SaWLimColors.GradientEnd,
    dividerColor: Color = SaWLimColors.Divider,
    modifier: Modifier = Modifier
) {
    val blocks = remember(source) { MarkdownEngine.parseBlocks(source) }
    val blockSpacing = ((fontSize.value * 0.25f).coerceIn(1.5f, 6f)).dp
    val ruleHeight = ((fontSize.value * 0.08f).coerceIn(0.6f, 1.4f)).dp

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(blockSpacing)
    ) {
        blocks.forEach { block ->
            when (block) {
                MarkdownBlock.SpacerLine -> {
                    Spacer(Modifier.height(blockSpacing))
                }
                MarkdownBlock.Divider -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .height(ruleHeight)
                            .background(dividerColor)
                    )
                }
                is MarkdownBlock.Heading -> {
                    val scale = when (block.level) {
                        1 -> 1.34f
                        2 -> 1.18f
                        else -> 1.08f
                    }
                    val headingSize = fontSize * scale
                    val annotated = remember(block.runs, color, baseUnderline, baseStrikethrough) {
                        buildMarkdownRunsAnnotatedString(
                            runs = block.runs,
                            baseColor = color,
                            baseBold = true,
                            baseItalic = baseItalic,
                            baseUnderline = baseUnderline,
                            baseStrikethrough = baseStrikethrough
                        )
                    }
                    Text(
                        text = annotated,
                        color = color,
                        fontSize = headingSize,
                        lineHeight = headingSize * 1.25f,
                        textAlign = textAlign,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                is MarkdownBlock.BulletItem -> {
                    val annotated = remember(block.runs, color, baseBold, baseItalic, baseUnderline, baseStrikethrough) {
                        buildMarkdownRunsAnnotatedString(
                            runs = block.runs,
                            baseColor = color,
                            baseBold = baseBold,
                            baseItalic = baseItalic,
                            baseUnderline = baseUnderline,
                            baseStrikethrough = baseStrikethrough
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            color = accentColor,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(end = 5.dp)
                        )
                        Text(
                            text = annotated,
                            color = color,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            textAlign = textAlign,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is MarkdownBlock.NumberedItem -> {
                    val annotated = remember(block.runs, color, baseBold, baseItalic, baseUnderline, baseStrikethrough) {
                        buildMarkdownRunsAnnotatedString(
                            runs = block.runs,
                            baseColor = color,
                            baseBold = baseBold,
                            baseItalic = baseItalic,
                            baseUnderline = baseUnderline,
                            baseStrikethrough = baseStrikethrough
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = block.number,
                            color = color,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(end = 5.dp)
                        )
                        Text(
                            text = annotated,
                            color = color,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            textAlign = textAlign,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is MarkdownBlock.BlockQuote -> {
                    val annotated = remember(block.runs, color, baseBold, baseUnderline, baseStrikethrough) {
                        buildMarkdownRunsAnnotatedString(
                            runs = block.runs,
                            baseColor = color.copy(alpha = (color.alpha * 0.9f).coerceIn(0.1f, 1f)),
                            baseBold = baseBold,
                            baseItalic = true,
                            baseUnderline = baseUnderline,
                            baseStrikethrough = baseStrikethrough
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clip(RoundedCornerShape(4.dp))
                            .background(color.copy(alpha = 0.05f))
                            .padding(vertical = 3.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .fillMaxHeight()
                                .background(accentColor)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = annotated,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            textAlign = textAlign,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is MarkdownBlock.Paragraph -> {
                    val annotated = remember(block.runs, color, baseBold, baseItalic, baseUnderline, baseStrikethrough) {
                        buildMarkdownRunsAnnotatedString(
                            runs = block.runs,
                            baseColor = color,
                            baseBold = baseBold,
                            baseItalic = baseItalic,
                            baseUnderline = baseUnderline,
                            baseStrikethrough = baseStrikethrough
                        )
                    }
                    Text(
                        text = annotated,
                        color = color,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        textAlign = textAlign,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
