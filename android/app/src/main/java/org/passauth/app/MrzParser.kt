package org.passauth.app

internal data class MrzData(val number: String, val birth: String, val expiry: String)

internal object MrzParser {
    private fun digit(c: Char): Int = when (c) {
        in '0'..'9' -> c - '0'
        in 'A'..'Z' -> c - 'A' + 10
        '<' -> 0
        else -> -1
    }

    private fun check(field: String, checkDigit: Char): Boolean {
        val expected = checkDigit.digitToIntOrNull() ?: return false
        val weights = intArrayOf(7, 3, 1)
        var sum = 0
        for ((i, c) in field.withIndex()) {
            val value = digit(c)
            if (value < 0) return false
            sum += value * weights[i % 3]
        }
        return sum % 10 == expected
    }

    // TD3 passport MRZ: two 44-character lines. All three check digits must match.
    fun parse(text: String): MrzData? {
        val lines = text.uppercase().lines()
            .map { it.filter { c -> c in 'A'..'Z' || c in '0'..'9' || c == '<' } }
            .filter { it.length >= 40 }
        for (line in lines) {
            for (offset in 0..(line.length - 44).coerceAtLeast(0)) {
                if (line.length < offset + 44) continue
                val candidate = line.substring(offset, offset + 44)
                val number = candidate.substring(0, 9)
                val birth = candidate.substring(13, 19)
                val expiry = candidate.substring(21, 27)
                if (check(number, candidate[9]) &&
                    check(birth, candidate[19]) &&
                    check(expiry, candidate[27]) &&
                    birth.all(Char::isDigit) && expiry.all(Char::isDigit)) {
                    return MrzData(number, birth, expiry)
                }
            }
        }
        return null
    }
    // Extracts OCR lines from SDK JSON without depending on the vendor JSON schema.
    fun parseUltimateJson(json: String): MrzData? {
        val strings = mutableListOf<String>()
        fun walk(value: Any?) {
            when (value) {
                is org.json.JSONObject -> {
                    val keys = value.keys()
                    while (keys.hasNext()) walk(value.opt(keys.next()))
                }
                is org.json.JSONArray -> for (i in 0 until value.length()) walk(value.opt(i))
                is String -> strings.add(value)
            }
        }
        walk(org.json.JSONObject(json))
        val lines = strings.flatMap { it.split('\n', '\r') }
            .map { it.uppercase(java.util.Locale.ROOT).replace('«', '<').replace('‹', '<')
                .filter { c -> c in 'A'..'Z' || c in '0'..'9' || c == '<' } }
        val candidates = lines + lines.windowed(2).map { it.joinToString("") } +
            lines.windowed(3).map { it.joinToString("") }
        return candidates.asSequence().mapNotNull { parse(it) }.firstOrNull()
    }
}