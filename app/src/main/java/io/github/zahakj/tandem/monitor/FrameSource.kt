package io.github.zahakj.tandem.monitor

/*
 * Whose presents to time, for any app (pure, tested in FrameSourceTest). Nothing here knows an emulator: every app's
 * frames reach the screen through one of its SurfaceFlinger layers, and the right one is simply the layer whose
 * presents keep coming.
 *
 *  - The app's layers come from `dumpsys SurfaceFlinger --list` ([Layers.candidates]): a SurfaceView's BLAST child
 *    (yuzu-family emulators, Dolphin, PPSSPP, most games), the SurfaceView itself (older Android), the app's own
 *    window (NativeActivity apps such as RetroArch, and TextureView apps, whose frames go through the window), then
 *    anything else of the package.
 *  - A probe dumps every candidate's `--latency` in one shell call and keeps the one whose newest present is the most
 *    recent: a layer with no frames, or only frames from long ago (the menu's window behind a game, an old surface's
 *    sibling), is passed over, and the reason is logged.
 *  - Between probes only the chosen layer is dumped. When it is gone or brings nothing new for a few polls, it is probed
 *    again (backing off while nothing has frames, as a paused game), so a new surface or a new game is found by itself.
 *  - No candidate at all is reported ([trouble]), so the sampler looks again at which app is in front.
 *
 * Peanuts+' frames.json (the game's own frames) sits above this, in the sampler: when it is fresh it leads, and this
 * still gives the display's side.
 */

/** One poll's outcome: [dump] of [layer] (null: nothing to time yet); [switched]: a different layer than last time. */
class SourcePoll(val dump: LatencyDump?, val layer: String?, val switched: Boolean)

/** Runs a shell command and returns its output, or null (no shell, a timeout). */
fun interface ShellCmd { fun run(cmd: String): String? }

class FrameSource(private val sh: ShellCmd, private val log: (String) -> Unit = {}) {
    /** Log every probe, not only changes (the monitor's debug setting). */
    @Volatile var verbose = false

    var pkg: String? = null
        private set
    var layer: String? = null
        private set
    private var newest = 0L
    private var stalls = 0
    private var nextProbe = 0L
    private var backoff = PROBE_MIN_NS
    private var lastSaid: String? = null

    /** The app has no layer with frames (or none at all): the caller should check which app is really in front. */
    var trouble = false
        private set

    fun reset() {
        pkg = null; layer = null; newest = 0L; stalls = 0; nextProbe = 0L; backoff = PROBE_MIN_NS; trouble = false; lastSaid = null
    }

    /** One poll for [app] at [nowNs] (CLOCK_MONOTONIC, SurfaceFlinger's clock). */
    fun poll(app: String, nowNs: Long): SourcePoll {
        if (app != pkg) {
            // Another app: the frames kept so far are someone else's.
            reset(); pkg = app
            return probe(app, nowNs, null).let { SourcePoll(it.dump, it.layer, true) }
        }
        val current = layer
        if (current != null) {
            val d = SfLatency.parse(sh.run(latency(current)))
            val top = d?.presents?.lastOrNull() ?: 0L
            when {
                // Gone (SurfaceFlinger prints only the period for a name it doesn't know: the surface was recreated,
                // the app closed) or no shell: look again now.
                d == null || d.presents.isEmpty() -> { say("Monitor lost layer $current of $app: it has no frames now"); layer = null; nextProbe = 0L }
                top > newest -> { newest = top; stalls = 0; trouble = false; backoff = PROBE_MIN_NS; return SourcePoll(d, current, false) }
                else -> {
                    stalls++
                    if (stalls < STALL_POLLS || nowNs < nextProbe) return SourcePoll(d, current, false)
                }
            }
        }
        if (nowNs < nextProbe) return SourcePoll(null, null, false)
        return probe(app, nowNs, current)
    }

    private fun probe(app: String, nowNs: Long, was: String?): SourcePoll {
        val names = Layers.candidates(sh.run(list(app)), app).take(MAX_PROBE)
        if (names.isEmpty()) {
            trouble = true
            layer = null
            later(nowNs)
            say("Monitor finds no layer of $app in SurfaceFlinger")
            return SourcePoll(null, null, was != null)
        }
        val dumps = Probe.split(sh.run(Probe.command(names)))
        val why = ArrayList<String>()
        var best: String? = null
        var bestTop = Long.MIN_VALUE
        for (n in names) {
            val d = dumps[n]
            val top = d?.presents?.lastOrNull()
            when {
                d == null -> why += "$n: no answer"
                top == null -> why += "$n: no frames"
                else -> {
                    val age = (nowNs - top) / 1_000_000
                    if (nowNs - top > RECENT_NS) why += "$n: last frame ${age} ms ago"
                    if (top > bestTop) { best?.let { why += "$it: older frames than $n" }; best = n; bestTop = top }
                    else why += "$n: older frames than $best"
                }
            }
        }
        val pick = best
        val d = pick?.let { dumps[it] }
        if (pick == null || d == null) {
            trouble = true
            layer = null
            later(nowNs)
            say("Monitor finds no frames for $app (${why.joinToString("; ")})")
            return SourcePoll(null, null, was != null)
        }
        val fresh = nowNs - bestTop <= RECENT_NS
        layer = pick
        newest = bestTop
        stalls = 0
        trouble = !fresh
        if (fresh) backoff = PROBE_MIN_NS
        // Probed again only after a while: at once would dump every layer each poll of a paused game.
        later(nowNs)
        val switched = pick != was
        val rejected = why.filter { !it.startsWith("$pick:") }
        val msg = "Monitor times $app on layer $pick at ${d.refreshHz} Hz (${d.presents.size} frames, " +
            "newest ${(nowNs - bestTop) / 1_000_000} ms ago)" + if (rejected.isEmpty()) "" else "; passed over: ${rejected.joinToString("; ")}"
        if (switched) { lastSaid = null; say(msg) } else if (verbose) log(msg)
        return SourcePoll(d, pick, switched)
    }

    private fun later(nowNs: Long) {
        nextProbe = nowNs + backoff
        backoff = (backoff * 2).coerceAtMost(PROBE_MAX_NS)
    }

    /** Logs [msg] when it differs from the last thing said (or always, [verbose]): once per change, not every poll. */
    private fun say(msg: String) {
        if (verbose || msg != lastSaid) log(msg)
        lastSaid = msg
    }

    companion object {
        /** A layer's newest present within this of now: it is drawing. */
        const val RECENT_NS = 1_500_000_000L
        /** Polls without a new present before the layer is probed again. */
        const val STALL_POLLS = 3
        const val PROBE_MIN_NS = 2_000_000_000L
        const val PROBE_MAX_NS = 10_000_000_000L
        /** At most this many layers in one probe. */
        const val MAX_PROBE = 8

        fun list(pkg: String) = "dumpsys SurfaceFlinger --list | grep -F '$pkg'"
        fun latency(layer: String) = "dumpsys SurfaceFlinger --latency '$layer'"
    }
}

/** Every candidate's `--latency` in one shell call, each after a mark line naming it. */
object Probe {
    const val MARK = "@@tandem-layer "

    fun command(names: List<String>): String =
        "for l in ${names.joinToString(" ") { "'$it'" }}; do echo \"$MARK\$l\"; dumpsys SurfaceFlinger --latency \"\$l\"; done"

    /** The probe's output: each layer's dump (null where nothing readable came back for it). */
    fun split(text: String?): Map<String, LatencyDump?> {
        text ?: return emptyMap()
        val out = LinkedHashMap<String, LatencyDump?>()
        var name: String? = null
        val sb = StringBuilder()
        fun flush() { name?.let { out[it] = SfLatency.parse(sb.toString()) }; sb.setLength(0) }
        for (l in text.lineSequence()) {
            if (l.startsWith(MARK)) { flush(); name = l.substring(MARK.length).trimEnd() } else sb.append(l).append('\n')
        }
        flush()
        return out
    }
}
