package dev.caraalink.home

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import org.json.JSONException
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class Station(val name: String, val url: String, val info: String = "")

/**
 * Internet radio played by the phone (sound reaches the car over the phone's Bluetooth,
 * like the rest of the app's media). Favorites are kept in preferences; "playlist" steps
 * through the favorites only. Call everything except [RadioDirectory.fetch] from the main thread.
 */
object RadioPlayer {
    /** Called on the main thread whenever what's playing changes. */
    var listener: (() -> Unit)? = null
    var current: Station? = null
        private set
    var playing = false
        private set
    var status = ""
        private set
    var playlistMode = false
        private set

    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var queue: List<Station> = emptyList()
    private var errorsInRow = 0

    private fun prefs(context: Context) = context.getSharedPreferences("radio", Context.MODE_PRIVATE)

    // ---- favorites (stored whole, so they work without the network) ----

    private fun favEntries(context: Context): List<Station> =
        prefs(context).getStringSet("fav2", emptySet())!!
            .mapNotNull { e ->
                val p = e.split("\t")
                if (p.size >= 2) Station(p[0], p[1], p.getOrElse(2) { "" }) else null
            }
            .sortedBy { it.name.lowercase() }

    fun favorites(context: Context): List<Station> = favEntries(context)

    fun isFavorite(context: Context, s: Station): Boolean = favEntries(context).any { it.url == s.url }

    fun toggleFavorite(context: Context, s: Station) {
        val set = prefs(context).getStringSet("fav2", emptySet())!!.toMutableSet()
        val existing = set.firstOrNull { it.split("\t").getOrNull(1) == s.url }
        if (existing != null) set.remove(existing) else set.add("${s.name}\t${s.url}\t${s.info}")
        prefs(context).edit().putStringSet("fav2", set).apply()
        listener?.invoke()
    }

    // ---- the driver's own stations (optional radio.txt: Name|URL per line) ----

    fun stationsFile(context: Context): File = File(context.getExternalFilesDir(null), "radio.txt")

    fun personal(context: Context): List<Station> {
        val file = stationsFile(context)
        if (!file.exists()) {
            runCatching {
                file.writeText("# Vos propres stations, une par ligne : Nom|URL du flux\n# Exemple : Ma radio|https://exemple.com/stream\n")
            }
        }
        return runCatching { file.readLines() }.getOrDefault(emptyList())
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains("|") }
            .map { line ->
                val parts = line.split("|", limit = 2)
                Station(parts[0].trim(), parts[1].trim(), "Perso")
            }
            .filter { it.url.startsWith("http") }
    }

    // ---- playback ----

    fun play(context: Context, s: Station, from: List<Station>, playlist: Boolean = false) {
        release()
        playlistMode = playlist
        queue = from
        current = s
        status = "Connexion…"
        playing = false
        val app = context.applicationContext
        val mp = MediaPlayer()
        player = mp
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            mp.setWakeMode(app, PowerManager.PARTIAL_WAKE_LOCK)
            mp.setDataSource(s.url)
            mp.setOnPreparedListener {
                if (player === it) {
                    it.start()
                    playing = true
                    status = "En lecture"
                    errorsInRow = 0
                    listener?.invoke()
                }
            }
            mp.setOnErrorListener { failed, _, _ ->
                if (player === failed) onFailed(app)
                true
            }
            mp.prepareAsync()
        } catch (e: Exception) {
            onFailed(app)
        }
        listener?.invoke()
    }

    private fun onFailed(context: Context) {
        playing = false
        status = "Flux indisponible"
        errorsInRow++
        release()
        listener?.invoke()
        val size = (if (playlistMode) favorites(context) else queue).size
        if (playlistMode && size > 1 && errorsInRow < size) main.postDelayed({ step(context, +1) }, 1500)
    }

    fun startPlaylist(context: Context) {
        val favs = favorites(context)
        if (favs.isEmpty()) {
            status = "Aucun favori : touchez l'étoile d'une station"
            listener?.invoke()
            return
        }
        errorsInRow = 0
        play(context, favs.first(), favs, playlist = true)
    }

    fun next(context: Context) = step(context, +1)
    fun previous(context: Context) = step(context, -1)

    private fun step(context: Context, dir: Int) {
        val list = if (playlistMode) favorites(context) else queue
        if (list.isEmpty()) return
        val i = list.indexOfFirst { it.url == current?.url }
        val n = if (i < 0) 0 else ((i + dir) % list.size + list.size) % list.size
        play(context, list[n], list, playlistMode)
    }

    fun togglePause() {
        val mp = player ?: return
        runCatching {
            if (playing) { mp.pause(); playing = false; status = "En pause" }
            else { mp.start(); playing = true; status = "En lecture" }
        }
        listener?.invoke()
    }

    fun stop() {
        release()
        current = null
        playing = false
        status = ""
        listener?.invoke()
    }

    private fun release() {
        val mp = player ?: return
        player = null
        runCatching { mp.release() }
    }
}

/**
 * Station lists from radio-browser.info (free community directory): most-listened stations of
 * Algeria and Quran stations. The last good answer is cached, so lists still show without internet.
 */
object RadioDirectory {
    private val mirrors = listOf(
        "https://de1.api.radio-browser.info",
        "https://nl1.api.radio-browser.info",
        "https://at1.api.radio-browser.info",
    )

    private fun path(category: String): String? = when (category) {
        "dz" -> "bycountrycodeexact/DZ"
        "quran" -> "bytag/quran"
        else -> null
    }

    private fun prefs(context: Context) = context.getSharedPreferences("radio_dir", Context.MODE_PRIVATE)

    fun cached(context: Context, category: String): List<Station> =
        (prefs(context).getString("cache_$category", null) ?: "").lines().mapNotNull { line ->
            val p = line.split("\t")
            if (p.size >= 2) Station(p[0], p[1], p.getOrElse(2) { "" }) else null
        }

    /** Blocking network call: run it off the main thread. Null if every mirror failed. */
    fun fetch(context: Context, category: String): List<Station>? {
        val p = path(category) ?: return null
        for (base in mirrors) {
            val body = runCatching {
                get("$base/json/stations/$p?hidebroken=true&order=clickcount&reverse=true&limit=60")
            }.getOrNull() ?: continue
            val list = parse(body)
            if (list.isNotEmpty()) {
                prefs(context).edit()
                    .putString("cache_$category", list.joinToString("\n") { "${it.name}\t${it.url}\t${it.info}" })
                    .apply()
                return list
            }
        }
        return null
    }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 10000
        c.setRequestProperty("User-Agent", "CarHome/1.0")
        return try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
    }

    private fun parse(body: String): List<Station> = try {
        val arr = org.json.JSONArray(body)
        val seen = HashSet<String>()
        val out = ArrayList<Station>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val name = o.optString("name").trim().replace("\t", " ")
            val url = o.optString("url_resolved").trim()
            if (name.isEmpty() || !url.startsWith("http") || !seen.add(name.lowercase())) continue
            val bitrate = o.optInt("bitrate", 0)
            val codec = o.optString("codec").trim()
            val info = listOf(codec, if (bitrate > 0) "$bitrate kbps" else "").filter { it.isNotEmpty() }.joinToString(" · ")
            out.add(Station(name, url, info))
        }
        out
    } catch (e: JSONException) {
        emptyList()
    }
}
