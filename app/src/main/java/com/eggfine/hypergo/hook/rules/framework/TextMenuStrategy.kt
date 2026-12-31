package com.eggfine.hypergo.hook.rules.framework

import android.content.Intent
import android.content.pm.ResolveInfo
import android.os.Binder
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.packageList
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/** Whether an app asks who has an entry in the menu on selected text. Tapping one names its app, and that is never touched. */
internal fun asksForTextMenu(action: String?, component: Any?, packageName: String?, selector: Any?): Boolean =
    action == Intent.ACTION_PROCESS_TEXT && component == null && packageName == null && selector == null

/** Without those of the [hidden] packages; an app keeps [isOwn] entries of its own. The same list if nothing has to go. */
internal fun <T> withoutHidden(entries: List<T>, hidden: Set<String>, packageOf: (T) -> String?, isOwn: (T) -> Boolean): List<T> {
    fun stays(entry: T) = packageOf(entry) !in hidden || isOwn(entry)
    return if (entries.all(::stays)) entries else entries.filter(::stays)
}

/**
 * Hides apps from the menu that appears on selected text.
 *
 * Text fields (`Editor$ProcessTextIntentActionsHandler`), Compose and web pages all build it from the same question to
 * `IPackageManagerBase.queryIntentActivities(Intent, String, long, int)`, so it is answered there without them. Only apps
 * get here: the system itself finds what to open through `Computer`, so links and "open with" stay as they are.
 * Entries of the text classifier, such as the one to call a number, come from elsewhere and are not affected.
 */
class TextMenuStrategy : HookStrategy {
    override val id: String = "text_menu_hidden_apps"
    override val targetPackage: String = "system"
    override val isSystemServer: Boolean = true

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val service = ReflectHelper.loadClassOrNull(classLoader, "com.android.server.pm.IPackageManagerBase", module)
            ?: return emptyList()
        val query = ReflectHelper.findMethodExactOrR8(
            service, "queryIntentActivities", Intent::class.java, String::class.java, Long::class.javaPrimitiveType!!, Int::class.javaPrimitiveType!!
        )
        val newSlice = query?.returnType?.constructors?.singleOrNull { it.parameterTypes.contentEquals(arrayOf(List::class.java)) }
        if (newSlice == null) {
            HookLogger.warn(module, "method_missing", "id=$id method=queryIntentActivities")
            return emptyList()
        }
        return listOfNotNull(ReflectHelper.hookSafe(module, id, query) { chain ->
            // Everything any app looks up passes here, so the rest is for the few that ask for this menu.
            val intent = chain.getArg(0) as? Intent
            if (intent?.action != Intent.ACTION_PROCESS_TEXT || !config.moduleEnabled) return@hookSafe chain.proceed()
            val hidden = config.system.shareSearchNfc.textMenuHiddenPackages
            if (hidden.isBlank() || !asksForTextMenu(intent.action, intent.component, intent.`package`, intent.selector)) {
                return@hookSafe chain.proceed()
            }
            val caller = Binder.getCallingUid()
            val answer = chain.proceed()
            @Suppress("UNCHECKED_CAST")
            val entries = ReflectHelper.invokeMethod(answer, "getList") as? List<ResolveInfo> ?: return@hookSafe answer
            val kept = withoutHidden(
                entries, packageList(hidden).toHashSet(), { it.activityInfo?.packageName }, { it.activityInfo?.applicationInfo?.uid == caller }
            )
            if (kept === entries) answer else newSlice.newInstance(kept)
        })
    }
}
