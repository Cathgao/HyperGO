package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.content.Context
import android.provider.Settings
import com.eggfine.hypergo.hook.core.StatusBarCatalog
import com.eggfine.hypergo.hook.core.StatusBarConfig

/** Which icon stands for all that are merged into one. The preview and System UI both ask here. */
internal object CompoundIcon {
    /** The first active icon that can be seen in the status bar, as a hidden one would leave the place empty. */
    fun pick(sb: StatusBarConfig, hiddenBySystem: Set<String>, isActive: (String) -> Boolean): String? =
        sb.compoundIconPriority.ifEmpty { StatusBarCatalog.defaultCompoundPriority }.firstOrNull { slot ->
            isActive(slot) && slot !in sb.hiddenStatusBarSlots &&
                (sb.ignoreSysIconHide || slot !in hiddenBySystem || StatusIconRules.isPlacedByHyperGo(sb, slot))
        }
}

/** The status icons that are hidden in the system settings. */
internal object SystemHiddenIcons {
    private const val KEY = "status_bar_hide_icon_slot_name"

    /** What System UI goes by until the user changes something there. The same in HyperOS 4.0.6 and 4.0.10. */
    private const val DEFAULT = "alarm_clock,phone,pad,pc,tv,car,sound_box,glasses,camera"

    /** In System UI: what it read last, also while HyperGO shows these icons. */
    @Volatile
    var current: Set<String> = emptySet()
        private set

    @Volatile
    var onChanged: (() -> Unit)? = null

    fun update(list: String) {
        val slots = parse(list)
        if (slots == current) return
        current = slots
        onChanged?.invoke()
    }

    /** For the preview, which is not in System UI. */
    fun read(context: Context): Set<String> =
        parse(runCatching { Settings.System.getString(context.contentResolver, KEY) }.getOrNull())

    fun parse(list: String?): Set<String> = (list ?: DEFAULT).split(',').filterTo(LinkedHashSet()) { it.isNotEmpty() }
}
