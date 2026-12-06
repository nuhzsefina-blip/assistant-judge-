package com.example.util

import java.util.Calendar

object EthiopianCalendarHelper {
    private val AMHARIC_MONTHS = listOf(
        "መስከረም", "ጥቅምት", "ኅዳር", "ታኅሣሥ", "ጥር", "የካቲት",
        "መጋቢት", "ሚያዝያ", "ግንቦት", "ሰኔ", "ሐምሌ", "ነሐሴ", "ጳጉሜን"
    )

    fun todayFormatted(): String {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val (etYear, etMonth, etDay) = gregorianToEthiopian(year, month, day)
        val monthName = AMHARIC_MONTHS.getOrElse(etMonth - 1) { "" }
        return "$monthName $etDay ቀን $etYear ዓ.ም."
    }

    fun todayNumeric(): String {
        val cal = Calendar.getInstance()
        val (etYear, etMonth, etDay) = gregorianToEthiopian(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
        return "%02d/%02d/%04d ዓ.ም.".format(etDay, etMonth, etYear)
    }

    private fun gregorianToEthiopian(gYear: Int, gMonth: Int, gDay: Int): Triple<Int, Int, Int> {
        val a = (14 - gMonth) / 12
        val y = gYear + 4800 - a
        val m = gMonth + 12 * a - 3
        val jdn = gDay + (153 * m + 2) / 5 + 365 * y + y / 4 - y / 100 + y / 400 - 32045

        val ethiopianEpoch = 1723856
        val r = (jdn - ethiopianEpoch) % 1461
        val n = (r % 365) + 365 * (r / 1460)
        val etYear = 4 * ((jdn - ethiopianEpoch) / 1461) + r / 365 - r / 1460
        val etMonth = (n / 30) + 1
        val etDay = (n % 30) + 1
        return Triple(etYear, etMonth, etDay)
    }
}
