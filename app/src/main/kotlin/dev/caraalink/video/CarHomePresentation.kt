package dev.caraalink.video

import android.annotation.SuppressLint
import android.app.Presentation
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.caraalink.home.Adhkar
import dev.caraalink.home.AppLauncher
import dev.caraalink.home.HijriDate
import dev.caraalink.home.HomeRepository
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

/**
 * The car's own home screen (shown when Android Auto is not on screen): clock, weather,
 * next prayer, a dhikr and shortcuts. Pages: home, prayer times, radio.
 * Plain views and vector icons, sized with the car display's own density.
 */
class CarHomePresentation(
    context: Context,
    display: Display,
    private val onOpenAa: () -> Unit,
    private val onLaunchApp: (String) -> Unit,
) : Presentation(context, display) {

    private val ui = Handler(Looper.getMainLooper())
    private val repo = HomeRepository(context)

    private lateinit var homePage: View
    private lateinit var prayerPage: View
    private lateinit var radioPage: View
    private lateinit var ytPage: View

    // home
    private lateinit var statusTv: TextView
    private lateinit var clockTv: TextView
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
    private lateinit var hintTv: TextView
    private lateinit var prayerCard: View
    private lateinit var playBtn: View
    private lateinit var statusGroup: View
    private lateinit var themeGroup: View
    private var dhikrShift = 0

    // colour themes (background gradient fades from near-black on the left to this colour on the right)
    private class Theme(val bgEnd: Int, val accent: Int, val accent2: Int)
    private val themes = listOf(
        Theme(0xFF1B2433.toInt(), 0xFF14B8A6.toInt(), 0xFF2563EB.toInt()),
        Theme(0xFF0B2A8F.toInt(), 0xFF3B82F6.toInt(), 0xFF6366F1.toInt()),
        Theme(0xFF0B6B3A.toInt(), 0xFF22C55E.toInt(), 0xFF14B8A6.toInt()),
        Theme(0xFF0B6B6B.toInt(), 0xFF2DD4BF.toInt(), 0xFF0EA5E9.toInt()),
        Theme(0xFF8A5A0A.toInt(), 0xFFF59E0B.toInt(), 0xFFEAB308.toInt()),
        Theme(0xFF9A1030.toInt(), 0xFFF43F5E.toInt(), 0xFFEF4444.toInt()),
    )
    private var themeIdx = context.getSharedPreferences("car_home", Context.MODE_PRIVATE).getInt("theme", 0).coerceIn(0, 5)
    private val accent get() = themes[themeIdx].accent
    private val accent2 get() = themes[themeIdx].accent2

    // youtube page
    private var web: WebView? = null
    private lateinit var ytContainer: FrameLayout
    private lateinit var ytKeyboard: View
    private lateinit var ytKeys: LinearLayout
    private lateinit var ytQueryTv: TextView
    private lateinit var fullscreenHolder: FrameLayout
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null
    private var ytQuery = ""
    private var ytArabic = false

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
    private val rChips = LinkedHashMap<String, TextView>()
    private var radioCat = "dz"
    private var radioList: List<Station> = emptyList()
    private var radioLoading = false

    private var ticks = 0
    private val tick = object : Runnable {
        override fun run() {
            refreshAll()
            if (ticks % 80 == 0 && ticks > 0) refreshDataAsync()
            ticks++
            ui.postDelayed(this, 15_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(context)
        homePage = buildHome()
        prayerPage = buildPrayer()
        radioPage = buildRadio()
        ytPage = buildYoutube()
        for (p in listOf(homePage, prayerPage, radioPage, ytPage)) root.addView(p, FrameLayout.LayoutParams(MATCH, MATCH))
        fullscreenHolder = FrameLayout(context).apply { setBackgroundColor(Color.BLACK); visibility = View.GONE }
        root.addView(fullscreenHolder, FrameLayout.LayoutParams(MATCH, MATCH))
        applyTheme()
        showPage(homePage)
        setContentView(root)
        refreshAll()
        refreshDataAsync()
    }

    override fun onStart() {
        super.onStart()
        RadioPlayer.listener = { refreshRadio() }
        ui.post(tick)
    }

    override fun onStop() {
        ui.removeCallbacksAndMessages(null)
        RadioPlayer.listener = null
        web?.let { it.stopLoading(); it.destroy() }
        web = null
        super.onStop()
    }

    private fun refreshDataAsync() {
        Thread { repo.refresh(); ui.post { refreshAll() } }.start()
    }

    private fun showPage(p: View) {
        for (v in listOf(homePage, prayerPage, radioPage, ytPage)) v.visibility = if (v === p) View.VISIBLE else View.GONE
        if (p === radioPage) selectCategory(radioCat)
        if (p === ytPage) { ensureWeb().onResume() } else { web?.onPause(); ytKeyboard.visibility = View.GONE }
    }

    private fun pageBackground() = GradientDrawable(
        GradientDrawable.Orientation.LEFT_RIGHT,
        intArrayOf(0xFF05070B.toInt(), 0xFF080B11.toInt(), themes[themeIdx].bgEnd),
    )

    private fun withAlpha(color: Int, alpha: Int) = (color and 0x00FFFFFF) or (alpha shl 24)

    private fun applyTheme() {
        homePage.background = pageBackground()
        radioPage.background = pageBackground()
        ytPage.background = pageBackground()
        prayerCard.background = gradient(accent, accent2, 26)
        playBtn.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(accent, accent2)).apply { shape = GradientDrawable.OVAL }
        styleChips()
        refreshAll()
    }

    // ------------------------------------------------------------------ refresh

    private fun refreshAll() {
        val now = Date()
        val fr = Locale.FRENCH
        clockTv.text = SimpleDateFormat("HH:mm", fr).format(now)
        val dateText = SimpleDateFormat("EEEE d MMMM yyyy", fr).format(now).replaceFirstChar { it.uppercase() }
        val hijri = HijriDate.format()
        dateTv.text = dateText
        hijriTv.text = hijri
        val bat = repo.batteryPercent()
        statusTv.text = if (bat >= 0) "Connecté  ·  Batterie $bat %" else "Connecté"

        val d = Adhkar.current(shift = dhikrShift)
        dhikrAr.text = d.ar
        dhikrFr.text = d.fr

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
            pName.text = next.prayer.fr
            pTime.text = next.timeText
            pIn.text = PrayerCalc.untilText(next.minutesAway)
            ppCity.text = place.city ?: "Ma position"
            ppDate.text = "$dateText  ·  $hijri"
            ppNext.text = "Prochaine : ${next.prayer.fr}  ·  ${PrayerCalc.untilText(next.minutesAway)}"
            for ((p, cell) in ppCells) {
                cell.second.text = PrayerCalc.format(times.getValue(p))
                cell.first.background = if (p == next.prayer) gradient(accent, accent2, 20) else glass(20)
            }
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
                background = if (isCur) gradient(withAlpha(accent, 0x88), withAlpha(accent2, 0x88), 16) else glass(16)
                setPadding(dp(12), 0, dp(6), 0)
                pressable()
                setOnClickListener { RadioPlayer.play(c, s, radioList) }
            }
            row.addView(avatar(s.name, 44), LinearLayout.LayoutParams(dp(44), dp(44)))
            val col = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), 0, dp(8), 0)
            }
            col.addView(tv(s.name, 18f, TEXT, bold = isCur).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            if (s.info.isNotEmpty()) col.addView(tv(s.info, 12f, MUTED))
            row.addView(col, LinearLayout.LayoutParams(0, WRAP, 1f))
            if (isCur && RadioPlayer.playing) {
                row.addView(ImageView(c).apply { setImageDrawable(CarIcons.icon(CarIcons.PLAY, accent)) }, LinearLayout.LayoutParams(dp(20), dp(20)))
            }
            val star = ImageView(c).apply {
                setImageDrawable(CarIcons.icon(if (fav) CarIcons.STAR else CarIcons.STAR_OUTLINE, if (fav) AMBER else MUTED))
                setPadding(dp(12), dp(12), dp(12), dp(12))
                pressable()
                setOnClickListener { RadioPlayer.toggleFavorite(c, s) }
            }
            row.addView(star, LinearLayout.LayoutParams(dp(52), dp(52)))
            rList.addView(row, LinearLayout.LayoutParams(MATCH, dp(62)).apply { bottomMargin = dp(8) })
        }
    }

    private fun styleChips() {
        for ((k, chip) in rChips) {
            val on = k == radioCat
            chip.background = if (on) gradient(accent, accent2, 22) else glass(22)
            chip.setTextColor(if (on) Color.WHITE else MUTED)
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

    // ------------------------------------------------------------------ pages

    private fun buildHome(): View {
        val page = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(16), dp(22), dp(14))
        }

        val top = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }

        // clock
        val clock = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
        statusTv = tv("", 16f, MUTED)
        val statusGroupRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        statusGroupRow.addView(View(context).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF22C55E.toInt()) }
        }, LinearLayout.LayoutParams(dp(9), dp(9)).apply { marginEnd = dp(8) })
        statusGroupRow.addView(statusTv)
        statusGroup = statusGroupRow
        val themeRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; visibility = View.GONE }
        for ((i, t) in themes.withIndex()) {
            themeRow.addView(View(context).apply {
                background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(t.accent, t.bgEnd)).apply {
                    shape = GradientDrawable.OVAL
                    setStroke(dp(2), 0x99FFFFFF.toInt())
                }
                pressable()
                setOnClickListener {
                    themeIdx = i
                    context.getSharedPreferences("car_home", Context.MODE_PRIVATE).edit().putInt("theme", i).apply()
                    statusGroup.visibility = View.VISIBLE
                    themeGroup.visibility = View.GONE
                    applyTheme()
                }
            }, LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginEnd = dp(10) })
        }
        themeGroup = themeRow
        val statusRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        statusRow.addView(roundButton(CarIcons.PALETTE, 36) {
            val open = themeGroup.visibility == View.VISIBLE
            themeGroup.visibility = if (open) View.GONE else View.VISIBLE
            statusGroup.visibility = if (open) View.VISIBLE else View.GONE
        }, LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(12) })
        statusRow.addView(statusGroupRow)
        statusRow.addView(themeRow)
        clockTv = tv("--:--", 88f, TEXT).apply { typeface = Typeface.create("sans-serif-light", Typeface.NORMAL) }
        dateTv = tv("", 19f, TEXT, bold = true)
        hijriTv = tv("", 15f, GOLD)
        clock.addView(statusRow)
        clock.addView(clockTv, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(2) })
        clock.addView(dateTv)
        clock.addView(hijriTv, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(2) })
        top.addView(clock, LinearLayout.LayoutParams(0, MATCH, 1.25f).apply { marginStart = dp(6) })

        // weather
        val weather = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            background = glass(26)
            setPadding(dp(18), dp(10), dp(18), dp(10))
        }
        wCity = tv("", 15f, MUTED, bold = true)
        wIcon = ImageView(context)
        wTemp = tv("", 54f, TEXT, bold = true)
        val wRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        wRow.addView(wIcon, LinearLayout.LayoutParams(dp(58), dp(58)).apply { marginEnd = dp(10) })
        wRow.addView(wTemp)
        wDesc = tv("", 15f, TEXT)
        wExtra = tv("", 14f, MUTED)
        weather.addView(wCity)
        weather.addView(wRow)
        weather.addView(wDesc)
        weather.addView(wExtra, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(4) })
        top.addView(weather, LinearLayout.LayoutParams(0, MATCH, 1.05f).apply { marginStart = dp(10); marginEnd = dp(10) })

        // next prayer
        val prayer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(10))
            pressable()
            setOnClickListener { showPage(prayerPage) }
        }
        val pHead = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        pHead.addView(ImageView(context).apply { setImageDrawable(CarIcons.icon(CarIcons.MOON, GOLD)) },
            LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(8) })
        pHead.addView(tv("Prochaine prière", 13f, 0xCCFFFFFF.toInt()))
        pName = tv("", 36f, Color.WHITE, bold = true)
        pTime = tv("", 24f, Color.WHITE)
        pIn = tv("", 15f, 0xCCFFFFFF.toInt())
        val pFoot = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL or Gravity.END }
        pFoot.addView(tv("Tous les horaires", 13f, Color.WHITE, bold = true))
        pFoot.addView(ImageView(context).apply { setImageDrawable(CarIcons.icon(CarIcons.CHEVRON_RIGHT, Color.WHITE)) },
            LinearLayout.LayoutParams(dp(18), dp(18)))
        prayer.addView(pHead)
        prayer.addView(pName)
        prayer.addView(pTime)
        prayer.addView(pIn)
        prayer.addView(pFoot, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(6) })
        prayerCard = prayer
        top.addView(prayer, LinearLayout.LayoutParams(0, MATCH, 1f))
        page.addView(top, LinearLayout.LayoutParams(MATCH, 0, 1.6f))

        // dhikr
        val dhikr = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = glass(26)
            setPadding(dp(24), dp(6), dp(24), dp(6))
            pressable()
            setOnClickListener { dhikrShift++; refreshAll() }
        }
        dhikrAr = tv("", 31f, Color.WHITE, gravity = Gravity.CENTER).apply {
            typeface = Typeface.create("serif", Typeface.NORMAL)
            setLineSpacing(0f, 1.1f)
        }
        dhikrFr = tv("", 15f, 0xFFC9D4E2.toInt(), gravity = Gravity.CENTER)
        dhikr.addView(dhikrAr)
        dhikr.addView(dhikrFr)
        page.addView(dhikr, LinearLayout.LayoutParams(MATCH, 0, 0.85f).apply { topMargin = dp(10); bottomMargin = dp(10) })

        // shortcuts
        val tiles = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val items = listOf(
            Tile(CarIcons.icon(CarIcons.CAR, Color.WHITE), 0xFF2563EB.toInt(), 0xFF4F46E5.toInt(), "Android Auto") { onOpenAa() },
            Tile(CarIcons.icon(CarIcons.PLAY, Color.WHITE), 0xFFDC2626.toInt(), 0xFF991B1B.toInt(), "YouTube") { showPage(ytPage) },
            Tile(CarIcons.icon(CarIcons.TV, Color.WHITE), 0xFFEA580C.toInt(), 0xFFB45309.toInt(), "Yacine TV") { launchByLabel("yacine", "Yacine TV") },
            Tile(CarIcons.icon(CarIcons.RADIO, Color.WHITE), 0xFF9333EA.toInt(), 0xFFDB2777.toInt(), "Radio") { showPage(radioPage) },
            Tile(CarIcons.mosque(Color.WHITE), 0xFFD97706.toInt(), 0xFFA16207.toInt(), "Prière") { showPage(prayerPage) },
        )
        for ((i, t) in items.withIndex()) {
            tiles.addView(tileView(t), LinearLayout.LayoutParams(0, MATCH, 1f).apply { if (i > 0) marginStart = dp(10) })
        }
        page.addView(tiles, LinearLayout.LayoutParams(MATCH, 0, 1.15f))
        hintTv = tv("", 13f, AMBER, gravity = Gravity.CENTER)
        page.addView(hintTv, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(2) })
        return page
    }

    private fun buildPrayer(): View {
        val page = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(16), dp(22), dp(16))
            background = GeoPatternDrawable(0xFF0A3B30.toInt(), 0xFF09182B.toInt(), 0x2EF3D9A4)
        }
        val header = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(backButton(), LinearLayout.LayoutParams(dp(46), dp(46)))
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
            val time = tv("--:--", 30f, Color.WHITE, bold = true, gravity = Gravity.CENTER)
            cell.addView(tv(p.ar, 28f, GOLD, gravity = Gravity.CENTER).apply { typeface = Typeface.create("serif", Typeface.BOLD) })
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
            setPadding(dp(22), dp(14), dp(22), dp(14))
        }
        val header = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(backButton(), LinearLayout.LayoutParams(dp(46), dp(46)))
        header.addView(tv("Radio", 24f, Color.WHITE, bold = true).apply { setPadding(dp(14), 0, 0, 0) })
        page.addView(header)

        // now playing + controls
        val now = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = glass(24)
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        now.addView(badge(CarIcons.icon(CarIcons.RADIO, Color.WHITE), 0xFFA855F7.toInt(), 0xFFEC4899.toInt(), 52),
            LinearLayout.LayoutParams(dp(52), dp(52)))
        val names = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(10), 0) }
        rNowName = tv("", 19f, Color.WHITE, bold = true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        rNowStatus = tv("", 13f, MUTED).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        names.addView(rNowName)
        names.addView(rNowStatus)
        now.addView(names, LinearLayout.LayoutParams(0, WRAP, 1f))

        now.addView(roundButton(CarIcons.PREV, 44) { RadioPlayer.previous(context) }, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(8) })
        val playBtn = FrameLayout(context).apply {
            pressable()
            setOnClickListener { RadioPlayer.togglePause() }
        }
        rPlayIcon = ImageView(context)
        playBtn.addView(rPlayIcon, FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER))
        this.playBtn = playBtn
        now.addView(playBtn, LinearLayout.LayoutParams(dp(56), dp(56)).apply { marginEnd = dp(8) })
        now.addView(roundButton(CarIcons.NEXT, 44) { RadioPlayer.next(context) }, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(8) })
        now.addView(roundButton(CarIcons.STOP, 44) { RadioPlayer.stop() }, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(14) })

        val playlist = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = gradient(0xFFF59E0B.toInt(), 0xFFEAB308.toInt(), 24)
            setPadding(dp(16), 0, dp(18), 0)
            pressable()
            setOnClickListener { RadioPlayer.startPlaylist(context) }
        }
        playlist.addView(ImageView(context).apply { setImageDrawable(CarIcons.icon(CarIcons.STAR, 0xFF1F1300.toInt())) },
            LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(8) })
        playlist.addView(tv("Playlist favoris", 15f, 0xFF1F1300.toInt(), bold = true))
        now.addView(playlist, LinearLayout.LayoutParams(WRAP, dp(48)))
        page.addView(now, LinearLayout.LayoutParams(MATCH, dp(84)).apply { topMargin = dp(10) })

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
            chips.addView(chip, LinearLayout.LayoutParams(WRAP, dp(40)).apply { marginEnd = dp(10) })
        }
        page.addView(chips, LinearLayout.LayoutParams(MATCH, dp(40)).apply { topMargin = dp(10); bottomMargin = dp(10) })

        // list + page buttons
        val listRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        rList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        rScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            addView(rList, ViewGroup.LayoutParams(MATCH, WRAP))
        }
        listRow.addView(rScroll, LinearLayout.LayoutParams(0, MATCH, 1f))
        val pager = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        pager.addView(roundButton(CarIcons.UP, 52) { rScroll.smoothScrollBy(0, -(rScroll.height * 8 / 10)) },
            LinearLayout.LayoutParams(dp(52), dp(52)).apply { bottomMargin = dp(12) })
        pager.addView(roundButton(CarIcons.DOWN, 52) { rScroll.smoothScrollBy(0, rScroll.height * 8 / 10) },
            LinearLayout.LayoutParams(dp(52), dp(52)))
        listRow.addView(pager, LinearLayout.LayoutParams(dp(66), MATCH))
        page.addView(listRow, LinearLayout.LayoutParams(MATCH, 0, 1f))
        return page
    }

    // ------------------------------------------------------------------ YouTube

    private fun buildYoutube(): View {
        val page = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        val bar = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        bar.addView(backButton(), LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(10) })
        bar.addView(roundButton(CarIcons.CHEVRON_LEFT, 46) { web?.let { if (it.canGoBack()) it.goBack() } },
            LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(10) })
        bar.addView(roundButton(CarIcons.REFRESH, 46) { web?.reload() },
            LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(10) })
        bar.addView(tv("YouTube", 20f, Color.WHITE, bold = true).apply { setPadding(dp(8), 0, 0, 0) })
        bar.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        val search = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = gradient(0xFFDC2626.toInt(), 0xFF991B1B.toInt(), 24)
            setPadding(dp(18), 0, dp(20), 0)
            pressable()
            setOnClickListener { ytKeyboard.visibility = if (ytKeyboard.visibility == View.VISIBLE) View.GONE else View.VISIBLE }
        }
        search.addView(ImageView(context).apply { setImageDrawable(CarIcons.icon(CarIcons.SEARCH, Color.WHITE)) },
            LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(8) })
        search.addView(tv("Rechercher", 16f, Color.WHITE, bold = true))
        bar.addView(search, LinearLayout.LayoutParams(WRAP, dp(46)))
        page.addView(bar, LinearLayout.LayoutParams(MATCH, dp(46)).apply { bottomMargin = dp(10) })

        ytContainer = FrameLayout(context).apply { background = glass(18) }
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
        w.webViewClient = WebViewClient()
        w.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                fullscreenCallback = callback
                fullscreenHolder.removeAllViews()
                fullscreenHolder.addView(view, FrameLayout.LayoutParams(MATCH, MATCH))
                fullscreenHolder.visibility = View.VISIBLE
            }

            override fun onHideCustomView() {
                fullscreenHolder.removeAllViews()
                fullscreenHolder.visibility = View.GONE
                fullscreenCallback?.onCustomViewHidden()
                fullscreenCallback = null
            }
        }
        ytContainer.addView(w, 0, FrameLayout.LayoutParams(MATCH, MATCH))
        w.loadUrl("https://m.youtube.com/")
        web = w
        return w
    }

    /** On-screen keyboard (the car has none): AZERTY or Arabic, then Rechercher. */
    private fun buildKeyboard(): View {
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(0xF2101826.toInt())
                cornerRadii = floatArrayOf(dp(18).toFloat(), dp(18).toFloat(), dp(18).toFloat(), dp(18).toFloat(), 0f, 0f, 0f, 0f)
            }
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        ytQueryTv = tv("", 20f, Color.WHITE).apply {
            background = glass(14)
            setPadding(dp(14), 0, dp(14), 0)
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.START
        }
        panel.addView(ytQueryTv, LinearLayout.LayoutParams(MATCH, dp(44)).apply { bottomMargin = dp(8) })
        ytKeys = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        panel.addView(ytKeys, LinearLayout.LayoutParams(MATCH, WRAP))
        rebuildKeys()
        return panel
    }

    private fun rebuildKeys() {
        ytKeys.removeAllViews()
        val rows = if (ytArabic) {
            listOf("ضصثقفغعهخحجد", "شسيبلاتنمكط", "ئءؤرىةوزظذ")
        } else {
            listOf("1234567890", "azertyuiop", "qsdfghjklm", "wxcvbn'-.")
        }
        for (r in rows) {
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            for (ch in r) {
                row.addView(keyText(ch.toString()) { typeKey(ch.toString()) }, LinearLayout.LayoutParams(0, MATCH, 1f).apply {
                    marginStart = dp(3); marginEnd = dp(3)
                })
            }
            ytKeys.addView(row, LinearLayout.LayoutParams(MATCH, dp(42)).apply { bottomMargin = dp(6) })
        }
        val last = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val m = dp(3)
        last.addView(keyText(if (ytArabic) "ABC" else "عربي") { ytArabic = !ytArabic; rebuildKeys() },
            LinearLayout.LayoutParams(0, MATCH, 1.4f).apply { marginStart = m; marginEnd = m })
        last.addView(keyText("espace") { typeKey(" ") }, LinearLayout.LayoutParams(0, MATCH, 4f).apply { marginStart = m; marginEnd = m })
        last.addView(keyIcon(CarIcons.BACKSPACE) { if (ytQuery.isNotEmpty()) { ytQuery = ytQuery.dropLast(1); ytQueryTv.text = ytQuery } },
            LinearLayout.LayoutParams(0, MATCH, 1.4f).apply { marginStart = m; marginEnd = m })
        last.addView(keyText("Rechercher", accentFill = true) { ytSearch() },
            LinearLayout.LayoutParams(0, MATCH, 2.4f).apply { marginStart = m; marginEnd = m })
        ytKeys.addView(last, LinearLayout.LayoutParams(MATCH, dp(46)))
    }

    private fun typeKey(c: String) {
        if (ytQuery.length < 80) ytQuery += c
        ytQueryTv.text = ytQuery
    }

    private fun ytSearch() {
        val q = ytQuery.trim()
        if (q.isEmpty()) return
        ensureWeb().loadUrl("https://m.youtube.com/results?search_query=" + URLEncoder.encode(q, "UTF-8"))
        ytKeyboard.visibility = View.GONE
    }

    private fun keyText(label: String, accentFill: Boolean = false, onClick: () -> Unit): View =
        tv(label, 19f, Color.WHITE, bold = accentFill, gravity = Gravity.CENTER).apply {
            background = if (accentFill) gradient(0xFFDC2626.toInt(), 0xFF991B1B.toInt(), 12) else glass(12)
            pressable()
            setOnClickListener { onClick() }
        }

    private fun keyIcon(svg: String, onClick: () -> Unit): View = FrameLayout(context).apply {
        background = glass(12)
        pressable()
        setOnClickListener { onClick() }
        addView(ImageView(context).apply { setImageDrawable(CarIcons.icon(svg, Color.WHITE)) },
            FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
    }

    // ------------------------------------------------------------------ helpers

    private class Tile(val icon: Drawable, val c1: Int, val c2: Int, val label: String, val onClick: () -> Unit)

    private fun tileView(t: Tile): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        background = glass(26)
        pressable()
        setOnClickListener { t.onClick() }
        addView(badge(t.icon, t.c1, t.c2, 60), LinearLayout.LayoutParams(dp(60), dp(60)))
        addView(tv(t.label, 17f, TEXT, bold = true, gravity = Gravity.CENTER), LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(8) })
    }

    private fun launchByLabel(needle: String, name: String) {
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

    private fun backButton(): View = roundButton(CarIcons.BACK, 46) { showPage(homePage) }

    private fun roundButton(svg: String, sizeDp: Int, onClick: () -> Unit): View = FrameLayout(context).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0x24FFFFFF)
            setStroke(dp(1), 0x33FFFFFF)
        }
        pressable()
        setOnClickListener { onClick() }
        addView(ImageView(context).apply { setImageDrawable(CarIcons.icon(svg, Color.WHITE)) },
            FrameLayout.LayoutParams(dp(sizeDp * 5 / 9), dp(sizeDp * 5 / 9), Gravity.CENTER))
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
        val (c1, c2) = palette[Math.floorMod(name.hashCode(), palette.size)]
        val letter = name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "♪"
        return tv(letter, (sizeDp * 0.42f), Color.WHITE, bold = true, gravity = Gravity.CENTER).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c1, c2)).apply { shape = GradientDrawable.OVAL }
        }
    }

    /** Dims a view while it is touched, so taps on the car screen feel answered. */
    @SuppressLint("ClickableViewAccessibility")
    private fun View.pressable() {
        setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.alpha = 0.72f
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.alpha = 1f
            }
            false
        }
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun glass(radiusDp: Int): GradientDrawable = GradientDrawable().apply {
        setColor(0x66000000)
        cornerRadius = dp(radiusDp).toFloat()
        setStroke(dp(1), 0x26FFFFFF)
    }

    private fun gradient(c1: Int, c2: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c1, c2)).apply { cornerRadius = dp(radiusDp).toFloat() }

    private fun tv(text: String, size: Float, color: Int, bold: Boolean = false, gravity: Int = Gravity.START) =
        TextView(context).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            this.gravity = gravity
            if (bold) typeface = Typeface.DEFAULT_BOLD
            includeFontPadding = false
        }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        val TEXT = Color.parseColor("#E8F1F2")
        val MUTED = Color.parseColor("#93A4B8")
        val AMBER = Color.parseColor("#FBBF24")
        val GOLD = Color.parseColor("#E8C27A")
    }
}
