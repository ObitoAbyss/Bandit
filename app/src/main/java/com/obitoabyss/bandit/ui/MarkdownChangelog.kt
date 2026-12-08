package com.obitoabyss.bandit.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

@Immutable
sealed class MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock()
    data class Paragraph(val text: String) : MarkdownBlock()
    data class BulletItem(val text: String) : MarkdownBlock()
    data class NumberedItem(val number: String, val text: String) : MarkdownBlock()
    data class TaskItem(val checked: Boolean, val text: String) : MarkdownBlock()
    data class BlockQuote(val text: String) : MarkdownBlock()
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock()
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock()
    data object Divider : MarkdownBlock()
}

@Immutable
sealed class InlineToken {
    data class Plain(val text: String) : InlineToken()
    data class Bold(val text: String) : InlineToken()
    data class Italic(val text: String) : InlineToken()
    data class Strike(val text: String) : InlineToken()
    data class Code(val text: String) : InlineToken()
    data class Link(val label: String, val url: String) : InlineToken()
}

object MarkdownParser {
    private val headingRegex = Regex("""^(#{1,6})\s+(.*)$""")
    private val dividerRegex = Regex("""^(\s*[-*_]\s*){3,}$""")
    private val taskRegex = Regex("""^[-*+]\s+\[([ xX])]\s+(.*)$""")
    private val bulletRegex = Regex("""^[-*+]\s+(.*)$""")
    private val numberedRegex = Regex("""^(\d+)\.\s+(.*)$""")
    private val tableSepRegex = Regex("""^\|?(\s*:?-+:?\s*\|)+\s*:?-+:?\s*\|?$""")

    private val inlineRegex = Regex(
        """(`[^`]+`)|(\[[^\]]+]\(https?://[^)\s]+\))|(\*\*[^*]+\*\*)|(__[^_]+__)|(~~[^~]+~~)|(\*[^*]+\*)"""
    )

    fun parse(markdown: String): List<MarkdownBlock> {
        val lines = markdown.replace("\r\n", "\n").split("\n")
        val blocks = mutableListOf<MarkdownBlock>()
        var i = 0

        while (i < lines.size) {
            val raw = lines[i]
            val trimmed = raw.trim()

            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // Fenced code block (```)
            if (trimmed.startsWith("```")) {
                val lang = trimmed.removePrefix("```").trim()
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    codeLines.add(lines[i])
                    i++
                }
                if (i < lines.size) i++ // consume closing ```
                blocks.add(MarkdownBlock.CodeBlock(lang, codeLines.joinToString("\n")))
                continue
            }

            // Divider (--- / *** / ___)
            if (dividerRegex.matches(trimmed)) {
                blocks.add(MarkdownBlock.Divider)
                i++
                continue
            }

            // Heading (# .. ######)
            val headingMatch = headingRegex.matchEntire(trimmed)
            if (headingMatch != null) {
                blocks.add(MarkdownBlock.Heading(headingMatch.groupValues[1].length, headingMatch.groupValues[2].trim()))
                i++
                continue
            }

            // Table (header row followed by |---|---| separator)
            if (trimmed.contains("|") && i + 1 < lines.size && tableSepRegex.matches(lines[i + 1].trim())) {
                val headers = splitTableRow(trimmed)
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < lines.size && lines[i].trim().contains("|") && lines[i].trim().isNotEmpty()) {
                    rows.add(splitTableRow(lines[i].trim()))
                    i++
                }
                blocks.add(MarkdownBlock.Table(headers, rows))
                continue
            }

            // Blockquote (>)
            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    quoteLines.add(lines[i].trim().removePrefix(">").trim())
                    i++
                }
                blocks.add(MarkdownBlock.BlockQuote(quoteLines.joinToString("\n")))
                continue
            }

            // Task checklist (- [x] / - [ ])
            val taskMatch = taskRegex.matchEntire(trimmed)
            if (taskMatch != null) {
                val checked = taskMatch.groupValues[1].equals("x", ignoreCase = true)
                blocks.add(MarkdownBlock.TaskItem(checked, taskMatch.groupValues[2].trim()))
                i++
                continue
            }

            // Bullet list (- / * / +)
            val bulletMatch = bulletRegex.matchEntire(trimmed)
            if (bulletMatch != null) {
                blocks.add(MarkdownBlock.BulletItem(bulletMatch.groupValues[1].trim()))
                i++
                continue
            }

            // Numbered list (1. )
            val numberedMatch = numberedRegex.matchEntire(trimmed)
            if (numberedMatch != null) {
                blocks.add(MarkdownBlock.NumberedItem(numberedMatch.groupValues[1], numberedMatch.groupValues[2].trim()))
                i++
                continue
            }

            // Paragraph (coalesce consecutive plain lines)
            val paraLines = mutableListOf(trimmed)
            i++
            while (i < lines.size) {
                val next = lines[i].trim()
                if (next.isEmpty() ||
                    next.startsWith("```") ||
                    next.startsWith("#") ||
                    next.startsWith(">") ||
                    dividerRegex.matches(next) ||
                    taskRegex.matches(next) ||
                    bulletRegex.matches(next) ||
                    numberedRegex.matches(next)
                ) {
                    break
                }
                paraLines.add(next)
                i++
            }
            blocks.add(MarkdownBlock.Paragraph(paraLines.joinToString(" ")))
        }

        return blocks
    }

    fun parseInline(text: String): List<InlineToken> {
        val tokens = mutableListOf<InlineToken>()
        var lastIndex = 0

        for (match in inlineRegex.findAll(text)) {
            if (match.range.first > lastIndex) {
                tokens.add(InlineToken.Plain(text.substring(lastIndex, match.range.first)))
            }
            val tokenText = match.value
            when {
                tokenText.startsWith("`") -> {
                    tokens.add(InlineToken.Code(tokenText.removeSurrounding("`")))
                }
                tokenText.startsWith("[") -> {
                    val splitIdx = tokenText.indexOf("](")
                    if (splitIdx > 0) {
                        val label = tokenText.substring(1, splitIdx)
                        val url = tokenText.substring(splitIdx + 2, tokenText.length - 1)
                        tokens.add(InlineToken.Link(label, url))
                    } else {
                        tokens.add(InlineToken.Plain(tokenText))
                    }
                }
                tokenText.startsWith("**") -> {
                    tokens.add(InlineToken.Bold(tokenText.removeSurrounding("**")))
                }
                tokenText.startsWith("__") -> {
                    tokens.add(InlineToken.Bold(tokenText.removeSurrounding("__")))
                }
                tokenText.startsWith("~~") -> {
                    tokens.add(InlineToken.Strike(tokenText.removeSurrounding("~~")))
                }
                tokenText.startsWith("*") -> {
                    tokens.add(InlineToken.Italic(tokenText.removeSurrounding("*")))
                }
                else -> tokens.add(InlineToken.Plain(tokenText))
            }
            lastIndex = match.range.last + 1
        }

        if (lastIndex < text.length) {
            tokens.add(InlineToken.Plain(text.substring(lastIndex)))
        }
        return tokens
    }

    private fun splitTableRow(line: String): List<String> {
        return line.removePrefix("|").removeSuffix("|").split("|").map { it.trim() }
    }
}

@Composable
fun MarkdownChangelog(
    markdown: String,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val blocks = remember(markdown) { MarkdownParser.parse(markdown) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surface
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.titleMedium
                        2 -> MaterialTheme.typography.titleSmall
                        else -> MaterialTheme.typography.labelLarge
                    }
                    Text(
                        text = buildInlineAnnotated(block.text, primaryColor, codeBg, onOpenUrl),
                        style = style,
                        fontWeight = FontWeight.Bold,
                        color = onSurface
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = buildInlineAnnotated(block.text, primaryColor, codeBg, onOpenUrl),
                        style = MaterialTheme.typography.bodySmall,
                        color = onSurfaceVariant
                    )
                }

                is MarkdownBlock.BulletItem -> {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = primaryColor,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Text(
                            text = buildInlineAnnotated(block.text, primaryColor, codeBg, onOpenUrl),
                            style = MaterialTheme.typography.bodySmall,
                            color = onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.NumberedItem -> {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "${block.number}.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = primaryColor,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Text(
                            text = buildInlineAnnotated(block.text, primaryColor, codeBg, onOpenUrl),
                            style = MaterialTheme.typography.bodySmall,
                            color = onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.TaskItem -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = if (block.checked) "☑" else "☐",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (block.checked) primaryColor else onSurfaceVariant,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Text(
                            text = buildInlineAnnotated(block.text, primaryColor, codeBg, onOpenUrl),
                            style = MaterialTheme.typography.bodySmall,
                            color = onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.BlockQuote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(primaryColor, RoundedCornerShape(2.dp))
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = buildInlineAnnotated(block.text, primaryColor, codeBg, onOpenUrl),
                            style = MaterialTheme.typography.bodySmall,
                            fontStyle = FontStyle.Italic,
                            color = onSurfaceVariant
                        )
                    }
                }

                is MarkdownBlock.CodeBlock -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = codeBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = block.code,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = onSurface,
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(10.dp)
                        )
                    }
                }

                is MarkdownBlock.Table -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = codeBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                block.headers.forEach { header ->
                                    Text(
                                        text = header,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = onSurface
                                    )
                                }
                            }
                            HorizontalDivider()
                            block.rows.forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    row.forEach { cell ->
                                        Text(
                                            text = buildInlineAnnotated(cell, primaryColor, codeBg, onOpenUrl),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                MarkdownBlock.Divider -> {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                }
            }
        }
    }
}

private fun buildInlineAnnotated(
    text: String,
    linkColor: Color,
    codeBg: Color,
    onOpenUrl: (String) -> Unit
): AnnotatedString {
    val tokens = MarkdownParser.parseInline(text)
    return buildAnnotatedString {
        tokens.forEach { token ->
            when (token) {
                is InlineToken.Plain -> append(token.text)
                is InlineToken.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(token.text)
                }
                is InlineToken.Italic -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(token.text)
                }
                is InlineToken.Strike -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                    append(token.text)
                }
                is InlineToken.Code -> withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBg
                    )
                ) {
                    append(" ${token.text} ")
                }
                is InlineToken.Link -> {
                    val link = LinkAnnotation.Url(
                        url = token.url,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline,
                                fontWeight = FontWeight.Medium
                            )
                        ),
                        linkInteractionListener = { onOpenUrl(token.url) }
                    )
                    withLink(link) {
                        append(token.label)
                    }
                }
            }
        }
    }
}
