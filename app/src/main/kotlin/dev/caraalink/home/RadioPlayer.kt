package dev.caraalink.home

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import org.json.JSONException
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class Station(val name: String, val url: String, val info: String = "", val fallbackUrl: String = "")

/**
 * Internet radio played by the phone with ExoPlayer: one player kept alive, a very small start
 * buffer (a station starts in about a second) and an instant switch between stations. Sound
 * reaches the car over the phone's Bluetooth, like the rest of the app's media.
 * Favorites are kept in preferences; "playlist" steps through the favorites only.
 * Call everything except [RadioDirectory.fetch] from the main thread.
 */
@OptIn(UnstableApi::class)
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
    private var player: ExoPlayer? = null
    private var appContext: Context? = null
    private var queue: List<Station> = emptyList()
    private var errorsInRow = 0
    private var fallbackTriedForCurrent = false

    private fun prefs(context: Context) = context.getSharedPreferences("radio", Context.MODE_PRIVATE)

    // ---- favorites (stored whole, so they work without the network) ----

    private fun favEntries(context: Context): List<Station> =
        prefs(context).getStringSet("fav2", emptySet())!!
            .mapNotNull { e ->
                val p = e.split("\t")
                if (p.size >= 2) Station(p[0], p[1], p.getOrElse(2) { "" }, p.getOrElse(3) { "" }) else null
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

    private fun ensurePlayer(app: Context): ExoPlayer {
        player?.let { return it }
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36")
            .setDefaultRequestProperties(mapOf("Accept" to "*/*", "Icy-MetaData" to "1", "Connection" to "keep-alive"))
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(12000)
            .setReadTimeoutMs(20000)
        // Low-bitrate and slower community streams need more initial data to start reliably.
        val load = DefaultLoadControl.Builder().setBufferDurationsMs(5000, 30000, 1500, 3000).build()
        val p = ExoPlayer.Builder(app)
            .setMediaSourceFactory(DefaultMediaSourceFactory(http))
            .setLoadControl(load)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_BUFFERING && current != null) {
                    status = if (playing) "Mise en mémoire…" else "Connexion…"
                }
                listener?.invoke()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
                if (isPlaying) {
                    status = "En lecture"
                    errorsInRow = 0
                }
                listener?.invoke()
            }

            override fun onPlayerError(error: PlaybackException) {
                onFailed()
            }
        })
        player = p
        return p
    }

    fun play(context: Context, s: Station, from: List<Station>, playlist: Boolean = false) {
        val app = context.applicationContext
        appContext = app
        val p = ensurePlayer(app)
        playlistMode = playlist
        queue = from
        current = s
        fallbackTriedForCurrent = false
        status = "Connexion…"
        playing = false
        p.setMediaItem(MediaItem.fromUri(s.url))
        p.prepare()
        p.playWhenReady = true
        listener?.invoke()
    }

    private fun onFailed() {
        val station = current
        val p = player
        // Try the broadcaster's original URL when the resolved endpoint fails.
        if (station != null && !fallbackTriedForCurrent &&
            station.fallbackUrl.startsWith("http") && station.fallbackUrl != station.url && p != null) {
            fallbackTriedForCurrent = true
            status = "Nouvel essai du flux…"
            playing = false
            listener?.invoke()
            p.setMediaItem(MediaItem.fromUri(station.fallbackUrl))
            p.prepare()
            p.playWhenReady = true
            return
        }
        playing = false
        status = "Flux indisponible"
        errorsInRow++
        p?.stop()
        listener?.invoke()
        val ctx = appContext ?: return
        val size = (if (playlistMode) favorites(ctx) else queue).size
        if (playlistMode && size > 1 && errorsInRow < size) main.postDelayed({ step(ctx, +1) }, 800)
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
        val p = player ?: return
        when {
            p.playbackState == Player.STATE_IDLE && current != null -> {
                status = "Connexion…"
                p.prepare()
                p.play()
            }
            p.playWhenReady -> { p.pause(); playing = false; status = "En pause" }
            else -> { p.play(); status = "En lecture" }
        }
        listener?.invoke()
    }

    fun stop() {
        player?.stop()
        player?.clearMediaItems()
        current = null
        playing = false
        status = ""
        listener?.invoke()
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
                    .putString("cache_$category", list.joinToString("\n") { "${it.name}\t${it.url}\t${it.info}\t${it.fallbackUrl}" })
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
            val url = o.optString("url_resolved").trim().ifBlank { o.optString("url").trim() }
            val fallbackUrl = o.optString("url").trim().takeIf { it.startsWith("http") && it != url } ?: ""
            if (name.isEmpty() || !url.startsWith("http") || !seen.add(name.lowercase())) continue
            val bitrate = o.optInt("bitrate", 0)
            val codec = o.optString("codec").trim()
            val info = listOf(codec, if (bitrate > 0) "$bitrate kbps" else "").filter { it.isNotEmpty() }.joinToString(" · ")
            out.add(Station(name, url, info, fallbackUrl))
        }
        out
    } catch (e: JSONException) {
        emptyList()
    }
}
