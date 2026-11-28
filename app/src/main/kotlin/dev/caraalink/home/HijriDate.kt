package dev.caraalink.home

import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

/** Hijri date in French, e.g. "17 Joumada ath-thania 1448 H" (Umm al-Qura calendar). */
object HijriDate {
    private val months = arrayOf(
        "Mouharram", "Safar", "Rabii al-awwal", "Rabii ath-thani", "Joumada al-oula", "Joumada ath-thania",
        "Rajab", "Chaabane", "Ramadan", "Chawwal", "Dhou al-qiada", "Dhou al-hijja",
    )

    /** [offsetDays] lets you shift by one day when the local moon sighting differs. */
    fun format(date: LocalDate = LocalDate.now(), offsetDays: Long = 0): String {
        val h = HijrahDate.from(date.plusDays(offsetDays))
        return "${h.get(ChronoField.DAY_OF_MONTH)} ${months[h.get(ChronoField.MONTH_OF_YEAR) - 1]} ${h.get(ChronoField.YEAR)} H"
    }
}
