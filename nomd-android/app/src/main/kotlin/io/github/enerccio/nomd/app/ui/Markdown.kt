package io.github.enerccio.nomd.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Markdown in blocks: headings, list items, tables and paragraphs. */
internal sealed interface Block {
    data class Heading(val level: Int, val text: String) : Block
    data class Item(val mark: String, val text: String, val depth: Int) : Block
    data class Paragraph(val text: String) : Block
    data class Table(val rows: List<List<String>>) : Block
}

private val NUMBERED = Regex("""^(\d+[.)])\s+(.*)$""")
private val RULE = Regex("""^\|?[\s:|-]*-[\s:|-]*\|?$""")

internal fun blocks(text: String): List<Block> {
    val result = mutableListOf<Block>()
    val paragraph = mutableListOf<String>()
    val table = mutableListOf<List<String>>()

    fun flush() {
        if (paragraph.isNotEmpty()) result += Block.Paragraph(paragraph.joinToString(" "))
        paragraph.clear()
        if (table.isNotEmpty()) result += Block.Table(table.toList())
        table.clear()
    }
    for (raw in text.lines()) {
        val depth = raw.takeWhile { it == ' ' }.length / 2
        val line = raw.trim()
        val numbered = NUMBERED.matchEntire(line)
        if (line.startsWith("|")) {
            if (paragraph.isNotEmpty()) flush()
            if (!RULE.matches(line)) table += line.trim('|').split('|').map { it.trim() }
            continue
        }
        when {
            line.isEmpty() || line == "---" || line == "***" -> flush()
            line.startsWith("#") -> {
                flush()
                val level = line.takeWhile { it == '#' }.length
                result += Block.Heading(level, line.drop(level).trim())
            }
            line.startsWith("- ") || line.startsWith("* ") || line.startsWith("+ ") -> {
                flush()
                result += Block.Item("•", line.drop(2).trim(), depth)
            }
            numbered != null -> {
                flush()
                result += Block.Item(numbered.groupValues[1], numbered.groupValues[2], depth)
            }
            else -> paragraph += line
        }
    }
    flush()
    return result
}

private val INLINE = Regex("""\*\*(.+?)\*\*|__(.+?)__|\*(\S(?:.*?\S)?)\*|(?<!\w)_(\S(?:.*?\S)?)_(?!\w)|`([^`]+)`|\[([^\]]+)]\((https?://[^)\s]+)\)""")

/** The inline Markdown of a line: bold, italics, code and links. */
internal fun inline(text: String, link: Color = Color.Unspecified): AnnotatedString = buildAnnotatedString { inline(text, link) }

private fun AnnotatedString.Builder.inline(text: String, link: Color) {
    var at = 0
    for (match in INLINE.findAll(text)) {
        append(text.substring(at, match.range.first))
        val group = match.groupValues
        val bold = group[1] + group[2]
        val italic = group[3] + group[4]
        when {
            bold.isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { inline(bold, link) }
            italic.isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { inline(italic, link) }
            group[5].isNotEmpty() -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(group[5]) }
            else -> withLink(LinkAnnotation.Url(group[7], TextLinkStyles(SpanStyle(color = link, textDecoration = TextDecoration.Underline)))) { append(group[6]) }
        }
        at = match.range.last + 1
    }
    append(text.substring(at))
}

/** What a language model wrote. */
@Composable
fun Markdown(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyMedium) {
    val parts = remember(text) { blocks(text) }
    val link = MaterialTheme.colorScheme.primary
    SelectionContainer(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            parts.forEach { block ->
                when (block) {
                    is Block.Heading -> Text(
                        inline(block.text, link), Modifier.padding(top = 4.dp),
                        style = if (block.level <= 2) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    )
                    is Block.Item -> Row(Modifier.padding(start = (block.depth * 16).dp), Arrangement.spacedBy(8.dp)) {
                        Text(block.mark, style = style)
                        Text(inline(block.text, link), style = style)
                    }
                    is Block.Paragraph -> Text(inline(block.text, link), style = style)
                    is Block.Table -> Table(block, link)
                }
            }
        }
    }
}

@Composable
private fun Table(table: Block.Table, link: Color) {
    val columns = table.rows.maxOf { it.size }
    Row(Modifier.horizontalScroll(rememberScrollState()).background(MaterialTheme.colorScheme.background, RoundedCornerShape(8.dp)).padding(8.dp), Arrangement.spacedBy(14.dp)) {
        repeat(columns) { column ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                table.rows.forEachIndexed { index, row ->
                    Text(
                        inline(row.getOrElse(column) { "" }.ifEmpty { " " }, link), Modifier.widthIn(max = 260.dp), fontSize = 13.sp, maxLines = 1,
                        fontWeight = if (index == 0) FontWeight.Bold else null,
                    )
                }
            }
        }
    }
}
