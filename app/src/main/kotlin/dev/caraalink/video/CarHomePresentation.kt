package dev.caraalink.video

import android.app.Presentation
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.caraalink.home.Adhkar
import dev.caraalink.home.AppLauncher
import dev.caraalink.home.HijriDate
import dev.caraalink.home.HomeRepository
import dev.caraalink.home.Prayer
import dev.caraalink.home.PrayerCalc
import dev.caraalink.home.RadioPlayer
import dev.caraalink.home.WeatherApi
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * The car's own home screen (shown when Android Auto is not on screen): clock, weather,
 * next prayer, a dhikr, and shortcuts. Pages: home, prayer times, radio.
 * Everything is plain views so the car's touch events reach it like on any screen.
 */
class CarHomePresentation(
    context: Context,
    display: Display,
    private val onOpenAa: () -> Unit,
    private val onLaunchApp: (String) -> Unit,
) : Presentation(context, display) {

    private val ui = Handler(Looper.getMainLooper())
    private val repo = HomeRepository(context)
    private val density = context.resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    private lateinit var homePage: View
    private lateinit var prayerPage: View
    private lateinit var radioPage: View

    // home
    private lateinit var statusTv: TextView
    private lateinit var clockTv: TextView
    private lateinit var dateTv: TextView
    private lateinit var hijriTv: TextView
    private lateinit var wCity: TextView
    private lateinit var wTemp: TextView
    private lateinit var wDesc: TextView
    private lateinit var wExtra: TextView
    private lateinit var pName: TextView
    private lateinit var pTime: TextView
    private lateinit var pIn: TextView
    private lateinit var dhikrAr: TextView
    private lateinit var dhikrFr: TextView
    private lateinit var hintTv: TextView

    // prayer page
    private lateinit var ppCity: TextView
    private lateinit var ppDate: TextView
    private lateinit var ppNext: TextView
    private val ppCells = HashMap<Prayer, Pair<LinearLayout, TextView>>()

    // radio page
    private lateinit var rNow: TextView
    private lateinit var rPlayPause: TextView
    private lateinit var rList: LinearLayout
    private var favoritesOnly = false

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
        val root = FrameLayout(context).apply { setBackgroundColor(BG) }
        homePage = buildHome()
        prayerPage = buildPrayer()
        radioPage = buildRadio()
        for (p in listOf(homePage, prayerPage, radioPage)) {
            root.addView(p, FrameLayout.LayoutParams(-1, -1))
        }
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
        super.onStop()
    }

    private fun refreshDataAsync() {
        Thread { repo.refresh(); ui.post { refreshAll() } }.start()
    }

    private fun showPage(p: View) {
        for (v in listOf(homePage, prayerPage, radioPage)) v.visibility = if (v === p) View.VISIBLE else View.GONE
        if (p === radioPage) refreshRadio()
    }

    // ---------------------------------------------------------------- refresh

    private fun refreshAll() {
        val now = Date()
        val fr = Locale.FRENCH
        clockTv.text = SimpleDateFormat("HH:mm", fr).format(now)
        val dateText = SimpleDateFormat("EEEE d MMMM yyyy", fr).format(now)
        val hijri = HijriDate.format()
        dateTv.text = dateText
        hijriTv.text = hijri
        val bat = repo.batteryPercent()
        statusTv.text = if (bat >= 0) "Connecté  ·  Batterie $bat %" else "Connecté"

        val d = Adhkar.current()
        dhikrAr.text = d.ar
        dhikrFr.text = d.fr

        val place = repo.place
        val w = repo.weather
        wCity.text = place?.city ?: if (place == null) "Position inconnue" else "Ma position"
        if (w != null) {
            val (label, emoji) = WeatherApi.describe(w.code)
            wTemp.text = "$emoji  ${w.temp}°"
            wDesc.text = "$label · ressenti ${w.feels}°"
            wExtra.text = "Max ${w.max}° · Min ${w.min}°\nVent ${w.windKmh} km/h · Humidité ${w.humidity} %"
        } else {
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
                cell.first.background = if (p == next.prayer) rounded(HIGHLIGHT, 16) else rounded(Color.argb(40, 255, 255, 255), 16)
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
        rNow.text = if (cur == null) "Aucune lecture" else "${cur.name}  ·  ${RadioPlayer.status}" +
            if (RadioPlayer.playlistMode) "  ·  playlist favoris" else ""
        rPlayPause.text = if (RadioPlayer.playing) "⏸" else "▶"
        rList.removeAllViews()
        val all = RadioPlayer.stations(c)
        val shown = if (favoritesOnly) all.filter { RadioPlayer.isFavorite(c, it) } else all
        if (shown.isEmpty()) {
            val msg = if (all.isEmpty()) {
                "Aucune station.\nAjoutez-les dans le fichier radio.txt du téléphone :\n" +
                    "Android/data/${c.packageName}/files/radio.txt\n(une ligne par station : Nom|URL du flux)"
            } else "Aucun favori pour le moment."
            rList.addView(tv(msg, 16f, MUTED, gravity = Gravity.CENTER).apply { setPadding(dp(16), dp(24), dp(16), dp(24)) })
            return
        }
        for (s in shown) {
            val fav = RadioPlayer.isFavorite(c, s)
            val isCur = cur?.url == s.url
            val row = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = rounded(if (isCur) HIGHLIGHT_SOFT else SURFACE, 14)
                setPadding(dp(16), 0, dp(8), 0)
                setOnClickListener { RadioPlayer.play(c, s, playlist = false) }
            }
            row.addView(tv(s.name, 20f, TEXT, bold = isCur), LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(
                tv(if (fav) "★" else "☆", 30f, if (fav) AMBER else MUTED, gravity = Gravity.CENTER).apply {
                    setOnClickListener { RadioPlayer.toggleFavorite(c, s) }
                },
                LinearLayout.LayoutParams(dp(64), dp(56)),
            )
            rList.addView(row, LinearLayout.LayoutParams(-1, dp(60)).apply { bottomMargin = dp(8) })
        }
    }

    // ---------------------------------------------------------------- pages

    private fun buildHome(): View {
        val page = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }

        // top row: clock | weather | next prayer
        val top = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }

        val clockCol = column(Gravity.CENTER_VERTICAL, 12).apply { setPadding(dp(16), dp(6), dp(8), dp(6)) }
        statusTv = tv("", 14f, MUTED)
        clockTv = tv("--:--", 72f, TEXT, bold = true)
        dateTv = tv("", 17f, TEXT, bold = true)
        hijriTv = tv("", 14f, MUTED)
        for (v in listOf(statusTv, clockTv, dateTv, hijriTv)) clockCol.addView(v)
        top.addView(clockCol, LinearLayout.LayoutParams(0, -1, 1.3f))

        val weatherCol = column(Gravity.CENTER_VERTICAL, 12).apply {
            background = rounded(SURFACE, 18)
            setPadding(dp(16), dp(8), dp(16), dp(8))
        }
        wCity = tv("", 15f, TEXT, bold = true)
        wTemp = tv("", 40f, TEXT, bold = true)
        wDesc = tv("", 14f, TEXT)
        wExtra = tv("", 12f, MUTED)
        for (v in listOf(wCity, wTemp, wDesc, wExtra)) weatherCol.addView(v)
        top.addView(weatherCol, LinearLayout.LayoutParams(0, -1, 1f).apply { marginStart = dp(8); marginEnd = dp(8) })

        val prayerCol = column(Gravity.CENTER_VERTICAL, 12).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF16A34A.toInt(), 0xFF0EA5E9.toInt())).apply {
                cornerRadius = dp(18).toFloat()
            }
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setOnClickListener { showPage(prayerPage) }
        }
        pName = tv("", 30f, Color.WHITE, bold = true)
        pTime = tv("", 22f, Color.WHITE, bold = true)
        pIn = tv("", 14f, Color.WHITE)
        prayerCol.addView(tv("Prochaine prière", 13f, Color.WHITE))
        prayerCol.addView(pName)
        prayerCol.addView(pTime)
        prayerCol.addView(pIn)
        prayerCol.addView(tv("Tous les horaires ›", 13f, Color.WHITE, bold = true, gravity = Gravity.END))
        top.addView(prayerCol, LinearLayout.LayoutParams(0, -1, 1f))
        page.addView(top, LinearLayout.LayoutParams(-1, 0, 1.6f))

        // dhikr
        val dhikr = column(Gravity.CENTER, 12).apply {
            background = rounded(SURFACE, 18)
            setPadding(dp(20), dp(6), dp(20), dp(6))
        }
        dhikrAr = tv("", 24f, TEXT, gravity = Gravity.CENTER)
        dhikrFr = tv("", 12f, MUTED, gravity = Gravity.CENTER)
        dhikr.addView(dhikrAr)
        dhikr.addView(dhikrFr)
        page.addView(dhikr, LinearLayout.LayoutParams(-1, 0, 0.9f).apply { topMargin = dp(8); bottomMargin = dp(8) })

        // shortcuts
        hintTv = tv("", 13f, AMBER, gravity = Gravity.CENTER)
        val tiles = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val items = listOf(
            Triple("🚘", "Android Auto") { onOpenAa() },
            // Google Maps runs inside Android Auto, so Maps opens Android Auto.
            Triple("🗺️", "Maps") { onOpenAa() },
            Triple("📺", "Yacine TV") { launchByLabel("yacine", "Yacine TV") },
            Triple("📻", "Radio") { showPage(radioPage) },
            Triple("🕌", "Prière") { showPage(prayerPage) },
        )
        for ((i, item) in items.withIndex()) {
            tiles.addView(
                tile(item.first, item.second, item.third),
                LinearLayout.LayoutParams(0, -1, 1f).apply { if (i > 0) marginStart = dp(8) },
            )
        }
        page.addView(tiles, LinearLayout.LayoutParams(-1, 0, 1.1f))
        page.addView(hintTv, LinearLayout.LayoutParams(-1, -2))
        return page
    }

    private fun buildPrayer(): View {
        val page = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF0B3D2E.toInt(), 0xFF0A1F2A.toInt()))
        }
        page.addView(backButton(), LinearLayout.LayoutParams(dp(56), dp(56)))
        ppCity = tv("", 28f, Color.WHITE, bold = true, gravity = Gravity.CENTER)
        ppDate = tv("", 14f, Color.WHITE, gravity = Gravity.CENTER)
        ppNext = tv("", 18f, AMBER, gravity = Gravity.CENTER)
        page.addView(ppCity)
        page.addView(ppDate)
        page.addView(ppNext, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })

        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        for (p in Prayer.values()) {
            val cell = column(Gravity.CENTER, 0).apply { setPadding(dp(4), dp(8), dp(4), dp(8)) }
            val time = tv("--:--", 24f, Color.WHITE, bold = true, gravity = Gravity.CENTER)
            cell.addView(tv(p.ar, 20f, AMBER, bold = true, gravity = Gravity.CENTER))
            cell.addView(tv(p.fr, 13f, Color.WHITE, gravity = Gravity.CENTER))
            cell.addView(time)
            ppCells[p] = Pair(cell, time)
            row.addView(cell, LinearLayout.LayoutParams(0, -1, 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
        }
        page.addView(row, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(14); bottomMargin = dp(40) })
        return page
    }

    private fun buildRadio(): View {
        val page = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        val header = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(backButton(), LinearLayout.LayoutParams(dp(56), dp(56)))
        rNow = tv("", 18f, TEXT, bold = true).apply { setPadding(dp(12), 0, dp(12), 0) }
        header.addView(rNow, LinearLayout.LayoutParams(0, -2, 1f))
        page.addView(header)

        val controls = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        fun ctl(text: String, w: Int, onClick: () -> Unit): TextView =
            tv(text, 24f, TEXT, bold = true, gravity = Gravity.CENTER).apply {
                background = rounded(SURFACE, 14)
                setOnClickListener { onClick() }
            }.also { controls.addView(it, LinearLayout.LayoutParams(dp(w), dp(56)).apply { marginEnd = dp(8) }) }
        ctl("⏮", 72) { RadioPlayer.previous(context) }
        rPlayPause = ctl("▶", 72) { RadioPlayer.togglePause() }
        ctl("⏭", 72) { RadioPlayer.next(context) }
        ctl("⏹", 72) { RadioPlayer.stop() }
        ctl("★ Playlist favoris", 220) { RadioPlayer.startPlaylist(context) }
        val filter = ctl("Tout", 96) {}
        filter.setOnClickListener {
            favoritesOnly = !favoritesOnly
            filter.text = if (favoritesOnly) "Favoris" else "Tout"
            refreshRadio()
        }
        page.addView(controls, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8); bottomMargin = dp(10) })

        rList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(context).apply { addView(rList, ViewGroup.LayoutParams(-1, -2)) }
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        return page
    }

    // ---------------------------------------------------------------- helpers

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

    private fun backButton(): TextView =
        tv("‹", 36f, Color.WHITE, bold = true, gravity = Gravity.CENTER).apply {
            background = rounded(Color.argb(60, 255, 255, 255), 28)
            setOnClickListener { showPage(homePage) }
        }

    private fun tile(emoji: String, label: String, onClick: () -> Unit): View =
        column(Gravity.CENTER, 0).apply {
            background = rounded(SURFACE_TILE, 18)
            setOnClickListener { onClick() }
            addView(tv(emoji, 34f, TEXT, gravity = Gravity.CENTER))
            addView(tv(label, 16f, TEXT, bold = true, gravity = Gravity.CENTER))
        }

    private fun column(gravity: Int, padDp: Int) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        this.gravity = gravity
        setPadding(dp(padDp), dp(padDp), dp(padDp), dp(padDp))
    }

    private fun rounded(color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

    private fun tv(text: String, size: Float, color: Int, bold: Boolean = false, gravity: Int = Gravity.START) =
        TextView(context).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            this.gravity = gravity
            if (bold) setTypeface(typeface, Typeface.BOLD)
            includeFontPadding = false
        }

    private companion object {
        val BG = Color.parseColor("#0A0E12")
        val SURFACE = Color.parseColor("#141C24")
        val SURFACE_TILE = Color.parseColor("#1B2A33")
        val TEXT = Color.parseColor("#E8F1F2")
        val MUTED = Color.parseColor("#8AA3A8")
        val AMBER = Color.parseColor("#FBBF24")
        val HIGHLIGHT = Color.parseColor("#14B8A6")
        val HIGHLIGHT_SOFT = Color.parseColor("#0F5F58")
    }
}
