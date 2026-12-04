package dev.caraalink.video

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Presentation
import android.content.Context
import android.content.Intent
import android.Manifest
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.media.MediaMetadata
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.provider.MediaStore
import android.net.Uri
import android.database.Cursor
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Display
import android.view.KeyEvent
import android.view.Gravity
import android.view.MotionEvent
import android.widget.PopupMenu
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import dev.caraalink.home.Adhkar
import dev.caraalink.home.AppLauncher
import dev.caraalink.home.CallController
import dev.caraalink.home.QuranPlayer
import dev.caraalink.home.CarDataPermissionActivity
import dev.caraalink.home.CallHistory
import dev.caraalink.home.CallEntry
import dev.caraalink.home.Contact
import dev.caraalink.home.HijriDate
import dev.caraalink.home.HomeRepository
import dev.caraalink.home.PhoneBook
import dev.caraalink.home.PhonePermissionActivity
import dev.caraalink.home.Prayer
import dev.caraalink.home.PrayerCalc
import dev.caraalink.home.RadioDirectory
import dev.caraalink.home.RadioPlayer
import dev.caraalink.home.Station
import dev.caraalink.home.WeatherApi
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private data class AgendaEvent(val title: String, val start: Long, val location: String)

private class AnalogClockView(context: Context, private val accent: Int) : View(context) {
    private val p=Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(canvas:Canvas){
        val s=minOf(width,height).toFloat();val x=width/2f;val y=height/2f;val radius=s*.46f
        p.style=Paint.Style.FILL;p.color=0xAA101D2C.toInt();canvas.drawCircle(x,y,radius,p)
        p.style=Paint.Style.STROKE;p.strokeWidth=s*.025f;p.color=0x887F9AB5.toInt();canvas.drawCircle(x,y,radius,p)
        for(i in 0 until 12){val a=Math.toRadians(i*30.0);val o=radius*.86f;val inn=radius*(if(i%3==0).70f else .78f);p.color=if(i%3==0)Color.WHITE else 0x99D5E2EF.toInt();p.strokeWidth=if(i%3==0)s*.025f else s*.012f;canvas.drawLine(x+kotlin.math.sin(a).toFloat()*inn,y-kotlin.math.cos(a).toFloat()*inn,x+kotlin.math.sin(a).toFloat()*o,y-kotlin.math.cos(a).toFloat()*o,p)}
        val now=Calendar.getInstance();val m=now.get(Calendar.MINUTE)+now.get(Calendar.SECOND)/60f
        fun hand(v:Float,max:Float,len:Float,sw:Float,color:Int){val a=Math.toRadians(v/max*360.0);p.color=color;p.strokeWidth=sw;p.strokeCap=Paint.Cap.ROUND;canvas.drawLine(x,y,x+kotlin.math.sin(a).toFloat()*radius*len,y-kotlin.math.cos(a).toFloat()*radius*len,p)}
        hand(now.get(Calendar.HOUR)%12+m/60f,12f,.48f,s*.045f,Color.WHITE);hand(m,60f,.68f,s*.027f,accent);hand(now.get(Calendar.SECOND).toFloat(),60f,.76f,s*.01f,0xFFE8C27A.toInt())
        p.style=Paint.Style.FILL;p.color=Color.WHITE;canvas.drawCircle(x,y,s*.035f,p);postInvalidateDelayed(1000)
    }
}


/** One tasteful ignition sequence per app process, shown on the car's secondary display. */
private object CarGateIntroSession { var played = false }

private class CarGateStartupIntro(context: Context) : View(context) {
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val body = Paint(Paint.ANTI_ALIAS_FLAG)
    private val detail = Paint(Paint.ANTI_ALIAS_FLAG)
    private var progress = 0f

    init {
        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 3300L
            addUpdateListener { progress = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawColor(Color.rgb(5, 9, 16))
        val cx = w * .5f
        val light = ((progress - .38f) / .42f).coerceIn(0f, 1f)
        glow.shader = android.graphics.RadialGradient(cx, h*.70f, w*.52f,
            intArrayOf(Color.argb((32*light).toInt(), 95, 165, 230), Color.TRANSPARENT),
            null, android.graphics.Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, glow)
        glow.shader = null

        body.color = Color.rgb(22, 32, 45)
        canvas.drawRoundRect(w*.27f, h*.60f, w*.73f, h*.83f, h*.055f, h*.055f, body)
        body.color = Color.rgb(37, 51, 67)
        canvas.drawRoundRect(w*.34f, h*.49f, w*.66f, h*.68f, h*.06f, h*.06f, body)
        body.color = Color.rgb(8, 15, 24)
        canvas.drawRoundRect(w*.365f, h*.515f, w*.635f, h*.645f, h*.035f, h*.035f, body)
        body.color = Color.rgb(65, 79, 94)
        canvas.drawRoundRect(w*.465f, h*.675f, w*.535f, h*.704f, h*.01f, h*.01f, body)

        val headAlpha = (255 * light).toInt()
        for (side in listOf(-1f, 1f)) {
            val lx = cx + side * w*.185f
            glow.shader = android.graphics.RadialGradient(lx, h*.705f, w*.12f,
                intArrayOf(Color.argb((115*light).toInt(), 185, 220, 255), Color.TRANSPARENT),
                null, android.graphics.Shader.TileMode.CLAMP)
            canvas.drawCircle(lx, h*.705f, w*.12f, glow)
            glow.shader = null
            detail.color = Color.argb(headAlpha, 226, 240, 255)
            canvas.drawRoundRect(lx-w*.043f, h*.685f, lx+w*.043f, h*.725f, h*.018f, h*.018f, detail)
            detail.color = Color.argb((150*light).toInt(), 255, 255, 255)
            canvas.drawRoundRect(lx-w*.032f, h*.692f, lx+w*.032f, h*.702f, h*.006f, h*.006f, detail)
        }
        detail.color = Color.argb((180*progress).toInt(), 220, 232, 245)
        detail.textAlign = Paint.Align.CENTER
        detail.textSize = h*.045f
        detail.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
        canvas.drawText("L I V A N", cx, h*.775f, detail)
        detail.color = Color.argb((255*progress).toInt(), 240, 245, 250)
        detail.textSize = h*.075f
        detail.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        canvas.drawText("CarGate", cx, h*.23f, detail)
        detail.color = Color.argb((170*progress).toInt(), 155, 174, 196)
        detail.textSize = h*.022f
        detail.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
        canvas.drawText("READY FOR THE ROAD", cx, h*.275f, detail)
    }
}

/** Original synthesized ignition/rev effect, not a copied vehicle recording. */
private object CarGateEngineSound {
    fun play(context: Context) {
        runCatching {
            val sampleRate = 22050
            val pcm = ShortArray(sampleRate * 24 / 10)
            var phase = 0.0
            for (i in pcm.indices) {
                val t = i.toDouble() / sampleRate
                val ramp = (t / .55).coerceIn(0.0, 1.0)
                val decay = if (t < 1.65) 1.0 else (1.0 - (t - 1.65) / .75).coerceIn(0.0, 1.0)
                val hz = 42.0 + 34.0*ramp - 9.0*(t/2.4)
                phase += 2.0*Math.PI*hz/sampleRate
                val motor = kotlin.math.sin(phase)*.55 + kotlin.math.sin(phase*2.03)*.24 +
                    kotlin.math.sin(phase*3.07)*.12 + kotlin.math.sin(phase*4.11)*.06
                val pulse = .78 + .22*kotlin.math.sin(phase*.5)
                pcm[i] = (motor*pulse*decay*6500.0).toInt().coerceIn(-32768,32767).toShort()
            }
            val format = android.media.AudioFormat.Builder()
                .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO).build()
            val attrs = android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            val track = android.media.AudioTrack.Builder().setAudioAttributes(attrs).setAudioFormat(format)
                .setBufferSizeInBytes(pcm.size*2).setTransferMode(android.media.AudioTrack.MODE_STATIC).build()
            track.write(pcm, 0, pcm.size)
            track.setVolume(.48f)
            track.play()
            Handler(Looper.getMainLooper()).postDelayed({ runCatching { track.stop(); track.release() } }, 2800L)
        }
    }
}

/** A rainbow bar: slide a finger to pick a hue (saturation and brightness are fixed per bar). */
private class HueBar(
    context: Context,
    private val sat: Float,
    private val value: Float,
    initial: Int,
    private val onPick: (color: Int, done: Boolean) -> Unit,
) : View(context) {
    private var hue: Float = FloatArray(3).also { Color.colorToHSV(initial, it) }[0]
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumb = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.WHITE }
    private val rect = RectF()

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        val w = width.toFloat()
        val colors = IntArray(7) { Color.HSVToColor(floatArrayOf(it * 60f, sat, value)) }
        track.shader = LinearGradient(0f, 0f, w, 0f, colors, null, Shader.TileMode.CLAMP)
        rect.set(0f, h * 0.25f, w, h * 0.75f)
        canvas.drawRoundRect(rect, h / 4f, h / 4f, track)
        val x = (hue / 360f) * w
        thumb.color = Color.HSVToColor(floatArrayOf(hue, sat, value))
        ring.strokeWidth = h * 0.1f
        canvas.drawCircle(x.coerceIn(h * 0.4f, w - h * 0.4f), h / 2f, h * 0.38f, thumb)
        canvas.drawCircle(x.coerceIn(h * 0.4f, w - h * 0.4f), h / 2f, h * 0.38f, ring)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                hue = (e.x / width.toFloat()).coerceIn(0f, 1f) * 360f
                if (hue >= 360f) hue = 359.9f
                invalidate()
                onPick(Color.HSVToColor(floatArrayOf(hue, sat, value)), e.actionMasked == MotionEvent.ACTION_UP)
                return true
            }
        }
        return true
    }
}

/** An on/off switch that follows the accent colour. */
private class ToggleView(
    context: Context,
    private var on: Boolean,
    private val accent: () -> Int,
    private val onChange: (Boolean) -> Unit,
) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()

    init { setOnClickListener { on = !on; invalidate(); onChange(on) } }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        p.color = if (on) accent() else 0x55FFFFFF
        r.set(0f, 0f, w, h)
        canvas.drawRoundRect(r, h / 2f, h / 2f, p)
        p.color = Color.WHITE
        val cx = if (on) w - h / 2f else h / 2f
        canvas.drawCircle(cx, h / 2f, h * 0.38f, p)
    }
}

/**
 * The car's own screen (shown when Android Auto is not on screen): a left icon rail, and pages for
 * home (time, weather, prayer, dhikr), prayer times, radio, YouTube and appearance.
 * Plain views and vector icons, sized with the car display's own density.
 */
@OptIn(UnstableApi::class)
class CarHomePresentation(
    context: Context,
    display: Display,
    private val onOpenAa: () -> Unit,
    private val onLaunchApp: (String) -> Unit,
) : Presentation(context, display) {

    private val ui = Handler(Looper.getMainLooper())
    private val repo = HomeRepository(context)
    private val prefs = context.getSharedPreferences("car_home", Context.MODE_PRIVATE)

    // appearance (all editable on the Apparence page, saved)
    private var bgColor = prefs.getInt("bg", DEF_BG)
    private var accentColor = prefs.getInt("accent", DEF_ACCENT)
    private var fontColor = prefs.getInt("font", DEF_FONT)
    private var useGradient = prefs.getBoolean("grad", true)
    private val accent get() = accentColor
    private val accent2 get() = shiftHue(accentColor, 28f)
    private val primaryViews = ArrayList<TextView>()
    private val allTextViews = ArrayList<TextView>()
    private var fontFamily = (prefs.getString("font_family", "sans-serif-medium") ?: "sans-serif-medium").let { if (it == "sans-serif") "sans-serif-medium" else it }

    private lateinit var content: FrameLayout
    private lateinit var homePage: View
    private lateinit var prayerPage: View
    private lateinit var radioPage: View
    private lateinit var ytPage: View
    private lateinit var appearancePage: View
    private lateinit var phonePage: View
    private lateinit var quranPage: View
    private lateinit var agendaPage: View
    private lateinit var musicPage: View
    private data class LocalTrack(val title:String,val artist:String,val duration:Long,val uri:Uri)
    private var localTracks:List<LocalTrack> = emptyList()
    private lateinit var musicList:LinearLayout
    private lateinit var musicStatus:TextView
    private lateinit var musicNow:TextView
    private lateinit var musicPlayIcon:ImageView
    private var musicPlayer:ExoPlayer?=null
    private var musicIndex=-1
    private val musicRepeatMode = Player.REPEAT_MODE_ALL
    private var activeMediaSource = ""
    private var mediaSession: MediaSession? = null
    private val pages = ArrayList<View>()
    private var currentPage: View? = null

    private class RailItem(val box: FrameLayout, val img: ImageView, val icon: (Int) -> Drawable, var page: View?)
    private val railItems = ArrayList<RailItem>()

    // home
    private lateinit var statusTv: TextView
    private lateinit var clockTv: TextView
    private lateinit var clockSecondsTv: TextView
    private lateinit var dateTv: TextView
    private lateinit var hijriTv: TextView
    private lateinit var wCity: TextView
    private lateinit var wIcon: ImageView
    private lateinit var wTemp: TextView
    private lateinit var wDesc: TextView
    private lateinit var wExtra: TextView
    private lateinit var pName: TextView
    private lateinit var pTime: TextView
    private lateinit var pIn: TextView
    private lateinit var dhikrAr: TextView
    private lateinit var dhikrFr: TextView
    private lateinit var dhikrPanel: View
    private lateinit var homeMediaPanel: LinearLayout
    private lateinit var homeMediaTitle: TextView
    private lateinit var homeMediaSubtitle: TextView
    private lateinit var homeMediaPlayIcon: ImageView
    private lateinit var hintTv: TextView
    private lateinit var prayerCard: View
    private var dhikrShift = 0

    // prayer page
    private lateinit var ppCity: TextView
    private lateinit var ppDate: TextView
    private lateinit var ppNext: TextView
    private val ppCells = HashMap<Prayer, Pair<LinearLayout, TextView>>()

    // radio page
    private lateinit var rNowName: TextView
    private lateinit var rNowStatus: TextView
    private lateinit var rPlayIcon: ImageView
    private lateinit var rList: LinearLayout
    private lateinit var rScroll: ScrollView
    private lateinit var playBtn: View
    private val rChips = LinkedHashMap<String, TextView>()
    private var radioCat = "dz"
    private var radioList: List<Station> = emptyList()
    private var radioLoading = false

    // youtube page
    private var web: WebView? = null
    private lateinit var ytContainer: FrameLayout
    private lateinit var ytKeyboard: View
    private lateinit var ytKeys: LinearLayout
    private lateinit var ytQueryTv: TextView
    private lateinit var fullscreenHolder: FrameLayout
    private lateinit var fsHost: FrameLayout
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null
    private var ytQuery = ""
    private var ytArabic = false

    // phone page
    private lateinit var phContactsTab: TextView
    private lateinit var phCallsTab: TextView
    private lateinit var phSearchTv: TextView
    private lateinit var phList: LinearLayout
    private lateinit var phScroll: ScrollView
    private lateinit var phKeyboard: View
    private lateinit var phKeys: LinearLayout
    private lateinit var phNameTv: TextView
    private lateinit var phNumberTv: TextView
    private lateinit var phHint: TextView
    private lateinit var phCallCard: View
    private lateinit var phCallTitle: TextView
    private lateinit var phCallState: TextView
    private lateinit var phAnswerBtn: View
    private var phDial = ""
    private var phDialName = ""
    private var phSearch = ""
    private var phArabic = false
    private var contacts: List<Contact> = emptyList()
    private var selectedContactKey: String? = null
    private var contactsLoaded = false
    private var phoneMode = "contacts"
    private var callHistory: List<CallEntry> = emptyList()
    private var callHistoryLoaded = false

    // Quran page
    private lateinit var quranNow: TextView
    private lateinit var quranStatus: TextView
    private lateinit var quranList: LinearLayout
    private lateinit var quranReciters: LinearLayout
    private lateinit var quranPlayIcon: ImageView
    private var selectedReciter = prefs.getString("quran_reciter", "ar.alafasy") ?: "ar.alafasy"

    // Agenda page
    private lateinit var agendaList: LinearLayout
    private lateinit var agendaStatus: TextView
    private lateinit var agendaMonthLabel: TextView
    private lateinit var agendaCalendarGrid: LinearLayout
    private var agendaMonth = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1) }
    private var agendaEvents: List<AgendaEvent> = emptyList()
    private var agendaSelectedDay = System.currentTimeMillis()
    private val quranPrayerCells = HashMap<Prayer, TextView>()

    // appearance page
    private lateinit var swatchAccent: View
    private lateinit var swatchBg: View
    private lateinit var swatchFont: View

    private var ticks = 0
    private val clockTick = object : Runnable {
        override fun run() {
            refreshClock()
            ui.postDelayed(this, 1_000)
        }
    }
    private val tick = object : Runnable {
        override fun run() {
            refreshAll()
            if (ticks % 80 == 0 && ticks > 0) refreshDataAsync()
            ticks++
            ui.postDelayed(this, 15_000)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val handled = when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_NEXT -> { if (activeMediaSource.isNotEmpty()) { if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) activeMediaNext(); true } else false }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { if (activeMediaSource.isNotEmpty()) { if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) activeMediaPrevious(); true } else false }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> { if (activeMediaSource.isNotEmpty()) { if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) activeMediaToggle(); true } else false }
            else -> false
        }
        return handled || super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val outer = FrameLayout(context)
        val body = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        content = FrameLayout(context)
        homePage = buildHome()
        prayerPage = buildPrayer()
        radioPage = buildRadio()
        ytPage = buildYoutube()
        appearancePage = buildAppearance()
        phonePage = buildPhone()
        quranPage = buildQuran()
        agendaPage = buildAgenda()
        musicPage = buildMusic()
        pages.addAll(listOf(homePage, prayerPage, radioPage, ytPage, appearancePage, phonePage, quranPage, agendaPage, musicPage))
        for (p in pages) content.addView(p, FrameLayout.LayoutParams(MATCH, MATCH))
        body.addView(buildRail(), LinearLayout.LayoutParams(dp(96), MATCH))
        body.addView(content, LinearLayout.LayoutParams(0, MATCH, 1f))
        outer.addView(body, FrameLayout.LayoutParams(MATCH, MATCH))
        fullscreenHolder = FrameLayout(context).apply { setBackgroundColor(Color.BLACK); visibility = View.GONE }
        fsHost = FrameLayout(context)
        fullscreenHolder.addView(fsHost, FrameLayout.LayoutParams(MATCH, MATCH))
        fullscreenHolder.addView(roundButton(CarIcons.BACK, 60) { exitFullscreen() },
            FrameLayout.LayoutParams(dp(60), dp(60), Gravity.TOP or Gravity.START).apply { topMargin = dp(14); marginStart = dp(14) })
        outer.addView(fullscreenHolder, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(outer)
        applyTheme()
        showPage(homePage)
        playStartupIntro(outer)
        refreshDataAsync()
    }

    private fun playStartupIntro(host: FrameLayout) {
        if (CarGateIntroSession.played) return
        CarGateIntroSession.played = true
        val intro = CarGateStartupIntro(context).apply { alpha = 0f }
        host.addView(intro, FrameLayout.LayoutParams(MATCH, MATCH))
        intro.animate().alpha(1f).setDuration(320L).start()
        if (!RadioPlayer.playing) ui.postDelayed({ CarGateEngineSound.play(context) }, 520L)
        ui.postDelayed({
            intro.animate().alpha(0f).setDuration(480L).withEndAction {
                (intro.parent as? ViewGroup)?.removeView(intro)
            }.start()
        }, 3350L)
    }

    override fun onStart() {
        super.onStart()
        mediaSession = MediaSession(context, "AA-Bridge Car Audio").apply {
            setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { activeMediaPlay() }
                override fun onPause() { activeMediaPause() }
                override fun onSkipToNext() { activeMediaNext() }
                override fun onSkipToPrevious() { activeMediaPrevious() }
                override fun onStop() { stopActiveMedia() }
            }, ui)
        }
        RadioPlayer.listener = { refreshRadio(); refreshHomeMedia() }
        QuranPlayer.listener = { refreshQuranState(); refreshHomeMedia() }
        CallController.onChange = { onCallChanged() }
        CallController.start(context)
        ui.post(tick)
        ui.post(clockTick)
    }

    override fun onStop() {
        ui.removeCallbacksAndMessages(null)
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
        RadioPlayer.listener = null
        musicPlayer?.release(); musicPlayer=null
        CallController.onChange = null
        QuranPlayer.listener = null
        CallController.stop()
        web?.let { it.stopLoading(); it.destroy() }
        web = null
        super.onStop()
    }

    private fun refreshDataAsync() {
        Thread { repo.refresh(); ui.post { refreshAll() } }.start()
    }

    private fun showPage(p: View) {
        currentPage = p
        for (v in pages) v.visibility = if (v === p) View.VISIBLE else View.GONE
        if (p === radioPage) selectCategory(radioCat)
        if (p === quranPage) refreshQuran()
        if (p === agendaPage) refreshAgenda()
        if (p === musicPage) loadLocalMusic()
        if (p === ytPage) { ensureWeb().onResume() } else { web?.onPause(); ytKeyboard.visibility = View.GONE }
        if (p === phonePage) { refreshCall(); ensureContacts() } else { phKeyboard.visibility = View.GONE }
        updateRail()
    }

    // ------------------------------------------------------------------ appearance

    private fun saveAppearance() {
        prefs.edit().putInt("bg", bgColor).putInt("accent", accentColor).putInt("font", fontColor)
            .putBoolean("grad", useGradient).apply()
    }

    private fun pageBackground(): GradientDrawable {
        val dark = 0xFF05070B.toInt()
        return if (useGradient) {
            GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(dark, blend(dark, bgColor, 0.45f), bgColor))
        } else {
            GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(bgColor, bgColor))
        }
    }

    private fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(shift: Int) = (((a shr shift) and 0xFF) * (1 - t) + ((b shr shift) and 0xFF) * t).toInt()
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    private fun shiftHue(c: Int, deg: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(c, hsv)
        hsv[0] = (hsv[0] + deg) % 360f
        hsv[2] = hsv[2] * 0.85f
        return Color.HSVToColor(hsv)
    }

    private fun withAlpha(color: Int, alpha: Int) = (color and 0x00FFFFFF) or (alpha shl 24)

    private fun applyTheme() {
        content.background = pageBackground()
        prayerCard.background = gradient(accent, accent2, 8)
        playBtn.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(accent, accent2)).apply { shape = GradientDrawable.OVAL }
        for (t in primaryViews) t.setTextColor(fontColor)
        for (t in allTextViews) t.typeface = Typeface.create(fontFamily, if (t.typeface?.isBold == true) Typeface.BOLD else Typeface.NORMAL)
        styleChips()
        stylePhoneTabs()
        swatchAccent.background = oval(accent)
        swatchBg.background = oval(bgColor)
        swatchFont.background = oval(fontColor)
        updateRail()
        refreshAll()
    }

    private fun oval(color: Int) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color); setStroke(dp(2), 0x99FFFFFF.toInt()) }

    // ------------------------------------------------------------------ refresh

    private fun refreshClock() {
        val now = Date()
        val fr = Locale.FRENCH
        clockTv.text = SimpleDateFormat("HH:mm", fr).format(now)
        clockSecondsTv.text = SimpleDateFormat("ss", fr).format(now)
    }

    private fun refreshAll() {
        val now = Date()
        val fr = Locale.FRENCH
        refreshClock()
        val dateText = SimpleDateFormat("EEEE d MMMM yyyy", fr).format(now).replaceFirstChar { it.uppercase() }
        val hijri = HijriDate.format()
        dateTv.text = dateText
        hijriTv.text = hijri
        val bat = repo.batteryPercent()
        statusTv.text = if (bat >= 0) "Connecté  ·  Batterie $bat %" else "Connecté"

        refreshHomeMedia()
        val d = Adhkar.current(shift = dhikrShift)
        dhikrAr.text = d.ar
        dhikrFr.text = d.fr
        dhikrAr.textSize = when {
            d.ar.length < 60 -> 42f
            d.ar.length < 110 -> 34f
            d.ar.length < 190 -> 28f
            else -> 23f
        }
        dhikrFr.textSize = if (d.fr.length < 160) 19f else 16f

        val place = repo.place
        val w = repo.weather
        wCity.text = place?.city ?: if (place == null) "Position inconnue" else "Ma position"
        if (w != null) {
            val (label, kind) = WeatherApi.describe(w.code)
            wIcon.setImageDrawable(CarIcons.weather(kind))
            wTemp.text = "${w.temp}°"
            wDesc.text = "$label  ·  ressenti ${w.feels}°"
            wExtra.text = "Max ${w.max}°  ·  Min ${w.min}°\nVent ${w.windKmh} km/h  ·  Humidité ${w.humidity} %"
        } else {
            wIcon.setImageDrawable(null)
            wTemp.text = "—"
            wDesc.text = if (place == null) "Activez la localisation du téléphone" else "Météo indisponible"
            wExtra.text = ""
        }

        if (place != null) {
            val cal = Calendar.getInstance()
            val times = PrayerCalc.today(place.lat, place.lng, place.elevation, cal)
            val next = PrayerCalc.next(place.lat, place.lng, place.elevation, cal)
            pName.text = next.prayer.ar
            pTime.text = next.timeText
            pIn.text = PrayerCalc.untilText(next.minutesAway)
            ppCity.text = place.city ?: "Ma position"
            ppDate.text = "$dateText  ·  $hijri"
            ppNext.text = "Prochaine : ${next.prayer.fr}  ·  ${PrayerCalc.untilText(next.minutesAway)}"
            for ((p, cell) in ppCells) {
                cell.second.text = PrayerCalc.format(times.getValue(p))
                cell.first.background = if (p == next.prayer) gradient(accent, accent2, 8) else panelBg()
            }
            for ((p, cell) in quranPrayerCells) cell.text = PrayerCalc.format(times.getValue(p))
        } else {
            pName.text = "—"
            pTime.text = ""
            pIn.text = "Position inconnue"
            ppCity.text = "Position inconnue"
            ppNext.text = "Activez la localisation du téléphone"
        }
    }

    private fun refreshRadio() {
        val c = context
        val cur = RadioPlayer.current
        rNowName.text = cur?.name ?: "Aucune lecture"
        rNowStatus.text = when {
            cur == null -> "Choisissez une station"
            RadioPlayer.playlistMode -> "${RadioPlayer.status}  ·  playlist favoris"
            else -> RadioPlayer.status
        }
        rPlayIcon.setImageDrawable(CarIcons.icon(if (RadioPlayer.playing) CarIcons.PAUSE else CarIcons.PLAY, Color.WHITE))
        refreshHomeMedia()
        if (radioCat == "fav") radioList = RadioPlayer.favorites(c)

        rList.removeAllViews()
        if (radioList.isEmpty()) {
            val msg = when {
                radioLoading -> "Chargement des stations…"
                radioCat == "fav" -> "Aucun favori pour le moment.\nTouchez l'étoile d'une station pour l'ajouter."
                radioCat == "perso" -> "Aucune station personnelle.\nAjoutez-les dans radio.txt :\nAndroid/data/${c.packageName}/files/radio.txt\n(une ligne par station : Nom|URL du flux)"
                else -> "Impossible de charger les stations.\nVérifiez la connexion internet du téléphone."
            }
            rList.addView(tv(msg, 16f, MUTED, gravity = Gravity.CENTER).apply { setPadding(dp(16), dp(28), dp(16), dp(28)) },
                LinearLayout.LayoutParams(MATCH, WRAP))
            return
        }
        for (s in radioList) {
            val fav = RadioPlayer.isFavorite(c, s)
            val isCur = cur?.url == s.url
            val row = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = if (isCur) selectedRowBg() else panelBg()
                setPadding(dp(12), 0, dp(6), 0)
                pressable()
                setOnClickListener { stopOtherMedia("radio"); activeMediaSource = "radio"; RadioPlayer.play(c, s, radioList); refreshHomeMedia() }
                animate().scaleX(if (isCur) 1.025f else 1f).scaleY(if (isCur) 1.025f else 1f).setDuration(150).start()
            }
            row.addView(avatar(s.name, 52), LinearLayout.LayoutParams(dp(60), dp(60)))
            val col = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), 0, dp(8), 0)
            }
            col.addView(tv(s.name, 18f, TEXT, bold = isCur).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            if (s.info.isNotEmpty()) col.addView(tv(s.info, 12f, MUTED))
            row.addView(col, LinearLayout.LayoutParams(0, WRAP, 1f))
            if (isCur && RadioPlayer.playing) {
                row.addView(ImageView(c).apply { setImageDrawable(CarIcons.icon(CarIcons.PLAY, TEXT)) }, LinearLayout.LayoutParams(dp(20), dp(20)))
            }
            val star = ImageView(c).apply {
                setImageDrawable(CarIcons.icon(if (fav) CarIcons.STAR else CarIcons.STAR_OUTLINE, if (fav) TEXT else MUTED))
                setPadding(dp(12), dp(12), dp(12), dp(12))
                pressable()
                setOnClickListener { RadioPlayer.toggleFavorite(c, s) }
            }
            row.addView(star, LinearLayout.LayoutParams(dp(60), dp(60)))
            rList.addView(row, LinearLayout.LayoutParams(MATCH, dp(72)).apply { bottomMargin = dp(8) })
        }
    }

    private fun styleChips() {
        for ((k, chip) in rChips) {
            val on = k == radioCat
            chip.background = if (on) selectedRowBg(20) else glass(20)
            chip.setTextColor(if (on) TEXT else MUTED)
            chip.animate().scaleX(if (on) 1.04f else 1f).scaleY(if (on) 1.04f else 1f).setDuration(140).start()
        }
    }

    private fun selectCategory(cat: String) {
        radioCat = cat
        styleChips()
        rScroll.scrollTo(0, 0)
        val c = context
        when (cat) {
            "fav" -> { radioList = RadioPlayer.favorites(c); radioLoading = false; refreshRadio() }
            "perso" -> { radioList = RadioPlayer.personal(c); radioLoading = false; refreshRadio() }
            else -> {
                radioList = RadioDirectory.cached(c, cat)
                radioLoading = true
                refreshRadio()
                Thread {
                    val fresh = RadioDirectory.fetch(c, cat)
                    ui.post {
                        if (radioCat == cat) {
                            if (fresh != null) radioList = fresh
                            radioLoading = false
                            refreshRadio()
                        }
                    }
                }.start()
            }
        }
    }

    // ------------------------------------------------------------------ rail

    private fun buildRail(): View {
        val rail = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xB8000000.toInt())
            setPadding(0, dp(6), 0, dp(6))
        }
        fun item(icon: (Int) -> Drawable, page: View?, onClick: () -> Unit) {
            val img = ImageView(context)
            val box = FrameLayout(context).apply {
                pressable()
                setOnClickListener { onClick() }
                addView(img, FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER))
            }
            railItems.add(RailItem(box, img, icon, page))
            rail.addView(box, LinearLayout.LayoutParams(MATCH, dp(60)))
        }
        item({ CarIcons.icon(CarIcons.CAR, it) }, null) { onOpenAa() }
        item({ CarIcons.icon(CarIcons.PLAY, it) }, ytPage) { showPage(ytPage) }
        item({ CarIcons.mosque(it) }, quranPage) { showPage(quranPage) }
        item({ CarIcons.icon(CarIcons.RADIO, it) }, radioPage) { showPage(radioPage) }
        item({ CarIcons.icon(CarIcons.CALENDAR, it) }, agendaPage) { showPage(agendaPage) }
        item({ CarIcons.icon(CarIcons.MUSIC, it) }, musicPage) { showPage(musicPage) }
        item({ CarIcons.icon(CarIcons.PHONE, it) }, phonePage) { showPage(phonePage) }
        // Prayer times are integrated at the top of the Quran page; keep one combined shortcut.
        rail.addView(View(context).apply { setBackgroundColor(0x33FFFFFF) },
            LinearLayout.LayoutParams(MATCH, dp(1)).apply { topMargin = dp(8); bottomMargin = dp(8) })
        rail.addView(View(context), LinearLayout.LayoutParams(MATCH, 0, 1f))
        item({ CarIcons.icon(CarIcons.HOME, it) }, homePage) { showPage(homePage) }
        return rail
    }

    private fun updateRail() {
        val cur = currentPage
        for (r in railItems) {
            val on = r.page != null && r.page === cur
            r.box.setBackgroundColor(if (on) 0x33FFFFFF else Color.TRANSPARENT)
            r.img.setImageDrawable(r.icon(if (on) Color.WHITE else 0x99FFFFFF.toInt()))
        }
    }

    // ------------------------------------------------------------------ pages

    private fun buildHome(): View {
        val page = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        // header bar
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0x4D000000)
            setPadding(dp(22), 0, dp(22), 0)
        }
        header.addView(tv("MA VOITURE", 19f, TEXT, bold = true).apply { letterSpacing = 0.18f })
        header.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        header.addView(ImageView(context).apply {
            setImageDrawable(CarIcons.icon(CarIcons.SETTINGS, 0xDDE8F1F2.toInt())); setPadding(dp(7), dp(7), dp(7), dp(7)); pressable()
            setOnClickListener { showPage(appearancePage) }
        }, LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(10) })
        header.addView(View(context).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF22C55E.toInt()) }
        }, LinearLayout.LayoutParams(dp(9), dp(9)).apply { marginEnd = dp(8) })
        statusTv = tv("", 16f, MUTED)
        header.addView(statusTv)
        page.addView(header, LinearLayout.LayoutParams(MATCH, dp(54)))

        val grid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(8))
        }
        val top = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }

        // time
        val time = panelShell("").apply { gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(Color.TRANSPARENT) }
        clockTv = tv("", 62f, TEXT, bold = true)
        clockSecondsTv = tv("", 23f, MUTED, bold = true)
        val digitalClock = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(clockTv)
            addView(clockSecondsTv, LinearLayout.LayoutParams(WRAP, WRAP).apply {
                gravity = Gravity.BOTTOM
                leftMargin = dp(7)
                bottomMargin = dp(6)
            })
        }
        time.addView(digitalClock, LinearLayout.LayoutParams(MATCH, WRAP).apply {
            topMargin = dp(8)
            bottomMargin = dp(10)
        })
        dateTv = tv("", 19f, TEXT, bold = true)
        hijriTv = tv("", 15f, GOLD)
        time.addView(dateTv)
        time.addView(hijriTv, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(2) })
        top.addView(time, LinearLayout.LayoutParams(0, MATCH, 1.25f))

        // weather
        val weather = panelShell("").apply { gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(Color.TRANSPARENT) }
        wCity = tv("", 15f, MUTED, bold = true)
        wIcon = ImageView(context)
        wTemp = tv("", 52f, TEXT, bold = true)
        val wRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        wRow.addView(wIcon, LinearLayout.LayoutParams(dp(76), dp(76)).apply { marginEnd = dp(12) })
        wRow.addView(wTemp)
        wDesc = tv("", 15f, TEXT)
        wExtra = tv("", 14f, MUTED)
        weather.addView(wCity, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(2) })
        weather.addView(wRow)
        weather.addView(wDesc)
        weather.addView(wExtra, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(4) })
        top.addView(weather, LinearLayout.LayoutParams(0, MATCH, 1.05f).apply { marginStart = dp(8); marginEnd = dp(8) })

        // next prayer (filled with the accent colour)
        val prayer = panelShell("", 0xE6FFFFFF.toInt()).apply {
            gravity = Gravity.CENTER_VERTICAL
            pressable()
            setOnClickListener { showPage(quranPage) }
        }
        pName = tv("", 36f, Color.WHITE, bold = true)
        pTime = tv("", 24f, Color.WHITE)
        pIn = tv("", 15f, 0xCCFFFFFF.toInt())
        prayer.addView(pName, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(4) })
        prayer.addView(pTime)
        prayer.addView(pIn)
        val pFoot = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL or Gravity.END }
        pFoot.addView(tv("Tous les horaires", 13f, Color.WHITE, bold = true))
        pFoot.addView(ImageView(context).apply { setImageDrawable(CarIcons.icon(CarIcons.CHEVRON_RIGHT, Color.WHITE)) },
            LinearLayout.LayoutParams(dp(18), dp(18)))
        prayer.addView(pFoot, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })
        prayerCard = prayer
        top.addView(prayer, LinearLayout.LayoutParams(0, MATCH, 1f))
        grid.addView(top, LinearLayout.LayoutParams(MATCH, 0, 1.55f))

        // dhikr
        val dhikr = panelShell("DHIKR").apply {
            gravity = Gravity.CENTER
            pressable()
            setOnClickListener { dhikrShift++; refreshAll() }
        }
        dhikrAr = tv("", 31f, Color.WHITE, gravity = Gravity.CENTER).apply {
            typeface = Typeface.create("serif", Typeface.NORMAL)
            setLineSpacing(0f, 1.1f)
        }
        dhikrFr = tv("", 15f, 0xFFC9D4E2.toInt(), gravity = Gravity.CENTER)
        dhikr.addView(dhikrAr, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(2) })
        dhikr.addView(dhikrFr, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(2) })
        dhikrPanel = dhikr
        homeMediaPanel = panelShell("").apply { gravity = Gravity.CENTER_VERTICAL; visibility = View.GONE }
        val mediaLabels = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        homeMediaTitle = tv("", 20f, Color.WHITE, bold = true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        homeMediaSubtitle = tv("", 14f, 0xFFC9D4E2.toInt()).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        mediaLabels.addView(homeMediaTitle)
        mediaLabels.addView(homeMediaSubtitle)
        val mediaTop = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; addView(mediaLabels, LinearLayout.LayoutParams(0, WRAP, 1f)) }
        val mediaControls = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        mediaControls.addView(roundButton(CarIcons.PREV, 50) { activeMediaPrevious() }, LinearLayout.LayoutParams(dp(50), dp(50)).apply { marginEnd = dp(8) })
        val mediaPlay = FrameLayout(context).apply { background = gradient(accent, accent2, 50); pressable(); setOnClickListener { activeMediaToggle() } }
        homeMediaPlayIcon = ImageView(context)
        mediaPlay.addView(homeMediaPlayIcon, FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
        mediaControls.addView(mediaPlay, LinearLayout.LayoutParams(dp(54), dp(54)).apply { marginEnd = dp(8) })
        mediaControls.addView(roundButton(CarIcons.NEXT, 50) { activeMediaNext() }, LinearLayout.LayoutParams(dp(50), dp(50)).apply { marginEnd = dp(8) })
        mediaControls.addView(roundButton(CarIcons.STOP, 46) { stopActiveMedia() }, LinearLayout.LayoutParams(dp(46), dp(46)))
        homeMediaPanel.addView(mediaTop, LinearLayout.LayoutParams(MATCH, WRAP))
        homeMediaPanel.addView(mediaControls, LinearLayout.LayoutParams(MATCH, dp(66)).apply { topMargin = dp(14) })
        grid.addView(dhikrPanel, LinearLayout.LayoutParams(MATCH, 0, 1f).apply { topMargin = dp(8) })
        grid.addView(homeMediaPanel, LinearLayout.LayoutParams(MATCH, 0, 1f).apply { topMargin = dp(8) })

        hintTv = tv("", 13f, AMBER, gravity = Gravity.CENTER)
        grid.addView(hintTv, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(2) })
        page.addView(grid, LinearLayout.LayoutParams(MATCH, 0, 1f))
        return page
    }

    private fun buildAppearance(): View {
        val page = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0x4D000000)
            setPadding(dp(22), 0, dp(22), 0)
        }
        header.addView(tv("APPARENCE", 19f, TEXT, bold = true).apply { letterSpacing = 0.18f })
        header.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        val reset = tv("Réinitialiser", 15f, TEXT, bold = true, gravity = Gravity.CENTER).apply {
            background = glass(18)
            setPadding(dp(18), 0, dp(18), 0)
            pressable()
            setOnClickListener {
                bgColor = DEF_BG; accentColor = DEF_ACCENT; fontColor = DEF_FONT; useGradient = true
                saveAppearance(); applyTheme()
            }
        }
        header.addView(reset, LinearLayout.LayoutParams(WRAP, dp(38)))
        page.addView(header, LinearLayout.LayoutParams(MATCH, dp(54)))

        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }

        val accents = listOf(0xFF14B8A6, 0xFF3B82F6, 0xFF22C55E, 0xFFF59E0B, 0xFFF43F5E, 0xFFA855F7).map { it.toInt() }
        val bgs = listOf(0xFF0B2A8F, 0xFF0B6B3A, 0xFF0B6B6B, 0xFF8A5A0A, 0xFF9A1030, 0xFF1B2433).map { it.toInt() }
        val fonts = listOf(0xFFE8F1F2, 0xFFFFFFFF, 0xFFFBBF24, 0xFF86EFAC, 0xFF93C5FD, 0xFFFCA5A5).map { it.toInt() }

        val pA = colorPanel("COULEUR D'ACCENT", "Boutons et mises en avant", accents, 0.85f, 0.95f, accentColor) { c, done ->
            accentColor = c; if (done) saveAppearance(); applyTheme()
        }
        swatchAccent = pA.second
        val pB = colorPanel("ARRIÈRE-PLAN", "Couleur de fond", bgs, 0.9f, 0.55f, bgColor) { c, done ->
            bgColor = c; if (done) saveAppearance(); applyTheme()
        }
        swatchBg = pB.second
        val pC = colorPanel("COULEUR DU TEXTE", "Heure, titres, noms", fonts, 0.2f, 1f, fontColor) { c, done ->
            fontColor = c; if (done) saveAppearance(); applyTheme()
        }
        swatchFont = pC.second
        row.addView(pA.first, LinearLayout.LayoutParams(0, MATCH, 1f))
        row.addView(pB.first, LinearLayout.LayoutParams(0, MATCH, 1f).apply { marginStart = dp(8); marginEnd = dp(8) })
        row.addView(pC.first, LinearLayout.LayoutParams(0, MATCH, 1f))
        body.addView(row, LinearLayout.LayoutParams(MATCH, 0, 1f))

        val grad = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = panelBg()
            setPadding(dp(18), 0, dp(18), 0)
        }
        val gt = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        gt.addView(tv("Utiliser un dégradé", 18f, TEXT, bold = true))
        gt.addView(tv("Fondu du noir vers la couleur d'arrière-plan", 13f, MUTED))
        grad.addView(gt, LinearLayout.LayoutParams(0, WRAP, 1f))
        grad.addView(ToggleView(context, useGradient, { accent }) { on ->
            useGradient = on; saveAppearance(); applyTheme()
        }, LinearLayout.LayoutParams(dp(68), dp(36)))
        body.addView(grad, LinearLayout.LayoutParams(MATCH, dp(70)).apply { topMargin = dp(8) })

        val fontPanel = panelShell("POLICE D'ÉCRITURE")
        fontPanel.addView(tv("Choisissez la typographie de l'écran tablette", 13f, MUTED))
        val fontChoices = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Moderne" to "sans-serif-medium", "Arrondi" to "sans-serif-rounded", "Élégant" to "serif", "Fin" to "sans-serif-light").forEach { (label, family) ->
            fontChoices.addView(keyText(label, fontFamily == family) {
                fontFamily = family
                prefs.edit().putString("font_family", family).apply()
                applyTheme()
            }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginEnd = dp(6) })
        }
        fontPanel.addView(fontChoices, LinearLayout.LayoutParams(MATCH, dp(50)).apply { topMargin = dp(8) })
        body.addView(fontPanel, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(10) })


        val scroll = ScrollView(context).apply { isVerticalScrollBarEnabled = false; addView(body) }
        page.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        return page
    }

    /** A panel with a title, a swatch, preset dots and a hue bar. Returns (panel, swatch view). */
    private fun colorPanel(
        title: String, subtitle: String, presets: List<Int>, sat: Float, value: Float, initial: Int,
        onPick: (Int, Boolean) -> Unit,
    ): Pair<View, View> {
        val p = panelShell(title)
        val head = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val sw = View(context)
        head.addView(sw, LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(10) })
        head.addView(tv(subtitle, 14f, MUTED))
        p.addView(head, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(10) })
        val dots = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        for (c in presets) {
            dots.addView(View(context).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(c); setStroke(dp(2), 0x66FFFFFF) }
                pressable()
                setOnClickListener { onPick(c, true) }
            }, LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(8) })
        }
        p.addView(dots, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(14) })
        p.addView(tv("Teinte personnalisée", 12f, MUTED), LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(14) })
        p.addView(HueBar(context, sat, value, initial, onPick), LinearLayout.LayoutParams(MATCH, dp(52)))
        return Pair(p, sw)
    }

    private fun buildPrayer(): View {
        val page = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(16), dp(22), dp(16))
            background = GeoPatternDrawable(0xFF0A3B30.toInt(), 0xFF09182B.toInt(), 0x66F3D9A4)
        }
        val header = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        header.addView(ImageView(context).apply { setImageDrawable(CarIcons.mosque(GOLD)) }, LinearLayout.LayoutParams(dp(34), dp(34)))
        page.addView(header)
        ppCity = tv("", 32f, Color.WHITE, bold = true, gravity = Gravity.CENTER)
        ppDate = tv("", 15f, 0xCCFFFFFF.toInt(), gravity = Gravity.CENTER)
        ppNext = tv("", 19f, AMBER, bold = true, gravity = Gravity.CENTER)
        page.addView(ppCity)
        page.addView(ppDate)
        page.addView(ppNext, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(10) })

        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        for (p in Prayer.values()) {
            val cell = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(10), dp(4), dp(10))
            }
            val time = tv("--:--", 33f, Color.WHITE, bold = true, gravity = Gravity.CENTER)
            cell.addView(tv(p.ar, 30f, GOLD, gravity = Gravity.CENTER).apply { typeface = Typeface.create("serif", Typeface.BOLD) })
            cell.addView(tv(p.fr, 15f, 0xCCFFFFFF.toInt(), gravity = Gravity.CENTER))
            cell.addView(View(context).apply { setBackgroundColor(0x33FFFFFF) },
                LinearLayout.LayoutParams(dp(36), dp(1)).apply { topMargin = dp(10); bottomMargin = dp(10) })
            cell.addView(time)
            ppCells[p] = Pair(cell, time)
            row.addView(cell, LinearLayout.LayoutParams(0, MATCH, 1f).apply { marginStart = dp(4); marginEnd = dp(4) })
        }
        page.addView(row, LinearLayout.LayoutParams(MATCH, 0, 1f).apply { topMargin = dp(18); bottomMargin = dp(10) })
        return page
    }

    private fun buildRadio(): View {
        val page = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        val header = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(tv("RADIO", 19f, TEXT, bold = true).apply { letterSpacing = 0.18f; setPadding(dp(8), 0, 0, 0) })
        page.addView(header, LinearLayout.LayoutParams(MATCH, dp(40)))

        // now playing + controls
        val now = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = panelBg()
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        now.addView(monochromeBadge(CarIcons.icon(CarIcons.RADIO, Color.WHITE), 52),
            LinearLayout.LayoutParams(dp(60), dp(60)))
        val names = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(10), 0) }
        rNowName = tv("", 19f, TEXT, bold = true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        rNowStatus = tv("", 13f, MUTED).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        names.addView(rNowName)
        names.addView(rNowStatus)
        now.addView(names, LinearLayout.LayoutParams(0, WRAP, 1f))

        now.addView(roundButton(CarIcons.PREV, 52) { RadioPlayer.previous(context) }, LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginEnd = dp(8) })
        val play = FrameLayout(context).apply {
            pressable()
            setOnClickListener { activeMediaSource = "radio"; RadioPlayer.togglePause(); refreshHomeMedia() }
        }
        rPlayIcon = ImageView(context)
        play.addView(rPlayIcon, FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER))
        playBtn = play
        now.addView(play, LinearLayout.LayoutParams(dp(64), dp(64)).apply { marginEnd = dp(8) })
        now.addView(roundButton(CarIcons.NEXT, 52) { RadioPlayer.next(context) }, LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginEnd = dp(8) })
        now.addView(roundButton(CarIcons.STOP, 52) { RadioPlayer.stop() }, LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginEnd = dp(14) })

        val playlist = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = glass(12)
            setPadding(dp(16), 0, dp(18), 0)
            pressable()
            setOnClickListener { activeMediaSource = "radio"; RadioPlayer.startPlaylist(context); refreshHomeMedia() }
        }
        playlist.addView(ImageView(context).apply { setImageDrawable(CarIcons.icon(CarIcons.STAR, TEXT)) },
            LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(8) })
        playlist.addView(tv("Playlist favoris", 15f, TEXT, bold = true))
        now.addView(playlist, LinearLayout.LayoutParams(WRAP, dp(48)))
        page.addView(now, LinearLayout.LayoutParams(MATCH, dp(96)).apply { topMargin = dp(6) })

        // categories
        val chips = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val cats = mutableListOf("dz" to "Algérie", "quran" to "Coran", "fav" to "Favoris")
        if (RadioPlayer.personal(context).isNotEmpty()) cats.add("perso" to "Perso")
        for ((key, label) in cats) {
            val chip = tv(label, 16f, MUTED, bold = true, gravity = Gravity.CENTER).apply {
                setPadding(dp(22), 0, dp(22), 0)
                pressable()
                setOnClickListener { selectCategory(key) }
            }
            rChips[key] = chip
            chips.addView(chip, LinearLayout.LayoutParams(WRAP, dp(50)).apply { marginEnd = dp(12) })
        }
        page.addView(chips, LinearLayout.LayoutParams(MATCH, dp(50)).apply { topMargin = dp(10); bottomMargin = dp(10) })

        // list + page buttons
        val listRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        rList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        rScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            addView(rList, ViewGroup.LayoutParams(MATCH, WRAP))
        }
        listRow.addView(rScroll, LinearLayout.LayoutParams(0, MATCH, 1f))
        val pager = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        pager.addView(roundButton(CarIcons.UP, 60) { rScroll.smoothScrollBy(0, -(rScroll.height * 8 / 10)) },
            LinearLayout.LayoutParams(dp(60), dp(60)).apply { bottomMargin = dp(12) })
        pager.addView(roundButton(CarIcons.DOWN, 60) { rScroll.smoothScrollBy(0, rScroll.height * 8 / 10) },
            LinearLayout.LayoutParams(dp(60), dp(60)))
        listRow.addView(pager, LinearLayout.LayoutParams(dp(66), MATCH))
        page.addView(listRow, LinearLayout.LayoutParams(MATCH, 0, 1f))
        return page
    }

    // ------------------------------------------------------------------ Phone

    private fun buildPhone(): View {
        val root = FrameLayout(context)
        val page = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        page.addView(tv("TÉLÉPHONE", 19f, TEXT, bold = true).apply { letterSpacing = 0.18f; setPadding(dp(8), 0, 0, 0) },
            LinearLayout.LayoutParams(MATCH, dp(40)))
        val body = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }

        // contacts
        val left = panelShell("CONTACTS ET HISTORIQUE")
        val tabs = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(4)) }
        phContactsTab = keyText("Contacts", true) { phoneMode = "contacts"; stylePhoneTabs(); renderContacts() } as TextView
        phCallsTab = keyText("Historique", false) { phoneMode = "calls"; stylePhoneTabs(); ensureCallHistory() } as TextView
        tabs.addView(phContactsTab, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(6) })
        tabs.addView(phCallsTab, LinearLayout.LayoutParams(0, dp(44), 1f))
        left.addView(tabs, LinearLayout.LayoutParams(MATCH, dp(52)))
        phSearchTv = tv("", 20f, Color.WHITE).apply {
            background = glass(10)
            setPadding(dp(14), 0, dp(14), 0)
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
            pressable()
            setOnClickListener { phKeyboard.visibility = if (phKeyboard.visibility == View.VISIBLE) View.GONE else View.VISIBLE }
        }
        left.addView(phSearchTv, LinearLayout.LayoutParams(MATCH, dp(52)).apply { topMargin = dp(10); bottomMargin = dp(8) })
        val listRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        phList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        phScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            addView(phList, ViewGroup.LayoutParams(MATCH, WRAP))
        }
        listRow.addView(phScroll, LinearLayout.LayoutParams(0, MATCH, 1f))
        val pager = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        pager.addView(roundButton(CarIcons.UP, 60) { phScroll.smoothScrollBy(0, -(phScroll.height * 8 / 10)) },
            LinearLayout.LayoutParams(dp(60), dp(60)).apply { bottomMargin = dp(12) })
        pager.addView(roundButton(CarIcons.DOWN, 60) { phScroll.smoothScrollBy(0, phScroll.height * 8 / 10) },
            LinearLayout.LayoutParams(dp(60), dp(60)))
        listRow.addView(pager, LinearLayout.LayoutParams(dp(72), MATCH))
        left.addView(listRow, LinearLayout.LayoutParams(MATCH, 0, 1f))
        body.addView(left, LinearLayout.LayoutParams(0, MATCH, 1.25f))

        // dial pad (+ call card on top while a call is going on)
        val right = panelShell("COMPOSER")
        val dialFrame = FrameLayout(context)
        val dial = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        phNameTv = tv("", 17f, MUTED, gravity = Gravity.CENTER).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        phNumberTv = tv("", 36f, TEXT, bold = true, gravity = Gravity.CENTER).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.START }
        val numRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        numRow.addView(phNumberTv, LinearLayout.LayoutParams(0, WRAP, 1f))
        numRow.addView(roundButton(CarIcons.BACKSPACE, 52) {
            if (phDial.isNotEmpty()) { phDial = phDial.dropLast(1); phDialName = ""; updateDial() }
        }, LinearLayout.LayoutParams(dp(52), dp(52)))
        dial.addView(phNameTv, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(6) })
        dial.addView(numRow, LinearLayout.LayoutParams(MATCH, dp(56)))
        val pad = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        for (r in listOf("123", "456", "789", "*0#")) {
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            for (ch in r) {
                row.addView(keyText(ch.toString()) {
                    if (phDial.length < 20) { phDial += ch; phDialName = ""; updateDial() }
                }.also { (it as TextView).textSize = 30f }, LinearLayout.LayoutParams(0, MATCH, 1f).apply { marginStart = dp(4); marginEnd = dp(4) })
            }
            pad.addView(row, LinearLayout.LayoutParams(MATCH, 0, 1f).apply { bottomMargin = dp(6) })
        }
        dial.addView(pad, LinearLayout.LayoutParams(MATCH, 0, 1f).apply { topMargin = dp(6) })
        val callBtn = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = gradient(0xFF16A34A.toInt(), 0xFF15803D.toInt(), 10)
            pressable()
            setOnClickListener { startCall() }
        }
        callBtn.addView(ImageView(context).apply { setImageDrawable(CarIcons.icon(CarIcons.PHONE, Color.WHITE)) },
            LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(10) })
        callBtn.addView(tv("Appeler", 22f, Color.WHITE, bold = true))
        dial.addView(callBtn, LinearLayout.LayoutParams(MATCH, dp(64)))
        dialFrame.addView(dial, FrameLayout.LayoutParams(MATCH, MATCH))

        // call card: covers the pad while a call rings or is on
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(0xD0101826.toInt())
            visibility = View.GONE
            setPadding(dp(16), dp(16), dp(16), dp(16))
            setOnClickListener { }
        }
        card.addView(ImageView(context).apply { setImageDrawable(CarIcons.icon(CarIcons.PHONE, accentColor)) },
            LinearLayout.LayoutParams(dp(64), dp(64)))
        phCallTitle = tv("", 30f, Color.WHITE, bold = true, gravity = Gravity.CENTER).apply { maxLines = 2 }
        phCallState = tv("", 20f, MUTED, gravity = Gravity.CENTER)
        card.addView(phCallTitle, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(14) })
        card.addView(phCallState, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(6); bottomMargin = dp(22) })
        val btns = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        phAnswerBtn = callAction(CarIcons.PHONE, "Répondre", 0xFF16A34A.toInt(), 0xFF15803D.toInt()) {
            if (!CallController.answer(context)) phSay("Autorisation « Téléphone » manquante")
        }
        btns.addView(phAnswerBtn, LinearLayout.LayoutParams(dp(190), dp(64)).apply { marginEnd = dp(14) })
        btns.addView(callAction(CarIcons.CALL_END, "Raccrocher", 0xFFDC2626.toInt(), 0xFF991B1B.toInt()) {
            if (!CallController.hangUp(context)) phSay("Autorisation « Téléphone » manquante")
        }, LinearLayout.LayoutParams(dp(190), dp(64)))
        card.addView(btns)
        phCallCard = card
        dialFrame.addView(card, FrameLayout.LayoutParams(MATCH, MATCH))
        right.addView(dialFrame, LinearLayout.LayoutParams(MATCH, 0, 1f))
        phHint = tv("", 14f, AMBER, gravity = Gravity.CENTER)
        right.addView(phHint, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(4) })
        body.addView(right, LinearLayout.LayoutParams(0, MATCH, 1f).apply { marginStart = dp(10) })
        page.addView(body, LinearLayout.LayoutParams(MATCH, 0, 1f))
        root.addView(page, FrameLayout.LayoutParams(MATCH, MATCH))

        // keyboard for the contact search
        val kb = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(0xD0101826.toInt())
                cornerRadii = floatArrayOf(dp(8).toFloat(), dp(8).toFloat(), dp(8).toFloat(), dp(8).toFloat(), 0f, 0f, 0f, 0f)
            }
            setPadding(dp(12), dp(10), dp(12), dp(10))
            visibility = View.GONE
        }
        phKeys = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        kb.addView(phKeys, LinearLayout.LayoutParams(MATCH, WRAP))
        phKeyboard = kb
        root.addView(kb, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM))
        rebuildPhoneKeys()
        updateDial()
        return root
    }

    private fun callAction(svg: String, label: String, c1: Int, c2: Int, onClick: () -> Unit): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = gradient(c1, c2, 12)
            pressable()
            setOnClickListener { onClick() }
            addView(ImageView(context).apply { setImageDrawable(CarIcons.icon(svg, Color.WHITE)) },
                LinearLayout.LayoutParams(dp(28), dp(28)).apply { marginEnd = dp(10) })
            addView(tv(label, 19f, Color.WHITE, bold = true))
        }

    private fun stylePhoneTabs() {
        if (!::phContactsTab.isInitialized || !::phCallsTab.isInitialized) return
        val contactsSelected = phoneMode == "contacts"
        phContactsTab.background = if (contactsSelected) selectedRowBg(12) else glass(12)
        phCallsTab.background = if (!contactsSelected) selectedRowBg(12) else glass(12)
        phContactsTab.setTextColor(if (contactsSelected) TEXT else MUTED)
        phCallsTab.setTextColor(if (!contactsSelected) TEXT else MUTED)
        phContactsTab.animate().scaleX(if (contactsSelected) 1.035f else 1f).scaleY(if (contactsSelected) 1.035f else 1f).setDuration(140).start()
        phCallsTab.animate().scaleX(if (!contactsSelected) 1.035f else 1f).scaleY(if (!contactsSelected) 1.035f else 1f).setDuration(140).start()
    }

    private fun rebuildPhoneKeys() {
        fillKeyboard(
            phKeys, phArabic, { phArabic = !phArabic; rebuildPhoneKeys() },
            { if (phSearch.length < 40) { phSearch += it; renderContacts() } },
            { if (phSearch.isNotEmpty()) { phSearch = phSearch.dropLast(1); renderContacts() } },
            { phKeyboard.visibility = View.GONE }, "OK",
        )
    }

    private fun updateDial() {
        phNumberTv.text = phDial
        phNameTv.text = phDialName
    }

    private fun phSay(text: String) {
        phHint.text = text
        ui.postDelayed({ phHint.text = "" }, 5000)
    }

    private fun askPhonePermissions() {
        PhonePermissionActivity.request(context)
        phSay("Autorisez Contacts et Téléphone sur le téléphone (notification), puis rouvrez cette page")
    }

    private fun startCall() {
        if (phDial.isBlank()) { phSay("Saisissez un numéro ou touchez un contact"); return }
        if (!CallController.canCall(context)) { askPhonePermissions(); return }
        if (!CallController.dial(context, phDial, phDialName)) phSay("Impossible de lancer l'appel")
    }

    private fun onCallChanged() {
        refreshCall()
        if (CallController.state == CallController.State.RINGING) showPage(phonePage)
    }

    private fun refreshCall() {
        val st = CallController.state
        phCallCard.visibility = if (st == CallController.State.IDLE) View.GONE else View.VISIBLE
        phCallTitle.text = CallController.name.ifBlank { CallController.number.ifBlank { "Appel" } }
        phCallState.text = when (st) {
            CallController.State.RINGING -> "Appel entrant…"
            CallController.State.ACTIVE -> "Appel en cours"
            else -> ""
        }
        phAnswerBtn.visibility = if (st == CallController.State.RINGING) View.VISIBLE else View.GONE
    }

    private fun ensureContacts() {
        if (!PhoneBook.allowed(context)) { renderContacts(); return }
        if (contactsLoaded) { renderContacts(); return }
        val c = context
        Thread {
            val list = PhoneBook.load(c)
            ui.post { contacts = list; contactsLoaded = true; renderContacts() }
        }.start()
        renderContacts()
    }

    private fun renderContacts() {
        if (phoneMode == "calls") { renderCallHistory(); return }
        phSearchTv.visibility = View.VISIBLE
        phSearchTv.text = if (phSearch.isEmpty()) "Rechercher un contact…" else phSearch
        phSearchTv.setTextColor(if (phSearch.isEmpty()) MUTED else Color.WHITE)
        phList.removeAllViews()
        if (!PhoneBook.allowed(context)) {
            phList.addView(tv("Les contacts ne sont pas autorisés.", 17f, MUTED, gravity = Gravity.CENTER)
                .apply { setPadding(dp(12), dp(24), dp(12), dp(10)) }, LinearLayout.LayoutParams(MATCH, WRAP))
            phList.addView(callAction(CarIcons.PHONE, "Autoriser", accentColor, accent2) { askPhonePermissions() },
                LinearLayout.LayoutParams(dp(220), dp(60)).apply { gravity = Gravity.CENTER_HORIZONTAL })
            return
        }
        if (!contactsLoaded) {
            phList.addView(tv("Chargement des contacts…", 17f, MUTED, gravity = Gravity.CENTER)
                .apply { setPadding(dp(12), dp(28), dp(12), dp(28)) }, LinearLayout.LayoutParams(MATCH, WRAP))
            return
        }
        val q = phSearch.trim().lowercase()
        val digits = q.filter { it.isDigit() }
        val shown = contacts.filter {
            q.isEmpty() || it.name.lowercase().contains(q) || (digits.isNotEmpty() && it.number.filter { ch -> ch.isDigit() }.contains(digits))
        }
        if (shown.isEmpty()) {
            phList.addView(tv(if (contacts.isEmpty()) "Aucun contact avec numéro." else "Aucun résultat.", 17f, MUTED, gravity = Gravity.CENTER)
                .apply { setPadding(dp(12), dp(28), dp(12), dp(28)) }, LinearLayout.LayoutParams(MATCH, WRAP))
            return
        }
        for (ct in shown.take(60)) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = if (selectedContactKey == "${ct.name}|${ct.number}") selectedRowBg() else panelBg()
                setPadding(dp(14), 0, dp(6), 0)
                pressable()
                setOnClickListener {
                    selectedContactKey = "${ct.name}|${ct.number}"
                    phDial = ct.number; phDialName = ct.name; updateDial(); renderContacts()
                }
                animate().scaleX(if (selectedContactKey == "${ct.name}|${ct.number}") 1.025f else 1f)
                    .scaleY(if (selectedContactKey == "${ct.name}|${ct.number}") 1.025f else 1f).setDuration(150).start()
            }
            row.addView(avatar(ct.name, 48), LinearLayout.LayoutParams(dp(56), dp(56)))
            val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(8), 0) }
            col.addView(tv(ct.name, 19f, TEXT, bold = true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            col.addView(tv(ct.number, 14f, MUTED))
            row.addView(col, LinearLayout.LayoutParams(0, WRAP, 1f))
            row.addView(roundButton(CarIcons.PHONE, 52) {
                phDial = ct.number; phDialName = ct.name; updateDial(); startCall()
            }, LinearLayout.LayoutParams(dp(52), dp(52)))
            phList.addView(row, LinearLayout.LayoutParams(MATCH, dp(72)).apply { bottomMargin = dp(8) })
        }
        if (shown.size > 60) {
            phList.addView(tv("Tapez quelques lettres pour affiner (${shown.size} contacts)", 14f, MUTED, gravity = Gravity.CENTER)
                .apply { setPadding(dp(8), dp(8), dp(8), dp(8)) }, LinearLayout.LayoutParams(MATCH, WRAP))
        }
    }

    private fun ensureCallHistory() {
        phList.removeAllViews()
        if (checkSelfPermissionCompat(Manifest.permission.READ_CALL_LOG).not()) {
            phList.addView(tv("Autorisez l'accès à l'historique des appels pour afficher les appels récents.", 17f, MUTED, gravity = Gravity.CENTER)
                .apply { setPadding(dp(16), dp(24), dp(16), dp(18)) }, LinearLayout.LayoutParams(MATCH, WRAP))
            phList.addView(callAction(CarIcons.PHONE, "Autoriser l'historique", accentColor, accent2) {
                CarDataPermissionActivity.request(context, arrayOf(Manifest.permission.READ_CALL_LOG), "Historique des appels")
            }, LinearLayout.LayoutParams(dp(260), dp(60)).apply { gravity = Gravity.CENTER_HORIZONTAL })
            return
        }
        if (callHistoryLoaded) { renderCallHistory(); return }
        phList.addView(tv("Chargement des appels récents…", 16f, MUTED, gravity = Gravity.CENTER)
            .apply { setPadding(dp(12), dp(24), dp(12), dp(24)) }, LinearLayout.LayoutParams(MATCH, WRAP))
        val app = context.applicationContext
        Thread {
            val loaded = CallHistory.load(app)
            ui.post { callHistory = loaded; callHistoryLoaded = true; renderCallHistory() }
        }.start()
    }

    private fun renderCallHistory() {
        phSearchTv.visibility = View.GONE
        phList.removeAllViews()
        if (!checkSelfPermissionCompat(Manifest.permission.READ_CALL_LOG)) {
            ensureCallHistory()
            return
        }
        if (!callHistoryLoaded) {
            phList.addView(tv("Chargement des appels récents…", 16f, MUTED, gravity = Gravity.CENTER)
                .apply { setPadding(dp(12), dp(24), dp(12), dp(24)) }, LinearLayout.LayoutParams(MATCH, WRAP))
            return
        }
        if (callHistory.isEmpty()) {
            phList.addView(tv("Aucun appel récent.", 17f, MUTED, gravity = Gravity.CENTER)
                .apply { setPadding(dp(12), dp(24), dp(12), dp(24)) }, LinearLayout.LayoutParams(MATCH, WRAP))
            return
        }
        for (entry in callHistory) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = if (selectedContactKey == "${entry.name}|${entry.number}") selectedRowBg() else panelBg()
                setPadding(dp(12), dp(6), dp(8), dp(6))
                pressable()
                setOnClickListener { selectedContactKey = "${entry.name}|${entry.number}"; phDial = entry.number; phDialName = entry.name; updateDial(); renderCallHistory() }
                animate().scaleX(if (selectedContactKey == "${entry.name}|${entry.number}") 1.025f else 1f)
                    .scaleY(if (selectedContactKey == "${entry.name}|${entry.number}") 1.025f else 1f).setDuration(150).start()
            }
            row.addView(avatar(entry.name.ifBlank { entry.number }, 46), LinearLayout.LayoutParams(dp(50), dp(50)).apply { marginEnd = dp(12) })
            val detail = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            detail.addView(tv(entry.name.ifBlank { entry.number }, 17f, TEXT, bold = true))
            detail.addView(tv("${entry.typeLabel} · ${SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(entry.date))}", 13f, MUTED))
            row.addView(detail, LinearLayout.LayoutParams(0, WRAP, 1f))
            row.addView(roundButton(CarIcons.PHONE, 48) {
                phDial = entry.number; phDialName = entry.name; updateDial(); startCall()
            }, LinearLayout.LayoutParams(dp(48), dp(48)))
            phList.addView(row, LinearLayout.LayoutParams(MATCH, dp(68)).apply { bottomMargin = dp(6) })
        }
    }

    private fun checkSelfPermissionCompat(permission: String): Boolean =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    // ------------------------------------------------------------------ YouTube

    private fun buildQuran(): View {
        val page = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(10))
        }
        page.addView(tv("PRIÈRES  ·  القرآن الكريم", 22f, TEXT, bold = true).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(MATCH, dp(42)))

        // Prayer times remain visible above the Quran reader.
        val prayerPanel = panelShell("HORAIRES DE PRIÈRE")
        val prayerRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        quranPrayerCells.clear()
        for (prayer in Prayer.values()) {
            val cell = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(3), dp(8), dp(3), dp(8))
            }
            cell.addView(tv(prayer.ar, 18f, GOLD, bold = true, gravity = Gravity.CENTER))
            val time = tv("--:--", 18f, TEXT, bold = true, gravity = Gravity.CENTER)
            quranPrayerCells[prayer] = time
            cell.addView(time)
            prayerRow.addView(cell, LinearLayout.LayoutParams(0, MATCH, 1f))
        }
        prayerPanel.addView(prayerRow, LinearLayout.LayoutParams(MATCH, dp(78)))
        page.addView(prayerPanel, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(8) })

        // Lower area: reciters on the left, Quran player and surah catalogue on the right.
        val lower = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val reciterPanel = panelShell("RÉCITANTS")
        quranReciters = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val reciterScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            addView(quranReciters, ViewGroup.LayoutParams(MATCH, WRAP))
        }
        reciterPanel.addView(reciterScroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        lower.addView(reciterPanel, LinearLayout.LayoutParams(0, MATCH, 0.34f))

        val readerPanel = panelShell("LECTEUR DU CORAN").apply { setPadding(dp(14), dp(10), dp(14), dp(10)) }
        quranNow = tv("Choisissez une sourate", 20f, TEXT, bold = true, gravity = Gravity.CENTER).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        quranStatus = tv("Écoute en streaming · Internet requis", 14f, MUTED, gravity = Gravity.CENTER).apply {
            maxLines = 2; ellipsize = TextUtils.TruncateAt.END; setLineSpacing(dp(2).toFloat(), 1f)
            setPadding(dp(6), dp(3), dp(6), dp(3))
        }
        readerPanel.addView(quranNow, LinearLayout.LayoutParams(MATCH, dp(40)))
        readerPanel.addView(quranStatus, LinearLayout.LayoutParams(MATCH, dp(50)))
        val controls = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        controls.addView(roundButton(CarIcons.PREV, 48) { QuranPlayer.previous(context); refreshQuranState() },
            LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(10) })
        val play = roundButton(CarIcons.PLAY, 60) { QuranPlayer.togglePause(); refreshQuranState() }
        quranPlayIcon = (play as FrameLayout).getChildAt(0) as ImageView
        controls.addView(play, LinearLayout.LayoutParams(dp(60), dp(60)))
        controls.addView(roundButton(CarIcons.NEXT, 48) { QuranPlayer.next(context); refreshQuranState() },
            LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(10) })
        controls.addView(roundButton(CarIcons.STOP, 42) { QuranPlayer.stop(); refreshQuranState() },
            LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginStart = dp(10) })
        readerPanel.addView(controls, LinearLayout.LayoutParams(MATCH, dp(64)))
        val surahScroll = ScrollView(context).apply { isVerticalScrollBarEnabled = false }
        quranList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        surahScroll.addView(quranList, ViewGroup.LayoutParams(MATCH, WRAP))
        readerPanel.addView(surahScroll, LinearLayout.LayoutParams(MATCH, 0, 1f).apply { topMargin = dp(6) })
        lower.addView(readerPanel, LinearLayout.LayoutParams(0, MATCH, 0.66f).apply { marginStart = dp(8) })
        page.addView(lower, LinearLayout.LayoutParams(MATCH, 0, 1f))
        renderQuranReciters()
        renderQuranSurahs()
        return page
    }

    private fun renderQuranReciters() {
        quranReciters.removeAllViews()
        for (reciter in QuranPlayer.reciters) {
            val selected = reciter.id == selectedReciter
            val item = keyText(reciter.name, selected) {
                selectedReciter = reciter.id
                prefs.edit().putString("quran_reciter", selectedReciter).apply()
                renderQuranReciters()
            }
            item.setPadding(dp(8), dp(6), dp(8), dp(6))
            quranReciters.addView(item, LinearLayout.LayoutParams(MATCH, dp(58)).apply { bottomMargin = dp(6) })
        }
    }

    private fun renderQuranSurahs() {
        quranList.removeAllViews()
        for (surah in QuranPlayer.surahs) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = if (QuranPlayer.current?.number == surah.number) gradient(withAlpha(accent, 0x88), withAlpha(accent2, 0x88), 10) else panelBg()
                setPadding(dp(12), dp(6), dp(12), dp(6))
                pressable()
                setOnClickListener { stopOtherMedia("quran"); activeMediaSource = "quran"; QuranPlayer.play(context, surah, selectedReciter); refreshQuranState(); renderQuranSurahs(); refreshHomeMedia() }
            }
            row.addView(tv("%03d".format(surah.number), 15f, MUTED, bold = true), LinearLayout.LayoutParams(dp(42), WRAP))
            val title = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            title.addView(tv(surah.arabic, 22f, TEXT, bold = true))
            title.addView(tv(surah.transliteration, 13f, MUTED))
            row.addView(title, LinearLayout.LayoutParams(0, WRAP, 1f))
            row.addView(tv("${surah.ayahs} versets", 12f, MUTED))
            quranList.addView(row, LinearLayout.LayoutParams(MATCH, dp(62)).apply { bottomMargin = dp(5) })
        }
    }

    private fun refreshQuran() {
        renderQuranReciters()
        renderQuranSurahs()
        refreshQuranState()
    }

    private fun refreshQuranState() {
        if (!::quranNow.isInitialized) return
        val current = QuranPlayer.current
        quranNow.text = current?.let { "${it.number}. ${it.transliteration} · ${it.arabic}" } ?: "Choisissez une sourate"
        quranStatus.text = if (current == null) "Streaming audio · connexion Internet requise" else "${QuranPlayer.reciterName(selectedReciter)} · ${QuranPlayer.status}"
        quranPlayIcon.setImageDrawable(CarIcons.icon(if (QuranPlayer.playing) CarIcons.PAUSE else CarIcons.PLAY, Color.WHITE))
        refreshHomeMedia()
    }

    private fun buildAgenda(): View {
        val page = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(10), dp(16), dp(10)) }
        val header = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(tv("AGENDA", 21f, TEXT, bold = true))
        header.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        header.addView(callAction(CarIcons.CHEVRON_RIGHT, "Nouvel événement", accentColor, accent2) {
            val now = System.currentTimeMillis()
            val intent = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, now + TimeUnit.HOURS.toMillis(1))
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, now + TimeUnit.HOURS.toMillis(2))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }.onFailure { agendaStatus.text = "Aucune application calendrier disponible" }
        }, LinearLayout.LayoutParams(WRAP, dp(48)))
        page.addView(header, LinearLayout.LayoutParams(MATCH, dp(54)))

        val monthBar = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        monthBar.addView(roundButton(CarIcons.CHEVRON_LEFT, 42) {
            agendaMonth.add(Calendar.MONTH, -1); agendaMonth.set(Calendar.DAY_OF_MONTH, 1); refreshAgenda()
        }, LinearLayout.LayoutParams(dp(46), dp(46)))
        agendaMonthLabel = tv("", 19f, TEXT, bold = true, gravity = Gravity.CENTER)
        monthBar.addView(agendaMonthLabel, LinearLayout.LayoutParams(0, dp(46), 1f))
        monthBar.addView(roundButton(CarIcons.CHEVRON_RIGHT, 42) {
            agendaMonth.add(Calendar.MONTH, 1); agendaMonth.set(Calendar.DAY_OF_MONTH, 1); refreshAgenda()
        }, LinearLayout.LayoutParams(dp(46), dp(46)))
        page.addView(monthBar, LinearLayout.LayoutParams(MATCH, dp(48)).apply { topMargin = dp(4) })

        val week = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Lun", "Mar", "Mer", "Jeu", "Ven", "Sam", "Dim").forEach {
            week.addView(tv(it, 13f, MUTED, bold = true, gravity = Gravity.CENTER), LinearLayout.LayoutParams(0, dp(30), 1f))
        }
        page.addView(week)
        agendaCalendarGrid = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        page.addView(agendaCalendarGrid, LinearLayout.LayoutParams(MATCH, dp(204)))
        agendaStatus = tv("Événements du mois", 14f, MUTED)
        page.addView(agendaStatus, LinearLayout.LayoutParams(MATCH, dp(30)).apply { topMargin = dp(4) })
        val scroll = ScrollView(context).apply { isVerticalScrollBarEnabled = false }
        agendaList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(agendaList, ViewGroup.LayoutParams(MATCH, WRAP))
        page.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        renderAgendaMonth()
        return page
    }

    private fun sameCalendarDay(first: Long, second: Long): Boolean {
        val a = Calendar.getInstance().apply { timeInMillis = first }
        val b = Calendar.getInstance().apply { timeInMillis = second }
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    }

    private fun renderAgendaMonth() {
        if (!::agendaCalendarGrid.isInitialized) return
        val month = agendaMonth.clone() as Calendar
        month.set(Calendar.DAY_OF_MONTH, 1)
        agendaMonthLabel.text = SimpleDateFormat("MMMM yyyy", Locale.FRENCH).format(month.time).replaceFirstChar { it.uppercase() }
        agendaCalendarGrid.removeAllViews()
        val offset = (month.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val days = month.getActualMaximum(Calendar.DAY_OF_MONTH)
        val today = Calendar.getInstance()
        var day = 1
        for (weekIndex in 0 until 6) {
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            for (col in 0 until 7) {
                val index = weekIndex * 7 + col
                if (index < offset || day > days) {
                    row.addView(View(context), LinearLayout.LayoutParams(0, dp(32), 1f))
                } else {
                    val date = (month.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, day) }
                    val millis = date.timeInMillis
                    val selected = sameCalendarDay(millis, agendaSelectedDay)
                    val hasEvent = agendaEvents.any { sameCalendarDay(it.start, millis) }
                    val isToday = date.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
                        date.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
                    val cell = tv(day.toString(), 17f, 0xFFF2F6FC.toInt(), bold = selected || isToday, gravity = Gravity.CENTER).apply {
                        background = when {
                            selected -> gradient(accent, accent2, 10)
                            hasEvent -> gradient(withAlpha(accent, 0x88), withAlpha(accent2, 0x88), 10)
                            else -> GradientDrawable().apply {
                                setColor(0xFF182638.toInt())
                                cornerRadius = dp(10).toFloat()
                                setStroke(dp(1), 0x778DA6C0.toInt())
                            }
                        }
                        setOnClickListener {
                            agendaSelectedDay = millis
                            renderAgendaMonth()
                            renderAgendaEvents()
                        }
                    }
                    row.addView(cell, LinearLayout.LayoutParams(0, dp(32), 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
                    day++
                }
            }
            agendaCalendarGrid.addView(row, LinearLayout.LayoutParams(MATCH, dp(34)))
        }
    }

    private fun renderAgendaEvents() {
        if (!::agendaList.isInitialized) return
        agendaList.removeAllViews()
        val selected = agendaEvents.filter { sameCalendarDay(it.start, agendaSelectedDay) }.sortedBy { it.start }
        val selectedDate = SimpleDateFormat("EEEE d MMMM", Locale.FRENCH).format(Date(agendaSelectedDay))
        agendaStatus.text = "$selectedDate · ${selected.size} événement(s)"
        if (selected.isEmpty()) {
            agendaList.addView(tv("Aucun événement prévu ce jour.", 16f, MUTED, gravity = Gravity.CENTER)
                .apply { setPadding(dp(12), dp(18), dp(12), dp(18)) }, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        for (event in selected) {
            val row = panelShell(event.title.ifBlank { "Sans titre" })
            row.addView(tv(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(event.start)), 16f, TEXT, bold = true),
                LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(6) })
            if (event.location.isNotBlank()) row.addView(tv(event.location, 13f, MUTED))
            agendaList.addView(row, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(6) })
        }
    }

    private fun refreshAgenda() {
        agendaList.removeAllViews()
        if (!checkSelfPermissionCompat(Manifest.permission.READ_CALENDAR)) {
            agendaStatus.text = "Autorisation calendrier requise"
            agendaList.addView(callAction(CarIcons.MAP, "Autoriser l'accès à l'agenda", accentColor, accent2) {
                CarDataPermissionActivity.request(context, arrayOf(Manifest.permission.READ_CALENDAR), "Agenda")
            }, LinearLayout.LayoutParams(dp(300), dp(64)).apply { gravity = Gravity.CENTER_HORIZONTAL })
            renderAgendaMonth()
            return
        }
        agendaStatus.text = "Chargement du mois…"
        renderAgendaMonth()
        val app = context.applicationContext
        val start = (agendaMonth.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        val end = (start.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
        Thread {
            val events = ArrayList<AgendaEvent>()
            runCatching {
                val projection = arrayOf(CalendarContract.Events._ID, CalendarContract.Events.TITLE,
                    CalendarContract.Events.DTSTART, CalendarContract.Events.EVENT_LOCATION)
                app.contentResolver.query(CalendarContract.Events.CONTENT_URI, projection,
                    "${CalendarContract.Events.DTSTART} >= ? AND ${CalendarContract.Events.DTSTART} < ? AND ${CalendarContract.Events.DELETED}=0",
                    arrayOf(start.timeInMillis.toString(), end.timeInMillis.toString()), "${CalendarContract.Events.DTSTART} ASC")?.use { cursor ->
                    val title = cursor.getColumnIndexOrThrow(CalendarContract.Events.TITLE)
                    val eventStart = cursor.getColumnIndexOrThrow(CalendarContract.Events.DTSTART)
                    val location = cursor.getColumnIndexOrThrow(CalendarContract.Events.EVENT_LOCATION)
                    while (cursor.moveToNext()) events.add(AgendaEvent(cursor.getString(title).orEmpty(), cursor.getLong(eventStart), cursor.getString(location).orEmpty()))
                }
            }
            ui.post {
                agendaEvents = events
                renderAgendaMonth()
                renderAgendaEvents()
            }
        }.start()
    }

    // ------------------------------------------------------------------ YouTube
    private fun buildMusic(): View {
        val page=LinearLayout(context).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(18),dp(14),dp(18),dp(14))}
        val header=LinearLayout(context).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
        header.addView(tv("MUSIQUE DU TÉLÉPHONE",20f,TEXT,bold=true))
        header.addView(View(context),LinearLayout.LayoutParams(0,1,1f))
        header.addView(roundButton(CarIcons.REFRESH,42){loadLocalMusic()},LinearLayout.LayoutParams(dp(42),dp(42)))
        page.addView(header,LinearLayout.LayoutParams(MATCH,dp(48)))
        musicNow=tv("Sélectionnez un morceau",18f,TEXT,bold=true);musicStatus=tv("Musique enregistrée sur le téléphone",13f,MUTED)
        page.addView(musicNow);page.addView(musicStatus)
        val controls=LinearLayout(context).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER}
        controls.addView(roundButton(CarIcons.PREV,60){activeMediaSource="music";playLocalTrack(musicIndex-1)},LinearLayout.LayoutParams(dp(60),dp(60)).apply{marginEnd=dp(18)})
        val play=FrameLayout(context).apply{pressable();setOnClickListener{toggleLocalMusic()}}
        musicPlayIcon=ImageView(context).apply{setImageDrawable(CarIcons.icon(CarIcons.PLAY,Color.WHITE))}
        play.addView(musicPlayIcon,FrameLayout.LayoutParams(dp(26),dp(26),Gravity.CENTER))
        controls.addView(play,LinearLayout.LayoutParams(dp(72),dp(72)).apply{marginEnd=dp(18)})
        controls.addView(roundButton(CarIcons.NEXT,60){activeMediaSource="music";playLocalTrack(musicIndex+1)},LinearLayout.LayoutParams(dp(60),dp(60)))
        controls.addView(roundButton(CarIcons.STOP,48){stopActiveMedia()},LinearLayout.LayoutParams(dp(48),dp(48)).apply{marginStart=dp(18)})
        page.addView(controls,LinearLayout.LayoutParams(MATCH,dp(82)).apply{topMargin=dp(8);bottomMargin=dp(8)})
        val scroll=ScrollView(context).apply{isVerticalScrollBarEnabled=false}
        musicList=LinearLayout(context).apply{orientation=LinearLayout.VERTICAL}
        scroll.addView(musicList,ViewGroup.LayoutParams(MATCH,WRAP));page.addView(scroll,LinearLayout.LayoutParams(MATCH,0,1f))
        return page
    }

    private fun loadLocalMusic(){
        if(!::musicList.isInitialized)return
        val permission=if(android.os.Build.VERSION.SDK_INT>=33)Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        if(!checkSelfPermissionCompat(permission)){
            musicList.removeAllViews()
            musicList.addView(tv("Autorisez l'accès aux fichiers audio pour afficher votre musique.",16f,MUTED,gravity=Gravity.CENTER))
            CarDataPermissionActivity.request(context,arrayOf(permission),"Musique");return
        }
        musicStatus.text="Recherche des morceaux…"
        Thread{
            val found=ArrayList<LocalTrack>()
            runCatching{
                val cols=arrayOf(MediaStore.Audio.Media._ID,MediaStore.Audio.Media.TITLE,MediaStore.Audio.Media.ARTIST,MediaStore.Audio.Media.DURATION)
                context.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,cols,"${MediaStore.Audio.Media.IS_MUSIC} != 0",null,"${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC")?.use{cur->
                    val id=cur.getColumnIndexOrThrow(MediaStore.Audio.Media._ID);val title=cur.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val artist=cur.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST);val duration=cur.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                    while(cur.moveToNext()){val n=cur.getLong(id);found.add(LocalTrack(cur.getString(title).orEmpty(),cur.getString(artist).orEmpty(),cur.getLong(duration),Uri.withAppendedPath(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,n.toString())))}
                }
            }
            ui.post{
                localTracks=found;musicList.removeAllViews();musicStatus.text="${found.size} morceau(x) trouvé(s)"
                if(found.isEmpty())musicList.addView(tv("Aucun fichier musical trouvé dans le téléphone.",16f,MUTED,gravity=Gravity.CENTER))
                found.forEachIndexed{index,t->
                    val row=LinearLayout(context).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;background=if(index==musicIndex)glass(10)else panelBg();setPadding(dp(10),dp(7),dp(10),dp(7));pressable();setOnClickListener{playLocalTrack(index)}}
                    row.addView(ImageView(context).apply{setImageDrawable(CarIcons.icon(CarIcons.MUSIC,accentColor))},LinearLayout.LayoutParams(dp(26),dp(26)).apply{marginEnd=dp(10)})
                    val labels=LinearLayout(context).apply{orientation=LinearLayout.VERTICAL}
                    labels.addView(tv(t.title.ifBlank{"Piste sans titre"},16f,TEXT,bold=index==musicIndex).apply{maxLines=1;ellipsize=TextUtils.TruncateAt.END})
                    labels.addView(tv(t.artist.takeUnless{it.isBlank()||it=="<unknown>"}?:"Artiste inconnu",12f,MUTED))
                    row.addView(labels,LinearLayout.LayoutParams(0,WRAP,1f));row.addView(tv("%d:%02d".format(t.duration/60000,(t.duration/1000)%60),12f,MUTED))
                    musicList.addView(row,LinearLayout.LayoutParams(MATCH,dp(58)).apply{bottomMargin=dp(5)})
                }
            }
        }.start()
    }
    private fun ensureMusicPlayer(): ExoPlayer {
        musicPlayer?.let { return it }
        return ExoPlayer.Builder(context.applicationContext)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .build().also { player ->
            player.repeatMode = Player.REPEAT_MODE_ALL
            player.shuffleModeEnabled = false
            player.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (::musicPlayIcon.isInitialized) musicPlayIcon.setImageDrawable(CarIcons.icon(if (isPlaying) CarIcons.PAUSE else CarIcons.PLAY, Color.WHITE))
                    refreshHomeMedia()
                }
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    musicIndex = player.currentMediaItemIndex
                    refreshMusicSelection()
                    refreshHomeMedia()
                }
                override fun onPlaybackStateChanged(playbackState: Int) { refreshHomeMedia() }
            })
            musicPlayer = player
        }
    }

    private fun playLocalTrack(index:Int){
        if(localTracks.isEmpty())return
        stopOtherMedia("music")
        musicIndex=Math.floorMod(index,localTracks.size)
        activeMediaSource = "music"
        val player=ensureMusicPlayer()
        player.setMediaItems(localTracks.map { MediaItem.fromUri(it.uri) }, musicIndex, 0L)
        player.shuffleModeEnabled = false
        player.repeatMode = Player.REPEAT_MODE_ALL
        player.prepare();player.play()
        refreshMusicSelection()
        refreshHomeMedia()
    }

    private fun refreshMusicSelection() {
        if (musicIndex !in localTracks.indices) return
        val track = localTracks[musicIndex]
        if (::musicNow.isInitialized) musicNow.text = track.title
        if (::musicStatus.isInitialized) musicStatus.text = track.artist
        if (::musicList.isInitialized) for(i in 0 until musicList.childCount) musicList.getChildAt(i).background=if(i==musicIndex)glass(10)else panelBg()
    }

    private fun toggleLocalMusic(){
        val player=musicPlayer
        if(player==null||musicIndex<0){playLocalTrack(0);return}
        activeMediaSource = "music"
        if(player.isPlaying) player.pause() else player.play()
        refreshHomeMedia()
    }

    private fun refreshHomeMedia() {
        if (!::homeMediaPanel.isInitialized) return
        val active = when (activeMediaSource) {
            "music" -> musicPlayer?.currentMediaItem != null
            "radio" -> RadioPlayer.current != null
            "quran" -> QuranPlayer.current != null
            else -> false
        }
        dhikrPanel.visibility = if (active) View.GONE else View.VISIBLE
        homeMediaPanel.visibility = if (active) View.VISIBLE else View.GONE
        if (!active) return
        var title = "AA-Bridge"
        var artist = ""
        var isPlaying = false
        when (activeMediaSource) {
            "music" -> {
                val track = localTracks.getOrNull(musicIndex)
                title = track?.title ?: "Musique"
                artist = track?.artist ?: "Lecture locale"
                isPlaying = musicPlayer?.isPlaying == true
                homeMediaTitle.text = title
                homeMediaSubtitle.text = artist
                homeMediaPlayIcon.setImageDrawable(CarIcons.icon(if (isPlaying) CarIcons.PAUSE else CarIcons.PLAY, Color.WHITE))
            }
            "radio" -> {
                title = RadioPlayer.current?.name ?: "Radio"
                artist = RadioPlayer.status
                isPlaying = RadioPlayer.playing
                homeMediaTitle.text = title
                homeMediaSubtitle.text = artist
                homeMediaPlayIcon.setImageDrawable(CarIcons.icon(if (isPlaying) CarIcons.PAUSE else CarIcons.PLAY, Color.WHITE))
            }
            "quran" -> {
                val surah = QuranPlayer.current
                title = surah?.arabic ?: "القرآن الكريم"
                artist = "${QuranPlayer.reciterName(selectedReciter)} · ${QuranPlayer.status}"
                isPlaying = QuranPlayer.playing
                homeMediaTitle.text = title
                homeMediaSubtitle.text = artist
                homeMediaPlayIcon.setImageDrawable(CarIcons.icon(if (isPlaying) CarIcons.PAUSE else CarIcons.PLAY, Color.WHITE))
            }
        }
        updateMediaSession(title, artist, isPlaying, active)
    }

    private fun updateMediaSession(title: String, artist: String, isPlaying: Boolean, active: Boolean) {
        val session = mediaSession ?: return
        if (!active) {
            session.isActive = false
            session.setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_STOPPED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 0f).build())
            return
        }
        session.setMetadata(MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
            .build())
        val actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP
        session.setPlaybackState(PlaybackState.Builder()
            .setActions(actions)
            .setState(if (isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, if (isPlaying) 1f else 0f)
            .build())
        session.isActive = true
    }

    private fun isActiveMediaPlaying(): Boolean = when (activeMediaSource) {
        "music" -> musicPlayer?.isPlaying == true
        "radio" -> RadioPlayer.playing
        "quran" -> QuranPlayer.playing
        else -> false
    }

    private fun activeMediaPlay() { if (!isActiveMediaPlaying()) activeMediaToggle() }
    private fun activeMediaPause() { if (isActiveMediaPlaying()) activeMediaToggle() }

    private fun stopOtherMedia(keep: String) {
        if (keep != "music") { musicPlayer?.stop(); musicPlayer?.clearMediaItems() }
        if (keep != "radio") RadioPlayer.stop()
        if (keep != "quran") QuranPlayer.stop()
    }

    private fun stopActiveMedia() {
        when (activeMediaSource) {
            "music" -> { musicPlayer?.stop(); musicPlayer?.clearMediaItems() }
            "radio" -> RadioPlayer.stop()
            "quran" -> QuranPlayer.stop()
        }
        activeMediaSource = ""
        refreshHomeMedia()
    }

    private fun activeMediaToggle() {
        when (activeMediaSource) {
            "music" -> toggleLocalMusic()
            "radio" -> RadioPlayer.togglePause()
            "quran" -> QuranPlayer.togglePause()
        }
        refreshHomeMedia()
    }

    private fun activeMediaNext() {
        when (activeMediaSource) {
            "music" -> musicPlayer?.let { if (musicIndex < localTracks.lastIndex) it.seekToNextMediaItem() else it.seekTo(0, 0L) }
            "radio" -> RadioPlayer.next(context)
            "quran" -> QuranPlayer.next(context)
        }
        refreshHomeMedia()
    }

    private fun activeMediaPrevious() {
        when (activeMediaSource) {
            "music" -> musicPlayer?.let { if (musicIndex > 0) it.seekToPreviousMediaItem() else it.seekTo(localTracks.lastIndex, 0L) }
            "radio" -> RadioPlayer.previous(context)
            "quran" -> QuranPlayer.previous(context)
        }
        refreshHomeMedia()
    }

    private fun buildYoutube(): View {
        val page = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        val bar = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        bar.addView(roundButton(CarIcons.CHEVRON_LEFT, 54) { web?.let { if (it.canGoBack()) it.goBack() } },
            LinearLayout.LayoutParams(dp(54), dp(54)).apply { marginEnd = dp(10) })
        bar.addView(roundButton(CarIcons.REFRESH, 54) { web?.reload() },
            LinearLayout.LayoutParams(dp(54), dp(54)).apply { marginEnd = dp(10) })
        bar.addView(tv("YOUTUBE", 19f, TEXT, bold = true).apply { letterSpacing = 0.18f; setPadding(dp(8), 0, 0, 0) })
        bar.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        val search = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = gradient(0xFFDC2626.toInt(), 0xFF991B1B.toInt(), 8)
            setPadding(dp(18), 0, dp(20), 0)
            pressable()
            setOnClickListener { ytKeyboard.visibility = if (ytKeyboard.visibility == View.VISIBLE) View.GONE else View.VISIBLE }
        }
        search.addView(ImageView(context).apply { setImageDrawable(CarIcons.icon(CarIcons.SEARCH, Color.WHITE)) },
            LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(8) })
        search.addView(tv("Rechercher", 16f, Color.WHITE, bold = true))
        bar.addView(search, LinearLayout.LayoutParams(WRAP, dp(54)))
        page.addView(bar, LinearLayout.LayoutParams(MATCH, dp(54)).apply { bottomMargin = dp(10) })

        ytContainer = FrameLayout(context).apply { background = panelBg() }
        ytKeyboard = buildKeyboard()
        ytKeyboard.visibility = View.GONE
        ytContainer.addView(ytKeyboard, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM))
        page.addView(ytContainer, LinearLayout.LayoutParams(MATCH, 0, 1f))
        return page
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun ensureWeb(): WebView {
        web?.let { return it }
        val w = WebView(context)
        w.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            loadWithOverviewMode = true
            useWideViewPort = true
            setSupportZoom(false)
            cacheMode = WebSettings.LOAD_DEFAULT
        }
        w.setBackgroundColor(Color.BLACK)
        w.addJavascriptInterface(CarKbBridge(), "CarKb")
        w.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                view.evaluateJavascript(FOCUS_JS, null)
            }
        }
        w.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                fullscreenCallback = callback
                fsHost.removeAllViews()
                fsHost.addView(view, FrameLayout.LayoutParams(MATCH, MATCH))
                fullscreenHolder.visibility = View.VISIBLE
            }

            override fun onHideCustomView() {
                exitFullscreen()
            }
        }
        ytContainer.addView(w, 0, FrameLayout.LayoutParams(MATCH, MATCH))
        w.loadUrl("https://m.youtube.com/")
        web = w
        return w
    }

    private fun exitFullscreen() {
        fsHost.removeAllViews()
        fullscreenHolder.visibility = View.GONE
        fullscreenCallback?.onCustomViewHidden()
        fullscreenCallback = null
    }

    /** Called by the page when a text field gets focus: open the on-screen keyboard for it. */
    private inner class CarKbBridge {
        @JavascriptInterface
        fun focus(value: String) {
            ui.post {
                ytQuery = value
                ytQueryTv.text = ytQuery
                ytKeyboard.visibility = View.VISIBLE
            }
        }
    }

    private val FOCUS_JS = "(function(){if(window.__carKb)return;window.__carKb=true;" +
        "document.addEventListener('focusin',function(e){var t=e.target;" +
        "if(t&&(t.tagName==='INPUT'||t.tagName==='TEXTAREA')&&['checkbox','radio','button','submit','file','range'].indexOf(t.type)<0)" +
        "{try{CarKb.focus(t.value||'');}catch(x){}}},true);})();"

    /** Shows the typed text in the page's own focused field too. */
    private fun mirrorToPage() {
        val v = org.json.JSONObject.quote(ytQuery)
        web?.evaluateJavascript(
            "(function(){var t=document.activeElement;if(!t||!('value' in t))return;" +
                "var d=Object.getOwnPropertyDescriptor(Object.getPrototypeOf(t),'value');" +
                "if(d&&d.set)d.set.call(t,$v);else t.value=$v;" +
                "t.dispatchEvent(new Event('input',{bubbles:true}));})()",
            null,
        )
    }

    /** On-screen keyboard (the car has none): AZERTY or Arabic, then Rechercher. */
    private fun buildKeyboard(): View {
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(0xF2101826.toInt())
                cornerRadii = floatArrayOf(dp(8).toFloat(), dp(8).toFloat(), dp(8).toFloat(), dp(8).toFloat(), 0f, 0f, 0f, 0f)
            }
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        ytQueryTv = tv("", 20f, Color.WHITE).apply {
            background = glass(10)
            setPadding(dp(14), 0, dp(14), 0)
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.START
        }
        val head = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(ytQueryTv, LinearLayout.LayoutParams(0, dp(52), 1f))
        head.addView(roundButton(CarIcons.CLOSE, 52) { ytKeyboard.visibility = View.GONE },
            LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginStart = dp(10) })
        panel.addView(head, LinearLayout.LayoutParams(MATCH, dp(52)).apply { bottomMargin = dp(8) })
        ytKeys = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        panel.addView(ytKeys, LinearLayout.LayoutParams(MATCH, WRAP))
        rebuildKeys()
        return panel
    }

    private fun rebuildKeys() {
        fillKeyboard(
            ytKeys, ytArabic, { ytArabic = !ytArabic; rebuildKeys() },
            { typeKey(it) },
            { if (ytQuery.isNotEmpty()) { ytQuery = ytQuery.dropLast(1); ytQueryTv.text = ytQuery; mirrorToPage() } },
            { ytSearch() }, "Rechercher",
        )
    }

    /** Fills [keys] with an AZERTY (or Arabic) keyboard; shared by YouTube and the contact search. */
    private fun fillKeyboard(
        keys: LinearLayout, arabic: Boolean, toggleLang: () -> Unit,
        onChar: (String) -> Unit, onBack: () -> Unit, onEnter: () -> Unit, enterLabel: String,
    ) {
        keys.removeAllViews()
        val rows = if (arabic) {
            listOf("ضصثقفغعهخحجد", "شسيبلاتنمكط", "ئءؤرىةوزظذ")
        } else {
            listOf("1234567890", "azertyuiop", "qsdfghjklm", "wxcvbn'-.")
        }
        for (r in rows) {
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            for (ch in r) {
                row.addView(keyText(ch.toString()) { onChar(ch.toString()) }, LinearLayout.LayoutParams(0, MATCH, 1f).apply {
                    marginStart = dp(3); marginEnd = dp(3)
                })
            }
            keys.addView(row, LinearLayout.LayoutParams(MATCH, dp(46)).apply { bottomMargin = dp(6) })
        }
        val last = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val m = dp(3)
        last.addView(keyText(if (arabic) "ABC" else "عربي") { toggleLang() },
            LinearLayout.LayoutParams(0, MATCH, 1.4f).apply { marginStart = m; marginEnd = m })
        last.addView(keyText("espace") { onChar(" ") }, LinearLayout.LayoutParams(0, MATCH, 4f).apply { marginStart = m; marginEnd = m })
        last.addView(keyIcon(CarIcons.BACKSPACE) { onBack() },
            LinearLayout.LayoutParams(0, MATCH, 1.4f).apply { marginStart = m; marginEnd = m })
        last.addView(keyText(enterLabel, accentFill = true) { onEnter() },
            LinearLayout.LayoutParams(0, MATCH, 2.4f).apply { marginStart = m; marginEnd = m })
        keys.addView(last, LinearLayout.LayoutParams(MATCH, dp(54)))
    }

    private fun typeKey(c: String) {
        if (ytQuery.length < 80) ytQuery += c
        ytQueryTv.text = ytQuery
        mirrorToPage()
    }

    private fun ytSearch() {
        val q = ytQuery.trim()
        if (q.isEmpty()) return
        ensureWeb().loadUrl("https://m.youtube.com/results?search_query=" + URLEncoder.encode(q, "UTF-8"))
        ytKeyboard.visibility = View.GONE
    }

    private fun keyText(label: String, accentFill: Boolean = false, onClick: () -> Unit): View =
        tv(label, 19f, Color.WHITE, bold = accentFill, gravity = Gravity.CENTER).apply {
            background = if (accentFill) gradient(accent, accent2, 10) else glass(10)
            pressable()
            setOnClickListener { onClick() }
        }

    private fun keyIcon(svg: String, onClick: () -> Unit): View = FrameLayout(context).apply {
        background = glass(8)
        pressable()
        setOnClickListener { onClick() }
        addView(ImageView(context).apply { setImageDrawable(CarIcons.icon(svg, Color.WHITE)) },
            FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
    }

    // ------------------------------------------------------------------ helpers

    private fun launchByLabel(needle: String, name: String) {
        showPage(homePage)
        val pkg = AppLauncher.findByLabel(context, needle)
        if (pkg == null) {
            hint("$name n'est pas installé sur le téléphone")
        } else {
            hint("$name s'ouvre sur le téléphone…")
            onLaunchApp(pkg)
        }
    }

    private fun hint(text: String) {
        hintTv.text = text
        ui.postDelayed({ hintTv.text = "" }, 4000)
    }

    /** A dark translucent panel with a small letter-spaced title, like the reference dashboards. */
    private fun panelShell(title: String, titleColor: Int = MUTED): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = panelBg()
        setPadding(dp(16), dp(12), dp(16), dp(12))
        if (title.isNotBlank()) {
            addView(tv(title, 13f, titleColor, bold = true).apply { letterSpacing = 0.2f })
        }
    }

    private fun panelBg(): GradientDrawable = GradientDrawable().apply {
        setColor(0x55000000)
        cornerRadius = dp(12).toFloat()
        setStroke(dp(1), 0x33FFFFFF)
    }

    private fun selectedRowBg(radiusDp: Int = 12): GradientDrawable = GradientDrawable().apply {
        setColor(0x44FFFFFF)
        cornerRadius = dp(radiusDp).toFloat()
        setStroke(dp(1), 0x99FFFFFF.toInt())
    }

    private fun monochromeBadge(icon: Drawable, sizeDp: Int): View = FrameLayout(context).apply {
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0x334B5B70); setStroke(dp(1), 0x668A9BAD) }
        addView(ImageView(context).apply { setImageDrawable(icon) },
            FrameLayout.LayoutParams(dp(sizeDp * 5 / 9), dp(sizeDp * 5 / 9), Gravity.CENTER))
    }

    private fun roundButton(svg: String, sizeDp: Int, onClick: () -> Unit): View = FrameLayout(context).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0x24FFFFFF)
            setStroke(dp(1), 0x33FFFFFF)
        }
        pressable()
        setOnClickListener { onClick() }
        addView(ImageView(context).apply { setImageDrawable(CarIcons.icon(svg, Color.WHITE)) },
            FrameLayout.LayoutParams(dp(sizeDp * 4 / 9), dp(sizeDp * 4 / 9), Gravity.CENTER))
    }

    private fun badge(icon: Drawable, c1: Int, c2: Int, sizeDp: Int): View = FrameLayout(context).apply {
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c1, c2)).apply { shape = GradientDrawable.OVAL }
        addView(ImageView(context).apply { setImageDrawable(icon) },
            FrameLayout.LayoutParams(dp(sizeDp * 5 / 9), dp(sizeDp * 5 / 9), Gravity.CENTER))
    }

    private fun avatar(name: String, sizeDp: Int): View {
        val palette = listOf(
            0xFF3B82F6.toInt() to 0xFF6366F1.toInt(), 0xFF22C55E.toInt() to 0xFF14B8A6.toInt(),
            0xFFF97316.toInt() to 0xFFEF4444.toInt(), 0xFFA855F7.toInt() to 0xFFEC4899.toInt(),
            0xFFF59E0B.toInt() to 0xFFEAB308.toInt(),
        )
        val letter = name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "♪"
        return tv(letter, (sizeDp * 0.42f), TEXT, bold = true, gravity = Gravity.CENTER).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0x554B5B70); setStroke(dp(1), 0x668A9BAD) }
        }
    }

    /** Dims a view while it is touched, so taps on the car screen feel answered. */
    @SuppressLint("ClickableViewAccessibility")
    private fun View.pressable() {
        setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { v.alpha = 0.82f; v.animate().scaleX(1.035f).scaleY(1.035f).setDuration(110).start() }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { v.alpha = 1f; v.animate().scaleX(1f).scaleY(1f).setDuration(130).start() }
            }
            false
        }
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun glass(radiusDp: Int): GradientDrawable = GradientDrawable().apply {
        setColor(0x44000000)
        cornerRadius = dp(radiusDp).toFloat()
        setStroke(dp(1), 0x40FFFFFF)
    }

    private fun gradient(c1: Int, c2: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c1, c2)).apply { cornerRadius = dp(radiusDp).toFloat() }

    private fun tv(text: String, size: Float, color: Int, bold: Boolean = false, gravity: Int = Gravity.START) =
        TextView(context).apply {
            this.text = text
            textSize = size * FONT_SCALE
            setTextColor(color)
            this.gravity = gravity
            typeface = Typeface.create(fontFamily, if (bold) Typeface.BOLD else Typeface.NORMAL)
            includeFontPadding = false
            allTextViews.add(this)
            if (color == TEXT) primaryViews.add(this)
        }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        const val FONT_SCALE = 1.2f
        val TEXT = Color.parseColor("#E8F1F2")
        val MUTED = Color.parseColor("#93A4B8")
        val AMBER = Color.parseColor("#FBBF24")
        val GOLD = Color.parseColor("#E8C27A")
        val DEF_BG = Color.parseColor("#0B2A8F")
        val DEF_ACCENT = Color.parseColor("#3B82F6")
        val DEF_FONT = Color.parseColor("#E8F1F2")
    }
}
