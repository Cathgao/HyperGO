package com.eggfine.hypergo.hook.rules.misc

import android.view.View
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * 1. Mi Remote (`com.duokan.phone.remotecontroller` 7.2.5M) ad & banner cleanup.
 */
class RemoteControllerHookStrategy : HookStrategy {
    override val id: String = "util_remote_controller_ads"
    override val targetPackage: String = "com.duokan.phone.remotecontroller"

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.utilitiesIme.remoteControllerBlockAds
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.duokan.phone.remotecontroller.operation.SHBusinessManager",
            module
        )?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "isUserClosedBanner")
                ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                ?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_closed_banner", m) { chain ->
                        if (config.moduleEnabled && config.system.utilitiesIme.remoteControllerBlockAds) {
                            true
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }

            for (jumpName in listOf("jumpBusinessTarget", "jumpMimarket", "jumpYoupin")) {
                ReflectHelper.findAllMethodsByNameOrR8(cls, jumpName).forEachIndexed { idx, m ->
                    ReflectHelper.hookSafe(module, "${id}_${jumpName}_$idx", m) { chain ->
                        if (config.moduleEnabled && config.system.utilitiesIme.remoteControllerBlockAds) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.xiaomi.mitv.phone.remotecontroller.common.activity.BaseActivity"
        )?.let { cls ->
            for (methodName in listOf("setActionMark", "initMarket")) {
                ReflectHelper.findAllMethodsByNameOrR8(cls, methodName).forEachIndexed { idx, m ->
                    ReflectHelper.hookSafe(module, "${id}_base_${methodName}_$idx", m) { chain ->
                        if (config.moduleEnabled && config.system.utilitiesIme.remoteControllerBlockAds) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        for (bannerClsName in listOf(
            "com.xiaomi.mitv.phone.remotecontroller.common.ui.BannerPagerView",
            "com.xiaomi.mitv.phone.remotecontroller.epg.ui.BannerPager"
        )) {
            ReflectHelper.loadClassOrNull(classLoader, bannerClsName)?.let { cls ->
                ReflectHelper.findConstructors(cls).forEachIndexed { idx, ctor ->
                    ReflectHelper.hookAfter(module, "${id}_banner_ctor_${cls.simpleName}_$idx", ctor) { chain, _ ->
                        if (config.moduleEnabled && config.system.utilitiesIme.remoteControllerBlockAds) {
                            (chain.thisObject as? View)?.visibility = View.GONE
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        return handles
    }
}
