package com.example.data.hardware

object MorseEncoder {

    private val morseMap = mapOf(
        'A' to ".-",
        'B' to "-...",
        'C' to "-.-.",
        'D' to "-..",
        'E' to ".",
        'F' to "..-.",
        'G' to "--.",
        'H' to "....",
        'I' to "..",
        'J' to ".---",
        'K' to "-.-",
        'L' to ".-..",
        'M' to "--",
        'N' to "-.",
        'O' to "---",
        'P' to ".--.",
        'Q' to "--.-",
        'R' to ".-.",
        'S' to "...",
        'T' to "-",
        'U' to "..-",
        'V' to "...-",
        'W' to ".--",
        'X' to "-..-",
        'Y' to "-.--",
        'Z' to "--..",
        '0' to "-----",
        '1' to ".----",
        '2' to "..---",
        '3' to "...--",
        '4' to "....-",
        '5' to ".....",
        '6' to "-....",
        '7' to "--...",
        '8' to "---..",
        '9' to "----.",
        '.' to ".-.-.-",
        ',' to "--..--",
        '?' to "..--..",
        '!' to "-.-.--",
        '/' to "-..-."
    )

    data class PulseStep(
        val lit: Boolean,
        val durationMs: Long,
        val charIndex: Int
    )

    fun toDisplayString(text: String): String {
        return text.uppercase()
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .joinToString("   ") { word ->
                word.mapNotNull { morseMap[it] }.joinToString(" ")
            }
    }

    fun buildPulseSequence(text: String, unitMs: Long = 160L): List<PulseStep> {
        val clean = text.uppercase().trim()
        if (clean.isEmpty()) return emptyList()

        val steps = mutableListOf<PulseStep>()
        clean.forEachIndexed { idx, ch ->
            if (ch == ' ') {
                steps += PulseStep(lit = false, durationMs = unitMs * 4L, charIndex = idx)
                return@forEachIndexed
            }
            val code = morseMap[ch] ?: return@forEachIndexed
            code.forEachIndexed { symIdx, symbol ->
                val pulseLen = if (symbol == '.') unitMs else unitMs * 3L
                steps += PulseStep(lit = true, durationMs = pulseLen, charIndex = idx)
                if (symIdx < code.lastIndex) {
                    steps += PulseStep(lit = false, durationMs = unitMs, charIndex = idx)
                }
            }
            if (idx < clean.lastIndex && clean[idx + 1] != ' ') {
                steps += PulseStep(lit = false, durationMs = unitMs * 3L, charIndex = idx)
            }
        }
        return steps
    }
}
