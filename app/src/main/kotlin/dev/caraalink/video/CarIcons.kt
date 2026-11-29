package dev.caraalink.video

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable

/**
 * Tiny SVG path reader (M L H V C S Z, absolute and relative) so icons are plain vector shapes:
 * no emoji, no image files, crisp at any size on the car screen.
 */
object SvgPath {
    private val token = Regex("[MmLlHhVvCcSsZz]|-?\\d*\\.?\\d+(?:[eE][-+]?\\d+)?")

    fun parse(d: String): Path {
        val p = Path()
        val t = token.findAll(d).map { it.value }.toList()
        var i = 0
        var cmd = ' '
        var x = 0f; var y = 0f; var sx = 0f; var sy = 0f; var lcx = 0f; var lcy = 0f
        fun n(): Float = t[i++].toFloat()
        while (i < t.size) {
            if (t[i][0].isLetter()) {
                cmd = t[i][0]; i++
                if (cmd == 'Z' || cmd == 'z') { p.close(); x = sx; y = sy; lcx = x; lcy = y; continue }
            }
            when (cmd) {
                'M' -> { x = n(); y = n(); p.moveTo(x, y); sx = x; sy = y; lcx = x; lcy = y; cmd = 'L' }
                'm' -> { x += n(); y += n(); p.moveTo(x, y); sx = x; sy = y; lcx = x; lcy = y; cmd = 'l' }
                'L' -> { x = n(); y = n(); p.lineTo(x, y); lcx = x; lcy = y }
                'l' -> { x += n(); y += n(); p.lineTo(x, y); lcx = x; lcy = y }
                'H' -> { x = n(); p.lineTo(x, y); lcx = x; lcy = y }
                'h' -> { x += n(); p.lineTo(x, y); lcx = x; lcy = y }
                'V' -> { y = n(); p.lineTo(x, y); lcx = x; lcy = y }
                'v' -> { y += n(); p.lineTo(x, y); lcx = x; lcy = y }
                'C' -> {
                    val x1 = n(); val y1 = n(); val x2 = n(); val y2 = n(); val ex = n(); val ey = n()
                    p.cubicTo(x1, y1, x2, y2, ex, ey); lcx = x2; lcy = y2; x = ex; y = ey
                }
                'c' -> {
                    val x1 = x + n(); val y1 = y + n(); val x2 = x + n(); val y2 = y + n(); val ex = x + n(); val ey = y + n()
                    p.cubicTo(x1, y1, x2, y2, ex, ey); lcx = x2; lcy = y2; x = ex; y = ey
                }
                'S' -> {
                    val x2 = n(); val y2 = n(); val ex = n(); val ey = n()
                    p.cubicTo(2 * x - lcx, 2 * y - lcy, x2, y2, ex, ey); lcx = x2; lcy = y2; x = ex; y = ey
                }
                's' -> {
                    val x2 = x + n(); val y2 = y + n(); val ex = x + n(); val ey = y + n()
                    p.cubicTo(2 * x - lcx, 2 * y - lcy, x2, y2, ex, ey); lcx = x2; lcy = y2; x = ex; y = ey
                }
                else -> i++ // unknown token: skip it rather than loop forever
            }
        }
        return p
    }
}

/** One coloured shape of an icon, drawn in a 24x24 box. */
class IconLayer(
    val path: Path,
    val color: Int,
    val evenOdd: Boolean = false,
    scale: Float = 1f, dx: Float = 0f, dy: Float = 0f,
) {
    constructor(svg: String, color: Int, evenOdd: Boolean = false, scale: Float = 1f, dx: Float = 0f, dy: Float = 0f) :
        this(SvgPath.parse(svg), color, evenOdd, scale, dx, dy)

    init {
        path.fillType = if (evenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
        if (scale != 1f || dx != 0f || dy != 0f) {
            val m = Matrix()
            m.postScale(scale, scale)
            m.postTranslate(dx, dy)
            path.transform(m)
        }
    }
}

class PathIcon(private val layers: List<IconLayer>) : Drawable() {
    constructor(svg: String, color: Int) : this(listOf(IconLayer(svg, color)))

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val s = minOf(b.width(), b.height()) / 24f
        canvas.save()
        canvas.translate(b.left + (b.width() - 24f * s) / 2f, b.top + (b.height() - 24f * s) / 2f)
        canvas.scale(s, s)
        for (l in layers) {
            paint.color = l.color
            canvas.drawPath(l.path, paint)
        }
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** Soft 8-point-star lattice (zellige style) used behind the prayer page. */
class GeoPatternDrawable(private val base1: Int, private val base2: Int, private val line: Int) : Drawable() {
    private val bg = Paint()
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = line }

    override fun draw(canvas: Canvas) {
        val b = bounds
        bg.shader = android.graphics.LinearGradient(
            b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(),
            base1, base2, android.graphics.Shader.TileMode.CLAMP,
        )
        canvas.drawRect(b, bg)
        val cell = b.height() / 4.2f
        stroke.strokeWidth = maxOf(1f, cell / 70f)
        val half = cell * 0.30f
        var cy = b.top.toFloat() + cell / 2f
        var row = 0
        while (cy < b.bottom + cell) {
            var cx = b.left.toFloat() + (if (row % 2 == 0) cell / 2f else 0f)
            while (cx < b.right + cell) {
                canvas.save()
                canvas.translate(cx, cy)
                canvas.drawRect(-half, -half, half, half, stroke)
                canvas.rotate(45f)
                canvas.drawRect(-half, -half, half, half, stroke)
                canvas.restore()
                cx += cell
            }
            cy += cell / 2f
            row++
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}

object CarIcons {
    const val CAR = "M18.92,6.01C18.72,5.42 18.16,5 17.5,5h-11c-0.66,0 -1.21,0.42 -1.42,1.01L3,12v8c0,0.55 0.45,1 1,1h1c0.55,0 1,-0.45 1,-1v-1h12v1c0,0.55 0.45,1 1,1h1c0.55,0 1,-0.45 1,-1v-8l-2.08,-5.99zM6.5,16c-0.83,0 -1.5,-0.67 -1.5,-1.5S5.67,13 6.5,13s1.5,0.67 1.5,1.5S7.33,16 6.5,16zM17.5,16c-0.83,0 -1.5,-0.67 -1.5,-1.5s0.67,-1.5 1.5,-1.5 1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5zM5,11l1.5,-4.5h11L19,11H5z"
    const val MAP = "M20.5,3l-0.16,0.03L15,5.1 9,3 3.36,4.9c-0.21,0.07 -0.36,0.25 -0.36,0.48V20.5c0,0.28 0.22,0.5 0.5,0.5l0.16,-0.03L9,18.9l6,2.1 5.64,-1.9c0.21,-0.07 0.36,-0.25 0.36,-0.48V3.5c0,-0.28 -0.22,-0.5 -0.5,-0.5zM15,19l-6,-2.11V5l6,2.11V19z"
    const val CALENDAR = "M19,4h-1V2h-2v2H8V2H6v2H5C3.9,4 3,4.9 3,6v14c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2V6c0,-1.1 -0.9,-2 -2,-2zM19,20H5V9h14v11zM7,11h4v4H7zM13,11h4v2h-4zM13,15h4v2h-4z"
    const val TV = "M21,3H3c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h5v2h8v-2h5c1.1,0 1.99,-0.9 1.99,-2L23,5c0,-1.1 -0.9,-2 -2,-2zM21,17H3V5h18v12z"
    const val RADIO = "M3.24,6.15C2.51,6.43 2,7.17 2,8v12c0,1.1 0.89,2 2,2h16c1.11,0 2,-0.9 2,-2V8c0,-1.11 -0.89,-2 -2,-2H8.3l8.26,-3.34L15.88,1 3.24,6.15zM7,20c-1.66,0 -3,-1.34 -3,-3s1.34,-3 3,-3 3,1.34 3,3 -1.34,3 -3,3zM20,12h-2v-2h-2v2H4V8h16v4z"
    const val MOON = "M12,3c-4.97,0 -9,4.03 -9,9s4.03,9 9,9 9,-4.03 9,-9c0,-0.46 -0.04,-0.92 -0.1,-1.36 -0.98,1.37 -2.58,2.26 -4.4,2.26 -2.98,0 -5.4,-2.42 -5.4,-5.4 0,-1.81 0.89,-3.42 2.26,-4.4C12.92,3.04 12.46,3 12,3z"
    const val PLAY = "M8,5v14l11,-7z"
    const val PAUSE = "M6,19h4V5H6v14zm8,-14v14h4V5h-4z"
    const val NEXT = "M6,18l8.5,-6L6,6v12zM16,6v12h2V6h-2z"
    const val PREV = "M6,6h2v12H6zm3.5,6l8.5,6V6z"
    const val STOP = "M6,6h12v12H6z"
    const val STAR = "M12,17.27L18.18,21l-1.64,-7.03L22,9.24l-7.19,-0.61L12,2 9.19,8.63 2,9.24l5.46,4.73L5.82,21z"
    const val STAR_OUTLINE = "M22,9.24l-7.19,-0.62L12,2 9.19,8.63 2,9.24l5.46,4.73L5.82,21 12,17.27 18.18,21l-1.63,-7.03L22,9.24zM12,15.4l-3.76,2.27 1,-4.28 -3.32,-2.88 4.38,-0.38L12,6.1l1.71,4.04 4.38,0.38 -3.32,2.88 1,4.28L12,15.4z"
    const val BACK = "M20,11H7.83l5.59,-5.59L12,4l-8,8 8,8 1.41,-1.41L7.83,13H20v-2z"
    const val UP = "M7.41,15.41L12,10.83l4.59,4.58L18,14l-6,-6 -6,6z"
    const val DOWN = "M16.59,8.59L12,13.17 7.41,8.59 6,10l6,6 6,-6z"
    const val CHEVRON_RIGHT = "M8.59,16.59L13.17,12 8.59,7.41 10,6l6,6 -6,6z"
    const val CHEVRON_LEFT = "M15.41,16.59L10.83,12l4.58,-4.59L14,6l-6,6 6,6 1.41,-1.41z"
    const val REFRESH = "M17.65,6.35C16.2,4.9 14.21,4 12,4c-4.42,0 -7.99,3.58 -7.99,8s3.57,8 7.99,8c3.73,0 6.84,-2.55 7.73,-6h-2.08c-0.82,2.33 -3.04,4 -5.65,4 -3.31,0 -6,-2.69 -6,-6s2.69,-6 6,-6c1.66,0 3.14,0.69 4.22,1.78L13,11h7V4l-2.35,2.35z"
    const val SEARCH = "M15.5,14h-0.79l-0.28,-0.27C15.41,12.59 16,11.11 16,9.5 16,5.91 13.09,3 9.5,3S3,5.91 3,9.5 5.91,16 9.5,16c1.61,0 3.09,-0.59 4.23,-1.57l0.27,0.28v0.79l5,4.99L20.49,19l-4.99,-5zM9.5,14C7.01,14 5,11.99 5,9.5S7.01,5 9.5,5 14,7.01 14,9.5 11.99,14 9.5,14z"
    const val BACKSPACE = "M22,3H7c-0.69,0 -1.23,0.35 -1.59,0.88L0,12l5.41,8.11c0.36,0.53 0.9,0.89 1.59,0.89h15c1.1,0 2,-0.9 2,-2V5c0,-1.1 -0.9,-2 -2,-2zM19,15.59L17.59,17 14,13.41 10.41,17 9,15.59 12.59,12 9,8.41 10.41,7 14,10.59 17.59,7 19,8.41 15.41,12 19,15.59z"
    const val PHONE = "M6.62,10.79c1.44,2.83 3.76,5.14 6.59,6.59l2.2,-2.2c0.27,-0.27 0.67,-0.36 1.02,-0.24 1.12,0.37 2.33,0.57 3.57,0.57 0.55,0 1,0.45 1,1V20c0,0.55 -0.45,1 -1,1 -9.39,0 -17,-7.61 -17,-17 0,-0.55 0.45,-1 1,-1h3.5c0.55,0 1,0.45 1,1 0,1.25 0.2,2.45 0.57,3.57 0.11,0.35 0.03,0.74 -0.25,1.02l-2.2,2.2z"
    const val CALL_END = "M12,9c-1.6,0 -3.15,0.25 -4.6,0.72v3.1c0,0.39 -0.23,0.74 -0.56,0.9 -0.98,0.49 -1.87,1.12 -2.66,1.85 -0.18,0.18 -0.43,0.28 -0.7,0.28 -0.28,0 -0.53,-0.11 -0.71,-0.29L0.29,13.08c-0.18,-0.17 -0.29,-0.42 -0.29,-0.7 0,-0.28 0.11,-0.53 0.29,-0.71C3.34,8.78 7.46,7 12,7s8.66,1.78 11.71,4.67c0.18,0.18 0.29,0.43 0.29,0.71 0,0.28 -0.11,0.53 -0.29,0.71l-2.48,2.48c-0.18,0.18 -0.43,0.29 -0.71,0.29 -0.27,0 -0.52,-0.11 -0.7,-0.28 -0.79,-0.74 -1.69,-1.36 -2.67,-1.85 -0.33,-0.16 -0.56,-0.5 -0.56,-0.9v-3.1C15.15,9.25 13.6,9 12,9z"
    const val HOME = "M10,20v-6h4v6h5v-8h3L12,3 2,12h3v8z"
    const val CLOSE = "M19,6.41L17.59,5 12,10.59 6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 12,13.41 17.59,19 19,17.59 13.41,12z"
    const val PALETTE = "M12,2C6.49,2 2,6.49 2,12s4.49,10 10,10c1.38,0 2.5,-1.12 2.5,-2.5 0,-0.61 -0.23,-1.2 -0.64,-1.67 -0.08,-0.1 -0.13,-0.21 -0.13,-0.33 0,-0.28 0.22,-0.5 0.5,-0.5H16c3.31,0 6,-2.69 6,-6 0,-4.96 -4.49,-9 -10,-9zM6.5,12c-0.83,0 -1.5,-0.67 -1.5,-1.5S5.67,9 6.5,9 8,9.67 8,10.5 7.33,12 6.5,12zM9.5,8C8.67,8 8,7.33 8,6.5S8.67,5 9.5,5s1.5,0.67 1.5,1.5S10.33,8 9.5,8zM14.5,8c-0.83,0 -1.5,-0.67 -1.5,-1.5S13.67,5 14.5,5s1.5,0.67 1.5,1.5S15.33,8 14.5,8zM17.5,12c-0.83,0 -1.5,-0.67 -1.5,-1.5S16.67,9 17.5,9s1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5z"
    const val SETTINGS = "M19.14,12.94c.04-.31.06-.63.06-.94s-.02-.63-.07-.94l2.03-1.58a.5.5 0 0 0 .12-.64l-1.92-3.32a.5.5 0 0 0-.61-.22l-2.39.96a7.1 7.1 0 0 0-1.63-.94l-.36-2.54A.49.49 0 0 0 13.88,2h-3.76a.49.49 0 0 0-.49.42L9.27,4.96c-.59.23-1.14.55-1.63.94l-2.39-.96a.5.5 0 0 0-.61.22L2.72,8.48a.5.5 0 0 0 .12.64l2.03,1.58a6.3 6.3 0 0 0 0,1.88l-2.03,1.58a.5.5 0 0 0-.12.64l1.92,3.32c.12.21.37.3.61.22l2.39-.96c.49.39 1.04.71 1.63.94l.36,2.54c.04.24.24.42.49.42h3.76c.25,0 .45-.18.49-.42l.36-2.54c.59-.23 1.14-.55 1.63-.94l2.39.96c.24.08.49-.01.61-.22l1.92-3.32a.5.5 0 0 0-.12-.64zM12,15.5A3.5,3.5 0 1 1 12,8.5a3.5,3.5 0 0 1 0,7z"
    const val MUSIC = "M12,3v10.55A4,4 0 1 0 14,17V7h6V3h-8z"
    private const val SUN = "M6.76,4.84l-1.8,-1.79 -1.41,1.41 1.79,1.79 1.42,-1.41zM4,10.5H1v2h3v-2zM13,0.55h-2V3.5h2V0.55zM20.45,4.46l-1.41,-1.41 -1.79,1.79 1.41,1.41 1.79,-1.79zM17.24,18.16l1.79,1.8 1.41,-1.41 -1.8,-1.79 -1.4,1.4zM20,10.5v2h3v-2h-3zM12,5.5c-3.31,0 -6,2.69 -6,6s2.69,6 6,6 6,-2.69 6,-6 -2.69,-6 -6,-6zM11,22.45h2V19.5h-2v2.95zM3.55,18.54l1.41,1.41 1.79,-1.8 -1.41,-1.41 -1.79,1.8z"
    private const val CLOUD = "M19.35,10.04C18.67,6.59 15.64,4 12,4 9.11,4 6.6,5.64 5.35,8.04 2.34,8.36 0,10.91 0,14c0,3.31 2.69,6 6,6h13c2.76,0 5,-2.24 5,-5 0,-2.64 -2.05,-4.78 -4.65,-4.96z"
    private const val BOLT = "M12.9,12 L9,18.2 h2.7 l-1.1,4.3 4.3,-6.4 h-2.7 l1.2,-4.1z"

    private const val SUN_COLOR = 0xFFFBBF24.toInt()
    private const val CLOUD_COLOR = 0xFFE2E8F0.toInt()
    private const val RAIN_COLOR = 0xFF60A5FA.toInt()

    fun icon(svg: String, color: Int): Drawable = PathIcon(svg, color)

    fun mosque(color: Int): Drawable = PathIcon(
        listOf(
            IconLayer("M12,3.5 C16.2,3.5 18.5,7 18.5,11 L5.5,11 C5.5,7 7.8,3.5 12,3.5z M12,0.8 L12.9,3.2 H11.1z", color),
            IconLayer("M5,12 H19 V21 H5z M10.5,21 V17 C10.5,15.3 13.5,15.3 13.5,17 V21z", color, evenOdd = true),
            IconLayer("M1.5,21 V9.5 L3,6.8 L4.5,9.5 V21z M19.5,21 V9.5 L21,6.8 L22.5,9.5 V21z", color),
        ),
    )

    private fun cloudLayer(color: Int = CLOUD_COLOR) = IconLayer(CLOUD, color, scale = 0.85f, dx = 1.8f, dy = -1.2f)

    fun weather(kind: dev.caraalink.home.WeatherKind): Drawable = PathIcon(
        when (kind) {
            dev.caraalink.home.WeatherKind.CLEAR -> listOf(IconLayer(SUN, SUN_COLOR))
            dev.caraalink.home.WeatherKind.PARTLY -> listOf(
                IconLayer(SUN, SUN_COLOR, scale = 0.62f, dx = -1.2f, dy = -1.4f),
                IconLayer(CLOUD, CLOUD_COLOR, scale = 0.72f, dx = 6.2f, dy = 5.2f),
            )
            dev.caraalink.home.WeatherKind.CLOUDY -> listOf(IconLayer(CLOUD, CLOUD_COLOR))
            dev.caraalink.home.WeatherKind.FOG -> listOf(
                cloudLayer(),
                IconLayer("M3,17.5 H21 V19 H3z M6,21 H18 V22.5 H6z", CLOUD_COLOR),
            )
            dev.caraalink.home.WeatherKind.RAIN -> listOf(
                cloudLayer(),
                IconLayer(
                    "M7.5,16.5 L6.2,20.5 H7.7 L9,16.5z M12.5,16.5 L11.2,20.5 H12.7 L14,16.5z M17.5,16.5 L16.2,20.5 H17.7 L19,16.5z",
                    RAIN_COLOR,
                ),
            )
            dev.caraalink.home.WeatherKind.SNOW -> listOf(
                cloudLayer(),
                IconLayer("M6.5,18 h2 v2 h-2z M11,20 h2 v2 h-2z M15.5,18 h2 v2 h-2z", 0xFFFFFFFF.toInt()),
            )
            dev.caraalink.home.WeatherKind.STORM -> listOf(
                cloudLayer(0xFFCBD5E1.toInt()),
                IconLayer(BOLT, SUN_COLOR, scale = 0.9f, dx = 1.0f, dy = -2.0f),
            )
        },
    )
}
