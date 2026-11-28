package dev.caraalink.home

import java.util.Calendar
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.tan
import kotlin.math.floor
import kotlin.math.sqrt

enum class Prayer(val ar: String, val fr: String) {
    FAJR("الفجر", "Fajr"),
    SUNRISE("الشروق", "Chourouk"),
    DHUHR("الظهر", "Dohr"),
    ASR("العصر", "Asr"),
    MAGHRIB("المغرب", "Maghreb"),
    ISHA("العشاء", "Icha"),
}

/** Next prayer (Chourouk is not a prayer) and how many minutes away it is. */
data class NextPrayer(val prayer: Prayer, val minutesAway: Int, val timeText: String)

/**
 * Offline prayer times: Fajr 18 deg, Isha 17 deg (Algerian method), standard Asr.
 * Sunrise and Maghrib account for the place's elevation (Batna is ~1000 m high,
 * which moves them by about 6 minutes). Checked against a real car screen:
 * Batna, 27 Nov 2026 -> 05:53 07:16 12:23 15:04 17:29 18:48.
 */
object PrayerCalc {
    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)
    private fun sinD(x: Double) = sin(rad(x))
    private fun cosD(x: Double) = cos(rad(x))
    private fun tanD(x: Double) = tan(rad(x))
    private fun fixAngle(a: Double) = ((a % 360.0) + 360.0) % 360.0
    private fun fixHour(h: Double) = ((h % 24.0) + 24.0) % 24.0

    private fun julian(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) { y -= 1; m += 12 }
        val a = y / 100
        val b = 2 - a + a / 4
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    /** Returns (declination in degrees, equation of time in hours). */
    private fun sun(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sinD(g) + 0.020 * sinD(2 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = fixHour(deg(atan2(cosD(e) * sinD(l), cosD(l))) / 15.0)
        return Pair(deg(asin(sinD(e) * sinD(l))), q / 15.0 - ra)
    }

    /** Times as local hours (e.g. 17.48 = 17:29), keyed by prayer. [tz] is the UTC offset in hours. */
    fun hours(
        year: Int, month: Int, day: Int,
        lat: Double, lng: Double, tz: Double,
        elevation: Double = 0.0, fajrAngle: Double = 18.0, ishaAngle: Double = 17.0,
    ): Map<Prayer, Double> {
        val jd = julian(year, month, day) - lng / (15.0 * 24.0)
        val (decl, eq) = sun(jd + 0.5)
        val noon = 12.0 + tz - lng / 15.0 - eq
        fun t(angle: Double): Double {
            val x = (-sinD(angle) - sinD(decl) * sinD(lat)) / (cosD(decl) * cosD(lat))
            return deg(acos(x.coerceIn(-1.0, 1.0))) / 15.0
        }
        val horizon = 0.833 + 0.0347 * sqrt(max(elevation, 0.0))
        val asrAngle = -deg(atan(1.0 / (1.0 + tanD(abs(lat - decl)))))
        return mapOf(
            Prayer.FAJR to noon - t(fajrAngle),
            Prayer.SUNRISE to noon - t(horizon),
            Prayer.DHUHR to noon,
            Prayer.ASR to noon + t(asrAngle),
            Prayer.MAGHRIB to noon + t(horizon),
            Prayer.ISHA to noon + t(ishaAngle),
        )
    }

    fun minutesOfDay(hours: Double): Int = Math.round(hours * 60.0).toInt()

    fun format(minutes: Int): String {
        val m = ((minutes % 1440) + 1440) % 1440
        return "%02d:%02d".format(m / 60, m % 60)
    }

    /** Today's times for the phone's time zone. */
    fun today(lat: Double, lng: Double, elevation: Double, now: Calendar = Calendar.getInstance()): Map<Prayer, Int> =
        forDay(now, lat, lng, elevation)

    private fun forDay(day: Calendar, lat: Double, lng: Double, elevation: Double): Map<Prayer, Int> {
        val tz = day.timeZone.getOffset(day.timeInMillis) / 3_600_000.0
        return hours(
            day.get(Calendar.YEAR), day.get(Calendar.MONTH) + 1, day.get(Calendar.DAY_OF_MONTH),
            lat, lng, tz, elevation,
        ).mapValues { minutesOfDay(it.value) }
    }

    fun next(lat: Double, lng: Double, elevation: Double, now: Calendar = Calendar.getInstance()): NextPrayer {
        val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val todayTimes = forDay(now, lat, lng, elevation)
        val order = listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA)
        for (p in order) {
            val m = todayTimes.getValue(p)
            if (m > nowMin) return NextPrayer(p, m - nowMin, format(m))
        }
        val tomorrow = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
        val fajr = forDay(tomorrow, lat, lng, elevation).getValue(Prayer.FAJR)
        return NextPrayer(Prayer.FAJR, 1440 - nowMin + fajr, format(fajr))
    }

    fun untilText(minutes: Int): String =
        if (minutes >= 60) "dans ${minutes / 60} h ${"%02d".format(minutes % 60)}" else "dans $minutes min"
}
