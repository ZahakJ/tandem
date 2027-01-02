package io.github.zahakj.tandem.ui

import java.lang.ref.WeakReference
import kotlin.reflect.KProperty

/**
 * Remembers a box on a screen without keeping it: a whole page hangs on any one of its boxes, with all its pictures, so
 * what is noted for later (where a menu lifts from, what a drag is measured in) must not be what holds a page that is gone.
 * A box that is on a screen is held by the screen.
 */
internal class Loosely<T : Any> {
    private var at: WeakReference<T>? = null
    operator fun getValue(of: Any?, p: KProperty<*>): T? = at?.get()
    operator fun setValue(of: Any?, p: KProperty<*>, value: T?) { at = value?.let(::WeakReference) }
}
