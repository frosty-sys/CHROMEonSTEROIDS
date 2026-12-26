package com.frostysys.chrome.doc

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.Inflater

/**
 * Pure-Kotlin PDF text extractor (for Mobile Reflow & Edit modes) and native PdfDocument writer
 * (Android API 23+, zero external dependencies).
 */
object PdfTextParser {

    /**
     * Best-effort extraction of readable text blocks from a PDF file.
     * Supports uncompressed and FlateDecode content streams with Tj / TJ / ' / " text operators.
     */
    fun extractText(file: File): String {
        val rawBytes = runCatching { file.readBytes() }.getOrNull() ?: return ""
        val rawLatin = String(rawBytes, Charsets.ISO_8859_1)
        val out = StringBuilder()
        var idx = 0

        while (idx < rawLatin.length) {
            val sStart = rawLatin.indexOf("stream", idx)
            if (sStart < 0) break
            // Verify stream keyword boundary
            val beforeOk = sStart == 0 || !rawLatin[sStart - 1].isLetterOrDigit()
            if (!beforeOk) { idx = sStart + 6; continue }
            var dataStart = sStart + 6
            if (dataStart < rawLatin.length && rawLatin[dataStart] == '\r') dataStart++
            if (dataStart < rawLatin.length && rawLatin[dataStart] == '\n') dataStart++
            val sEnd = rawLatin.indexOf("endstream", dataStart)
            if (sEnd < 0) break

            val dictHeader = rawLatin.substring(maxOf(0, sStart - 320), sStart)
            // Skip image/font binary streams quickly
            if (dictHeader.contains("/Subtype /Image") || dictHeader.contains("/Subtype/Image")) {
                idx = sEnd + 9
                continue
            }

            val streamBytes = rawBytes.copyOfRange(dataStart, sEnd)
            val content = if (dictHeader.contains("FlateDecode")) {
                decompressZlib(streamBytes) ?: streamBytes
            } else streamBytes

            val textStream = String(content, Charsets.ISO_8859_1)
            if (textStream.contains("BT") && textStream.contains("ET")) {
                val extracted = extractFromTextObjects(textStream)
                if (extracted.isNotBlank()) {
                    if (out.isNotEmpty()) out.append("\n\n")
                    out.append(extracted)
                }
            }
            idx = sEnd + 9
            if (out.length > 250_000) break
        }
        return out.toString()
            .replace(Regex("[ \t]+"), " ")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    private fun decompressZlib(data: ByteArray): ByteArray? {
        return runCatching {
            val inflater = Inflater()
            inflater.setInput(data)
            val bos = ByteArrayOutputStream(data.size * 2)
            val buf = ByteArray(8192)
            while (!inflater.finished() && bos.size() < 4 * 1024 * 1024) {
                val n = inflater.inflate(buf)
                if (n <= 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    bos.write(buf, 0, n)
                }
            }
            inflater.end()
            bos.toByteArray()
        }.getOrNull()
    }

    private fun extractFromTextObjects(content: String): String {
        val sb = StringBuilder()
        var pos = 0
        while (pos < content.length) {
            val bt = content.indexOf("BT", pos)
            if (bt < 0) break
            val et = content.indexOf("ET", bt + 2)
            if (et < 0) break
            val block = content.substring(bt + 2, et)
            var i = 0
            while (i < block.length) {
                val ch = block[i]
                when {
                    ch == '(' -> {
                        val (str, next) = readLiteralString(block, i)
                        if (str.isNotEmpty()) sb.append(str)
                        i = next
                    }
                    ch == '<' && i + 1 < block.length && block[i + 1] != '<' -> {
                        val close = block.indexOf('>', i + 1)
                        if (close > i) {
                            val hex = block.substring(i + 1, close).replace(Regex("\\s"), "")
                            sb.append(decodeHexPdfString(hex))
                            i = close + 1
                        } else i++
                    }
                    ch == 'T' && i + 1 < block.length && (block[i + 1] == 'd' || block[i + 1] == 'D' || block[i + 1] == '*') -> {
                        if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                        i += 2
                    }
                    ch == '\'' || ch == '"' -> {
                        if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                        i++
                    }
                    else -> i++
                }
            }
            if (sb.isNotEmpty() && sb.last() != '\n') sb.append(' ')
            pos = et + 2
        }
        return sb.toString().trim()
    }

    private fun readLiteralString(s: String, start: Int): Pair<String, Int> {
        val sb = StringBuilder()
        var i = start + 1
        var depth = 1
        while (i < s.length && depth > 0) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                i++
                when (val esc = s[i]) {
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    '(', ')', '\\' -> sb.append(esc)
                    in '0'..'7' -> {
                        var oct = esc.toString()
                        var k = 0
                        while (k < 2 && i + 1 < s.length && s[i + 1] in '0'..'7') {
                            oct += s[++i]
                            k++
                        }
                        runCatching { sb.append(oct.toInt(8).toChar()) }
                    }
                    else -> sb.append(esc)
                }
            } else if (c == '(') {
                depth++
                sb.append(c)
            } else if (c == ')') {
                depth--
                if (depth > 0) sb.append(c)
            } else if (c.code in 32..126 || c == '\n' || c == '\t') {
                sb.append(c)
            }
            i++
        }
        return sb.toString() to i
    }

    private fun decodeHexPdfString(hex: String): String {
        val clean = if (hex.length % 2 == 1) hex + "0" else hex
        val bytes = ByteArray(clean.length / 2)
        for (i in bytes.indices) {
            bytes[i] = runCatching { clean.substring(i * 2, i * 2 + 2).toInt(16).toByte() }.getOrDefault(0)
        }
        return if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        } else {
            String(bytes, Charsets.ISO_8859_1).filter { it.code in 32..126 || it == '\n' || it == '\t' }
        }
    }

    /** Generates a clean, valid, multi-page A4 PDF from plain/edited text using Android PdfDocument. */
    fun writeTextToPdf(text: String, outFile: File, title: String = ""): Boolean {
        val pdf = PdfDocument()
        try {
            val pageW = 595 // A4 @ 72dpi
            val pageH = 842
            val margin = 44
            val contentW = pageW - margin * 2
            val maxContentH = pageH - margin * 2

            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 11.5f
            }
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 16f
                isFakeBoldText = true
            }
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.GRAY
                textSize = 9f
            }

            val fullText = if (title.isNotBlank() && !text.startsWith(title)) "$text" else text
            @Suppress("DEPRECATION")
            val layout = StaticLayout(
                fullText.ifBlank { " " },
                textPaint,
                contentW,
                Layout.Alignment.ALIGN_NORMAL,
                1.32f,
                0f,
                false
            )

            var lineIdx = 0
            var pageNum = 1
            while (lineIdx < layout.lineCount) {
                val info = PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create()
                val page = pdf.startPage(info)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                var yOffset = margin.toFloat()
                if (pageNum == 1 && title.isNotBlank()) {
                    canvas.drawText(title.take(64), margin.toFloat(), yOffset + 14f, titlePaint)
                    yOffset += 30f
                }

                val startTop = layout.getLineTop(lineIdx)
                var endLine = lineIdx
                while (endLine < layout.lineCount) {
                    val lineBottom = layout.getLineBottom(endLine) - startTop
                    if (yOffset + lineBottom > margin + maxContentH && endLine > lineIdx) break
                    endLine++
                }

                canvas.save()
                canvas.translate(margin.toFloat(), yOffset - startTop)
                canvas.clipRect(0f, startTop.toFloat(), contentW.toFloat(), layout.getLineBottom(endLine - 1).toFloat())
                layout.draw(canvas)
                canvas.restore()

                canvas.drawText("Page $pageNum", (pageW - margin - 40).toFloat(), (pageH - 20).toFloat(), footerPaint)
                pdf.finishPage(page)

                lineIdx = endLine
                pageNum++
            }

            outFile.parentFile?.mkdirs()
            FileOutputStream(outFile).use { pdf.writeTo(it) }
            return true
        } finally {
            pdf.close()
        }
    }
}
