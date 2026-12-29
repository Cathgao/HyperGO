package com.eggfine.hypergo.hook.rules.subscreen

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

internal fun installMamlMusicUnlockHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    strategyId: String,
    handles: MutableList<XposedInterface.HookHandle>
) {
    val musicCtrlCls = ReflectHelper.loadClassOrNull(
        classLoader,
        "com.miui.maml.elements.MusicController"
    ) ?: return

    ReflectHelper.findMethodExactOrR8(musicCtrlCls, "getMusicPackageList")?.let { m ->
        ReflectHelper.hookSafe(module, "${strategyId}_maml_music_pkg_list", m) { chain ->
            if (config.moduleEnabled && config.system.subScreen.enableLiveBoardAndLyric) {
                emptyList<String>()
            } else {
                chain.proceed()
            }
        }?.let { handles.add(it) }
    }

    ReflectHelper.findMethodExactOrR8(musicCtrlCls, "addMusicPackageList", List::class.java)?.let { m ->
        ReflectHelper.hookSafe(module, "${strategyId}_maml_add_music_pkg_list", m) { chain ->
            if (config.moduleEnabled && config.system.subScreen.enableLiveBoardAndLyric) {
                ReflectHelper.invokeStaticMethod(musicCtrlCls, "clearMusicPackageList")
                null
            } else {
                chain.proceed()
            }
        }?.let { handles.add(it) }
    }
}
