package io.github.zahakj.tandem.access

import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import io.github.zahakj.tandem.BuildConfig
import java.io.File

/**
 * Everything the handheld's own device access can be asked to do (Helper.kt), and nothing else. The helper checks each
 * request here, on its side, so a word from a pack, a settings file, a file name or another app's text can never become
 * a command of its own: a request that matches no line below is refused.
 *
 * Two lists: what the helper does with the shell's rights ([shell], [line]), and the few things that need root
 * ([root], [script]), done by a second helper that starts for them and goes again.
 */
object Rules {
    private const val SELF = BuildConfig.APPLICATION_ID
    private val self = Regex.escape(SELF)
    private const val PKG = """[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z0-9_]+)+"""
    private const val INT = """[0-9]{1,10}"""
    private const val PLAIN = """[A-Za-z0-9_.+:-]{1,64}"""
    private const val CLASS = """[A-Za-z0-9_.$]+"""
    /** Shared storage, by any of its names. */
    private const val SHARED = """(?:/sdcard|/storage/emulated/[0-9]{1,4})"""
    /** One name in a path; "." and ".." are refused by [clean]. */
    private const val NAME = """[^/\p{Cntrl}]+"""
    private const val PEANUTS = """dev\.peanuts\.[A-Za-z0-9_]+(?:\.[A-Za-z0-9_]+)*"""
    private const val SPLIT = "--tandem-split--"

    /** A command's words, each matched whole. [rest]: what every further word must match (none allowed when null). */
    private class Act(vararg words: String, rest: String? = null) {
        private val words = words.map(::Regex)
        private val rest = rest?.let(::Regex)
        fun allows(cmd: List<String>): Boolean = cmd.size >= words.size && (rest != null || cmd.size == words.size) &&
            words.indices.all { words[it].matches(cmd[it]) } && cmd.drop(words.size).all { rest!!.matches(it) }
    }

    private val acts = listOf(
        // What runs, and closing it.
        Act("ps", "-A", "-o", "PID,NAME"),
        Act("dumpsys", "activity", "activities"),
        Act("dumpsys", "(?:display|input)"),
        Act("dumpsys", "SurfaceFlinger", "--display-id"),
        Act("am", "force-stop", "(?!$self$)$PKG"),
        Act("am", "display", "move-stack", INT, INT),
        // Tandem back in front, as the Home, and compiled.
        Act("am", "start", "--display", "0", "-a", """android\.intent\.action\.MAIN""", "-c", """android\.intent\.category\.HOME""", "-p", self, "-f", "0x10000000"),
        Act("am", "start", "--display", "0", "-n", "$self/$CLASS", "-f", "0x10000000"),
        Act("pm", "set-home-activity", "$self/$CLASS"),
        Act("cmd", "package", "compile", "-m", "speed-profile", "-f", self),
        // Peanuts Native's own list and builds.
        Act("am", "start", "-n", """$PKG/dev\.peanuts\.ctl\.Command""", "-e", "cmd", "(?:list|scan)"),
        Act("am", "start", "-n", """$PKG/dev\.peanuts\.ctl\.Command""", "-e", "cmd", "build", "-e", "title_id", "[0-9A-Fa-f]{16}", "-e", "id", PLAIN),
        Act("cat", """$SHARED/Android/data/$PKG/files/(?:ctl/(?:library|status)\.json|retroarch\.cfg)"""),
        // What Tandem lets itself do: nothing for another app.
        Act("cmd", "notification", "allow_listener", "$self/$CLASS"),
        Act("cmd", "notification", "allow_dnd", self),
        Act("appops", "set", self, "(?:PROJECT_MEDIA|SYSTEM_ALERT_WINDOW)", "allow"),
        Act("appops", "get", self, "PROJECT_MEDIA"),
        Act("pm", "grant", self, """android\.permission\.RECORD_AUDIO"""),
        // Showing and hiding a game's own second screen in Eden Duo (GameScreens.kt): its two builds, as the manifest names them.
        Act("pm", "grant", self, """io\.github\.zahakj\.edenduo\.permission\.CONTROL_COMPANION"""),
        Act("pm", "grant", self, """dev\.igawa6\.edenduo\.permission\.CONTROL_COMPANION"""),
        // Its own update and nothing else: Android refuses a file that is another app's, or signed by another key.
        Act("pm", "install", "-r", "--pkg", self, "-S", INT),
        Act("settings", "put", "secure", "enabled_accessibility_services", """[A-Za-z0-9_.$/:]*$self/[A-Za-z0-9_.$]+[A-Za-z0-9_.$/:]*"""),
        Act("settings", "put", "secure", "accessibility_enabled", "1"),
        Act("settings", "list", "(?:system|global|secure)"),
        // Radios.
        Act("cmd", "wifi", "(?:start-scan|list-scan-results|list-networks|status)"),
        Act("cmd", "wifi", "set-wifi-enabled", "(?:enabled|disabled)"),
        Act("cmd", "wifi", "forget-network", INT),
        // The network's name and password are the player's own words: no shell reads them.
        Act("cmd", "wifi", "connect-network", """[^\u0000]{1,64}""", "(?:open|owe|wpa2|wpa3)", rest = """[^\u0000]{1,128}"""),
        Act("cmd", "connectivity", "airplane-mode"),
        Act("cmd", "connectivity", "airplane-mode", "(?:enable|disable)"),
        Act("svc", "(?:wifi|bluetooth)", "(?:enable|disable)"),
        // The handheld's own switches.
        Act("settings", "put", "system", "(?:$SYSTEM_KEYS)", """-?[0-9.]{1,12}"""),
        Act("getprop", """sys\.light\.curr\.is\.show"""),
        Act("am", "broadcast", "-a", """com\.ro\.external\.request\.light\.adj\.action""", "-f", "0x01000000", "--ez", "isShow", "(?:true|false)"),
        Act("am", "broadcast", "-a", """action\.tcc\.button\.key\.event""", "-p", PKG, "--ez", "key_action_down", "false", "--ez", "key_isLongPress", "false"),
        Act("am", "broadcast", "-a", """android\.intent\.action\.CLOSE_SYSTEM_DIALOGS"""),
        // Touches and keys.
        Act("input", "-d", INT, "tap", INT, INT),
        Act("input", "-d", INT, "keyevent", "4"),
        Act("input", "keyevent", "--longpress", INT),
        // The sticks in their middle on the main screen: this one line, nothing in it varies.
        Act("input", "joystick", "-d", "0", "motionevent", "MOVE", "0", "0"),
        // Pictures and clips of the game.
        Act("mkdir", "-p", "$SHARED/ROMs/(?:screenshots|clips)"),
        // Into the screenshots folder, or beside the note it is for, which may be on a card.
        Act("screencap", "-p", "-d", """[0-9]{1,20}""", """(?:$SHARED|/storage/[0-9A-F]{4}-[0-9A-F]{4})(?:/$NAME)+\.png"""),
        Act("rm", "-f", """$SHARED/ROMs/clips/\.recording\.mp4"""),
        Act("screenrecord", "--display-id", """[0-9]{1,20}""", "--time-limit", INT, "--bit-rate", INT, """$SHARED/ROMs/clips/\.recording\.mp4"""),
        Act("pkill", "-2", "-x", "screenrecord"),
        Act("device_config", "(?:get|delete)", "privacy", "camera_mic_icons_enabled"),
        Act("device_config", "put", "privacy", "camera_mic_icons_enabled", "(?:true|false)"),
        // An app's cache folder, never its data folder itself.
        Act("rm", "-rf", "--", """$SHARED/Android/(?:data|media)/$PKG/(?:$NAME/)*(?i:[^/\p{Cntrl}]*(?:cache|caches|shader)[^/\p{Cntrl}]*)"""),
        // A controller's key layout.
        Act("cat", """(?:/[A-Za-z0-9_.-]+)+\.kl"""),
    )

    /** Scripts of Tandem's own, by their whole text; what varies is matched as strictly as a word above. */
    private val lines: List<Regex> by lazy {
        val tool = """CLASSPATH='${Regex.escape(own)}' app_process / io\.github\.zahakj\.tandem\.ShellTool"""
        listOf(
            Regex.escape(io.github.zahakj.tandem.FocusGuard.COMMAND),
            Regex.escape(io.github.zahakj.tandem.CompanionPanel.WINDOWS),
            Regex.escape(io.github.zahakj.tandem.monitor.AynPanel.COMMAND),
            Regex.escape(io.github.zahakj.tandem.monitor.RetroidPanel.COMMAND),
            Regex.escape("dumpsys activity activities | grep -E 'Display #|ResumedActivity'"),
            Regex.escape("ps -A -o PID,UID,RSS,NAME; echo $SPLIT; dumpsys activity lru; echo $SPLIT; dumpsys activity activities"),
            Regex.escape("dumpsys meminfo -c --oom; echo $SPLIT; grep VmSwap /proc/[0-9]*/status"),
            """ps -A -o ETIME,NAME; echo [A-Za-z0-9_-]+; dumpsys activity activities""",
            """echo [0-9]{1,6} > /sys/class/backlight/panel1-backlight/brightness""",
            Regex.escape("cat /sys/class/backlight/panel1-backlight/brightness /sys/class/backlight/panel1-backlight/max_brightness"),
            """settings put system '(?:$SYSTEM_KEYS)' '-?[0-9.]{1,12}'(?:; settings put system '(?:$SYSTEM_KEYS)' '-?[0-9.]{1,12}')*""",
            """$tool 'focus' '$INT'""",
            // Says two numbers of Android's own, which the calls below go by. It does nothing.
            """$tool 'numbers'""",
            """$tool 'remove'(?: '$INT')+""",
            """$tool 'clip' '[^'\p{Cntrl}]*' 'content://$self\.[^'\s]+' '[A-Za-z0-9_./+-]+'""",
            """exec env $tool content [0-9]{1,20} $INT""",
        ).map(::Regex)
    }

    /** What the Monitor and the Deck say to the one shell they keep open, line by line. */
    private val said: List<Regex> by lazy {
        // The two folders of /sys its numbers are in, by name: another holds old logs.
        val paths = """(?: (?:/sys/(?:class|devices)/|/proc/)[A-Za-z0-9_/.*,:-]+)+"""
        listOf(
            "exec 2>/dev/null", "exit",
            Regex.escape("echo " + io.github.zahakj.tandem.monitor.PersistentShell.END),
            """grep -H -v -e '\^intr' -e '\^softirq'$paths /proc/\$\$/stat""",
            """grep -H ''$paths""",
            Regex.escape("dumpsys SurfaceFlinger --list"),
            """dumpsys SurfaceFlinger --latency '[^'\p{Cntrl}]*'""",
            """for l in '[^'\p{Cntrl}]*'(?: '[^'\p{Cntrl}]*')*; do print -r -- "[A-Za-z0-9_#=@: -]*\${'$'}l"; dumpsys SurfaceFlinger --latency "\${'$'}l"; done""",
            Regex.escape("dumpsys window displays | grep -E 'mDisplayId=|mFocusedApp='"),
            """IFS= read -r l < '/sdcard/Android/data/$PKG/files/ctl/[A-Za-z0-9_.-]+'; print -r -- "\${'$'}l"""",
            """input -d 0 keyevent $INT""",
            """input -d 0 keycombination(?: $INT){2,6}""",
            """input -d 0 tap $INT $INT""",
            """input -d 0 swipe $INT $INT $INT $INT $INT""",
        ).map(::Regex)
    }

    /** What the Monitor reads there: other paths under /proc lead into a process's own view of the files. */
    private val procs = setOf("/proc/stat", "/proc/meminfo", "/proc/pressure/memory")

    /** The emulators and game apps Tandem knows, as its own list in the installed APK has them. Replaced by tests. */
    internal var known: Set<String> = emptySet()
        get() = field.ifEmpty { listed().also { field = it } }

    private fun listed(): Set<String> = runCatching {
        val text = Rules::class.java.classLoader!!.getResourceAsStream("assets/platforms.json")!!.use { it.readBytes().decodeToString() }
        io.github.zahakj.tandem.monitor.KnownPlayers.packages(text) + GAMES - SELF
    }.getOrDefault(emptySet())

    /** Whose games app-games.sh reads. */
    private val GAMES = setOf(io.github.zahakj.tandem.DroidDeckContract.PACKAGE, io.github.zahakj.tandem.GameNativeLibrary.PACKAGE)

    /** The player's number, as Android counts them: root works in this one's folders only. */
    @Volatile internal var user = 0

    /** Where the helper's own code came from, which is where Tandem is installed. Replaced by tests. */
    @Volatile internal var own: String = ""
    /** Tandem's folder of programs (the controller helper). */
    @Volatile internal var programs: String = ""

    /** No part of a path is empty or a step up: "<folder>//" would be the folder itself in another dress. */
    private fun clean(s: String) = '\u0000' !in s && s.removePrefix("/").split('/').none { it.isEmpty() || it == ".." || it == "." }

    /** Whether [cmd] may run with the shell's rights. */
    fun shell(cmd: List<String>): Boolean {
        if (cmd.isEmpty() || cmd.size > 200 || cmd.any { '\u0000' in it }) return false
        if (cmd[0] == "cat" || cmd[0] == "rm" || cmd[0] == "screencap") if (!cmd.all(::clean)) return false
        if (cmd == listOf("sh")) return true
        if (cmd.size == 3 && cmd[0] == "sh" && cmd[1] == "-c") return lines.any { it.matches(cmd[2]) }
        if (cmd.size >= 5 && cmd[0] == "sh" && cmd[1] == "-c" && cmd[2] == STORAGE)
            return Regex(SHARED + "/Android").matches(cmd[4]) && cmd.drop(5).all { Regex(PKG).matches(it) }
        if (cmd[0].endsWith("/libpadlink.so")) return pad(cmd)
        // Caches are cleared for the emulators and game apps Tandem knows, nobody else's.
        if (cmd[0] == "rm" && cmd.getOrNull(1) == "-rf" && cmd.getOrNull(3)?.substringAfter("/Android/", "")?.split('/')?.getOrNull(1) !in known) return false
        return acts.any { it.allows(cmd) }
    }

    private fun pad(cmd: List<String>): Boolean = programs.isNotEmpty() && cmd[0] == "$programs/libpadlink.so" && cmd.size >= 4 &&
        cmd[1].matches(event) && cmd[2].matches(event) && (cmd[3] == "link" || cmd[3] == "watch") &&
        cmd.drop(4).all { it.matches(Regex("""[A-Za-z][A-Za-z0-9_:,.-]{0,2000}""")) }
    private val event = Regex("""/dev/input/event[0-9]{1,4}""")

    /** Whether the open shell may be told [l]. */
    fun line(l: String): Boolean = l.length <= 20_000 && !(l.startsWith("grep") && ".." in l) && l.split(' ').none { it.startsWith("/proc/") && it != "/proc/\$\$/stat" && it !in procs } && said.any { it.matches(l) }

    // ---- Root ----

    private val roots = listOf(
        Act("ls", """/data/(?:data|user/[0-9]{1,4})/com\.retroarch(?:\.[A-Za-z0-9_]+)*/cores"""),
        Act("kill", "-(?:STOP|CONT)", """[0-9]{2,7}""", rest = """[0-9]{2,7}"""),
    )
    private val ayn: List<String> by lazy {
        with(io.github.zahakj.tandem.monitor.AynPanel) { listOf(SERVICES, RESTART, script(true), script(false)) }
    }

    /** Whether [cmd] may run as root. Which processes `kill` names is looked at by the helper itself (Helper.kt). */
    fun root(cmd: List<String>): Boolean =
        if (cmd.size == 3 && cmd[0] == "sh" && cmd[1] == "-c") cmd[2] in ayn else cmd.size in 2..400 && roots.any { it.allows(cmd) }

    /** Whether [game] can be the name of an app to watch: nothing else gets to the watch's one word. */
    fun watched(game: String): Boolean = game.length <= 200 && packageName.matches(game)
    private val packageName = Regex(PKG)

    /** What a word of a script's step may be. A path is somewhere root may work ([place]); the others are no paths. */
    private enum class Word(val shape: Regex? = null) {
        /** In an emulator's or game app's folder, or among Tandem's kept saves. */
        Save,
        /** In Tandem's own cache. */
        Own,
        /** In DroidDeck's or GameNative's folder. */
        Games,
        /** A game's number, or "." for any. */
        Title(Regex("""[0-9A-Fa-f]{16}|\.""")),
        Work(Regex("work|none")), WorkOnly(Regex("work")),
        /** How many kept saves stay. */
        Keep(Regex("[1-9][0-9]{0,2}")),
        /** What a copy is to be called: never something a program would take for an option or a folder. */
        Name(Regex("""(?!\.{1,2}$)[^/\p{Cntrl}-][^/\p{Cntrl}]{0,200}""")),
    }

    /** One step: its words in order, how many of them must be there, and the words that may follow again and again. */
    private class Step(vararg val words: Word, val least: Int = words.size, val more: List<Word> = emptyList())

    /** The scripts root runs, out of Tandem's installed APK, and the steps each has. */
    private val scripts = mapOf(
        "app-games.sh" to mapOf(
            "stat" to Step(more = listOf(Word.Games)), "read" to Step(Word.Games),
            "copy" to Step(Word.Own, Word.Own, more = listOf(Word.Games, Word.Name)),
        ),
        "save-store.sh" to mapOf(
            "list" to Step(Word.Save), "read" to Step(Word.Save, Word.Own, Word.Own), "write" to Step(Word.Own, Word.Save), "delete" to Step(Word.Save),
            "move" to Step(Word.Save, Word.Save, Word.WorkOnly, least = 2), "users" to Step(Word.Save, Word.Title),
            "touch" to Step(Word.Save, Word.WorkOnly, least = 1),
        ),
        "save-sync.sh" to mapOf(
            "users" to Step(Word.Save, Word.Title), "age" to Step(Word.Save), "stage" to Step(Word.Save, Word.Own, Word.Own),
            "install" to Step(Word.Own, Word.Save, Word.Save, Word.Work, Word.Keep, least = 4),
        ),
    )

    /**
     * Whether root may run script [name] with [args]: a step it has, each word of the shape that step has there, and every
     * path inside Tandem's cache, its kept saves, or the folder of one emulator or game app Tandem knows that somebody
     * installed ([app]). [real] gives a path with its links followed, which must still be in the same place: an app can't
     * lead root out of its own folder with a link.
     */
    fun script(name: String, args: List<String>, app: (String) -> Boolean, real: (String) -> String? = ::followed): Boolean {
        val step = scripts[name]?.get(args.firstOrNull() ?: return false) ?: return false
        val words = args.drop(1)
        if (args.size > 400 || words.size < step.least) return false
        val rest = words.size - step.words.size
        if (rest > 0 && (step.more.isEmpty() || rest % step.more.size != 0)) return false
        return words.withIndex().all { (i, w) ->
            val kind = step.words.getOrNull(i) ?: step.more[(i - step.words.size) % step.more.size]
            kind.shape?.matches(w) ?: (w.none { it < ' ' } && clean(w) && place(w, app)?.let { fits(kind, it) && it == real(w)?.let { r -> place(r, app) } } == true)
        }
    }

    private fun fits(kind: Word, place: String) = when (kind) {
        Word.Own -> place == "own"
        Word.Games -> GAMES.any { place.endsWith(":$it") }
        else -> place != "own"
    }

    private val appFolder = Regex("""/data/(?:data|user/([0-9]{1,4})|media/([0-9]{1,4})/Android/data)/($PKG)(/.*)?""")
    private val backups = Regex("""/data/media/([0-9]{1,4})/ROMs/tandem/(?:save-sync/backups|saves)(/.*)?""")

    /** Whose folder [path] is in, or null when it is none root may touch. */
    private fun place(path: String, app: (String) -> Boolean): String? {
        backups.matchEntire(path)?.let { return if (it.groupValues[1] == "$user") "backups" else null }
        val m = appFolder.matchEntire(path) ?: return null
        val pkg = m.groupValues[3]; val rest = m.groupValues[4]
        val shared = path.startsWith("/data/media/")
        // Without a number it is the first player's.
        if (m.groupValues[1].ifEmpty { m.groupValues[2] }.ifEmpty { "0" } != "$user") return null
        if (pkg == SELF) return if (!shared && (rest == "/cache" || rest.startsWith("/cache/"))) "own" else null
        // The app's folder itself is never a target: only what is in it.
        if (rest.length < 2 || pkg !in known || !app(pkg)) return null
        return (if (shared) "shared:" else "private:") + "$user:$pkg"
    }

    /**
     * [path] with every link in the part of it that exists followed; null when any of it can't be seen. Java's own answer
     * leaves a link it couldn't read as it is and says nothing, so each step of it is looked at again.
     */
    private fun followed(path: String): String? {
        val real = try { File(path).canonicalPath } catch (e: java.io.IOException) { return null }
        var at = ""
        for (part in real.split('/').filter { it.isNotEmpty() }) {
            at += "/$part"
            val mode = try { Os.lstat(at).st_mode } catch (e: ErrnoException) { return if (e.errno == OsConstants.ENOENT) real else null }
            if (OsConstants.S_ISLNK(mode)) return null
        }
        return real
    }

    /** The app whose folder root may list ([root]'s `ls`): nobody else's, and no link in its place. */
    fun listed(path: String, app: (String) -> Boolean, real: (String) -> String? = ::followed): Boolean =
        place(path, app)?.let { it == real(path)?.let { r -> place(r, app) } } == true

    // ---- Calls to Android's services ----

    /** Android's services Tandem calls directly, and which of their calls: service, its interface, the calls. */
    val calls: Map<String, Pair<String, Set<String>>> = mapOf(
        "input" to ("android.hardware.input.IInputManager" to setOf("injectInputEvent")),
        "wifi" to ("android.net.wifi.IWifiManager" to setOf("connect")),
        "display" to ("android.hardware.display.IDisplayManager" to setOf("getBrightness", "setBrightness")),
    )

    /** How big the apps' folders on shared storage are (SystemProbe.kt): `sh -c STORAGE sh <storage>/Android <package>…`. */
    const val STORAGE = "base=\"\$1\"; shift; cd \"\$base\" 2>/dev/null || exit 0; " +
        "du -sk data obb media 2>/dev/null; echo $SPLIT; " +
        "for p in \"\$@\"; do du -sk \"data/\$p\" \"obb/\$p\" \"media/\$p\" 2>/dev/null; done; echo $SPLIT; " +
        // Cache folders: their size, when they last changed and their path; nested caches are pruned.
        "for p in \"\$@\"; do find \"data/\$p\" -maxdepth 6 -type d \\( -iname '*cache' -o -iname 'caches' -o -iname '*shader*' \\) -prune 2>/dev/null; done | " +
        "while read -r d; do echo \"\$(du -sk \"\$d\" 2>/dev/null | cut -f1) \$(stat -c %Y \"\$d\" 2>/dev/null) \$base/\$d\"; done; echo $SPLIT; dumpsys diskstats"
}

/** The handheld's switches in Android's system settings that Tandem turns: speed, fan, refresh rate, AYN's own, brightness. */
internal const val SYSTEM_KEYS = "performance_mode|fan_mode|peak_refresh_rate|min_refresh_rate|screen_brightness|screen_brightness_mode|" +
    "screen_focus_lock|enable_system_key_focus_lock|temp_abxy_layout_mode|flip_button_layout|no_create_gamepad_button_layout|" +
    "is_charging_separation|vibrate_on|joystick_light_enabled|force_landscape|dual_screen_display_mode|secondary_screen_volume_level"
