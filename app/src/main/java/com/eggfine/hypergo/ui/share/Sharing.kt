package com.eggfine.hypergo.ui.share

import androidx.annotation.StringRes
import com.eggfine.hypergo.R
import com.eggfine.hypergo.alive.AliveDesign
import com.eggfine.hypergo.data.BackupContent
import com.eggfine.hypergo.data.CustomLightCodec
import com.eggfine.hypergo.data.HyperGoPreferences
import com.eggfine.hypergo.data.CustomLight
import com.eggfine.hypergo.hook.core.FusedIconStyle
import com.eggfine.hypergo.hook.core.KeyTrigger
import com.eggfine.hypergo.hook.core.MobileTypeFontStyle
import com.eggfine.hypergo.hook.core.MyDeviceConfig
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.SignalIconStyle
import com.eggfine.hypergo.hook.core.WifiIconStyle
import com.eggfine.hypergo.ui.BigChange
import com.eggfine.hypergo.ui.HyperGoPreset
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.belongsTo
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.RiskySetting
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.catalog.SettingEntry
import com.eggfine.hypergo.ui.isShownOn
import com.eggfine.hypergo.ui.share.SharedConfigCodec.changedValues
import com.eggfine.hypergo.ui.shownPage

/** Which settings can be passed on, and what taking them over would change. */
object Sharing {
    /** They look after HyperGO itself on this phone. */
    private val OWN_PAGES = setOf(HyperGoSubPage.SCOPE_HOT_RELOAD, HyperGoSubPage.ADVANCED_TOOLS)

    /** What makes up the look of a page, but has pages of its own. */
    private val RELATED = mapOf(
        HyperGoSubPage.DUAL_ROW to setOf(HyperGoSubPage.CLOCK, HyperGoSubPage.FUSED_ICON, HyperGoSubPage.LAYOUT)
    )

    /**
     * What came to its page after version [LAST_WITHOUT], or took over what another row there said: a whole page from before
     * says nothing about it.
     */
    private val CAME_LATER = setOf(
        R.string.lift_video_toolbox_temperature_limit, R.string.ignore_system_icon_hiding, R.string.show_alarm_only_before_it_rings,
        R.string.skip_usb_install_blocking_and_accessibility, R.string.disable_forced_app_link_domain_verification,
        R.string.turn_on_flashlight_as_soon, R.string.no_sim_card, R.string.fly_shade_cards
    )
    private const val LAST_WITHOUT = 16

    fun canShare(page: HyperGoSubPage): Boolean = page !in OWN_PAGES && SettingCatalog.shownOn(page).isNotEmpty()

    /** Whether [config] has something in [entry] that the user typed in, or that says something about the phone or its owner. */
    fun isPersonal(entry: SettingEntry, config: ConfigSnapshot): Boolean = entry.personalCount(config) > 0

    /** The risk of having [entry] as it is in [config]. */
    fun riskOf(entry: SettingEntry, config: ConfigSnapshot): RiskySetting? {
        val alone = entry.copyInto(SettingEntry.DEFAULTS, config).system
        return RiskySetting.entries.firstOrNull { it.isOn(alone) }
    }

    /** Neither risky nor personal, so it may be selected without a look at it. */
    fun isPlain(entry: SettingEntry, config: ConfigSnapshot) = !isPersonal(entry, config) && riskOf(entry, config) == null

    private fun pagesWith(page: HyperGoSubPage): Set<HyperGoSubPage> = RELATED[page].orEmpty() + page

    /** What can be shared of [page], or of everything. */
    fun draft(config: ConfigSnapshot, page: HyperGoSubPage?, lights: List<CustomLight>, wallpapers: List<AliveDesign> = emptyList()): ShareDraft {
        val pages = page?.let(::pagesWith)
        val entries = SettingCatalog.shareEntries.filter { entry ->
            entry.page !in OWN_PAGES && (pages == null || pages.any { entry.isShownOn(it, config) }) && entry.isModified(config)
        }.sortedBy { if (page != null && !it.belongsTo(page)) 1 else 0 }
        return ShareDraft(
            config = config,
            entries = entries,
            lights = if (page == null) lights else emptyList(),
            wallpapers = if (page == null) wallpapers else emptyList(),
            selected = if (page == null) emptySet() else entries.filterTo(LinkedHashSet()) { isPlain(it, config) },
            page = page,
            wholePages = pages.orEmpty()
        )
    }

    /** [draft] with [selected] after a change in its group for [page], where [whole] says that the group was ticked as such. */
    fun choose(draft: ShareDraft, page: HyperGoSubPage, selected: Set<SettingEntry>, whole: Boolean): ShareDraft {
        val group = draft.entries.filter { it.shownPage == page }
        // Flyme as a whole is not complete any more either when something is missing on one of its pages.
        val others = draft.wholePages.filterNotTo(LinkedHashSet()) { other -> group.any { it.belongsTo(other) } }
        // Of a page that only has a few rows in common with the one they were opened from, the rest is not in the draft.
        val isComplete = draft.page == null || page in pagesWith(draft.page) || group.all { it.belongsTo(draft.page) }
        return draft.copy(selected = selected, wholePages = if (whole && isComplete) others + page else others)
    }

    fun create(draft: ShareDraft): SharedConfig {
        val config = draft.config
        val selected = draft.selected
        // Selecting individual rows must never turn into a request to reset the recipient's
        // other preferences, even if the sender has only changed one setting on this page.
        // The same goes for a page where something was left out: it would look like a default.
        val complete = draft.wholePages.filter { page ->
            selected.any { it.belongsTo(page) } && SettingCatalog.shareEntries.none {
                it.belongsTo(page) && it !in selected && it.isModified(config)
            }
        }
        return SharedConfig(
            name = draft.name,
            pages = complete.mapTo(LinkedHashSet()) { it.name },
            values = draft.shown.changedValues(),
            lights = draft.lights.filter { it.id in draft.selectedLights },
            wallpapers = draft.wallpapers.filter { it.id in draft.selectedWallpapers }
        )
    }

    /** The code for everything plain on [page], as in [config]. */
    fun codeOf(page: HyperGoSubPage, config: ConfigSnapshot, name: String = ""): String =
        SharedConfigCodec.encode(create(draft(config, page, emptyList()).let { draft ->
            draft.copy(name = name, entries = draft.entries.filter { it.page == page }, selected = draft.selected.filterTo(LinkedHashSet()) { it.page == page })
        }))

    /** For the pages that take over just their own part of a code; `null` when it has none. */
    fun fusedIconOf(shared: SharedConfig): FusedIconStyle? =
        configOf(shared.values).statusBar.fusedIconCode.takeIf { it.isNotBlank() }?.let(FusedIconStyle::decode)

    fun deviceLookOf(shared: SharedConfig): MyDeviceConfig? =
        configOf(shared.values).system.myDevice.takeIf { it != MyDeviceConfig() || HyperGoSubPage.MY_DEVICE.name in shared.pages }

    /** Whether [config] shows a font or picture that was imported and cannot be passed on. */
    fun needsFiles(config: ConfigSnapshot): Boolean = config.statusBar.run {
        fontEnabled && fontMode == 2 || mobileTypeFontMode == MobileTypeFontStyle.CUSTOM_FILE.code ||
            stackedSignalEnabled && stackedSignalStyle == SignalIconStyle.CUSTOM_SVG.code || wifiCustomIconStyle == WifiIconStyle.CUSTOM_SVG.code
    } || config.system.myDevice.run {
        enabled && (titleMode == MyDeviceConfig.TITLE_IMAGE || backgroundMode == MyDeviceConfig.BACKGROUND_IMAGE)
    }

    /** What [shared] would change in [current]. */
    fun preview(shared: SharedConfig, current: ConfigSnapshot): ImportDraft {
        val pages = HyperGoSubPage.entries.filterTo(HashSet()) { it.name in shared.pages && it !in OWN_PAGES }
        // Decode partial values against the sender's defaults. In particular, mdev_look
        // packs several rows into one key. Never replace an entire object for one selected row.
        val source = configOf(shared.values)
        val changes = SettingCatalog.shareEntries.filter { entry ->
            // A whole page without a list may just as well mean that the sender left the list out, so the own one is not touched.
            entry.page !in OWN_PAGES && entry.differs(current, source) &&
                (entry.isModified(source) || pages.any(entry::belongsTo) && isPlain(entry, current) && !(shared.version <= LAST_WITHOUT && entry.titleRes in CAME_LATER))
        }
        val imported = changes.fold(current) { acc, entry -> entry.copyInto(acc, source) }
        return ImportDraft(
            name = shared.name,
            current = current,
            imported = imported,
            changes = changes,
            selected = changes.filterTo(LinkedHashSet()) {
                // Old codes can include an entire colour scheme when only one switch was shared.
                isPlain(it, imported) && !(shared.implicitExtras && it in SettingCatalog.extraEntries)
            },
            lights = shared.lights,
            selectedLights = shared.lights.mapTo(HashSet()) { it.id },
            wallpapers = shared.wallpapers,
            selectedWallpapers = shared.wallpapers.mapTo(HashSet()) { it.id },
            unknownCount = shared.unknownCount
        )
    }

    /** Include the other app preferences only when they would actually change local storage. */
    fun preview(backup: BackupContent, current: ConfigSnapshot, local: Map<String, Any?> = emptyMap(), aliveDiffers: Boolean = false): ImportDraft {
        val own = current.toValues()
        val values = upgraded(KeyTrigger.withStatusBarTexts(backup.values))
        val imported = settingsIn(values, own).keepFilesOf(current)
        val changes = SettingCatalog.backupEntries.filter { it.differs(current, imported) }
        val others = values.filter { (key, value) -> key !in own && key != PrefKeys.MODULE_ENABLED && local[key] != value }
        val moduleEnabled = (values[PrefKeys.MODULE_ENABLED] as? Boolean)?.takeIf { it != (local[PrefKeys.MODULE_ENABLED] ?: true) }
        return ImportDraft(
            current = current,
            imported = imported,
            changes = changes,
            // Replacing a local collection of saved templates requires an explicit choice.
            selected = changes.filterTo(LinkedHashSet()) {
                it !== SettingCatalog.savedLooksEntry || current.system.myDevice.savedLooks.isEmpty()
            },
            backup = if (others.isEmpty()) null else BackupContent(others, backup.exportedAt),
            isBackup = true,
            withOthers = others.isNotEmpty(),
            moduleEnabled = moduleEnabled,
            // A backup from while HyperGO was paused must not stop everything unasked.
            withModuleEnabled = moduleEnabled == true,
            alive = if (aliveDiffers) backup.alive else emptyMap(),
            withAlive = aliveDiffers,
            skippedCount = backup.skipped
        )
    }

    /** The settings in [values], and where it has none those in [own]. */
    private fun settingsIn(values: Map<String, Any>, own: Map<String, Any>) = configOf(own + values.filterKeys { it in own })

    /**
     * What [change] did that is still different from before it. What the user changed elsewhere since is not listed, and stays.
     * Templates saved since stay as well. Any other list or text that was changed again is only replaced if the user selects it.
     *
     * @param before see [BigChange.read], like [after]
     * @param stored what is stored now, by key
     * @param aliveKeys what would go back in the choices for the Alive wallpapers
     */
    fun preview(
        change: BigChange, before: BackupContent, after: BackupContent,
        current: ConfigSnapshot, stored: Map<String, Any?>, aliveKeys: Set<String> = emptySet()
    ): ImportDraft {
        val own = current.toValues()
        fun settingsOf(values: Map<String, Any>) = settingsIn(upgraded(KeyTrigger.withStatusBarTexts(values)), own)
        val old = settingsOf(before.values).keepFilesOf(current)
        // A change stores everything under the keys of today, so an older one is gone after it.
        val new = settingsOf(before.values - OLDER.keys + after.values).keepFilesOf(current)
        fun looksIn(config: ConfigSnapshot) = config.system.myDevice.savedLooks
        val looks = undoItems(looksIn(old), looksIn(new), looksIn(current), MyDeviceConfig.MAX_SAVED_LOOKS) { it }
        // Without room for all of them, the user has to decide as well.
        val back = if (looks == null) old else old.copy(system = old.system.run { copy(myDevice = myDevice.copy(savedLooks = looks)) })
        val changes = SettingCatalog.backupEntries.filter { it.differs(old, new) && it.differs(current, back) }
        val changedSince = changes.filterTo(HashSet()) {
            if (it === SettingCatalog.savedLooksEntry) looks == null else it.isArranged && it.differs(new, current)
        }

        val others = ((before.values.keys + after.values.keys) - own.keys - OLDER.keys - PrefKeys.MODULE_ENABLED).filterTo(HashSet()) { stored[it] != before.values[it] }
        val otherValues = before.values.filterKeys { it in others }.toMutableMap()
        if (others.remove(HyperGoPreferences.KEY_LIGHTS)) {
            fun lightsIn(values: Map<String, Any?>) = (values[HyperGoPreferences.KEY_LIGHTS] as? String)?.let(CustomLightCodec::decodeAll).orEmpty()
            val lights = undoLights(lightsIn(before.values), lightsIn(after.values), lightsIn(stored))
            // They stay as they are when there is no room for those from before.
            if (lights == null || lights == lightsIn(stored)) otherValues -= HyperGoPreferences.KEY_LIGHTS
            else otherValues[HyperGoPreferences.KEY_LIGHTS] = CustomLightCodec.encodeAll(lights)
        }
        val removed = others - before.values.keys
        val moduleEnabled = (before.values[PrefKeys.MODULE_ENABLED] as? Boolean)
            ?.takeIf { PrefKeys.MODULE_ENABLED in after.values && it != stored[PrefKeys.MODULE_ENABLED] }
        return ImportDraft(
            current = current,
            imported = back,
            changes = changes,
            selected = changes.toSet() - changedSince,
            changedSince = changedSince,
            backup = if (otherValues.isEmpty() && removed.isEmpty()) null else BackupContent(otherValues, 0L, removed = removed),
            withOthers = otherValues.isNotEmpty() || removed.isNotEmpty(),
            moduleEnabled = moduleEnabled,
            withModuleEnabled = moduleEnabled != null,
            alive = (after.alive + before.alive).filterKeys { it in aliveKeys },
            withAlive = aliveKeys.isNotEmpty(),
            bigChange = change
        )
    }

    /** What [preset] would change in [current]. Its name does not say everything, so nothing happens before the user has seen the list. */
    fun preview(preset: HyperGoPreset, current: ConfigSnapshot): ImportDraft {
        val imported = preset.applyTo(current)
        val changes = SettingCatalog.shareEntries.filter { it.differs(current, imported) }
        return ImportDraft(current = current, imported = imported, changes = changes, selected = changes.toSet(), preset = preset)
    }

    /** Fonts and pictures stay on the phone they were imported on, and so does the count of them. */
    private fun ConfigSnapshot.keepFilesOf(other: ConfigSnapshot) = copy(
        statusBar = statusBar.copy(fileRevision = other.statusBar.fileRevision),
        system = system.copy(myDevice = system.myDevice.copy(imageRevision = other.system.myDevice.imageRevision))
    )
}

/** Settings that are about to be shared. */
data class ShareDraft(
    val config: ConfigSnapshot,
    val entries: List<SettingEntry>,
    val lights: List<CustomLight> = emptyList(),
    val selected: Set<SettingEntry> = emptySet(),
    val selectedLights: Set<String> = emptySet(),
    val wallpapers: List<AliveDesign> = emptyList(),
    val selectedWallpapers: Set<String> = emptySet(),
    /** The page they were opened from; `null` to choose from everything. */
    val page: HyperGoSubPage? = null,
    val name: String = "",
    val wholePages: Set<HyperGoSubPage> = emptySet()
) {
    val count: Int get() = selected.size + selectedLights.size + selectedWallpapers.size

    /** Only what is selected, everything else at its default. */
    val shown: ConfigSnapshot get() = selected.fold(SettingEntry.DEFAULTS) { acc, entry -> entry.copyInto(acc, config) }
}

/** Settings of somebody else, a backup, a preset or those from before a [BigChange], before they are taken over. */
data class ImportDraft(
    val name: String = "",
    val current: ConfigSnapshot,
    val imported: ConfigSnapshot,
    val changes: List<SettingEntry>,
    val selected: Set<SettingEntry>,
    val lights: List<CustomLight> = emptyList(),
    val selectedLights: Set<String> = emptySet(),
    val wallpapers: List<AliveDesign> = emptyList(),
    val selectedWallpapers: Set<String> = emptySet(),
    val unknownCount: Int = 0,
    /** Only for a backup: values that do not fit their setting. */
    val skippedCount: Int = 0,
    /** Only for a backup: what is not a setting of a page, like the appearance of HyperGO. */
    val backup: BackupContent? = null,
    val withOthers: Boolean = false,
    /** What the main switch of HyperGO would become; `null` when it stays. It stops everything, so it is never just one of the others. */
    val moduleEnabled: Boolean? = null,
    val withModuleEnabled: Boolean = false,
    /** Only for a backup: what was chosen for the Alive wallpapers. */
    val alive: Map<String, Any> = emptyMap(),
    val withAlive: Boolean = false,
    val isBackup: Boolean = false,
    /** The preset that these settings are, if they are not from somebody else. */
    val preset: HyperGoPreset? = null,
    /** The same for what is from before this change. */
    val bigChange: BigChange? = null,
    /** What the user put together anew after [bigChange], and would lose. */
    val changedSince: Set<SettingEntry> = emptySet()
) {
    @get:StringRes
    val titleRes: Int get() = when {
        bigChange != null -> R.string.before_big_change
        preset != null -> R.string.recommended_presets
        else -> R.string.page_import_settings
    }

    fun lightRoom(storedCount: Int): Int = (CustomLight.MAX_COUNT - storedCount).coerceAtLeast(0)

    val selectedOthers: BackupContent? get() = backup?.takeIf { withOthers }
    val selectedAlive: Map<String, Any> get() = if (withAlive) alive else emptyMap()
    val selectedModuleEnabled: Boolean? get() = moduleEnabled?.takeIf { withModuleEnabled }
    val count: Int get() = selected.size + selectedLights.size + selectedWallpapers.size + listOfNotNull(selectedOthers, selectedModuleEnabled, selectedAlive.ifEmpty { null }).size
    val availableCount: Int get() = changes.size + lights.size + wallpapers.size + listOfNotNull(backup, moduleEnabled, alive.ifEmpty { null }).size

    /** As what this is kept to go back to, when [kept] is there already; `null` to leave that one alone. */
    fun keptAs(kept: BigChange?): BigChange.Kind? = when {
        bigChange != null -> null
        preset != null -> BigChange.Kind.PRESET
        // Lights and wallpapers only join those that are here.
        kept != null && selected.size <= FEW_SETTINGS && selectedOthers == null && selectedModuleEnabled == null && selectedAlive.isEmpty() -> null
        else -> BigChange.Kind.IMPORT
    }

    /** What the user had like that before is not asked about again. */
    val risks: List<RiskySetting> get() = if (bigChange != null) emptyList() else selected.mapNotNull { Sharing.riskOf(it, imported) }.distinct()

    /** Apply a positive selection against the latest state, including for a full backup. */
    fun applyTo(base: ConfigSnapshot): ConfigSnapshot =
        selected.fold(base) { acc, entry -> entry.copyInto(acc, imported) }

    val result: ConfigSnapshot get() = applyTo(current)

    private companion object {
        /** An import of no more than that is quickly put right by hand, unlike the preset or reset before it. */
        const val FEW_SETTINGS = 2
    }
}
