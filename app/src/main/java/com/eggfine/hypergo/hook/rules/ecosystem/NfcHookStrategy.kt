package com.eggfine.hypergo.hook.rules.ecosystem

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

private const val PKG_NFC = "com.android.nfc"

/**
 * NFC Service (`com.android.nfc`) strategy for pure HyperOS 4 (`XMNfcNci.apk`, Android 17):
 * 1. Screen-off / lockscreen NFC tag detection (`shareSearchNfc.nfcScreenOffDetect`):
 *    - `com.android.nfc.ScreenStateHelper.checkScreenState(Z)I` -> `8` (`SCREEN_STATE_ON_UNLOCKED`)
 *    - `com.android.nfc.ScreenStateHelper.checkScreenStateProvisionMode()I` -> `8`
 *    - `com.android.nfc.NfcService.applyScreenState(I)V` -> coerce to `8`
 *    - `com.android.nfc.NfcService.isScreenUnLocked()Z` -> `true`
 *    - `com.android.nfc.NfcInjector.isDeviceLocked()Z` -> `false`
 * 2. Mute NFC tap sounds (`shareSearchNfc.nfcDisableTapSound`):
 *    - `com.android.nfc.NfcService.playSound(I)V` -> early return
 */
class NfcHookStrategy : HookStrategy {
    override val id: String = "ecosystem_nfc"
    override val targetPackage: String = PKG_NFC
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        if (!config.moduleEnabled) return false
        val ssn = config.system.shareSearchNfc
        return ssn.nfcScreenOffDetect || ssn.nfcDisableTapSound
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val ssn = config.system.shareSearchNfc

        if (ssn.nfcScreenOffDetect) {
            ReflectHelper.loadClassOrNull(classLoader, "com.android.nfc.ScreenStateHelper", module)?.let { cls ->
                ReflectHelper.findMethodExactOrR8(
                    cls,
                    "checkScreenState",
                    Boolean::class.javaPrimitiveType!!
                )?.takeIf { it.returnType == Int::class.javaPrimitiveType }?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_check_screen_state", m) { chain ->
                        if (config.moduleEnabled && config.system.shareSearchNfc.nfcScreenOffDetect) {
                            SCREEN_STATE_ON_UNLOCKED
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }

                ReflectHelper.findMethodExactOrR8(cls, "checkScreenStateProvisionMode")
                    ?.takeIf { it.returnType == Int::class.javaPrimitiveType }
                    ?.let { m ->
                        ReflectHelper.hookSafe(module, "${id}_check_screen_state_prov", m) { chain ->
                            if (config.moduleEnabled && config.system.shareSearchNfc.nfcScreenOffDetect) {
                                SCREEN_STATE_ON_UNLOCKED
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }

            ReflectHelper.loadClassOrNull(classLoader, "com.android.nfc.NfcService", module)?.let { svcCls ->
                ReflectHelper.findMethodExactOrR8(
                    svcCls,
                    "applyScreenState",
                    Int::class.javaPrimitiveType!!
                )?.takeIf { it.returnType == Void.TYPE }?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_apply_screen_state", m) { chain ->
                        if (config.moduleEnabled && config.system.shareSearchNfc.nfcScreenOffDetect) {
                            chain.proceed(arrayOf(SCREEN_STATE_ON_UNLOCKED))
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }

                // Exact HyperOS 4 XMNfcNci spelling: `isScreenUnLocked` (capital L)
                ReflectHelper.findMethodExactOrR8(svcCls, "isScreenUnLocked")
                    ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                    ?.let { m ->
                        ReflectHelper.hookSafe(module, "${id}_is_screen_unlocked", m) { chain ->
                            if (config.moduleEnabled && config.system.shareSearchNfc.nfcScreenOffDetect) {
                                true
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }

            ReflectHelper.loadClassOrNull(classLoader, "com.android.nfc.NfcInjector")?.let { injCls ->
                ReflectHelper.findMethodExactOrR8(injCls, "isDeviceLocked")
                    ?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }
                    ?.let { m ->
                        ReflectHelper.hookSafe(module, "${id}_injector_device_locked", m) { chain ->
                            if (config.moduleEnabled && config.system.shareSearchNfc.nfcScreenOffDetect) {
                                false
                            } else {
                                chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }
        }

        if (ssn.nfcDisableTapSound) {
            ReflectHelper.loadClassOrNull(classLoader, "com.android.nfc.NfcService", module)?.let { svcCls ->
                ReflectHelper.findMethodExactOrR8(
                    svcCls,
                    "playSound",
                    Int::class.javaPrimitiveType!!
                )?.takeIf { it.returnType == Void.TYPE }?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_disable_tap_sound", m) { chain ->
                        if (config.moduleEnabled && config.system.shareSearchNfc.nfcDisableTapSound) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        return handles
    }

    private companion object {
        const val SCREEN_STATE_ON_UNLOCKED = 8
    }
}
