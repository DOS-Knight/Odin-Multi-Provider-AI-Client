package com.aura.ai.core.net

/**
 * Decides whether a provider base URL may carry credentials. Plain HTTP is a normal way to reach Ollama / LM Studio on
 * localhost or a home network, so it stays allowed there; sending an API key over HTTP to a public host is refused.
 * (Android's network-security config cannot express IP ranges, so this check is what protects LAN/Tailscale setups.)
 */
object UrlPolicy {
    enum class Verdict { SECURE, LOCAL_HTTP, INSECURE_REMOTE, INVALID }

    /** Host part of an http(s) URL, lower-cased, without port, user-info or IPv6 brackets. Null when it cannot be parsed. */
    fun host(url: String): String? {
        val u = url.trim()
        val rest = when {
            u.startsWith("https://", true) -> u.substring(8)
            u.startsWith("http://", true) -> u.substring(7)
            else -> return null
        }
        var auth = rest.substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@')
        if (auth.isEmpty()) return null
        auth = if (auth.startsWith("[")) auth.substringAfter('[').substringBefore(']') else auth.substringBefore(':')
        return auth.lowercase().ifEmpty { null }
    }

    private fun ipv4(host: String): List<Int>? {
        val p = host.split('.')
        if (p.size != 4) return null
        val n = p.map { it.toIntOrNull() ?: return null }
        return if (n.all { it in 0..255 }) n else null
    }

    /** Loopback, private (RFC 1918), link-local, CGNAT/Tailscale (100.64/10), IPv6 loopback/ULA/link-local, `.local`, bare hostnames. */
    fun isLocalOrPrivateHost(host: String): Boolean {
        val h = host.lowercase()
        if (h == "localhost" || h.endsWith(".localhost") || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home.arpa")) return true
        if (h == "::1" || h.startsWith("fe80:") || h.startsWith("fc") && h.contains(':') || h.startsWith("fd") && h.contains(':')) return true
        val ip = ipv4(h)
        if (ip != null) {
            val (a, b) = ip
            return a == 127 || a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 169 && b == 254) || (a == 100 && b in 64..127)
        }
        // A single-label name ("ollama", "mypc") only resolves on a local network.
        return !h.contains('.') && !h.contains(':')
    }

    fun check(url: String): Verdict {
        val u = url.trim()
        val host = host(u) ?: return Verdict.INVALID
        return when {
            u.startsWith("https://", true) -> Verdict.SECURE
            isLocalOrPrivateHost(host) -> Verdict.LOCAL_HTTP
            else -> Verdict.INSECURE_REMOTE
        }
    }

    /** True when sending credentials (API key, auth headers, query-string key) to [url] would expose them on the open internet. */
    fun blocksCredentials(url: String, hasCredentials: Boolean): Boolean = hasCredentials && check(url) == Verdict.INSECURE_REMOTE
}
