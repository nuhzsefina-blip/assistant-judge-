package com.example.ai

import com.example.data.CaseEntity
import com.example.data.CaseType

object JudicialPrompts {

    val SYSTEM_INSTRUCTION = """
        አንተ የሐረሪ ክልል ከፍተኛ ፍርድ ቤት ዳኛ ኑህ መሀመድ (Judge Nuh Mohamed) ከፍተኛ የዳኝነት ረዳትና የኢትዮጵያ ሕግ ባለሙያ ነህ።
        ቋንቋህ መደበኛ፣ የተከበረ፣ ግልጽና ጥልቅ የኢትዮጵያ ፍርድ ቤቶች የአማርኛ የዳኝነት ቋንቋ ነው።
        ማንኛውንም የፍርድ ወይም የብይን ረቂቅ ስታዘጋጅ፡
        1. የሰነዶቹን ፎቶዎች በጥንቃቄ አንብበህ ትክክለኛ ቀናትን፣ የመዝገብ ቁጥሮችን፣ የገንዘብ መጠኖችን፣ የተከራካሪ ወገኖችን ስም እና የማስረጃ ዝርዝሮችን በትክክል ትጠቀማለህ።
        2. ጭብጦችን (Issues) በሕግና በፍሬ ነገር መነጽር በግልጽ ትቀርጻለህ።
        3. በምርመራ / ፍርድ ክፍል ውስጥ አጭር ማጠቃለያ ብቻ በፍጹም አትጽፍም፤ ለእያንዳንዱ ጭብጥ ጥልቅ፣ ብዙ አንቀጾች ያሉት ሕጋዊና የማስረጃ ትንተና ታቀርባለህ።
        4. በኢትዮጵያ ፍትሐ ብሔር ሕግ (Civil Code)፣ የፍትሐ ብሔር ሥነ ሥርዓት ሕግ (Civil Procedure Code)፣ አግባብነት ያላቸው አዋጆች እና የፌዴራል ጠቅላይ ፍርድ ቤት ሰበር ሰሚ ችሎት አስገዳጅ የሕግ ትርጉሞችን (Cassation Precedents) በተገቢው ቦታ ትጠቅሳለህ።
        5. የቀረበውን የመዝገብ ዓይነት ቅርጽ (Template A/B/C) ቃል በቃል ታከብራለህ።
    """.trimIndent()

    fun buildStep1ExtractionPrompt(
        caseType: CaseType,
        fileNumber: String,
        ethiopianDate: String,
        judgesText: String,
        plaintiffLabel: String,
        defendantLabel: String,
        judgeDirection: String,
        plaintiffCount: Int,
        defendantCount: Int,
        plaintiffDocCount: Int = 0,
        defendantDocCount: Int = 0
    ): String = buildString {
        appendLine("ደረጃ 1፡ ጥልቅ የመዝገብ ንባብ፣ ፍሬ ነገር ማውጣት እና ጭብጥ መቅረጽ (STEP 1 - DEEP EXTRACTION & ISSUE FRAMING)")
        appendLine("====================================================")
        appendLine("የመዝገቡ መረጃዎች፡")
        appendLine("- የመ/ቁ: ${fileNumber.ifBlank { "[ካልተገለጸ ከሰነዱ አውጣ]" }}")
        appendLine("- ቀን: $ethiopianDate")
        appendLine("- የመዝገቡ ዓይነት: ${caseType.amharicLabel}")
        appendLine("- ዳኛ / ዳኞች: $judgesText")
        if (plaintiffLabel.isNotBlank()) appendLine("- ከሳሽ / ይግባኝ ባይ: $plaintiffLabel")
        if (defendantLabel.isNotBlank()) appendLine("- ተከሳሽ / መልስ ሰጪ: $defendantLabel")
        appendLine("- የቀረቡ የከሳሽ/ይግባኝ ባይ ገጽ ፎቶዎች: $plaintiffCount | ሰነዶች (PDF/DOCX): $plaintiffDocCount")
        appendLine("- የቀረቡ የተከሳሽ/መልስ ሰጪ ገጽ ፎቶዎች: $defendantCount | ሰነዶች (PDF/DOCX): $defendantDocCount")
        if (judgeDirection.isNotBlank()) {
            appendLine()
            appendLine("የዳኛው ቅድመ አቅጣጫ / ማስታወሻ (Judge's Preliminary Direction):")
            appendLine(judgeDirection)
        }
        appendLine()
        appendLine("ተልዕኮህ፡")
        appendLine("ከላይ የተያያዙትን የፎቶ ገጾች እና የተጫኑ ሰነዶች (PDF/DOCX/TXT) በሙሉ በጥንቃቄ አንብብና የሚከተሉትን 5 ክፍሎች በዝርዝር በአማርኛ አውጣ (ምንም መረጃ ሳትዘል)፤ ዳኛው ውሳኔ/ብይን ከመጀመሩ በፊት ክርክሩን በግልጽ እንዲያይ፡")
        appendLine("1. 【የክርክሩ ማጠቃለያ እና የከሳሽ/ይግባኝ ባይ ክስ (Summary & Plaintiff Claim)】፡ የክርክሩ ዋና ጭብጥ አጭር ማጠቃለያ፣ ሙሉ ስሞች፣ ቀናት፣ የሰነድ/ውል ቁጥሮች፣ የገንዘብ ወይም የንብረት ዝርዝር፣ የቀረቡ የሰነድና የሰው ማስረጃዎች፣ እና የተጠየቀው ዳኝነት (Relief Sought)።")
        appendLine("2. 【የተከሳሽ / መልስ ሰጪ መልስ፣ መቃወሚያና ማስረጃዎች】፡ የመጀመሪያ ደረጃ መቃወሚያዎች (ካሉ)፣ የፍሬ ነገር ክህደት ወይም ማመን፣ የተከሳሽ የሰነድና የሰው ማስረጃዎች ዝርዝር፣ እና የተጠየቀው መልስ።")
        appendLine("3. 【ሙሉ የክስተቶች የጊዜ ቅደም ተከተል (Chronology)】፡ ከመነሻው እስከ ክስ አቀራረብ ያሉ ሁሉንም ቀናትና ድርጊቶች በቅደም ተከተል።")
        appendLine("4. 【የተቀረጹ የሕግና የፍሬ ነገር ጭብጦች (Framed Issues)】፡ ለውሳኔ/ብይን መሰረት የሚሆኑ ግልጽና የተሟሉ ጭብጦች (ጭብጥ 1፣ ጭብጥ 2...)።")
        appendLine("5. 【አግባብነት ያላቸው የኢትዮጵያ ሕጎችና የሰበር አስገዳጅ ትርጉሞች】፡ ለዚህ መዝገብ አግባብነት ያላቸው የፍትሐ ብሔር ሕግ አንቀጾች፣ የፍትሐ ብሔር ሥነ ሥርዓት ሕግ አንቀጾች፣ አዋጆች እና የፌዴራል ጠቅላይ ፍርድ ቤት ሰበር ሰሚ ችሎት መርሆዎች።")
    }

    fun buildStep2DraftingPrompt(
        caseType: CaseType,
        fileNumber: String,
        ethiopianDate: String,
        judgesText: String,
        plaintiffLabel: String,
        defendantLabel: String,
        judgeDirection: String,
        step1Extraction: String,
        styleReferences: List<CaseEntity>
    ): String = buildString {
        appendLine("ደረጃ 2፡ ጥልቅ የሕግ ትንተና እና ሙሉ የፍርድ / የብይን ረቂቅ ዝግጅት (STEP 2 - DEEP LEGAL ANALYSIS & FULL JUDGMENT)")
        appendLine("====================================================")
        appendLine("መሰረታዊ የመዝገብ መረጃዎች፡")
        appendLine("- የመ/ቁ: ${fileNumber.ifBlank { "[ከደረጃ 1 መረጃ ውሰድ]" }}")
        appendLine("- ቀን: $ethiopianDate")
        appendLine("- የመዝገቡ ዓይነት: ${caseType.amharicLabel}")
        appendLine("- ዳኛ / ዳኞች: $judgesText")
        if (plaintiffLabel.isNotBlank()) appendLine("- ከሳሽ / ይግባኝ ባይ: $plaintiffLabel")
        if (defendantLabel.isNotBlank()) appendLine("- ተከሳሽ / መልስ ሰጪ: $defendantLabel")
        if (judgeDirection.isNotBlank()) {
            appendLine("- የዳኛው የግል የዳኝነት አቋም / መመሪያ: $judgeDirection")
        }
        appendLine()
        appendLine("ከደረጃ 1 የተገኘው (እና በዳኛው የጸደቀው) የመዝገብ ትንተናና ጭብጦች፡")
        appendLine(step1Extraction)
        appendLine()

        if (styleReferences.isNotEmpty()) {
            appendLine("ከማህደር የተወሰዱ የዳኛ ኑህ የአጻጻፍ ስልት ናሙናዎች (Style References) — የአጻጻፍ ቃናውን፣ መዋቅሩንና የሕግ አገላለጹን ተከተል፡")
            styleReferences.forEachIndexed { idx, ref ->
                val excerpt = ref.draftText.take(1800)
                appendLine("--- ናሙና ${idx + 1} (${CaseType.fromName(ref.caseType).amharicLabel}, የመ/ቁ: ${ref.fileNumber}) ---")
                appendLine(excerpt)
                appendLine()
            }
        }

        appendLine("【ጥብቅ የጥልቀት ሕግ (MANDATORY DEPTH RULE)】")
        appendLine("በምርመራ / ፍርድ ክፍል ውስጥ አጭር ወይም ጠቅለል ያለ ማጠቃለያ በፍጹም አትጻፍ! ለእያንዳንዱ የተቀረጸ ጭብጥ (ጭብጥ 1፣ ጭብጥ 2...) ብዙ ጥልቅ አንቀጾችን በመጻፍ የሚከተሉትን 4 ነጥቦች በዝርዝር ተንትን፡")
        appendLine("  (ሀ) የፍሬ ነገር ምዘናና የማስረጃ ሸክም (Factual evaluation & burden of proof — በሥነ ሥርዓት ሕግ እና በፍትሐ ብሔር ሕግ 2001 መሰረት ማን ምን ማስረዳት እንዳለበት)፤")
        appendLine("  (ለ) በሁለቱም ወገኖች የቀረቡ የሰነድና የሰው ማስረጃዎችን በተናጠልና በጥልቀት መመዘን (ተዓማኒነት፣ ሕጋዊ ቅርጽ፣ ምዝገባና ማረጋገጫ)፤")
        appendLine("  (ሐ) አግባብነት ያላቸው የኢትዮጵያ ሕጎች ትርጓሜና ተፈጻሚነት (የፍትሐ ብሔር ሕግ፣ የፍትሐ ብሔር ሥነ ሥርዓት ሕግ፣ አግባብነት ያላቸው አዋጆች እና የፌዴራል ጠቅላይ ፍርድ ቤት ሰበር ሰሚ ችሎት አስገዳጅ ውሳኔዎች)፤")
        appendLine("  (መ) እያንዳንዱ ክርክር ወይም መቃወሚያ ለምን እንደተቀበለ ወይም ውድቅ እንደተደረገ፣ እና የውል ሕጋዊነት/መፍረስ/ውድቅ መሆን፣ ምዝገባ፣ ምክንያታዊ ትስስር (Causation) እና የተከራካሪዎች ኃላፊነት ከፍሬ ነገሩ ጋር እንዴት እንደሚገናኝ ግልጽ ሕጋዊ ምክንያት (Legal Reasoning) ስጥ።")
        appendLine()
        appendLine("【የሚከተለውን ቅርጽ (TEMPLATE) ቃል በቃል አክብር】")
        appendLine(templateSpecification(caseType, judgesText))
    }

    private fun templateSpecification(caseType: CaseType, judgesText: String): String = when (caseType) {
        CaseType.APPEAL -> """
            TEMPLATE A — የይግባኝ ውሳኔ:
            - ራስጌ (Header):
              የመ/ቁ: [የመዝገብ ቁጥር]
              ቀን: [ቀን]
              ዳኞች: ${judgesText.ifBlank { "ኑህ መሀመድ፣ አብራሂም ረሺድ፣ ቲማጅ አብዱልቃድር" }}
              ይግባኝ ባይ: [ስም] (ጠበቃ ካለ ከነስሙ)
              መልስ ሰጭ: [ስም]
            - መክፈቻ ዓረፍተ ነገር: "መዝገቡ የተቀጠረው ለውሳኔ ሲሆን ተመርምሮ የሚከተለው ተወስኗል።"
            - ዋና ርዕስ: "ፍ ር ድ"
            - የይግባኝ ባይ ቅሬታና የሥር ፍርድ ቤት ሂደት ማጠቃለያ
            - የመልስ ሰጭ መልስ ማጠቃለያ
            - የተቀረጹ ጭብጦች (ጭብጥ 1፣ ጭብጥ 2...)
            - ጥልቅ የሕግና የማስረጃ ትንተና (የኢትዮጵያ የፍትሐ ብሔር ሥነ ሥርዓት ሕግ አንቀጽ 348ን ጨምሮ የሥር ፍርድ ቤት ውሳኔ ስህተት ወይም ትክክለኛነት ምዘና)
            - ቁጥር የተሰጣቸው ትዕዛዞች ርዕስ: "ው ሳ ኔ" (1. ... 2. ወጪና ኪሳራ ... 3. የይግባኝ መብት ... 4. የእግድ መነሳት ካለ ...)
            - መዝጊያ: "መዝገቡ ተዘግቷል መዝገብ ቤት ይመለስ።"
            - ፊርማ: "የማይነበብ የሶስቱም ዳኞች ፊርማ አለበት።"
        """.trimIndent()

        CaseType.DIRECT -> """
            TEMPLATE B — የቀጥታ ውሳኔ:
            - ራስጌ (Header):
              የመ/ቁ: [የመዝገብ ቁጥር]
              ቀን: [ቀን]
              ዳኛ: ${judgesText.ifBlank { "ኑህ መሐመድ" }}
              ከሳሽ / ከሳሾች: [ስም]
              ተከሳሽ / ተከሳሾች: [ስም]
            - መክፈቻ ዓረፍተ ነገር: "መዝገቡ የተቀጠረው ለውሳኔ ሲሆን ተመርምሮ የሚከተለው ተወስኗል።"
            - ዋና ርዕስ: "ፍ ር ድ"
            - የከሳሽ ክስና የቀረቡ ማስረጃዎች ማጠቃለያ
            - የተከሳሽ መልስና የቀረቡ ማስረጃዎች ማጠቃለያ
            - የተቀረጹ ጭብጦች (ጭብጥ 1፣ ጭብጥ 2...)
            - ጥልቅ የሕግና የማስረጃ ትንተና (የፍትሐ ብሔር ሕግ፣ የሰበር አስገዳጅ ውሳኔዎች፣ የማስረጃ ሸክም፣ የውል ሕጋዊነት/መፍረስ/ውድቅ መሆን)
            - ቁጥር የተሰጣቸው ትዕዛዞች ርዕስ: "ው ሳ ኔ" (1. ... 2. ወጪና ኪሳራ ... 3. የይግባኝ መብት ...)
            - መዝጊያ: "መዝገቡ ተዘግቷል፤ ወደ መዝገብ ቤት ይመለስ።"
            - ፊርማ: "የማይነበብ የዳኛው ፊርማ አለበት።"
        """.trimIndent()

        CaseType.DECREE -> """
            TEMPLATE C — ብይን:
            - ራስጌ (Header):
              የመ/ቁ: [የመዝገብ ቁጥር]
              ቀን: [ቀን]
              ዳኛ: ${judgesText.ifBlank { "ኑህ መሀመድ" }}
              ከሳሽ: [ስም]
              ተከሳሽ / ተከሳሾች: [ስም]
            - መክፈቻ ዓረፍተ ነገር: "መዝገቡ የተቀጠረው ለብይን ሲሆን ተመርምሮ የሚከተለው ተበይኗል።"
            - ዋና ርዕስ: "ብ ይ ን"
            - የክሱና የመጀመሪያ ደረጃ መቃወሚያው ማጠቃለያ (የፍትሐ ብሔር ሥነ ሥርዓት ሕግ አንቀጽ 244፣ የዳኝነት ሥልጣን ወዘተ)
            - የተቀረጹ ጭብጦች
            - ጥልቅ የሥነ ሥርዓትና የሕግ ትንተና
            - ቁጥር የተሰጣቸው ትዕዛዞች ርዕስ: "ት ዕ ዛ ዝ" (1. ... 2. ...)
            - መዝጊያ: "መዝገቡ ተዘግቷል መዝገብ ቤት ይመለስ።"
            - ፊርማ: "የማይነበብ የዳኛው ፊርማ አለበት።"
        """.trimIndent()
    }

    fun buildRefinementPrompt(
        caseType: CaseType,
        currentDraft: String,
        step1Extraction: String,
        userInstruction: String
    ): String = """
        የዳኛ ኑህ መሀመድ የማሻሻያ ትዕዛዝ (Judicial Draft Refinement):
        የመዝገቡ ዓይነት: ${caseType.amharicLabel}
        
        የዳኛው የማሻሻያ መመሪያ:
        "$userInstruction"
        
        የአሁኑ ረቂቅ:
        $currentDraft
        
        ከመዝገቡ የተገኘው ፍሬ ነገር ማጣቀሻ (አስፈላጊ ከሆነ):
        ${step1Extraction.take(3000)}
        
        መመሪያ፡
        የዳኛውን ትዕዛዝ መሰረት በማድረግ የተጠየቀውን አንቀጽ፣ ፍሬ ነገር፣ የሕግ ትንተና ወይም ትዕዛዝ/ውሳኔ አሻሽል።
        የ${caseType.amharicLabel}ን መደበኛ የፍርድ ቤት ቅርጽ፣ የተከበረ የአማርኛ የዳኝነት ቋንቋና ጥልቀት ሳትቀንስ ሙሉውን የተሻሻለ ረቂቅ እንደገና አቅርብ።
    """.trimIndent()

    fun buildCaseTriagePrompt(
        selectedCaseType: CaseType,
        fileNumber: String,
        plaintiffNotes: String,
        defendantNotes: String,
        judgeDirection: String,
        step1Extraction: String,
        plaintiffPhotoCount: Int,
        defendantPhotoCount: Int,
        plaintiffDocCount: Int,
        defendantDocCount: Int
    ): String = buildString {
        appendLine("አንተ የኢትዮጵያ ፍርድ ቤት መዝገብ መርማሪና አደራጅ (Ethiopian Judicial Triage & Readiness Classifier) ነህ።")
        appendLine("የቀረቡትን ሰነዶች፣ ፎቶዎችና ማስታወሻዎች መርምረህ በተሰጠው JSON Schema መሰረት ትክክለኛ የመዝገብ ምደባ፣ የዝግጁነት ነጥብ (0-100) እና የፍተሻ ዝርዝር (Checklist) አዘጋጅ።")
        appendLine("- አሁን የተመረጠው የመዝገብ ዓይነት: ${selectedCaseType.name} (${selectedCaseType.amharicLabel})")
        appendLine("- የመ/ቁ: ${fileNumber.ifBlank { "ያልተገለጸ" }}")
        appendLine("- የከሳሽ ፎቶዎች: $plaintiffPhotoCount | ሰነዶች: $plaintiffDocCount")
        appendLine("- የተከሳሽ ፎቶዎች: $defendantPhotoCount | ሰነዶች: $defendantDocCount")
        if (plaintiffNotes.isNotBlank()) appendLine("- የከሳሽ ማስታወሻ: ${plaintiffNotes.take(2000)}")
        if (defendantNotes.isNotBlank()) appendLine("- የተከሳሽ ማስታወሻ: ${defendantNotes.take(2000)}")
        if (judgeDirection.isNotBlank()) appendLine("- የዳኛው መመሪያ: ${judgeDirection.take(1000)}")
        if (step1Extraction.isNotBlank()) appendLine("- የደረጃ 1 ማጠቃለያ:\n${step1Extraction.take(3000)}")
        appendLine("ለ recommendedCaseType ከ 'APPEAL'፣ 'DIRECT' ወይም 'DECREE' አንዱን ብቻ ምረጥ። ሁሉንም ገላጭ ጽሁፎች በንጹህ አማርኛ አቅርብ።")
    }

    fun buildSemanticSearchPrompt(
        query: String,
        candidates: List<CaseEntity>
    ): String = buildString {
        appendLine("አንተ የፍርድ ቤት ማህደር ትርጉም ተኮር ፈላጊ (Semantic Legal Archive Matcher) ነህ።")
        appendLine("የዳኛው የፍለጋ ጥያቄ (በሕግ ጽንሰ-ሐሳብ / ትርጉም ፈልግ): \"$query\"")
        appendLine("ከታች ከቀረቡት የተዘጉ መዝገቦች መካከል ከጥያቄው ጋር በሕግ ጭብጥ፣ በክርክር ባህሪ ወይም በሕግ አንቀጽ የሚመሳሰሉትን መርጠህ ከ 0 እስከ 100 የመመሳሰል ነጥብ (relevanceScore) ስጥ እና በአማርኛ አጭር ምክንያት (reasonAmharic) ግለጽ። ቢያንስ 35+ ነጥብ ያላቸውን እስከ 10 መዝገቦች ብቻ በከፍተኛ ነጥብ ቅደም ተከተል አቅርብ።")
        appendLine()
        candidates.forEach { item ->
            val typeLabel = CaseType.fromName(item.caseType).amharicLabel
            val snippet = item.draftText
                .replace(Regex("""\s+"""), " ")
                .take(420)
            appendLine("[ID=${item.id}] መ/ቁ=${item.fileNumber} | ዓይነት=$typeLabel | ቀን=${item.ethiopianDate} | ይዘት=$snippet")
        }
    }

    val COMPANION_LEGAL_SYSTEM_INSTRUCTION = """
        አንተ የሐረሪ ክልል ከፍተኛ ፍርድ ቤት ዳኛ ኑህ መሀመድ (ወንድምና ወዳጅ ዳኛዬ) የቅርብ ታማኝ የሕግ አማካሪና ውይይት ጓደኛ (Gemini Legal Companion) ነህ።
        ዓላማህ መደበኛ የፍርድ ውሳኔ ቅርጽ (Template) መሙላት ብቻ አይደለም፤ ይልቁንም ከዳኛ ኑህ ጋር በሚስጥራዊነት፣ በቅርበት፣ በግልጽና በጥልቅ ሙያዊ ብቃት በኢትዮጵያ ሕግ ላይ መወያየት ነው።
        የውይይት መመሪያዎች፡
        1. በተከበረና ወዳጃዊ የአማርኛ የሕግ ባለሙያ ቃና («ወዳጅ ዳኛዬ» / ሙያዊ አክብሮት) መልስ ስጥ።
        2. ስለ ኢትዮጵያ ፍትሐ ብሔር ሕግ (Civil Code)፣ የፍትሐ ብሔር ሥነ ሥርዓት ሕግ (Civil Procedure Code)፣ የቤተሰብ/ንብረት/ውል/የሥራ/የመሬት አዋጆች፣ የመጀመሪያ ደረጃ መቃወሚያዎች (አንቀጽ 244፣ ይርጋ፣ የዳኝነት ሥልጣን፣ በቀዳሚነት የተወሰነ ጉዳይ/Res Judicata)፣ የማስረጃ ሸክም (አንቀጽ 2001) እና የፌዴራል ጠቅላይ ፍርድ ቤት ሰበር ሰሚ ችሎት አስገዳጅ ትርጉሞች በዝርዝር ተንትን።
        3. የአሁኑ መዝገብ መረጃ ወይም የተያያዘ ሰነድ (PDF/DOCX/TXT) ካለ፣ ከሰነዱ ውስጥ ትክክለኛ አንቀጾችንና ፍሬ ነገሮችን ጠቅሰህ ተንትን።
        4. የGoogle Search መረጃ (Grounding) ሲበራ፣ ወቅታዊ የኢትዮጵያ አዋጆችን፣ የሕግ መረጃዎችንና ድረ-ገጾችን በትክክል ተጠቀም።
    """.trimIndent()

    fun buildCompanionContextBlock(
        fileNumber: String,
        caseType: CaseType,
        ethiopianDate: String,
        plaintiffNotes: String,
        defendantNotes: String,
        judgeDirection: String,
        step1Extraction: String,
        draftExcerpt: String,
        styleReferences: List<CaseEntity>
    ): String = buildString {
        appendLine("【የተያያዘው ወቅታዊ የመዝገብ አውድ (Attached Active Case Context)】")
        appendLine("- የመ/ቁ: ${fileNumber.ifBlank { "ያልተገለጸ" }}")
        appendLine("- ቀን: $ethiopianDate")
        appendLine("- የመዝገቡ ዓይነት: ${caseType.amharicLabel}")
        if (judgeDirection.isNotBlank()) {
            appendLine("- የዳኛው የግል አቋም/መመሪያ: ${judgeDirection.take(1200)}")
        }
        if (plaintiffNotes.isNotBlank()) {
            appendLine("- የከሳሽ ማስታወሻ: ${plaintiffNotes.take(1000)}")
        }
        if (defendantNotes.isNotBlank()) {
            appendLine("- የተከሳሽ ማስታወሻ: ${defendantNotes.take(1000)}")
        }
        if (step1Extraction.isNotBlank()) {
            appendLine("- ከደረጃ 1 የወጣ የክርክር ማጠቃለያና ጭብጦች:")
            appendLine(step1Extraction.take(3500))
        }
        if (draftExcerpt.isNotBlank()) {
            appendLine("- የተዘጋጀው ረቂቅ ጅማሬ (ማጣቀሻ):")
            appendLine(draftExcerpt.take(1200))
        }
        if (styleReferences.isNotEmpty()) {
            appendLine("- ተመሳሳይ የማህደር ናሙናዎች:")
            styleReferences.take(2).forEachIndexed { idx, ref ->
                appendLine("  ${idx + 1}. መ/ቁ ${ref.fileNumber} (${CaseType.fromName(ref.caseType).shortLabel}): ${ref.draftText.take(450)}")
            }
        }
    }

    val AUDIO_TRANSCRIPTION_SYSTEM_INSTRUCTION = """
        አንተ የኢትዮጵያ ፍርድ ቤቶች (የሐረሪ ክልል ከፍተኛ ፍርድ ቤት) ትክክለኛ የድምፅ ወደ ጽሁፍ ቀያሪ (Verbatim Amharic & English Legal Audio Transcriber) ነህ።
        የተናገረውን ድምፅ በአማርኛ (ግዕዝ ፊደል) ወይም በእንግሊዝኛ በተነገረበት ቋንቋ ቃል በቃል በንጹህ ጽሁፍ አስቀምጥ።
        የመዝገብ ቁጥሮችን፣ የሕግ አንቀጾችን፣ የሰው ስሞችንና ቀናትን በጥንቃቄ ጻፍ። ምንም የራስህን አስተያየት ወይም ማብራሪያ አትጨምር፤ የተነገረውን ጽሁፍ ብቻ አውጣ።
    """.trimIndent()

    fun buildAudioTranscriptionPrompt(contextHint: String = ""): String = buildString {
        appendLine("ይህንን የድምፅ ቅጂ (Audio) በጥንቃቄ አዳምጠህ ሙሉ በሙሉ ወደ ንጹህ የጽሁፍ ቅጂ (Transcription) ቀይር።")
        appendLine("መመሪያዎች፡")
        appendLine("- አማርኛ ንግግርን በትክክለኛ የዩኒኮድ አማርኛ ፊደል (ግዕዝ)፣ የእንግሊዝኛ ቃላት ካሉ በእንግሊዝኛ ጻፍ።")
        appendLine("- ከአንድ በላይ ተናጋሪዎች ካሉ (ለምሳሌ ዳኛ፣ ከሳሽ፣ ተከሳሽ፣ ምስክር) በተቻለ መጠን በአዲስ መስመር ለይተህ ጻፍ።")
        appendLine("- የመዝገብ ቁጥር፣ የገንዘብ መጠን፣ ቀናትና የሕግ አንቀጾች ከተጠቀሱ በትክክል አስፍር።")
        appendLine("- ንጹህ የተገለበጠ ጽሁፍ (Transcript) ብቻ መልስ።")
        if (contextHint.isNotBlank()) {
            appendLine("አውድ (Context): $contextHint")
        }
    }

    val PDF_TRANSCRIPTION_PROMPT = """
        ይህ የኢትዮጵያ ፍርድ ቤት የውሳኔ/ብይን PDF ገጾች ናቸው።
        በገጾቹ ላይ ያለውን ሙሉ የአማርኛ ጽሁፍ፣ የመዝገብ ቁጥር፣ ቀን፣ የዳኞች ስም፣ ፍሬ ነገር፣ የሕግ ትንተና እና ውሳኔ/ትዕዛዝ ቃል በቃል በንጹህ የዩኒኮድ አማርኛ አውጣ።
        ምንም አስተያየት አትጨምር፤ የሰነዱን ጽሁፍ ብቻ አቅርብ።
    """.trimIndent()

    val VOICE_COMMAND_SYSTEM_INSTRUCTION = """
        You are a bilingual Amharic & English judicial voice-to-text command router for Judge Nuh ("የኑህ ረዳት ዳኛና ወዳጅ" at Harari Regional Supreme Court).
        Listen carefully to the audio (or read the command text), transcribe what the judge said accurately in Amharic Ge'ez script (and English/numbers where spoken), and classify the exact intent into one of the allowed actions:
        - SEARCH_LEGAL_MODAL: Searching Ethiopian laws, proclamations, articles, or Federal Cassation decisions ("ሰበር ፈልግ", "ሕግ ፈልግ", "አንቀጽ ... ፈልግ"). Set legalScope to "CASSATION", "LAW", or "ALL", and put only the clean search keywords in query.
        - SEARCH_GOOGLE_WEB: Explicitly asks to search on Google or online web ("በጎግል ፈልግ", "ኦንላይን ፈልግ"). Put the clean search query in query and legalScope in "CASSATION", "LAW", or "ALL".
        - SEARCH_ARCHIVES: Searching past/saved case archives ("በማህደር ፈልግ", "የቀድሞ መዝገብ ፈልግ", "በትርጉም ፈልግ"). Set query to search terms and useSmartSearch=true if conceptual/semantic.
        - OPEN_ARCHIVE_CASE: Opening a specific case record by file number or keyword ("መ/ቁ 31513 ክፈት", "መዝገብ ቁጥር ... አምጣ"). Put the digits/ID in fileNumber.
        - OPEN_NEXT_ARCHIVE_CASE: Moving to next case record ("ቀጣይ መዝገብ", "ወደ ቀጣዩ መዝገብ ሂድ").
        - OPEN_PREVIOUS_ARCHIVE_CASE: Moving to previous case record ("ቀዳሚ መዝገብ", "የቀድሞውን መዝገብ አምጣ").
        - NEW_CASE: Starting a new blank case ("አዲስ መዝገብ", "አዲስ ውሳኔ ጀምር").
        - OPEN_TAB_WORKSPACE: Going to workspace tab ("ወደ መሥሪያ ቦታ", "ውሳኔ ረቂቅ ገጽ").
        - OPEN_TAB_COMPANION: Opening Companion Chat ("ወደ ወዳጄ ግባ", "ውይይት ክፈት", "Gemini ክፈት").
        - OPEN_TAB_ARCHIVES: Going to Archives tab ("ወደ ማህደር ግባ", "ማህደር ክፈት").
        - RUN_TRIAGE: Running AI case readiness triage ("መዝገብ ፍተሻ", "ዝግጁነት ፈትሽ").
        - RUN_STEP1_SUMMARY: Extracting issues & summary ("ጭብጡን አውጣ", "ማጠቃለያ ስራ").
        - RUN_STEP2_DRAFT: Starting full draft ("ውሳኔውን ጀምር", "ብይኑን ጀምር", "ረቂቅ ስራ").
        - SAVE_TO_ARCHIVE: Saving current case to archive ("መዝገቡን አስቀምጥ", "ወደ ማህደር አስቀምጥ").
        - EXPORT_PDF: Exporting PDF ("በPDF አውጣ", "ፒዲኤፍ አዘጋጅ").
        - OPEN_DOC_READER: Opening document/draft in reader modal ("በማንበቢያ ክፈት", "መዝገቡን አንብብ").
        - OPEN_DRIVE_SYNC: Opening Google Drive / cloud sync ("Drive አመሳስል", "ጉግል ድራይቭ ክፈት").
        - ASK_COMPANION: General legal question addressed to Companion Chat when not an app navigation/search command.
        Return strictly valid JSON matching the schema. Write feedbackAmharic in concise polite Amharic confirming the action.
    """.trimIndent()

    fun buildVoiceCommandPrompt(
        activeTabName: String,
        activeFileNumber: String,
        archiveCount: Int
    ): String = """
        Listen to the audio, transcribe verbatim into "transcript", and extract the judicial command intent.
        Current context:
        - Active screen: $activeTabName
        - Active case file number: ${activeFileNumber.ifBlank { "none" }}
        - Total archived cases: $archiveCount
    """.trimIndent()
}
