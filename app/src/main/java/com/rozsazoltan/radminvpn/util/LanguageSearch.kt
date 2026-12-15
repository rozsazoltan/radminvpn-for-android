package com.rozsazoltan.radminvpn.util

import java.text.Normalizer
import java.util.Locale

private val searchAliases = mapOf(
    "system" to "system automatic device default",
    "en" to "english",
    "pt" to "portuguese portugues",
    "ru" to "russian russkiy",
    "vi" to "vietnamese tieng viet",
    "zh" to "chinese simplified mandarin zhongwen",
    "hu" to "hungarian magyar",
    "ro" to "romanian romana",
    "pl" to "polish polski",
    "de" to "german deutsch",
    "sr" to "serbian srpski cyrillic",
    "es" to "spanish espanol castellano",
    "fr" to "french francais",
    "it" to "italian italiano",
    "ja" to "japanese nihongo",
    "ko" to "korean hangul",
)

/** Matches a language by code, its localized native name and its English name. */
fun languageMatches(code: String, nativeName: String, query: String): Boolean {
    val terms = normalize(query).split(' ').filter { it.isNotEmpty() }
    if (terms.isEmpty()) return true
    val searchable = normalize("$code $nativeName ${searchAliases[code].orEmpty()}")
    return terms.all { it in searchable }
}

private fun normalize(value: String): String =
    Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .replace(Regex("\\s+"), " ")
        .trim()
