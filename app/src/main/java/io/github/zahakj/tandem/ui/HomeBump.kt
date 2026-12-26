package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.audio.Sfx
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Back with nowhere left to go: the home gives a small bump, a tick and a soft sound, so the press is answered
 * instead of looking lost. B and the handheld's own Back button alike.
 */
object HomeBump {
    /** Counts the bumps; the home watches it. */
    internal var count by mutableIntStateOf(0)
        private set

    fun bump() {
        count++
        Sounds.play(Sfx.Back, 0.5f)
        Feel.move()
    }
}

/** The home's bump: it swells a hair and settles. It only ever grows, so no edge of it shows. Nothing moves with motion off. */
@Composable
internal fun Modifier.homeBump(): Modifier {
    val count = HomeBump.count
    val seen = remember { intArrayOf(count) }
    val swell = remember { Animatable(0f) }
    LaunchedEffect(count) {
        if (count == seen[0]) return@LaunchedEffect
        seen[0] = count
        if (Motion.still) return@LaunchedEffect
        swell.animateTo(1f, tween(70))
        swell.animateTo(0f, tween(170))
    }
    return if (count == 0) this else graphicsLayer {
        val s = 1f + SWELL * swell.value
        scaleX = s
        scaleY = s
    }
}

private const val SWELL = 0.012f
