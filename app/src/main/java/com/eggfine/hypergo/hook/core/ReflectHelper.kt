package com.eggfine.hypergo.hook.core

import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Constructor
import java.lang.reflect.Executable
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap

/**
 * Resilient reflection & API 102 hook utilities tailored for HyperOS 4 (R8-obfuscated SystemUI).
 *
 * Key safety guarantees:
 * - R8 suffix tolerance: matches `name` first, then `name$<digits>` (e.g. `updateTime$1`, `updateVisibility$6`)
 *   while validating parameter counts/types so minor HyperOS OTA suffix shifts do not break hooks.
 * - Superclass traversal for fields & methods.
 * - Every hook uses `ExceptionMode.DEFAULT` and wraps callbacks to fall back to `chain.proceed()` on failure.
 */
object ReflectHelper {

    private val classCache = ConcurrentHashMap<String, Class<*>>()
    private val fieldCache = ConcurrentHashMap<String, Field>()
    private val methodCache = ConcurrentHashMap<String, Method>()
    private val r8SuffixRegex = Regex("""^\$[0-9]+(?:\$[0-9]+)*$""")

    data class CacheStats(val classes: Int, val fields: Int, val methods: Int)

    fun cacheStats(): CacheStats = CacheStats(
        classes = classCache.size,
        fields = fieldCache.size,
        methods = methodCache.size
    )

    fun clearCaches() {
        classCache.clear()
        fieldCache.clear()
        methodCache.clear()
    }

    fun loadClassOrNull(
        classLoader: ClassLoader,
        className: String,
        module: XposedModule? = null
    ): Class<*>? {
        val key = "${System.identityHashCode(classLoader)}:$className"
        classCache[key]?.let { return it }
        return try {
            val clazz = Class.forName(className, false, classLoader)
            classCache[key] = clazz
            clazz
        } catch (t: Throwable) {
            if (module != null) {
                HookLogger.codedWarn(
                    module = module,
                    code = "LSM-CL-001",
                    event = "load_class",
                    target = className,
                    reason = t.javaClass.simpleName,
                    recover = "disable_hook"
                )
            }
            null
        }
    }

    fun findFieldOrNull(clazz: Class<*>, fieldName: String): Field? {
        val key = "${System.identityHashCode(clazz)}:$fieldName"
        fieldCache[key]?.let { return it }
        var cur: Class<*>? = clazz
        while (cur != null && cur != Any::class.java) {
            try {
                val f = cur.getDeclaredField(fieldName)
                f.isAccessible = true
                fieldCache[key] = f
                return f
            } catch (_: NoSuchFieldException) {
                cur = cur.superclass
            }
        }
        return null
    }

    @Suppress("UNCHECKED_CAST")
    fun <T> getFieldValue(target: Any?, fieldName: String): T? {
        if (target == null) return null
        val field = findFieldOrNull(target.javaClass, fieldName) ?: return null
        return runCatching { field.get(target) as? T }.getOrNull()
    }

    @Suppress("UNCHECKED_CAST")
    fun <T> getStaticFieldValue(clazz: Class<*>, fieldName: String): T? {
        val field = findFieldOrNull(clazz, fieldName) ?: return null
        return runCatching { field.get(null) as? T }.getOrNull()
    }

    fun setFieldValue(target: Any?, fieldName: String, value: Any?): Boolean {
        if (target == null) return false
        val field = findFieldOrNull(target.javaClass, fieldName) ?: return false
        return runCatching {
            field.set(target, value)
            true
        }.getOrDefault(false)
    }

    fun setStaticFieldValue(clazz: Class<*>, fieldName: String, value: Any?): Boolean {
        val field = findFieldOrNull(clazz, fieldName) ?: return false
        return runCatching {
            field.set(null, value)
            true
        }.getOrDefault(false)
    }

    /**
     * Finds a method matching `baseName` or R8-renamed `baseName$<digits>` with exact parameter types.
     */
    fun findMethodExactOrR8(
        clazz: Class<*>,
        baseName: String,
        vararg paramTypes: Class<*>
    ): Method? {
        val sigKey = "${System.identityHashCode(clazz)}:$baseName(${paramTypes.joinToString(",") { it.name }})"
        methodCache[sigKey]?.let { return it }

        var cur: Class<*>? = clazz
        while (cur != null && cur != Any::class.java) {
            // 1. Exact match first
            try {
                val m = cur.getDeclaredMethod(baseName, *paramTypes)
                m.isAccessible = true
                methodCache[sigKey] = m
                return m
            } catch (_: NoSuchMethodException) {
            }

            // 2. R8 suffix match: baseName$1, baseName$6, baseName$2$1
            val candidate = cur.declaredMethods.firstOrNull { m ->
                val n = m.name
                n.startsWith(baseName) &&
                    r8SuffixRegex.matches(n.substring(baseName.length)) &&
                    m.parameterTypes.contentEquals(paramTypes)
            }
            if (candidate != null) {
                candidate.isAccessible = true
                methodCache[sigKey] = candidate
                return candidate
            }
            cur = cur.superclass
        }
        return null
    }

    /**
     * Finds the first method matching `baseName` or `baseName$<digits>` by parameter count (or any if paramCount < 0).
     */
    fun findMethodByNameOrR8(
        clazz: Class<*>,
        baseName: String,
        paramCount: Int = -1
    ): Method? {
        val key = "${System.identityHashCode(clazz)}:$baseName#$paramCount"
        methodCache[key]?.let { return it }

        var cur: Class<*>? = clazz
        while (cur != null && cur != Any::class.java) {
            val exact = cur.declaredMethods.firstOrNull { m ->
                m.name == baseName && (paramCount < 0 || m.parameterCount == paramCount)
            }
            if (exact != null) {
                exact.isAccessible = true
                methodCache[key] = exact
                return exact
            }
            val r8 = cur.declaredMethods.firstOrNull { m ->
                val n = m.name
                n.startsWith(baseName) &&
                    r8SuffixRegex.matches(n.substring(baseName.length)) &&
                    (paramCount < 0 || m.parameterCount == paramCount)
            }
            if (r8 != null) {
                r8.isAccessible = true
                methodCache[key] = r8
                return r8
            }
            cur = cur.superclass
        }
        return null
    }

    fun findAllMethodsByNameOrR8(clazz: Class<*>, baseName: String): List<Method> {
        val result = mutableListOf<Method>()
        for (m in clazz.declaredMethods) {
            val n = m.name
            if (n == baseName || (n.startsWith(baseName) && r8SuffixRegex.matches(n.substring(baseName.length)))) {
                m.isAccessible = true
                result.add(m)
            }
        }
        return result
    }

    fun findConstructors(clazz: Class<*>, paramCount: Int = -1): List<Constructor<*>> {
        return clazz.declaredConstructors
            .filter { paramCount < 0 || it.parameterCount == paramCount }
            .onEach { it.isAccessible = true }
    }

    fun invokeMethod(target: Any?, methodName: String, vararg args: Any?): Any? {
        if (target == null) return null
        val m = findMethodByNameOrR8(target.javaClass, methodName, args.size) ?: return null
        return runCatching { m.invoke(target, *args) }.getOrNull()
    }

    fun invokeStaticMethod(clazz: Class<*>, methodName: String, vararg args: Any?): Any? {
        val m = findMethodByNameOrR8(clazz, methodName, args.size) ?: return null
        return runCatching { m.invoke(null, *args) }.getOrNull()
    }

    /**
     * Installs an API 102 hook with structured logging and automatic fallback to `chain.proceed()`
     * if the custom interceptor throws an unexpected exception.
     */
    fun hookSafe(
        module: XposedModule,
        hookId: String,
        executable: Executable,
        priority: Int = XposedInterface.PRIORITY_DEFAULT,
        onIntercept: (XposedInterface.Chain) -> Any?
    ): XposedInterface.HookHandle? {
        return try {
            executable.isAccessible = true
            val handle = module.hook(executable)
                .setId(hookId)
                .setPriority(priority)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    if (SafeModeFuse.isTripped(hookId)) {
                        return@intercept chain.proceed()
                    }
                    try {
                        onIntercept(chain)
                    } catch (t: Throwable) {
                        if (t.javaClass.name == "com.android.server.pm.PackageManagerException") {
                            throw t
                        }
                        SafeModeFuse.recordFailure(module, hookId, t)
                        HookLogger.codedWarn(
                            module = module,
                            code = "LSM-HOOK-004",
                            event = "hook_fallback",
                            target = hookId,
                            reason = t.javaClass.simpleName + ":" + (t.message ?: ""),
                            recover = "proceed"
                        )
                        chain.proceed()
                    }
                }
            handle
        } catch (t: Throwable) {
            HookLogger.codedError(
                module = module,
                code = "LSM-HOOK-003",
                event = "install_hook",
                target = "$hookId(${executable.declaringClass.simpleName}.${executable.name})",
                reason = t.javaClass.simpleName + ":" + (t.message ?: ""),
                recover = "disable_hook",
                throwable = t
            )
            null
        }
    }

    fun hookBefore(
        module: XposedModule,
        hookId: String,
        executable: Executable,
        priority: Int = XposedInterface.PRIORITY_DEFAULT,
        before: (XposedInterface.Chain) -> Unit
    ): XposedInterface.HookHandle? = hookSafe(module, hookId, executable, priority) { chain ->
        before(chain)
        chain.proceed()
    }

    fun hookAfter(
        module: XposedModule,
        hookId: String,
        executable: Executable,
        priority: Int = XposedInterface.PRIORITY_DEFAULT,
        after: (XposedInterface.Chain, Any?) -> Unit
    ): XposedInterface.HookHandle? = hookSafe(module, hookId, executable, priority) { chain ->
        val result = chain.proceed()
        after(chain, result)
        result
    }

    /**
     * Creates a `kotlinx.coroutines.flow.MutableStateFlow` (wrapped as `ReadonlyStateFlow` when possible)
     * inside the target host's own ClassLoader so SystemUI Flow types match cleanly.
     */
    fun createTargetStateFlow(classLoader: ClassLoader, initialValue: Any?): Any? {
        val stateFlowKt = loadClassOrNull(classLoader, "kotlinx.coroutines.flow.StateFlowKt") ?: return null
        val mutableMethod = stateFlowKt.declaredMethods.firstOrNull {
            it.name == "MutableStateFlow" && it.parameterCount == 1
        } ?: return null
        mutableMethod.isAccessible = true
        val mutableFlow = runCatching { mutableMethod.invoke(null, initialValue) }.getOrNull() ?: return null

        val readonlyCls = loadClassOrNull(classLoader, "kotlinx.coroutines.flow.ReadonlyStateFlow")
        if (readonlyCls != null) {
            val ctor = readonlyCls.declaredConstructors.firstOrNull { it.parameterCount == 1 }
            if (ctor != null) {
                ctor.isAccessible = true
                runCatching { return ctor.newInstance(mutableFlow) }
            }
        }
        return mutableFlow
    }

    /**
     * Reads current `.value` from any target-process `StateFlow` / `ReadonlyStateFlow`.
     */
    fun readStateFlowValue(stateFlow: Any?): Any? {
        if (stateFlow == null) return null
        return runCatching {
            val m = stateFlow.javaClass.methods.firstOrNull { it.name == "getValue" && it.parameterCount == 0 }
            m?.invoke(stateFlow)
        }.getOrNull()
    }

    /**
     * Converts dp to px using View/Context DisplayMetrics.
     */
    fun dpToPx(context: android.content.Context, dp: Float): Int {
        return (dp * context.resources.displayMetrics.density + 0.5f).toInt()
    }
}
