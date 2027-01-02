package io.github.zahakj.tandem.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Shell
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.access.Access
import io.github.zahakj.tandem.access.Handheld
import io.github.zahakj.tandem.access.OneYes
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Something the player just chose needs one of Android's permissions (access/OneYes.kt). With device access it is switched on
 * quietly and it goes straight on. Without it, a handheld that has its own is asked about that first, with Android's page
 * beside it; else Android's page opens, as it does when the system refuses.
 */
internal object OneYesAsk {
    private val main = Handler(Looper.getMainLooper())
    private val busy = AtomicBoolean(false)
    /** The longest "Switching on…" may stand. Replaced by tests. */
    internal var allMs = 30_000L

    /** Whether the handheld's own access could do it, were it on. Who chose Shizuku stays with it. */
    fun offers(ctx: Context): Boolean =
        Handheld.offered == true && !Access.handheld(ctx) && Access.way(ctx) != Access.Way.Shizuku && !Shell.ready()

    /** What is being switched on now, for the rows to say so ([said]). One entry for each that asked. */
    private val doing = androidx.compose.runtime.mutableStateListOf<OneYes.Need>()

    /** "Switching on…" while one of [needs] is; else null. */
    fun said(vararg needs: OneYes.Need): String? = if (doing.any { it in needs }) Tx.s(R.string.oneyes_doing) else null

    /** Something is still being switched on: a press that has to wait for it is told so. */
    fun waits(): Boolean = busy.get().also { if (it) Toasts.show(Tx.s(R.string.oneyes_doing)) }

    private fun onMain(what: () -> Unit) { if (Looper.myLooper() == Looper.getMainLooper()) what() else main.post(what) }

    private fun begins(needs: List<OneYes.Need>) = onMain { doing += needs }

    private fun ends(needs: List<OneYes.Need>) = onMain { for (n in needs) doing.remove(n) }

    /** Switches [needs] on where device access is there, and says nothing. What the player took away stays away. */
    fun quiet(ctx: Context, vararg needs: OneYes.Need) {
        val app = ctx.applicationContext
        val list = needs.toList()
        if (list.isEmpty()) return
        begins(list)
        Thread({ try { for (n in list) runCatching { if (!OneYes.off(app, n)) OneYes.allow(app, n) } } finally { ends(list) } }, "tandem-one-yes").start()
    }

    /** [needs] of something just chosen in front of the player: as [quiet], but what they took away is asked about. */
    fun chosen(ctx: Context, vararg needs: OneYes.Need) {
        if (Shell.ready() && needs.any { OneYes.off(ctx, it) }) go(ctx, *needs, page = {}) else quiet(ctx, *needs)
    }

    /**
     * [needs] on, then [done]; or [page], Android's own. [want]: what the button service is for, when no button was picked.
     * What the player took away in Android's settings comes back only after a question.
     */
    fun go(ctx: Context, vararg needs: OneYes.Need, want: String? = null, page: () -> Unit, done: () -> Unit = {}) {
        val app = ctx.applicationContext
        // A shell that never answers must not leave the press without one: Android's page then.
        fun all() = OneYes.within(allMs) { OneYes.ready(app) && needs.all { OneYes.allow(app, it, want) } }
        if (waits() || !busy.compareAndSet(false, true)) return
        val list = needs.toList()
        begins(list)
        fun start(again: Boolean): Unit = Thread({
            val seen = AtomicReference(emptyList<OneYes.Need>())
            // The first look may have to wait for the helper too: within the same limit.
            val ok = OneYes.within(allMs) {
                if (!again) runCatching { if (OneYes.ready(app)) seen.set(list.filter { OneYes.off(app, it) }) }
                seen.get().isEmpty() && OneYes.ready(app) && needs.all { OneYes.allow(app, it, want) }
            }
            val off = seen.get()
            val ask = off.isNotEmpty()
            main.post {
                busy.set(false)
                ends(list)
                when {
                    ask -> Confirm.ask(
                        { Tx.s(R.string.oneyes_again) }, { Tx.s(R.string.oneyes_again_detail, off.joinToString(Tx.s(R.string.oneyes_comma), transform = ::name)) },
                        { Tx.s(R.string.oneyes_again_yes) },
                    ) { if (!waits() && busy.compareAndSet(false, true)) { begins(list); start(again = true) } }
                    ok -> done()
                    offers(app) -> {
                        val q = handheldQuestion(ctx)
                        Confirm.ask(
                            q.title, { Tx.s(R.string.oneyes_ask_detail) }, q.yes, alt = { Tx.s(R.string.oneyes_android) }, altAction = page, body = q.body,
                        ) {
                            if (!waits() && busy.compareAndSet(false, true)) { begins(list); Thread({
                                val on = Access.turnOn(app)
                                val said = if (on) null else trouble(Handheld.state) ?: R.string.settings_access_refused_said
                                val went = on && all()
                                main.post { busy.set(false); ends(list); said?.let { Toasts.show(Tx.s(it)) }; if (went) done() else page() }
                            }, "tandem-one-yes-on").start() }
                        }
                    }
                    else -> page()
                }
            }
        }, "tandem-one-yes").start()
        start(again = false)
    }

    private fun name(n: OneYes.Need) = Tx.s(
        when (n) {
            OneYes.Need.Keys -> R.string.oneyes_keys
            OneYes.Need.Overlay -> R.string.oneyes_overlay
            OneYes.Need.Quiet -> R.string.oneyes_quiet
            OneYes.Need.Notes -> R.string.oneyes_notes
        },
    )

    /** What is on for Tandem now, in a line; null when nothing is. */
    fun line(ctx: Context): String? = OneYes.Need.entries.filter { OneYes.has(ctx, it) }.map(::name).takeIf { it.isNotEmpty() }?.joinToString(Tx.s(R.string.oneyes_comma))?.let { Tx.s(R.string.oneyes_now, it) }
}
