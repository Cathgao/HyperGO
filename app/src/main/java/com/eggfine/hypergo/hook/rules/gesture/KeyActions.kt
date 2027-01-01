package com.eggfine.hypergo.hook.rules.gesture

import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.hardware.input.InputManager
import android.os.Binder
import android.os.Handler
import android.os.Looper
import android.os.Parcel
import android.os.Process
import android.os.SystemClock
import android.os.UserHandle
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyCharacterMap
import android.view.KeyEvent
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.KeyAction
import com.eggfine.hypergo.hook.core.KeyShortcut
import com.eggfine.hypergo.hook.core.KeyTrigger
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SystemBridge
import com.eggfine.hypergo.hook.core.shortcut
import io.github.libxposed.api.XposedModule

/**
 * Runs a [KeyAction] in `system_server`, for the AI key there and for SystemUI, which cannot do all of them itself.
 *
 * Most of them are functions the system already has for its own keys: `ShortCutActionsUtils.triggerFunction(String
 * function, String action, Bundle, boolean haptics)` of `miui-services.jar`, HyperOS 4.0.6.0
 * and 4.0.10.0.
 */
internal object KeyActions {
    private const val TX = 0x0048474B // "HGK"
    private const val TOKEN = "com.eggfine.hypergo.keys.v1"
    private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
    private const val SELF_PACKAGE = "com.eggfine.hypergo"
    private const val COMMAND_RECEIVER = "$SELF_PACKAGE.data.CommandReceiver"
    const val EXTRA_TRIGGER = "trigger"

    // XiaoAi looks at where it was started from: this one opens its memory, any other one listens.
    private const val FROM_AI_KEY = "click_mi_ai_key"
    private const val FROM_AI_KEY_HELD = "long_press_mi_ai_key"
    private const val FROM_GESTURE_BAR = "long_press_home_key"

    // ---- In SystemUI ----

    /** The system looks up the action itself, so all that can be asked for is what the user has set. */
    fun request(trigger: KeyTrigger): Boolean =
        SystemBridge.callTx(TX, TOKEN, trigger.ordinal, { }) { readInt() != 0 } ?: false

    // ---- In system_server ----

    private lateinit var module: XposedModule
    private lateinit var config: HookConfigStore
    private lateinit var classLoader: ClassLoader
    private val handler by lazy { Handler(Looper.getMainLooper()) }

    fun register(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore) {
        this.module = module
        this.classLoader = classLoader
        this.config = config
        SystemBridge.register(TX, ::answer)
    }

    private fun answer(windowService: Any, data: Parcel, reply: Parcel): Boolean {
        val uid = Binder.getCallingUid()
        val context = ReflectHelper.getFieldValue<Context>(windowService, "mContext") ?: return false
        data.enforceInterface(TOKEN)
        val trigger = KeyTrigger.entries.getOrNull(data.readInt())?.takeUnless { it.isAiKey } ?: return false
        val identity = Binder.clearCallingIdentity()
        try {
            if (SYSTEM_UI_PACKAGE !in context.packageManager.getPackagesForUid(uid).orEmpty()) return false
            val shortcut = config.shortcut(trigger)
            // An app that shows on the locked phone has the usual status bar above it.
            val isLocked = context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false
            val isKnown = config.moduleEnabled && shortcut.isPossible(isLocked)
            if (isKnown) handler.post { run(context, trigger, shortcut, haptics = false) }
            reply.writeNoException()
            reply.writeInt(if (isKnown) 1 else 0)
        } finally {
            Binder.restoreCallingIdentity(identity)
        }
        return true
    }

    fun run(context: Context, trigger: KeyTrigger, shortcut: KeyShortcut, haptics: Boolean) {
        val action = shortcut.action
        runCatching {
            when (action) {
                KeyAction.DEFAULT, KeyAction.NONE -> return
                KeyAction.BACK -> pressBack(context)
                KeyAction.APP -> openApp(context, shortcut.app)
                KeyAction.COMMAND -> sendCommand(context, trigger)
                else -> {
                    callSystem(context, action, haptics)
                    return
                }
            }
            if (haptics) vibrate(context)
        }.onFailure { HookLogger.warn(module, "key_action_failed", "trigger=$trigger action=$action", it) }
    }

    private fun systemActions(context: Context): Any? =
        ReflectHelper.loadClassOrNull(classLoader, "com.miui.server.input.util.ShortCutActionsUtils", module)
            ?.let { ReflectHelper.invokeStaticMethod(it, "getInstance", context) }

    private fun callSystem(context: Context, action: KeyAction, haptics: Boolean) {
        val function = action.function ?: return
        val system = systemActions(context) ?: return
        val from = when (action) {
            KeyAction.XIAOAI_MEMORY -> FROM_AI_KEY
            KeyAction.XIAOAI_SCREEN -> FROM_GESTURE_BAR
            else -> FROM_AI_KEY_HELD
        }
        val trigger = system.javaClass.methods.firstOrNull { it.name == "triggerFunction" && it.parameterCount == 4 } ?: run {
            HookLogger.warn(module, "method_missing", "method=triggerFunction")
            return
        }
        val isDone = trigger.invoke(system, function, from, null, haptics)
        HookLogger.debug { "event=key_action action=$action result=$isDone" }
    }

    private fun vibrate(context: Context) {
        val feedback = ReflectHelper.getFieldValue<Any>(systemActions(context), "mHapticFeedbackUtil")
        ReflectHelper.invokeMethod(feedback, "performHapticFeedback", "mesh_heavy", false)
    }

    private fun pressBack(context: Context) {
        val input = context.getSystemService(InputManager::class.java) ?: return
        val inject = InputManager::class.java.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
        val now = SystemClock.uptimeMillis()
        for (step in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            val event = KeyEvent(
                now, now, step, KeyEvent.KEYCODE_BACK, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0,
                KeyEvent.FLAG_FROM_SYSTEM or KeyEvent.FLAG_VIRTUAL_HARD_KEY, InputDevice.SOURCE_KEYBOARD
            )
            inject.invoke(input, event, 0)
        }
    }

    private fun openApp(context: Context, packageName: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
    }

    /** Only the app knows the commands, and only it has root access. */
    private fun sendCommand(context: Context, trigger: KeyTrigger) {
        val intent = Intent()
            .setComponent(ComponentName(SELF_PACKAGE, COMMAND_RECEIVER))
            .putExtra(EXTRA_TRIGGER, trigger.name)
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND or Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
        context.sendBroadcastAsUser(intent, UserHandle.getUserHandleForUid(Process.SYSTEM_UID))
    }
}
