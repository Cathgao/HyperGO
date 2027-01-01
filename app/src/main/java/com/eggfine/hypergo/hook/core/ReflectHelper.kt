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
 * - Superclass traversal for fields & methods, and then the methods that only an interface has a body for.
 * - A failing hook falls back to what the original did, and never runs the original a second time.
 */
object ReflectHelper {

    private val classCache = ConcurrentHashMap<String, Class<*>>()

    /** They are looked for again each time, as a plugin may bring them, but only reported once. */
    private val missingClasses = ConcurrentHashMap.newKeySet<String>()

    /** What is known about the members of a class. Many hooks ask for the same few with every frame. */
    private class Known {
        /** A [Field], or [MISSING] where the class has none, which takes the longest to find out. */
        val fields = ConcurrentHashMap<String, Any>()

        /** A [Found] or [MISSING], by [Exact], [Named] or [Called]. */
        val methods = ConcurrentHashMap<Any, Any>()
    }

    private class Found(val method: Method) {
        /** The types of the parameters as objects. Asking the method copies them each time. */
        val types: Array<Class<*>> = method.parameterTypes
        val boxed: Array<Class<*>> = Array(types.size) { types[it].kotlin.javaObjectType }
    }

    private class Exact(val name: String, val types: Array<out Class<*>>) {
        override fun equals(other: Any?) = other is Exact && other.name == name && other.types.contentEquals(types)
        override fun hashCode() = 31 * name.hashCode() + types.contentHashCode()
    }

    private data class Named(val name: String, val count: Int)

    private data class Called(val name: String, val types: List<Class<*>?>)

    /** In place of a count, for all methods of a name. */
    private const val EVERY = -2

    private val MISSING = Any()
    private val known = ConcurrentHashMap<Class<*>, Known>()
    private val r8SuffixRegex = Regex("""^\$[0-9]+(?:\$[0-9]+)*$""")

    private fun of(clazz: Class<*>): Known = known[clazz] ?: known.getOrPut(clazz) { Known() }

    fun clearCaches() {
        classCache.clear()
        missingClasses.clear()
        known.clear()
        flowValues.clear()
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
            notFound(null, className, isFirst = missingClasses.add(key)) { "class $className" }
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
        val fields = of(clazz).fields
        fields[fieldName]?.let { return it as? Field }
        var cur: Class<*>? = clazz
        while (cur != null && cur != Any::class.java) {
            try {
                val f = cur.getDeclaredField(fieldName)
                f.isAccessible = true
                fields[fieldName] = f
                return f
            } catch (_: NoSuchFieldException) {
                cur = cur.superclass
            }
        }
        fields[fieldName] = MISSING
        HookLogger.debug { "event=member_missing field=${clazz.name}.$fieldName" }
        HookReport.missed(clazz, fieldName) { "field ${clazz.name}.$fieldName" }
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
        val methods = of(clazz).methods
        val key = Exact(baseName, paramTypes)
        val name = { "${clazz.name}.$baseName(${paramTypes.joinToString(",") { it.simpleName }})" }
        methods[key]?.let {
            if (it is Found) return it.method
            HookReport.missing { "method ${name()}" }
            return null
        }

        var cur: Class<*>? = clazz
        while (cur != null && cur != Any::class.java) {
            // 1. Exact match first
            try {
                val m = cur.getDeclaredMethod(baseName, *paramTypes)
                m.isAccessible = true
                methods[key] = Found(m)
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
                methods[key] = Found(candidate)
                return candidate
            }
            cur = cur.superclass
        }
        methods[key] = MISSING
        HookLogger.debug { "event=member_missing method=${name()}" }
        notFound(clazz, baseName) { "method ${name()}" }
        return null
    }

    /**
     * Finds the first method matching `baseName` or `baseName$<digits>` by parameter count (or any if paramCount < 0).
     */
    fun findMethodByNameOrR8(
        clazz: Class<*>,
        baseName: String,
        paramCount: Int = -1
    ): Method? = findNamed(clazz, baseName, paramCount)?.method

    private fun findNamed(clazz: Class<*>, baseName: String, paramCount: Int): Found? {
        val methods = of(clazz).methods
        val key = Named(baseName, paramCount)
        methods[key]?.let { return it as? Found }

        var cur: Class<*>? = clazz
        while (cur != null && cur != Any::class.java) {
            val exact = cur.declaredMethods.firstOrNull { m ->
                m.name == baseName && (paramCount < 0 || m.parameterCount == paramCount)
            }
            if (exact != null) {
                exact.isAccessible = true
                return Found(exact).also { methods[key] = it }
            }
            val r8 = cur.declaredMethods.firstOrNull { m ->
                val n = m.name
                n.startsWith(baseName) &&
                    r8SuffixRegex.matches(n.substring(baseName.length)) &&
                    (paramCount < 0 || m.parameterCount == paramCount)
            }
            if (r8 != null) {
                r8.isAccessible = true
                return Found(r8).also { methods[key] = it }
            }
            cur = cur.superclass
        }
        // `QSTile.click()` and the like stand in the interface alone, and the tiles only have the ones with parameters.
        interfaces(clazz).flatMap { it.declaredMethods.asSequence() }
            .firstOrNull { it.name == baseName && it.isDefault && (paramCount < 0 || it.parameterCount == paramCount) }
            ?.let { found ->
                found.isAccessible = true
                return Found(found).also { methods[key] = it }
            }
        methods[key] = MISSING
        val name = "${clazz.name}.$baseName" + if (paramCount < 0) "" else " with $paramCount parameters"
        HookLogger.debug { "event=member_missing method=$name" }
        notFound(clazz, baseName) { "method $name" }
        return null
    }

    /** All that [clazz] implements, the nearest first. */
    private fun interfaces(clazz: Class<*>): Sequence<Class<*>> = sequence {
        val seen = HashSet<Class<*>>()
        val open = ArrayDeque<Class<*>>()
        generateSequence<Class<*>>(clazz) { it.superclass }.forEach { open.addAll(it.interfaces) }
        while (open.isNotEmpty()) {
            val next = open.removeFirst()
            if (!seen.add(next)) continue
            yield(next)
            open.addAll(next.interfaces)
        }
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
        if (result.isEmpty()) {
            val isFirst = of(clazz).methods.put(Named(baseName, EVERY), MISSING) == null
            notFound(clazz, baseName, isFirst) { "method ${clazz.name}.$baseName" }
        }
        return result
    }

    /** What a feature looks for while it is installed decides whether it works. Later on it is only noted, once. */
    private inline fun notFound(clazz: Class<*>?, name: String, isFirst: Boolean = true, crossinline what: () -> String) {
        if (HookReport.current != null) HookReport.missing { what() } else if (isFirst) HookReport.missed(clazz, name) { what() }
    }

    fun findConstructors(clazz: Class<*>, paramCount: Int = -1): List<Constructor<*>> {
        return clazz.declaredConstructors
            .filter { paramCount < 0 || it.parameterCount == paramCount }
            .onEach { it.isAccessible = true }
    }

    /**
     * The overload that takes [args], as `setTitle(int)` comes before `setTitle(CharSequence)`. Falls back
     * to the first one with as many parameters, so that the failed call is noted.
     */
    private fun findMethodFor(clazz: Class<*>, name: String, args: Array<out Any?>): Method? {
        val first = findNamed(clazz, name, args.size) ?: return null
        if (first.accepts(args)) return first.method
        val methods = of(clazz).methods
        val key = Called(name, args.map { it?.javaClass })
        (methods[key] as? Found)?.let { return it.method }
        return generateSequence<Class<*>>(clazz) { it.superclass }
            .flatMap { it.declaredMethods.asSequence() }
            .filter { it.name == name && it.parameterCount == args.size }
            .map(::Found)
            .firstOrNull { it.accepts(args) }
            ?.also {
                it.method.isAccessible = true
                methods[key] = it
            }?.method ?: first.method
    }

    private fun Found.accepts(args: Array<out Any?>): Boolean {
        for (index in types.indices) {
            val type = types[index]
            val arg = args[index]
            val fits = when {
                !type.isPrimitive -> arg == null || type.isInstance(arg)
                boxed[index].isInstance(arg) -> true
                // Method.invoke widens these by itself.
                type == Long::class.javaPrimitiveType -> arg is Int || arg is Short || arg is Byte
                type == Float::class.javaPrimitiveType -> arg is Int || arg is Long || arg is Short || arg is Byte
                type == Double::class.javaPrimitiveType -> arg is Float || arg is Int || arg is Long || arg is Short || arg is Byte
                type == Int::class.javaPrimitiveType -> arg is Short || arg is Byte || arg is Char
                else -> false
            }
            if (!fits) return false
        }
        return true
    }

    fun invokeMethod(target: Any?, methodName: String, vararg args: Any?): Any? {
        if (target == null) return null
        val m = findMethodFor(target.javaClass, methodName, args) ?: return null
        return runCatching { m.invoke(target, *args) }.onFailure { noteFailedCall(m, it) }.getOrNull()
    }

    fun invokeStaticMethod(clazz: Class<*>, methodName: String, vararg args: Any?): Any? {
        val m = findMethodFor(clazz, methodName, args) ?: return null
        return runCatching { m.invoke(null, *args) }.onFailure { noteFailedCall(m, it) }.getOrNull()
    }

    private fun noteFailedCall(method: Method, thrown: Throwable) = HookLogger.debug {
        "event=call_failed method=${method.declaringClass.name}.${method.name} reason=${thrown.cause ?: thrown}"
    }

    /** Knows whether the original has run and how it ended, for the case that the hook fails afterwards. */
    private class TrackedChain(
        private val chain: XposedInterface.Chain,
        private val running: HookReport.Running
    ) : XposedInterface.Chain by chain {
        var hasRun = false
            private set
        var result: Any? = null
            private set
        var thrown: Throwable? = null
            private set

        override fun proceed(): Any? = track { chain.proceed() }
        override fun proceed(args: Array<out Any?>): Any? = track { chain.proceed(args) }
        override fun proceedWith(thisObject: Any): Any? = track { chain.proceedWith(thisObject) }
        override fun proceedWith(thisObject: Any, args: Array<out Any?>): Any? = track { chain.proceedWith(thisObject, args) }

        private inline fun track(run: () -> Any?): Any? {
            hasRun = true
            thrown = null
            // What the system calls from here is not a part of the feature.
            val feature = running.feature
            running.feature = null
            try {
                return run().also { result = it }
            } catch (t: Throwable) {
                thrown = t
                throw t
            } finally {
                running.feature = feature
            }
        }
    }

    /**
     * Installs a hook. What the original throws reaches its caller as ever and is no failure of the hook.
     * If the hook itself fails, the caller gets what the original returned or threw; the original only
     * runs then if it has not yet.
     */
    fun hookSafe(
        module: XposedModule,
        hookId: String,
        executable: Executable,
        priority: Int = XposedInterface.PRIORITY_DEFAULT,
        onIntercept: (XposedInterface.Chain) -> Any?
    ): XposedInterface.HookHandle? {
        val feature = HookReport.current
        // Hooks for a plugin are only placed when it is there, from within another hook.
        val owner = feature ?: HookReport.onThread.feature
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
                    val running = HookReport.onThread
                    val outer = running.feature
                    running.feature = owner
                    val tracked = TrackedChain(chain, running)
                    try {
                        onIntercept(tracked).also { SafeModeFuse.succeeded(hookId) }
                    } catch (t: Throwable) {
                        if (t === tracked.thrown) throw t
                        val isStopped = SafeModeFuse.recordFailure(module, hookId, t)
                        HookReport.failed(feature, hookId, t, isStopped)
                        HookLogger.codedWarn(
                            module = module,
                            code = "LSM-HOOK-004",
                            event = "hook_fallback",
                            target = hookId,
                            reason = t.javaClass.simpleName + ":" + (t.message ?: ""),
                            recover = "proceed",
                            throwable = t
                        )
                        tracked.thrown?.let { throw it }
                        if (tracked.hasRun) tracked.result else chain.proceed()
                    } finally {
                        running.feature = outer
                    }
                }
            HookReport.placed(feature)
            handle
        } catch (t: Throwable) {
            HookReport.failed(feature, hookId, t)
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
        val getter = flowValues.getOrPut(stateFlow.javaClass) {
            stateFlow.javaClass.methods.firstOrNull { it.name == "getValue" && it.parameterCount == 0 } ?: MISSING
        }
        return runCatching { (getter as? Method)?.invoke(stateFlow) }.getOrNull()
    }

    private val flowValues = ConcurrentHashMap<Class<*>, Any>()

    /** The app of this process, or null before it exists. */
    fun currentApplication(): android.content.Context? =
        invokeStaticMethod(Class.forName("android.app.ActivityThread"), "currentApplication") as? android.content.Context

    /**
     * Converts dp to px using View/Context DisplayMetrics.
     */
    fun dpToPx(context: android.content.Context, dp: Float): Int {
        return (dp * context.resources.displayMetrics.density + 0.5f).toInt()
    }
}
