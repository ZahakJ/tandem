package io.github.zahakj.tandem.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.GameStatus
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.Trophy
import io.github.zahakj.tandem.data.TrophyFacts
import io.github.zahakj.tandem.data.TrophyList
import io.github.zahakj.tandem.data.TrophyTier
import io.github.zahakj.tandem.data.playStatus

/*
 * Tandem's trophies on screen: the check that notices new ones (after a session or a change of status) and
 * celebrates them, and the cup the panels draw. The page itself is TrophiesUi.kt.
 * Hidden games count for nothing here, so a trophy never gives one away.
 */
object Trophies {
    /** What the trophies see now. Reads the library: call it off the main thread when it can be. */
    fun facts(): TrophyFacts {
        val games = Libraries.games.filter { !Privacy.isHidden(it) }
        val sessions = HomeStore.sessions.filter { !Privacy.isHiddenKey(it.k) }
        // The time played by the rule every page has (PlayFacts), over what the trophies may see.
        return TrophyFacts(games.map { it.meta }, sessions, games.size, total = PlayFacts.total(PlayFacts.perGame { !Privacy.isHiddenKey(it) }, sessions).all)
    }

    /**
     * Records the trophies earned since the last check and celebrates them. The very first check records what was
     * already earned without a word, so nobody is greeted by a dozen at once.
     */
    fun check() {
        // Before the library is in, most trophies would look unearned and be "found" later all at once.
        if (Libraries.all == null) return
        var fresh: List<Trophy> = emptyList()
        inBackground({
            val f = facts()
            val now = System.currentTimeMillis()
            val known = ExtrasStore.trophies.unlocked
            val earned = TrophyList.withMaster.filter { it.earned(f) }
            fresh = earned.filter { it.id !in known }
            if (fresh.isEmpty()) return@inBackground
            val first = known.isEmpty()
            ExtrasStore.updateTrophies { r -> r.copy(unlocked = r.unlocked + fresh.associate { it.id to now }) }
            if (first) fresh = emptyList()
        }) {
            // Kept all the same while the goals are off: turned on, every one has its day.
            if (!TrophyChoices.goals) return@inBackground
            val t = fresh.maxByOrNull { it.tier.ordinal } ?: return@inBackground
            Sounds.goodNews()
            val more = fresh.size - 1
            Toasts.show(if (more > 0) Tx.p(R.plurals.stats_trophy_new_more, more, more, t.tier.label, t.title) else Tx.s(R.string.stats_trophy_new, t.tier.label, t.title, t.detail), 5000)
        }
    }
}

/** A tier's metal: the light and the shade of its cup. */
internal fun TrophyTier.metal(): Pair<Color, Color> = when (this) {
    TrophyTier.Bronze -> Color(0xFFE2A46A) to Color(0xFF8A5226)
    TrophyTier.Silver -> Color(0xFFF1F4F8) to Color(0xFF8C96A3)
    TrophyTier.Gold -> Color(0xFFFFE07A) to Color(0xFFC08A12)
    TrophyTier.Platinum -> Color(0xFFEAF6FF) to Color(0xFF7FA6CC)
}

/** A trophy cup in [tier]'s metal, with a glint; [earned] false draws its outline only. */
@Composable
fun TrophyCup(tier: TrophyTier, earned: Boolean, size: Dp, modifier: Modifier = Modifier) {
    val (light, shade) = tier.metal()
    val dim = Palette.Muted.copy(alpha = 0.45f)
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val bowl = Path().apply {
            moveTo(w * 0.24f, h * 0.12f)
            lineTo(w * 0.76f, h * 0.12f)
            cubicTo(w * 0.76f, h * 0.48f, w * 0.64f, h * 0.6f, w * 0.5f, h * 0.6f)
            cubicTo(w * 0.36f, h * 0.6f, w * 0.24f, h * 0.48f, w * 0.24f, h * 0.12f)
            close()
        }
        val stroke = Stroke(w * 0.06f)
        if (!earned) {
            drawPath(bowl, dim, style = stroke)
            drawArc(dim, 90f, 180f, false, Offset(w * 0.1f, h * 0.18f), Size(w * 0.2f, h * 0.22f), style = stroke)
            drawArc(dim, -90f, 180f, false, Offset(w * 0.7f, h * 0.18f), Size(w * 0.2f, h * 0.22f), style = stroke)
            drawLine(dim, Offset(w * 0.5f, h * 0.6f), Offset(w * 0.5f, h * 0.76f), w * 0.06f)
            drawRoundRect(dim, Offset(w * 0.3f, h * 0.76f), Size(w * 0.4f, h * 0.12f), CornerRadius(w * 0.04f), style = stroke)
            return@Canvas
        }
        val metal = Brush.linearGradient(listOf(light, shade, light.copy(alpha = 0.9f)), Offset(0f, 0f), Offset(w, h))
        drawArc(shade, 90f, 180f, false, Offset(w * 0.1f, h * 0.18f), Size(w * 0.2f, h * 0.22f), style = Stroke(w * 0.07f))
        drawArc(shade, -90f, 180f, false, Offset(w * 0.7f, h * 0.18f), Size(w * 0.2f, h * 0.22f), style = Stroke(w * 0.07f))
        drawPath(bowl, metal)
        drawRect(shade, Offset(w * 0.45f, h * 0.58f), Size(w * 0.1f, h * 0.2f))
        drawRoundRect(metal, Offset(w * 0.28f, h * 0.76f), Size(w * 0.44f, h * 0.14f), CornerRadius(w * 0.04f))
        // A glint down the bowl's left side.
        drawLine(Color.White.copy(alpha = 0.7f), Offset(w * 0.34f, h * 0.18f), Offset(w * 0.37f, h * 0.42f), w * 0.04f)
        if (tier == TrophyTier.Platinum) drawCircle(Color.White.copy(alpha = 0.85f), w * 0.04f, Offset(w * 0.62f, h * 0.22f))
    }
}
