package com.eggfine.hypergo.ui.share

import com.eggfine.hypergo.data.BackupAndRestoreHelper
import com.eggfine.hypergo.data.ReportSettings
import com.eggfine.hypergo.ui.catalog.SettingCatalog

/** The names of themes and effects. */
private val CHOICE = Regex("[A-Z_]*")

/** What a report may have of the settings in [stored]: people attach it to public issues. */
internal fun reportSettings(stored: Map<String, Any?>): ReportSettings {
    val config = configOf(stored.mapNotNull { (key, value) -> value?.let { key to it } }.toMap())
    val own = config.toValues()
    val personal = LinkedHashMap<String, Int>()
    for (entry in SettingCatalog.backupEntries) {
        val count = entry.personalCount(config)
        if (count == 0) continue
        val others = entry.restoredToDefault(config).toValues()
        for ((key, value) in own) if (others[key] != value) personal[key] = count
    }
    val values = LinkedHashMap<String, Any?>()
    for ((key, value) in stored) {
        if (BackupAndRestoreHelper.isInternal(key) || key in personal) continue
        when {
            // As HyperGO reads it, for parts that it does not understand may be anything.
            value is String && own[key] is String -> values[key] = own[key]
            value !is String || CHOICE.matches(value) -> values[key] = value
            // The lights with their names, and what older versions have left behind.
            else -> personal[key] = 1
        }
    }
    return ReportSettings(values, personal)
}
