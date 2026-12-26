package com.frostysys.chrome.doc

import android.text.Html
import android.util.Base64
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Pure-Kotlin OOXML (.docx) reader and writer using standard Android Zip/XmlPullParser APIs.
 * Converts DOCX paragraphs, headings, bold/italic/underline, lists, tables, and embedded images into HTML
 * for Desktop Page Mode, Mobile Reflow Mode, and rich in-app editing — and saves valid .docx archives.
 */
object DocxCodec {

    fun docxToHtmlBody(file: File): String {
        var documentXml: ByteArray? = null
        val rels = mutableMapOf<String, String>()
        val media = mutableMapOf<String, Pair<String, ByteArray>>()

        runCatching {
            ZipInputStream(file.inputStream()).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val name = entry.name.replace('\\', '/')
                    when {
                        name == "word/document.xml" -> documentXml = zis.readBytes()
                        name == "word/_rels/document.xml.rels" -> parseRels(zis.readBytes(), rels)
                        name.startsWith("word/media/") -> {
                            val bytes = zis.readBytes()
                            val ext = name.substringAfterLast('.', "").lowercase()
                            val mime = when (ext) {
                                "png" -> "image/png"
                                "jpg", "jpeg" -> "image/jpeg"
                                "gif" -> "image/gif"
                                "webp" -> "image/webp"
                                else -> "application/octet-stream"
                            }
                            if (mime.startsWith("image/")) {
                                media[name.removePrefix("word/")] = mime to bytes
                            }
                        }
                    }
                    zis.closeEntry()
                }
            }
        }

        val docBytes = documentXml ?: return "<p>Could not read DOCX content (missing word/document.xml).</p>"
        return parseDocumentXml(docBytes, rels, media)
    }

    private fun parseRels(bytes: ByteArray, out: MutableMap<String, String>) {
        runCatching {
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name.substringAfter(':') == "Relationship") {
                    val id = parser.getAttributeValue(null, "Id")
                    val target = parser.getAttributeValue(null, "Target")
                    if (!id.isNullOrBlank() && !target.isNullOrBlank()) out[id] = target
                }
                event = parser.next()
            }
        }
    }

    private fun parseDocumentXml(
        bytes: ByteArray,
        rels: Map<String, String>,
        media: Map<String, Pair<String, ByteArray>>
    ): String {
        val html = StringBuilder()
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")

        var inP = false
        var inRun = false
        var inText = false
        var inList = false
        var inTable = false
        var inRow = false
        var inCell = false
        var pStyle = ""
        var isNumPr = false
        var bold = false
        var italic = false
        var underline = false
        var colorHex = ""
        val pBuf = StringBuilder()
        var currentRun = StringBuilder()

        fun flushRun() {
            val text = currentRun.toString()
            currentRun.clear()
            if (text.isEmpty()) return
            var chunk = escapeHtml(text)
            if (colorHex.isNotBlank() && colorHex != "auto") {
                chunk = "<span style=\"color:#${escapeHtml(colorHex)}\">$chunk</span>"
            }
            if (underline) chunk = "<u>$chunk</u>"
            if (italic) chunk = "<i>$chunk</i>"
            if (bold) chunk = "<b>$chunk</b>"
            pBuf.append(chunk)
        }

        fun flushParagraph() {
            flushRun()
            val content = pBuf.toString()
            pBuf.clear()
            if (isNumPr && !inTable) {
                if (!inList) { html.append("<ul>"); inList = true }
                html.append("<li>").append(content).append("</li>")
            } else {
                if (inList && !inTable) { html.append("</ul>"); inList = false }
                val tag = when {
                    pStyle.contains("Heading1", true) || pStyle.equals("Title", true) -> "h1"
                    pStyle.contains("Heading2", true) || pStyle.equals("Subtitle", true) -> "h2"
                    pStyle.contains("Heading3", true) -> "h3"
                    pStyle.contains("Heading4", true) -> "h4"
                    else -> "p"
                }
                if (content.isNotBlank() || !inTable) {
                    html.append("<$tag>").append(content.ifBlank { "<br>" }).append("</$tag>")
                }
            }
            pStyle = ""
            isNumPr = false
        }

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            val local = parser.name?.substringAfter(':') ?: ""
            when (event) {
                XmlPullParser.START_TAG -> when (local) {
                    "tbl" -> {
                        if (inList) { html.append("</ul>"); inList = false }
                        html.append("<table>")
                        inTable = true
                    }
                    "tr" -> if (inTable) { html.append("<tr>"); inRow = true }
                    "tc" -> if (inRow) { html.append("<td>"); inCell = true }
                    "p" -> { inP = true; pStyle = ""; isNumPr = false; pBuf.clear() }
                    "pStyle" -> if (inP) {
                        pStyle = parser.getAttributeValue(null, "w:val") ?: parser.getAttributeValue(null, "val") ?: ""
                    }
                    "numPr" -> if (inP) isNumPr = true
                    "r" -> {
                        inRun = true
                        bold = false; italic = false; underline = false; colorHex = ""
                        currentRun.clear()
                    }
                    "b" -> if (inRun) {
                        val v = parser.getAttributeValue(null, "w:val") ?: parser.getAttributeValue(null, "val")
                        bold = v != "0" && v != "false"
                    }
                    "i" -> if (inRun) {
                        val v = parser.getAttributeValue(null, "w:val") ?: parser.getAttributeValue(null, "val")
                        italic = v != "0" && v != "false"
                    }
                    "u" -> if (inRun) {
                        val v = parser.getAttributeValue(null, "w:val") ?: parser.getAttributeValue(null, "val")
                        underline = v != "none" && v != "0"
                    }
                    "color" -> if (inRun) {
                        colorHex = parser.getAttributeValue(null, "w:val") ?: parser.getAttributeValue(null, "val") ?: ""
                    }
                    "t" -> if (inRun) inText = true
                    "tab" -> if (inRun) currentRun.append("\t")
                    "br" -> if (inRun) pBuf.append("<br>")
                    "blip" -> {
                        val embed = parser.getAttributeValue(null, "r:embed") ?: parser.getAttributeValue(null, "embed")
                        val target = embed?.let { rels[it] }?.trimStart('/')
                        val asset = target?.let { media[it] ?: media[it.removePrefix("word/")] }
                        if (asset != null) {
                            val b64 = Base64.encodeToString(asset.second, Base64.NO_WRAP)
                            pBuf.append("<img src=\"data:${asset.first};base64,$b64\" style=\"max-width:100%;height:auto;border-radius:6px;margin:6px 0\" />")
                        }
                    }
                }
                XmlPullParser.TEXT -> if (inText) currentRun.append(parser.text)
                XmlPullParser.END_TAG -> when (local) {
                    "t" -> inText = false
                    "r" -> { if (inRun) flushRun(); inRun = false }
                    "p" -> { if (inP) flushParagraph(); inP = false }
                    "tc" -> if (inCell) { html.append("</td>"); inCell = false }
                    "tr" -> if (inRow) { html.append("</tr>"); inRow = false }
                    "tbl" -> if (inTable) { html.append("</table>"); inTable = false }
                }
            }
            event = parser.next()
        }
        if (inList) html.append("</ul>")
        return html.toString().ifBlank { "<p></p>" }
    }

    /** Wrap HTML body for viewing (Desktop A4 Page Mode vs Fluid Mobile Mode) and optional live editing. */
    fun buildPreviewHtml(bodyHtml: String, mobileMode: Boolean, darkMode: Boolean, editable: Boolean, fontScalePct: Int = 100): String {
        val bg = if (darkMode) "#111318" else if (mobileMode) "#ffffff" else "#e5e7eb"
        val pageBg = if (darkMode) "#1c1f26" else "#ffffff"
        val fg = if (darkMode) "#e8eaed" else "#1f2937"
        val border = if (darkMode) "#334155" else "#cbd5e1"
        val accent = if (darkMode) "#8ab4f8" else "#1a73e8"
        val pageStyle = if (mobileMode) {
            "width:100%;max-width:100%;margin:0;padding:18px 16px 80px;box-shadow:none;border-radius:0;"
        } else {
            "width:794px;max-width:96%;margin:18px auto 80px;padding:48px 52px;box-shadow:0 8px 28px rgba(0,0,0,0.22);border-radius:6px;"
        }
        val editableAttr = if (editable) "contenteditable=\"true\" spellcheck=\"true\"" else ""
        return """
            <!doctype html>
            <html>
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width,initial-scale=${if (mobileMode) "1.0" else "0.55"},user-scalable=yes" />
              <style>
                * { box-sizing: border-box; }
                html, body { margin:0; padding:0; background:$bg; color:$fg; font-family: -apple-system, Roboto, "Segoe UI", sans-serif; }
                #doc {
                  background:$pageBg; color:$fg; $pageStyle
                  min-height: 85vh; outline:none;
                  font-size: ${fontScalePct}%;
                  line-height: 1.62;
                  word-wrap: break-word;
                }
                h1 { font-size: 1.7em; margin: 0.6em 0 0.3em; color: $fg; }
                h2 { font-size: 1.38em; margin: 0.7em 0 0.25em; }
                h3 { font-size: 1.15em; margin: 0.6em 0 0.2em; }
                p { margin: 0.45em 0; }
                ul, ol { padding-left: 1.4em; margin: 0.4em 0; }
                table { width: 100%; border-collapse: collapse; margin: 0.8em 0; overflow-x: auto; display: block; }
                td, th { border: 1px solid $border; padding: 8px 10px; vertical-align: top; }
                a { color: $accent; }
                img { max-width: 100%; height: auto; }
              </style>
            </head>
            <body>
              <div id="doc" $editableAttr>$bodyHtml</div>
              <script>
                window.__getDocHtml = function(){ var d = document.getElementById('doc'); return d ? d.innerHTML : ''; };
                window.__getDocText = function(){ var d = document.getElementById('doc'); return d ? (d.innerText || d.textContent || '') : ''; };
                window.__fmt = function(cmd, val){ try { document.execCommand(cmd, false, val || null); } catch(e){} };
              </script>
            </body>
            </html>
        """.trimIndent()
    }

    /** Writes edited HTML content cleanly back to a valid Microsoft Word OOXML `.docx` archive. */
    fun writeHtmlToDocx(htmlBody: String, outFile: File): Boolean {
        val docXml = htmlToDocumentXml(htmlBody)
        outFile.parentFile?.mkdirs()
        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            fun putText(entryName: String, content: String) {
                zos.putNextEntry(ZipEntry(entryName))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            putText(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
</Types>"""
            )
            putText(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""
            )
            putText(
                "word/_rels/document.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""
            )
            putText(
                "word/styles.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/></w:style>
  <w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:rPr><w:b/><w:sz w:val="36"/></w:rPr></w:style>
  <w:style w:type="paragraph" w:styleId="Heading2"><w:name w:val="heading 2"/><w:rPr><w:b/><w:sz w:val="28"/></w:rPr></w:style>
</w:styles>"""
            )
            putText("word/document.xml", docXml)
        }
        return true
    }

    private fun htmlToDocumentXml(htmlBody: String): String {
        // Convert block tags into clean paragraphs while preserving heading levels & inline B/I/U
        val normalized = htmlBody
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(p|div|h1|h2|h3|h4|li|tr)>"), "\n\n")
        val blockRegex = Regex("(?is)<(h1|h2|h3|p|li|div)[^>]*>(.*?)</\\1>")
        val paragraphsXml = StringBuilder()
        val matches = blockRegex.findAll(htmlBody).toList()

        if (matches.isEmpty()) {
            val plain = stripHtml(normalized)
            plain.split(Regex("\n+")).forEach { line ->
                paragraphsXml.append(buildParagraphXml(line, style = null))
            }
        } else {
            matches.forEach { m ->
                val tag = m.groupValues[1].lowercase()
                val inner = m.groupValues[2]
                val style = when (tag) {
                    "h1" -> "Heading1"
                    "h2" -> "Heading2"
                    else -> null
                }
                val prefix = if (tag == "li") "• " else ""
                paragraphsXml.append(buildParagraphXml(prefix + inner, style))
            }
        }
        if (paragraphsXml.isEmpty()) {
            paragraphsXml.append("<w:p/>")
        }
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>
    $paragraphsXml
    <w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440"/></w:sectPr>
  </w:body>
</w:document>"""
    }

    private fun buildParagraphXml(innerHtml: String, style: String?): String {
        val sb = StringBuilder("<w:p>")
        if (style != null) sb.append("<w:pPr><w:pStyle w:val=\"$style\"/></w:pPr>")
        val hasB = Regex("(?i)<(b|strong)\\b").containsMatchIn(innerHtml)
        val hasI = Regex("(?i)<(i|em)\\b").containsMatchIn(innerHtml)
        val hasU = Regex("(?i)<u\\b").containsMatchIn(innerHtml)
        val text = stripHtml(innerHtml)
        sb.append("<w:r>")
        if (hasB || hasI || hasU) {
            sb.append("<w:rPr>")
            if (hasB) sb.append("<w:b/>")
            if (hasI) sb.append("<w:i/>")
            if (hasU) sb.append("<w:u w:val=\"single\"/>")
            sb.append("</w:rPr>")
        }
        sb.append("<w:t xml:space=\"preserve\">${escapeXml(text)}</w:t></w:r></w:p>")
        return sb.toString()
    }

    @Suppress("DEPRECATION")
    private fun stripHtml(html: String): String =
        Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString().trimEnd()

    private fun escapeHtml(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun escapeXml(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;")
}
