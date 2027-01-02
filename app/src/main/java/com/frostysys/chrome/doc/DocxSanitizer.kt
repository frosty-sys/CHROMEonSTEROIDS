package com.frostysys.chrome.doc

import java.util.Locale

/**
 * Strict allowlist sanitizer and Content-Security-Policy wrapper for DOCX/PDF HTML previews
 * rendered inside DocumentViewerActivity's sandboxed WebView.
 */
object DocxSanitizer {

    const val CSP_META =
        """<meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; img-src data:;">"""

    private val DANGEROUS_BLOCK_TAGS = Regex(
        """<\s*(script|iframe|object|embed|applet|svg|math|form|textarea|button|select|style|link|meta|base)\b[^>]*>.*?<\s*/\s*\1\s*>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val DANGEROUS_VOID_TAGS = Regex(
        """<\s*/?\s*(script|iframe|object|embed|applet|svg|math|form|input|textarea|button|select|style|link|meta|base|frame|frameset)\b[^>]*>""",
        RegexOption.IGNORE_CASE
    )
    private val EVENT_ATTR = Regex("""\s+on[a-z0-9_-]+\s*=\s*(?:"[^"]*"|'[^']*'|[^\s>]+)""", RegexOption.IGNORE_CASE)
    private val DANGEROUS_URI_ATTR = Regex(
        """\s+(href|src|xlink:href|formaction|action)\s*=\s*(?:"\s*(?:javascript|vbscript|file|content|data)\s*:[^"]*"|'\s*(?:javascript|vbscript|file|content|data)\s*:[^']*')""",
        RegexOption.IGNORE_CASE
    )
    private val ALLOWED_TAGS = setOf(
        "p", "br", "hr", "div", "span", "h1", "h2", "h3", "h4", "h5", "h6",
        "b", "strong", "i", "em", "u", "s", "strike", "sub", "sup",
        "ul", "ol", "li", "blockquote", "pre", "code",
        "table", "thead", "tbody", "tfoot", "tr", "th", "td", "a"
    )
    private val GENERIC_TAG = Regex("""<\s*(/?)\s*([a-zA-Z0-9]+)([^>]*)>""")
    private val SAFE_HREF_ATTR = Regex("""\bhref\s*=\s*(?:"([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE)

    /** Strip executable markup, event handlers, and unsafe tags/URIs from untrusted DOCX HTML. */
    fun sanitizeBodyHtml(raw: String): String {
        if (raw.isBlank()) return "<p></p>"
        var clean = raw
            .replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")
            .replace(DANGEROUS_BLOCK_TAGS, "")
            .replace(DANGEROUS_VOID_TAGS, "")
            .replace(EVENT_ATTR, "")
            .replace(DANGEROUS_URI_ATTR, "")

        clean = GENERIC_TAG.replace(clean) { m ->
            val closing = m.groupValues[1]
            val tag = m.groupValues[2].lowercase(Locale.US)
            val attrs = m.groupValues[3]
            if (tag !in ALLOWED_TAGS) {
                ""
            } else if (closing == "/") {
                "</$tag>"
            } else if (tag == "a") {
                val hm = SAFE_HREF_ATTR.find(attrs)
                val href = hm?.groupValues?.get(1)?.ifBlank { hm.groupValues[2] }.orEmpty().trim()
                if (href.startsWith("https://", true) || href.startsWith("http://", true)) {
                    val escaped = href.replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;")
                    """<a href="$escaped">"""
                } else {
                    "<a>"
                }
            } else if (tag == "br" || tag == "hr") {
                "<$tag>"
            } else {
                "<$tag>"
            }
        }
        return clean.ifBlank { "<p></p>" }
    }

    /** Inject a strict CSP meta tag, optionally allowing only the app-authored editor script via a fresh nonce. */
    fun injectCsp(fullHtml: String): String {
        val nonce = java.util.UUID.randomUUID().toString().replace("-", "")
        val csp = """<meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'nonce-$nonce'; style-src 'unsafe-inline'; img-src data:;">"""
        val withNonce = fullHtml.replace("<script>", """<script nonce="$nonce">""")
        val headIdx = withNonce.indexOf("<head>", ignoreCase = true)
        return if (headIdx >= 0) {
            val insertAt = headIdx + "<head>".length
            withNonce.substring(0, insertAt) + "\n" + csp + withNonce.substring(insertAt)
        } else {
            "<!DOCTYPE html><html><head>$csp</head><body>$withNonce</body></html>"
        }
    }
}
