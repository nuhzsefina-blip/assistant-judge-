package com.example

import com.example.ai.splitRedatDagnaChunks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NuhVoiceEngineTest {
    @Test
    fun splitRedatDagnaChunks_handlesBlankText() {
        assertTrue(splitRedatDagnaChunks("   \n\n  ").isEmpty())
    }

    @Test
    fun splitRedatDagnaChunks_splitsAmharicSentencesAndMergesWithinLimit() {
        val sample = buildString {
            append("የከሳሽ ክስ በአጭሩ ቀርቧል። ")
            append("ተከሳሽ መልሱን አስገብቷል።\n\n")
            append("ፍርድ ቤቱ ማስረጃውን መርምሯል! ")
            append("ውሳኔው በአንቀጽ 244 መሰረት ተሰጥቷል።")
        }
        val chunks = splitRedatDagnaChunks(sample, maxChunkLength = 120)
        assertTrue(chunks.isNotEmpty())
        assertTrue(chunks.all { it.length <= 120 })
        assertEquals(
            sample.replace("\n\n", " ").replace(Regex("""\s+"""), " ").trim(),
            chunks.joinToString(" ").replace(Regex("""\s+"""), " ").trim()
        )
    }

    @Test
    fun splitRedatDagnaChunks_slicesOversizedParagraphsSafely() {
        val longText = "የፍርድ ቤት የውሳኔ ሐተታ ".repeat(60).trim()
        val chunks = splitRedatDagnaChunks(longText, maxChunkLength = 150)
        assertTrue(chunks.size >= 4)
        assertTrue(chunks.all { it.length in 1..150 })
    }
}
