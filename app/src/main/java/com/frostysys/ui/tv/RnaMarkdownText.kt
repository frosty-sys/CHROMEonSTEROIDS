package com.frostysys.ui.tv

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frostysys.ui.theme.BodyFontFamily
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.DisplayFontFamily
import com.frostysys.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch
import java.net.URI
import java.util.Locale

private val RNA_HTML_COMMENT_REGEX = Regex("""<!--[\s\S]*?-->""")
private val RNA_MD_LINK_REGEX = Regex("""\[([^\]]+)]\(([^)\s]+)\)""")
private val RNA_BARE_URL_REGEX = Regex("""https?://[^\s<>"')\]]+""")

internal fun stripRnaMarkdownComments(raw: String): String =
    RNA_HTML_COMMENT_REGEX.replace(raw, "").trim()

/**
 * Strictly allows only http:// and https:// URLs with a non-blank host and no control chars.
 */
internal fun isSafeHttpUrl(rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return false
    if (trimmed.any { it.isWhitespace() || it.code < 0x20 }) return false
    return runCatching {
        val uri = URI(trimmed)
        val scheme = uri.scheme?.lowercase(Locale.US)
        (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
    }.getOrDefault(false)
}

internal fun openSafeExternalUrl(context: Context, rawUrl: String) {
    val trimmed = rawUrl.trim()
    if (!isSafeHttpUrl(trimmed)) return
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "Could not open link on this device", Toast.LENGTH_SHORT).show()
    }
}

private fun trimTrailingUrlPunctuation(raw: String): String {
    var s = raw
    while (s.isNotEmpty() && s.last() in charArrayOf('.', ',', ';', ':', '!', '?', ')', ']')) {
        s = s.dropLast(1)
    }
    return s
}

/**
 * Extracts unique safe http/https links from Markdown for TV D-Pad action buttons.
 */
internal fun extractSafeMarkdownLinks(markdown: String, maxCount: Int = 12): List<Pair<String, String>> {
    val cleaned = stripRnaMarkdownComments(markdown)
    if (cleaned.isBlank()) return emptyList()
    val seenUrls = linkedSetOf<String>()
    val result = mutableListOf<Pair<String, String>>()

    fun addLink(rawLabel: String, rawUrl: String) {
        if (result.size >= maxCount) return
        val url = trimTrailingUrlPunctuation(rawUrl.trim())
        if (!isSafeHttpUrl(url) || !seenUrls.add(url)) return
        val label = rawLabel
            .replace("`", "")
            .replace("**", "")
            .replace("__", "")
            .trim()
            .ifBlank { runCatching { URI(url).host.orEmpty() }.getOrDefault(url).ifBlank { url } }
        result.add(label to url)
    }

    RNA_MD_LINK_REGEX.findAll(cleaned).forEach { m ->
        addLink(m.groupValues[1], m.groupValues[2])
    }
    val withoutMdLinks = RNA_MD_LINK_REGEX.replace(cleaned, " ")
    RNA_BARE_URL_REGEX.findAll(withoutMdLinks).forEach { m ->
        val url = trimTrailingUrlPunctuation(m.value)
        val label = runCatching {
            val u = URI(url)
            val host = u.host?.removePrefix("www.").orEmpty()
            val tail = u.path?.trimEnd('/')?.substringAfterLast('/').orEmpty()
            when {
                tail.isNotBlank() && tail.length <= 28 -> "$host/$tail"
                host.isNotBlank() -> host
                else -> url
            }
        }.getOrDefault(url)
        addLink(label, url)
    }
    return result
}

private enum class RnaTableAlign { LEFT, CENTER, RIGHT }

private sealed interface RnaMdBlock {
    data class Heading(val level: Int, val text: String) : RnaMdBlock
    data class Bullet(val marker: String, val text: String, val indentLevel: Int = 0) : RnaMdBlock
    data class Quote(val text: String) : RnaMdBlock
    data class CodeBlock(val language: String, val code: String) : RnaMdBlock
    data class Table(
        val headers: List<String>,
        val rows: List<List<String>>,
        val alignments: List<RnaTableAlign>
    ) : RnaMdBlock
    data object Divider : RnaMdBlock
    data class Paragraph(val text: String) : RnaMdBlock
}

private fun splitMarkdownTableRow(line: String): List<String> {
    var s = line.trim()
    if (s.startsWith("|")) s = s.drop(1)
    if (s.endsWith("|") && !s.endsWith("\\|")) s = s.dropLast(1)
    val cells = mutableListOf<String>()
    val cur = StringBuilder()
    var i = 0
    while (i < s.length) {
        if (s[i] == '\\' && i + 1 < s.length && s[i + 1] == '|') {
            cur.append('|')
            i += 2
        } else if (s[i] == '|') {
            cells.add(cur.toString().trim())
            cur.clear()
            i++
        } else {
            cur.append(s[i])
            i++
        }
    }
    cells.add(cur.toString().trim())
    return cells
}

private fun parseTableDelimiterRow(line: String): List<RnaTableAlign>? {
    val trimmed = line.trim()
    if (!trimmed.contains('|') && !trimmed.contains('-')) return null
    val cells = splitMarkdownTableRow(trimmed)
    if (cells.isEmpty()) return null
    val aligns = mutableListOf<RnaTableAlign>()
    val sepRegex = Regex("^:?-{2,}:?$")
    for (cell in cells) {
        val c = cell.trim()
        if (!sepRegex.matches(c)) return null
        aligns.add(
            when {
                c.startsWith(":") && c.endsWith(":") -> RnaTableAlign.CENTER
                c.endsWith(":") -> RnaTableAlign.RIGHT
                else -> RnaTableAlign.LEFT
            }
        )
    }
    return aligns
}

private fun parseRnaMarkdownBlocks(raw: String): List<RnaMdBlock> {
    val result = mutableListOf<RnaMdBlock>()
    val lines = stripRnaMarkdownComments(raw.replace("\r\n", "\n").replace("\r", "\n")).lines()
    var i = 0
    while (i < lines.size) {
        val rawLine = lines[i]
        val leadingSpaces = rawLine.takeWhile { it == ' ' || it == '\t' }.length
        val trimmed = rawLine.trim()
        when {
            trimmed.startsWith("```") -> {
                val lang = trimmed.removePrefix("```").trim()
                val sb = StringBuilder()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    if (sb.isNotEmpty()) sb.append("\n")
                    sb.append(lines[i])
                    i++
                }
                result.add(RnaMdBlock.CodeBlock(lang, sb.toString()))
                i++
            }
            trimmed.startsWith("#### ") -> {
                result.add(RnaMdBlock.Heading(4, trimmed.removePrefix("#### ").trim()))
                i++
            }
            trimmed.startsWith("### ") -> {
                result.add(RnaMdBlock.Heading(3, trimmed.removePrefix("### ").trim()))
                i++
            }
            trimmed.startsWith("## ") -> {
                result.add(RnaMdBlock.Heading(2, trimmed.removePrefix("## ").trim()))
                i++
            }
            trimmed.startsWith("# ") -> {
                result.add(RnaMdBlock.Heading(1, trimmed.removePrefix("# ").trim()))
                i++
            }
            trimmed == "---" || trimmed == "***" || trimmed == "___" -> {
                result.add(RnaMdBlock.Divider)
                i++
            }
            trimmed.startsWith("> ") || trimmed == ">" -> {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && (lines[i].trim().startsWith("> ") || lines[i].trim() == ">")) {
                    quoteLines.add(lines[i].trim().removePrefix(">").trim())
                    i++
                }
                result.add(RnaMdBlock.Quote(quoteLines.joinToString("\n")))
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") -> {
                val indent = (leadingSpaces / 2).coerceIn(0, 2)
                result.add(RnaMdBlock.Bullet("•", trimmed.drop(2).trim(), indent))
                i++
            }
            Regex("^\\d+\\.\\s+.*").matches(trimmed) -> {
                val indent = (leadingSpaces / 2).coerceIn(0, 2)
                val marker = trimmed.substringBefore(".") + "."
                val content = trimmed.substringAfter(". ").trim()
                result.add(RnaMdBlock.Bullet(marker, content, indent))
                i++
            }
            trimmed.contains('|') && i + 1 < lines.size && parseTableDelimiterRow(lines[i + 1]) != null -> {
                val headers = splitMarkdownTableRow(trimmed)
                val aligns = parseTableDelimiterRow(lines[i + 1]).orEmpty()
                val colCount = maxOf(headers.size, aligns.size)
                val normalizedHeaders = List(colCount) { idx -> headers.getOrElse(idx) { "" } }
                val normalizedAligns = List(colCount) { idx -> aligns.getOrElse(idx) { RnaTableAlign.LEFT } }
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < lines.size) {
                    val rowTrimmed = lines[i].trim()
                    if (rowTrimmed.isBlank() || !rowTrimmed.contains('|')) break
                    if (rowTrimmed.startsWith("```") || rowTrimmed.startsWith("#")) break
                    val rawRow = splitMarkdownTableRow(rowTrimmed)
                    rows.add(List(colCount) { idx -> rawRow.getOrElse(idx) { "" } })
                    i++
                }
                result.add(RnaMdBlock.Table(normalizedHeaders, rows, normalizedAligns))
            }
            trimmed.isBlank() -> {
                i++
            }
            else -> {
                result.add(RnaMdBlock.Paragraph(trimmed))
                i++
            }
        }
    }
    return result
}

/**
 * Parses rich inline Markdown into a Compose [AnnotatedString]:
 * supports ***bold italic***, **bold**, __bold__, *italic*, _italic_, ~~strikethrough~~,
 * `inline code`, and [links](url).
 */
fun parseRnaInlineMarkdown(
    text: String,
    accentColor: Color = CyanPrimary,
    boldColor: Color = Color.White,
    italicColor: Color = Color(0xFFE2E8F0),
    codeBgColor: Color = Color(0xFF151E32),
    onOpenUrl: ((String) -> Unit)? = null
): AnnotatedString {
    val linkStyle = TextLinkStyles(
        style = SpanStyle(
            color = accentColor,
            fontWeight = FontWeight.SemiBold,
            textDecoration = TextDecoration.Underline
        )
    )
    return buildAnnotatedString {
        var idx = 0
        val len = text.length
        while (idx < len) {
            when {
                // HTML comments never display inline
                text.startsWith("<!--", idx) -> {
                    val end = text.indexOf("-->", idx + 4)
                    if (end >= 0) {
                        idx = end + 3
                    } else {
                        break
                    }
                }
                // Escaped markdown characters like \* or \_
                text[idx] == '\\' && idx + 1 < len && text[idx + 1] in charArrayOf('*', '_', '`', '~', '[', ']', '#') -> {
                    append(text[idx + 1])
                    idx += 2
                }
                // ***bold italic***
                text.startsWith("***", idx) -> {
                    val end = text.indexOf("***", idx + 3)
                    if (end > idx + 3) {
                        withStyle(
                            SpanStyle(
                                fontWeight = FontWeight.Bold,
                                fontStyle = FontStyle.Italic,
                                color = boldColor
                            )
                        ) {
                            append(text.substring(idx + 3, end))
                        }
                        idx = end + 3
                    } else {
                        append(text[idx++])
                    }
                }
                // **bold**
                text.startsWith("**", idx) -> {
                    val end = text.indexOf("**", idx + 2)
                    if (end > idx + 2) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = boldColor)) {
                            append(text.substring(idx + 2, end))
                        }
                        idx = end + 2
                    } else {
                        append(text[idx++])
                    }
                }
                // __bold__
                text.startsWith("__", idx) -> {
                    val end = text.indexOf("__", idx + 2)
                    if (end > idx + 2) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = boldColor)) {
                            append(text.substring(idx + 2, end))
                        }
                        idx = end + 2
                    } else {
                        append(text[idx++])
                    }
                }
                // ~~strikethrough~~
                text.startsWith("~~", idx) -> {
                    val end = text.indexOf("~~", idx + 2)
                    if (end > idx + 2) {
                        withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                            append(text.substring(idx + 2, end))
                        }
                        idx = end + 2
                    } else {
                        append(text[idx++])
                    }
                }
                // `inline code`
                text[idx] == '`' -> {
                    val end = text.indexOf('`', idx + 1)
                    if (end > idx + 1) {
                        withStyle(
                            SpanStyle(
                                fontFamily = MonoFontFamily,
                                color = accentColor,
                                background = codeBgColor
                            )
                        ) {
                            append(" ${text.substring(idx + 1, end)} ")
                        }
                        idx = end + 1
                    } else {
                        append(text[idx++])
                    }
                }
                // [label](url)
                text[idx] == '[' -> {
                    val closeBracket = text.indexOf(']', idx + 1)
                    if (closeBracket > idx + 1 && closeBracket + 1 < len && text[closeBracket + 1] == '(') {
                        val closeParen = text.indexOf(')', closeBracket + 2)
                        if (closeParen > closeBracket + 2) {
                            val label = text.substring(idx + 1, closeBracket)
                            val rawUrl = text.substring(closeBracket + 2, closeParen).trim()
                            val displayLabel = label.replace("`", "").replace("**", "").replace("__", "")
                            if (isSafeHttpUrl(rawUrl)) {
                                val annotation = LinkAnnotation.Url(
                                    url = rawUrl,
                                    styles = linkStyle,
                                    linkInteractionListener = if (onOpenUrl != null) {
                                        { _ -> onOpenUrl(rawUrl) }
                                    } else {
                                        null
                                    }
                                )
                                pushLink(annotation)
                                append(displayLabel)
                                pop()
                            } else {
                                withStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.SemiBold)) {
                                    append(displayLabel)
                                }
                            }
                            idx = closeParen + 1
                        } else {
                            append(text[idx++])
                        }
                    } else {
                        append(text[idx++])
                    }
                }
                // Bare http:// or https:// URL
                (text.startsWith("https://", idx) || text.startsWith("http://", idx)) &&
                    (idx == 0 || text[idx - 1].isWhitespace() || text[idx - 1] in charArrayOf('(', '[', '<')) -> {
                    var end = idx
                    while (end < len && !text[end].isWhitespace() && text[end] !in charArrayOf('<', '>', '"')) {
                        end++
                    }
                    val cleanedUrl = trimTrailingUrlPunctuation(text.substring(idx, end))
                    if (isSafeHttpUrl(cleanedUrl)) {
                        val annotation = LinkAnnotation.Url(
                            url = cleanedUrl,
                            styles = linkStyle,
                            linkInteractionListener = if (onOpenUrl != null) {
                                { _ -> onOpenUrl(cleanedUrl) }
                            } else {
                                null
                            }
                        )
                        pushLink(annotation)
                        append(cleanedUrl)
                        pop()
                        idx += cleanedUrl.length
                    } else {
                        append(text[idx++])
                    }
                }
                // *italic*
                text[idx] == '*' && idx + 1 < len && text[idx + 1] != '*' && !text[idx + 1].isWhitespace() -> {
                    val end = text.indexOf('*', idx + 1)
                    if (end > idx + 1) {
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = italicColor)) {
                            append(text.substring(idx + 1, end))
                        }
                        idx = end + 1
                    } else {
                        append(text[idx++])
                    }
                }
                // _italic_ (avoid triggering inside snake_case_identifiers)
                text[idx] == '_' &&
                    (idx == 0 || !text[idx - 1].isLetterOrDigit()) &&
                    idx + 1 < len && text[idx + 1] != '_' && !text[idx + 1].isWhitespace() -> {
                    val end = text.indexOf('_', idx + 1)
                    val validClose = end > idx + 1 && (end + 1 >= len || !text[end + 1].isLetterOrDigit())
                    if (validClose) {
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = italicColor)) {
                            append(text.substring(idx + 1, end))
                        }
                        idx = end + 1
                    } else {
                        append(text[idx++])
                    }
                }
                else -> append(text[idx++])
            }
        }
    }
}

/**
 * Compact inline Markdown text — ideal for release notes first-sentence previews and short cards.
 * Strips leading block markers (`#`, `-`, `>`) cleanly while rendering **bold**, *italic*,
 * ~~strikethrough~~, `code`, and [links](url).
 */
@Composable
fun RnaMarkdownInlineText(
    markdown: String,
    modifier: Modifier = Modifier,
    color: Color = Color(0xFFE4E6F0),
    boldColor: Color = color,
    accentColor: Color = CyanPrimary,
    codeBgColor: Color = Color(0xFF151E32),
    fontFamily: FontFamily = BodyFontFamily,
    fontSize: TextUnit = 13.5.sp,
    lineHeight: TextUnit = 19.sp,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    val context = LocalContext.current
    val sanitized = remember(markdown) {
        stripRnaMarkdownComments(markdown)
            .replace(Regex("^#{1,6}\\s+"), "")
            .replace(Regex("^[-*•>]\\s+"), "")
            .trim()
    }
    val openUrl: (String) -> Unit = remember(context) { { url -> openSafeExternalUrl(context, url) } }
    val annotated = remember(sanitized, accentColor, boldColor, color, codeBgColor, openUrl) {
        parseRnaInlineMarkdown(
            text = sanitized,
            accentColor = accentColor,
            boldColor = boldColor,
            italicColor = color,
            codeBgColor = codeBgColor,
            onOpenUrl = openUrl
        )
    }
    Text(
        text = annotated,
        color = color,
        fontFamily = fontFamily,
        fontSize = fontSize,
        lineHeight = lineHeight,
        maxLines = maxLines,
        overflow = overflow,
        modifier = modifier
    )
}

/**
 * Full block + inline Markdown renderer shared across RNA AI, Voice AI, ADB AI Agent,
 * ADB Shell, and Release Notes ("More" full changelog popup).
 */
@Composable
fun RnaMarkdownBlockView(
    markdown: String,
    modifier: Modifier = Modifier,
    textColor: Color = Color(0xFFE2E8F0),
    headingColor: Color = Color.White,
    accentColor: Color = CyanPrimary,
    codeBgColor: Color = Color(0xFF0A0F1C),
    codeTextColor: Color = Color(0xFFE2E8F0),
    codeBorderColor: Color = Color(0x22FFFFFF),
    inlineCodeBgColor: Color = Color(0xFF151E32),
    fontSize: TextUnit = 14.5.sp,
    lineHeight: TextUnit = 21.5.sp,
    blockSpacing: Dp = 8.dp
) {
    val context = LocalContext.current
    val openUrl: (String) -> Unit = remember(context) { { url -> openSafeExternalUrl(context, url) } }
    val blocks = remember(markdown) { parseRnaMarkdownBlocks(markdown) }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(blockSpacing)
    ) {
        blocks.forEach { block ->
            when (block) {
                is RnaMdBlock.CodeBlock -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = codeBgColor,
                        border = BorderStroke(1.dp, codeBorderColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            if (block.language.isNotBlank()) {
                                Text(
                                    text = block.language.uppercase(Locale.US),
                                    color = accentColor,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 1.sp,
                                    modifier = Modifier.padding(bottom = 5.dp)
                                )
                            }
                            Text(
                                text = block.code,
                                color = codeTextColor,
                                fontFamily = MonoFontFamily,
                                fontSize = (fontSize.value - 2f).coerceAtLeast(11.5f).sp,
                                lineHeight = (lineHeight.value - 3f).coerceAtLeast(16.5f).sp
                            )
                        }
                    }
                }
                is RnaMdBlock.Heading -> {
                    val hSize = when (block.level) {
                        1 -> (fontSize.value + 5.5f).sp
                        2 -> (fontSize.value + 3.0f).sp
                        3 -> (fontSize.value + 1.5f).sp
                        else -> (fontSize.value + 0.5f).sp
                    }
                    Text(
                        text = parseRnaInlineMarkdown(
                            text = block.text,
                            accentColor = accentColor,
                            boldColor = headingColor,
                            italicColor = headingColor,
                            codeBgColor = inlineCodeBgColor,
                            onOpenUrl = openUrl
                        ),
                        color = headingColor,
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = hSize,
                        lineHeight = (hSize.value + 6f).sp,
                        letterSpacing = (-0.25).sp
                    )
                }
                is RnaMdBlock.Bullet -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indentLevel * 14).dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = block.marker,
                            color = accentColor,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = fontSize,
                            modifier = Modifier.padding(top = 1.dp)
                        )
                        Text(
                            text = parseRnaInlineMarkdown(
                                text = block.text,
                                accentColor = accentColor,
                                boldColor = headingColor,
                                italicColor = textColor,
                                codeBgColor = inlineCodeBgColor,
                                onOpenUrl = openUrl
                            ),
                            color = textColor,
                            fontFamily = BodyFontFamily,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is RnaMdBlock.Quote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(accentColor.copy(alpha = 0.08f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(20.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                        Text(
                            text = parseRnaInlineMarkdown(
                                text = block.text,
                                accentColor = accentColor,
                                boldColor = headingColor,
                                italicColor = textColor,
                                codeBgColor = inlineCodeBgColor,
                                onOpenUrl = openUrl
                            ),
                            color = textColor.copy(alpha = 0.92f),
                            fontFamily = BodyFontFamily,
                            fontStyle = FontStyle.Italic,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is RnaMdBlock.Table -> {
                    RnaMarkdownTable(
                        table = block,
                        textColor = textColor,
                        headingColor = headingColor,
                        accentColor = accentColor,
                        borderColor = codeBorderColor,
                        headerBgColor = accentColor.copy(alpha = 0.14f),
                        stripeBgColor = Color.White.copy(alpha = 0.035f),
                        surfaceBgColor = codeBgColor.copy(alpha = 0.65f),
                        inlineCodeBgColor = inlineCodeBgColor,
                        fontSize = (fontSize.value - 1.5f).coerceAtLeast(11.5f).sp,
                        lineHeight = (lineHeight.value - 2.5f).coerceAtLeast(16f).sp,
                        onOpenUrl = openUrl
                    )
                }
                RnaMdBlock.Divider -> {
                    HorizontalDivider(
                        color = codeBorderColor,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
                is RnaMdBlock.Paragraph -> {
                    Text(
                        text = parseRnaInlineMarkdown(
                            text = block.text,
                            accentColor = accentColor,
                            boldColor = headingColor,
                            italicColor = textColor,
                            codeBgColor = inlineCodeBgColor,
                            onOpenUrl = openUrl
                        ),
                        color = textColor,
                        fontFamily = BodyFontFamily,
                        fontSize = fontSize,
                        lineHeight = lineHeight
                    )
                }
            }
        }
    }
}

@Composable
private fun RnaMarkdownTable(
    table: RnaMdBlock.Table,
    textColor: Color,
    headingColor: Color,
    accentColor: Color,
    borderColor: Color,
    headerBgColor: Color,
    stripeBgColor: Color,
    surfaceBgColor: Color,
    inlineCodeBgColor: Color,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    onOpenUrl: ((String) -> Unit)? = null
) {
    val hScroll = rememberScrollState()
    val colCount = table.headers.size.coerceAtLeast(1)
    val columnMinWidth = remember(table.headers, table.rows) {
        List(colCount) { colIdx ->
            val maxLen = maxOf(
                table.headers.getOrElse(colIdx) { "" }.length,
                table.rows.maxOfOrNull { it.getOrElse(colIdx) { "" }.length } ?: 0
            )
            when {
                maxLen <= 10 -> 96.dp
                maxLen <= 22 -> 148.dp
                maxLen <= 40 -> 208.dp
                else -> 260.dp
            }
        }
    }
    val resolvedBorder = borderColor.copy(alpha = (borderColor.alpha * 1.4f).coerceIn(0.18f, 0.45f))

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = surfaceBgColor,
        border = BorderStroke(1.dp, resolvedBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(hScroll)
        ) {
            Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerBgColor),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    table.headers.forEachIndexed { colIdx, cell ->
                        val align = when (table.alignments.getOrElse(colIdx) { RnaTableAlign.LEFT }) {
                            RnaTableAlign.CENTER -> TextAlign.Center
                            RnaTableAlign.RIGHT -> TextAlign.End
                            RnaTableAlign.LEFT -> TextAlign.Start
                        }
                        val colMod = Modifier
                            .widthIn(min = columnMinWidth[colIdx], max = 320.dp)
                            .then(if (colIdx > 0) Modifier.border(width = 0.dp, color = Color.Transparent) else Modifier)
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                        Text(
                            text = parseRnaInlineMarkdown(
                                text = cell,
                                accentColor = accentColor,
                                boldColor = headingColor,
                                italicColor = headingColor,
                                codeBgColor = inlineCodeBgColor,
                                onOpenUrl = onOpenUrl
                            ),
                            color = headingColor,
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            textAlign = align,
                            modifier = colMod
                        )
                    }
                }
                HorizontalDivider(color = accentColor.copy(alpha = 0.35f), thickness = 1.dp)
                table.rows.forEachIndexed { rowIdx, row ->
                    if (rowIdx > 0) {
                        HorizontalDivider(color = resolvedBorder.copy(alpha = 0.5f), thickness = 0.5.dp)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (rowIdx % 2 == 1) stripeBgColor else Color.Transparent),
                        verticalAlignment = Alignment.Top
                    ) {
                        for (colIdx in 0 until colCount) {
                            val cell = row.getOrElse(colIdx) { "" }
                            val align = when (table.alignments.getOrElse(colIdx) { RnaTableAlign.LEFT }) {
                                RnaTableAlign.CENTER -> TextAlign.Center
                                RnaTableAlign.RIGHT -> TextAlign.End
                                RnaTableAlign.LEFT -> TextAlign.Start
                            }
                            Text(
                                text = parseRnaInlineMarkdown(
                                    text = cell,
                                    accentColor = accentColor,
                                    boldColor = headingColor,
                                    italicColor = textColor,
                                    codeBgColor = inlineCodeBgColor,
                                    onOpenUrl = onOpenUrl
                                ),
                                color = textColor,
                                fontFamily = BodyFontFamily,
                                fontSize = fontSize,
                                lineHeight = lineHeight,
                                textAlign = align,
                                modifier = Modifier
                                    .widthIn(min = columnMinWidth[colIdx], max = 320.dp)
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Right-side vertical Up & Down scroll controls for TV D-Pad & pointer scrolling in
 * LazyColumn containers (ADB AI Chat, ADB Shell, RNA AI Chat).
 */
@Composable
fun TvRightSideScrollArrows(
    listState: LazyListState,
    accentColor: Color = CyanPrimary,
    upTestTag: String,
    downTestTag: String,
    modifier: Modifier = Modifier,
    scrollStepPx: Float = 280f
) {
    val scope = rememberCoroutineScope()
    val canUp = listState.canScrollBackward
    val canDown = listState.canScrollForward

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TvScrollArrowButton(
            icon = Icons.Default.KeyboardArrowUp,
            contentDescription = "Scroll Up",
            enabled = canUp,
            accentColor = accentColor,
            testTag = upTestTag,
            onClick = {
                scope.launch {
                    runCatching { listState.animateScrollBy(-scrollStepPx) }
                }
            }
        )
        TvScrollArrowButton(
            icon = Icons.Default.KeyboardArrowDown,
            contentDescription = "Scroll Down",
            enabled = canDown,
            accentColor = accentColor,
            testTag = downTestTag,
            onClick = {
                scope.launch {
                    runCatching { listState.animateScrollBy(scrollStepPx) }
                }
            }
        )
    }
}

/**
 * Right-side vertical Up & Down scroll controls for standard verticalScroll containers
 * (Voice AI reply stage, Full Changelog dialog).
 */
@Composable
fun TvRightSideScrollArrows(
    scrollState: ScrollState,
    accentColor: Color = CyanPrimary,
    upTestTag: String,
    downTestTag: String,
    modifier: Modifier = Modifier,
    scrollStepPx: Int = 240
) {
    val scope = rememberCoroutineScope()
    val canUp = scrollState.value > 0
    val canDown = scrollState.value < scrollState.maxValue

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TvScrollArrowButton(
            icon = Icons.Default.KeyboardArrowUp,
            contentDescription = "Scroll Up",
            enabled = canUp,
            accentColor = accentColor,
            testTag = upTestTag,
            onClick = {
                scope.launch {
                    runCatching {
                        scrollState.animateScrollTo((scrollState.value - scrollStepPx).coerceAtLeast(0))
                    }
                }
            }
        )
        TvScrollArrowButton(
            icon = Icons.Default.KeyboardArrowDown,
            contentDescription = "Scroll Down",
            enabled = canDown,
            accentColor = accentColor,
            testTag = downTestTag,
            onClick = {
                scope.launch {
                    runCatching {
                        scrollState.animateScrollTo((scrollState.value + scrollStepPx).coerceAtMost(scrollState.maxValue))
                    }
                }
            }
        )
    }
}

@Composable
private fun TvScrollArrowButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    Surface(
        shape = CircleShape,
        color = when {
            focused -> Color.White
            enabled -> Color(0xE6141C2E)
            else -> Color(0x88101624)
        },
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = when {
                focused -> Color.White
                enabled -> accentColor.copy(alpha = 0.55f)
                else -> Color.White.copy(alpha = 0.12f)
            }
        ),
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .focusable(interactionSource = interactionSource)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = when {
                    focused -> Color(0xFF070A12)
                    enabled -> Color.White
                    else -> Color(0xFF475569)
                },
                modifier = Modifier.size(26.dp)
            )
        }
    }
}
