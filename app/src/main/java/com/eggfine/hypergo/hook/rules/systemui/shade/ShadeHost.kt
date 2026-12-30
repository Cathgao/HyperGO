package com.eggfine.hypergo.hook.rules.systemui.shade

import android.view.View
import android.view.ViewGroup
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.rules.systemui.HostIds

/** The views of the shade window that matter here. */
internal class ShadeViews(
    val window: ViewGroup,
    /** `shade_background`, on which HyperOS lays its grey. */
    val backdrop: View,
    /** `shared_notification_container`. HyperOS fades it now and then. */
    val list: View,
    /** `shade_header_container` with the time and the icons. */
    val header: View?,
    /** All that hangs on the lower edge of the sheet. */
    val sheet: Array<View>
)

/** What this needs to know of HyperOS, read from the objects that the hooks came across. */
internal class ShadeHost {
    /** `ShadeBlendBlurControllerImpl`, which exists once. */
    @Volatile
    var blur: Any? = null

    /** `NotificationShadeWindowControllerImpl`. */
    @Volatile
    var window: Any? = null

    /**
     * Why the wallpaper has no place behind this opening of [panel], a `NotificationPanelExpandController`: null when it
     * has, and empty when the lock screen is there, which shows its own.
     */
    fun obstacle(panel: Any): String? {
        val state = ReflectHelper.getFieldValue<Any>(panel, "statusBarStateControllerExt")
            ?.let { flow(it, "statusBarState") } as? Int ?: return "no_state"
        if (state != SHADE) return ""
        // The shade over an app that covers the lock screen.
        if (ReflectHelper.getFieldValue<Any>(panel, "notifUnoccludedManager")?.let { flow(it, "notifUnoccludedState") } == true) return ""
        // Flyme shows the wallpaper only where notifications and control centre are apart.
        val controls = ReflectHelper.getFieldValue<Any>(injector(panel), "controlCenterController")
        if (ReflectHelper.invokeMethod(controls, "isUseControlCenter") == false) return "classic_panel"
        val blur = blur ?: return "no_blur_controller"
        val textures = lazy(blur, "shadeBlurController") ?: return "no_blur_controller"
        // Without the advanced textures the window is blurred in another way, which would take the wallpaper in.
        if (flow(textures, "miBlurOpen") != true) return "no_textures"
        return null
    }

    /** Then the row of the heads-up is on the screen already and must not slide in from above. */
    fun isFromHeadsUp(panel: Any): Boolean =
        ReflectHelper.getFieldValue<Boolean>(injector(panel), "expandingFromHeadsUp") == true ||
            ReflectHelper.getFieldValue<Boolean>(windowState(), "headsUpNotificationShowing") == true

    /** Then the row grows into the app, for which it has to stay where it is. */
    fun isLaunching(): Boolean = ReflectHelper.getFieldValue<Boolean>(windowState(), "launchingActivityFromNotification") == true

    private fun windowState(): Any? = ReflectHelper.getFieldValue<Any>(window, "mCurrentState")

    private fun injector(panel: Any): Any? = ReflectHelper.getFieldValue<Any>(lazy(panel, "panelViewController"), "mNotifInjector")

    /** The clock of the lock screen, in the same window. */
    private fun lockClock(): View? = blur?.javaClass?.classLoader?.let { loader ->
        val all = ReflectHelper.loadClassOrNull(loader, "com.miui.systemui.interfacesmanager.InterfacesImplManager") ?: return null
        val owner = ReflectHelper.loadClassOrNull(loader, "com.android.keyguard.injector.KeyguardClockInjector") ?: return null
        ReflectHelper.getFieldValue(ReflectHelper.invokeStaticMethod(all, "getImpl", owner), "keyguardClockView")
    }

    /**
     * HyperOS only hides that clock when the lock screen goes, and where System UI started anew it may stand over the open
     * shade. With the next lock screen HyperOS shows it again. Says what was found.
     */
    fun hideLockClock(): String {
        val clock = lockClock() ?: return "none"
        if (clock.visibility != View.VISIBLE) return "away"
        clock.visibility = View.GONE
        return "hidden"
    }

    fun views(): ShadeViews? {
        val blur = blur ?: return null
        val window = lazy(blur, "shadeWindowView") as? ViewGroup ?: return null
        val backdrop = lazy(blur, "shadeWindowBackground") as? View ?: return null
        val list = lazy(blur, "notificationPanelView") as? View ?: return null
        val header = find(window, "shade_header_container")
        // The button that clears all lies in a frame of its own. The panel itself must not move, as it measures the finger.
        val panel = find(window, "notification_panel")
        val clear = (find(window, "notification_dismiss_view")?.parent as? View)
            ?.takeUnless { it === window || it === panel || isWithin(it, list) }
        return ShadeViews(window, backdrop, list, header, listOfNotNull(list, header, clear).toTypedArray())
    }

    private fun find(window: ViewGroup, name: String): View? =
        HostIds.id(window.resources, SYSTEM_UI, name).takeIf { it != 0 }?.let { window.findViewById<View>(it) }

    private fun isWithin(view: View, group: View): Boolean = generateSequence(view.parent) { it.parent }.any { it === group }

    private fun lazy(owner: Any, name: String): Any? =
        ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(owner, name), "get")

    private fun flow(owner: Any, name: String): Any? =
        ReflectHelper.readStateFlowValue(ReflectHelper.getFieldValue<Any>(owner, name))

    private companion object {
        const val SYSTEM_UI = "com.android.systemui"

        /** `StatusBarState.SHADE`. */
        const val SHADE = 0
    }
}
