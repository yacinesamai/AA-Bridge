package dev.caraalink.home

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class QuranReciter(val id: String, val name: String)
data class QuranSurah(val number: Int, val arabic: String, val transliteration: String, val ayahs: Int)

/** Streams complete surah recordings; no audio files are downloaded or retained by AA-Bridge. */
@OptIn(UnstableApi::class)
object QuranPlayer {
    val reciters = listOf(
        QuranReciter("ar.alafasy", "Mishary Alafasy"),
        QuranReciter("ar.abdurrahmaansudais", "Abdulrahman Al-Sudais"),
        QuranReciter("ar.husary", "Mahmoud Khalil Al-Husary"),
        QuranReciter("ar.minshawi", "Mohamed Siddiq Al-Minshawi"),
        QuranReciter("ar.mahermuaiqly", "Maher Al-Muaiqly"),
        QuranReciter("ar.shaatree", "Abu Bakr Al-Shatri"),
    )
    val surahs = listOf(
        "الفاتحة|Al-Fatiha|7","البقرة|Al-Baqara|286","آل عمران|Al-Imran|200","النساء|An-Nisa|176",
        "المائدة|Al-Maida|120","الأنعام|Al-Anam|165","الأعراف|Al-Araf|206","الأنفال|Al-Anfal|75",
        "التوبة|At-Tawba|129","يونس|Yunus|109","هود|Hud|123","يوسف|Yusuf|111",
        "الرعد|Ar-Rad|43","إبراهيم|Ibrahim|52","الحجر|Al-Hijr|99","النحل|An-Nahl|128",
        "الإسراء|Al-Isra|111","الكهف|Al-Kahf|110","مريم|Maryam|98","طه|Ta-Ha|135",
        "الأنبياء|Al-Anbiya|112","الحج|Al-Hajj|78","المؤمنون|Al-Muminun|118","النور|An-Nur|64",
        "الفرقان|Al-Furqan|77","الشعراء|Ash-Shuara|227","النمل|An-Naml|93","القصص|Al-Qasas|88",
        "العنكبوت|Al-Ankabut|69","الروم|Ar-Rum|60","لقمان|Luqman|34","السجدة|As-Sajda|30",
        "الأحزاب|Al-Ahzab|73","سبأ|Saba|54","فاطر|Fatir|45","يس|Ya-Sin|83",
        "الصافات|As-Saffat|182","ص|Sad|88","الزمر|Az-Zumar|75","غافر|Ghafir|85",
        "فصلت|Fussilat|54","الشورى|Ash-Shura|53","الزخرف|Az-Zukhruf|89","الدخان|Ad-Dukhan|59",
        "الجاثية|Al-Jathiya|37","الأحقاف|Al-Ahqaf|35","محمد|Muhammad|38","الفتح|Al-Fath|29",
        "الحجرات|Al-Hujurat|18","ق|Qaf|45","الذاريات|Adh-Dhariyat|60","الطور|At-Tur|49",
        "النجم|An-Najm|62","القمر|Al-Qamar|55","الرحمن|Ar-Rahman|78","الواقعة|Al-Waqia|96",
        "الحديد|Al-Hadid|29","المجادلة|Al-Mujadila|22","الحشر|Al-Hashr|24","الممتحنة|Al-Mumtahana|13",
        "الصف|As-Saff|14","الجمعة|Al-Jumua|11","المنافقون|Al-Munafiqun|11","التغابن|At-Taghabun|18",
        "الطلاق|At-Talaq|12","التحريم|At-Tahrim|12","الملك|Al-Mulk|30","القلم|Al-Qalam|52",
        "الحاقة|Al-Haqqa|52","المعارج|Al-Maarij|44","نوح|Nuh|28","الجن|Al-Jinn|28",
        "المزمل|Al-Muzzammil|20","المدثر|Al-Muddaththir|56","القيامة|Al-Qiyama|40","الإنسان|Al-Insan|31",
        "المرسلات|Al-Mursalat|50","النبأ|An-Naba|40","النازعات|An-Naziat|46","عبس|Abasa|42",
        "التكوير|At-Takwir|29","الإنفطار|Al-Infitar|19","المطففين|Al-Mutaffifin|36","الإنشقاق|Al-Inshiqaq|25",
        "البروج|Al-Buruj|22","الطارق|At-Tariq|17","الأعلى|Al-Ala|19","الغاشية|Al-Ghashiya|26",
        "الفجر|Al-Fajr|30","البلد|Al-Balad|20","الشمس|Ash-Shams|15","الليل|Al-Layl|21",
        "الضحى|Ad-Duha|11","الشرح|Ash-Sharh|8","التين|At-Tin|8","العلق|Al-Alaq|19",
        "القدر|Al-Qadr|5","البينة|Al-Bayyina|8","الزلزلة|Az-Zalzala|8","العاديات|Al-Adiyat|11",
        "القارعة|Al-Qaria|11","التكاثر|At-Takathur|8","العصر|Al-Asr|3","الهمزة|Al-Humaza|9",
        "الفيل|Al-Fil|5","قريش|Quraysh|4","الماعون|Al-Maun|7","الكوثر|Al-Kawthar|3",
        "الكافرون|Al-Kafirun|6","النصر|An-Nasr|3","المسد|Al-Masad|5","الإخلاص|Al-Ikhlas|4",
        "الفلق|Al-Falaq|5","الناس|An-Nas|6"
    ).mapIndexed { index, value ->
        val parts = value.split("|")
        QuranSurah(index + 1, parts[0], parts[1], parts[2].toInt())
    }

    var listener: (() -> Unit)? = null
    var current: QuranSurah? = null
        private set
    var playing = false
        private set
    var status = ""
        private set
    private var player: ExoPlayer? = null
    private var selectedReciter = reciters.first().id
    private val main = Handler(Looper.getMainLooper())
    private var requestId = 0

    fun reciterName(id: String) = reciters.firstOrNull { it.id == id }?.name ?: reciters.first().name

    private fun ensurePlayer(context: Context): ExoPlayer {
        player?.let { return it }
        val http = DefaultHttpDataSource.Factory().setUserAgent("AA-Bridge-Quran/1.0")
            .setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(10000).setReadTimeoutMs(15000)
        val instance = ExoPlayer.Builder(context.applicationContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(http))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true).build()
        instance.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                status = when (state) {
                    Player.STATE_BUFFERING -> "Mise en mémoire tampon…"
                    Player.STATE_READY -> if (playing) "En lecture" else "Prêt"
                    Player.STATE_ENDED -> "Fin de la sourate"
                    else -> status
                }
                listener?.invoke()
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
                if (isPlaying) status = "En lecture"
                listener?.invoke()
            }
            override fun onPlayerError(error: PlaybackException) {
                playing = false
                status = "Flux indisponible · réessayez ou vérifiez Internet (${error.errorCodeName})"
                listener?.invoke()
            }
        })
        player = instance
        return instance
    }

    /**
     * Resolve a real recording from MP3Quran's live catalogue. Validate the resulting
     * URL with a one-byte ranged request before handing it to ExoPlayer; this avoids
     * presenting HTTP 404/403 responses as an audio player failure.
     */
    private fun canOpenAudio(url: String): Boolean = runCatching {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 7000
            readTimeout = 7000
            requestMethod = "GET"
            setRequestProperty("Range", "bytes=0-0")
            setRequestProperty("User-Agent", "AA-Bridge-Quran/1.2")
            instanceFollowRedirects = true
        }
        try {
            val code = connection.responseCode
            code in 200..299
        } finally {
            connection.disconnect()
        }
    }.getOrDefault(false)

    private fun resolveStreamUrl(reciterId: String, surah: QuranSurah): String? {
        val keywords = when (reciterId) {
            "ar.alafasy" -> listOf("alafasy", "mishary")
            "ar.abdurrahmaansudais" -> listOf("sudais", "abdul rahman", "abdurrahman")
            "ar.husary" -> listOf("husary", "husari")
            "ar.minshawi" -> listOf("minshawi", "menshawi")
            "ar.mahermuaiqly" -> listOf("maher", "muaiqly", "muaiqli")
            "ar.shaatree" -> listOf("shatri", "shaatree")
            else -> emptyList()
        }

        for (language in listOf("eng", "ara")) {
            val catalogUrl = "https://mp3quran.net/api/v3/reciters?language=$language"
            val candidates = runCatching {
                val connection = (URL(catalogUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 10000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "AA-Bridge-Quran/1.2")
                }
                try {
                    if (connection.responseCode !in 200..299) return@runCatching emptyList<String>()
                    val recitersArray = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                        .optJSONArray("reciters") ?: return@runCatching emptyList<String>()
                    val result = ArrayList<String>()
                    for (i in 0 until recitersArray.length()) {
                        val reciter = recitersArray.optJSONObject(i) ?: continue
                        val name = reciter.optString("name").lowercase()
                        if (keywords.none { name.contains(it) }) continue
                        val moshafs = reciter.optJSONArray("moshaf") ?: continue
                        for (j in 0 until moshafs.length()) {
                            val moshaf = moshafs.optJSONObject(j) ?: continue
                            val available = moshaf.optString("surah_list")
                            if (available.isNotBlank() &&
                                !available.split(',').any { it.trim().trimStart('0').ifEmpty { "0" }.toIntOrNull() == surah.number }) continue
                            val server = moshaf.optString("server").trim().trimEnd('/')
                            if (server.startsWith("https://") || server.startsWith("http://")) {
                                result.add("$server/%03d.mp3".format(surah.number))
                            }
                        }
                    }
                    result
                } finally {
                    connection.disconnect()
                }
            }.getOrDefault(emptyList())
            for (candidate in candidates) if (canOpenAudio(candidate)) return candidate
        }

        // Last-resort CDN candidates; not every reciter is published for every surah.
        val cdnCandidates = listOf(
            "https://cdn.islamic.network/quran/audio-surah/128/$reciterId/${surah.number}.mp3",
            "https://cdn.islamic.network/quran/audio-surah/64/$reciterId/${surah.number}.mp3",
        )
        return cdnCandidates.firstOrNull { canOpenAudio(it) }
    }

    fun play(context: Context, surah: QuranSurah, reciterId: String) {
        val reciter = reciters.firstOrNull { it.id == reciterId } ?: reciters.first()
        selectedReciter = reciter.id
        current = surah
        status = "Recherche du flux audio…"
        playing = false
        val request = ++requestId
        listener?.invoke()
        Thread {
            val url = resolveStreamUrl(reciter.id, surah)
            main.post {
                if (request != requestId) return@post
                if (url == null) {
                    playing = false
                    status = "Audio indisponible pour cette sourate avec ce récitant"
                    listener?.invoke()
                    return@post
                }
                val p = ensurePlayer(context)
                p.setMediaItem(MediaItem.fromUri(url))
                p.prepare()
                p.playWhenReady = true
                listener?.invoke()
            }
        }.start()
    }

    fun togglePause() {
        val p = player ?: return
        if (p.playbackState == Player.STATE_IDLE && current != null) { p.prepare(); p.play() }
        else if (p.isPlaying || p.playWhenReady) p.pause() else p.play()
        listener?.invoke()
    }

    fun next(context: Context) {
        val index = current?.number ?: 0
        val next = surahs.getOrNull(index) ?: return
        play(context, next, selectedReciter)
    }

    fun previous(context: Context) {
        val index = (current?.number ?: 2) - 2
        val previous = surahs.getOrNull(index.coerceAtLeast(0)) ?: return
        play(context, previous, selectedReciter)
    }

    fun stop() {
        requestId++
        player?.stop()
        player?.clearMediaItems()
        current = null
        playing = false
        status = ""
        listener?.invoke()
    }
}
