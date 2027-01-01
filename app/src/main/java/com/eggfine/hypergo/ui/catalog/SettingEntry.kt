package com.eggfine.hypergo.ui.catalog

import android.content.res.Resources
import androidx.annotation.StringRes
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.RestartScope
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.hook.core.packageList
import com.eggfine.hypergo.ui.HyperGoSubPage

/** Both config trees, so one entry type can describe a setting from either of them. */
data class ConfigSnapshot(
    val statusBar: StatusBarConfig = StatusBarConfig(),
    val system: SystemModulesConfig = SystemModulesConfig()
)

/** A setting whose rows stay hidden, or do nothing, until it is set a certain way. */
class SettingGate internal constructor(
    @StringRes val titleRes: Int,
    /** As for a [SettingEntry]. */
    @StringRes val groupRes: Int?,
    val isOpen: (ConfigSnapshot) -> Boolean
)

/** A switch that can be read and turned wherever the setting is shown. */
class SettingSwitch internal constructor(
    val isOn: (ConfigSnapshot) -> Boolean,
    val turn: (ConfigSnapshot, Boolean) -> ConfigSnapshot,
    /** Where it is on if that is not everywhere. To turn it either way would lose that, so then only its page can change it. */
    val onlyIn: (ConfigSnapshot) -> Int? = { null }
)

/**
 * How many things in a value say something about the phone or its owner: what the user typed in, or which apps they have.
 * Only asked for values that are not at their default. Such a setting is shared when the user selects it, and a report
 * just has the number.
 */
internal typealias PersonalCount<V> = (V) -> Int

/** Looks, formats and choices that HyperGO offers. */
internal val NOTHING_PERSONAL: PersonalCount<Any?> = { 0 }

/** One thing in the words of the user, or one that belongs to this phone. */
internal val OWN_TEXT: PersonalCount<Any?> = { 1 }

/** The apps in a list that the user typed or chose. */
internal val APP_LIST: PersonalCount<String> = { packageList(it).size.coerceAtLeast(1) }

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
    private val value: (ConfigSnapshot) -> Any?,
    /** `null` when the entry does not say, which is only right for numbers, switches and choices. */
    private val personal: ((ConfigSnapshot) -> Int)?,
    private val switchState: ((ConfigSnapshot) -> Boolean)?,
    /** For a setting of another app that leaves some of its values to `system_server`. */
    private val needsSystem: ((ConfigSnapshot) -> Boolean)?,
    /** For a plain switch, to turn it from another place than its page. */
    val switch: SettingSwitch?
) {
    /** The row title on the page, which search and highlighting match on. */
    fun title(resources: Resources): String =
        titleArgRes?.let { resources.getString(titleRes, resources.getString(it)) } ?: resources.getString(titleRes)

    fun valueText(resources: Resources, config: ConfigSnapshot): String = inGroup(resources, label(resources, config))

    /** The same for a setting that goes from how it is in [before] to how it is in [after]. */
    fun changeText(resources: Resources, before: ConfigSnapshot, after: ConfigSnapshot): String =
        inGroup(resources, resources.getString(R.string.import_change, label(resources, before), label(resources, after)))

    private fun inGroup(resources: Resources, text: String): String =
        groupRes?.let { resources.getString(R.string.setting_group_value, resources.getString(it), text) } ?: text

    fun isOnPage(target: HyperGoSubPage): Boolean = page == target || target in alsoOn

    /** With [config], where a page that is not its own only counts while it has the row. */
    fun isOnPage(target: HyperGoSubPage, config: ConfigSnapshot): Boolean = page == target || alsoOn[target]?.invoke(config) == true

    fun differs(a: ConfigSnapshot, b: ConfigSnapshot): Boolean = !same(a, b)

    fun isModified(config: ConfigSnapshot): Boolean = differs(config, DEFAULTS)

    /** How many personal things [config] has in this setting, see [PersonalCount]. */
    fun personalCount(config: ConfigSnapshot): Int = if (isModified(config)) personal?.invoke(config) ?: 0 else 0

    /** Whether it holds text, a list or the like, which takes more work to put together than a switch or a number. */
    val isArranged: Boolean get() = personal != null

    /** Whether it holds text, a list or the like, but nobody has said if that is personal. */
    internal val lacksPersonalCount: Boolean
        get() = personal == null && value(DEFAULTS).let { it !is Boolean && it !is Number && it !is Enum<*> }

    internal fun needsSystem(config: ConfigSnapshot): Boolean = needsSystem?.invoke(config) == true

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
    fun within(@StringRes titleRes: Int, isOpen: C.() -> Boolean, @StringRes group: Int? = null, block: SettingSection<C>.() -> Unit) {
        gates.addLast(SettingGate(titleRes, group) { read(it).isOpen() })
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
        /** Has to be given for everything but numbers, switches and choices, see [SettingEntry.lacksPersonalCount]. */
        personal: PersonalCount<V>? = null,
        needsSystem: ((V) -> Boolean)? = null,
        /** What takes the place of [label] because of other settings, such as one that this one follows while it is unset. */
        inContext: (Resources.(C) -> String?)? = null,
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
            label = { resources, config ->
                read(config).let { inContext?.invoke(resources, it) ?: resources.label(it.get()) }
            },
            value = { read(it).get() },
            personal = personal?.let { count -> { config -> count(read(config).get()) } },
            switchState = isOn?.let { on -> { config -> on(read(config).get()) } },
            needsSystem = needsSystem?.let { needs -> { config -> needs(read(config).get()) } },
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

    /** Free text. */
    fun text(@StringRes title: Int, personal: PersonalCount<String>, get: C.() -> String, set: C.(String) -> C) =
        entry(title, get, set, personal = personal) { value -> value.ifBlank { getString(R.string.not_set) } }
}
