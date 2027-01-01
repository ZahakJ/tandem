package io.github.zahakj.tandem.ui.setup

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Picture
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * The opening's course: every value of it at a moment, in milliseconds since it began. Plain numbers, the same for
 * both screens.
 *
 * A point of light rises from low on the lower screen, fastest at the hinge ([CROSS]). There the hinge lights along
 * its length and the night opens from it over both screens. The point climbs on to the name's place, spreads into a
 * line as wide as the name, and the name opens out of that line. Then the glow settles, and what to press comes up.
 */
internal object Spark {
    const val END = 2000f
    /** The point passes the hinge (or, on one screen, the horizon). */
    const val CROSS = 567f
    private const val FROM = 100f
    private const val TO = 950f
    /** The chord sounds as the name comes. */
    const val NAMED = 1090f

    private fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
    private fun out(x: Float) = (1 - x).let { 1 - it * it * it }
    private fun through(x: Float) = if (x < 0.5f) 4 * x * x * x else (2 - 2 * x).let { 1 - it * it * it / 2 }

    /** How far the point has come on its way, 0 to 1. */
    fun way(t: Float): Float = through(part(t, FROM, TO))

    /** The part of the way at which it passes the hinge. */
    val hinge: Float = way(CROSS)

    /** The point's light: there within 100 ms, gone into its line. */
    fun point(t: Float): Float = part(t, 0f, 100f) * (1 - part(t, 1010f, 1110f))

    /** How much of the name's width the line it becomes has. */
    fun line(t: Float): Float = out(part(t, 950f, 1100f))
    fun lineLight(t: Float): Float = part(t, 945f, 990f) * (1 - part(t, 1110f, 1360f).let { it * it * (3 - 2 * it) })

    /** How far the name has opened out of the line, which parts for it. */
    fun name(t: Float): Float = part(t, 1080f, 1400f).let { 1 - (1 - it) * (1 - it) }
    fun glow(t: Float): Float = through(part(t, 1160f, 1420f)) * (1 - 0.88f * through(part(t, 1420f, 1980f)))

    /** The light along the hinge: how wide, and how strong. */
    fun width(t: Float): Float = out(part(t, CROSS - 60f, CROSS + 440f))
    fun core(t: Float): Float = width(t) * (1 - 0.65f * through(part(t, 987f, 1850f)))

    /** The night's edge, from the hinge (0) to past the far edge. */
    fun night(t: Float): Float = 1.35f * out(part(t, CROSS, CROSS + 950f))

    fun ask(t: Float): Float = out(part(t, 1650f, END))
}

/** Where the point is on one screen, by how far it has come. */
internal class SparkPlace(private val from: Float, private val to: Float, private val start: Float, private val end: Float) {
    /** In pixels from the screen's top; past its edges the point is on the other screen, or in the hinge between them. */
    fun y(way: Float): Float = start + (end - start) * (way - from) / (to - from)

    companion object {
        /** The hinge has some height of its own: the point is on neither screen for that long. */
        private const val GAP = 0.013f
        fun lower(h: Float) = SparkPlace(0f, Spark.hinge - GAP, h * 0.8f, 0f)
        fun upper(h: Float) = SparkPlace(Spark.hinge + GAP, 1f, h, h / 2)
        /** On one screen: from low on it, over the horizon at [hinge], to the middle of what is above. */
        fun one(h: Float, hinge: Float) = SparkPlace(0f, 1f, h * 0.92f, hinge / 2)
    }
}

/** The point of light with its trail, over the night; white at its heart, soft and coloured around it. */
internal fun DrawScope.spark(t: Float, place: SparkPlace) {
    val a = Spark.point(t)
    if (a <= 0f) return
    val u = size.height / 1080f
    val x = size.width / 2
    val head = place.y(Spark.way(t))
    // Where it was a sixth of a second ago.
    val tail = minOf(place.y(Spark.way(t - 166f)), head + 300f * u)
    if (tail - head > 2f * u) for ((wide, light) in TRAIL) {
        val path = Path().apply { moveTo(x - wide * u, head); lineTo(x + wide * u, head); lineTo(x, tail); close() }
        drawPath(path, Brush.verticalGradient(listOf(Color(0xFFE9E2FF).copy(alpha = light), Color(0xFFB8A8FF).copy(alpha = light * 0.45f), Color.Transparent), head, tail), alpha = a, blendMode = BlendMode.Screen)
    }
    val at = Offset(x, head)
    fun glow(r: Float, vararg c: Pair<Float, Color>) = drawCircle(Brush.radialGradient(*c, center = at, radius = r * u), r * u, at, alpha = a, blendMode = BlendMode.Screen)
    glow(250f, 0f to Color(0xFF8F7BE8).copy(alpha = 0.34f), 0.35f to Color(0xFF5A7FD0).copy(alpha = 0.13f), 1f to Color.Transparent)
    glow(74f, 0f to Color(0xFFDFFBF1).copy(alpha = 0.95f), 0.3f to Color(0xFFB9C6FF).copy(alpha = 0.55f), 1f to Color.Transparent)
    glow(19f, 0f to Color.White, 0.55f to Color.White, 1f to Color.Transparent)
}

private val TRAIL = arrayOf(26f to 0.14f, 13f to 0.3f, 5f to 0.8f)

/** What the painters go by at a moment. */
internal class LightNow(val width: Float, val core: Float, val front: Float) {
    companion object {
        /** How bright the edge of the night itself is: the point leads it, so it only just shows. */
        const val EDGE = 0.3f
        fun of(t: Float) = LightNow(Spark.width(t).coerceAtLeast(0.012f), Spark.core(t), Spark.night(t))
    }
}

/**
 * How far the light has come, by the time that has passed and not by the frames drawn: a late frame shows it where it
 * would be by then. Another pace goes on from where it is.
 */
internal class LightClock {
    private var from = 0L
    private var last = 0L
    private var base = 0f
    private var pace = 1f
    private var at = 0f

    /** In milliseconds of the course, at [now] in nanoseconds, going [speed] times as fast as it is meant to be seen. */
    fun at(now: Long, speed: Float): Float {
        if (from == 0L) { from = now; last = now }
        if (speed != pace) { base = at; from = last; pace = speed }
        last = now
        at = (base + (now - from) / 1_000_000f * pace).coerceAtMost(Spark.END)
        return at
    }
}

/** Where the light lies on one screen: the hinge's height, and how strongly the part under it shows (a reflection on one screen). */
internal class LightPlace(val hinge: Float, val below: Float, val belowRuns: Float)

/**
 * How the night's stars go, by the seconds since they began: all of them the same way along the hinge, on both screens
 * and in the reflection, the near ones a little faster than the far. At 0 they stand as they always did.
 *
 * Nothing here grows without end, so it is as fine after a night as at once; each comes round at a moment that shows nothing.
 */
internal object Drift {
    /** In 1080ths of the screen's height a second. */
    const val FAR = 3.0
    const val NEAR = 5.0
    /** The width of a cell with one star at most, and after how many the same stars come again. */
    private const val FAR_CELL = 62
    private const val NEAR_CELL = 190
    private const val CELLS = 1024
    /** Every star twinkles a whole number of times in this many seconds. */
    private const val TURN = 60.0
    /** A star no wider than this many pixels would flicker as it passes from one to the next. */
    const val SOFT = 1.05f

    fun far(s: Double): Float = (s * FAR % (FAR_CELL * CELLS)).toFloat()
    fun near(s: Double): Float = (s * NEAR % (NEAR_CELL * CELLS)).toFloat()
    fun turn(s: Double): Float = (s % TURN / TURN).toFloat()
    /** The twinkling comes in from nothing. */
    fun twinkle(s: Double): Float = (s / 3).coerceIn(0.0, 1.0).toFloat().let { it * it * (3 - 2 * it) }
}

/** Draws the light at [t] over the whole of this layer. One of the two ways, by what Android can do. */
internal interface LightPainter {
    /** Makes ready what doesn't change, for this size and place. It draws right without it, only slower. */
    suspend fun prepare(width: Int, height: Int, place: LightPlace) {}

    /** With the stars where they are after [sky] seconds, or without [stars]. [lift]: how much brighter than it settles the line along the hinge is. */
    fun DrawScope.light(t: Float, place: LightPlace, sky: Double = 0.0, stars: Boolean = true, lift: Float = 0f)

    /** Only the stars, to lay over the settled light without them: together the same picture, and little to draw. */
    fun DrawScope.stars(place: LightPlace, sky: Double, lift: Float = 0f)

    companion object {
        fun make(): LightPainter = if (Build.VERSION.SDK_INT >= 33) runCatching { ShaderLight() }.getOrElse { BrushLight() } else BrushLight()
    }
}

/** The unit the light is measured in: a 1080th of the screen's height. */
private val DrawScope.unit get() = size.height / 1080f

/**
 * The night itself never changes, only its stars and the light over it: for the opening it is painted once, before the
 * light is seen, and each frame lays them on that picture. Painting it anew each time took most of a frame.
 */
@RequiresApi(33)
private class ShaderLight : LightPainter {
    private val whole by lazy { RuntimeShader(HEAD + SKY + GLOW + LIGHT).let { it to ShaderBrush(it) } }
    private val alone by lazy { RuntimeShader(HEAD + GLOW + STARS).let { it to ShaderBrush(it) } }
    private var over: Pair<RuntimeShader, ShaderBrush>? = null
    private var made: Triple<Int, Int, LightPlace>? = null

    override suspend fun prepare(width: Int, height: Int, place: LightPlace) {
        if (width < 1 || height < 1) return
        val ready = withContext(Dispatchers.Default) {
            runCatching {
                val sky = RuntimeShader(HEAD + SKY + NIGHT)
                sky.where(width.toFloat(), height.toFloat(), place, height / 1080f)
                val seen = Picture()
                seen.beginRecording(width, height).drawRect(0f, 0f, width.toFloat(), height.toFloat(), android.graphics.Paint().apply { shader = sky })
                seen.endRecording()
                val night = Bitmap.createBitmap(seen, width, height, Bitmap.Config.HARDWARE)
                val s = RuntimeShader(HEAD + PAINTED + GLOW + LIGHT)
                s.setInputShader("uNight", BitmapShader(night, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP))
                s to ShaderBrush(s)
            }.getOrNull()
        } ?: return
        over = ready
        made = Triple(width, height, place)
    }

    private fun RuntimeShader.where(w: Float, h: Float, place: LightPlace, unit: Float) {
        setFloatUniform("uSize", w, h)
        setFloatUniform("uPlace", place.hinge, place.below, place.belowRuns, unit)
    }

    private fun RuntimeShader.lit(t: Float, sky: Double, lift: Float) {
        val n = LightNow.of(t)
        setFloatUniform("uLight", n.width, n.core + lift, n.core + lift * 0.8f, n.front)
        setFloatUniform("uTime", t / 1000f)
        setFloatUniform("uDrift", Drift.far(sky), Drift.near(sky), Drift.turn(sky), Drift.twinkle(sky))
        setFloatUniform("uSoft", if (sky > 0) Drift.SOFT else 0f)
    }

    override fun DrawScope.stars(place: LightPlace, sky: Double, lift: Float) {
        val (shader, brush) = alone
        shader.where(size.width, size.height, place, unit)
        shader.lit(Spark.END, sky, lift)
        drawRect(brush, blendMode = BlendMode.Plus)
    }

    override fun DrawScope.light(t: Float, place: LightPlace, sky: Double, stars: Boolean, lift: Float) {
        val painted = over?.takeIf { made?.let { (w, h, p) -> w == size.width.toInt() && h == size.height.toInt() && p === place } == true }
        val (shader, brush) = painted ?: whole
        shader.where(size.width, size.height, place, unit)
        shader.lit(t, sky, lift)
        shader.setFloatUniform("uEdge", LightNow.EDGE)
        shader.setFloatUniform("uStars", if (stars) 1f else 0f)
        drawRect(brush)
    }

    companion object {
        // tx-ok: a shader
        private const val HEAD = """
uniform float2 uSize;
uniform float4 uPlace;  // the hinge's y, the strength under it, how much faster the front runs there, the unit
uniform float4 uLight;  // the line's width, its core, the bloom, the front
uniform float uTime;
uniform float4 uDrift;  // how far the far stars have gone, the near ones, where in its turn the twinkling is, how strong
uniform float uSoft;    // no star is narrower, in pixels

float hash(float2 p) {
  float3 q = fract(float3(p.xyx) * 0.1031);
  q += dot(q, q.yzx + 33.33);
  return fract((q.x + q.y) * q.z);
}
float noise(float2 p) {
  float2 i = floor(p), f = p - i;
  f = f * f * (3.0 - 2.0 * f);
  return mix(mix(hash(i), hash(i + float2(1, 0)), f.x), mix(hash(i + float2(0, 1)), hash(i + float2(1, 1)), f.x), f.y);
}
float sq(float x) { return x * x; }

// One star at most in each cell, never cut by the cell's edge. The cells move with their stars, by go.
float3 star(float2 q, float from, float go, float u, float cell, float many, float r0, float r1) {
  q += from;
  q.x -= go;
  float2 id = floor(q / cell);
  q -= (id + 0.5) * cell;
  // The same ones come again after 1024 cells, as go does.
  id.x -= 1024.0 * floor((id.x + 512.0) / 1024.0);
  float h = hash(id + cell);
  if (h > many) return float3(0.0);
  float a = hash(id + 7.3), b = hash(id + 19.1), s = h / many;
  float2 at = (float2(a, b) - 0.5) * cell * 0.72;
  float d = length(q - at);
  float r = mix(r0, r1, s * s);
  if (d > 16.0 * r) return float3(0.0);
  // Wider than it is where it would flicker between two pixels, and paler by as much: the same light.
  float wide = max(r, uSoft / u);
  float heart = pow(r / wide, 1.82) * exp(-sq(d / wide));
  // Each twinkles in its own time, five to fourteen times a minute.
  float own = hash(id + 53.9);
  float lit = 1.0 + uDrift.w * (0.16 + 0.20 * own) * sin(6.2831853 * (floor(5.0 + 9.99 * own) * uDrift.z + b));
  float3 tint = mix(float3(1.0), float3(0.81, 0.90, 1.0), hash(floor(((id + 0.5) * cell + at - from) / 62.0)));
  return tint * (heart + 0.12 * exp(-d / (r * 2.6))) * (0.3 + 0.7 * a) * lit;
}

float3 stars(float x, float d, float u, bool up) {
  float2 q = float2(x, up ? d : d + 2000.0 * u) / u;
  return 0.55 * star(q, 0.0, uDrift.x, u, 62.0, 0.46, 0.75, 1.25) + 0.95 * star(q, 31.0, uDrift.y, u, 190.0, 0.62, 1.3, 2.3);
}
"""
        private const val SKY = """
float3 sky(float2 xy, float nx, float x, float v, float d, float u, float side, bool up) {
  float t = length(float2(nx * 0.385, (v + 0.04) * 0.91));
  float3 n = mix(float3(0.173, 0.149, 0.345), float3(0.102, 0.090, 0.192), smoothstep(0.0, 0.36, t));
  n = mix(n, float3(0.051, 0.047, 0.090), smoothstep(0.3, 0.74, t));
  n = mix(n, float3(0.027, 0.024, 0.047), smoothstep(0.66, 1.05, t));
  float2 c = float2(nx, v * side / (0.5 * uSize.x));
  float cloud = 0.5 * noise(c * 1.7 + 3.0) + 0.3 * noise(c * 3.9 + 11.0) + 0.2 * noise(c * 9.0 + 5.0);
  float left = exp(-1.9 * (sq((nx + 0.5) / 0.62) + sq((v - 0.60) / 0.42)));
  float right = exp(-1.9 * (sq((nx - 0.62) / 0.56) + sq((v - 0.42) / 0.40)));
  n += float3(0.431, 0.357, 0.816) * left * (0.05 + 0.36 * cloud);
  n += float3(0.184, 0.498, 0.722) * right * (0.04 + 0.30 * cloud);
  n *= 1.0 - 0.45 * smoothstep(0.55, 1.1, length(float2(nx * 0.53, (v - 0.42) * 1.05)));
  return n;
}
"""
        private const val PAINTED = """
uniform shader uNight;
float3 sky(float2 xy, float nx, float x, float v, float d, float u, float side, bool up) { return float3(uNight.eval(xy).rgb); }
"""
        private const val NIGHT = """
half4 main(float2 xy) {
  bool up = xy.y <= uPlace.x;
  float side = max(up ? uPlace.x : uSize.y - uPlace.x, 1.0);
  float u = uPlace.w;
  float d = abs(xy.y - uPlace.x);
  float v = d / side;
  float x = xy.x - 0.5 * uSize.x;
  float3 col = sky(xy, 2.0 * x / uSize.x, x, v, d, u, side, up);
  col += (hash(xy + 11.5) + hash(xy + 37.7) - 1.0) / 255.0;
  return half4(half3(clamp(col, 0.0, 1.0)), 1.0);
}
"""
        // What the settled light is made of, and how much of the night it lets through.
        private const val GLOW = """
float3 glow(float x, float nx, float d, float side, float u) {
  float3 light = float3(0.0);
  // The line along the hinge and the light around it.
  float w = uLight.x * uSize.x;
  float bh = min(0.68 * side, w * 0.84 + 16.0 * u) * 0.5;
  float b2 = sq(x / (w * 0.7)) + sq(d / bh);
  // Further out nothing of it is left to see.
  if (b2 < 5.0) {
    float air = 1.0 + 0.30 * (noise(float2(nx * 5.0, uTime * 0.7)) - 0.5) + 0.16 * (noise(float2(nx * 17.0 + 5.0, uTime * 1.1)) - 0.5);
    b2 /= air * air;
    light += uLight.z * (float3(0.300, 0.950, 0.700) * 0.55 * exp(-b2 * 12.0)
      + float3(0.540, 0.390, 1.0) * 0.50 * exp(-b2 * 4.6) + float3(0.250, 0.600, 1.0) * 0.16 * exp(-b2 * 1.9));
  }
  // Its heart and the line itself, where less than a screen's step is lost past this.
  if (d < 120.0 * u) {
  float c2 = sq(x / (w * 0.5)) + sq(d / (70.0 * u));
  light += uLight.y * (float3(1.0) * 0.80 * exp(-c2 * 13.0) + float3(0.330, 0.960, 0.720) * 0.70 * exp(-c2 * 4.2));
  float a = abs(x) / (w * 0.48);
  float run = 1.0 - smoothstep(0.62, 1.0, a);
  float3 tint = mix(float3(1.0), x < 0.0 ? float3(0.722, 0.659, 1.0) : float3(0.561, 0.827, 1.0), smoothstep(0.35, 0.95, a));
  light += uLight.y * run * tint * (exp(-sq(d / (3.4 * u))) + 0.42 * exp(-d / (13.0 * u)));
  light += uLight.y * 0.18 * exp(-sq((d - 19.0 * u) / (1.5 * u))) * (1.0 - smoothstep(0.1, 0.62, a));
  }
  return light;
}
float under(float v, bool up) { return up ? 1.0 : mix(1.0, uPlace.y, smoothstep(0.0, 0.12, v)); }
"""
        private const val STARS = """
half4 main(float2 xy) {
  bool up = xy.y <= uPlace.x;
  float side = max(up ? uPlace.x : uSize.y - uPlace.x, 1.0);
  float u = uPlace.w;
  float d = abs(xy.y - uPlace.x);
  float x = xy.x - 0.5 * uSize.x;
  float3 s = stars(x, d, u, up);
  if (s.r < 0.0005) return half4(0.0);
  float v = d / side, nx = 2.0 * x / uSize.x, k = under(v, up);
  float lead = uLight.w * (up ? 1.0 : uPlace.z) - 0.11 * nx * nx;
  s *= smoothstep(0.0, 0.2, lead - v) * mix(0.75, 1.0, k) * exp(-glow(x, nx, d, side, u) * k * 1.25);
  s = clamp(s, 0.0, 1.0);
  return half4(half3(s), max(s.r, max(s.g, s.b)));
}
"""
        private const val LIGHT = """
uniform float uEdge;   // how bright the front itself is
uniform float uStars;  // 0: without them
half4 main(float2 xy) {
  bool up = xy.y <= uPlace.x;
  float side = max(up ? uPlace.x : uSize.y - uPlace.x, 1.0);
  float u = uPlace.w;
  float d = abs(xy.y - uPlace.x);
  float v = d / side;
  float k = under(v, up);
  float x = xy.x - 0.5 * uSize.x;
  float nx = 2.0 * x / uSize.x;
  float front = uLight.w * (up ? 1.0 : uPlace.z);
  // The front bows: its middle runs a little ahead of its ends.
  float lead = front - 0.11 * nx * nx;

  float3 col = float3(0.0);
  float shown = smoothstep(0.0, 0.2, lead - v);
  if (shown > 0.0) {
    float3 n = sky(xy, nx, x, v, d, u, side, up);
    // The stars are brighter for a moment as the front leaves them.
    if (uStars > 0.0) n += stars(x, d, u, up) * (1.0 + 2.4 * exp(-sq((lead - v - 0.12) / 0.10)) * step(front, 1.34));
    col = n * shown * mix(0.75, 1.0, k);
  }

  float3 light = float3(0.0);
  // The front itself.
  float seen = uEdge * smoothstep(0.01, 0.12, front) * clamp(1.1 - front * 0.75, 0.0, 1.0);
  float f = (v - lead) * side / u;
  if (seen > 0.0 && abs(f) < 900.0) {
    float ends = exp(-sq(nx / 0.62));
    float far = f > 0.0 ? 1.0 : 1.7;
    light += seen * ends * (float3(0.965, 0.953, 1.0) * 0.42 * exp(-sq(f / (20.0 * far)))
      + float3(0.560, 0.430, 1.0) * 0.46 * exp(-sq(f / (60.0 * far)))
      + float3(0.300, 0.680, 1.0) * 0.20 * exp(-abs(f) / (100.0 * far)));
    light += seen * 0.8 * exp(-sq(f / 1.9)) * (1.0 - smoothstep(0.30, 0.86, abs(nx)));
  }
  light += glow(x, nx, d, side, u);
  light *= k;

  col = 1.0 - (1.0 - clamp(col, 0.0, 1.0)) * exp(-light * 1.25);
  // A grain finer than a screen's steps, so the dark gradients show no bands.
  col += (hash(xy + 0.5) + hash(xy + 71.7) - 1.0) / 255.0;
  return half4(half3(clamp(col, 0.0, 1.0)), 1.0);
}
"""
    }
}

/** Android 11 and 12 have no shaders of an app's own: the same light from gradients. */
internal class BrushLight : LightPainter {
    private val layer = Paint()

    override fun DrawScope.light(t: Float, place: LightPlace, sky: Double, stars: Boolean, lift: Float) {
        drawRect(Color.Black)
        val n = LightNow.of(t)
        val seen = if (stars) sky else null
        if (place.hinge > 0f) half(n, place.hinge, up = true, k = 1f, runs = 1f, sky = seen)
        if (place.hinge < size.height) half(n, size.height - place.hinge, up = false, k = place.below, runs = place.belowRuns, from = place.hinge, sky = seen)
    }

    /** Laid on the light by [BlendMode.Screen], which comes out as if the light had been laid on them. */
    override fun DrawScope.stars(place: LightPlace, sky: Double, lift: Float) {
        if (place.hinge > 0f) clipRect(0f, 0f, size.width, place.hinge) { stars(sky, BlendMode.Screen) { place.hinge * (1 - it) } }
        if (place.hinge < size.height) clipRect(0f, place.hinge, size.width, size.height) { stars(sky, BlendMode.Screen) { place.hinge + (size.height - place.hinge) * it } }
    }

    private inline fun DrawScope.stars(sky: Double, blend: BlendMode, y: (Float) -> Float) {
        val u = unit
        // Each comes in again past one side when it has gone past the other.
        val past = 4f * u
        val twinkle = Drift.twinkle(sky)
        val turn = Drift.turn(sky) * 2 * PI.toFloat()
        for ((i, s) in STARS.withIndex()) {
            val r = (0.6f + 1.6f * s[2] * s[2] * s[2]) * u
            val wide = if (sky > 0) maxOf(r, 1.15f * Drift.SOFT) else r
            val go = sky * (Drift.FAR + (Drift.NEAR - Drift.FAR) * s[2]) * u
            val x = ((s[0] * size.width + past + go) % (size.width + 2 * past)).toFloat() - past
            val lit = (1 + twinkle * 0.26f * sin(turn * (5 + i % 10) + 40 * s[1])) * (r / wide).pow(1.82f)
            drawCircle(if (s[3] > 0.8f) Color(0xFFCFE6FF) else Color.White, wide, Offset(x, y(s[1])), alpha = ((0.2f + 0.6f * s[3]) * lit).coerceAtMost(1f), blendMode = blend)
        }
    }

    private fun DrawScope.half(n: LightNow, side: Float, up: Boolean, k: Float, runs: Float, from: Float = 0f, sky: Double?) {
        val u = unit
        val hinge = if (up) side else from
        val far = if (up) 0f else from + side
        fun y(v: Float) = hinge + (far - hinge) * v
        val top = min(hinge, far)
        val area = Size(size.width, side)
        val cx = size.width / 2
        val front = n.front * runs
        fun glow(colors: List<Color>, at: Offset, rx: Float, ry: Float, blend: BlendMode = BlendMode.Screen) {
            if (rx < 1f || ry < 1f) return
            scale(1f, ry / rx, at) { drawCircle(Brush.radialGradient(colors, at, rx), rx, at, blendMode = blend) }
        }
        drawContext.canvas.save()
        drawContext.canvas.clipRect(0f, top, size.width, top + side)
        if (front > 0.01f) {
            drawIntoCanvas { it.saveLayer(androidx.compose.ui.geometry.Rect(0f, top, size.width, top + side), layer) }
            drawRect(
                Brush.radialGradient(0f to Color(0xFF2C2658), 0.34f to Color(0xFF1A1731), 0.72f to Color(0xFF0D0C17), 1f to Color(0xFF07060C), center = Offset(cx, y(-0.04f)), radius = maxOf(size.width * 0.8f, side)),
                Offset(0f, top), area,
            )
            glow(listOf(Color(0xFF6E5BD0).copy(alpha = 0.2f), Color.Transparent), Offset(size.width * 0.25f, y(0.6f)), size.width * 0.3f, side * 0.4f)
            glow(listOf(Color(0xFF2F7FB8).copy(alpha = 0.16f), Color.Transparent), Offset(size.width * 0.8f, y(0.42f)), size.width * 0.28f, side * 0.36f)
            if (sky != null) stars(sky, BlendMode.SrcOver) { y(it) }
            if (front < 1.3f) drawRect(
                Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = y(front - 0.2f), endY = y(front)),
                Offset(0f, top), area, blendMode = BlendMode.DstIn,
            )
            drawContext.canvas.restore()
        }
        val seen = LightNow.EDGE * (1.1f - front * 0.75f).coerceIn(0f, 1f) * (front / 0.12f).coerceIn(0f, 1f)
        if (seen > 0f) {
            glow(listOf(Color(0xFFF6F3FF).copy(alpha = 0.5f * seen), Color(0xFFB8A8FF).copy(alpha = 0.26f * seen), Color.Transparent), Offset(cx, y(front)), size.width * 0.45f, 110 * u)
            drawRect(Brush.horizontalGradient(0.08f to Color.Transparent, 0.35f to Color.White, 0.65f to Color.White, 0.92f to Color.Transparent), Offset(0f, y(front) - 1.2f * u), Size(size.width, 2.4f * u), alpha = 0.8f * seen)
        }
        val w = n.width * size.width
        val b = n.core * k
        val c = n.core * k
        val at = Offset(cx, hinge)
        glow(listOf(Color(0xFF8EECC8).copy(alpha = 0.5f * b), Color(0xFFB8A8FF).copy(alpha = 0.26f * b), Color(0xFF8FD3FF).copy(alpha = 0.08f * b), Color.Transparent), at, w * 0.7f, min(0.68f * side, w * 0.84f + 16 * u) / 2)
        glow(listOf(Color.White.copy(alpha = 0.95f * c), Color(0xFF8EECC8).copy(alpha = 0.45f * c), Color.Transparent), at, w / 2, 70 * u)
        drawRect(
            Brush.horizontalGradient(0f to Color.Transparent, 0.12f to lerp(Color(0xFFB8A8FF), Color.White, 0.2f), 0.35f to Color.White, 0.65f to Color.White, 0.88f to lerp(Color(0xFF8FD3FF), Color.White, 0.2f), 1f to Color.Transparent, startX = cx - w * 0.48f, endX = cx + w * 0.48f),
            Offset(cx - w * 0.48f, hinge - 4 * u), Size(w * 0.96f, 8 * u), alpha = c,
        )
        drawContext.canvas.restore()
    }

    private companion object {
        val STARS = java.util.Random(7).let { r -> List(130) { floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat()) } }
    }
}
