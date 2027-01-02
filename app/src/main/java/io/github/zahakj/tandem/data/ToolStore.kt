package io.github.zahakj.tandem.data

import android.content.Context
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.File

/*
 * How Tandem's own tools are laid out: for each tool a layout and a few choices, kept in tools.json. The same format is
 * what a shared look carries, less the choices that stay on the handheld ([ToolChoice.travels]).
 *
 * To give another tool its layouts: describe it in [ToolPlans], read ToolsStore.of(plan) where it draws, and give the
 * change panel (ui/ToolChange.kt) its names and small pictures. Nothing else has to know the tool.
 */

/**
 * One choice of a tool: [values] in the order they are offered, the first of them the default unless [default] says
 * another. [travels]: it goes with a shared look; anything about
 * your games or how you play does not. A choice of [ON] and [OFF] is written as true and false.
 * [shared]: one choice for every tool that has it, whichever it is changed in. [panel]: it is in the change panel; one
 * that is not is the tool's own to offer.
 */
class ToolChoice(val id: String, val values: List<String>, val travels: Boolean, val shared: Boolean = false, val panel: Boolean = true, val default: String = values.first()) {
    val onOff: Boolean get() = values.size == 2 && ON in values && OFF in values

    companion object {
        const val ON = "on"
        const val OFF = "off"
    }
}

/** What a tool can look like: [layouts] by name, the first of them the default, and its [choices]. */
class ToolPlan(val id: String, val layouts: List<String>, val choices: List<ToolChoice>) {
    val default: String get() = layouts.first()
    fun choice(id: String): ToolChoice? = choices.firstOrNull { it.id == id }
    /** What the change panel offers, a line each. */
    val lines: List<ToolChoice> = choices.filter { it.panel }
}

object ToolPlans {
    const val WINDOWS = "tandem/windows"
    const val ONE = "tandem/one"
    const val LIST = "tandem/list"
    const val LENGTHS = "lengths"
    const val REASONS = "reasons"
    const val FROM = "from"

    val PlayNext = ToolPlan(
        "playNext", listOf(WINDOWS, ONE, LIST),
        listOf(
            ToolChoice(LENGTHS, PlayLengths.entries.map { it.id }, travels = true),
            ToolChoice(REASONS, listOf(ToolChoice.ON, ToolChoice.OFF), travels = true),
            ToolChoice(FROM, PlayFrom.entries.map { it.id }, travels = false),
        ),
    )

    const val WEEK = "weekStarts"
    /** Weeks begin where the handheld's region has them begin. */
    const val REGION = "region"

    /** The day weeks begin on, in every tool that shows weeks. */
    val Week = ToolChoice(WEEK, listOf(REGION, "monday", "sunday", "saturday"), travels = false, shared = true)

    const val OPENS = "opensOn"
    const val BEFORE = "before"
    /** What a span is drawn as: the art of what was played, a hill for each game, or a log: bars of time over the games as icons. */
    const val ART = "tandem/art"
    const val HILLS = "tandem/hills"
    const val LOG = "tandem/log"
    /** What a day of the calendar shows: its main game, or every game it had. */
    const val DAY_SHOWS = "dayShows"
    const val MAIN = "main"
    const val EVERY = "all"
    const val NOTE_MARKS = "noteMarks"

    val Journal = ToolPlan(
        "journal", listOf(ART, HILLS, LOG),
        listOf(
            ToolChoice(OPENS, listOf("week", "month", "year"), travels = true, default = "month"),
            Week,
            ToolChoice(BEFORE, listOf(ToolChoice.ON, ToolChoice.OFF), travels = true),
            ToolChoice(DAY_SHOWS, listOf(MAIN, EVERY), travels = true),
            ToolChoice(NOTE_MARKS, listOf(ToolChoice.ON, ToolChoice.OFF), travels = true),
        ),
    )

    /** The games and their lists; every badge of the game in view; or what was earned, day by day. */
    const val ROWS = "tandem/rows"
    const val WALL = "tandem/wall"
    const val LATEST = "tandem/latest"
    const val SORT_BY = "sortBy"
    const val SECRETS = "secrets"
    /** Whose achievements show: everybody's, or one of [FeatFrom]. */
    const val SOURCE = "source"
    const val EVERYWHERE = "everywhere"

    val Achievements = ToolPlan(
        "achievements", listOf(ROWS, WALL, LATEST),
        listOf(
            ToolChoice(SORT_BY, FeatSort.entries.map { it.id }, travels = true),
            ToolChoice(SECRETS, listOf(ToolChoice.OFF, ToolChoice.ON), travels = false),
            ToolChoice(SOURCE, listOf(EVERYWHERE) + FeatFrom.entries.map { it.name.lowercase(java.util.Locale.ROOT) }, travels = false, panel = false),
        ),
    )

    val all: List<ToolPlan> = listOf(PlayNext, Journal, Achievements)

    /** The day chosen for weeks to begin on; null: the region's. */
    fun weekStart(s: ToolsState): java.time.DayOfWeek? = s.of(Journal).value(Journal, WEEK).takeIf { it != REGION }?.let { java.time.DayOfWeek.valueOf(it.uppercase(java.util.Locale.ROOT)) }
}

/**
 * One tool as it was chosen: only what differs from the default is in here. A name this version doesn't know (from a
 * newer one) is kept as it is and shows as the default.
 */
data class ToolLook(val layout: String? = null, val values: Map<String, String> = emptyMap()) {
    fun layout(plan: ToolPlan): String = layout?.takeIf { it in plan.layouts } ?: plan.default
    fun value(plan: ToolPlan, choice: String): String {
        val c = plan.choice(choice) ?: return ""
        return values[choice]?.takeIf { it in c.values } ?: c.default
    }

    fun withLayout(plan: ToolPlan, id: String) = copy(layout = id.takeIf { it != plan.default })
    fun withValue(plan: ToolPlan, choice: String, v: String) =
        copy(values = if (v == plan.choice(choice)?.default) values - choice else values + (choice to v))
}

data class ToolsState(val tools: Map<String, ToolLook> = emptyMap()) {
    fun of(plan: ToolPlan): ToolLook = tools[plan.id] ?: ToolLook()
    /** Something of it that travels in a shared look is not the default. */
    val travels: Boolean get() = ToolPlans.all.any { p -> of(p).let { l -> l.layout(p) != p.default || p.choices.any { it.travels && l.value(p, it.id) != it.default } } }

    /** The tools [other] has as they are there, but for what stays on the handheld. */
    fun wear(other: ToolsState): ToolsState = ToolPlans.all.filter { it.id in other.tools }.fold(this) { s, p ->
        val from = other.of(p)
        s.with(p, p.choices.filter { it.travels }.fold(s.of(p).withLayout(p, from.layout(p))) { l, c -> l.withValue(p, c.id, from.value(p, c.id)) })
    }

    fun with(plan: ToolPlan, look: ToolLook): ToolsState {
        fun put(t: Map<String, ToolLook>, id: String, l: ToolLook) = if (l == ToolLook()) t - id else t + (id to l)
        var out = put(tools, plan.id, look)
        for (c in plan.choices) if (c.shared) for (o in ToolPlans.all) if (o != plan && o.choice(c.id) != null)
            out = put(out, o.id, (out[o.id] ?: ToolLook()).withValue(o, c.id, look.value(plan, c.id)))
        return ToolsState(out)
    }
}

/** tools.json, in and out. Pure. */
object ToolsJson {
    const val FORMAT = "tandem-tools"
    const val VERSION = 1
    /** The longest name read, and the most tools. */
    private const val NAME_MOST = 60
    private const val TOOLS_MOST = 32
    private val json = Json { prettyPrint = true; prettyPrintIndent = "  " }
    private val name = Regex("[A-Za-z0-9._/-]{1,$NAME_MOST}")

    /** Something in a file that this version can't use, by where it was ("playNext.layout") and what it said. */
    data class LeftOut(val at: String, val value: String)

    class Read(val state: ToolsState, val leftOut: List<LeftOut>)

    /**
     * [s] as text. [share]: for others: only the tools and choices this version knows, only what travels, and every
     * layout and choice said in full, so it looks the same where the defaults have changed.
     */
    fun encode(s: ToolsState, share: Boolean = false): String = json.encodeToString(JsonObject.serializer(), buildJsonObject {
        put("format", FORMAT)
        put("version", VERSION)
        if (share) for (plan in ToolPlans.all) putJsonObject(plan.id) {
            val look = s.of(plan)
            put("layout", look.layout(plan))
            for (c in plan.choices) if (c.travels) put(c.id, written(c, look.value(plan, c.id)))
        } else for ((id, look) in s.tools) putJsonObject(id) {
            look.layout?.let { put("layout", it) }
            val plan = ToolPlans.all.firstOrNull { it.id == id }
            for ((k, v) in look.values) put(k, plan?.choice(k)?.let { written(it, v) } ?: JsonPrimitive(v))
        }
    })

    private fun written(c: ToolChoice, v: String): JsonPrimitive = if (c.onOff) JsonPrimitive(v == ToolChoice.ON) else JsonPrimitive(v)

    /**
     * Reads [text]; null when it is no such file. Every part is optional. [share]: it came from someone else: a tool,
     * layout or value this version doesn't know is left out and said ([Read.leftOut]); a choice that is not meant to
     * travel is left out and said too, never put on.
     */
    fun decode(text: String, share: Boolean = false): Read? {
        val root = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull()?.let(::current) ?: return null
        if (root.string("format") != FORMAT) return null
        val out = LinkedHashMap<String, ToolLook>()
        val left = ArrayList<LeftOut>()
        for ((id, e) in root) {
            if (id == "format" || id == "version" || !name.matches(id) || out.size >= TOOLS_MOST) continue
            val o = e as? JsonObject ?: continue
            val plan = ToolPlans.all.firstOrNull { it.id == id }
            if (share && plan == null) { left += LeftOut(id, ""); continue }
            var look = ToolLook()
            for ((k, raw) in o) {
                val v = (raw as? JsonPrimitive)?.let { p -> if (!p.isString) p.booleanOrNull?.let { if (it) ToolChoice.ON else ToolChoice.OFF } ?: p.contentOrNull else p.contentOrNull }
                    ?.takeIf { name.matches(it) }
                if (!name.matches(k)) continue
                val known = if (k == "layout") plan == null || v in plan.layouts else plan == null || plan.choice(k)?.let { v in it.values && (!share || it.travels) } == true
                if (v == null || share && !known) { if (share) left += LeftOut("$id.$k", LookManifest.clean((raw as? JsonPrimitive)?.contentOrNull.orEmpty(), NAME_MOST)); continue }
                look = when {
                    k == "layout" -> if (plan != null && known) look.withLayout(plan, v) else look.copy(layout = v)
                    plan != null && known -> look.withValue(plan, k, v)
                    else -> look.copy(values = look.values + (k to v))
                }
            }
            if (look != ToolLook() || share) out[id] = look
        }
        return Read(ToolsState(out), left)
    }

    private fun current(root: JsonObject): JsonObject = joined(hours(achievements(root)))

    /** Up to 0.18 the Journal had the hours played at; the log has their place. Stats of 0.17 had them too. */
    private fun hours(root: JsonObject): JsonObject = JsonObject(root.mapValues { (id, e) ->
        if ((id == ToolPlans.Journal.id || id == STATS) && e is JsonObject && e.string("layout") == "tandem/hours") JsonObject(e + ("layout" to JsonPrimitive(ToolPlans.LOG))) else e
    })

    /**
     * Up to 0.17 Stats was a tool of its own. What was chosen there is the Journal's now, but for what the Journal has
     * already. Its hills and its hours ([hours]) are layouts of the Journal; every other layout of the two is nearest to the
     * default. A file that names the month (a shared look) opens on it, unless Stats said the year:
     * the week was what Stats opened on by itself, and a shared look says that too, so there it is nobody's choice.
     */
    private fun joined(root: JsonObject): JsonObject {
        val was = (root[ToolPlans.Journal.id] as? JsonObject)?.string("layout")
        val old = root[STATS] as? JsonObject ?: if (was in GONE) JsonObject(emptyMap()) else return root
        val own = root[ToolPlans.Journal.id] as? JsonObject ?: JsonObject(emptyMap())
        val layout = listOf(own, old).map { it.string("layout") }.firstOrNull { it in ToolPlans.Journal.layouts }
        val opens = if (own.string("layout") == "tandem/month") mapOf(ToolPlans.OPENS to JsonPrimitive("month")) else emptyMap()
        val chosen = if (old.string(ToolPlans.OPENS) == "week") old - ToolPlans.OPENS else old
        val now = (opens + chosen + own).filterKeys { it != "layout" } + listOfNotNull(layout?.let { "layout" to JsonPrimitive(it) })
        return JsonObject(root.filterKeys { it != STATS } + (ToolPlans.Journal.id to JsonObject(now)))
    }

    /**
     * Up to 0.17 the achievements were "trophies": three layouts and an order of shelves. Who had the newest day by day
     * has them so still, who had the nearest first has the games in that order; Tandem's own goals are no more.
     */
    private fun achievements(root: JsonObject): JsonObject {
        val old = root[TROPHIES] as? JsonObject ?: return root
        val rest = root.filterKeys { it != TROPHIES }
        if (ToolPlans.Achievements.id in root) return JsonObject(rest)
        val layout = old.string("layout")
        val by = if (layout == "tandem/closest") JsonPrimitive(FeatSort.Nearest.id) else old["shelvesBy"]
        val now = old.filterKeys { it != "shelvesBy" && it != "goals" && (it != "layout" || layout in ToolPlans.Achievements.layouts) } + listOfNotNull(by?.let { ToolPlans.SORT_BY to it })
        return JsonObject(rest + (ToolPlans.Achievements.id to JsonObject(now)))
    }

    private const val TROPHIES = "trophies"
    private const val STATS = "stats"
    /** The Journal's own layouts up to 0.17. */
    private val GONE = setOf("tandem/month", "tandem/day", "tandem/played")

    private fun JsonObject.string(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull
}

/**
 * `tools.json` in the app's files folder. Compose state in memory, written atomically on a background thread. The
 * change panel tries things on the tool itself: from [begin] until [save] or [discard] nothing reaches the file. In
 * Make it yours it is part of the one draft there ([Draft]).
 */
object ToolsStore {
    const val FILE = "tools.json"
    private val writer = SafeSave.writer()
    private var dir: File? = null
    private var base by mutableStateOf<ToolsState?>(null)

    var state by mutableStateOf(ToolsState())
        private set

    /** What is in the file: the state, or while something is tried (the change panel, Make it yours) what it was before. */
    val saved: ToolsState get() = base ?: Draft.savedTools ?: state

    /** Something was changed in the change panel and not saved. */
    val dirty: Boolean get() = base?.let { it != state } ?: false

    fun of(plan: ToolPlan): ToolLook = state.of(plan)

    @Synchronized fun init(ctx: Context) {
        if (dir != null) return
        dir = ctx.applicationContext.filesDir
        reload()
    }

    /** Reads tools.json again (after a restore). Blocking. */
    fun reload() {
        val f = File(dir ?: return, FILE)
        val root = SafeJson.load<JsonObject>(f, Json).value
        val read = root?.let { ToolsJson.decode(it.toString()) }
        // Whole, but nothing Tandem's: kept as well before anything is written over it.
        if (root != null && read == null) SafeJson.keepCopy(f)
        val s = read?.state ?: ToolsState()
        synchronized(this) { base = null; state = s }
    }

    fun update(change: (ToolsState) -> ToolsState) {
        Stores.app?.let(::init)
        val (before, after) = synchronized(this) { state.let { b -> b to change(b).also { state = it } } }
        if (after != before) write()
    }

    fun update(plan: ToolPlan, change: (ToolLook) -> ToolLook) = update { it.with(plan, change(it.of(plan))) }

    fun begin() { if (base == null) base = state }

    fun save() {
        if (base == null) return
        base = null
        write()
    }

    fun discard() {
        val b = base ?: return
        synchronized(this) { state = b; base = null }
    }

    /** Everything as it was when the panel opened, which stays open. */
    fun putBack() { base?.let { b -> synchronized(this) { state = b } } }

    internal fun write() {
        if (Draft.on || base != null) return
        val d = dir ?: return
        val s = state
        writer.execute { SafeSave.text(File(d, FILE), writer) { ToolsJson.encode(s) } }
    }
}
