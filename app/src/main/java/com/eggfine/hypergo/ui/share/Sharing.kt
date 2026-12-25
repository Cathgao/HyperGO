package com.eggfine.hypergo.ui.share

import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.BackupContent
import com.eggfine.hypergo.data.CustomLight
import com.eggfine.hypergo.hook.core.FusedIconStyle
import com.eggfine.hypergo.hook.core.MobileTypeFontStyle
import com.eggfine.hypergo.hook.core.MyDeviceConfig
import com.eggfine.hypergo.hook.core.SignalIconStyle
import com.eggfine.hypergo.hook.core.WifiIconStyle
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.RiskySetting
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.catalog.SettingEntry
import com.eggfine.hypergo.ui.share.SharedConfigCodec.changedValues

/** Which settings can be passed on, and what taking them over would change. */
object Sharing {
    /** They look after HyperGO itself on this phone. */
    private val OWN_PAGES = setOf(HyperGoSubPage.SCOPE_HOT_RELOAD, HyperGoSubPage.ADVANCED_TOOLS)

    /** What the user typed in, or what says something about the phone or its owner. */
    private val PERSONAL = setOf(
        HyperGoSubPage.HYPER_AI to R.string.super_xiaoai_custom_search_url,
        HyperGoSubPage.SHARE_SEARCH to R.string.custom_search_engine_url_template,
        HyperGoSubPage.LOCK_PRIVACY to R.string.packages_allowed_read_clipboard_in_background,
        // Another phone needs other values, and the wrong ones can bring it the wrong system update.
        HyperGoSubPage.PACKAGE_INSTALLER to R.string.custom_installer_package_name,
        HyperGoSubPage.APP_STORE to R.string.app_store_device_spoofing,
        HyperGoSubPage.UPDATER to R.string.spoof_device_codename_mod_device,
        HyperGoSubPage.UPDATER to R.string.spoof_android_version,
        HyperGoSubPage.UPDATER to R.string.spoof_hyperos_xms_version,
        HyperGoSubPage.MY_DEVICE to R.string.my_device_title_text,
        HyperGoSubPage.MY_DEVICE to R.string.my_device_version_text,
        HyperGoSubPage.MY_DEVICE to R.string.my_device_update_text,
        HyperGoSubPage.MY_DEVICE to R.string.my_device_name,
        HyperGoSubPage.MY_DEVICE to R.string.my_device_storage,
        HyperGoSubPage.MY_DEVICE to R.string.my_device_os_version,
        HyperGoSubPage.MY_DEVICE to R.string.my_device_specs_name,
        HyperGoSubPage.MY_DEVICE to R.string.my_device_processor,
        HyperGoSubPage.MY_DEVICE to R.string.my_device_rows
    )

    /** What makes up the look of a page, but has pages of its own. */
    private val RELATED = mapOf(
        HyperGoSubPage.DUAL_ROW to setOf(HyperGoSubPage.CLOCK, HyperGoSubPage.FUSED_ICON, HyperGoSubPage.LAYOUT)
    )

    fun canShare(page: HyperGoSubPage): Boolean = page !in OWN_PAGES && SettingCatalog.onPage(page).isNotEmpty()

    fun isPersonal(entry: SettingEntry): Boolean = (entry.page to entry.titleRes) in PERSONAL

    /** The risk of having [entry] as it is in [config]. */
    fun riskOf(entry: SettingEntry, config: ConfigSnapshot): RiskySetting? {
        val alone = entry.copyInto(SettingEntry.DEFAULTS, config).system
        return RiskySetting.entries.firstOrNull { it.isOn(alone) }
    }

    /** Neither risky nor personal, so it may be selected without a look at it. */
    fun isPlain(entry: SettingEntry, config: ConfigSnapshot) = !isPersonal(entry) && riskOf(entry, config) == null

    /** What can be shared of [page], or of everything. */
    fun draft(config: ConfigSnapshot, page: HyperGoSubPage?, lights: List<CustomLight>): ShareDraft {
        val pages = page?.let { RELATED[it].orEmpty() + it }
        val entries = SettingCatalog.modified(config).filter { entry ->
            entry.page !in OWN_PAGES && (pages == null || pages.any(entry::isOnPage))
        }.sortedBy { if (page != null && it.page != page) 1 else 0 }
        return ShareDraft(
            config = config,
            entries = entries,
            lights = if (page == null) lights else emptyList(),
            selected = if (page == null) emptySet() else entries.filterTo(LinkedHashSet()) { isPlain(it, config) },
            page = page
        )
    }

    fun create(draft: ShareDraft): SharedConfig {
        val config = draft.config
        val selected = draft.selected
        // Whoever left out something plain on purpose does not mean the whole page.
        val complete = draft.entries.groupBy { it.page }.filter { (_, entries) ->
            entries.any { it in selected } && entries.all { it in selected || !isPlain(it, config) }
        }.keys.filterTo(LinkedHashSet()) { page -> SettingCatalog.onPage(page).filter { it.page == page && it.isModified(config) }.all { it in draft.entries } }
        var shared = selected.fold(SettingEntry.DEFAULTS) { acc, entry -> entry.copyInto(acc, config) }
        for (page in selected.mapTo(HashSet()) { it.page }) shared = SettingCatalog.copyUnlisted(page, into = shared, from = config)
        return SharedConfig(
            name = draft.name,
            pages = complete.mapTo(LinkedHashSet()) { it.name },
            values = shared.changedValues(),
            lights = draft.lights.filter { it.id in draft.selectedLights }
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
        var start = current
        for (page in pages) for (entry in SettingCatalog.onPage(page)) {
            if (entry.page == page && isPlain(entry, current)) start = entry.restoredToDefault(start)
        }
        val imported = configOf(start.toValues() + shared.values).keepFilesOf(current)
        val changes = SettingCatalog.entries.filter { entry ->
            // A default of somebody who did not share the whole page says nothing.
            entry.page !in OWN_PAGES && entry.differs(current, imported) && (entry.page in pages || entry.isModified(imported))
        }
        return ImportDraft(
            name = shared.name,
            current = current,
            imported = imported,
            changes = changes,
            selected = changes.filterTo(LinkedHashSet()) { isPlain(it, imported) },
            lights = shared.lights,
            selectedLights = shared.lights.mapTo(HashSet()) { it.id },
            unknownCount = shared.unknownCount,
            unlistedPages = pages + shared.values.pagesOfUnlisted()
        )
    }

    /** What restoring [backup] would change in [current]. [values] is everything that is stored now. */
    fun preview(backup: BackupContent, current: ConfigSnapshot): ImportDraft {
        val own = current.toValues()
        val imported = configOf(own + backup.values.filterKeys { it in own }).keepFilesOf(current)
        val changes = SettingCatalog.entries.filter { it.differs(current, imported) }
        return ImportDraft(
            current = current,
            imported = imported,
            changes = changes,
            selected = changes.toCollection(LinkedHashSet()),
            backup = BackupContent(backup.values.filterKeys { it !in own }, backup.exportedAt),
            withOthers = true
        )
    }

    private fun Map<String, Any>.pagesOfUnlisted(): Set<HyperGoSubPage> {
        val shared = configOf(this)
        return SettingCatalog.PAGES_WITH_UNLISTED.filterTo(HashSet()) { page ->
            SettingCatalog.copyUnlisted(page, into = SettingEntry.DEFAULTS, from = shared) != SettingEntry.DEFAULTS
        }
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
    /** The page they were opened from; `null` to choose from everything. */
    val page: HyperGoSubPage? = null,
    val name: String = ""
) {
    val count: Int get() = selected.size + selectedLights.size

    /** Only what is selected, everything else at its default. */
    val shown: ConfigSnapshot get() = selected.fold(SettingEntry.DEFAULTS) { acc, entry -> entry.copyInto(acc, config) }
        .let { start -> selected.mapTo(HashSet()) { it.page }.fold(start) { acc, page -> SettingCatalog.copyUnlisted(page, acc, config) } }
}

/** Settings of somebody else, or a backup, before they are taken over. */
data class ImportDraft(
    val name: String = "",
    val current: ConfigSnapshot,
    val imported: ConfigSnapshot,
    val changes: List<SettingEntry>,
    val selected: Set<SettingEntry>,
    val lights: List<CustomLight> = emptyList(),
    val selectedLights: Set<String> = emptySet(),
    val unknownCount: Int = 0,
    val unlistedPages: Set<HyperGoSubPage> = emptySet(),
    /** Only for a backup: what is not a setting of a page, like the appearance of HyperGO. */
    val backup: BackupContent? = null,
    val withOthers: Boolean = false
) {
    val count: Int get() = selected.size + selectedLights.size

    val risks: List<RiskySetting> get() = selected.mapNotNull { Sharing.riskOf(it, imported) }.distinct()

    /** [current] with what is selected. */
    val result: ConfigSnapshot
        get() = if (backup != null) {
            changes.filterNot { it in selected }.fold(imported) { acc, entry -> entry.copyInto(acc, current) }
        } else {
            val taken = selected.fold(current) { acc, entry -> entry.copyInto(acc, imported) }
            unlistedPages.filter { page -> changes.none { it.page == page } || selected.any { it.page == page } }
                .fold(taken) { acc, page -> SettingCatalog.copyUnlisted(page, into = acc, from = imported) }
        }
}
