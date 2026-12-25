package io.github.zahakj.tandem.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.data.Region
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/*
 * What the Case view's cartridges, cards and discs look like: each system's own outline, plastic, label place and the
 * ridges, seams and arrows that make it recognisable. All of it is drawn here from simple shapes, with no maker's marks
 * or lettering. Places are fractions of the body's width and height, seen from the label side.
 */

/**
 * The shapes games come in. [aspect] is width over height; [label] is the label's place, as fractions in from the left,
 * top, right and bottom. [head] is the share of the label its coloured strip takes ([strip]), where the real one has one.
 */
enum class CartKind(val aspect: Float, val body: Long, val label: FloatArray, val head: Float = 0f, val strip: Long = 0) {
    SwitchCard(0.68f, 0xFF2C2D31, floatArrayOf(0.09f, 0.12f, 0.09f, 0.16f), 0.13f, 0xFFE0121F),
    Switch2Card(0.68f, 0xFFC01522, floatArrayOf(0.09f, 0.12f, 0.09f, 0.17f)),
    DsCard(0.94f, 0xFF55555B, floatArrayOf(0.09f, 0.07f, 0.09f, 0.13f), 0.15f, 0xFFF6F6F6),
    ThreeDsCard(1f, 0xFFEDEDEF, floatArrayOf(0.08f, 0.07f, 0.145f, 0.12f), 0.15f, 0xFFFFFFFF),
    GameBoy(0.87f, 0xFFABA9AF, floatArrayOf(0.14f, 0.3f, 0.14f, 0.12f)),
    GameBoyColor(0.87f, 0xFFC4C8D2, floatArrayOf(0.15f, 0.31f, 0.15f, 0.13f)),
    Advance(1.7f, 0xFF4A4B52, floatArrayOf(0.13f, 0.31f, 0.13f, 0.14f)),
    N64(1.53f, 0xFF97989D, floatArrayOf(0.255f, 0.09f, 0.255f, 0.08f)),
    Snes(1.55f, 0xFFABAAB0, floatArrayOf(0.2f, 0.035f, 0.2f, 0.36f)),
    SuperFamicom(1.44f, 0xFFC6C8CB, floatArrayOf(0.095f, 0.07f, 0.095f, 0.47f)),
    Nes(0.9f, 0xFF98989A, floatArrayOf(0.41f, 0.03f, 0.1f, 0.29f)),
    Famicom(1.5f, 0xFFC4302B, floatArrayOf(0.08f, 0.09f, 0.08f, 0.25f)),
    DiskCard(0.85f, 0xFFE0A526, floatArrayOf(0.13f, 0.58f, 0.13f, 0.13f)),
    VirtualBoy(0.95f, 0xFFA39B97, floatArrayOf(0.14f, 0.13f, 0.14f, 0.3f)),
    Genesis(1.56f, 0xFF232428, floatArrayOf(0.11f, 0.08f, 0.11f, 0.27f)),
    MegaDriveJp(1.5f, 0xFF232428, floatArrayOf(0.13f, 0.15f, 0.13f, 0.24f)),
    MasterSystem(1.56f, 0xFF232327, floatArrayOf(0.09f, 0.42f, 0.09f, 0.08f)),
    Sg1000(0.78f, 0xFF24262B, floatArrayOf(0.09f, 0.05f, 0.09f, 0.33f)),
    GameGear(1.03f, 0xFF26272B, floatArrayOf(0.12f, 0.2f, 0.12f, 0.25f)),
    HuCard(0.63f, 0xFFF3F3F0, floatArrayOf(0.05f, 0.43f, 0.05f, 0.09f)),
    NeoGeo(1.3f, 0xFF242529, floatArrayOf(0.21f, 0.045f, 0.21f, 0.36f)),
    NeoPocket(0.93f, 0xFF37383D, floatArrayOf(0.09f, 0.29f, 0.09f, 0.19f)),
    Jaguar(1.15f, 0xFF3C3D42, floatArrayOf(0.08f, 0.2f, 0.08f, 0.32f)),
    Atari2600(0.82f, 0xFF27282C, floatArrayOf(0.08f, 0.05f, 0.08f, 0.24f)),
    Atari5200(0.93f, 0xFF25262A, floatArrayOf(0.14f, 0.07f, 0.14f, 0.24f), 0.16f, 0xFFC9CCD1),
    Atari7800(0.93f, 0xFF27282C, floatArrayOf(0.08f, 0.06f, 0.08f, 0.22f), 0.13f, 0xFFC9CCD1),
    Coleco(0.85f, 0xFF292A2E, floatArrayOf(0.12f, 0.08f, 0.12f, 0.3f)),
    ChannelF(0.72f, 0xFFEFAE1F, floatArrayOf(0.11f, 0.08f, 0.11f, 0.34f)),
    /** A small flat card with its contacts showing at the foot. */
    CombCard(0.95f, 0xFF74757B, floatArrayOf(0.08f, 0.11f, 0.08f, 0.22f)),
    /** A plain upright cartridge, for the systems without a drawing of their own. */
    PlainCart(0.85f, 0xFF2D2E33, floatArrayOf(0.09f, 0.06f, 0.09f, 0.26f)),
    VitaCard(0.72f, 0xFF202126, floatArrayOf(0.11f, 0.1f, 0.11f, 0.14f), 0.17f, 0xFF1549B5),
    /** A disc in its white shell, seen through the window. */
    Umd(0.985f, 0xFFF2F2F1, floatArrayOf(0.065f, 0.06f, 0.065f, 0.082f)),
    /** A disc in the tray of its own case. */
    Disc(1f, 0xFF1B1C20, floatArrayOf(0.07f, 0.07f, 0.07f, 0.07f)),
    /** The same with the hinge strip of a CD case at its left. */
    JewelDisc(1.12f, 0xFF1B1C20, floatArrayOf(0.158f, 0.056f, 0.056f, 0.056f)),
    /** A GameCube's 8 cm disc, small in its tray. */
    MiniDisc(1f, 0xFF1B1C20, floatArrayOf(0.17f, 0.17f, 0.17f, 0.17f)),
    Floppy(0.96f, 0xFF34373F, floatArrayOf(0.11f, 0.4f, 0.11f, 0.05f)),
    Tape(1.57f, 0xFF2B2C31, floatArrayOf(0.07f, 0.09f, 0.07f, 0.45f)),
    /** For games that never came on anything: a slim framed picture, no contacts, no cartridge. */
    Digital(0.8f, 0xFF3A3D47, floatArrayOf(0.05f, 0.04f, 0.05f, 0.04f)),
    ;

    val round: Boolean get() = this == Umd || disc
    val disc: Boolean get() = this == Disc || this == JewelDisc || this == MiniDisc
}

/** One game's media: its shape and its plastic, and for a disc its [rim] (the data side's colour) and hinge [strip]. */
data class CartLook(val kind: CartKind, val body: Long = kind.body, val rim: Long = SILVER, val strip: Long = 0) {
    companion object {
        const val SILVER = 0xFFC9CED6
        private const val BLUISH = 0xFFA9B6D8

        /** [game]'s media in the region its file name gives, or else the player's own ([pref]). */
        fun of(game: Game, pref: Region): CartLook =
            if (io.github.zahakj.tandem.NupFiles.isSwitch2(game)) CartLook(CartKind.Switch2Card)
            else of(game.platform.id, regionIn(game.file.name) ?: pref, game.key.hashCode())

        /** [seed] picks among the colours a system's plastic came in. */
        fun of(platformId: String, region: Region = Region.US, seed: Int = 0): CartLook {
            val kind = when (platformId) {
                "switch" -> CartKind.SwitchCard
                "switch2" -> CartKind.Switch2Card
                "nds" -> CartKind.DsCard
                "n3ds" -> CartKind.ThreeDsCard
                "gb" -> CartKind.GameBoy
                "gbc" -> CartKind.GameBoyColor
                "gba" -> CartKind.Advance
                "n64" -> CartKind.N64
                "snes" -> if (region == Region.EU || region == Region.JP) CartKind.SuperFamicom else CartKind.Snes
                "nes" -> if (region == Region.JP) return CartLook(CartKind.Famicom, FAMICOM[Math.floorMod(seed, FAMICOM.size)]) else CartKind.Nes
                "fds" -> CartKind.DiskCard
                "virtualboy" -> CartKind.VirtualBoy
                "genesis", "sega32x" -> if (region == Region.JP) CartKind.MegaDriveJp else CartKind.Genesis
                "mastersystem" -> CartKind.MasterSystem
                "sg1000" -> CartKind.Sg1000
                "gamegear" -> CartKind.GameGear
                "pcengine", "supergrafx" -> CartKind.HuCard
                "neogeo" -> CartKind.NeoGeo
                "ngp", "ngpc" -> CartKind.NeoPocket
                "atarijaguar" -> CartKind.Jaguar
                "atari2600" -> CartKind.Atari2600
                "atari5200" -> CartKind.Atari5200
                "atari7800" -> CartKind.Atari7800
                "colecovision" -> CartKind.Coleco
                "channelf" -> CartKind.ChannelF
                "supervision" -> CartKind.CombCard
                // Not drawn after their own shapes yet.
                "wonderswan", "wonderswancolor", "atarilynx", "intellivision", "megaduck", "pokemini", "pico",
                "vectrex", "odyssey2", "vc4000", "arcadia", "msx", "vic20", "plus4", "uzebox" -> CartKind.PlainCart
                "psvita" -> CartKind.VitaCard
                "psp" -> CartKind.Umd
                "gc" -> CartKind.MiniDisc
                // CDs, in a clear case with a dark tray: the PlayStation's are black underneath.
                "psx" -> return CartLook(CartKind.JewelDisc, rim = 0xFF1C2036, strip = 0xFF111216)
                // A Dreamcast disc's data side has a second ring; its cases' strips were white, orange or blue.
                "dreamcast" -> return CartLook(CartKind.JewelDisc, 0xFFD9DDE2, 0xFFD8D2C4, when (region) { Region.JP -> 0xFFEE7A1C; Region.EU -> 0xFF2C6DB8; else -> 0xFFF6F6F4 })
                "saturn" -> return CartLook(CartKind.JewelDisc, strip = if (region == Region.JP) 0xFFD8B25A else 0xFF26272C)
                "segacd" -> return CartLook(CartKind.JewelDisc, strip = 0xFF2E4C8C)
                "pcenginecd" -> return CartLook(CartKind.JewelDisc, strip = 0xFFE9E7E1)
                "neogeocd" -> return CartLook(CartKind.JewelDisc, strip = 0xFFB99B4E)
                "3do", "cdimono1", "pcfx" -> return CartLook(CartKind.JewelDisc, strip = 0xFF55585F)
                // DVDs and Blu-rays, in the tray of a keep case: the case's own plastic.
                "ps2" -> return CartLook(CartKind.Disc, 0xFF17181C, 0xFFB9BFD0)
                "ps3" -> return CartLook(CartKind.Disc, 0xFFC9D0D8, BLUISH)
                "ps4" -> return CartLook(CartKind.Disc, 0xFF1F5FB8, BLUISH)
                "ps5" -> return CartLook(CartKind.Disc, 0xFFDDE6F0, BLUISH)
                "wii" -> return CartLook(CartKind.Disc, 0xFFF0F1F2)
                "wiiu" -> return CartLook(CartKind.Disc, 0xFF1C9FD6, BLUISH)
                "xbox" -> return CartLook(CartKind.Disc, 0xFF3C8C34)
                "xbox360" -> return CartLook(CartKind.Disc, 0xFF7CC142)
                "xboxone", "xboxseries" -> return CartLook(CartKind.Disc, 0xFF1D7A24, BLUISH)
                "amiga", "atarist", "dos", "pc88", "pc98", "x1", "x68000", "apple2", "bbcmicro", "scummvm" -> CartKind.Floppy
                "c64", "zxspectrum", "zx81", "amstradcpc", "pet" -> CartKind.Tape
                else -> CartKind.Digital
            }
            return CartLook(kind)
        }

        /** Famicom cartridges came in every colour. */
        private val FAMICOM = longArrayOf(0xFFC4302B, 0xFFE8792B, 0xFFE9BE2F, 0xFF2F8A4F, 0xFF2F62B5, 0xFF6C3B7E, 0xFFE4E3DF, 0xFF2A2B30)

        private val TAG = Regex("""[(\[]([^)\]]*)[)\]]""")

        /** The region a dump's file name says it is from: "(Japan)", "(E)", "(USA, Europe)"; null when it doesn't. */
        fun regionIn(name: String): Region? {
            for (m in TAG.findAll(name)) for (w in m.groupValues[1].split(',')) when (w.trim().lowercase()) {
                "usa", "us", "u" -> return Region.US
                "japan", "jp", "j", "jpn" -> return Region.JP
                "europe", "eu", "e", "eur", "uk", "france", "germany", "spain", "italy", "australia" -> return Region.EU
                "brazil" -> return Region.BR
            }
            return null
        }
    }
}

/** A corner of an outline: where it is, and how round (a share of the shorter side). */
private class CartPoint(val x: Float, val y: Float, val r: Float = 0f)

/** Points along a curve from ([x0], [y0]) to ([x1], [y0]) that bulges to [top] in its middle. */
private fun arc(x0: Float, x1: Float, y0: Float, top: Float, n: Int = 18): List<CartPoint> =
    (0..n).map { i -> val t = i / n.toFloat(); CartPoint(x0 + (x1 - x0) * t, y0 + (top - y0) * sin(PI * t).toFloat()) }

private fun box(l: Float, t: Float, r: Float, b: Float, round: Float) = listOf(CartPoint(l, t, round), CartPoint(r, t, round), CartPoint(r, b, round), CartPoint(l, b, round))

/** The closed path through [v] over a body of [size], its corners rounded. */
private fun pathOf(v: List<CartPoint>, size: Size): Path = Path().apply {
    val unit = minOf(size.width, size.height)
    val p = v.map { Offset(it.x * size.width, it.y * size.height) }
    fun toward(a: Offset, b: Offset, d: Float): Offset {
        val len = hypot(b.x - a.x, b.y - a.y)
        return if (len < 0.001f) a else a + (b - a) * (minOf(d, len / 2f) / len)
    }
    for (i in p.indices) {
        val here = p[i]
        val d = v[i].r * unit
        val from = if (d > 0f) toward(here, p[(i + p.size - 1) % p.size], d) else here
        if (i == 0) moveTo(from.x, from.y) else lineTo(from.x, from.y)
        if (d > 0f) toward(here, p[(i + 1) % p.size], d).let { quadraticTo(here.x, here.y, it.x, it.y) }
    }
    close()
}

/** The outline of [kind] over a body of [size]: what the plastic, its shadow and its cut-out in the foam are drawn from. */
internal fun cartOutline(kind: CartKind, size: Size): Path = pathOf(
    when (kind) {
        CartKind.SwitchCard, CartKind.Switch2Card -> listOf(
            CartPoint(0f, 0f, 0.08f), CartPoint(0.9f, 0f, 0.04f), CartPoint(1f, 0.065f, 0.04f), CartPoint(1f, 0.89f, 0.01f), CartPoint(0.96f, 0.915f, 0.01f), CartPoint(0.96f, 1f, 0.05f),
            CartPoint(0.04f, 1f, 0.05f), CartPoint(0.04f, 0.915f, 0.01f), CartPoint(0f, 0.89f, 0.01f),
        )
        CartKind.DsCard -> listOf(
            CartPoint(0f, 0f, 0.05f), CartPoint(1f, 0f, 0.05f), CartPoint(1f, 1f, 0.06f), CartPoint(0.14f, 1f, 0.04f), CartPoint(0f, 0.87f, 0.04f),
            CartPoint(0f, 0.59f, 0.01f), CartPoint(0.035f, 0.575f, 0.01f), CartPoint(0.035f, 0.5f, 0.01f), CartPoint(0f, 0.485f, 0.01f),
        )
        // The tab at the top right that keeps it out of a DS.
        CartKind.ThreeDsCard -> listOf(
            CartPoint(0f, 0f, 0.05f), CartPoint(1f, 0f, 0.04f), CartPoint(1f, 0.135f, 0.03f), CartPoint(0.935f, 0.19f, 0.03f), CartPoint(0.935f, 1f, 0.06f), CartPoint(0.13f, 1f, 0.04f), CartPoint(0f, 0.87f, 0.04f),
            CartPoint(0f, 0.59f, 0.01f), CartPoint(0.033f, 0.575f, 0.01f), CartPoint(0.033f, 0.5f, 0.01f), CartPoint(0f, 0.485f, 0.01f),
        )
        CartKind.GameBoy -> listOf(
            CartPoint(0.015f, 0f, 0.03f), CartPoint(0.9f, 0f, 0.02f), CartPoint(0.9f, 0.045f, 0.01f), CartPoint(0.985f, 0.045f, 0.03f), CartPoint(0.985f, 0.285f, 0.01f), CartPoint(1f, 0.3f, 0.01f),
            CartPoint(1f, 1f, 0.03f), CartPoint(0f, 1f, 0.03f), CartPoint(0f, 0.3f, 0.01f), CartPoint(0.015f, 0.285f, 0.01f),
        )
        CartKind.GameBoyColor -> listOf(
            CartPoint(0.015f, 0f, 0.1f), CartPoint(0.985f, 0f, 0.1f), CartPoint(0.985f, 0.285f, 0.01f), CartPoint(1f, 0.3f, 0.01f), CartPoint(1f, 1f, 0.03f), CartPoint(0f, 1f, 0.03f), CartPoint(0f, 0.3f, 0.01f), CartPoint(0.015f, 0.285f, 0.01f),
        )
        CartKind.Advance -> listOf(CartPoint(0f, 0.05f, 0.1f)) + arc(0.12f, 0.88f, 0.035f, 0f) + listOf(
            CartPoint(1f, 0.05f, 0.1f), CartPoint(1f, 0.27f, 0.03f), CartPoint(0.965f, 0.31f, 0.03f), CartPoint(0.965f, 1f, 0.05f), CartPoint(0.035f, 1f, 0.05f), CartPoint(0.035f, 0.31f, 0.03f), CartPoint(0f, 0.27f, 0.03f),
        )
        CartKind.N64 -> listOf(CartPoint(0f, 0.17f, 0.08f)) + arc(0.05f, 0.95f, 0.125f, 0f) + listOf(CartPoint(1f, 0.17f, 0.08f), CartPoint(0.99f, 1f, 0.05f), CartPoint(0.01f, 1f, 0.05f))
        CartKind.Snes -> listOf(
            CartPoint(0f, 0.045f, 0.04f), CartPoint(0.155f, 0.045f), CartPoint(0.165f, 0f, 0.02f), CartPoint(0.835f, 0f, 0.02f), CartPoint(0.845f, 0.045f), CartPoint(1f, 0.045f, 0.04f),
            CartPoint(1f, 0.93f, 0.02f), CartPoint(0.96f, 0.93f, 0.01f), CartPoint(0.96f, 1f, 0.02f), CartPoint(0.04f, 1f, 0.02f), CartPoint(0.04f, 0.93f, 0.01f), CartPoint(0f, 0.93f, 0.02f),
        )
        CartKind.SuperFamicom -> listOf(
            CartPoint(0f, 0.09f, 0.05f), CartPoint(0.03f, 0.03f, 0.04f), CartPoint(0.13f, 0.025f), CartPoint(0.145f, 0f, 0.02f), CartPoint(0.855f, 0f, 0.02f), CartPoint(0.87f, 0.025f), CartPoint(0.97f, 0.03f, 0.04f), CartPoint(1f, 0.09f, 0.05f),
            CartPoint(1f, 1f, 0.03f), CartPoint(0f, 1f, 0.03f),
        )
        CartKind.Nes -> listOf(CartPoint(0f, 0f, 0.015f), CartPoint(1f, 0f, 0.015f), CartPoint(1f, 0.82f, 0.01f), CartPoint(0.94f, 0.82f, 0.01f), CartPoint(0.94f, 1f, 0.01f), CartPoint(0.06f, 1f, 0.01f), CartPoint(0.06f, 0.82f, 0.01f), CartPoint(0f, 0.82f, 0.01f))
        CartKind.Famicom -> listOf(CartPoint(0f, 0f, 0.05f), CartPoint(1f, 0f, 0.05f), CartPoint(1f, 0.86f, 0.02f), CartPoint(0.925f, 0.86f, 0.01f), CartPoint(0.925f, 1f, 0.02f), CartPoint(0.075f, 1f, 0.02f), CartPoint(0.075f, 0.86f, 0.01f), CartPoint(0f, 0.86f, 0.02f))
        CartKind.DiskCard -> listOf(CartPoint(0f, 0f, 0.02f), CartPoint(0.2f, 0f, 0.01f), CartPoint(0.22f, 0.02f, 0.01f), CartPoint(0.78f, 0.02f, 0.01f), CartPoint(0.8f, 0f, 0.01f), CartPoint(1f, 0f, 0.02f), CartPoint(1f, 1f, 0.03f), CartPoint(0f, 1f, 0.03f))
        CartKind.VirtualBoy -> box(0f, 0f, 1f, 1f, 0.05f)
        CartKind.Genesis -> listOf(
            CartPoint(0f, 0f, 0.17f), CartPoint(1f, 0f, 0.17f), CartPoint(1f, 0.6f, 0.02f), CartPoint(0.965f, 0.64f, 0.02f), CartPoint(0.965f, 1f, 0.09f), CartPoint(0.035f, 1f, 0.09f), CartPoint(0.035f, 0.64f, 0.02f), CartPoint(0f, 0.6f, 0.02f),
        )
        CartKind.MegaDriveJp -> listOf(CartPoint(0f, 0.34f, 0.1f)) + arc(0.06f, 0.94f, 0.17f, 0f) + listOf(CartPoint(1f, 0.34f, 0.1f), CartPoint(1f, 0.82f, 0.05f), CartPoint(0.95f, 1f, 0.12f), CartPoint(0.05f, 1f, 0.12f), CartPoint(0f, 0.82f, 0.05f))
        CartKind.MasterSystem -> box(0f, 0f, 1f, 1f, 0.03f)
        CartKind.Sg1000 -> box(0f, 0f, 1f, 1f, 0.03f)
        CartKind.GameGear -> listOf(CartPoint(0.01f, 0f, 0.08f), CartPoint(0.99f, 0f, 0.08f), CartPoint(1f, 0.39f, 0.03f), CartPoint(0.965f, 0.41f, 0.01f), CartPoint(0.975f, 1f, 0.03f), CartPoint(0.025f, 1f, 0.03f), CartPoint(0.035f, 0.41f, 0.01f), CartPoint(0f, 0.39f, 0.03f))
        CartKind.HuCard -> box(0f, 0f, 1f, 1f, 0.05f)
        CartKind.NeoGeo -> listOf(CartPoint(0f, 0f, 0.05f), CartPoint(0.2f, 0f, 0.05f), CartPoint(0.27f, 0.035f, 0.05f), CartPoint(0.73f, 0.035f, 0.05f), CartPoint(0.8f, 0f, 0.05f), CartPoint(1f, 0f, 0.05f), CartPoint(1f, 1f, 0.03f), CartPoint(0f, 1f, 0.03f))
        CartKind.NeoPocket -> listOf(CartPoint(0f, 0f, 0.06f), CartPoint(1f, 0f, 0.06f), CartPoint(1f, 0.16f, 0.03f), CartPoint(0.965f, 0.18f, 0.01f), CartPoint(0.965f, 1f, 0.03f), CartPoint(0.035f, 1f, 0.03f), CartPoint(0.035f, 0.18f, 0.01f), CartPoint(0f, 0.16f, 0.03f))
        CartKind.Jaguar -> listOf(CartPoint(0f, 0.02f, 0.05f)) + arc(0.05f, 0.95f, 0.015f, 0f) + listOf(CartPoint(1f, 0.02f, 0.05f), CartPoint(1f, 0.15f, 0.04f), CartPoint(0.965f, 0.17f, 0.01f), CartPoint(0.965f, 1f, 0.02f), CartPoint(0.035f, 1f, 0.02f), CartPoint(0.035f, 0.17f, 0.01f), CartPoint(0f, 0.15f, 0.04f))
        CartKind.Atari2600, CartKind.Atari7800 -> listOf(CartPoint(0f, 0f, 0.02f), CartPoint(0.06f, 0f, 0.01f), CartPoint(0.07f, 0.018f), CartPoint(0.93f, 0.018f), CartPoint(0.94f, 0f, 0.01f), CartPoint(1f, 0f, 0.02f), CartPoint(1f, 1f, 0.02f), CartPoint(0f, 1f, 0.02f))
        CartKind.Atari5200 -> box(0f, 0f, 1f, 1f, 0.05f)
        CartKind.Coleco -> listOf(CartPoint(0.03f, 0f, 0.03f), CartPoint(0.97f, 0f, 0.03f), CartPoint(0.97f, 0.1f, 0.01f), CartPoint(1f, 0.13f, 0.01f), CartPoint(1f, 1f, 0.03f), CartPoint(0f, 1f, 0.03f), CartPoint(0f, 0.13f, 0.01f), CartPoint(0.03f, 0.1f, 0.01f))
        CartKind.ChannelF -> box(0f, 0f, 1f, 1f, 0.07f)
        CartKind.CombCard -> listOf(CartPoint(0f, 0.04f, 0.04f), CartPoint(0.05f, 0f, 0.03f), CartPoint(0.95f, 0f, 0.03f), CartPoint(1f, 0.04f, 0.04f), CartPoint(1f, 0.82f, 0.02f), CartPoint(0.94f, 0.85f, 0.01f), CartPoint(0.94f, 1f, 0.01f), CartPoint(0.06f, 1f, 0.01f), CartPoint(0.06f, 0.85f, 0.01f), CartPoint(0f, 0.82f, 0.02f))
        CartKind.PlainCart -> box(0f, 0f, 1f, 1f, 0.05f)
        CartKind.VitaCard -> listOf(CartPoint(0f, 0.09f, 0.03f)) + arc(0.03f, 0.97f, 0.075f, 0f) + listOf(
            CartPoint(1f, 0.09f, 0.03f), CartPoint(1f, 0.16f, 0.01f), CartPoint(0.975f, 0.17f, 0.01f), CartPoint(0.975f, 0.26f, 0.01f), CartPoint(1f, 0.27f, 0.01f), CartPoint(1f, 1f, 0.03f),
            CartPoint(0.13f, 1f, 0.03f), CartPoint(0f, 0.905f, 0.03f), CartPoint(0f, 0.27f, 0.01f), CartPoint(0.025f, 0.26f, 0.01f), CartPoint(0.025f, 0.17f, 0.01f), CartPoint(0f, 0.16f, 0.01f),
        )
        // Half round, half square, with a softly curved foot.
        CartKind.Umd -> (0..28).map { i -> val a = PI * (1 + i / 28.0); CartPoint(0.5f + 0.5f * cos(a).toFloat(), 0.5f + 0.5f * sin(a).toFloat()) } +
            listOf(CartPoint(1f, 0.87f, 0.09f)) + (0..12).map { i -> val t = i / 12f; CartPoint(0.93f - 0.86f * t, 0.925f + 0.075f * sin(PI * t).toFloat()) } + listOf(CartPoint(0f, 0.87f, 0.09f))
        CartKind.Disc, CartKind.MiniDisc -> box(0f, 0f, 1f, 1f, 0.05f)
        CartKind.JewelDisc -> box(0f, 0f, 1f, 1f, 0.03f)
        CartKind.Floppy -> listOf(CartPoint(0f, 0f, 0.03f), CartPoint(0.95f, 0f, 0.01f), CartPoint(1f, 0.05f, 0.01f), CartPoint(1f, 1f, 0.03f), CartPoint(0f, 1f, 0.03f))
        CartKind.Tape -> box(0f, 0f, 1f, 1f, 0.06f)
        CartKind.Digital -> box(0f, 0f, 1f, 1f, 0.09f)
    },
    size,
)

/** The label's outline over a label of [size] (its own box, not the body's). */
internal fun labelOutline(kind: CartKind, size: Size): Path = when {
    kind.round -> Path().apply { addOval(Rect(Offset.Zero, size)) }
    else -> pathOf(
        when (kind) {
            CartKind.DsCard, CartKind.ThreeDsCard -> listOf(CartPoint(0f, 0f, 0.03f), CartPoint(1f, 0f, 0.03f), CartPoint(1f, 1f, 0.03f), CartPoint(0.13f, 1f, 0.02f), CartPoint(0f, 0.88f, 0.02f))
            CartKind.VitaCard -> listOf(CartPoint(0f, 0.045f, 0.02f)) + arc(0.02f, 0.98f, 0.04f, 0f) + listOf(CartPoint(1f, 0.045f, 0.02f), CartPoint(1f, 1f, 0.03f), CartPoint(0f, 1f, 0.03f))
            CartKind.N64 -> listOf(CartPoint(0f, 0.03f, 0.05f)) + arc(0.06f, 0.94f, 0.015f, 0f) + listOf(CartPoint(1f, 0.03f, 0.05f), CartPoint(1f, 1f, 0.05f), CartPoint(0f, 1f, 0.05f))
            CartKind.GameGear -> listOf(CartPoint(0f, 0.12f, 0.1f), CartPoint(0.1f, 0f, 0.1f), CartPoint(0.9f, 0f, 0.1f), CartPoint(1f, 0.12f, 0.1f), CartPoint(1f, 1f, 0.03f), CartPoint(0f, 1f, 0.03f))
            CartKind.MegaDriveJp -> listOf(CartPoint(0f, 0.09f, 0.06f)) + arc(0.05f, 0.95f, 0.05f, 0f) + listOf(CartPoint(1f, 0.09f, 0.06f), CartPoint(1f, 1f, 0.05f), CartPoint(0f, 1f, 0.05f))
            CartKind.Digital -> box(0f, 0f, 1f, 1f, 0.06f)
            CartKind.Nes, CartKind.HuCard, CartKind.MasterSystem -> box(0f, 0f, 1f, 1f, 0.02f)
            else -> box(0f, 0f, 1f, 1f, 0.05f)
        },
        size,
    )
}

/** Draws in fractions of a body: every line, rib and recess below is placed on a [w] by [h] piece of plastic. */
private class CartPen(val d: DrawScope, val body: Color) {
    val w = d.size.width
    val h = d.size.height
    val u = minOf(w, h) * 0.011f
    val dark = lerp(body, Color.Black, 0.38f)
    val light = lerp(body, Color.White, 0.3f)

    private fun rect(l: Float, t: Float, r: Float, b: Float) = Rect(l * w, t * h, r * w, b * h)

    fun fill(l: Float, t: Float, r: Float, b: Float, color: Color, round: Float = 0f) =
        rect(l, t, r, b).let { d.drawRoundRect(color, it.topLeft, it.size, CornerRadius(round * minOf(w, h))) }

    /** A cut line: dark, with the light catching its lower side. */
    fun groove(x0: Float, y0: Float, x1: Float, y1: Float, strength: Float = 1f) {
        val a = Offset(x0 * w, y0 * h)
        val b = Offset(x1 * w, y1 * h)
        val off = if (kotlin.math.abs(b.x - a.x) > kotlin.math.abs(b.y - a.y)) Offset(0f, u) else Offset(u, 0f)
        d.drawLine(light.copy(alpha = 0.55f * strength), a + off, b + off, u)
        d.drawLine(dark.copy(alpha = 0.9f * strength), a, b, u, StrokeCap.Round)
    }

    /** [n] cut lines across, evenly from [t] to [b]. */
    fun ribs(l: Float, t: Float, r: Float, b: Float, n: Int) { for (i in 0 until n) (t + (b - t) * i / (n - 1).coerceAtLeast(1)).let { groove(l, it, r, it) } }

    /** [n] cut lines down, evenly from [l] to [r]. */
    fun bars(l: Float, t: Float, r: Float, b: Float, n: Int) { for (i in 0 until n) (l + (r - l) * i / (n - 1).coerceAtLeast(1)).let { groove(it, t, it, b) } }

    /** A shallow well: shaded at its top, lit at its foot. */
    fun well(l: Float, t: Float, r: Float, b: Float, round: Float, depth: Float = 0.2f) {
        val q = rect(l, t, r, b)
        val c = CornerRadius(minOf(round * minOf(w, h), q.height / 2, q.width / 2))
        d.drawRoundRect(light.copy(alpha = 0.6f), q.topLeft + Offset(0f, u), q.size, c)
        d.drawRoundRect(Brush.verticalGradient(listOf(lerp(body, Color.Black, depth + 0.14f), lerp(body, Color.Black, depth * 0.45f)), q.top, q.bottom), q.topLeft, q.size, c)
    }

    /** A raised plate: lit at its top, shaded at its foot. */
    fun plate(l: Float, t: Float, r: Float, b: Float, round: Float, color: Color = body) {
        val q = rect(l, t, r, b)
        val c = CornerRadius(round * minOf(w, h))
        d.drawRoundRect(Color.Black.copy(alpha = 0.28f), q.topLeft + Offset(0f, u * 1.4f), q.size, c)
        d.drawRoundRect(Brush.verticalGradient(listOf(lerp(color, Color.White, 0.16f), color, lerp(color, Color.Black, 0.1f)), q.top, q.bottom), q.topLeft, q.size, c)
        d.drawRoundRect(light.copy(alpha = 0.35f), q.topLeft, q.size, c, style = Stroke(u * 0.7f))
    }

    /** A roll of plastic across the top, as a handle: round, so lit along its upper third. */
    fun roll(l: Float, t: Float, r: Float, b: Float) {
        val q = rect(l, t, r, b)
        d.drawRoundRect(
            Brush.verticalGradient(0f to lerp(body, Color.Black, 0.1f), 0.32f to lerp(body, Color.White, 0.3f), 0.6f to body, 1f to lerp(body, Color.Black, 0.5f), startY = q.top, endY = q.bottom),
            q.topLeft, q.size, CornerRadius(q.height * 0.45f),
        )
    }

    /** The arrow that says which way in. */
    fun arrow(x: Float, y: Float, wide: Float = 0.07f) {
        val half = wide * minOf(w, h)
        val c = Offset(x * w, y * h)
        val p = Path().apply { moveTo(c.x - half, c.y - half * 0.45f); lineTo(c.x + half, c.y - half * 0.45f); lineTo(c.x, c.y + half * 0.55f); close() }
        d.translate(0f, u) { drawPath(p, light.copy(alpha = 0.5f)) }
        d.drawPath(p, dark)
    }

    fun screw(x: Float, y: Float, r: Float = 0.022f) {
        val c = Offset(x * w, y * h)
        val rr = r * minOf(w, h) * 1.4f
        d.drawCircle(lerp(body, Color.Black, 0.5f), rr, c)
        d.drawCircle(Color(0xFFB9B2A2), rr * 0.62f, c)
        d.drawCircle(Color(0xFF6B665B), rr * 0.25f, c)
    }

    /** Gold contacts side by side. */
    fun contacts(l: Float, t: Float, r: Float, b: Float, n: Int, alpha: Float = 1f) {
        val step = (r - l) / n
        for (i in 0 until n) fill(l + step * (i + 0.18f), t, l + step * (i + 0.82f), b, Color(0xFFD3AE55).copy(alpha = alpha))
    }
}

/**
 * The plastic of [look] over the whole of this scope, with everything that makes it recognisable. The label lies on it
 * where [CartKind.label] says; here only the seat it lies in is drawn.
 */
internal fun DrawScope.cartBody(look: CartLook) {
    val kind = look.kind
    val body = Color(look.body)
    val outline = cartOutline(kind, size)
    val pen = CartPen(this, body)
    val clear = kind == CartKind.GameBoyColor
    clipPath(outline) {
        if (clear) {
            // See-through: the board and its contacts behind the plastic.
            drawRect(Color(0xFF33363E))
            pen.fill(0.08f, 0.24f, 0.92f, 0.95f, Color(0xFF2E6B4C))
            pen.fill(0.08f, 0.24f, 0.92f, 0.27f, Color(0xFF1F4C36))
            pen.fill(0.7f, 0.25f, 0.9f, 0.4f, Color(0xFF26282C))
            pen.contacts(0.1f, 0.88f, 0.9f, 0.96f, 22)
            drawRect(Brush.verticalGradient(listOf(body.copy(alpha = 0.5f), body.copy(alpha = 0.26f), body.copy(alpha = 0.34f))))
        } else drawRect(Brush.verticalGradient(listOf(lerp(body, Color.White, 0.13f), body, lerp(body, Color.Black, 0.13f))))
        details(look, pen)
    }
    // The edge: light from above, its own shade below, and a thin line that keeps dark plastic off dark foam.
    clipPath(outline) {
        val s = Stroke(pen.u * 2.4f, join = StrokeJoin.Round)
        translate(0f, pen.u * 0.9f) { drawPath(outline, Color.White.copy(alpha = if (clear) 0.6f else 0.34f), style = s) }
        translate(0f, -pen.u * 0.9f) { drawPath(outline, Color.Black.copy(alpha = 0.24f), style = s) }
    }
    drawPath(outline, if (lum(body) < 0.4f) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.3f), style = Stroke(pen.u * 0.7f))
    if (!kind.round) seat(kind, pen)
}

private fun lum(c: Color) = 0.3f * c.red + 0.59f * c.green + 0.11f * c.blue

/** The dip a label lies in: a hair wider than it. */
private fun DrawScope.seat(kind: CartKind, pen: CartPen) {
    val l = kind.label
    val at = Offset(l[0] * size.width, l[1] * size.height)
    val of = Size(size.width * (1 - l[0] - l[2]), size.height * (1 - l[1] - l[3]))
    val path = labelOutline(kind, of)
    translate(at.x, at.y + pen.u * 0.8f) { drawPath(path, pen.light.copy(alpha = 0.6f), style = Stroke(pen.u * 2f)) }
    translate(at.x, at.y) { drawPath(path, pen.dark, style = Stroke(pen.u * 2f)) }
}

private fun DrawScope.details(look: CartLook, p: CartPen) {
    when (look.kind) {
        CartKind.SwitchCard, CartKind.Switch2Card -> { p.well(0.26f, 0.045f, 0.74f, 0.068f, 0.02f); p.arrow(0.5f, 0.915f, 0.06f) }
        CartKind.DsCard -> p.arrow(0.5f, 0.935f, 0.035f)
        CartKind.ThreeDsCard -> { p.groove(0.935f, 0f, 0.935f, 0.19f, 0.5f); p.arrow(0.47f, 0.94f, 0.035f) }
        CartKind.GameBoy -> {
            p.well(0.17f, 0.065f, 0.83f, 0.2f, 0.08f)
            p.ribs(0f, 0.08f, 0.12f, 0.25f, 5); p.ribs(0.88f, 0.08f, 1f, 0.25f, 5)
            p.arrow(0.5f, 0.935f, 0.055f)
        }
        CartKind.GameBoyColor -> {
            // The frosted grip.
            p.fill(0.1f, 0.05f, 0.9f, 0.235f, Color.White.copy(alpha = 0.36f), 0.05f)
            p.fill(0.17f, 0.085f, 0.83f, 0.2f, Color.White.copy(alpha = 0.22f), 0.06f)
            for (i in 0 until 5) { val y = 0.07f + 0.04f * i; p.fill(0f, y, 0.07f, y + 0.012f, Color.White.copy(alpha = 0.45f)); p.fill(0.93f, y, 1f, y + 0.012f, Color.White.copy(alpha = 0.45f)) }
        }
        CartKind.Advance -> {
            // The arched grip.
            val arch = Path().apply { moveTo(size.width * 0.15f, size.height * 0.22f); quadraticTo(size.width * 0.5f, -size.height * 0.02f, size.width * 0.85f, size.height * 0.22f); quadraticTo(size.width * 0.5f, size.height * 0.15f, size.width * 0.15f, size.height * 0.22f); close() }
            translate(0f, p.u) { drawPath(arch, p.light.copy(alpha = 0.6f)) }
            drawPath(arch, p.dark)
            p.groove(0f, 0.27f, 0.09f, 0.27f, 0.6f); p.groove(0.91f, 0.27f, 1f, 0.27f, 0.6f)
            p.arrow(0.5f, 0.925f, 0.07f)
        }
        CartKind.N64 -> {
            p.groove(0.225f, 0f, 0.225f, 1f); p.groove(0.775f, 0f, 0.775f, 1f)
            // The feet at the lower corners.
            p.groove(0f, 0.8f, 0.05f, 0.8f); p.groove(0.05f, 0.8f, 0.075f, 1f); p.groove(0.95f, 0.8f, 1f, 0.8f); p.groove(0.95f, 0.8f, 0.925f, 1f)
        }
        CartKind.Snes -> {
            p.fill(0f, 0f, 0.165f, 1f, Color.Black.copy(alpha = 0.08f)); p.fill(0.835f, 0f, 1f, 1f, Color.Black.copy(alpha = 0.08f))
            p.ribs(0f, 0.28f, 0.15f, 0.76f, 3); p.ribs(0.85f, 0.28f, 1f, 0.76f, 3)
            p.groove(0.165f, 0f, 0.165f, 1f); p.groove(0.835f, 0f, 0.835f, 1f)
            // The dip under the label, narrower at its foot.
            val dip = Path().apply { moveTo(size.width * 0.3f, size.height * 0.74f); lineTo(size.width * 0.7f, size.height * 0.74f); lineTo(size.width * 0.66f, size.height * 0.92f); lineTo(size.width * 0.34f, size.height * 0.92f); close() }
            translate(0f, p.u) { drawPath(dip, p.light.copy(alpha = 0.55f)) }
            drawPath(dip, Brush.verticalGradient(listOf(lerp(p.body, Color.Black, 0.26f), lerp(p.body, Color.Black, 0.1f)), size.height * 0.74f, size.height * 0.92f))
            p.screw(0.085f, 0.88f, 0.016f); p.screw(0.915f, 0.88f, 0.016f)
        }
        CartKind.SuperFamicom -> {
            p.groove(0.17f, 0.56f, 0.17f, 1f); p.groove(0.83f, 0.56f, 0.83f, 1f); p.groove(0.17f, 0.56f, 0.83f, 0.56f, 0.7f)
            p.well(0.23f, 0.63f, 0.77f, 0.7f, 0.02f, 0.3f)
            p.ribs(0f, 0.12f, 0.035f, 0.26f, 4); p.ribs(0.965f, 0.12f, 1f, 0.26f, 4)
            p.screw(0.065f, 0.92f); p.screw(0.935f, 0.92f)
        }
        CartKind.Nes -> {
            p.fill(0.155f, 0f, 0.375f, 0.82f, Color.Black.copy(alpha = 0.1f))
            p.ribs(0.16f, 0.035f, 0.37f, 0.8f, 24)
            p.groove(0.155f, 0f, 0.155f, 1f); p.groove(0.375f, 0f, 0.375f, 1f)
            p.arrow(0.65f, 0.78f, 0.045f)
            p.groove(0.06f, 0.82f, 0.94f, 0.82f, 0.5f)
        }
        CartKind.Famicom -> { p.groove(0f, 0.045f, 1f, 0.045f, 0.5f); p.groove(0.075f, 0.86f, 0.925f, 0.86f, 0.7f); p.bars(0.012f, 0.12f, 0.035f, 0.78f, 2); p.bars(0.965f, 0.12f, 0.988f, 0.78f, 2) }
        CartKind.DiskCard -> {
            p.well(0.31f, 0.02f, 0.69f, 0.53f, 0.19f, 0.06f)
            // The slot the head reads through, and the metal hub.
            p.fill(0.445f, 0.04f, 0.555f, 0.31f, Color(0xFF3B2A20)); p.fill(0.475f, 0.04f, 0.525f, 0.31f, Color(0xFF5A4436))
            val hub = Offset(size.width * 0.5f, size.height * 0.43f)
            val r = size.width * 0.095f
            drawCircle(Color(0xFF8C8A84), r, hub); drawCircle(Color(0xFFD9D7D0), r * 0.86f, hub); drawCircle(Color(0xFFA5A39C), r * 0.4f, hub)
            drawCircle(Color(0xFF4A4438), r * 0.12f, hub + Offset(-r * 0.6f, -r * 0.2f))
            for (x in listOf(0.03f, 0.92f)) { p.fill(x, 0.055f, x + 0.05f, 0.12f, Color(0xFF7A5710), 0.01f); p.fill(x + 0.012f, 0.066f, x + 0.038f, 0.1f, Color(0xFFF2D07A)) }
            p.well(0.14f, 0.9f, 0.86f, 0.97f, 0.02f, 0.1f)
        }
        CartKind.VirtualBoy -> { p.fill(0f, 0.84f, 1f, 1f, Color(0xFF2B2A2C)); p.groove(0f, 0.84f, 1f, 0.84f); p.groove(0.075f, 0f, 0.075f, 0.84f); p.groove(0.925f, 0f, 0.925f, 0.84f); p.arrow(0.5f, 0.775f, 0.04f) }
        CartKind.Genesis -> {
            p.ribs(0f, 0.28f, 0.065f, 0.5f, 4); p.ribs(0.935f, 0.28f, 1f, 0.5f, 4)
            p.groove(0.035f, 0.64f, 0.09f, 0.64f); p.groove(0.91f, 0.64f, 0.965f, 0.64f)
            p.plate(0.2f, 0.8f, 0.8f, 0.92f, 0.02f)
        }
        CartKind.MegaDriveJp -> { p.ribs(0.02f, 0.42f, 0.08f, 0.62f, 4); p.ribs(0.92f, 0.42f, 0.98f, 0.62f, 4); p.groove(0.12f, 0.84f, 0.88f, 0.84f) }
        CartKind.MasterSystem -> {
            // The red strip with its white grid.
            p.fill(0.035f, 0.05f, 0.965f, 0.235f, Color(0xFFC63B38))
            for (i in 1 until 36) { val x = 0.035f + 0.93f * i / 36; p.fill(x, 0.05f, x + 0.0018f, 0.235f, Color.White.copy(alpha = 0.6f)) }
            for (i in 1 until 5) { val y = 0.05f + 0.185f * i / 5; p.fill(0.035f, y, 0.965f, y + 0.0032f, Color.White.copy(alpha = 0.6f)) }
            p.ribs(0f, 0.275f, 1f, 0.355f, 3)
        }
        CartKind.Sg1000 -> { p.ribs(0f, 0.06f, 0.055f, 0.6f, 16); p.ribs(0.945f, 0.06f, 1f, 0.6f, 16); p.groove(0f, 0.7f, 1f, 0.7f, 0.5f) }
        CartKind.GameGear -> {
            p.roll(-0.02f, 0f, 1.02f, 0.13f)
            p.ribs(0.25f, 0.095f, 0.75f, 0.155f, 4)
            p.groove(0.06f, 0.2f, 0.06f, 0.4f, 0.7f); p.groove(0.94f, 0.2f, 0.94f, 0.4f, 0.7f)
            p.well(0.34f, 0.81f, 0.66f, 0.91f, 0.05f, 0.12f)
        }
        CartKind.HuCard -> {
            p.fill(0.02f, 0.035f, 0.98f, 0.385f, Color(0xFF17181B), 0.05f)
            p.contacts(0.03f, 0.02f, 0.97f, 0.075f, 30)
            p.arrow(0.5f, 0.955f, 0.05f)
        }
        CartKind.NeoGeo -> {
            p.groove(0.2f, 0f, 0.2f, 0.7f, 0.5f); p.groove(0.8f, 0f, 0.8f, 0.7f, 0.5f)
            p.ribs(0f, 0.8f, 0.46f, 0.95f, 5); p.ribs(0.54f, 0.8f, 1f, 0.95f, 5); p.ribs(0f, 0.71f, 0.1f, 0.77f, 3); p.ribs(0.9f, 0.71f, 1f, 0.77f, 3)
        }
        CartKind.NeoPocket -> { p.roll(0f, 0f, 1f, 0.15f); p.ribs(0.04f, 0.175f, 0.96f, 0.25f, 5); p.arrow(0.5f, 0.905f, 0.06f); p.well(0.1f, 0.87f, 0.34f, 0.94f, 0.02f, 0.1f); p.well(0.66f, 0.87f, 0.9f, 0.94f, 0.02f, 0.1f) }
        CartKind.Jaguar -> { p.roll(0f, 0f, 1f, 0.16f); p.ribs(0.05f, 0.715f, 0.95f, 0.97f, 10) }
        CartKind.Atari2600 -> { p.ribs(0.03f, 0.8f, 0.97f, 0.96f, 8); p.bars(0.02f, 0.03f, 0.045f, 0.75f, 2); p.bars(0.955f, 0.03f, 0.98f, 0.75f, 2) }
        CartKind.Atari7800 -> { p.groove(0f, 0.81f, 1f, 0.81f); p.ribs(0.03f, 0.87f, 0.97f, 0.96f, 4) }
        CartKind.Atari5200 -> { p.ribs(0f, 0.05f, 0.085f, 0.93f, 19); p.ribs(0.915f, 0.05f, 1f, 0.93f, 19); p.groove(0.1f, 0f, 0.1f, 1f, 0.7f); p.groove(0.9f, 0f, 0.9f, 1f, 0.7f); p.groove(0.1f, 0.88f, 0.9f, 0.88f) }
        CartKind.Coleco -> { p.fill(0.095f, 0.058f, 0.905f, 0.725f, Color(0xFFE6E6E4), 0.035f); p.fill(0.105f, 0.067f, 0.895f, 0.716f, p.body, 0.03f); p.groove(0f, 0.8f, 1f, 0.8f, 0.6f) }
        CartKind.ChannelF -> { p.groove(0f, 0.74f, 1f, 0.74f); p.screw(0.24f, 0.87f, 0.016f); p.screw(0.76f, 0.87f, 0.016f); p.ribs(0f, 0.8f, 0.06f, 0.95f, 6); p.ribs(0.94f, 0.8f, 1f, 0.95f, 6) }
        CartKind.CombCard -> { p.fill(0.06f, 0.85f, 0.94f, 1f, Color(0xFF2C2D30)); p.contacts(0.08f, 0.87f, 0.92f, 1f, 16); p.ribs(0.3f, 0.035f, 0.7f, 0.065f, 2) }
        CartKind.PlainCart -> { p.groove(0f, 0.8f, 1f, 0.8f); p.ribs(0.12f, 0.86f, 0.88f, 0.94f, 3) }
        CartKind.VitaCard -> p.arrow(0.5f, 0.925f, 0.07f)
        CartKind.Umd -> {
            // The window's rim, and the marks at the two lower corners.
            val c = labelCentre(look.kind)
            val r = size.width * (1 - 2 * look.kind.label[0]) / 2
            drawCircle(p.dark.copy(alpha = 0.55f), r + p.u * 1.6f, c, style = Stroke(p.u * 1.6f))
            p.well(0.06f, 0.845f, 0.13f, 0.875f, 0.02f, 0.1f); p.well(0.87f, 0.845f, 0.94f, 0.875f, 0.02f, 0.1f)
        }
        CartKind.Disc, CartKind.MiniDisc, CartKind.JewelDisc -> tray(look, p)
        CartKind.Floppy -> {
            // The metal shutter with its window, and the holes at the foot.
            p.fill(0.24f, 0f, 0.8f, 0.33f, lerp(p.body, Color.Black, 0.3f), 0.01f)
            p.fill(0.24f, 0f, 0.7f, 0.32f, Color(0xFFB9BEC6), 0.02f); p.fill(0.24f, 0f, 0.7f, 0.05f, Color(0xFFDCE0E5), 0.02f); p.fill(0.52f, 0.05f, 0.64f, 0.27f, Color(0xFF23252B), 0.01f)
            p.fill(0.03f, 0.92f, 0.075f, 0.965f, Color(0xFF17181C)); p.fill(0.925f, 0.92f, 0.97f, 0.965f, Color(0xFF17181C))
        }
        CartKind.Tape -> {
            // The window with its two reels, and the thicker foot.
            p.well(0.2f, 0.58f, 0.8f, 0.78f, 0.04f, 0.5f)
            p.fill(0.4f, 0.605f, 0.6f, 0.755f, Color(0xFF6B4A35))
            for (x in listOf(0.29f, 0.71f)) { val c = Offset(size.width * x, size.height * 0.68f); drawCircle(Color(0xFFE9E7E0), size.height * 0.085f, c); drawCircle(Color(0xFF1B1C20), size.height * 0.05f, c) }
            val foot = Path().apply { moveTo(size.width * 0.2f, size.height); lineTo(size.width * 0.24f, size.height * 0.84f); lineTo(size.width * 0.76f, size.height * 0.84f); lineTo(size.width * 0.8f, size.height); close() }
            drawPath(foot, lerp(p.body, Color.White, 0.09f)); drawPath(foot, p.dark, style = Stroke(p.u))
            for (x in listOf(0.035f, 0.965f)) for (y in listOf(0.06f, 0.94f)) p.screw(x, y, 0.014f)
        }
        CartKind.Digital -> Unit
    }
}

private fun DrawScope.labelCentre(kind: CartKind): Offset {
    val l = kind.label
    return Offset(size.width * (1 + l[0] - l[2]) / 2, size.height * (1 + l[1] - l[3]) / 2)
}

/** A case's tray: the round well a disc lies in, the finger dips beside it, and a CD case's hinge strip. */
private fun DrawScope.tray(look: CartLook, p: CartPen) {
    val kind = look.kind
    val c = labelCentre(kind)
    val r = size.height * (1 - kind.label[1] - kind.label[3]) / 2
    val deep = lerp(p.body, Color.Black, 0.32f)
    if (kind == CartKind.JewelDisc) {
        p.fill(0f, 0f, 0.105f, 1f, Color(look.strip))
        p.fill(0f, 0f, 0.105f, 0.02f, Color.White.copy(alpha = 0.3f))
        p.ribs(0.105f, 0.03f, 0.13f, 0.97f, 30)
        p.groove(0.105f, 0f, 0.105f, 1f)
    }
    // Where a finger gets under the disc.
    val out = r * 0.93f
    val dips = if (kind == CartKind.JewelDisc) listOf(45.0, 135.0, 225.0, 315.0) else listOf(45.0, 225.0)
    for (a in dips) (a * PI / 180).let { drawCircle(deep, r * 0.3f, c + Offset((cos(it) * out).toFloat(), (sin(it) * out).toFloat())) }
    drawCircle(p.light.copy(alpha = 0.5f), r * 1.045f, c + Offset(0f, p.u))
    drawCircle(Brush.verticalGradient(listOf(lerp(p.body, Color.Black, 0.45f), deep), c.y - r, c.y + r), r * 1.045f, c)
    if (kind == CartKind.MiniDisc) {
        // A full-sized well round the small one.
        drawCircle(p.light.copy(alpha = 0.35f), size.height * 0.455f, c, style = Stroke(p.u * 1.2f))
        drawCircle(p.dark, size.height * 0.447f, c, style = Stroke(p.u * 1.2f))
    }
}

/** What lies over the label: a disc's middle and rim, an UMD's white centre, a glass edge. Null kinds have none. */
internal fun hasOver(kind: CartKind): Boolean = kind.round || kind == CartKind.Digital

internal fun DrawScope.cartOver(look: CartLook) {
    val kind = look.kind
    val c = labelCentre(kind)
    val l = kind.label
    val r = size.height * (1 - l[1] - l[3]) / 2
    val u = minOf(size.width, size.height) * 0.011f
    fun sheen(alpha: Float) = drawCircle(
        Brush.sweepGradient(
            listOf(Color.Transparent, Color(0xFFFFFFFF).copy(alpha = alpha), Color(0xFF7FE0FF).copy(alpha = alpha * 0.7f), Color.Transparent, Color.Transparent, Color(0xFFFFC27F).copy(alpha = alpha * 0.6f), Color.White.copy(alpha = alpha), Color.Transparent), c,
        ),
        r, c,
    )
    when {
        kind == CartKind.Umd -> {
            sheen(0.15f)
            // The shell's white centre.
            drawCircle(Color.Black.copy(alpha = 0.25f), r * 0.35f, c + Offset(0f, u * 0.8f))
            drawCircle(Brush.verticalGradient(listOf(Color.White, Color(0xFFE4E4E4)), c.y - r * 0.33f, c.y + r * 0.33f), r * 0.33f, c)
            drawCircle(Color.White.copy(alpha = 0.6f), r, c, style = Stroke(u * 1.2f))
        }
        kind.disc -> {
            val rim = Color(look.rim)
            sheen(0.15f)
            // The clear edge shows the data side's colour, and the clear middle the tray and its hub.
            drawCircle(rim, r - u * 1.3f, c, style = Stroke(u * 2.6f))
            drawCircle(Color.White.copy(alpha = 0.45f), r - u * 0.3f, c, style = Stroke(u * 0.6f))
            val inner = if (kind == CartKind.MiniDisc) 0.38f else 0.28f
            drawCircle(rim, r * inner, c)
            if (look.kind == CartKind.JewelDisc && look.rim == 0xFFD8D2C4) drawCircle(Color.Black.copy(alpha = 0.35f), r * (inner + 0.02f), c, style = Stroke(u))
            drawCircle(Color.Black.copy(alpha = 0.3f), r * inner, c, style = Stroke(u * 0.7f))
            drawCircle(lerp(rim, Color.White, 0.35f).copy(alpha = 0.8f), r * inner * 0.72f, c, style = Stroke(u))
            val hub = Color(look.body)
            drawCircle(lerp(hub, Color.Black, 0.5f), r * inner * 0.5f, c)
            drawCircle(lerp(hub, Color.White, 0.16f), r * inner * 0.36f, c)
        }
        kind == CartKind.Digital -> {
            // Glass over a framed picture.
            val glass = Path().apply { addRoundRect(RoundRect(Rect(size.width * l[0], size.height * l[1], size.width * (1 - l[2]), size.height * (1 - l[3])), CornerRadius(size.width * 0.05f))) }
            drawPath(glass, Color.White.copy(alpha = 0.22f), style = Stroke(u))
            clipPath(glass) {
                val shine = Path().apply { moveTo(0f, 0f); lineTo(size.width * 0.75f, 0f); lineTo(size.width * 0.2f, size.height * 0.62f); lineTo(0f, size.height * 0.62f); close() }
                drawPath(shine, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.13f), Color.White.copy(alpha = 0.02f)), 0f, size.height * 0.62f))
            }
        }
    }
}

/** The cut-out in the foam: [kind]'s own outline, [gap] px wider all round, shaded deep inside with a lit lower lip. */
internal fun DrawScope.cartHole(kind: CartKind, gap: Float) {
    val outline = cartOutline(kind, size)
    val wide = Stroke(gap * 2f, join = StrokeJoin.Round)
    val lip = Color.White.copy(alpha = 0.13f)
    translate(0f, gap * 0.35f) { drawPath(outline, lip, style = wide) }
    val deep = Brush.verticalGradient(listOf(Color(0xFF09090B), Color(0xFF131418), Color(0xFF1D1E23)))
    drawPath(outline, deep)
    drawPath(outline, deep, style = wide)
}
