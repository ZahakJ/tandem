package io.github.zahakj.tandem.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import io.github.zahakj.tandem.bottom.Background
import io.github.zahakj.tandem.bottom.BottomStore
import io.github.zahakj.tandem.bottom.BuiltInLooks
import io.github.zahakj.tandem.bottom.LookRef
import io.github.zahakj.tandem.bottom.Page
import io.github.zahakj.tandem.bottom.Setup

/** The background a look for the bottom screen brings along: one of Tandem's finished ones, or one the player kept or got. */
internal object LookGrounds {
    fun of(id: String): Background? = (BuiltInLooks.of(id)?.background) ?: BottomStore.theme(id)?.background

    /** It, behind the small card the look [id] is shown on. */
    @Composable
    fun Behind(id: String, ground: Background?) {
        if (ground == null || ground.kind == "plain") return
        SetupDrawing(remember(id, ground) { Setup(id = "look", pages = listOf(Page("look")), look = LookRef(id), background = ground) }, Modifier.fillMaxSize())
    }
}
