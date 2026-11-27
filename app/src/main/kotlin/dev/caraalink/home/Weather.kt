package dev.caraalink.home

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

data class Weather(
    val temp: Int, val feels: Int, val code: Int,
    val max: Int, val min: Int, val windKmh: Int, val humidity: Int,
    val elevation: Double,
)

/** Current weather from Open-Meteo (free, no key). Runs on the caller's thread: call it off the main thread. */
object WeatherApi {
    fun fetch(lat: Double, lng: Double): Weather? = runCatching {
        val url = URL(
            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lng" +
                "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m" +
                "&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1",
        )
        val c = url.openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        val body = try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
        val j = JSONObject(body)
        val cur = j.getJSONObject("current")
        val daily = j.getJSONObject("daily")
        Weather(
            temp = cur.getDouble("temperature_2m").roundToInt(),
            feels = cur.getDouble("apparent_temperature").roundToInt(),
            code = cur.getInt("weather_code"),
            max = daily.getJSONArray("temperature_2m_max").getDouble(0).roundToInt(),
            min = daily.getJSONArray("temperature_2m_min").getDouble(0).roundToInt(),
            windKmh = cur.getDouble("wind_speed_10m").roundToInt(),
            humidity = cur.getInt("relative_humidity_2m"),
            elevation = j.optDouble("elevation", 0.0),
        )
    }.getOrNull()

    /** French label and an icon kind for a WMO weather code. */
    fun describe(code: Int): Pair<String, WeatherKind> = when (code) {
        0 -> "Dégagé" to WeatherKind.CLEAR
        1 -> "Plutôt dégagé" to WeatherKind.PARTLY
        2 -> "Partiellement nuageux" to WeatherKind.PARTLY
        3 -> "Nuageux" to WeatherKind.CLOUDY
        45, 48 -> "Brouillard" to WeatherKind.FOG
        in 51..57 -> "Bruine" to WeatherKind.RAIN
        in 61..67 -> "Pluie" to WeatherKind.RAIN
        in 71..77 -> "Neige" to WeatherKind.SNOW
        in 80..82 -> "Averses" to WeatherKind.RAIN
        85, 86 -> "Averses de neige" to WeatherKind.SNOW
        in 95..99 -> "Orage" to WeatherKind.STORM
        else -> "—" to WeatherKind.CLOUDY
    }
}

enum class WeatherKind { CLEAR, PARTLY, CLOUDY, FOG, RAIN, SNOW, STORM }
