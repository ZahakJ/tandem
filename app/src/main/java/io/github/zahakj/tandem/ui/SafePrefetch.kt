package io.github.zahakj.tandem.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.foundation.lazy.grid.LazyGridPrefetchScope
import androidx.compose.foundation.lazy.grid.LazyGridPrefetchStrategy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable

/**
 * What a grid reads ahead while it scrolls, as it does by itself, except in the frames where that ends the app: tiles that
 * change places and glide off the screen are listed first (or last) with no line of their own (-1), and scrolling back just
 * then the grid (Compose foundation 1.7.3) reads ahead the line before that one and throws "currentLine > lineIndex".
 * Reading ahead only saves time, so those frames go without. For every grid whose tiles change places.
 */
@OptIn(ExperimentalFoundationApi::class)
internal class SafePrefetch(private val usual: LazyGridPrefetchStrategy = LazyGridPrefetchStrategy()) : LazyGridPrefetchStrategy by usual {
    override fun LazyGridPrefetchScope.onScroll(delta: Float, layoutInfo: LazyGridLayoutInfo) {
        val seen = layoutInfo.visibleItemsInfo
        val next = (if (delta < 0f) seen.lastOrNull() else seen.firstOrNull()) ?: return
        val line = if (layoutInfo.orientation == Orientation.Vertical) next.row else next.column
        val unknown = if (layoutInfo.orientation == Orientation.Vertical) LazyGridItemInfo.UnknownRow else LazyGridItemInfo.UnknownColumn
        if (line == unknown) return
        with(usual) { onScroll(delta, layoutInfo) }
    }
}

/** A grid's state for one whose tiles change places ([SafePrefetch]). */
@OptIn(ExperimentalFoundationApi::class)
internal fun gridState(index: Int = 0, offset: Int = 0) = LazyGridState(index, offset, SafePrefetch())

@Composable
internal fun rememberGridState(): LazyGridState = rememberSaveable(saver = GridStateSaver) { gridState() }

private val GridStateSaver = androidx.compose.runtime.saveable.listSaver<LazyGridState, Int>(
    save = { listOf(it.firstVisibleItemIndex, it.firstVisibleItemScrollOffset) }, restore = { gridState(it[0], it[1]) },
)
