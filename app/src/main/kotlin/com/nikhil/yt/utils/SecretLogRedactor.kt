package com.nikhil.yt.utils

/**
 * Defense in depth for user-exported debug logs. Suppress likely credential
 * assignments and URL query parameters without changing network requests.
 * Best-effort only: callers must NEVER log raw credentials in the first place.
 */
internal object SecretLogRedactor {
    private val assignments = Regex(
        """(?i)(\b(?:authorization|set-cookie|cookie|access_token|refresh_token|po_token|potoken|discordtoken|token|visitordata|password|secret|sapisid|apisid|hsid|ssid|sid|__secure-[\w-]+|api[_-]?key)\s*[:=]\s*)([^\s&,;]+)"""
    )
    private val bearer = Regex("""(?i)(\b(?:Bearer|Basic)\s+)[A-Za-z0-9._~+/-]{8,}=*""")
    private val sessionInUri = Regex("""(?i)([?&](?:key|token|access_token|refresh_token|sid|sig|lsig|signature|s|n|visitorData|oauth|authorization|password|api_key|po_token|potoken|sapisid)=)[^&#\s]+""")

    private val fullUrl = Regex("""(?i)\b[a-z][a-z0-9+.-]*://[^\s<>"']+""")
    private val sensitiveHeader = Regex("""(?im)(\b(?:authorization|proxy-authorization|set-cookie|cookie)[ \t]*:[ \t]*)[^\r\n]+""")
    private val rawCookieAssignment = Regex("""(?im)(\b(?:cookie|set-cookie)[ \t]*=[ \t]*)(?!\[REDACTED\](?:\s|$)|(?:true|false)(?:\s|$))[^\r\n]+""")

    fun redact(message: String): String {
        // Redact the complete bearer value FIRST: running the generic
        // Authorization assignment matcher first would remove only the word
        // "Bearer" and accidentally leave the actual token in the log.
        val safeUrls = fullUrl.replace(message, "[URL_REDACTED]")
        val safeHeaders = rawCookieAssignment.replace(
            sensitiveHeader.replace(safeUrls, "$1[REDACTED]"), "$1[REDACTED]",
        )
        val safeBearer = bearer.replace(safeHeaders, "$1[REDACTED]")
        val safeAssignments = assignments.replace(safeBearer, "$1[REDACTED]")
        return sessionInUri.replace(safeAssignments, "$1[REDACTED]")
    }
}
