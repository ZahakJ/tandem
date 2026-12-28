package io.github.zahakj.tandem.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** What [KeyedContent] shows for one [key]: the same thing for as long as the key is, with its newest [value]. */
class Keyed<T>(val key: Any?, value: T) {
    var value by mutableStateOf(value)
        internal set

    override fun equals(other: Any?): Boolean = other is Keyed<*> && other.key == key
    override fun hashCode(): Int = key.hashCode()
}

/**
 * [AnimatedContent] for things that are the same while [contentKey] is: a new one with the same key changes in place.
 *
 * Given such a new one, AnimatedContent's own contentKey starts a change and, until that has ended, puts the old one and
 * the new one in its list by turns each time it is composed. The list is state it reads itself, so it composes again on
 * the next frame, and in a window whose animations stand still (behind a game, asleep) the change never ends.
 *
 * [room]: how far the content may draw past its own bounds. What fades is drawn through a buffer that ends at them, and a
 * soft pane under words ([PaneReach]) had a hard edge there while it came and went. It takes no more place.
 * Nor is anything cut while the place grows or shrinks to the new content: a story beside words that have none next.
 */
@Composable
internal fun <T> KeyedContent(
    target: T,
    modifier: Modifier = Modifier,
    contentKey: (T) -> Any?,
    transitionSpec: AnimatedContentTransitionScope<Keyed<T>>.() -> ContentTransform,
    contentAlignment: Alignment = Alignment.TopStart,
    label: String,
    room: Dp = 0.dp,
    content: @Composable AnimatedContentScope.(T) -> Unit,
) {
    val key = contentKey(target)
    // The last few, so one that is back while it was still leaving is the one on screen, and hears what is new.
    val held = remember { LinkedHashMap<Any?, Keyed<T>>() }
    val now = held.remove(key)?.also { it.value = target } ?: Keyed(key, target)
    held[key] = now
    if (held.size > 8) held.remove(held.keys.first())
    val spec: AnimatedContentTransitionScope<Keyed<T>>.() -> ContentTransform = if (room > 0.dp) ({ transitionSpec() using SizeTransform(clip = false) }) else transitionSpec
    AnimatedContent(now, modifier.roomFor(room), spec, contentAlignment, label) {
        if (room > 0.dp) Box(Modifier.padding(room), propagateMinConstraints = true) { this@AnimatedContent.content(it.value) } else content(it.value)
    }
}
