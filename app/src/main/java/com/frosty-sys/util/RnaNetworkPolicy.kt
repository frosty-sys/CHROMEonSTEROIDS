package com.frostysys.util

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI

/**
 * Shared network security helpers for LAN vs public-internet boundaries.
 */
object RnaNetworkPolicy {

    /**
     * Returns true iff [address] is loopback, link-local, or private RFC1918 / IPv6 ULA.
     */
    fun isPrivateLanAddress(address: InetAddress?): Boolean {
        if (address == null) return false
        if (address.isLoopbackAddress || address.isLinkLocalAddress || address.isSiteLocalAddress) {
            return true
        }
        if (address is Inet4Address) {
            val b = address.address
            val b0 = b[0].toInt() and 0xFF
            val b1 = b[1].toInt() and 0xFF
            // 10.0.0.0/8, 172.16.0.0/12, 192.168.0.0/16, 127.0.0.0/8, 169.254.0.0/16
            return b0 == 10 ||
                b0 == 127 ||
                (b0 == 172 && b1 in 16..31) ||
                (b0 == 192 && b1 == 168) ||
                (b0 == 169 && b1 == 254)
        }
        if (address is Inet6Address) {
            val b0 = address.address[0].toInt() and 0xFF
            // fc00::/7 (Unique Local Address)
            return (b0 and 0xFE) == 0xFC
        }
        return false
    }

    /**
     * Returns true if [rawHost] is a private RFC1918 IPv4 literal, loopback, `.local`, or IPv6 ULA/link-local.
     */
    fun isPrivateLanHost(rawHost: String?): Boolean {
        val host = rawHost?.trim()?.lowercase()?.removePrefix("[")?.removeSuffix("]") ?: return false
        if (host.isEmpty()) return false
        if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host.endsWith(".local") || host.endsWith(".lan")) {
            return true
        }
        // Check literal IPv4 without performing blocking DNS lookup
        val parts = host.split('.')
        if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
            val b0 = parts[0].toInt()
            val b1 = parts[1].toInt()
            return b0 == 10 ||
                b0 == 127 ||
                (b0 == 172 && b1 in 16..31) ||
                (b0 == 192 && b1 == 168) ||
                (b0 == 169 && b1 == 254)
        }
        // Check IPv6 literal
        if (host.contains(':')) {
            if (host.startsWith("fe80:") || host.startsWith("fc") || host.startsWith("fd") || host == "::1") {
                return true
            }
        }
        return false
    }

    /**
     * Returns true iff [url] is `https://`, OR `http://` targeting a private LAN / loopback / `.local` host.
     */
    fun isHttpsOrPrivateLanUrl(url: String?): Boolean {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme == "https") return !uri.host.isNullOrBlank()
        if (scheme == "http") return isPrivateLanHost(uri.host)
        return false
    }

    /**
     * Returns true iff [url] uses strict `https://` with a non-empty host.
     */
    fun isStrictHttpsUrl(url: String?): Boolean {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        return uri.scheme?.equals("https", ignoreCase = true) == true && !uri.host.isNullOrBlank()
    }
}
