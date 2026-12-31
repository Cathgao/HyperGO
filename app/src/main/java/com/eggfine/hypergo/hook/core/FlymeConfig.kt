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

    fun writeTo(e: SharedPreferences.Editor) {
        e.putBoolean("fly_corners", corners)
        e.putInt("fly_corner_side", cornerSide)
        e.putInt("fly_corner_size", cornerSize)
        e.putInt("fly_corner_distance", cornerDistance)
        e.putString("fly_left", leftApps)
        e.putString("fly_right", rightApps)
        e.putBoolean("fly_index", index)
        e.putInt("fly_index_side", indexSide)
        e.putInt("fly_index_width", edgeWidth)
        e.putString("fly_favorites", favorites)
        e.putString("fly_pinned_right", rightFavorites)
        e.putBoolean("fly_index_hold", holdForWindow)
        e.putBoolean("fly_hover", hover)
        e.putInt("fly_drop", drop)
        e.putBoolean("fly_restore", returnOnTap)
        e.putBoolean("fly_light", light)
        e.putString("fly_scenes", scenes.joinToString(",") { it.name })
        e.putString("fly_rules", rules.joinToString("\n") { it.encode() })
        e.putBoolean("fly_window_logic", windowLogic)
        e.putBoolean("fly_window_look", windowLook)
        e.putBoolean("fly_outside", dismissOutside)
        e.putBoolean("fly_tools", windowTools)
        e.putInt("fly_scale", windowScale)
        e.putInt("fly_icon", iconSize)
        e.putInt("fly_index_icon", indexIconSize)
        e.putInt("fly_dim", dim)
        e.putInt("fly_more_color", accent)
        e.putInt("fly_backdrop", backdrop)
        e.putInt("fly_round", roundness)
        e.putInt("fly_duration", duration)
        e.putInt("fly_speed", speed)
        e.putBoolean("fly_haptics", haptics)
        e.putBoolean("fly_ring_others", ringOthers)
    }

    companion object {
        const val MAX_APPS = 6
        const val MAX_RULES = 64
        val DEFAULT_SCENES = setOf(WindowScene.SHARE, WindowScene.LINK, WindowScene.TEXT, WindowScene.SETTINGS, WindowScene.NOTIFICATION)
        private val EXCLUDED = setOf("android", "com.android.systemui", "com.miui.home", "com.android.intentresolver",
            "com.android.permissioncontroller", "com.google.android.permissioncontroller", "com.miui.packageinstaller",
            "com.android.packageinstaller", "com.miui.securitycenter", "com.android.incallui", "com.android.phone")

        fun packages(csv: String) = csvList(csv).distinct().take(MAX_APPS)
        fun fromPreferences(sp: SharedPreferences): FlymeConfig {
            fun apps(key: String) = packages(sp.getString(key, "").orEmpty()).joinToString(",")
            val saved = sp.getString("fly_scenes", null)?.split(',')
            return FlymeConfig(
                corners = sp.getBoolean("fly_corners", false),
                cornerSide = sp.getInt("fly_corner_side", 0).coerceIn(0, 2),
                cornerSize = sp.getInt("fly_corner_size", 44).coerceIn(24, 84),
                cornerDistance = sp.getInt("fly_corner_distance", 50).coerceIn(24, 96),
                leftApps = apps("fly_left"), rightApps = apps("fly_right"),
                index = sp.getBoolean("fly_index", false),
                indexSide = sp.getInt("fly_index_side", 0).coerceIn(0, 2),
                edgeWidth = sp.getInt("fly_index_width", 17).coerceIn(8, 36),
                favorites = apps("fly_favorites"),
                rightFavorites = apps("fly_pinned_right"),
                holdForWindow = sp.getBoolean("fly_index_hold", true),
                hover = sp.getBoolean("fly_hover", false),
                drop = sp.getInt("fly_drop", 40).coerceIn(25, 60),
                returnOnTap = sp.getBoolean("fly_restore", true),
                light = sp.getBoolean("fly_light", false),
                scenes = if (saved == null) DEFAULT_SCENES else DEFAULT_SCENES.filterTo(linkedSetOf()) { it.name in saved },
                rules = sp.getString("fly_rules", null).orEmpty().lineSequence()
                    .take(MAX_RULES).mapNotNull(WindowRule::decode).toList(),
                windowLogic = sp.getBoolean("fly_window_logic", false),
                windowLook = sp.getBoolean("fly_window_look", false),
                dismissOutside = sp.getBoolean("fly_outside", true),
                windowTools = sp.getBoolean("fly_tools", true),
                windowScale = sp.getInt("fly_scale", 0).let { if (it <= 0) 0 else it.coerceIn(42, 86) },
                iconSize = sp.getInt("fly_icon", 44).coerceIn(32, 56),
                indexIconSize = sp.getInt("fly_index_icon", 50).coerceIn(32, 60),
                dim = sp.getInt("fly_dim", 0).coerceIn(0, 100),
                accent = sp.getInt("fly_more_color", 0x1F7FFB) and 0xFFFFFF,
                backdrop = sp.getInt("fly_backdrop", 0) and 0xFFFFFF,
                roundness = sp.getInt("fly_round", 100).coerceIn(0, 100),
                duration = sp.getInt("fly_duration", 600).coerceIn(120, 950),
                speed = sp.getInt("fly_speed", 100).coerceIn(50, 200),
                haptics = sp.getBoolean("fly_haptics", true),
                ringOthers = sp.getBoolean("fly_ring_others", false)
            )
        }
    }
}
