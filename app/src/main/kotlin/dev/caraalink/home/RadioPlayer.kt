package dev.caraalink.home

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import java.io.File

/**
 * Internet radio played by the phone (sound reaches the car over the phone's Bluetooth,
 * like the rest of the app's media). Stations come from a text file, one per line: Name|URL.
 * Favorites are kept in preferences; "playlist" steps through the favorites only.
 * Call everything from the main thread.
 */
object RadioPlayer {
    data class Station(val name: String, val url: String)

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
    private var errorsInRow = 0

    fun stationsFile(context: Context): File = File(context.getExternalFilesDir(null), "radio.txt")

    fun stations(context: Context): List<Station> {
        val file = stationsFile(context)
        if (!file.exists()) {
            runCatching {
                file.writeText("# Une station par ligne : Nom|URL du flux\n# Exemple : Ma radio|https://exemple.com/stream\n")
            }
        }
        return runCatching { file.readLines() }.getOrDefault(emptyList())
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains("|") }
            .map { line ->
                val parts = line.split("|", limit = 2)
                Station(parts[0].trim(), parts[1].trim())
            }
            .filter { it.url.startsWith("http") }
    }

    private fun prefs(context: Context) = context.getSharedPreferences("radio", Context.MODE_PRIVATE)

    fun isFavorite(context: Context, s: Station): Boolean =
        prefs(context).getStringSet("fav", emptySet())!!.contains(s.url)

    fun toggleFavorite(context: Context, s: Station) {
        val set = prefs(context).getStringSet("fav", emptySet())!!.toMutableSet()
        if (!set.add(s.url)) set.remove(s.url)
        prefs(context).edit().putStringSet("fav", set).apply()
        listener?.invoke()
    }

    fun favorites(context: Context): List<Station> = stations(context).filter { isFavorite(context, it) }

    fun play(context: Context, s: Station, playlist: Boolean = false) {
        release()
        playlistMode = playlist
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
        val size = (if (playlistMode) favorites(context) else stations(context)).size
        if (playlistMode && size > 1 && errorsInRow < size) main.postDelayed({ step(context, +1) }, 1500)
    }

    fun startPlaylist(context: Context) {
        val favs = favorites(context)
        if (favs.isEmpty()) {
            status = "Aucun favori : touchez ☆ à côté d'une station"
            listener?.invoke()
            return
        }
        errorsInRow = 0
        play(context, favs.first(), playlist = true)
    }

    fun next(context: Context) = step(context, +1)
    fun previous(context: Context) = step(context, -1)

    private fun step(context: Context, dir: Int) {
        val list = if (playlistMode) favorites(context) else stations(context)
        if (list.isEmpty()) return
        val i = list.indexOfFirst { it.url == current?.url }
        val n = if (i < 0) 0 else ((i + dir) % list.size + list.size) % list.size
        play(context, list[n], playlistMode)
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
