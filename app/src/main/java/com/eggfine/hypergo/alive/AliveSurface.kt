package com.eggfine.hypergo.alive

import androidx.compose.foundation.AndroidEmbeddedExternalSurface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** The place on a page where [stage] draws. */
@Composable
internal fun AliveSurface(stage: AliveStage, modifier: Modifier) = AndroidEmbeddedExternalSurface(modifier, isOpaque = true) {
    onSurface { surface, width, height ->
        stage.attach(surface, width, height)
        surface.onChanged { w, h -> stage.resize(w, h) }
        surface.onDestroyed { stage.detach() }
    }
}
