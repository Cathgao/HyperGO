package com.eggfine.hypergo.ui.festive

import android.widget.Toast
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.Festival
import com.eggfine.hypergo.ui.light.canMove

/** The page light can be outside the scrolling column. Convert the touch to its actual drawing plane. */
internal class FestivalTarget {
    var plane: LayoutCoordinates? = null
    var mirrored = false
    var x = 0f
    var y = 0f
    var radius = 0f

    fun match(season: Festivity, area: LayoutCoordinates, position: Offset, density: Float): Int? {
        val canvas = plane?.takeIf { it.isAttached && area.isAttached } ?: return null
        val p = canvas.localPositionOf(area, position)
        val px = (if (mirrored) canvas.size.width - p.x else p.x) / density
        val py = p.y / density
        if (season.festival.isShower) return season.weather.meteorAt(px, py)
        val dx = px - x
        val dy = py - y
        return if (radius > 0f && dx * dx + dy * dy <= radius * radius) 0 else null
    }
}

private class TouchSurface(var coordinates: LayoutCoordinates? = null)

/** Observe taps after the actual buttons have had first refusal. No transparent view over the controls. */
@Composable
internal fun Modifier.festivalTouch(season: Festivity?): Modifier {
    if (season == null || season.isPreview || season.festival.isTree ||
        season.festival == Festival.QINGMING || season.festival.term >= 0
    ) return this
    val surface = remember { TouchSurface() }
    val feedback = LocalHapticFeedback.current
    val context = LocalContext.current
    return onGloballyPositioned { surface.coordinates = it }.pointerInput(season) {
        awaitEachGesture {
            val down = awaitFirstDown()
            val coordinates = surface.coordinates ?: return@awaitEachGesture
            // Use the position at contact, before a shooting star has moved on.
            val index = season.target.match(season, coordinates, down.position, density) ?: return@awaitEachGesture
            val up = waitForUpOrCancellation() ?: return@awaitEachGesture
            if (up.uptimeMillis - down.uptimeMillis > 450L ||
                (up.position - down.position).getDistance() > viewConfiguration.touchSlop
            ) return@awaitEachGesture
            up.consume()
            if (season.festival.isShower) {
                season.weather.wish(index)
                Toast.makeText(context, R.string.festive_wish, Toast.LENGTH_SHORT).show()
            } else {
                season.tap(canMove(context))
            }
            feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }
}
