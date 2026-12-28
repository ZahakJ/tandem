package io.github.zahakj.tandem.data

import android.content.Context

/**
 * What Tandem keeps is read before anything is saved, whoever comes first. Android may start Tandem without its
 * activity (a service it brings back, a receiver, the screensaver); a save there would otherwise begin from empty
 * settings and an empty library. Each store reads its files in one step others wait for, and a save asks for that
 * step itself.
 */
object Stores {
    /** Set as Tandem's process starts (TandemApplication); null in the Monitor's, which must not write these files. */
    @Volatile internal var app: Context? = null

    @Volatile private var read = false

    /** Reads what a library scan and a game that has just come look at and change. Blocking the first time only. */
    fun ready(ctx: Context) {
        if (read) return
        Store.init(ctx); HomeStore.init(ctx); SystemPrefs.init(ctx); AppPrefs.init(ctx); ExtrasStore.init(ctx); OwnStore.init(ctx)
        read = true
    }
}
