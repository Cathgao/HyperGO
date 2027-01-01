package com.eggfine.hypergo.hook.core

/**
 * Members that a hook has another way for. That the system lacks one of them is no news, so [HookReport.missed]
 * leaves them out. Only asked when something was not found, so the hooks themselves need not say it.
 */
internal object Substitutes {
    /** A class needs one of each group. The hooks go on to the next when a member is missing, but also when it is empty. */
    private val GROUPS = listOf(
        setOf("getComponent", "wallpaperComponent"),
        setOf("getKeyguardHeaderLayout", "isKeyguardHeaderLayout"),
        setOf("componentName", "mComponentName"),
        setOf("_currentPlugin", "currentPlugin"),
        setOf("getOwningUid", "mOwnerUid"),
        setOf("getEntry", "mEntry"),
        setOf("getBinding", "binding"),
        setOf("mResolveInfo", "getResolveInfo"),
        setOf("mStoreRealStyle", "mBatteryStyle"),
        setOf("mState", "getState"),
        setOf("mNotificationIconArea", "mFullscreenStatusBarNotificationIconArea", "mDripStatusBarNotificationIconArea"),
        setOf("getInvisibleDrawable", "getDrawable"),
        setOf("itemView", "a"),
        setOf("W1", "dismissAllowingStateLoss")
    )

    /**
     * What the hooks use instead belongs to another class, or is found by its type. Where that is a member as well,
     * it is reported. Names that others may need stand here with the feature that does not.
     */
    private val OPTIONAL = setOf(
        // A plugin comes with or without a wrapper.
        "mInstance",
        // Older versions of the lock screen had it next to what is there now.
        "mCarrierLabel",
        "dynamicIslandWindowState",
        "getWindowViewCreator",
        "iconSupplier",
        "mDisplayCutout",
        "notificationBigTime",
        "notificationDateTime",
        "pluginAppInfo",
        "sysUIContext",
        "toggleSliderInner",
        "package_installer_purify l",
        "system_settings_integration icon",
        "util_miui_passwords_totp_sync a",
        "util_miui_passwords_totp_sync f"
    )

    fun cover(clazz: Class<*>, name: String, feature: String?): Boolean =
        name in OPTIONAL || "$feature $name" in OPTIONAL ||
            GROUPS.any { group -> name in group && group.any { it != name && clazz.declares(it) } }

    private fun Class<*>.declares(name: String): Boolean = runCatching {
        generateSequence<Class<*>>(this) { it.superclass }.any { owner ->
            owner.declaredFields.any { it.name == name } || owner.declaredMethods.any { it.name == name }
        }
    }.getOrDefault(false)
}
