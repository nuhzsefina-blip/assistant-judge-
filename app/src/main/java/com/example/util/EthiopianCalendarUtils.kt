package com.example.util

import java.util.Calendar

/**
 * Accurate Gregorian-to-Ethiopian Calendar converter using Julian Day Number (JDN).
 * Ethiopian Calendar epoch in JDN is 1724221.
 */
object EthiopianCalendarUtils {

    private const val ETHIOPIC_EPOCH = 1723856

    private val ethiopianMonths = listOf(
        "መስከረም",
        "ጥቅምት",
        "ኅዳር",
        "ታኅሣሥ",
        "ጥር",
        "የካቲት",
        "መጋቢት",
        "ሚያዝያ",
        "ግንቦት",
        "ሰኔ",
        "ሐምሌ",
        "ነሐሴ",
        "ጳጉሜን"
    )

    data class EthDate(val year: Int, val month: Int, val day: Int) {
        val monthName: String get() = ethiopianMonths.getOrElse(month - 1) { "" }

        fun formatNumeric(): String {
            val d = day.toString().padStart(2, '0')
            val m = month.toString().padStart(2, '0')
            return "$d/$m/$year ዓ.ም"
        }

        fun formatLongAmharic(): String {
            return "$monthName $day ቀን $year ዓ.ም"
        }
    }

    fun todayEthiopian(): EthDate {
        val cal = Calendar.getInstance()
        return gregorianToEthiopian(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun todayFormatted(): String = todayEthiopian().formatNumeric()

    fun gregorianToEthiopian(year: Int, month: Int, day: Int): EthDate {
        val jdn = gregorianToJdn(year, month, day)
        val r = (jdn - ETHIOPIC_EPOCH) % 1461
        val n = (r % 365) + 365 * (r / 1460)

        val ethYear = 4 * ((jdn - ETHIOPIC_EPOCH) / 1461) + (r / 365) - (r / 1460)
        val ethMonth = (n / 30) + 1
        val ethDay = (n % 30) + 1
        return EthDate(year = ethYear, month = ethMonth, day = ethDay)
    }

    private fun gregorianToJdn(year: Int, month: Int, day: Int): Int {
        val a = (14 - month) / 12
        val y = year + 4800 - a
        val m = month + 12 * a - 3
        return day + ((153 * m + 2) / 5) + 365 * y + (y / 4) - (y / 100) + (y / 400) - 32045
    }
}
