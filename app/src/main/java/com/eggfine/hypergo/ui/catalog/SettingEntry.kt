package com.eggfine.hypergo.ui.catalog

import android.content.res.Resources
import androidx.annotation.StringRes
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.RestartScope
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.HyperGoSubPage

/** Both config trees, so one entry type can describe a setting from either of them. */
data class ConfigSnapshot(
    val statusBar: StatusBarConfig = StatusBarConfig(),
    val system: SystemModulesConfig = SystemModulesConfig()
)

/** A setting whose rows stay hidden, or do nothing, until it is set a certain way. */
class SettingGate internal constructor(
    @StringRes val titleRes: Int,
    val isOpen: (ConfigSnapshot) -> Boolean
)

/** A switch that can be read and turned wherever the setting is shown. */
class SettingSwitch internal constructor(
    val isOn: (ConfigSnapshot) -> Boolean,
    val turn: (ConfigSnapshot, Boolean) -> ConfigSnapshot
)

/** One user-facing setting: where it lives, what it needs, and how to read, compare and restore it. */
class SettingEntry internal constructor(
    val page: HyperGoSubPage,
    @StringRes val titleRes: Int,
    @StringRes val titleArgRes: Int?,
    /** Names the part of the page when the title alone does not say which one it is. */
    @StringRes val groupRes: Int?,
    /** What has to restart after a change; `null` when it applies right away. */
    val scope: RestartScope?,
    /** Followed live by the status bar hooks, which only need System UI to have started with them. */
    val isStatusBar: Boolean,
    private val gates: List<SettingGate>,
    /** Other pages that show the same setting, with the condition under which it matters there. */
    private val alsoOn: Map<HyperGoSubPage, (ConfigSnapshot) -> Boolean>,
    private val same: (ConfigSnapshot, ConfigSnapshot) -> Boolean,
    private val copy: (into: ConfigSnapshot, from: ConfigSnapshot) -> ConfigSnapshot,
    private val label: (Resources, ConfigSnapshot) -> String,
    private val switchState: ((ConfigSnapshot) -> Boolean)?,
    /** For a plain switch, to turn it from another place than its page. */
    val switch: SettingSwitch?
) {
    /** The row title on the page, which search and highlighting match on. */
    fun title(resources: Resources): String =
        titleArgRes?.let { resources.getString(titleRes, resources.getString(it)) } ?: resources.getString(titleRes)

    fun valueText(resources: Resources, config: ConfigSnapshot): String {
        val value = label(resources, config)
        return groupRes?.let { resources.getString(R.string.setting_group_value, resources.getString(it), value) } ?: value
    }

    fun isOnPage(target: HyperGoSubPage): Boolean = page == target || target in alsoOn

    fun differs(a: ConfigSnapshot, b: ConfigSnapshot): Boolean = !same(a, b)

    fun isModified(config: ConfigSnapshot): Boolean = differs(config, DEFAULTS)

    /** Copies only this setting from [from] into [into]. */
    fun copyInto(into: ConfigSnapshot, from: ConfigSnapshot): ConfigSnapshot = copy(into, from)

    fun restoredToDefault(config: ConfigSnapshot): ConfigSnapshot = copy(config, DEFAULTS)

    /** The outermost setting that has to be changed before this one can be used, if any. */
    fun closedGate(config: ConfigSnapshot): SettingGate? = gates.firstOrNull { !it.isOpen(config) }

    /** Whether one of the settings [titles] on the same page has to be on for this one. */
    internal fun isWithin(@StringRes titles: List<Int>): Boolean = gates.any { it.titleRes in titles }

    /** Changed by the user and not switched off, whether or not another setting takes its place. */
    internal fun isInUse(config: ConfigSnapshot): Boolean = closedGate(config) == null && isTurnedOn(config)

    private fun isTurnedOn(config: ConfigSnapshot) = isModified(config) && switchState?.invoke(config) != false

    /** Changed by the user and actually doing something, as counted on the home page. */
    fun isActiveOn(target: HyperGoSubPage, config: ConfigSnapshot): Boolean {
        val reachable = if (page == target) closedGate(config) == null else alsoOn[target]?.invoke(config) == true
        return reachable && isTurnedOn(config) && SettingRules.pausing(this, config) == null
    }

    companion object {
        val DEFAULTS = ConfigSnapshot()
    }
}

/** Collects the entries of one page whose values live in one config class. */
internal class SettingSection<C>(
    private val page: HyperGoSubPage,
    private val scope: RestartScope?,
    private val read: (ConfigSnapshot) -> C,
    private val write: (ConfigSnapshot, C) -> ConfigSnapshot,
    private val out: MutableList<SettingEntry>,
    @StringRes private val group: Int? = null,
    private val isStatusBar: Boolean = false
) {
    private val gates = ArrayDeque<SettingGate>()

    /** Entries added in [block] only matter while [isOpen] holds, which the setting [titleRes] controls. */
    fun within(@StringRes titleRes: Int, isOpen: C.() -> Boolean, block: SettingSection<C>.() -> Unit) {
        gates.addLast(SettingGate(titleRes) { read(it).isOpen() })
        block()
        gates.removeLast()
    }

    fun <V> entry(
        @StringRes title: Int,
        get: C.() -> V,
        set: C.(V) -> C,
        @StringRes titleArg: Int? = null,
        @StringRes group: Int? = this.group,
        scope: RestartScope? = this.scope,
        alsoOn: Map<HyperGoSubPage, (ConfigSnapshot) -> Boolean> = emptyMap(),
        isOn: ((V) -> Boolean)? = null,
        switch: SettingSwitch? = null,
        label: Resources.(V) -> String
    ) {
        out += SettingEntry(
            page = page,
            titleRes = title,
            titleArgRes = titleArg,
            groupRes = group,
            scope = scope,
            isStatusBar = isStatusBar,
            gates = gates.toList(),
            alsoOn = alsoOn,
            same = { a, b -> read(a).get() == read(b).get() },
            copy = { into, from -> write(into, read(into).set(read(from).get())) },
            label = { resources, config -> resources.label(read(config).get()) },
            switchState = isOn?.let { on -> { config -> on(read(config).get()) } },
            switch = switch
        )
    }

    fun switch(
        @StringRes title: Int,
        get: C.() -> Boolean,
        set: C.(Boolean) -> C,
        @StringRes titleArg: Int? = null,
        @StringRes group: Int? = this.group,
        scope: RestartScope? = this.scope,
        alsoOn: Map<HyperGoSubPage, (ConfigSnapshot) -> Boolean> = emptyMap()
    ) = entry(
        title, get, set, titleArg, group, scope, alsoOn, isOn = { it },
        switch = SettingSwitch({ read(it).get() }, { config, on -> write(config, read(config).set(on)) })
    ) { on ->
        getString(if (on) R.string.state_on else R.string.state_off)
    }

    /** A setting stored as an index into [options]. */
    fun choice(@StringRes title: Int, get: C.() -> Int, set: C.(Int) -> C, @StringRes vararg options: Int) =
        entry(title, get, set) { index -> getString(options.getOrElse(index) { options[0] }) }

    /** Free text; blank means the system decides. */
    fun text(@StringRes title: Int, get: C.() -> String, set: C.(String) -> C) =
        entry(title, get, set) { value -> value.ifBlank { getString(R.string.default_value) } }
}
