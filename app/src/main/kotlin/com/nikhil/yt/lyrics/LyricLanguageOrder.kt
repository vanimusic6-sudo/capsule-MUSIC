package com.nikhil.yt.lyrics

/** The saved preference is stable across versions; missing auxiliary text always falls back to the original. */
enum class LyricLanguageOrder {
    ORIGINAL, TRANSLATION, PRONUNCIATION;
}

internal fun primaryLyricAuxiliary(
    order: LyricLanguageOrder,
    translation: String?,
    pronunciation: String?,
): String? = when (order) {
    LyricLanguageOrder.ORIGINAL -> null
    LyricLanguageOrder.TRANSLATION -> translation
    LyricLanguageOrder.PRONUNCIATION -> pronunciation
}?.takeIf { it.isNotBlank() }
