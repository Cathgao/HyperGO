package com.eggfine.hypergo.hook.core

import android.content.SharedPreferences

enum class WindowScene { SHARE, LINK, TEXT, SETTINGS, NOTIFICATION, OTHER, ANY }
enum class WindowChoice { LIGHT, FREE, SYSTEM }

/** Empty package fields match any app. Scene-specific rules win over equally specific app pairs. */
data class WindowRule(
    val source: String,
    val target: String,
    val scene: WindowScene,
    val choice: WindowChoice
) {
    fun sameRoute(other: WindowRule) = source == other.source && target == other.target && scene == other.scene

    fun rank(from: String, to: String, kind: WindowScene): Int {
        if (source.isNotEmpty() && source != from || target.isNotEmpty() && target != to ||
            scene != WindowScene.ANY && scene != kind
        ) return -1
        return (if (source.isNotEmpty()) 2 else 0) + (if (target.isNotEmpty()) 2 else 0) +
            (if (scene == kind) 1 else 0)
    }

    fun encode() = listOf(source, target, scene.name, choice.name).joinToString("|")

    companion object {
        private val pkg = Regex("[a-zA-Z0-9_.]{1,255}")
        fun decode(line: String): WindowRule? {
            val fields = line.split('|')
            if (fields.size != 4 || fields.take(2).any { it.isNotEmpty() && !pkg.matches(it) }) return null
            val scene = WindowScene.entries.find { it.name == fields[2] } ?: return null
            val choice = WindowChoice.entries.find { it.name == fields[3] } ?: return null
            if (fields[0].isEmpty() && fields[1].isEmpty() && scene in listOf(WindowScene.ANY, WindowScene.OTHER)) return null
            return WindowRule(fields[0], fields[1], scene, choice)
        }
    }
}

data class FlymeConfig(
    val corners: Boolean = false,
    val cornerSide: Int = 0,
    val cornerSize: Int = 44,
    val cornerDistance: Int = 50,
    val leftApps: String = "",
    val rightApps: String = "",
    val index: Boolean = false,
    val indexSide: Int = 0,
    val edgeWidth: Int = 17,
    val favorites: String = "",
    val rightFavorites: String = "",
    val holdForWindow: Boolean = true,
    val hover: Boolean = false,
    val drop: Int = 40,
    val returnOnTap: Boolean = true,
    val light: Boolean = false,
    val scenes: Set<WindowScene> = DEFAULT_SCENES,
    val rules: List<WindowRule> = emptyList(),
    /** Every small window is used like one of Flyme, whoever has opened it. The next two belong to it. */
    val windowLogic: Boolean = false,
    val dismissOutside: Boolean = true,
    val windowTools: Boolean = true,
    /** New small windows get the size, place and corners of Flyme. */
    val windowLook: Boolean = false,
    /** Only for windows that we open. See [openScale]. */
    val windowScale: Int = 0,
    val iconSize: Int = 44,
    val indexIconSize: Int = 50,
    val dim: Int = 0,
    val accent: Int = 0x1F7FFB,
    val backdrop: Int = 0,
    val roundness: Int = 100,
    val duration: Int = 600,
    val speed: Int = 100,
    val haptics: Boolean = true,
    /** Whether ringtones that are not from Flyme get its rhythm. */
    val ringOthers: Boolean = false
) {
    val panels get() = corners || index
    val any get() = panels || hover || light || windowLogic || windowLook

    /** In percent, 0 for the usual size. The look of Flyme has a size of its own. */
    val openScale get() = if (windowLook) 0 else windowScale
    fun timing(ms: Int) = (ms * 100L / speed.coerceIn(50, 200)).coerceAtLeast(1L)

    fun choose(from: String, to: String, scene: WindowScene): WindowChoice {
        if (!light || to.isBlank() || to == from || to in EXCLUDED || scene == WindowScene.ANY) return WindowChoice.SYSTEM
        var best = -1
        var result = if (scene in scenes && scene in DEFAULT_SCENES) WindowChoice.LIGHT else WindowChoice.SYSTEM
        for (rule in rules) {
            val rank = rule.rank(from, to, scene)
            if (rank >= 0 && rank >= best) {
                best = rank
                result = rule.choice
            }
        }
        return result
    }

    fun apps(right: Boolean) = packages(if (right && rightApps.isNotBlank()) rightApps else leftApps)
    fun pinned(right: Boolean) = if (right && rightFavorites.isNotBlank()) rightFavorites else favorites

    internal fun stored(store: SettingStore) = copy(
        corners = store.switch("fly_corners", corners),
        cornerSide = store.number("fly_corner_side", cornerSide, 0..2),
        cornerSize = store.number("fly_corner_size", cornerSize, 24..84),
        cornerDistance = store.number("fly_corner_distance", cornerDistance, 24..96),
        leftApps = store.text("fly_left", leftApps) { packages(it).joinToString(",") },
        rightApps = store.text("fly_right", rightApps) { packages(it).joinToString(",") },
        index = store.switch("fly_index", index),
        indexSide = store.number("fly_index_side", indexSide, 0..2),
        edgeWidth = store.number("fly_index_width", edgeWidth, 8..36),
        favorites = store.text("fly_favorites", favorites) { packages(it).joinToString(",") },
        rightFavorites = store.text("fly_pinned_right", rightFavorites) { packages(it).joinToString(",") },
        holdForWindow = store.switch("fly_index_hold", holdForWindow),
        hover = store.switch("fly_hover", hover),
        drop = store.number("fly_drop", drop, 25..60),
        returnOnTap = store.switch("fly_restore", returnOnTap),
        light = store.switch("fly_light", light),
        scenes = store.text("fly_scenes", scenes, { it.joinToString(",") { scene -> scene.name } }) { text ->
            text.split(',').let { saved -> DEFAULT_SCENES.filterTo(linkedSetOf()) { it.name in saved } }
        },
        rules = store.text("fly_rules", rules, { it.joinToString("\n", transform = WindowRule::encode) }) {
            it.lineSequence().take(MAX_RULES).mapNotNull(WindowRule::decode).toList()
        },
        windowLogic = store.switch("fly_window_logic", windowLogic),
        windowLook = store.switch("fly_window_look", windowLook),
        dismissOutside = store.switch("fly_outside", dismissOutside),
        windowTools = store.switch("fly_tools", windowTools),
        windowScale = store.numberOrZero("fly_scale", windowScale, 42..86),
        iconSize = store.number("fly_icon", iconSize, 32..56),
        indexIconSize = store.number("fly_index_icon", indexIconSize, 32..60),
        dim = store.number("fly_dim", dim, 0..100),
        accent = store.number("fly_more_color", accent) { it and 0xFFFFFF },
        backdrop = store.number("fly_backdrop", backdrop) { it and 0xFFFFFF },
        roundness = store.number("fly_round", roundness, 0..100),
        duration = store.number("fly_duration", duration, 120..950),
        speed = store.number("fly_speed", speed, 50..200),
        haptics = store.switch("fly_haptics", haptics),
        ringOthers = store.switch("fly_ring_others", ringOthers)
    )

    companion object {
        const val MAX_APPS = 6
        const val MAX_RULES = 64
        val DEFAULT_SCENES = setOf(WindowScene.SHARE, WindowScene.LINK, WindowScene.TEXT, WindowScene.SETTINGS, WindowScene.NOTIFICATION)
        private val EXCLUDED = setOf("android", "com.android.systemui", "com.miui.home", "com.android.intentresolver",
            "com.android.permissioncontroller", "com.google.android.permissioncontroller", "com.miui.packageinstaller",
            "com.android.packageinstaller", "com.miui.securitycenter", "com.android.incallui", "com.android.phone")

        fun packages(csv: String) = csvList(csv).distinct().take(MAX_APPS)
    }
}
