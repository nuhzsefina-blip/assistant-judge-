package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Database(
    entities = [ArchivedCaseEntity::class, PendingSyncTaskEntity::class],
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun archiveDao(): ArchiveDao
    abstract fun pendingSyncDao(): PendingSyncDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null
        private val seedMutex = Mutex()

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "harari_high_court.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .addCallback(object : RoomDatabase.Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            CoroutineScope(Dispatchers.IO).launch {
                                INSTANCE?.let { database ->
                                    ensureStarterDataSeeded(database.archiveDao())
                                }
                            }
                        }
                    })
                    .build()
                    .also { instance ->
                        INSTANCE = instance
                        CoroutineScope(Dispatchers.IO).launch {
                            ensureStarterDataSeeded(instance.archiveDao())
                        }
                    }
            }
        }

        private suspend fun ensureStarterDataSeeded(dao: ArchiveDao) {
            seedMutex.withLock {
                try {
                    if (dao.getCount() == 0) {
                        populateStarterData(dao)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        private suspend fun populateStarterData(dao: ArchiveDao) {
            val sampleCases = listOf(
                ArchivedCaseEntity(
                    caseNumber = "31513",
                    caseDateEth = "12/03/2017 ዓ.ም",
                    judges = "አብራሂም ረሺድ፣ ኑህ መሀመድ፣ ቲማጅ አብዱልቃድር",
                    title = "የይግባኝ ውሳኔ ናሙና (መ/ቁ 31513)",
                    category = "የይግባኝ ውሳኔ",
                    isStyleReference = true,
                    qualityReward = QualityReward.EXCELLENT.code,
                    judgmentText = """
                        የመ/ቁ:- 31513
                        ቀን:- 12/03/2017 ዓ.ም
                        ዳኞች:- አብራሂም ረሺድ፣ ኑህ መሀመድ፣ ቲማጅ አብዱልቃድር
                        ይግባኝ ባይ፦ አቶ ከድር አህመድ
                        መልስ ሰጭ:- ወ/ሮ ዘይነባ ኡስማን
                        መዝገቡ የተቀጠረው ለውሳኔ ሲሆን ተመርምሮ የሚከተለው ተወስኗል።

                        ፍ ር ድ

                        ለዚህ ውሳኔ ምክንያት የሆነው ይግባኝ ባይ በቀን 05/02/2017 ዓ.ም ባቀረቡት የይግባኝ አቤቱታ አማካኝነት ሲሆን ይዘቱም በአጭሩ የስር ፍርድ ቤት የቀረበውን የሰነድ ማስረጃ በአግባቡ ሳይመዝን ውሳኔ መስጠቱ የህግ ስህተት ነው በማለት ይግባኝ አቅርበዋል።

                        መልስ ሰጪ የይግባኝ አቤቱታው ደርሷቸው በቀን 18/02/2017 ዓ.ም መልስ የሰጡ ሲሆን ይዘቱም በአጭሩ የስር ፍርድ ቤት ውሳኔ ህግንና ማስረጃን የተከተለ በመሆኑ ሊጸና ይገባል በማለት ተከራክረዋል።

                        የግራ ቀኙ የይግባኝ መከራከሪያዎች አጠር ባለ መልኩ ከላይ የሰፈረው ሲሆን፣ ፍርድ ቤቱም የቀረቡለትን መከራከሪያዎች ከህጉ ጋር በማገናዘብ 1. የስር ፍርድ ቤት ውሳኔ ሊጸና ወይስ ሊሻር ይገባል? የሚለውን ጭብጥ በመያዝ እንደሚከተለው መርምረናል።

                        ወደ ያዝነው ጭብጥ ስንመለስ የስር ፍርድ ቤት በማስረጃ ምዘና ሂደት የፍትሐብሔር ሕግ ቁጥር 1731 እና አስገዳጅ የሰበር ውሳኔዎችን ከግምት ውስጥ በማስገባት የደረሰበት ድምዳሜ ትክክለኛ ነው። ከዚህ አንፃር ይግባኝ ባይ ያቀረቡት ቅሬታ መሰረት የለውም። በመሆኑም የሚከተለውን ወስነናል።

                        ው ሳ ኔ
                        1. የስር ፍርድ ቤት የሰጠው ውሳኔ በፍ/ሥ/ሥ ሕግ አንቀፅ 348(2) መሰረት ፀንቷል።
                        2. ግራ ቀኙ በዚህ ፍ/ቤት ላወጡት ወጪ የየራሳቸውን ይቻሉ ብለናል።
                        3. በውሳኔው ቅር የተሰኘ ይግባኝ መብት ነው።
                        4. በዚህ ችሎት የተሰጠ እግድ ካለ ተነስቷል።
                        5. መዝገቡ ተዘግቷል መዝገብ ቤት ይመለስ።

                        የማይነበብ የሶስቱም ዳኞች ፊርማ አለበት።
                    """.trimIndent(),
                    dateCreated = "2026-09-20 10:30"
                ),
                ArchivedCaseEntity(
                    caseNumber = "0412/17",
                    caseDateEth = "20/02/2017 ዓ.ም",
                    judges = "ኑህ መሀመድ",
                    title = "የውል ማፍረስ እና የኪሳራ ካሳ ክስ (የቀጥታ ውሳኔ ናሙና)",
                    category = "የቀጥታ ውሳኔ",
                    isStyleReference = true,
                    qualityReward = QualityReward.EXCELLENT.code,
                    judgmentText = """
                        የመ/ቁ፣ 0412/17
                        ቀን፣ 20/02/2017 ዓ.ም
                        ዳኛ፦ ኑህ መሐመድ
                        ከሳሾች፤ አቶ ተስፋዬ በቀለ
                        ተከሳሾች፤ ወ/ሮ አሚና ሁሴን
                        መዝገቡ የተቀጠረው ለውሳኔ ሲሆን ተመርምሮ የሚከተለው ተወስኗል።

                        ፍ ር ድ

                        ለዚህ ውሳኔ ምክንያት የሆነው ከሳሽ በቀን 10/01/2017 ዓ.ም ባቀረቡት ክስ አማካኝነት ሲሆን ይዘቱም በአጭሩ ተከሳሽ በገቡት የቤት ሽያጭ ውል መሰረት የተከፈለውን ብር 1,200,000 ባለመመለሳቸውና ውሉን በማፍረሳቸው እንዲከፈላቸው ዳኝነት ጠይቀዋል። በማስረጃ ዝርዝር መግለጫም የውል ሰነድና የባንክ ደረሰኝ አቅርበዋል።

                        ተከሳሾች ክሱ እንዲደርሳቸው ተደርጎ መልስ የሰጡ ሲሆን ውሉ በዋጋ ግሽበት ምክንያት መፈጸም አለመቻሉን በመግለጽ ተከራክረዋል።

                        የግራ ቀኙ መከራከሪያዎች እና ማስረጃዎች አጠር ባለመልኩ ከላይ የሰፈረው ሲሆን ፍርድ ቤቱ 1. ተከሳሽ ውሉን አፍርሰዋል ወይስ አላፈረሱም? 2. የተከፈለው ገንዘብና ካሳ ሊከፈል ይገባል ወይ? የሚሉትን ጭብጦች በመያዝ እንደሚከተለው መርምሯል።

                        ወደ ያዝነው ጉዳይ ስንመለስ በፍትሐብሔር ሕግ ቁጥር 1731 መሠረት በሕግ አግባብ የተደረገ ውል በተዋዋዮች መካከል እንደ ሕግ ይቆጠራል። የፌዴራል ሰበር ሰሚ ችሎት አስገዳጅ የሕግ ትርጓሜ ቅጽ 9 መ/ቁ 42932 የውል ግዴታን ያላከበረ ወገን የማስረዳት ሸክምና የካሳ ኃላፊነት እንዳለበት አስቀምጧል። ወደ ሌላኛው ጭብጥ ስንመጣ ከሳሽ ገንዘቡን መክፈላቸው በሰነድ በመረጋገጡ በርትዕም ጭምር ሊመለስላቸው ይገባል በማለት የሚከተለውን ወስነናል።

                        ው ሳ ኔ
                        1. ተከሳሽ የተቀበሉትን ብር 1,200,000 ለከሳሽ እንዲከፍሉ ተወስኗል።
                        2. የዳኝነት ወጪና ኪሳራ ተከሳሽ ለከሳሽ እንዲከፍሉ ተወስኗል።
                        3. መዝገቡ ተዘግቷል፤ ወደ መዝገብ ቤት ይመለስ።

                        የማይነበብ የዳኛው ፊርማ አለበት።
                    """.trimIndent(),
                    dateCreated = "2026-10-02 14:15"
                ),
                ArchivedCaseEntity(
                    caseNumber = "0189/17",
                    caseDateEth = "05/03/2017 ዓ.ም",
                    judges = "ኑህ መሀመድ",
                    title = "የመጀመሪያ ደረጃ የዳኝነት ሥልጣን መቃወሚያ (ብይን ናሙና)",
                    category = "ብይን",
                    isStyleReference = true,
                    qualityReward = QualityReward.EXCELLENT.code,
                    judgmentText = """
                        የመ/ቁ፦ 0189/17
                        ቀን፦ 05/03/2017 ዓ.ም
                        ዳኛ፦ ኑህ መሀመድ
                        ከሳሽ፤ አህመድ ኢብራሂም
                        ተከሳሾች፤ ፋጡማ አሊ
                        መዝገቡ የተቀጠረው ለብይን ሲሆን ተመርምሮ የሚከተለው ተበይኗል።

                        ብ ይ ን

                        ለዚህ ብይን ምክንያት የሆነው ከሳሽ በቀን 14/02/2017 ዓ.ም ባቀረቡት ክስ፤ ሲሆን ይዘቱም በአጭሩ የውርስ ንብረት ክፍፍል እንዲደረግላቸው የጠየቁበት ነው።

                        ተከሳሾች ክሱ እንዲደርሳቸው ተደርጎ መልስ የሰጡ ሲሆን የመጀመሪያ ደረጃ መቃወሚያ አቅርበዋል፤ ይዘቱም በፍ/ሥ/ሥ ሕግ አንቀፅ 244(2) መሰረት ፍርድ ቤቱ የዳኝነት ሥልጣን የለውም የሚል ነው።

                        የግራ ቀኙ የመጀመሪያ ደረጃ መቃወሚያ መከራከሪያዎች አጠር ባለመልኩ ከላይ የሰፈረው ሲሆን፣ ፍርድ ቤቱ የግራ ቀኙን ክስና የመጀመሪያ ደረጃ መቃወሚያ መርምሮ የሚከተለውን ጭብጥ ይዟል፤ 1. ፍርድ ቤቱ በዚህ ጉዳይ ላይ የዳኝነት ሥልጣን አለው ወይ? 2. የክሶች አለመጣጣም ወይም የዳኝነት ክፍያ ጉድለት አለ ወይ? የሚሉትን ጭብጦች በመያዝ እንደሚከተለው መርምረናል።

                        የመጀመሪያውን ጭብጥ በተመለከተ በፍ/ሥ/ሥ ሕግ አንቀፅ 244 እና አግባብነት ባላቸው አዋጆች መሠረት የንብረቱ ግምት በከፍተኛ ፍርድ ቤት ሥልጣን ስር የሚወድቅ ነው። ወደ ሁለተኛው ጭብጥ ስንመለስ የክሶች አለመጣጣም አልተገኘም በማለት ተበይኗል።

                        ት ዕ ዛ ዝ
                        1. የተከሳሽ የመጀመሪያ ደረጃ መቃወሚያ በፍ/ሥ/ሥ ሕግ አንቀፅ 244(2) መሠረት ውድቅ ተደርጓል።
                        2. ክርክሩ በፍሬ ነገር እንዲቀጥል ታዟል።
                        3. በብይኑ ላይ ይግባኝ መብት የተጠበቀ ነው።
                        4. መዝገቡ ተዘግቷል መዝገብ ቤት ይመለስ።

                        የማይነበብ የዳኛው ፊርማ አለበት።
                    """.trimIndent(),
                    dateCreated = "2026-10-12 09:45"
                )
            )
            dao.insertCases(sampleCases)
        }
    }
}
