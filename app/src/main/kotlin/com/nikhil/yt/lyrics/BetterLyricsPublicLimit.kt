/* Capsule MUSIC — bounded rate-limit memory for public Better Lyrics endpoints. GPL-3.0. */
package com.nikhil.yt.lyrics

/** QQ and KuGou share a public API quota; do not multiply 429s across songs. */
internal object BetterLyricsPublicLimit {
    @Volatile private var blockedUntilMs = 0L
    private fun nowMs() = System.nanoTime() / 1_000_000L

    fun mayRequest(): Boolean = nowMs() >= blockedUntilMs

    @Synchronized
    fun noteResponse(status: Int, retryAfter: String?) {
        if (status != 429 && status != 503) return
        val header = retryAfter?.trim()
        val now = nowMs()
        val delay = header?.toLongOrNull()?.coerceIn(0L, Long.MAX_VALUE / 1000L)?.times(1000L)
            ?: header?.let {
                runCatching {
                    java.time.ZonedDateTime.parse(it, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME)
                        .toInstant().toEpochMilli() - System.currentTimeMillis()
                }.getOrNull()
            }
        val wait = maxOf(if (status == 429) 60_000L else 25_000L, delay ?: 0L)
        blockedUntilMs = maxOf(blockedUntilMs, if (now > Long.MAX_VALUE - wait) Long.MAX_VALUE else now + wait)
    }
}
