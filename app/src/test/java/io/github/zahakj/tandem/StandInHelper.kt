package io.github.zahakj.tandem

import android.content.Context
import android.os.Binder
import io.github.zahakj.tandem.access.Access
import io.github.zahakj.tandem.access.Handheld
import io.github.zahakj.tandem.access.HelperLink
import io.github.zahakj.tandem.access.MakerService

/**
 * Device access as [state] says, staying so. On: with a helper that is there and does nothing it is asked, else what
 * the app's own start looks at in the background would find none a moment later, and access would count as refused.
 */
internal fun standIn(ctx: Context, state: Handheld.State) {
    if (!Access.handheld(ctx)) Access.choose(ctx, Access.Way.Handheld)
    Handheld.maker = MakerService({ null }, answerMs = 200); Handheld.takeMs = 200
    val shell = Handheld.javaClass.getDeclaredField("shell").apply { isAccessible = true }.get(Handheld)
    shell.javaClass.getDeclaredField("link").apply { isAccessible = true }.set(shell, if (state == Handheld.State.On) HelperLink(Binder()) else null)
    Handheld.state = state
}
