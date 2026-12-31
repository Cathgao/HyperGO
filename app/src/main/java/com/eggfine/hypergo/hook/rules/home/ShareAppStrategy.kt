package com.eggfine.hypergo.hook.rules.home

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.Binder
import android.os.ParcelFileDescriptor
import android.os.UserHandle
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.AppShareContract
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.HookStrings
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.io.ByteArrayOutputStream

/** What the launcher sorts the shortcuts of an app by: those from the manifest come first, then by rank. */
internal data class MenuRow(val isManifest: Boolean, val rank: Int)

/** The new [row] goes behind the one at [after] in the list of the system, or alone into an empty one with -1. */
internal data class MenuPlace(val after: Int, val row: MenuRow)

/**
 * Last, but never further down than the fourth: the menu has room for only a few, and an app with many shortcuts would
 * push the new one out of it.
 */
internal fun placeInMenu(rows: List<MenuRow>): MenuPlace {
    val order = rows.indices.sortedWith(compareBy({ !rows[it].isManifest }, { rows[it].rank }))
    val after = order.getOrNull(minOf(order.size, ROWS_BEFORE) - 1) ?: return MenuPlace(-1, MenuRow(false, 0))
    val row = rows[after]
    return MenuPlace(after, if (order.size > ROWS_BEFORE) row else row.copy(rank = row.rank + 1))
}

/**
 * Whether the launcher asks for what it shows in the menu of an icon. It also looks up the shortcuts that were put on
 * the home screen, by their ids or with only the flag for pinned ones, and has to get the plain answer then.
 */
internal fun isMenuQuery(packageName: String?, ids: List<*>?, flags: Int): Boolean =
    !packageName.isNullOrEmpty() && ids.isNullOrEmpty() &&
        flags and (MATCH_DYNAMIC or MATCH_MANIFEST) != 0 && flags and KEY_FIELDS_ONLY == 0

/** The files of an app, or none for one that belongs to the system: it would not install anywhere else. */
internal fun filesToShare(info: ApplicationInfo): List<String> {
    val isOfSystem = info.flags and ApplicationInfo.FLAG_SYSTEM != 0 && info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP == 0
    val base = info.sourceDir?.takeIf { it.endsWith(".apk") } ?: return emptyList()
    return if (isOfSystem) emptyList() else listOf(base) + info.splitSourceDirs.orEmpty()
}

private const val ROWS_BEFORE = 3
private const val MATCH_DYNAMIC = 1
private const val MATCH_MANIFEST = 1 shl 3
private const val KEY_FIELDS_ONLY = 1 shl 2

/**
 * Adds a row for its own package to the menu of an app icon.
 *
 * The launcher of HyperOS 4 has no Java code. It asks `LauncherAppsService` for the shortcuts of an app like any other launcher
 * does, so the row is one more shortcut in that answer, and the system never stores it. The launcher then asks for the icon by
 * its id and starts it by its id, and both are answered here. `com.android.server.pm.LauncherAppsService$LauncherAppsImpl`
 * is the same in 4.0.6 and 4.0.10.
 *
 * The icon may come through a pipe: `libapp_launcher.so` tries `lseek` only to guess the size, then calls `read` until the end.
 */
class ShareAppStrategy : HookStrategy {
    override val id = "share_app_from_launcher"
    override val targetPackage = "system"
    override val isSystemServer = true

    // Always there, so that the switch needs no reboot.
    override fun isEnabled(config: HookConfigStore) = config.moduleEnabled

    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore): List<XposedInterface.HookHandle> {
        val service = ReflectHelper.loadClassOrNull(classLoader, SERVICE, module) ?: return emptyList()
        fun hook(name: String, count: Int, action: (XposedInterface.Chain) -> Any?): XposedInterface.HookHandle? {
            val method = ReflectHelper.findMethodByNameOrR8(service, name, count)
            if (method == null) HookLogger.warn(module, "method_missing", "id=$id method=$name")
            return method?.let { ReflectHelper.hookSafe(module, "${id}_$name", it, onIntercept = action) }
        }

        fun isOn(caller: Any?) = config.moduleEnabled && config.system.shareSearchNfc.shareAppFromLauncher && caller == LAUNCHER

        // The original runs first every time: it also checks who is calling.
        val start = hook("startShortcut", 8) { chain ->
            val isStarted = chain.proceed()
            if (chain.getArg(4) != SHORTCUT || !isOn(chain.getArg(1))) return@hook isStarted
            val packageName = chain.getArg(2) as? String ?: return@hook isStarted
            startSharing(module, contextOf(chain), packageName, chain.getArg(7) as Int)
        } ?: return emptyList()
        val icon = hook("getShortcutIconFd", 4) { chain ->
            chain.proceed() ?: if (chain.getArg(2) == SHORTCUT && isOn(chain.getArg(0))) icon(module) else null
        }
        val list = hook("getShortcuts", 3) { chain ->
            val result = chain.proceed()
            if (isOn(chain.getArg(0))) withSharing(module, contextOf(chain), result, chain.getArg(1), chain.getArg(2)) ?: result else result
        }
        return listOfNotNull(start, icon, list)
    }

    private fun contextOf(chain: XposedInterface.Chain): Context =
        requireNotNull(ReflectHelper.getFieldValue<Context>(chain.thisObject, "mContext")) { "no context" }

    /** The answer with one more row, or `null` where there is none to add. */
    private fun withSharing(module: XposedModule, context: Context, result: Any?, query: Any?, user: Any?): Any? {
        val packageName = ReflectHelper.invokeMethod(query, "getPackage") as? String
        val ids = ReflectHelper.invokeMethod(query, "getShortcutIds") as? List<*>
        val flags = ReflectHelper.invokeMethod(query, "getQueryFlags") as? Int ?: return null
        if (result == null || packageName == null || !isMenuQuery(packageName, ids, flags)) return null
        val userId = ReflectHelper.invokeMethod(user, "getIdentifier") as? Int ?: return null
        val callingUser = Binder.getCallingUid() / USER_RANGE
        val shortcuts = (ReflectHelper.invokeMethod(result, "getList") as? List<*>)?.filterIsInstance<ShortcutInfo>() ?: return null
        val title = asSystem {
            if (findPackage(context, packageName, userId)?.applicationInfo?.let(::filesToShare).isNullOrEmpty()) return null
            // The second space may not have HyperGO.
            if (findPackage(context, AppShareContract.APP, callingUser) == null) return null
            HookStrings.get(module, context, R.string.share_app_item)
        }.ifEmpty { return null }

        val place = placeInMenu(shortcuts.map { MenuRow(it.isDeclaredInManifest, it.rank) })
        val activity = ReflectHelper.invokeMethod(query, "getActivity") as? ComponentName
        val shortcut = ShortcutInfo.Builder(context, SHORTCUT).setShortLabel(title).setRank(place.row.rank)
            .apply { activity?.let(::setActivity) }.build()
        val kind = if (place.row.isManifest) FLAG_MANIFEST else FLAG_DYNAMIC
        // It belongs to the app, while the builder can only make those of its own context.
        val isComplete = ReflectHelper.setFieldValue(shortcut, "mPackageName", packageName) &&
            ReflectHelper.setFieldValue(shortcut, "mUserId", userId) &&
            ReflectHelper.setFieldValue(shortcut, "mFlags", kind or FLAG_HAS_ICON_FILE or FLAG_RETURNED_BY_SERVICE)
        if (!isComplete) return null
        val rows = ArrayList(shortcuts).apply { add(place.after + 1, shortcut) }
        return result.javaClass.getConstructor(List::class.java).newInstance(rows)
    }

    private fun startSharing(module: XposedModule, context: Context, packageName: String, userId: Int): Boolean {
        val caller = UserHandle.getUserHandleForUid(Binder.getCallingUid())
        return asSystem {
            val found = findPackage(context, packageName, userId)
            val info = found?.applicationInfo
            val files = info?.let(::filesToShare).orEmpty()
            if (info == null || files.isEmpty()) return false
            val intent = Intent().setClassName(AppShareContract.APP, AppShareContract.ACTIVITY)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(AppShareContract.EXTRA_PACKAGE, packageName)
                .putExtra(AppShareContract.EXTRA_LABEL, context.packageManager.getApplicationLabel(info).toString())
                .putExtra(AppShareContract.EXTRA_VERSION, found.versionName.orEmpty())
                .putExtra(AppShareContract.EXTRA_FILES, files.toTypedArray())
            // Not with the options of the launcher: they let the icon grow into a window, and there is none here.
            runCatching { START.invoke(context, intent, caller) }
                .onFailure { HookLogger.warn(module, "share_app_start", "id=$id package=$packageName", it) }.isSuccess
        }
    }

    private fun findPackage(context: Context, packageName: String, userId: Int): PackageInfo? =
        (ReflectHelper.invokeMethod(context.packageManager, "getPackageInfoAsUser", packageName, 0, userId) as? PackageInfo)
            ?.takeIf { (it.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_INSTALLED != 0 }

    private inline fun <T> asSystem(action: () -> T): T {
        val identity = Binder.clearCallingIdentity()
        try {
            return action()
        } finally {
            Binder.restoreCallingIdentity(identity)
        }
    }

    /**
     * Through a pipe, as every app may read those of the system. Nobody reads it before this returns, so the picture has to fit into
     * the smallest one there is; the row would rather go without than hold up the system.
     */
    private fun icon(module: XposedModule): ParcelFileDescriptor? {
        if (picture.size > SMALLEST_PIPE) {
            HookLogger.warn(module, "share_app_icon_too_large", "id=$id bytes=${picture.size}")
            return null
        }
        val (read, write) = ParcelFileDescriptor.createPipe()
        ParcelFileDescriptor.AutoCloseOutputStream(write).use { it.write(picture) }
        return read
    }

    private companion object {
        const val SERVICE = "com.android.server.pm.LauncherAppsService\$LauncherAppsImpl"
        const val LAUNCHER = "com.miui.home"
        const val SHORTCUT = "hypergo_share_app"
        const val USER_RANGE = 100_000
        const val SMALLEST_PIPE = 4096

        const val FLAG_DYNAMIC = 1
        const val FLAG_HAS_ICON_FILE = 1 shl 3
        const val FLAG_MANIFEST = 1 shl 5
        const val FLAG_RETURNED_BY_SERVICE = 1 shl 10

        val START by lazy {
            Context::class.java.getMethod("startActivityAsUser", Intent::class.java, UserHandle::class.java)
        }

        /** An arrow out of a tray on a blue disc, like the icons that apps give their shortcuts, for light and dark menus alike. */
        val picture: ByteArray by lazy {
            val side = 96
            val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.scale(side / 28f, side / 28f)
            canvas.drawCircle(14f, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0x1F, 0x86, 0xE0) })
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 1.7f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            canvas.drawPath(Path().apply {
                moveTo(14f, 16.2f)
                lineTo(14f, 7f)
                moveTo(10.6f, 10.2f)
                lineTo(14f, 6.8f)
                lineTo(17.4f, 10.2f)
                moveTo(8.2f, 14.6f)
                lineTo(8.2f, 18.6f)
                quadTo(8.2f, 20.4f, 10f, 20.4f)
                lineTo(18f, 20.4f)
                quadTo(19.8f, 20.4f, 19.8f, 18.6f)
                lineTo(19.8f, 14.6f)
            }, line)
            ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        }
    }
}
