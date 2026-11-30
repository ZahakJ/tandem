package io.github.zahakj.tandem

import kotlinx.serialization.Serializable
import java.text.Normalizer
import java.util.Locale

/*
 * The Wi-Fi and Bluetooth lists behind the quick panel's hold-A popups (ui/RadioPopups.kt), as pure Kotlin: reading
 * what `cmd wifi` prints, folding a scan into one row per network, signal bars, which security a network asks for,
 * the order both lists are shown in (sorted, searched, and held still while you move through them). Radios.kt does
 * the Android side.
 */

/** How a radio list is sorted. */
@Serializable
enum class RadioSort { Signal, Name }

/** A part of a list, in the order they show. */
enum class RadioSection { Saved, Nearby }

/**
 * How a list is shown, remembered per radio (Settings.wifiList, Settings.btList): [sort], your networks in range
 * first ([savedFirst], Wi-Fi only: Bluetooth always puts connected and paired devices first) and [hideWeak] (one bar).
 */
@Serializable
data class RadioListPrefs(val sort: RadioSort = RadioSort.Signal, val savedFirst: Boolean = true, val hideWeak: Boolean = false)

/** Searching a list, and keeping it still while it is in use. Shared by the Wi-Fi and Bluetooth lists. */
object RadioFind {
    private val MARKS = Regex("""\p{Mn}+""")
    private val SPACE = Regex("""\s+""")

    /** A name as search compares it: lower case, without accents (Café is cafe), full-width letters made plain. */
    fun fold(s: String): String = MARKS.replace(Normalizer.normalize(s, Normalizer.Form.NFKD), "").lowercase(Locale.ROOT)

    /** Every word of [query] is somewhere in [name]; an empty query matches everything. */
    fun matches(name: String, query: String): Boolean {
        val words = fold(query).split(SPACE).filter { it.isNotEmpty() }
        if (words.isEmpty()) return true
        val n = fold(name)
        return words.all { it in n }
    }

    /**
     * The order to show [sorted] (keys, in sorted order) in, given the order shown last ([previous]) and the row
     * highlighted ([anchor]). With the highlight on one of these rows, the list holds still: rows keep their places
     * and only change their values, rows gone drop out, and a new row goes where it sorts but never above the
     * highlighted one, so nothing shifts it or takes its place. With no highlight among them, [sorted] as it is.
     */
    fun settle(previous: List<String>, sorted: List<String>, anchor: String?): List<String> {
        if (anchor == null || previous.isEmpty() || anchor !in sorted) return sorted
        val present = sorted.toHashSet()
        val kept = previous.filterTo(ArrayList()) { it in present }
        val at = kept.indexOf(anchor)
        if (at < 0) return sorted
        val rank = HashMap<String, Int>().apply { sorted.forEachIndexed { i, k -> put(k, i) } }
        val shown = kept.toHashSet()
        for (k in sorted) {
            if (k in shown) continue
            val r = rank.getValue(k)
            val to = (at + 1 until kept.size).firstOrNull { rank.getValue(kept[it]) > r } ?: kept.size
            kept.add(to, k)
        }
        return kept
    }

    /**
     * The key a page jump lands on: [by] pages of [page] rows from [from] in [keys], stopping at either end. From
     * nothing (or a key not in the list) it starts at the top. Null with no keys.
     */
    fun page(keys: List<String>, from: String?, by: Int, page: Int): String? {
        if (keys.isEmpty()) return null
        val i = keys.indexOf(from)
        if (i < 0) return keys.first()
        return keys[(i + by * page.coerceAtLeast(1)).coerceIn(0, keys.size - 1)]
    }
}

/** What a Wi-Fi network asks for to join. [family] is what a saved network and a scan are matched by. */
enum class WifiSecurity(val family: Int) {
    Open(0), Owe(0), Wep(1), Wpa2(2), Wpa3(2), Enterprise(3);

    /** A password is typed to join. */
    val needsPassword: Boolean get() = this == Wep || this == Wpa2 || this == Wpa3

    /**
     * The word `cmd wifi connect-network` takes for it, or null when Tandem can't join it itself (WEP, which Android
     * 13 no longer joins from the shell, and enterprise logins, which need certificates): Android's own page then.
     */
    val shellArg: String? get() = when (this) {
        Open -> "open"
        Owe -> "owe"
        Wpa2 -> "wpa2"
        Wpa3 -> "wpa3"
        Wep, Enterprise -> null
    }
}

/**
 * One line of `cmd wifi list-scan-results`: one access point (BSSID) of a network. [age] is how many seconds ago
 * Android last heard it (null where the build doesn't say).
 */
data class WifiScan(val bssid: String, val ssid: String, val freq: Int, val rssi: Int, val flags: String, val age: Double? = null) {
    val security: WifiSecurity get() = WifiText.security(flags)
}

/** One saved network (`cmd wifi list-networks`). */
data class WifiSaved(val id: Int, val ssid: String, val security: WifiSecurity)

/** The network Wi-Fi is on now. [ssid] is null when Android won't say (without Shizuku). */
data class WifiLink(val ssid: String?, val rssi: Int?, val freq: Int?, val ip: String?, val netId: Int? = null, val speedMbps: Int? = null)

/** What `cmd wifi status` says: Wi-Fi on or off, and the network it is on, if any. */
data class WifiStatus(val enabled: Boolean, val link: WifiLink?)

/**
 * A network as the popup lists it: its strongest access point, whether it is saved or the one Wi-Fi is on, every
 * band its access points are on ([bands], low to high) and how many there are ([aps]).
 */
data class WifiNet(
    val ssid: String, val security: WifiSecurity, val rssi: Int, val freq: Int,
    val saved: WifiSaved?, val connected: Boolean,
    val bands: List<WifiBand> = listOfNotNull(WifiBand.of(freq)), val aps: Int = 1,
) {
    val bars: Int get() = WifiText.bars(rssi)
}

/** How fresh the list is: the scan Android last finished, against the one Tandem asked for. */
enum class WifiFreshness {
    /** Nothing read yet. */
    Unknown,
    /** A scan was asked for a moment ago and is under way. */
    Scanning,
    /** Results from a recent scan. */
    Fresh,
    /** Android hasn't scanned for a while although Tandem asked: it paces scans (four every two minutes). */
    Stale,
}

/** Wi-Fi bands, by frequency. */
enum class WifiBand { Ghz24, Ghz5, Ghz6, Other;
    companion object {
        fun of(mhz: Int?): WifiBand? = when (mhz) {
            null -> null
            in 2400..2500 -> Ghz24
            in 4900..5899 -> Ghz5
            in 5925..7125 -> Ghz6
            else -> Other
        }
    }
}

object WifiText {
    private val MAC = Regex("""^[0-9A-Fa-f]{2}(:[0-9A-Fa-f]{2}){5}$""")
    // BSSID, frequency, the level (and on some builds each radio chain's: -64(0:-65)(1:-66)), the age, then the rest.
    private val SCAN = Regex("""^\s*([0-9A-Fa-f]{2}(?::[0-9A-Fa-f]{2}){5})\s+(\d+)\s+(-?\d+)(?:\([^)]*\))*\s+(\S+)\s+(.*)$""")
    private val FLAGS = Regex("""^(.*?)\s*((?:\[[^\]]*])*)\s*$""")

    /** Every access point in `cmd wifi list-scan-results`; hidden networks keep an empty [WifiScan.ssid]. */
    fun scanResults(out: String): List<WifiScan> = out.lineSequence().mapNotNull { line ->
        val m = SCAN.find(line) ?: return@mapNotNull null
        val (bssid, freq, rssi, age, rest) = m.destructured
        val f = FLAGS.find(rest) ?: return@mapNotNull null
        WifiScan(bssid.lowercase(), ssidOf(f.groupValues[1]), freq.toIntOrNull() ?: 0, rssi.toIntOrNull() ?: -100, f.groupValues[2], ageOf(age))
    }.toList()

    /** "2.512" seconds; ">1000.0" (older than that) reads as 1000; "___?" (not known) as null. */
    internal fun ageOf(raw: String): Double? = raw.trimStart('>', '<', '~').toDoubleOrNull()?.takeIf { it >= 0 }

    /** Android 13 prints a name in quotes ("Home"), older builds bare; a hidden network is blank. */
    internal fun ssidOf(raw: String): String {
        val t = raw.trim()
        val s = if (t.length >= 2 && t.startsWith('"') && t.endsWith('"')) t.substring(1, t.length - 1) else t
        return if (s == "<unknown ssid>" || s.all { it == '\u0000' }) "" else s
    }

    /** The security a scan's flags ([WPA2-PSK-CCMP][RSN-PSK+SAE-CCMP][ESS]) ask for. */
    fun security(flags: String): WifiSecurity {
        val f = flags.uppercase()
        return when {
            "EAP" in f || "SUITE_B" in f || "SUITE-B" in f -> WifiSecurity.Enterprise
            // WPA2 with WPA3 beside it (transition mode) joins as WPA2.
            "PSK" in f -> WifiSecurity.Wpa2
            "SAE" in f -> WifiSecurity.Wpa3
            "OWE" in f -> WifiSecurity.Owe
            "WEP" in f -> WifiSecurity.Wep
            else -> WifiSecurity.Open
        }
    }

    /** A saved network's security as `cmd wifi list-networks` names it (wpa2-psk, sae, open, owe, wep, wpa2-eap…). */
    fun savedSecurity(name: String): WifiSecurity {
        val n = name.lowercase()
        return when {
            "eap" in n || "enterprise" in n || "suite" in n || "passpoint" in n || "wapi-cert" in n -> WifiSecurity.Enterprise
            "psk" in n -> WifiSecurity.Wpa2
            "sae" in n -> WifiSecurity.Wpa3
            "owe" in n -> WifiSecurity.Owe
            "wep" in n -> WifiSecurity.Wep
            else -> WifiSecurity.Open
        }
    }

    /** `cmd wifi list-networks`: a header, then "id  SSID  security" per saved network (an SSID may hold spaces). */
    fun savedNetworks(out: String): List<WifiSaved> = out.lineSequence().mapNotNull { line ->
        val t = line.trim()
        val id = t.substringBefore(' ').toIntOrNull() ?: return@mapNotNull null
        val rest = t.substringAfter(' ').trim()
        val cut = rest.lastIndexOf(' ')
        if (cut <= 0) return@mapNotNull null
        val ssid = ssidOf(rest.substring(0, cut))
        if (ssid.isEmpty()) null else WifiSaved(id, ssid, savedSecurity(rest.substring(cut + 1)))
    }.toList()

    /** `cmd wifi status`: on or off, and the network it is connected to (its WifiInfo line). Null when unreadable. */
    fun status(out: String): WifiStatus? {
        if (out.isBlank()) return null
        val enabled = when {
            Regex("""Wifi is (disabled|not enabled)""", RegexOption.IGNORE_CASE).containsMatchIn(out) -> false
            Regex("""Wifi is enabled""", RegexOption.IGNORE_CASE).containsMatchIn(out) -> true
            else -> return null
        }
        if (!enabled) return WifiStatus(false, null)
        val named = Regex("""Wifi is connected to "(.*)"""").find(out)?.groupValues?.get(1)
        val info = out.lineSequence().firstOrNull { "WifiInfo:" in it && "SSID:" in it }
        if (named == null && (info == null || "Wifi is not connected" in out)) return WifiStatus(true, null)
        fun num(re: String) = info?.let { Regex(re).find(it)?.groupValues?.get(1)?.toIntOrNull() }
        val ssid = named ?: info?.let { Regex("""SSID: ("?)(.*?)\1, BSSID""").find(it)?.groupValues?.get(2) }?.let(::ssidOf)
        val ip = info?.let { Regex("""IP: /?(\d{1,3}(?:\.\d{1,3}){3})""").find(it)?.groupValues?.get(1) }
        val link = WifiLink(
            ssid?.ifEmpty { null }, num("""RSSI: (-?\d+)"""), num("""Frequency: (\d+)\s*MHz"""), ip,
            num("""Net ID: (-?\d+)""")?.takeIf { it >= 0 }, num("""(?:^|, )Link speed: (\d+)\s*Mbps"""),
        )
        // Not on a network after all (scanning, or between networks): nothing to show at the top.
        if (link.ssid == null && link.rssi == null) return WifiStatus(true, null)
        return WifiStatus(true, link)
    }

    /** Below this, a network nobody has saved is too faint to join: left out rather than listed as junk. */
    const val FAINT = -89

    /**
     * Every network worth listing, one per name, in no particular order ([arrange] orders them): its strongest access
     * point decides its signal and security, and every access point's band is kept. Hidden ones (no name: the
     * "Hidden network…" row stands for them, [hiddenNearby]), the one Wi-Fi is on ([connected], which has its own
     * card) and unsaved ones too faint to join are left out. A saved one too faint stays, by its signal.
     */
    fun networks(scans: List<WifiScan>, saved: List<WifiSaved>, connected: String?): List<WifiNet> =
        scans.asSequence()
            .filter { it.ssid.isNotBlank() && it.ssid != connected }
            .groupBy { it.ssid }
            .map { (ssid, aps) ->
                val best = aps.maxBy { it.rssi }
                val sec = best.security
                WifiNet(
                    ssid, sec, best.rssi, best.freq, saved.firstOrNull { it.ssid == ssid && it.security.family == sec.family }, false,
                    bands = aps.mapNotNull { WifiBand.of(it.freq) }.filter { it != WifiBand.Other }.distinct().sorted(),
                    aps = aps.map { it.bssid }.distinct().size,
                )
            }
            .filter { it.saved != null || it.rssi >= FAINT }

    /** How many access points nearby keep their name to themselves (said on the "Hidden network…" row). */
    fun hiddenNearby(scans: List<WifiScan>): Int = scans.filter { it.ssid.isBlank() && it.rssi >= FAINT }.map { it.bssid }.distinct().size

    /** Close enough to join. A saved network fainter than this goes with the rest, by its signal, not at the top. */
    fun inRange(net: WifiNet): Boolean = net.rssi >= FAINT

    /** One bar: what Hide weak leaves out. */
    fun weak(rssi: Int?): Boolean = bars(rssi) <= 1

    /** Which part of the list a network goes in: your networks in range (with [RadioListPrefs.savedFirst]), or the rest. */
    fun section(net: WifiNet, prefs: RadioListPrefs): RadioSection =
        if (prefs.savedFirst && net.saved != null && inRange(net)) RadioSection.Saved else RadioSection.Nearby

    /**
     * The networks as the list shows them: those [query] matches (and no weak ones with [RadioListPrefs.hideWeak]),
     * your networks in range first (with [RadioListPrefs.savedFirst]), then by [RadioListPrefs.sort]: strongest first
     * (never weakest first), or by name.
     */
    fun arrange(nets: List<WifiNet>, prefs: RadioListPrefs = RadioListPrefs(), query: String = ""): List<WifiNet> {
        val order = when (prefs.sort) {
            RadioSort.Signal -> compareByDescending<WifiNet> { it.rssi }.thenBy { RadioFind.fold(it.ssid) }.thenBy { it.ssid }
            RadioSort.Name -> compareBy<WifiNet> { RadioFind.fold(it.ssid) }.thenBy { it.ssid }.thenByDescending { it.rssi }
        }
        return nets.filter { RadioFind.matches(it.ssid, query) && !(prefs.hideWeak && weak(it.rssi)) }
            .sortedWith(compareBy<WifiNet> { section(it, prefs) }.then(order))
    }

    /** [networks], [arrange]d. */
    fun nearby(scans: List<WifiScan>, saved: List<WifiSaved>, connected: String?, prefs: RadioListPrefs = RadioListPrefs(), query: String = ""): List<WifiNet> =
        arrange(networks(scans, saved, connected), prefs, query)

    /** How many seconds ago the newest access point in [scans] was heard; null when the build doesn't say. */
    fun newestAge(scans: List<WifiScan>): Double? = scans.mapNotNull { it.age }.minOrNull()

    /**
     * How fresh the list is. [read]: results were read since the popup opened; [askedAgoS]: seconds since Tandem
     * last asked for a scan (null: never); [newestS]: the newest result's age ([newestAge]). A scan takes a few
     * seconds; once it should be done, results no newer than the ask mean Android skipped it (it paces scans).
     */
    fun freshness(read: Boolean, askedAgoS: Double?, newestS: Double?): WifiFreshness = when {
        !read -> if (askedAgoS != null) WifiFreshness.Scanning else WifiFreshness.Unknown
        askedAgoS != null && newestS != null && newestS < askedAgoS -> WifiFreshness.Fresh
        askedAgoS != null && askedAgoS < SCAN_S -> WifiFreshness.Scanning
        askedAgoS != null && newestS != null && newestS > STALE_S -> WifiFreshness.Stale
        else -> WifiFreshness.Fresh
    }

    /** How long a scan may take before its results are expected, in seconds. */
    const val SCAN_S = 6.0

    /** Results older than this (seconds), with a scan asked for and not come, are called out as old. */
    const val STALE_S = 40.0

    /** The signal as a share, 0..100: -100 dBm and below is nothing, -50 and above is full. */
    fun quality(rssi: Int?): Int = if (rssi == null) 0 else ((rssi + 100) * 2).coerceIn(0, 100)

    /** Signal bars from the level: 4 strong down to 1 weak (anything heard at all shows one). */
    fun bars(rssi: Int?): Int = when {
        rssi == null -> 0
        rssi >= -58 -> 4
        rssi >= -68 -> 3
        rssi >= -78 -> 2
        else -> 1
    }

    /** The channel number of a frequency, or null for one off the usual bands. */
    fun channel(mhz: Int?): Int? = when (mhz) {
        null -> null
        2484 -> 14
        in 2412..2472 -> (mhz - 2407) / 5
        in 5160..5885 -> (mhz - 5000) / 5
        in 5955..7115 -> (mhz - 5950) / 5
        else -> null
    }

    /**
     * Whether [password] can be a password for [security]: WPA wants 8 to 63 characters (or 64 hex digits), WEP 5 or
     * 13 (or 10 or 26 hex digits).
     */
    fun passwordFits(security: WifiSecurity, password: String): Boolean = when (security) {
        WifiSecurity.Wpa2, WifiSecurity.Wpa3 -> password.length in 8..63 || (password.length == 64 && password.all { it.isHex() })
        WifiSecurity.Wep -> password.length == 5 || password.length == 13 || ((password.length == 10 || password.length == 26) && password.all { it.isHex() })
        else -> true
    }

    private fun Char.isHex() = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

    fun isMac(s: String) = MAC.matches(s)
}

/** What a Bluetooth device is, for its icon. */
enum class BtKind { Controller, Headphones, Speaker, Keyboard, Mouse, Phone, Computer, Watch, Tv, Other }

object BtKinds {
    // BluetoothClass.Device.Major.
    private const val COMPUTER = 0x0100
    private const val PHONE = 0x0200
    private const val AUDIO_VIDEO = 0x0400
    private const val PERIPHERAL = 0x0500
    private const val WEARABLE = 0x0700
    private const val TOY = 0x0800

    /**
     * The kind from the device's class ([major] and the full [deviceClass], as BluetoothClass gives them) and, where
     * the class says little (many controllers and earbuds over Bluetooth LE have none), its [name].
     */
    fun of(major: Int, deviceClass: Int, name: String?): BtKind {
        val byClass = when (major) {
            COMPUTER -> BtKind.Computer
            PHONE -> BtKind.Phone
            AUDIO_VIDEO -> when (deviceClass) {
                0x0414, 0x0428, 0x041C, 0x0420 -> BtKind.Speaker
                0x0438, 0x043C, 0x0440, 0x0444 -> BtKind.Tv
                else -> BtKind.Headphones
            }
            PERIPHERAL -> when {
                deviceClass and 0x0C0 == 0x040 -> BtKind.Keyboard
                deviceClass and 0x0C0 == 0x080 -> BtKind.Mouse
                deviceClass and 0x0C0 == 0x0C0 -> BtKind.Keyboard
                deviceClass and 0x03C == 0x004 || deviceClass and 0x03C == 0x008 -> BtKind.Controller
                else -> null
            }
            WEARABLE -> BtKind.Watch
            TOY -> BtKind.Controller
            else -> null
        }
        return byClass ?: byName(name) ?: BtKind.Other
    }

    private val NAMES = listOf(
        BtKind.Controller to listOf("controller", "gamepad", "joy-con", "joycon", "dualsense", "dualshock", "xbox", "8bitdo", "gamesir", "stadia", "pro con", "wireless controller", "kishi", "backbone"),
        BtKind.Headphones to listOf("buds", "airpods", "headphone", "headset", "earbud", "pods", "wh-", "wf-", "beats", "bose qc"),
        BtKind.Speaker to listOf("speaker", "soundbar", "jbl", "boom", "soundlink", "sonos"),
        BtKind.Keyboard to listOf("keyboard", "keys"),
        BtKind.Mouse to listOf("mouse", "trackball"),
        BtKind.Watch to listOf("watch", "band "),
        BtKind.Tv to listOf(" tv", "tv ", "bravia", "roku"),
    )

    fun byName(name: String?): BtKind? {
        val n = " " + (name ?: return null).lowercase() + " "
        return NAMES.firstOrNull { (_, words) -> words.any { it in n } }?.first
    }
}

/** A Bluetooth device as the popup lists it. [battery] 0..100 when Android knows it; [rssi] for one found nearby. */
data class BtItem(
    val address: String, val name: String, val kind: BtKind,
    val bonded: Boolean, val connected: Boolean, val battery: Int? = null, val rssi: Int? = null,
)

/** A connected Bluetooth device, for the status icons and the quick panel's tile (RadioLinks). */
data class BtLink(val address: String, val name: String, val kind: BtKind, val battery: Int?)

/** What the status pills and the quick tiles show for a radio at a glance. */
object RadioGlance {
    enum class State { Off, Idle, Linked }

    fun wifi(on: Boolean, linked: Boolean): State = when { !on -> State.Off; linked -> State.Linked; else -> State.Idle }

    fun bt(on: Boolean, links: List<BtLink>): State = when { !on -> State.Off; links.isNotEmpty() -> State.Linked; else -> State.Idle }

    /**
     * The battery shown beside Bluetooth: the lowest of the connected controllers' and headphones' (the one that runs
     * out first), or null when none says.
     */
    fun btBattery(links: List<BtLink>): Int? = btLowest(links)?.battery

    /** The device whose battery [btBattery] is, so its kind can show beside it. */
    fun btLowest(links: List<BtLink>): BtLink? =
        links.filter { (it.kind == BtKind.Controller || it.kind == BtKind.Headphones || it.kind == BtKind.Speaker) && it.battery != null }.minByOrNull { it.battery!! }
}

object BtOrder {
    /** Connected devices, then the other paired ones, then those found nearby: each list in the order it shows. */
    data class Sections(val connected: List<BtItem>, val paired: List<BtItem>, val nearby: List<BtItem>)

    /**
     * The sections for [items]: one row per address (a device both paired and found nearby is the paired one), those
     * [query] matches, connected and paired ones by name, nearby ones by [RadioListPrefs.sort] (strongest first, or by
     * name), leaving out weak nearby ones with [RadioListPrefs.hideWeak].
     */
    fun sections(items: Collection<BtItem>, prefs: RadioListPrefs = RadioListPrefs(), query: String = ""): Sections {
        val byName = compareBy<BtItem> { RadioFind.fold(it.name) }.thenBy { it.name }.thenBy { it.address }
        val shown = dedupe(items).filter { RadioFind.matches(it.name, query) }
        val near = shown.filter { !it.bonded && !it.connected && !(prefs.hideWeak && weak(it.rssi)) }
        return Sections(
            connected = shown.filter { it.connected }.sortedWith(byName),
            paired = shown.filter { it.bonded && !it.connected }.sortedWith(byName),
            // The nameless are never listed (BtRadio drops them), so a name always shows.
            nearby = near.sortedWith(
                if (prefs.sort == RadioSort.Name) byName else compareByDescending<BtItem> { it.rssi ?: -127 }.then(byName),
            ),
        )
    }

    /** One item per address (in any case), the connected or paired one where there are two. */
    fun dedupe(items: Collection<BtItem>): List<BtItem> =
        items.groupBy { it.address.uppercase(Locale.ROOT) }.values.map { same ->
            same.maxWith(compareBy<BtItem> { it.connected }.thenBy { it.bonded }.thenBy { it.rssi ?: -127 })
        }

    /** A device found nearby: its signal as bars, 4 strong down to 1. */
    fun bars(rssi: Int): Int = when {
        rssi >= -60 -> 4
        rssi >= -72 -> 3
        rssi >= -84 -> 2
        else -> 1
    }

    /** One bar (or nothing heard): what Hide weak leaves out of the nearby ones. */
    fun weak(rssi: Int?): Boolean = rssi == null || bars(rssi) <= 1
}
