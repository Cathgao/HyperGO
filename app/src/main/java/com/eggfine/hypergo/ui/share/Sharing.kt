package com.eggfine.hypergo.ui.share

import com.eggfine.hypergo.R
import com.eggfine.hypergo.alive.AliveDesign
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
        HyperGoSubPage.SHARE_SEARCH to R.string.rename_app_icons,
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

    fun isPersonal(entry: SettingEntry): Boolean =
        entry === SettingCatalog.savedLooksEntry || (entry.page to entry.titleRes) in PERSONAL

    /** The risk of having [entry] as it is in [config]. */
    fun riskOf(entry: SettingEntry, config: ConfigSnapshot): RiskySetting? {
        val alone = entry.copyInto(SettingEntry.DEFAULTS, config).system
        return RiskySetting.entries.firstOrNull { it.isOn(alone) }
    }

    /** Neither risky nor personal, so it may be selected without a look at it. */
    fun isPlain(entry: SettingEntry, config: ConfigSnapshot) = !isPersonal(entry) && riskOf(entry, config) == null

    /** What can be shared of [page], or of everything. */
    fun draft(config: ConfigSnapshot, page: HyperGoSubPage?, lights: List<CustomLight>, wallpapers: List<AliveDesign> = emptyList()): ShareDraft {
        val pages = page?.let { RELATED[it].orEmpty() + it }
        val entries = SettingCatalog.shareEntries.filter { entry ->
            entry.page !in OWN_PAGES && (pages == null || pages.any(entry::isOnPage)) && entry.isModified(config)
        }.sortedBy { if (page != null && it.page != page) 1 else 0 }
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

    fun create(draft: ShareDraft): SharedConfig {
        val config = draft.config
        val selected = draft.selected
        // Selecting individual rows must never turn into a request to reset the recipient's
        // other preferences, even if the sender has only changed one setting on this page.
        val complete = draft.wholePages.filter { page ->
            selected.any { it.page == page } && SettingCatalog.shareEntries.none {
                it.page == page && it !in selected && it.isModified(config) && isPlain(it, config)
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
            entry.page !in OWN_PAGES && entry.differs(current, source) &&
                (entry.isModified(source) || entry.page in pages && isPlain(entry, current))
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
        val imported = configOf(own + backup.values.filterKeys { it in own }).keepFilesOf(current)
        val changes = SettingCatalog.backupEntries.filter { it.differs(current, imported) }
        val others = backup.values.filter { (key, value) -> key !in own && local[key] != value }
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
            alive = if (aliveDiffers) backup.alive else emptyMap(),
            withAlive = aliveDiffers,
            skippedCount = backup.skipped
        )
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

/** Settings of somebody else, or a backup, before they are taken over. */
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
    /** Only for a backup: what was chosen for the Alive wallpapers. */
    val alive: Map<String, Any> = emptyMap(),
    val withAlive: Boolean = false,
    val isBackup: Boolean = false
) {
    fun lightRoom(storedCount: Int): Int = (CustomLight.MAX_COUNT - storedCount).coerceAtLeast(0)

    val selectedOthers: BackupContent? get() = backup?.takeIf { withOthers }
    val selectedAlive: Map<String, Any> get() = if (withAlive) alive else emptyMap()
    val count: Int get() = selected.size + selectedLights.size + selectedWallpapers.size + (if (selectedOthers != null) 1 else 0) + if (selectedAlive.isNotEmpty()) 1 else 0
    val availableCount: Int get() = changes.size + lights.size + wallpapers.size + (if (backup != null) 1 else 0) + if (alive.isNotEmpty()) 1 else 0

    val risks: List<RiskySetting> get() = selected.mapNotNull { Sharing.riskOf(it, imported) }.distinct()

    /** Apply a positive selection against the latest state, including for a full backup. */
    fun applyTo(base: ConfigSnapshot): ConfigSnapshot =
        selected.fold(base) { acc, entry -> entry.copyInto(acc, imported) }

    val result: ConfigSnapshot get() = applyTo(current)
}
