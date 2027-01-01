package com.eggfine.hypergo.ui.designsystem

import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.data.UiStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** Where the highlighted row is, so that the page can scroll to it. */
@Stable
internal class HighlightTracker {
    private var reported by mutableStateOf<LayoutCoordinates?>(null)

    /** `null` also once it has left the screen, as nothing can be asked about where it was. */
    val row: LayoutCoordinates? get() = reported?.takeIf { it.isAttached }

    /** How many groups of rows are on their way in or out, so that nothing stays where it is for now. */
    var movingRows by mutableIntStateOf(0)

    /** Makes the large title of a tab small, as it does not follow when the tab scrolls by itself. */
    var collapseTitle: () -> Unit = {}

    fun report(coordinates: LayoutCoordinates) {
        if (row == null) reported = coordinates
    }
}

internal val LocalHighlightTracker = staticCompositionLocalOf<HighlightTracker?> { null }

/** Called when a highlighted row has been in view long enough. */
val LocalOnHighlightShown = staticCompositionLocalOf<() -> Unit> { {} }

private const val HIGHLIGHT_DURATION_MS = 2_400L

/** Below this window height a fixed preview would leave too little room for the settings. */
private val MIN_WINDOW_HEIGHT_FOR_PINNING = 480.dp

/** What the camera and the navigation buttons take at the left and the right while the phone lies on its side. */
@Composable
internal fun sidePadding(): PaddingValues = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal).asPaddingValues()

/** Keeps a bar clear of [sidePadding], without what is around it has already kept clear of. */
@Composable
internal fun Modifier.clearOfSides(): Modifier = windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))

/** The padding of a list that fills the width of the screen. Its rows stay clear of [sidePadding], the background does not. */
@Composable
internal fun listPadding(top: Dp, bottom: Dp): PaddingValues {
    val sides = sidePadding()
    val direction = LocalLayoutDirection.current
    return PaddingValues(sides.calculateStartPadding(direction), top, sides.calculateEndPadding(direction), bottom)
}

/** What the bars of a page cover at the top and the bottom of the window, for what scrolls the page by itself. */
internal val LocalPageBars = compositionLocalOf { PaddingValues() }

/**
 * Scroll container of a feature page.
 *
 * [pinned] stays in view above the settings, so that its effect can be watched while changing them.
 * When a row of the page is highlighted, the page scrolls to it.
 */
@Composable
fun HyperGoPageList(
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    pinned: (@Composable () -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit
) {
    val notices = LocalPageNotices.current
    var list by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val tracker = rememberHighlightTracker(LocalHighlightedRow.current) { listState.revealHighlightedRow(it) { list } }

    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val keepInView = pinned != null && windowHeight >= MIN_WINDOW_HEIGHT_FOR_PINNING
    val top = contentPadding.calculateTopPadding() + if (LocalFlymeControls.current) 16.dp else 6.dp

    // As between two cards.
    val gap = if (LocalUiStyle.current == UiStyle.NATIVE) 14.dp else 12.dp

    CompositionLocalProvider(LocalHighlightTracker provides tracker, LocalPageBars provides contentPadding) {
        Column(Modifier.fillMaxSize()) {
            if (pinned != null && keepInView) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(sidePadding())
                        .padding(top = top, bottom = gap)
                ) {
                    pinned()
                }
            }
            LazyColumn(
                state = listState,
                modifier = modifier
                    .weight(1f)
                    .onGloballyPositioned { list = it },
                contentPadding = listPadding(
                    top = if (keepInView) 0.dp else top,
                    bottom = contentPadding.calculateBottomPadding() + 24.dp
                )
            ) {
                if (pinned != null && !keepInView) {
                    item(key = "pinned") {
                        Box(Modifier.padding(top = 6.dp, bottom = gap)) { pinned() }
                    }
                }
                notices.forEachIndexed { index, notice ->
                    item(key = "notice_$index") {
                        if (notice.problem != null) {
                            HyperGoNotice(notice.title, notice.text, notice.buttonText, notice.onClick)
                            Spacer(Modifier.height(12.dp))
                        } else {
                            HyperGoCard {
                                HyperGoButtonItem(
                                    title = notice.title,
                                    summary = notice.text,
                                    buttonText = notice.buttonText.orEmpty(),
                                    onButtonClick = notice.onClick
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }
                content()
            }
        }
    }
}

/** Lets go of [highlighted] some time after [reveal] has brought it into view. */
@Composable
internal fun rememberHighlightTracker(highlighted: HighlightedRow?, reveal: suspend (HighlightTracker) -> Unit): HighlightTracker {
    val tracker = remember(highlighted) { HighlightTracker() }
    val onHighlightShown by rememberUpdatedState(LocalOnHighlightShown.current)
    LaunchedEffect(tracker) {
        if (highlighted != null) {
            reveal(tracker)
            delay(HIGHLIGHT_DURATION_MS)
            onHighlightShown()
        }
    }
    return tracker
}

/** Something to know about the page before changing it, with a way to where that can be changed. */
class PageNotice(
    val title: String,
    val text: String? = null,
    val buttonText: String? = null,
    /** Set when it is about what keeps the settings of the page from working. A page shows one of these at most. */
    val problem: PageProblem? = null,
    val onClick: () -> Unit = {}
)

/** From what has to be solved first: nothing can be said about what runs in an app that is not there. */
enum class PageProblem { NOT_INSTALLED, NOT_IN_SCOPE, NOT_WORKING }

/** The one of [notices] to show, as the others may be gone once it is solved. */
fun mostUrgent(notices: List<PageNotice>): PageNotice? = notices.filter { it.problem != null }.minByOrNull { it.problem!! }

/** Shown at the top of the page by [HyperGoPageList]. */
val LocalPageNotices = compositionLocalOf<List<PageNotice>> { emptyList() }

/**
 * Rows outside the viewport do not exist yet, so walk down the page until the highlighted one
 * reports its position, then move it to the upper third of the screen.
 */
internal suspend fun LazyListState.revealHighlightedRow(tracker: HighlightTracker, list: () -> LayoutCoordinates?) {
    repeat(2) { withFrameNanos {} }
    if (tracker.row == null) scrollToItem(0)
    withFrameNanos {}
    while (tracker.row == null && canScrollForward) {
        scrollBy(layoutInfo.viewportSize.height * 0.8f)
        withFrameNanos {}
    }
    snapshotFlow { tracker.movingRows }.first { it == 0 }
    val row = tracker.row
    val listCoordinates = list()?.takeIf { it.isAttached }
    if (row == null || listCoordinates == null) {
        scrollToItem(0)
        return
    }
    val y = listCoordinates.localPositionOf(row, Offset.Zero).y
    animateScrollBy(y - listCoordinates.size.height * 0.3f)
}

/** The same for a tab, where a row that can be seen already stays where it is. */
internal suspend fun LazyListState.revealRowOfTab(tracker: HighlightTracker) {
    repeat(2) { withFrameNanos {} }
    if (tracker.row?.isInView() == true) return
    tracker.collapseTitle()
    revealHighlightedRow(tracker) { tracker.row?.findRootCoordinates() }
}

/** The same for a tab that always has all of its rows. */
internal suspend fun ScrollState.revealRowOfTab(tracker: HighlightTracker) {
    repeat(2) { withFrameNanos {} }
    if (tracker.row?.isInView() == true) return
    tracker.collapseTitle()
    repeat(2) { withFrameNanos {} }
    val row = tracker.row ?: return
    animateScrollBy(row.positionInRoot().y - row.findRootCoordinates().size.height * 0.3f)
}

/** Whether it is clear of the title above and the navigation below. */
private fun LayoutCoordinates.isInView(): Boolean {
    val height = findRootCoordinates().size.height
    return positionInRoot().y > height * 0.2f && positionInRoot().y + size.height < height * 0.8f
}
