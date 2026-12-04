package com.magicpocket.domain.parser

import java.text.Normalizer
import java.util.Locale

object NoteNormalizer {
    const val MAX_NOTE_LENGTH = 200

    private val DIACRITICS_REGEX = Regex("""\p{InCombiningDiacriticalMarks}+""")
    private val NON_ALNUM_REGEX = Regex("""[^a-z0-9]+""")
    private val WHITESPACE_REGEX = Regex("""\s+""")

    fun stripDiacriticsLowercase(text: String): String {
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        return DIACRITICS_REGEX
            .replace(decomposed, "")
            .replace('đ', 'd')
            .replace('Đ', 'd')
            .lowercase(Locale.ROOT)
    }

    fun tokenize(note: String?): List<String> {
        if (note.isNullOrBlank()) return emptyList()
        val normalized = stripDiacriticsLowercase(note)
        return NON_ALNUM_REGEX.split(normalized).filter { it.isNotEmpty() }
    }

    fun normalizeForComparison(note: String?): String {
        if (note.isNullOrBlank()) return ""
        return stripDiacriticsLowercase(note.trim()).replace(WHITESPACE_REGEX, " ")
    }

    fun trimToNull(note: String?): String? {
        val trimmed = note?.trim().orEmpty()
        return trimmed.ifEmpty { null }
    }
}
