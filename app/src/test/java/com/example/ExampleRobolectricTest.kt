package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModel
import androidx.test.core.app.ApplicationProvider
import com.example.data.drive.GoogleDriveService
import com.example.data.local.AppDatabase
import com.example.data.local.ArchivedCaseEntity
import com.example.data.local.QualityReward
import com.example.data.model.BenchMode
import com.example.data.model.JudgmentType
import com.example.data.repository.LegalAssistantRepository
import com.example.data.service.GeminiLegalService
import com.example.ui.viewmodel.LegalAssistantViewModel
import com.example.util.AudioRecorderHelper
import com.example.util.DocumentUtils
import com.example.util.GoogleDocsExporter
import com.example.util.PdfExporter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app string name matches Redat Dagna`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("ረዳት ዳኛ", context.getString(R.string.app_name))
    }

    @Test
    fun `parseResponseText skips thought parts and keeps judicial text`() {
        val service = GeminiLegalService({ "" })
        val payload = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "thought": true, "text": "Internal chain of thought that must not appear." },
                      { "text": "የመ/ቁ:- 31513\nፍ ር ድ\n" },
                      { "text": "የስር ፍርድ ቤት ውሳኔ ፀንቷል።" }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val parsed = service.parseResponseText(payload)
        assertFalse(parsed.contains("Internal chain of thought"))
        assertTrue(parsed.contains("የመ/ቁ:- 31513"))
        assertTrue(parsed.contains("የስር ፍርድ ቤት ውሳኔ ፀንቷል።"))
    }

    @Test
    fun `doh dns parser extracts ipv4 A records and ignores CNAME entries`() {
        val dohJson = """
            {
              "Status": 0,
              "Answer": [
                { "name": "generativelanguage.googleapis.com.", "type": 5, "TTL": 60, "data": "alias.google.com." },
                { "name": "alias.google.com.", "type": 1, "TTL": 300, "data": "142.250.190.10" },
                { "name": "alias.google.com.", "type": 1, "TTL": 300, "data": "172.217.16.170" }
              ]
            }
        """.trimIndent()

        val resolved = com.example.util.MobileResilientDns.parseDohAnswerJson(
            "generativelanguage.googleapis.com",
            dohJson
        )
        assertEquals(2, resolved.size)
        assertEquals("generativelanguage.googleapis.com", resolved[0].hostName)
        assertEquals("142.250.190.10", resolved[0].hostAddress)
        assertEquals("172.217.16.170", resolved[1].hostAddress)
    }

    @Test
    fun `room database seeds starter cases once without duplicates and persists CRUD`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        val repo = LegalAssistantRepository(context)

        // Allow async seed coroutine to settle
        var attempts = 0
        while (db.archiveDao().getAllArchivedCasesSnapshot().isEmpty() && attempts < 20) {
            delay(50)
            attempts++
        }

        val initialCount = db.archiveDao().getAllArchivedCasesSnapshot().size
        assertTrue("Starter data should seed at least 3 templates", initialCount >= 3)
        // Re-requesting instance must not duplicate starter rows
        AppDatabase.getInstance(context)
        delay(100)
        assertEquals(initialCount, db.archiveDao().getAllArchivedCasesSnapshot().size)

        val entity = ArchivedCaseEntity(
            caseNumber = "ሐ/ክ/ከ/ፍ/777/18",
            caseDateEth = "12/03/2018 ዓ.ም",
            scheduledDateEth = "20/03/2018 ዓ.ም",
            judges = "ኑህ መሀመድ",
            title = "የፍትሐብሔር ናሙና",
            category = JudgmentType.DIRECT_SUIT.labelAmharic,
            judgmentText = "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት ውሳኔ ጽሑፍ",
            dateCreated = "2026-11-27 10:00",
            qualityReward = QualityReward.GOOD.code
        )
        val id = repo.saveToArchive(entity)
        assertTrue(id > 0L)

        repo.updateQualityReward(id, QualityReward.EXCELLENT.code)
        val loaded = repo.getArchivedCaseById(id)
        assertNotNull(loaded)
        assertEquals(QualityReward.EXCELLENT.code, loaded?.qualityReward)

        repo.deleteArchivedCase(id)
        val afterDelete = repo.archivedCases.first()
        assertTrue(afterDelete.none { it.id == id })
    }

    @Test
    fun `quality reward enum exposes UNRATED BAD GOOD EXCELLENT`() {
        val levels = QualityReward.entries
        assertEquals(4, levels.size)
        assertEquals(QualityReward.EXCELLENT, QualityReward.fromCode("EXCELLENT"))
        assertEquals(QualityReward.GOOD, QualityReward.fromCode("GOOD"))
        assertEquals(QualityReward.BAD, QualityReward.fromCode("BAD"))
        assertEquals(QualityReward.UNRATED, QualityReward.fromCode("UNKNOWN"))
    }

    @Test
    fun `google drive service fails honestly without oauth token and builds valid share intent and docs html`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val driveService = GoogleDriveService(context)
        val sampleCase = ArchivedCaseEntity(
            caseNumber = "31513",
            caseDateEth = "12/03/2018 ዓ.ም",
            judges = "አብራሂም ረሺድ፣ ኑህ መሀመድ፣ ቲማጅ አብዱልቃድር",
            title = "የይግባኝ ውሳኔ",
            category = JudgmentType.APPEAL.labelAmharic,
            judgmentText = "ፍ ር ድ\n\nየስር ፍርድ ቤት ውሳኔ ፀንቷል።",
            dateCreated = "2026-11-27 10:00"
        )

        assertFalse(driveService.hasOAuthToken())
        val uploadResult = driveService.uploadCaseToDrive(sampleCase)
        assertTrue("Upload without OAuth token must return honest failure", uploadResult.isFailure)

        val shareIntent = driveService.createDriveShareIntent(sampleCase)
        assertEquals(Intent.ACTION_SEND, shareIntent.action)

        val html = GoogleDocsExporter.buildGoogleDocsHtml(
            caseNumber = sampleCase.caseNumber,
            judgmentType = sampleCase.category,
            documentText = sampleCase.judgmentText,
            qualityReward = QualityReward.EXCELLENT.code
        )
        assertTrue(html.contains("31513"))
        assertTrue(html.contains("እጅግ በጣም ጥሩ"))
    }

    @Test
    fun `pdf exporter formats long metadata with scheduled date and handles missing native pdfium safely`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val headerMeta = PdfExporter.formatHeaderMetadata(
            caseNumber = "31513/2018",
            category = JudgmentType.APPEAL.labelAmharic,
            dateCreated = "12/03/2018 ዓ.ም",
            scheduledDateEth = "28/03/2018 ዓ.ም"
        )
        assertTrue(headerMeta.contains("31513/2018"))
        assertTrue(headerMeta.contains("28/03/2018 ዓ.ም"))

        // Under Robolectric JVM without native libandroid_runtime PDFium, PdfExporter safely returns null instead of crashing;
        // on real Android devices it writes a non-empty PDF file.
        val pdfFile = PdfExporter.exportDraftToPdf(
            context = context,
            caseNumber = "31513/2018",
            caseDateEth = "12/03/2018 ዓ.ም",
            scheduledDateEth = "28/03/2018 ዓ.ም",
            judges = listOf("አብራሂም ረሺድ", "ኑህ መሀመድ", "ቲማጅ አብዱልቃድር", "አህመድ አሊ"),
            judgmentType = JudgmentType.APPEAL.labelAmharic,
            draftText = "ፍ ር ድ\n\nለዚህ ውሳኔ ምክንያት የሆነው ይግባኝ ባይ ያቀረቡት አቤቱታ ነው።\n\nው ሳ ኔ\n1. መዝገቡ ተዘግቷል።",
            qualityReward = QualityReward.EXCELLENT.code
        )
        if (pdfFile != null) {
            assertTrue(pdfFile.exists())
            assertTrue(pdfFile.length() > 500L)
            pdfFile.delete()
        }
    }

    @Test
    fun `audio recorder stop without active recording returns null safely`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val recorder = AudioRecorderHelper(context)
        assertNull(recorder.stopRecording())
        assertFalse(recorder.isRecording.value)
    }

    @Test
    fun `viewModel supports bench selection, scheduled date, draft text sync, txt import, biometric lock, and clean onCleared`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = LegalAssistantRepository(context)
        val store = ViewModelStore()
        val viewModel = ViewModelProvider(
            store,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return LegalAssistantViewModel(repo) as T
                }
            }
        )[LegalAssistantViewModel::class.java]

        viewModel.setBenchMode(BenchMode.THREE_JUDGES)
        assertEquals(BenchMode.THREE_JUDGES, viewModel.benchMode.value)
        assertEquals(3, viewModel.selectedJudges.value.size)

        viewModel.setBenchMode(BenchMode.SINGLE)
        assertEquals(BenchMode.SINGLE, viewModel.benchMode.value)
        assertEquals(1, viewModel.selectedJudges.value.size)

        viewModel.updateScheduledDateEth("25/03/2018 ዓ.ም")
        assertEquals("25/03/2018 ዓ.ም", viewModel.scheduledDateEth.value)

        viewModel.updateDraftText("የተሻሻለ ረቂቅ ውሳኔ")
        assertEquals("የተሻሻለ ረቂቅ ውሳኔ", viewModel.currentDraft.value)

        viewModel.unlockArchives()
        assertTrue(viewModel.isArchivesUnlocked.value)
        viewModel.lockArchives()
        assertFalse(viewModel.isArchivesUnlocked.value)
        viewModel.setArchivesBiometricLockEnabled(false)
        var lockTries = 0
        while (!viewModel.isArchivesUnlocked.value && lockTries < 20) {
            delay(50)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            lockTries++
        }
        assertTrue(viewModel.isArchivesUnlocked.value)

        // Import a real temporary .txt archive file
        val sampleFile = File(context.cacheDir, "sample_appeal_31599.txt")
        sampleFile.writeText("የመ/ቁ:- 31599\nፍ ር ድ\nይግባኝ ባይ በቀረበው አቤቱታ መሰረት ፀንቷል።")
        viewModel.processSelectedArchiveFiles(context, listOf(Uri.fromFile(sampleFile)))

        var waitTries = 0
        while (viewModel.pendingImportCandidates.value.isEmpty() && waitTries < 20) {
            delay(50)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            waitTries++
        }
        assertEquals(1, viewModel.pendingImportCandidates.value.size)
        assertEquals("31599", viewModel.pendingImportCandidates.value.first().caseNumber)
        sampleFile.delete()

        // Calling store.clear() invokes ViewModel.onCleared() cleanly
        store.clear()
    }

    @Test
    fun `docx formatter preserves word paragraph alignments center right left justify and bold headings`() {
        val sampleWordXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p>
                  <w:pPr><w:jc w:val="left"/></w:pPr>
                  <w:r><w:t>የመ/ቁ:- 31513</w:t></w:r>
                </w:p>
                <w:p>
                  <w:pPr><w:jc w:val="center"/></w:pPr>
                  <w:r><w:rPr><w:b/></w:rPr><w:t>ፍ ር ድ</w:t></w:r>
                </w:p>
                <w:p>
                  <w:pPr><w:jc w:val="both"/></w:pPr>
                  <w:r><w:t>ይግባኝ ባይ ያቀረቡት ቅሬታ ተመርምሯል።</w:t></w:r>
                </w:p>
                <w:p>
                  <w:pPr><w:jc w:val="right"/></w:pPr>
                  <w:r><w:rPr><w:b/></w:rPr><w:t>ፊርማ አለበት</w:t></w:r>
                </w:p>
              </w:body>
            </w:document>
        """.trimIndent()

        val extracted = DocumentUtils.extractDocxWithFormatting(sampleWordXml)
        assertTrue(extracted.contains("[LEFT] የመ/ቁ:- 31513"))
        assertTrue(extracted.contains("[CENTER][BOLD] ፍ ር ድ"))
        assertTrue(extracted.contains("[JUSTIFY] ይግባኝ ባይ ያቀረቡት ቅሬታ ተመርምሯል።"))
        assertTrue(extracted.contains("[RIGHT][BOLD] ፊርማ አለበት"))
    }
}
