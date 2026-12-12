package com.example.ai

enum class NuhVoiceStatus(val amharicLabel: String) {
    IDLE("ዝግጁ"),
    LOADING("በማዘጋጀት ላይ..."),
    PLAYING("በማንበብ ላይ..."),
    PAUSED("ቆሟል (Paused)"),
    STOPPED("ተቋርጧል"),
    ERROR("ስህተት")
}

data class NuhVoiceQueueState(
    val chunks: List<String> = emptyList(),
    val currentIndex: Int = -1,
    val totalChunks: Int = 0,
    val currentChunkText: String = "",
    val sourceId: String = "",
    val sourceTitle: String = ""
) {
    val isActive: Boolean
        get() = totalChunks > 0 && currentIndex in chunks.indices
}

fun splitRedatDagnaChunks(text: String, maxChunkLength: Int = 450): List<String> {
    val normalized = text.replace("\r\n", "\n").trim()
    if (normalized.isEmpty()) return emptyList()

    val safeMax = maxChunkLength.coerceAtLeast(120)
    val paragraphs = normalized
        .split(Regex("""\n\s*\n"""))
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    val sentenceRegex = Regex("""(?<=[።፡?!.])\s+""")
    val rawUnits = mutableListOf<String>()

    for (para in paragraphs) {
        val sentences = para
            .split(sentenceRegex)
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        for (sentence in sentences) {
            if (sentence.length <= safeMax) {
                rawUnits.add(sentence)
            } else {
                var i = 0
                while (i < sentence.length) {
                    val end = (i + safeMax).coerceAtMost(sentence.length)
                    val slice = sentence.substring(i, end).trim()
                    if (slice.isNotEmpty()) {
                        rawUnits.add(slice)
                    }
                    i += safeMax
                }
            }
        }
    }

    val merged = mutableListOf<String>()
    var buffer = ""

    for (unit in rawUnits) {
        if (buffer.isEmpty()) {
            buffer = unit
        } else if (buffer.length + unit.length + 1 <= safeMax) {
            buffer = "$buffer $unit"
        } else {
            merged.add(buffer)
            buffer = unit
        }
    }

    if (buffer.isNotEmpty()) {
        merged.add(buffer)
    }

    return merged
}
