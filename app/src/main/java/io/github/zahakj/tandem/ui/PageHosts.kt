package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext

/**
 * The activity the buttons of a page over the home start things from, out of the page's host in the app root. The library
 * can be on both screens for a moment (a swap) or for a whole game (a guest below), each with a host and both with the
 * same activity: a host that goes takes only itself away, never what another still gives.
 */
internal class PageHosts {
    private class Host(val ctx: Context)
    private val hosts = ArrayList<Host>()

    /** The newest host's activity; null while there is none. */
    val ctx: Context? get() = hosts.lastOrNull()?.ctx

    /** In the page's host: there for as long as it is composed. */
    @Composable
    fun Here() {
        val ctx = LocalContext.current
        DisposableEffect(ctx) { val gone = add(ctx); onDispose { gone() } }
    }

    /** One more host, until what comes back is called. */
    fun add(ctx: Context): () -> Unit {
        val host = Host(ctx)
        hosts += host
        return { hosts -= host }
    }
}
