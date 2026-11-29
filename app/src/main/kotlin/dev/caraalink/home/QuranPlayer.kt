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
     * Resolve the reciter's current MP3Quran server first, then fall back to the
     * documented AlQuran Cloud CDN. The server catalogue is public and may change,
     * so it is resolved at playback time instead of relying on stale hard-coded URLs.
     */
    private fun resolveStreamUrl(reciterId: String, surah: QuranSurah): String {
        val keyword = when (reciterId) {
            "ar.alafasy" -> "alafasy"
            "ar.abdurrahmaansudais" -> "sudais"
            "ar.husary" -> "husary"
            "ar.minshawi" -> "minshawi"
            "ar.mahermuaiqly" -> "maher"
            "ar.shaatree" -> "shatri"
            else -> ""
        }
        if (keyword.isNotEmpty()) {
            runCatching {
                val connection = (URL("https://mp3quran.net/api/v3/reciters?language=eng").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 10000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "AA-Bridge-Quran/1.1")
                }
                try {
                    val body = connection.inputStream.bufferedReader().use { it.readText() }
                    val recitersArray = JSONObject(body).optJSONArray("reciters") ?: return@runCatching null
                    for (i in 0 until recitersArray.length()) {
                        val reciter = recitersArray.optJSONObject(i) ?: continue
                        if (!reciter.optString("name").lowercase().contains(keyword)) continue
                        val moshafs = reciter.optJSONArray("moshaf") ?: continue
                        for (j in 0 until moshafs.length()) {
                            val moshaf = moshafs.optJSONObject(j) ?: continue
                            val available = moshaf.optString("surah_list")
                            if (available.isNotBlank() && !available.split(',').any { it.trim() == surah.number.toString() }) continue
                            val server = moshaf.optString("server").trim()
                            if (server.startsWith("https://")) {
                                return@runCatching server.trimEnd('/') + "/" + "%03d".format(surah.number) + ".mp3"
                            }
                        }
                    }
                    null
                } finally {
                    connection.disconnect()
                }
            }.getOrNull()?.let { return it }
        }
        return "https://cdn.islamic.network/quran/audio-surah/128/$reciterId/${surah.number}.mp3"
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
