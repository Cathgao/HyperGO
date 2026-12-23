package com.eggfine.hypergo.hook.rules.theme

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.matchers.MethodMatcher
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.WeakHashMap

/**
 * Loops video wallpapers of the lock screen and the home screen (`com.miui.miwallpaper`).
 *
 * Themes stores a loop flag with every video wallpaper and leaves it off for local videos and live
 * photos, so those stop at the last frame. The stored flag is not touched here, only what the
 * players are told.
 *
 * Verified against `MiWallpaper.apk` 7.1.3-ALPHA-09201915 (`OS4.0.6.0.XBLCNXM`):
 * - `VideoEngineImpl` has a `Desktop` and a `Keyguard` subclass, each with a player of its own:
 *   `FastPlayerImpl` (full-screen AOD or wallpaper effects) or `MediaPlayerImpl`.
 * - If both screens show the same video with the same effect, the desktop engine also plays it on
 *   the lock screen and the keyguard engine stays idle.
 *
 * Where the player always belongs to a screen that should loop, it gets the native loop flag. A shared
 * player with only one of the two switches on is started again after each pass instead, as long as
 * the screen in front is the one that should loop. Leaving that screen lets the current pass finish.
 *
 * Videos that play forward when the screen turns on and return to the start when it turns off
 * (`allKeyFrame`, last constructor argument of `FastPlayerImpl`) are left alone.
 */
class VideoWallpaperLoopStrategy : HookStrategy {
    override val id: String = "video_wallpaper_loop"
    override val targetPackage: String = "com.miui.miwallpaper"

    private class PlayerInfo(
        val isKeyguard: Boolean,
        /** Restarts a finished player from the beginning. */
        val restart: Method
    ) {
        @Volatile
        var nativeLoop = false

        @Volatile
        var completed = false

        @Volatile
        var lastRestartMs = 0L
    }

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val players: MutableMap<Any, PlayerInfo> = Collections.synchronizedMap(WeakHashMap())
    private val engines: MutableMap<Any, Boolean> = Collections.synchronizedMap(WeakHashMap())

    @Volatile
    private var controller: WeakReference<Any>? = null

    @Volatile
    private var keyguardLocked = false

    private var sameVideoMethod: Method? = null
    private var canPlayMethod: Method? = null
    private var playerInterface: Class<*>? = null

    override fun isEnabled(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.themeManager.isVideoLoopActive()

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        val setLocked = findKeyguardLockedSetters(classLoader)
        sameVideoMethod = find(classLoader, "vwp_same_video", emptyList(), "boolean", "isSameVideoWallpaper = ", ", sameEffect = ")
        canPlayMethod = find(classLoader, "vwp_can_play", emptyList(), "boolean", VIDEO_ENGINE, "canPlay: !mSurfaceHasCreated")
        val fastSetLoop = find(classLoader, "vwp_fast_set_loop", listOf("boolean"), "void", FAST_PLAYER, "setLoop ")
        val fastSetState = find(classLoader, "vwp_fast_set_state", listOf("int"), "void", "FastPlayerImp##setState state=")
        val fastRestart = find(classLoader, "vwp_fast_restart", emptyList(), "void", "FastPlayerImp##startInternal ignore mState=")
        val fastStart = find(classLoader, "vwp_fast_start", emptyList(), "void", "start: speed before=")
        val mediaCompletion = find(
            classLoader, "vwp_media_completion", listOf("android.media.MediaPlayer"), "void", "onCompletion, "
        )

        val missing = buildList {
            if (setLocked.isEmpty()) add("setKeyguardLocked")
            if (sameVideoMethod == null) add("isSameVideoWallpaper")
            if (canPlayMethod == null) add("canPlay")
            if (fastSetLoop == null) add("setLoop")
            if (fastSetState == null) add("setState")
            if (fastRestart == null) add("startInternal")
            if (fastStart == null) add("start")
        }
        if (missing.isNotEmpty()) {
            HookLogger.warn(module, "method_missing", "id=$id methods=$missing")
        }

        for (m in setLocked) {
            ReflectHelper.hookAfter(module, "${id}_keyguard_locked_${m.name}", m) { chain, _ ->
                chain.thisObject?.let { controller = WeakReference(it) }
                keyguardLocked = chain.getArg(0) as? Boolean ?: return@hookAfter
                // Behind the listeners that the same call posts to show or hide the keyguard wallpaper.
                mainHandler.postDelayed({ restartFinishedPlayers(config) }, SCREEN_CHANGE_DELAY_MS)
            }?.let { handles.add(it) }
        }

        // The engine creates its first player in its constructor; later players replace it in its field.
        canPlayMethod?.declaringClass?.let { engineCls ->
            for (ctor in ReflectHelper.findConstructors(engineCls)) {
                ReflectHelper.hookBefore(module, "${id}_engine_${ctor.parameterCount}", ctor) { chain ->
                    chain.thisObject?.let { engines[it] = it.javaClass.name.contains("Keyguard") }
                }?.let { handles.add(it) }
            }
        }

        if (fastSetLoop != null && fastRestart != null) {
            val fastPlayerCls = fastSetLoop.declaringClass
            playerInterface = fastPlayerCls.interfaces.firstOrNull { type ->
                type.declaredMethods.any { it.sameSignatureAs(fastSetLoop) }
            }

            for (ctor in ReflectHelper.findConstructors(fastPlayerCls)) {
                ReflectHelper.hookBefore(module, "${id}_fast_player_${ctor.parameterCount}", ctor) { chain ->
                    val followsScreenState = chain.args.lastOrNull() as? Boolean ?: false
                    if (!followsScreenState) register(chain.thisObject, chain.args, fastRestart)
                }?.let { handles.add(it) }
            }
            hookSetLoop(module, config, "fast", fastSetLoop)?.let { handles.add(it) }

            fastSetState?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_fast_state", m) { chain, _ ->
                    val player = chain.thisObject ?: return@hookAfter
                    val info = players[player] ?: return@hookAfter
                    info.completed = chain.getArg(0) == STATE_COMPLETED
                    if (info.completed) scheduleRestart(player, info, config)
                }?.let { handles.add(it) }
            }

            // Without the loop flag a finished video stays on its last frame when the screen turns on.
            fastStart?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_fast_start", m) { chain, _ ->
                    val player = chain.thisObject ?: return@hookAfter
                    val info = players[player] ?: return@hookAfter
                    if (info.completed) scheduleRestart(player, info, config)
                }?.let { handles.add(it) }
            }

            installMediaPlayerHooks(module, classLoader, config, fastSetLoop, mediaCompletion, handles)
        }

        return handles
    }

    /** `MediaPlayerImpl` logs nothing in its setter, so it is found through the shared interface. */
    private fun installMediaPlayerHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        fastSetLoop: Method,
        completion: Method?,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val mediaPlayerCls = ReflectHelper.loadClassOrNull(classLoader, MEDIA_PLAYER_IMPL) ?: return
        val setLoop = mediaPlayerCls.declaredMethods.firstOrNull { it.sameSignatureAs(fastSetLoop) } ?: return
        val start = ReflectHelper.findMethodExactOrR8(mediaPlayerCls, "start") ?: return

        for (ctor in ReflectHelper.findConstructors(mediaPlayerCls)) {
            ReflectHelper.hookBefore(module, "${id}_media_player_${ctor.parameterCount}", ctor) { chain ->
                register(chain.thisObject, chain.args, start)
            }?.let { handles.add(it) }
        }
        hookSetLoop(module, config, "media", setLoop)?.let { handles.add(it) }

        completion?.let { m ->
            val ownerField = m.declaringClass.declaredFields
                .firstOrNull { it.type == mediaPlayerCls }
                ?.apply { isAccessible = true }
                ?: return@let
            ReflectHelper.hookAfter(module, "${id}_media_completion", m) { chain, _ ->
                val player = ownerField.get(chain.thisObject) ?: return@hookAfter
                val info = players[player] ?: return@hookAfter
                info.completed = true
                scheduleRestart(player, info, config)
            }?.let { handles.add(it) }
        }
    }

    private fun hookSetLoop(
        module: XposedModule,
        config: HookConfigStore,
        name: String,
        method: Method
    ): XposedInterface.HookHandle? =
        ReflectHelper.hookSafe(module, "${id}_${name}_set_loop", method) { chain ->
            val info = players[chain.thisObject] ?: return@hookSafe chain.proceed()
            val loop = chain.getArg(0) == true || shouldLoopNatively(info, config)
            info.nativeLoop = loop
            info.completed = false
            if (config.debugLogEnabled) {
                HookLogger.info(module, "video_loop", "player=$name keyguard=${info.isKeyguard} native=$loop")
            }
            chain.proceed(arrayOf<Any?>(loop))
        }

    /** Only players of the two video engines; the tag starts with the class name of the engine. */
    private fun register(player: Any?, args: List<Any?>, restart: Method) {
        val tag = args.firstNotNullOfOrNull { it as? String } ?: return
        if (player == null || !tag.contains("VideoEngineImpl")) return
        players[player] = PlayerInfo(isKeyguard = tag.contains("Keyguard"), restart = restart)
    }

    private fun shouldLoopNatively(info: PlayerInfo, config: HookConfigStore): Boolean {
        if (!config.moduleEnabled) return false
        val theme = config.system.themeManager
        return when {
            info.isKeyguard -> theme.loopLockVideoWallpaper
            isSameVideo() -> theme.loopLockVideoWallpaper && theme.loopHomeVideoWallpaper
            else -> theme.loopHomeVideoWallpaper
        }
    }

    private fun shouldLoopNow(info: PlayerInfo, config: HookConfigStore): Boolean {
        if (!config.moduleEnabled) return false
        val theme = config.system.themeManager
        val showsLockScreen = info.isKeyguard || (keyguardLocked && isSameVideo())
        return if (showsLockScreen) theme.loopLockVideoWallpaper else theme.loopHomeVideoWallpaper
    }

    private fun isSameVideo(): Boolean {
        val target = controller?.get() ?: return false
        return runCatching { sameVideoMethod?.invoke(target) as? Boolean }.getOrNull() ?: false
    }

    private fun restartFinishedPlayers(config: HookConfigStore) {
        val finished = synchronized(players) { players.entries.filter { it.value.completed }.map { it.key to it.value } }
        for ((player, info) in finished) scheduleRestart(player, info, config)
    }

    private fun scheduleRestart(player: Any, info: PlayerInfo, config: HookConfigStore) {
        if (info.nativeLoop) return
        // A broken or extremely short video must not turn this into a busy loop.
        val wait = (info.lastRestartMs + MIN_RESTART_INTERVAL_MS - SystemClock.uptimeMillis()).coerceAtLeast(0L)
        mainHandler.postDelayed({
            if (!info.completed || !shouldLoopNow(info, config) || !canPlay(player)) return@postDelayed
            info.completed = false
            info.lastRestartMs = SystemClock.uptimeMillis()
            runCatching { info.restart.invoke(player) }
        }, wait)
    }

    /** The engine's own check: surface ready, screen on, wallpaper visible, power saving off. */
    private fun canPlay(player: Any): Boolean {
        val method = canPlayMethod ?: return false
        val engine = synchronized(engines) { engines.keys.toList() }.firstOrNull { currentPlayer(it) === player }
            ?: return false
        return runCatching { method.invoke(engine) as? Boolean }.getOrNull() ?: false
    }

    private fun currentPlayer(engine: Any): Any? {
        val type = playerInterface ?: return null
        val field = canPlayMethod?.declaringClass?.declaredFields
            ?.firstOrNull { it.type == type && !Modifier.isStatic(it.modifiers) }
            ?: return null
        return runCatching {
            field.isAccessible = true
            field.get(engine)
        }.getOrNull()
    }

    /** Two setters log the same text: one before the engines are told about the change, one after. */
    private fun findKeyguardLockedSetters(classLoader: ClassLoader): List<Method> {
        val cls = ReflectHelper.loadClassOrNull(classLoader, CONTROLLER) ?: return emptyList()
        return DexKitCacheManager.getOrFindStrings("vwp_keyguard_locked_setters") { bridge ->
            bridge.findMethod(
                FindMethod.create().matcher(
                    MethodMatcher.create()
                        .declaredClass(CONTROLLER)
                        .returnType("void")
                        .paramTypes("boolean")
                        .usingStrings("setKeyguardLocked = ")
                )
            ).map { it.methodName }.distinct()
        }.mapNotNull { ReflectHelper.findMethodExactOrR8(cls, it, Boolean::class.javaPrimitiveType!!) }
    }

    private fun Method.sameSignatureAs(other: Method): Boolean =
        name == other.name && returnType == other.returnType && parameterTypes.contentEquals(other.parameterTypes)

    private fun find(
        classLoader: ClassLoader,
        cacheKey: String,
        params: List<String>,
        returns: String,
        vararg strings: String
    ): Method? {
        // A leading class name narrows down strings that are too common on their own.
        val owner = strings.first().takeIf { it.startsWith("com.miui.") }
        val texts = if (owner != null) strings.drop(1) else strings.toList()
        return DexKitCacheManager.getOrFindMethod(cacheKey) { bridge ->
            val matcher = MethodMatcher.create()
                .returnType(returns)
                .usingStrings(*texts.toTypedArray())
            if (params.isEmpty()) matcher.paramCount(0) else matcher.paramTypes(*params.toTypedArray())
            if (owner != null) matcher.declaredClass(owner)
            bridge.findMethod(FindMethod.create().matcher(matcher)).firstOrNull()?.let {
                DexMethodDescriptor(it.className, it.methodName, it.paramTypeNames)
            }
        }?.resolve(classLoader)?.apply { isAccessible = true }
    }

    private companion object {
        const val CONTROLLER = "com.miui.miwallpaper.manager.WallpaperServiceController"
        const val VIDEO_ENGINE = "com.miui.miwallpaper.wallpaperservice.impl.VideoEngineImpl"
        const val FAST_PLAYER = "com.miui.miwallpaper.container.video.FastPlayerImpl"
        const val MEDIA_PLAYER_IMPL = "com.miui.miwallpaper.container.video.MediaPlayerImpl"

        /** `PlayerState` of `FastPlayerImpl`, logged as "COMPETED". */
        const val STATE_COMPLETED = 4

        const val SCREEN_CHANGE_DELAY_MS = 60L
        const val MIN_RESTART_INTERVAL_MS = 300L
    }
}
