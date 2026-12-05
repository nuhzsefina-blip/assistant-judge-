package com.example

import com.example.data.local.ArchivedCaseEntity
import com.example.data.local.QualityReward
import com.example.data.model.BenchMode
import com.example.data.model.CourtTextAlignment
import com.example.data.model.JudgmentType
import com.example.data.repository.StyleLearningEngine
import com.example.data.service.GeminiLegalService
import com.example.util.EthiopianCalendarUtils
import com.example.util.JudicialDocumentLayoutHelper
import com.example.util.MobileResilientDns
import com.example.util.NetworkConnectivityHelper
import com.example.util.RestHttpException
import com.example.util.UserFacingAiException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.SocketTimeoutException

/**
 * Pure JVM unit tests for GeminiLegalService helpers, StyleLearningEngine,
 * EthiopianCalendarUtils, and NetworkConnectivityHelper.
 */
class ExampleUnitTest {

    @Test
    fun sanitized_api_key_ignores_placeholder_and_trims_quotes() {
        val placeholderService = GeminiLegalService({ "  \"MY_GEMINI_API_KEY\" \n" })
        assertNull(placeholderService.getSanitizedApiKey())

        val blankService = GeminiLegalService({ "   " })
        assertNull(blankService.getSanitizedApiKey())

        val realService = GeminiLegalService({ " \"AIzaSyTest123\" \r\n" })
        assertEquals("AIzaSyTest123", realService.getSanitizedApiKey())
    }

    @Test
    fun rest_and_firebase_candidate_models_support_gemini4_hydrogen_and_gemini3_8_flash() {
        val defaultService = GeminiLegalService({ "AIzaSyTest123" })

        val restCandidates = defaultService.buildCandidateModels()
        assertEquals("gemini-4-hydrogen", restCandidates[0])
        assertEquals("gemini-3.8-flash", restCandidates[1])
        assertTrue(restCandidates.contains("gemini-3.5-flash-lite"))
        assertTrue(restCandidates.contains("gemini-flash-latest"))
        assertFalse(restCandidates.contains("gemini-2.0-flash"))
        assertFalse(restCandidates.contains("gemini-2.5-flash"))

        val firebaseCandidates = defaultService.buildFirebaseCandidateModels()
        assertEquals("gemini-4-hydrogen", firebaseCandidates[0])
        assertEquals("gemini-3.8-flash", firebaseCandidates[1])
        assertTrue(firebaseCandidates.contains("gemini-3.5-flash-lite"))

        val flashPreferredService = GeminiLegalService(
            apiKeyProvider = { "AIzaSyTest123" },
            preferredModelProvider = { GeminiLegalService.MODEL_GEMINI_3_8_FLASH }
        )
        assertEquals("gemini-3.8-flash", flashPreferredService.getActiveModelId())
        val flashRestOrder = flashPreferredService.buildCandidateModels()
        assertEquals("gemini-3.8-flash", flashRestOrder[0])
        assertEquals("gemini-4-hydrogen", flashRestOrder[1])

        val flashFirebaseOrder = flashPreferredService.buildFirebaseCandidateModels()
        assertEquals("gemini-3.8-flash", flashFirebaseOrder[0])
        assertEquals("gemini-4-hydrogen", flashFirebaseOrder[1])
    }

    @Test
    fun http_errors_are_not_misclassified_as_network_errors_or_double_wrapped() {
        val service = GeminiLegalService({ "AIzaSyTest123" })
        val http404 = RestHttpException(404, "Model not found")

        assertFalse(NetworkConnectivityHelper.isTransientNetworkThrowable(http404))
        val formatted = service.formatExceptionForUser(http404)
        assertTrue(formatted is UserFacingAiException)
        assertTrue(formatted.message.orEmpty().contains("HTTP 404"))
        assertFalse(formatted.message.orEmpty().contains("የኢንተርኔት ግንኙነቱ"))

        // Passing an already-formatted UserFacingAiException must never double-wrap it
        val secondPass = service.formatExceptionForUser(formatted)
        assertEquals(formatted.message, secondPass.message)
    }

    @Test
    fun styleLearningEngine_prioritizes_matching_type_and_excludes_bad_drafts() {
        val appealRef = ArchivedCaseEntity(
            id = 1,
            caseNumber = "31513",
            title = "የይግባኝ ውሳኔ ናሙና",
            category = JudgmentType.APPEAL.labelAmharic,
            isStyleReference = true,
            qualityReward = QualityReward.EXCELLENT.code,
            judgmentText = "ለዚህ ውሳኔ ምክንያት የሆነው ይግባኝ ባይ በፍ/ሥ/ሥ ሕግ አንቀፅ 348(2) መሰረት ፀንቷል። መዝገቡ ተዘግቷል",
            dateCreated = "2026-10-01"
        )
        val badAppeal = ArchivedCaseEntity(
            id = 2,
            caseNumber = "99999",
            title = "ዝቅተኛ ውሳኔ",
            category = JudgmentType.APPEAL.labelAmharic,
            isStyleReference = false,
            qualityReward = QualityReward.BAD.code,
            judgmentText = "ይህ የተሳሳተ የውሳኔ ናሙና መካተት የለበትም",
            dateCreated = "2026-10-02"
        )
        val directRef = ArchivedCaseEntity(
            id = 3,
            caseNumber = "0412/17",
            title = "የቀጥታ ውሳኔ ናሙና",
            category = JudgmentType.DIRECT_SUIT.labelAmharic,
            isStyleReference = true,
            qualityReward = QualityReward.EXCELLENT.code,
            judgmentText = "ከሳሽ በፍ/ሕግ ቁጥር 1731 መሰረት ክስ አቅርበዋል።",
            dateCreated = "2026-10-03"
        )

        val ctx = StyleLearningEngine.buildStyleLearningContext(
            allCases = listOf(badAppeal, directRef, appealRef),
            targetType = JudgmentType.APPEAL,
            caseNumber = "31514",
            customNotes = "የይግባኝ ጭብጥ",
            judges = listOf("ኑህ መሀመድ"),
            documentTexts = listOf("ይግባኝ ባይ በፍ/ሥ/ሥ ሕግ አንቀፅ 348 መሰረት")
        )

        assertEquals(2, ctx.totalStyleLearnedCount)
        assertEquals(2, ctx.uploadedReferenceCount)
        assertTrue(ctx.matchedExamples.isNotEmpty())
        assertEquals("31513", ctx.matchedExamples.first().caseEntity.caseNumber)
        assertFalse(ctx.promptInjectionBlock.contains("99999"))
        assertTrue(ctx.promptInjectionBlock.contains("31513"))
    }

    @Test
    fun ethiopianCalendarUtils_converts_new_year_and_leap_pagumen_accurately() {
        // Gregorian 2025-09-11 is Meskerem 1, 2018 E.C.
        val meskerem1 = EthiopianCalendarUtils.gregorianToEthiopian(2025, 9, 11)
        assertEquals(2018, meskerem1.year)
        assertEquals(1, meskerem1.month)
        assertEquals(1, meskerem1.day)
        assertEquals("መስከረም", meskerem1.monthName)
        assertEquals("01/01/2018 ዓ.ም", meskerem1.formatNumeric())
        assertEquals("መስከረም 1 ቀን 2018 ዓ.ም", meskerem1.formatLongAmharic())

        // Gregorian 2023-09-11 is Pagumen 6, 2015 E.C. (Ethiopian leap year)
        val pagumen6 = EthiopianCalendarUtils.gregorianToEthiopian(2023, 9, 11)
        assertEquals(2015, pagumen6.year)
        assertEquals(13, pagumen6.month)
        assertEquals(6, pagumen6.day)
    }

    @Test
    fun networkHelper_prioritizes_ipv4_and_detects_timeouts() {
        val ipv6 = InetAddress.getByName("2001:4860:4860::8888")
        val ipv4 = InetAddress.getByName("8.8.8.8")
        val ordered = MobileResilientDns.prioritizeIpv4(listOf(ipv6, ipv4))
        assertEquals(ipv4, ordered.first())
        assertEquals(ipv6, ordered.last())

        val timeout = SocketTimeoutException("Read timed out")
        assertTrue(NetworkConnectivityHelper.isTransientNetworkThrowable(timeout))
        val amharicMsg = NetworkConnectivityHelper.formatNetworkErrorAmharic(timeout, isMobileData = true)
        assertTrue(amharicMsg.contains("ሞባይል ዳታ"))

        val bytes = MobileResilientDns.parseIpv4Bytes("142.250.190.10")
        assertNotNull(bytes)
        assertEquals(4, bytes?.size)
        assertNull(MobileResilientDns.parseIpv4Bytes("not.an.ip.addr"))
    }

    @Test
    fun benchMode_and_judgmentType_definitions_match_judicial_workflows() {
        assertEquals(1, BenchMode.SINGLE.targetCount)
        assertEquals(3, BenchMode.THREE_JUDGES.targetCount)
        assertEquals(3, JudgmentType.entries.size)
        assertEquals(JudgmentType.RULING, JudgmentType.fromLabel("ብይን"))
    }

    @Test
    fun judicialDocumentLayoutHelper_parses_center_left_right_justify_bold_and_strips_plain_text() {
        val sample = """
            [LEFT] የመ/ቁ:- 31513
            [CENTER][BOLD] ፍ ር ድ
            [JUSTIFY] ለዚህ ውሳኔ ምክንያት የሆነው ይግባኝ ባይ በፍ/ሥ/ሥ ሕግ አንቀፅ 348 መሰረት ያቀረቡት ክርክር ነው።
            [RIGHT][BOLD] ፊርማ አለበት
        """.trimIndent()

        val lines = JudicialDocumentLayoutHelper.parseStyledLines(sample)
        assertEquals(4, lines.size)

        assertEquals(CourtTextAlignment.LEFT, lines[0].alignment)
        assertEquals("የመ/ቁ:- 31513", lines[0].text)

        assertEquals(CourtTextAlignment.CENTER, lines[1].alignment)
        assertTrue(lines[1].isBold)
        assertTrue(lines[1].isSectionHeading)
        assertEquals("ፍ ር ድ", lines[1].text)

        assertEquals(CourtTextAlignment.JUSTIFY, lines[2].alignment)
        assertFalse(lines[2].isBold)

        assertEquals(CourtTextAlignment.RIGHT, lines[3].alignment)
        assertTrue(lines[3].isBold)

        val plain = JudicialDocumentLayoutHelper.toPlainText(sample)
        assertFalse(plain.contains("[CENTER]"))
        assertFalse(plain.contains("[BOLD]"))
        assertFalse(plain.contains("[RIGHT]"))
        assertFalse(plain.contains("[JUSTIFY]"))
        assertTrue(plain.contains("ፍ ር ድ"))

        val profile = JudicialDocumentLayoutHelper.summarizeLayoutProfile(sample)
        assertTrue(profile.contains("CENTER"))
        assertTrue(profile.contains("RIGHT"))
        assertTrue(profile.contains("LEFT"))
    }

    @Test
    fun styleLearningEngine_prioritizes_uploaded_training_samples_as_primary_source_over_generated_cases() {
        val generatedExcellent = ArchivedCaseEntity(
            id = 10,
            caseNumber = "GEN-500",
            title = "ከአፑ ጋር የተዘጋጀ ውሳኔ",
            category = JudgmentType.DIRECT_SUIT.labelAmharic,
            isStyleReference = false,
            qualityReward = QualityReward.EXCELLENT.code,
            judgmentText = "[JUSTIFY] የውል መፍረስና ካሳ ክስ ውሳኔ በፍ/ሕግ 1731።",
            dateCreated = "2026-12-01"
        )
        val uploadedTrainingRef = ArchivedCaseEntity(
            id = 11,
            caseNumber = "UPLOAD-101",
            title = "ለመማሪያ የተጫነ የውል ናሙና",
            category = JudgmentType.DIRECT_SUIT.labelAmharic,
            isStyleReference = true,
            qualityReward = QualityReward.UNRATED.code,
            judgmentText = "[CENTER][BOLD] ፍ ር ድ\n[JUSTIFY] የውል መፍረስና ካሳ ክስ በፍ/ሕግ አንቀፅ 1731 መሰረት።\n[RIGHT][BOLD] ፊርማ አለበት",
            dateCreated = "2026-11-20"
        )

        val ctx = StyleLearningEngine.buildStyleLearningContext(
            allCases = listOf(generatedExcellent, uploadedTrainingRef),
            targetType = JudgmentType.DIRECT_SUIT,
            caseNumber = "NEW-900",
            customNotes = "የውል መፍረስ ካሳ በፍ/ሕግ 1731",
            judges = listOf("ኑህ መሀመድ"),
            documentTexts = listOf("ከሳሽ በፍ/ሕግ 1731 መሰረት የውል መፍረስና ካሳ ጠይቀዋል")
        )

        assertEquals(1, ctx.uploadedReferenceCount)
        assertTrue(ctx.matchedExamples.isNotEmpty())
        assertEquals("UPLOAD-101", ctx.matchedExamples.first().caseEntity.caseNumber)
        assertTrue(ctx.promptInjectionBlock.contains("PRIMARY SOURCE"))
        assertTrue(ctx.promptInjectionBlock.contains("Layout Profile"))
    }
}
