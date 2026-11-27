package dev.caraalink.home

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.BatteryManager
import java.util.Locale

/** Phone position (from its own location), city name, weather and battery for the car home screen. */
class HomeRepository(private val context: Context) {
    data class Place(val lat: Double, val lng: Double, val elevation: Double, val city: String?)

    @Volatile var place: Place? = null
        private set
    @Volatile var weather: Weather? = null
        private set

    private val prefs = context.getSharedPreferences("car_home", Context.MODE_PRIVATE)

    init {
        val lat = prefs.getString("lat", null)?.toDoubleOrNull()
        val lng = prefs.getString("lng", null)?.toDoubleOrNull()
        if (lat != null && lng != null) {
            place = Place(lat, lng, prefs.getString("elev", null)?.toDoubleOrNull() ?: 0.0, prefs.getString("city", null))
        }
    }

    /** Blocking: location, geocoding and weather. Call from a background thread. */
    fun refresh() {
        val old = place
        val loc = lastLocation()
        var next = old
        if (loc != null) {
            val moved = old == null || distanceM(old.lat, old.lng, loc.latitude, loc.longitude) > 5000f
            val city = if (moved || old?.city == null) cityName(loc.latitude, loc.longitude) ?: old?.city else old?.city
            val elevation = old?.elevation ?: if (loc.hasAltitude()) loc.altitude else 0.0
            next = Place(loc.latitude, loc.longitude, elevation, city)
        }
        if (next == null) return
        val w = WeatherApi.fetch(next.lat, next.lng)
        if (w != null) {
            weather = w
            next = next.copy(elevation = w.elevation)
        }
        place = next
        prefs.edit()
            .putString("lat", next.lat.toString()).putString("lng", next.lng.toString())
            .putString("elev", next.elevation.toString()).putString("city", next.city)
            .apply()
    }

    fun batteryPercent(): Int {
        val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        return if (level < 0 || scale <= 0) -1 else level * 100 / scale
    }

    private fun distanceM(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
        val out = FloatArray(1)
        Location.distanceBetween(lat1, lng1, lat2, lng2, out)
        return out[0]
    }

    @SuppressLint("MissingPermission")
    private fun lastLocation(): Location? {
        val fine = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        return lm.getProviders(true)
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    @Suppress("DEPRECATION")
    private fun cityName(lat: Double, lng: Double): String? = runCatching {
        if (!Geocoder.isPresent()) return null
        val a = Geocoder(context, Locale.FRENCH).getFromLocation(lat, lng, 1)?.firstOrNull() ?: return null
        a.locality ?: a.subAdminArea ?: a.adminArea
    }.getOrNull()
}
