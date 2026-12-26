package io.github.zahakj.tandem.data

/**
 * Where each Tandem system (and the common ES-DE folder names) lives in each scraping source: the
 * libretro-thumbnails folder, the ScreenScraper system id, the LaunchBox Games Database platform name and the
 * IGDB platform id, and the Wikidata item whose console photo and logo the system art fetch takes (SystemArt.kt).
 * Null means the source has no such system.
 *
 * Pure Kotlin on purpose (no Android types), so the JVM unit tests can check it. The [io.github.zahakj.tandem.Game]
 * helpers are extension functions in ScrapeSources.kt.
 */
object ScrapeSystems {
    /** [libretroToo] and [launchBoxToo]: other lists the system's games may be in, asked after its own (arcade sets are spread over several). */
    class Sys(
        val libretro: String?, val ss: Int?, val launchBox: String?, val igdb: Int?, val wikidata: String? = null,
        val libretroToo: List<String> = emptyList(), val launchBoxToo: List<String> = emptyList(),
    )

    private val FBNEO_ART = listOf("FBNeo - Arcade Games")
    private val ARCADE_ART = listOf("MAME") + FBNEO_ART
    private val ARCADE_LB = listOf("SNK Neo Geo AES", "SNK Neo Geo MVS", "Sega Naomi", "Sega Naomi 2", "Sammy Atomiswave", "Sega Model 2", "Sega Model 3", "Sega ST-V")

    private val table: Map<String, Sys> = buildMap {
        fun add(vararg ids: String, libretro: String? = null, ss: Int? = null, lb: String? = null, igdb: Int? = null, wd: String? = null,
            libretroToo: List<String> = emptyList(), lbToo: List<String> = emptyList()) =
            ids.forEach { put(it, Sys(libretro, ss, lb, igdb, wd, libretroToo, lbToo)) }
        // Nintendo
        add("switch", ss = 225, lb = "Nintendo Switch", igdb = 130, wd = "Q19610114")
        // A Switch 2 game is in the switch2 system, or in Switch's with a 04 title ID (Game.systemIds puts "switch2" first).
        // ScreenScraper and IGDB fall back to Switch's ids; IGDB's own is looked up by name (Igdb.platformNamed).
        add("switch2", lb = "Nintendo Switch 2", wd = "Q122761124")
        add("n3ds", "3ds", libretro = "Nintendo - Nintendo 3DS", ss = 17, lb = "Nintendo 3DS", igdb = 37, wd = "Q203597")
        add("nds", libretro = "Nintendo - Nintendo DS", ss = 15, lb = "Nintendo DS", igdb = 20, wd = "Q170323")
        add("wiiu", ss = 18, lb = "Nintendo Wii U", igdb = 41, wd = "Q56942")
        add("wii", libretro = "Nintendo - Wii", ss = 16, lb = "Nintendo Wii", igdb = 5, wd = "Q8079")
        add("gc", "gamecube", "ngc", libretro = "Nintendo - GameCube", ss = 13, lb = "Nintendo GameCube", igdb = 21, wd = "Q182172")
        add("n64", libretro = "Nintendo - Nintendo 64", ss = 14, lb = "Nintendo 64", igdb = 4, wd = "Q184839")
        add("gba", libretro = "Nintendo - Game Boy Advance", ss = 12, lb = "Nintendo Game Boy Advance", igdb = 24, wd = "Q188642")
        add("gbc", libretro = "Nintendo - Game Boy Color", ss = 10, lb = "Nintendo Game Boy Color", igdb = 22, wd = "Q203992")
        add("gb", libretro = "Nintendo - Game Boy", ss = 9, lb = "Nintendo Game Boy", igdb = 33, wd = "Q186437")
        add("nes", "famicom", libretro = "Nintendo - Nintendo Entertainment System", ss = 3, lb = "Nintendo Entertainment System", igdb = 18, wd = "Q172742")
        add("fds", libretro = "Nintendo - Family Computer Disk System", ss = 106, lb = "Nintendo Famicom Disk System", igdb = 51, wd = "Q135321")
        add("snes", "sfc", "superfamicom", libretro = "Nintendo - Super Nintendo Entertainment System", ss = 4, lb = "Super Nintendo Entertainment System", igdb = 19, wd = "Q183259")
        add("virtualboy", libretro = "Nintendo - Virtual Boy", ss = 11, lb = "Nintendo Virtual Boy", igdb = 87, wd = "Q164651")
        add("pokemini", libretro = "Nintendo - Pokemon Mini", ss = 211, lb = "Nintendo Pokemon Mini", igdb = 166, wd = "Q1759168")
        add("gameandwatch", libretro = "Handheld Electronic Game", ss = 52, lb = "Nintendo Game & Watch", igdb = 307, wd = "Q215034")
        // Sony
        add("psx", "ps1", libretro = "Sony - PlayStation", ss = 57, lb = "Sony Playstation", igdb = 7, wd = "Q10677")
        add("ps2", libretro = "Sony - PlayStation 2", ss = 58, lb = "Sony Playstation 2", igdb = 8, wd = "Q10680")
        add("ps3", libretro = "Sony - PlayStation 3", ss = 59, lb = "Sony Playstation 3", igdb = 9, wd = "Q10683")
        add("ps4", ss = 60, lb = "Sony Playstation 4", igdb = 48, wd = "Q5014725")
        add("psp", libretro = "Sony - PlayStation Portable", ss = 61, lb = "Sony PSP", igdb = 38, wd = "Q170325")
        add("psvita", "vita", libretro = "Sony - PlayStation Vita", ss = 62, lb = "Sony Playstation Vita", igdb = 46, wd = "Q188808")
        // Sega
        add("genesis", "megadrive", "md", libretro = "Sega - Mega Drive - Genesis", ss = 1, lb = "Sega Genesis", igdb = 29, wd = "Q10676")
        add("mastersystem", "sms", libretro = "Sega - Master System - Mark III", ss = 2, lb = "Sega Master System", igdb = 64, wd = "Q209868")
        add("gamegear", "gg", libretro = "Sega - Game Gear", ss = 21, lb = "Sega Game Gear", igdb = 35, wd = "Q751719")
        add("segacd", "megacd", libretro = "Sega - Mega-CD - Sega CD", ss = 20, lb = "Sega CD", igdb = 78, wd = "Q1047516")
        add("sega32x", "32x", libretro = "Sega - 32X", ss = 19, lb = "Sega 32X", igdb = 30, wd = "Q1063978")
        add("pico", libretro = "Sega - PICO", lb = "Sega Pico", igdb = 339, wd = "Q1374482")
        add("saturn", libretro = "Sega - Saturn", ss = 22, lb = "Sega Saturn", igdb = 32, wd = "Q200912")
        add("dreamcast", "dc", libretro = "Sega - Dreamcast", ss = 23, lb = "Sega Dreamcast", igdb = 23, wd = "Q184198")
        add("sg1000", libretro = "Sega - SG-1000", ss = 109, lb = "Sega SG-1000", igdb = 84, wd = "Q1136956")
        add("naomi", libretro = "Sega - Naomi", ss = 56, lb = "Sega Naomi", igdb = 52, wd = "Q1369174", libretroToo = ARCADE_ART, lbToo = listOf("Sega Naomi 2", "Arcade"))
        add("naomi2", "naomigd", libretro = "Sega - Naomi 2", ss = 56, lb = "Sega Naomi 2", igdb = 52, libretroToo = listOf("Sega - Naomi") + ARCADE_ART, lbToo = listOf("Sega Naomi", "Arcade"))
        add("atomiswave", libretro = "Atomiswave", ss = 53, lb = "Sammy Atomiswave", igdb = 52, wd = "Q757617", libretroToo = ARCADE_ART, lbToo = listOf("Arcade"))
        add("model2", libretro = "MAME", lb = "Sega Model 2", igdb = 52, libretroToo = FBNEO_ART, lbToo = listOf("Arcade"))
        add("model3", libretro = "MAME", ss = 55, lb = "Sega Model 3", igdb = 52, wd = "Q3142301", lbToo = listOf("Arcade"))
        add("stv", libretro = "MAME", lb = "Sega ST-V", igdb = 52, libretroToo = FBNEO_ART, lbToo = listOf("Arcade"))
        // Microsoft and PC
        add("xbox", libretro = "Microsoft - Xbox", ss = 32, lb = "Microsoft Xbox", igdb = 11, wd = "Q132020")
        add("xbox360", ss = 33, lb = "Microsoft Xbox 360", igdb = 12, wd = "Q48263")
        add("windows", "pc", "win", "winlator", "steam", ss = 138, lb = "Windows", igdb = 6, wd = "Q1406")
        add("dos", libretro = "DOS", ss = 135, lb = "MS-DOS", igdb = 13, wd = "Q47604")
        add("android", lb = "Android", igdb = 34, wd = "Q94")
        // Arcade
        // A Neo Geo, NAOMI or Model game in an arcade folder is on that system's list, not the arcade one.
        add("arcade", "mame", "mame-advmame", "mame-mame4all", "cps", "cps1", "cps2", "cps3", "hbmame", "cave", libretro = "MAME", ss = 75, lb = "Arcade", igdb = 52, libretroToo = FBNEO_ART + "SNK - Neo Geo", lbToo = ARCADE_LB)
        add("fbneo", "fba", "fbn", libretro = "FBNeo - Arcade Games", ss = 75, lb = "Arcade", igdb = 52, libretroToo = listOf("MAME", "SNK - Neo Geo"), lbToo = ARCADE_LB)
        add("neogeo", libretro = "SNK - Neo Geo", ss = 142, lb = "SNK Neo Geo AES", igdb = 80, wd = "Q1054350", libretroToo = ARCADE_ART, lbToo = listOf("SNK Neo Geo MVS", "Arcade"))
        add("neogeocd", libretro = "SNK - Neo Geo CD", ss = 70, lb = "SNK Neo Geo CD", igdb = 136, wd = "Q2703883")
        add("ngp", libretro = "SNK - Neo Geo Pocket", ss = 25, lb = "SNK Neo Geo Pocket", igdb = 119, wd = "Q939881")
        add("ngpc", libretro = "SNK - Neo Geo Pocket Color", ss = 82, lb = "SNK Neo Geo Pocket Color", igdb = 120, wd = "Q1977455")
        // NEC
        add("pcengine", "tg16", libretro = "NEC - PC Engine - TurboGrafx 16", ss = 31, lb = "NEC TurboGrafx-16", igdb = 86, wd = "Q1057377")
        add("pcenginecd", "tg-cd", libretro = "NEC - PC Engine CD - TurboGrafx-CD", ss = 114, lb = "NEC TurboGrafx-CD", igdb = 150, wd = "Q10854461")
        add("supergrafx", libretro = "NEC - PC Engine SuperGrafx", ss = 105, lb = "PC Engine SuperGrafx", igdb = 128, wd = "Q202375")
        add("pcfx", libretro = "NEC - PC-FX", ss = 72, lb = "NEC PC-FX", igdb = 274, wd = "Q1136902")
        add("pc88", ss = 221, lb = "NEC PC-8801", igdb = 125)
        add("pc98", libretro = "NEC - PC-98", ss = 208, lb = "NEC PC-9801", igdb = 149, wd = "Q183505")
        // Atari and other consoles
        add("atari2600", libretro = "Atari - 2600", ss = 26, lb = "Atari 2600", igdb = 59, wd = "Q206261")
        add("atari5200", libretro = "Atari - 5200", ss = 40, lb = "Atari 5200", igdb = 66, wd = "Q743222")
        add("atari7800", libretro = "Atari - 7800", ss = 41, lb = "Atari 7800", igdb = 60, wd = "Q753600")
        add("atarilynx", "lynx", libretro = "Atari - Lynx", ss = 28, lb = "Atari Lynx", igdb = 61, wd = "Q753657")
        add("atarijaguar", "jaguar", libretro = "Atari - Jaguar", ss = 27, lb = "Atari Jaguar", igdb = 62, wd = "Q650601")
        add("atarist", libretro = "Atari - ST", ss = 42, lb = "Atari ST", igdb = 63, wd = "Q627302")
        add("3do", libretro = "The 3DO Company - 3DO", ss = 29, lb = "3DO Interactive Multiplayer", igdb = 50, wd = "Q229429")
        add("cdimono1", "cdi", libretro = "Philips - CD-i", ss = 133, lb = "Philips CD-i", igdb = 117, wd = "Q1023103")
        add("colecovision", libretro = "Coleco - ColecoVision", ss = 48, lb = "ColecoVision", igdb = 68, wd = "Q1046862")
        add("intellivision", libretro = "Mattel - Intellivision", ss = 115, lb = "Mattel Intellivision", igdb = 67, wd = "Q1061441")
        add("vectrex", libretro = "GCE - Vectrex", ss = 102, lb = "GCE Vectrex", igdb = 70, wd = "Q767631")
        add("channelf", libretro = "Fairchild - Channel F", ss = 80, lb = "Fairchild Channel F", igdb = 127, wd = "Q1053294")
        add("odyssey2", libretro = "Magnavox - Odyssey2", ss = 104, lb = "Magnavox Odyssey 2", igdb = 133, wd = "Q576932")
        add("vc4000", lb = "Interton VC 4000", wd = "Q302411")
        add("arcadia", lb = "Emerson Arcadia 2001", wd = "Q1196518")
        add("megaduck", libretro = "Welback - Mega Duck", lb = "Mega Duck", wd = "Q733136")
        add("supervision", libretro = "Watara - Supervision", lb = "Watara Supervision", wd = "Q732683")
        add("wonderswan", "ws", libretro = "Bandai - WonderSwan", ss = 45, lb = "WonderSwan", igdb = 57, wd = "Q1065792")
        add("wonderswancolor", "wsc", libretro = "Bandai - WonderSwan Color", ss = 46, lb = "WonderSwan Color", igdb = 123, wd = "Q1048035")
        add("uzebox", libretro = "Uzebox", lb = "Uzebox", wd = "Q579739")
        // Computers
        add("amiga", libretro = "Commodore - Amiga", ss = 64, lb = "Commodore Amiga", igdb = 16, wd = "Q100047")
        add("c64", libretro = "Commodore - 64", ss = 66, lb = "Commodore 64", igdb = 15, wd = "Q99775")
        add("vic20", libretro = "Commodore - VIC-20", ss = 73, lb = "Commodore VIC-20", igdb = 71, wd = "Q918232")
        add("plus4", libretro = "Commodore - Plus-4", ss = 99, lb = "Commodore Plus 4", igdb = 94, wd = "Q868568")
        add("pet", lb = "Commodore PET", igdb = 90, wd = "Q946661")
        add("amstradcpc", libretro = "Amstrad - CPC", ss = 65, lb = "Amstrad CPC", igdb = 25, wd = "Q478829")
        add("msx", libretro = "Microsoft - MSX", ss = 113, lb = "Microsoft MSX", igdb = 27, wd = "Q853547")
        add("zxspectrum", libretro = "Sinclair - ZX Spectrum", ss = 76, lb = "Sinclair ZX Spectrum", igdb = 26, wd = "Q23882")
        add("zx81", libretro = "Sinclair - ZX 81", ss = 77, lb = "Sinclair ZX-81", wd = "Q263250")
        add("x1", libretro = "Sharp - X1", ss = 220, lb = "Sharp X1", igdb = 77, wd = "Q2710884")
        add("x68000", libretro = "Sharp - X68000", ss = 79, lb = "Sharp X68000", igdb = 121, wd = "Q1758277")
        add("bbcmicro", ss = 37, lb = "BBC Microcomputer System", igdb = 69, wd = "Q749976")
        add("apple2", ss = 86, lb = "Apple II", igdb = 75, wd = "Q3017175")
        add("ngage", lb = "Nokia N-Gage", igdb = 42, wd = "Q336434")
        // Fantasy consoles and engines
        add("pico8", lb = "PICO-8", wd = "Q28456260")
        add("tic80", wd = "Q56473777")
        add("palm", wd = "Q274582")
        add("wasm4", lb = "WASM-4")
        add("arduboy", libretro = "Arduboy Inc - Arduboy", lb = "Arduboy", wd = "Q25389541")
        add("scummvm", libretro = "ScummVM", ss = 123, lb = "ScummVM")
    }

    /** The entry for the first of [ids] (system id, art folder names, ROM folder names) that is known. */
    fun of(ids: List<String>): Sys? = ids.firstNotNullOfOrNull { table[it.lowercase()] }

    /** The LaunchBox platforms of arcade games. */
    val arcadeLaunchBox: Set<String> = (ARCADE_LB + "Arcade").toSet()

    // Each field from the first of the ids that has one: a Switch 2 game ("switch2", "switch", …) gets LaunchBox's
    // Switch 2 platform and Switch's ScreenScraper and IGDB ids.
    private fun <T> first(ids: List<String>, f: (Sys) -> T?): T? = ids.firstNotNullOfOrNull { table[it.lowercase()]?.let(f) }
    fun launchBox(ids: List<String>): String? = first(ids) { it.launchBox }
    /** Every LaunchBox platform [ids] name, most fitting first (Nintendo Switch 2, then Nintendo Switch). */
    fun launchBoxAll(ids: List<String>): List<String> = ids.mapNotNull { table[it.lowercase()] }.let { all -> all.mapNotNull { it.launchBox } + all.flatMap { it.launchBoxToo } }.distinct()
    /** Every libretro list [ids] name, the systems' own first. */
    fun libretroAll(ids: List<String>): List<String> = ids.mapNotNull { table[it.lowercase()] }.let { all -> all.mapNotNull { it.libretro } + all.flatMap { it.libretroToo } }.distinct()
    fun igdb(ids: List<String>): Int? = first(ids) { it.igdb }
    fun libretro(ids: List<String>): String? = first(ids) { it.libretro }
    fun screenScraper(ids: List<String>): Int? = first(ids) { it.ss }
    fun wikidata(ids: List<String>): String? = first(ids) { it.wikidata }
    /** Every ScreenScraper system id Tandem knows, to tell a hit on another system from one on a system it doesn't. */
    val screenScraperIds: Set<Int> by lazy { table.values.mapNotNull { it.ss }.toSet() }

    private val serialPattern = Regex("""[A-Z]{4}[-_]?\d{5}""")

    /**
     * The console product code (a PlayStation title id: CUSA03173, PCSA00011, BLUS-30001) [text] stands for, or null.
     * [text] is a shortcut's first line ("[ps4_title_id] CUSA03173") or a file name that is just the code. Sources
     * that know games by product code (ScreenScraper) are asked with it, so a file named by its title id still matches.
     */
    fun serial(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val id = text.replace(Regex("""\[[^\]]*]"""), " ").trim().split(Regex("""[\s=:,;]+""")).lastOrNull { it.isNotBlank() } ?: return null
        return id.uppercase().takeIf { serialPattern.matches(it) }
    }

    /** Systems whose heroes and logos SteamGridDB's community covers best (PC and modern consoles). */
    private val sgdbFirst = setOf("windows", "pc", "win", "winlator", "steam", "switch", "ps4", "android", "xbox360", "ps3", "wiiu")

    fun prefersSteamGridDb(ids: List<String>): Boolean = ids.any { it.lowercase() in sgdbFirst }

    /**
     * Systems whose box art is a tall retail case rather than a square store icon (Switch and Switch 2): SteamGridDB's
     * 600 x 900 grids are asked before its square ones, so the cover looks like the real case.
     */
    fun portraitBox(ids: List<String>): Boolean = ids.any { it.lowercase() == "switch" || it.lowercase() == "switch2" }
}
