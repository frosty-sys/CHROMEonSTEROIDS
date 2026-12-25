package com.frostysys.chrome.util

data class DnsProviderOption(
    val id: String,
    val name: String,
    val subtitle: String,
    val badge: String,
    val badgeColorHex: String,
    val dohUrl: String
)

object DnsCatalog {
    val PROVIDERS = listOf(
        DnsProviderOption("Automatic", "Automatic (System)", "Uses your device's active DNS resolver", "Default", "#64748B", ""),
        DnsProviderOption("Cloudflare (1.1.1.1)", "Cloudflare Standard", "Ultra-fast privacy-first DNS (1.1.1.1)", "Fast", "#F97316", "https://cloudflare-dns.com/dns-query"),
        DnsProviderOption("Cloudflare Malware", "Cloudflare Security", "Blocks malware & phishing domains (1.1.1.2)", "Malware", "#EA580C", "https://security.cloudflare-dns.com/dns-query"),
        DnsProviderOption("Cloudflare Family", "Cloudflare Family", "Blocks malware + adult content (1.1.1.3)", "Family", "#D97706", "https://family.cloudflare-dns.com/dns-query"),
        DnsProviderOption("AdGuard Default", "AdGuard DNS (AdBlock)", "Blocks ads, trackers & phishing", "AdBlock", "#10B981", "https://dns.adguard-dns.com/dns-query"),
        DnsProviderOption("AdGuard Unfiltered", "AdGuard Unfiltered", "Encrypted DNS with zero content filtering", "No Logs", "#059669", "https://unfiltered.adguard-dns.com/dns-query"),
        DnsProviderOption("AdGuard Family", "AdGuard Family", "Ad blocking + safe search + adult filter", "Family", "#0D9488", "https://family.adguard-dns.com/dns-query"),
        DnsProviderOption("Quad9 (9.9.9.9)", "Quad9 Malware Shield", "Swiss nonprofit blocking known threats", "Malware", "#3B82F6", "https://dns.quad9.net/dns-query"),
        DnsProviderOption("Control D Ads", "Control D (Ads & Trackers)", "Blocks ads, telemetry & trackers", "AdBlock", "#8B5CF6", "https://freedns.controld.com/p2"),
        DnsProviderOption("Control D Malware", "Control D (Malware)", "Stops malicious & phishing sites", "Malware", "#7C3AED", "https://freedns.controld.com/p1"),
        DnsProviderOption("Mullvad Base", "Mullvad DNS (Base)", "No-log Swedish resolver, zero filtering", "No Logs", "#06B6D4", "https://dns.mullvad.net/dns-query"),
        DnsProviderOption("Mullvad Adblock", "Mullvad DNS (Adblock)", "No-log resolver with ad & tracker blocklist", "AdBlock", "#0891B2", "https://adblock.dns.mullvad.net/dns-query"),
        DnsProviderOption("NextDNS", "NextDNS", "Fast customizable cloud DNS", "Privacy", "#6366F1", "https://dns.nextdns.io"),
        DnsProviderOption("OpenDNS Standard", "OpenDNS", "Reliable Cisco global resolver", "Fast", "#0EA5E9", "https://doh.opendns.com/dns-query"),
        DnsProviderOption("OpenDNS FamilyShield", "OpenDNS FamilyShield", "Pre-configured adult content protection", "Family", "#0284C7", "https://doh.familyshield.opendns.com/dns-query"),
        DnsProviderOption("Google (8.8.8.8)", "Google Public DNS", "Global anycast DNS by Google", "Fast", "#4285F4", "https://dns.google/dns-query"),
        DnsProviderOption("Custom", "Custom DoH Provider", "Enter your own DNS-over-HTTPS URL", "Custom", "#EC4899", "")
    )

    fun find(idOrName: String): DnsProviderOption =
        PROVIDERS.firstOrNull { it.id.equals(idOrName, true) || it.name.equals(idOrName, true) }
            ?: PROVIDERS.first()
}
