package com.example.live_translation.ocr

/**
 * Cleans raw ML Kit Japanese OCR output into copy-friendly text.
 *
 * ML Kit returns blocks/lines with stray spaces between CJK characters and
 * occasional full-width/half-width noise. For Japanese we remove spaces
 * between CJK characters, collapse whitespace runs, and trim each line.
 */
object OcrTextCleaner {

    private val cjkSpaceRegex = Regex(
        "(?<=[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}ー、。！？「」『』・])\\s+(?=[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}ー、。！？「」『』・])"
    )
    private val multiSpaceRegex = Regex("[ \\t\\u00A0]+")
    private val blankLinesRegex = Regex("\\n{3,}")

    fun clean(raw: String): String {
        if (raw.isBlank()) return ""
        val lines = raw.lineSequence()
            .map { line ->
                var cleaned = line.trim()
                cleaned = cjkSpaceRegex.replace(cleaned, "")
                cleaned = multiSpaceRegex.replace(cleaned, " ")
                cleaned.trim()
            }
            .filter { it.isNotEmpty() }
            .toList()
        return blankLinesRegex.replace(lines.joinToString("\n"), "\n\n").trim()
    }

    /** Removes a trailing/leading ellipsis-only line left by partial OCR. */
    fun isMostlyNoise(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return true
        val letters = trimmed.count { it.isLetterOrDigit() }
        return letters == 0
    }
}
