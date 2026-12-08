package com.v2ray.ang.util

import java.util.Locale

/** Detects a server country from the flag emoji used in its remarks. */
object RegionUtil {
    private const val FLAG_BASE = 0x1F1E6
    private const val FLAG_LAST = 0x1F1FF

    /** ISO 3166 country code of the first flag emoji in [text], or null when there is none. */
    fun countryCodeOf(text: String): String? {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val next = i + Character.charCount(cp)
            if (cp in FLAG_BASE..FLAG_LAST && next < text.length) {
                val cp2 = text.codePointAt(next)
                if (cp2 in FLAG_BASE..FLAG_LAST) {
                    return "${'A' + (cp - FLAG_BASE)}${'A' + (cp2 - FLAG_BASE)}"
                }
            }
            i = next
        }
        return null
    }

    fun flagOf(code: String): String {
        if (code.length != 2) return ""
        return String(Character.toChars(FLAG_BASE + (code[0] - 'A'))) +
            String(Character.toChars(FLAG_BASE + (code[1] - 'A')))
    }

    fun displayName(code: String): String =
        Locale.Builder().setRegion(code).build().getDisplayCountry(Locale.getDefault()).ifEmpty { code }
}
