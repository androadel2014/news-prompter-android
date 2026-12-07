package com.andrewmetry.newsprompter.data

object TextTools {

    /** Splits a script body into paragraphs: every non-empty line is one paragraph. */
    fun paragraphs(body: String): List<String> =
        body.replace("\r\n", "\n")
            .replace('\r', '\n')
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    /**
     * True when the text is mainly right-to-left (Arabic, Hebrew, Persian, Urdu…).
     * Counts strong directional characters so a leading English word or number in an
     * Arabic paragraph ("BREAKING: …") does not flip the whole paragraph to LTR.
     */
    fun isRtl(text: String): Boolean {
        var rtl = 0
        var ltr = 0
        for (ch in text) {
            when (Character.getDirectionality(ch)) {
                Character.DIRECTIONALITY_RIGHT_TO_LEFT,
                Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> rtl++
                Character.DIRECTIONALITY_LEFT_TO_RIGHT -> ltr++
            }
        }
        return rtl > 0 && rtl >= ltr
    }

    fun preview(body: String, maxChars: Int = 160): String {
        val flat = paragraphs(body).joinToString("  ")
        return if (flat.length <= maxChars) flat else flat.take(maxChars).trimEnd() + "…"
    }
}
