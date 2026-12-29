package com.eggfine.hypergo.hook.core

import android.content.Context
import kotlin.math.roundToInt

/** [dp] on the screen of [context], rounded to the nearest pixel. */
internal fun dpToPx(context: Context, dp: Float): Int = (dp * context.resources.displayMetrics.density).roundToInt()
