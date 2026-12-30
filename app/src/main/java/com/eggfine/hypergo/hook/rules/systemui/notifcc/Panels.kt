package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.annotation.SuppressLint
import android.content.Context
import com.eggfine.hypergo.hook.core.ReflectHelper

/** Closes the control centre and the notifications, as a swipe up does. */
@SuppressLint("WrongConstant")
internal fun collapsePanels(context: Context) {
    ReflectHelper.invokeMethod(context.getSystemService("statusbar"), "collapsePanels")
}
