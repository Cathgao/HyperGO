package com.eggfine.hypergo.hook.compat

import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookReport
import com.eggfine.hypergo.hook.core.ReflectHelper
import org.luckypray.dexkit.DexKitBridge
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * The versions of an app that a [Way] was made for. HyperOS updates most of its apps by themselves, so the version of the
 * system says nothing about them. Nothing asks for a version while HyperGO runs, either: every way is tried on whatever
 * app is there. This only says what each way is needed for, so that nobody takes it out.
 */
internal class Span(private val first: String? = null, private val last: String? = null) {
    /** [versions] are all that are known, oldest first. */
    fun covers(version: String, versions: List<String>): Boolean {
        if (this === UNSEEN) return false
        val at = versions.indexOf(version)
        return at >= (if (first == null) 0 else versions.indexOf(first)) && at <= (if (last == null) versions.lastIndex else versions.indexOf(last))
    }

    /** The versions this names. */
    val named: List<String> get() = listOfNotNull(first, last)

    companion object {
        val ALL = Span()

        /** For a version that is not among the known ones. Someone may still have it. */
        val UNSEEN = Span()
    }
}

/** Up to the last known version that is like this. Those between it and the next known one can be either. */
internal fun upTo(version: String) = Span(last = version)

/** From the first known version that is like this. */
internal fun since(version: String) = Span(first = version)

/**
 * One way to find a [Target], and the versions of the app it is known to work on.
 *
 * Ways are only ever added. When an app changes, the old way is limited to the versions it was made for and the new one
 * goes next to it, as people keep old versions for long. `CompatLedgerTest` fails when a way is lost that a version needs.
 */
internal class Way<T : Any, D : Any>(
    val on: Span,
    val kind: Kind,
    describe: () -> String,
    val load: ((ClassLoader) -> T?)? = null,
    val search: ((DexKitBridge, ClassLoader) -> D?)? = null
) {
    enum class Kind {
        /** By a name the developers gave it, which stays. */
        NAME,

        /** By what is in it, which holds for as long as that stays. */
        SEARCH,

        /** By the name it was given in one build. Another build uses the same name for something else, so this comes last. */
        BUILD,

        /** Not there in these versions, and nothing to be done about it. */
        ABSENT
    }

    /** Names this way in the ledger. */
    val what: String by lazy(LazyThreadSafetyMode.NONE, describe)
}

/** Something in an app that is called differently in every version of it. [T] is what it is, [D] what is kept of a search. */
internal sealed class Target<T : Any, D : Any>(val key: String) {
    private val added = ArrayList<Way<T, D>>()
    val ways: List<Way<T, D>> get() = added

    protected fun add(way: Way<T, D>) {
        added += way
    }

    /** Remembers what [search] finds until the app or HyperGO changes. */
    protected abstract fun remember(key: String, search: (DexKitBridge) -> D?): D?

    protected abstract fun load(found: D, loader: ClassLoader): T?

    /** Only a sensible answer while hooks are installed, as that is when the app can be searched. */
    fun find(loader: ClassLoader): T? = byName(Way.Kind.NAME, loader)
        ?: remember(key) { bridge -> ways.firstNotNullOfOrNull { it.search?.invoke(bridge, loader) } }?.let { load(it, loader) }
        ?: byName(Way.Kind.BUILD, loader)
        ?: null.also { HookReport.missing(key) }

    private fun byName(kind: Way.Kind, loader: ClassLoader): T? =
        ways.firstNotNullOfOrNull { way -> if (way.kind == kind) way.load?.invoke(loader) else null }

    /** What [way] finds by itself. This is for tools/compat, which goes through all of them. */
    fun probe(way: Way<T, D>, loader: ClassLoader): T? {
        way.load?.let { return it(loader) }
        val search = way.search ?: return null
        return remember("probe.$key.${ways.indexOf(way)}") { search(it, loader) }?.let { load(it, loader) }
    }

    /** Leaves out [on] on purpose, because of [why]. */
    fun absent(on: Span, why: String) = add(Way(on, Way.Kind.ABSENT, { why }))
}

/** What is known about a method in all versions. */
internal class Look(val returns: String?, val params: List<String>?, val count: Int?, val isStatic: Boolean?) {
    fun fits(method: Method): Boolean = !method.isBridge &&
        (returns == null || method.returnType.typeName == returns) &&
        (count == null || method.parameterCount == count) &&
        (params == null || method.parameterTypes.map { it.typeName } == params) &&
        (isStatic == null || Modifier.isStatic(method.modifiers) == isStatic)

    /** The one called [name] in [owner], if it looks like this. Another build has something else by that name. */
    fun find(owner: String, name: String, loader: ClassLoader): Method? {
        val type = ReflectHelper.loadClassOrNull(loader, owner) ?: return null
        // Listing them fails when any of them has something missing in it, so this one is asked for first.
        params?.let { DexMethodDescriptor(owner, name, it).resolve(loader) }?.takeIf { it.declaringClass == type && fits(it) }?.let { return it }
        val same = runCatching { type.declaredMethods }.getOrNull()?.filter(::fits) ?: return null
        // The compiler puts a number behind the names of some.
        val method = same.firstOrNull { it.name == name } ?: same.firstOrNull { it.name.startsWith("$name$") }
        return method?.apply { isAccessible = true }
    }
}

/** A method. A name alone is never enough: it also has to [look] like this one. */
internal class MethodTarget(key: String, private val look: Look) : Target<Method, DexMethodDescriptor>(key) {

    /** The method [name] of [owner], which are both real names. */
    fun name(owner: String, name: String, on: Span = Span.ALL) =
        add(Way(on, Way.Kind.NAME, { "name $owner.$name" }, load = { look.find(owner, name, it) }))

    /** The method [name] of [owner] in the build of [on]. */
    fun build(on: String, owner: String, name: String) =
        add(Way(Span(on, on), Way.Kind.BUILD, { "build $owner.$name" }, load = { look.find(owner, name, it) }))

    /** The first method with this content, or nothing if there are several and it has to be the [only] one. */
    fun like(on: Span = Span.ALL, only: Boolean = false, content: MethodContent.() -> Unit) {
        val shape = MethodContent(look).apply(content)
        add(Way(on, Way.Kind.SEARCH, shape::describe, search = { bridge, loader ->
            val found = shape.search(bridge, loader)
            (if (only) found.singleOrNull() else found.firstOrNull())?.descriptor()
        }))
    }

    /** For what [like] cannot say. [what] has to change whenever [search] does. */
    fun search(what: String, on: Span = Span.ALL, search: (DexKitBridge, ClassLoader) -> DexMethodDescriptor?) =
        add(Way(on, Way.Kind.SEARCH, { "search $what" }, search = search))

    override fun remember(key: String, search: (DexKitBridge) -> DexMethodDescriptor?) =
        DexKitCacheManager.getOrFindMethod(key, search)

    override fun load(found: DexMethodDescriptor, loader: ClassLoader): Method? = found.resolve(loader)
}

/** All methods that have something in common, however many there are. */
internal class MethodsTarget(key: String, private val look: Look) : Target<List<Method>, List<String>>(key) {

    fun like(on: Span = Span.ALL, content: MethodContent.() -> Unit) {
        val shape = MethodContent(look).apply(content)
        add(Way(on, Way.Kind.SEARCH, shape::describe, search = { bridge, loader ->
            shape.search(bridge, loader).map { "${it.className}#${it.methodName}(${it.paramTypeNames.joinToString(",")})" }.ifEmpty { null }
        }))
    }

    /** What they are called in the build of [on], as class and method. */
    fun build(on: String, vararg names: Pair<String, String>) = add(
        Way(Span(on, on), Way.Kind.BUILD, { "build ${names.joinToString { "${it.first}.${it.second}" }}" }, load = { loader ->
            names.mapNotNull { (owner, name) -> look.find(owner, name, loader) }.ifEmpty { null }
        })
    )

    override fun remember(key: String, search: (DexKitBridge) -> List<String>?) =
        DexKitCacheManager.getOrFindStrings(key) { search(it).orEmpty() }.ifEmpty { null }

    override fun load(found: List<String>, loader: ClassLoader): List<Method>? = found.mapNotNull {
        val params = it.substringAfter('(').dropLast(1)
        DexMethodDescriptor(it.substringBefore('#'), it.substringAfter('#').substringBefore('('), if (params.isEmpty()) emptyList() else params.split(','))
            .resolve(loader)
    }.ifEmpty { null }
}

/** A class. */
internal class TypeTarget(key: String) : Target<Class<*>, String>(key) {

    /** The class with this real [name]. */
    fun name(name: String, on: Span = Span.ALL) =
        add(Way(on, Way.Kind.NAME, { "name $name" }, load = { ReflectHelper.loadClassOrNull(it, name) }))

    /** The class that is called [name] in the build of [on], if it [passes]. */
    fun build(on: String, name: String, passes: (Class<*>) -> Boolean = { true }) =
        add(Way(Span(on, on), Way.Kind.BUILD, { "build $name" }, load = { ReflectHelper.loadClassOrNull(it, name)?.takeIf(passes) }))

    /** The class with this content, or nothing if there are several and it has to be the [only] one. */
    fun like(on: Span = Span.ALL, only: Boolean = false, content: TypeContent.() -> Unit) {
        val shape = TypeContent().apply(content)
        add(Way(on, Way.Kind.SEARCH, shape::describe, search = { bridge, loader -> shape.search(bridge, loader, only) }))
    }

    override fun remember(key: String, search: (DexKitBridge) -> String?) = DexKitCacheManager.getOrFindClass(key, search)

    override fun load(found: String, loader: ClassLoader): Class<*>? = ReflectHelper.loadClassOrNull(loader, found)
}

/** The names of some members of a class, where it is not a single one or not a method. */
internal class NamesTarget(key: String) : Target<List<String>, List<String>>(key) {

    /** They are called [names] in the build of [on]. */
    fun build(on: String, vararg names: String) =
        add(Way(Span(on, on), Way.Kind.BUILD, { "build ${names.joinToString()}" }, load = { names.toList() }))

    /** [what] has to change whenever [search] does. */
    fun search(what: String, on: Span = Span.ALL, search: (DexKitBridge, ClassLoader) -> List<String>?) =
        add(Way(on, Way.Kind.SEARCH, { "search $what" }, search = search))

    override fun remember(key: String, search: (DexKitBridge) -> List<String>?) =
        DexKitCacheManager.getOrFindStrings(key) { search(it).orEmpty() }.ifEmpty { null }

    override fun load(found: List<String>, loader: ClassLoader) = found
}

/**
 * Everything in [app] that goes by another name in some version. [versions] are those that the ways were checked against
 * with tools/compat, oldest first. An app that belongs to the system keeps its version while its code changes. The version
 * of the system stands behind it then.
 */
internal abstract class AppTargets(val app: String, vararg versions: String) {
    val versions: List<String> = versions.toList()
    private val added = ArrayList<Target<*, *>>()
    val targets: List<Target<*, *>> get() = added

    protected fun method(
        key: String,
        returns: String? = null,
        params: List<String>? = null,
        count: Int? = params?.size,
        isStatic: Boolean? = null,
        ways: MethodTarget.() -> Unit
    ): MethodTarget = MethodTarget(key, Look(returns, params, count, isStatic)).apply(ways).also(added::add)

    protected fun methods(
        key: String,
        returns: String? = null,
        params: List<String>? = null,
        count: Int? = params?.size,
        isStatic: Boolean? = null,
        ways: MethodsTarget.() -> Unit
    ): MethodsTarget = MethodsTarget(key, Look(returns, params, count, isStatic)).apply(ways).also(added::add)

    protected fun type(key: String, ways: TypeTarget.() -> Unit): TypeTarget = TypeTarget(key).apply(ways).also(added::add)

    protected fun names(key: String, ways: NamesTarget.() -> Unit): NamesTarget = NamesTarget(key).apply(ways).also(added::add)
}
