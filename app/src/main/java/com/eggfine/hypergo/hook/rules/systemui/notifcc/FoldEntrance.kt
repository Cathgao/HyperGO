package com.eggfine.hypergo.hook.rules.systemui.notifcc

import com.eggfine.hypergo.hook.core.ReflectHelper
import java.util.Collections

/**
 * The notification that stands for all the folded ones, posted by `FoldNotifControllerImpl` of SystemUI. HyperOS
 * takes it back in `checkFoldEntrance(false, user)`, which returns early once folding is suppressed.
 */
internal object FoldEntrance {
    private const val TAG = "UNIMPORTANT"

    /** Takes back the entrance of [user], or of the current one, and nothing else. */
    fun remove(controller: Any, user: Any? = null) {
        val manager = ReflectHelper.invokeMethod(ReflectHelper.getFieldValue(controller, "mNm\$delegate"), "getValue") ?: return
        val owner = user ?: currentUser(controller) ?: return
        ReflectHelper.invokeMethod(manager, "cancelAsUser", TAG, TAG.hashCode(), owner)
        // Otherwise HyperOS takes it for shown, and does not post it again once folding is back.
        ReflectHelper.setFieldValue(controller, "entranceShowing", false)
        ReflectHelper.setFieldValue(controller, "lastEntrancePackageList", Collections.emptyList<String>())
    }

    /** Has HyperOS look again whether [coordinator] needs the entrance, which it only does with the next folded notification. */
    fun check(coordinator: Any) {
        val controller = of(coordinator) ?: return
        val user = currentUser(controller) ?: return
        val isNeeded = ReflectHelper.invokeMethod(coordinator, "shouldShow") as? Boolean ?: return
        ReflectHelper.invokeMethod(controller, "checkFoldEntrance", isNeeded, user)
    }

    fun of(coordinator: Any): Any? = ReflectHelper.getFieldValue(coordinator, "foldEntranceController")

    private fun currentUser(controller: Any): Any? =
        ReflectHelper.invokeMethod(ReflectHelper.getFieldValue(controller, "userTracker"), "getUserHandle")
}
