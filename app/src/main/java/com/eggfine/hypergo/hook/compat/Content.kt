package com.eggfine.hypergo.hook.compat

import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.matchers.ClassMatcher
import org.luckypray.dexkit.query.matchers.FieldMatcher
import org.luckypray.dexkit.query.matchers.MethodMatcher
import org.luckypray.dexkit.result.MethodData
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/** The types that methods are described with. */
internal const val VOID = "void"
internal const val BOOLEAN = "boolean"
internal const val INT = "int"
internal const val LONG = "long"
internal const val FLOAT = "float"
internal const val STRING = "java.lang.String"
internal const val LIST = "java.util.List"
internal const val ARRAY_LIST = "java.util.ArrayList"
internal const val CONTEXT = "android.content.Context"
internal const val INTENT = "android.content.Intent"
internal const val ACTIVITY = "android.app.Activity"
internal const val VIEW = "android.view.View"
internal const val BITMAP = "android.graphics.Bitmap"

/** What apps only bring along. No search has to go through it. */
internal val LIBRARIES = listOf(
    "android", "androidx", "com.airbnb", "com.alibaba", "com.bumptech", "com.bytedance", "com.facebook", "com.google",
    "com.ot.pubsub", "com.squareup", "com.tencent", "com.xiaomi.mipush", "com.xiaomi.push", "io.reactivex", "kotlin",
    "kotlinx", "miuix", "okhttp3", "okio", "org.apache", "retrofit2"
)

internal fun MethodData.descriptor() = DexMethodDescriptor(className, methodName, paramTypeNames)

/** The class a method is in. */
private class Owner(val what: String, val name: (ClassLoader) -> String?)

/** What stands in a method. Its parameters and what it returns come from its [look]. */
internal class MethodContent(private val look: Look) {
    private var owner: Owner? = null
    private var ownerStrings: List<String> = emptyList()
    private var name: String? = null
    private var strings: List<String> = emptyList()
    private var numbers: List<Number> = emptyList()
    private var unwanted: List<String> = emptyList()
    private var calls: List<String> = emptyList()
    private var callsTo: List<MethodTarget> = emptyList()
    private var callsInto: Pair<String, List<String>>? = null
    private var reads: List<String> = emptyList()
    private var fields: List<String> = emptyList()
    private var inside: List<String> = emptyList()
    private var modifiers = 0

    /** In the class with this real name. */
    fun of(type: String) {
        owner = Owner(type) { type }
    }

    fun of(type: TypeTarget) {
        owner = Owner("#${type.key}") { type.find(it)?.name }
    }

    /** In the same class as [method]. */
    fun nextTo(method: MethodTarget) {
        owner = Owner("next to #${method.key}") { method.find(it)?.declaringClass?.name }
    }

    /** In a class that uses all of [strings]. */
    fun ofUsing(vararg strings: String) {
        ownerStrings = strings.toList()
    }

    fun name(name: String) {
        this.name = name
    }

    fun strings(vararg strings: String) {
        this.strings = strings.toList()
    }

    fun numbers(vararg numbers: Number) {
        this.numbers = numbers.toList()
    }

    /** Uses none of these, which tells it from others that are alike. No text at all is wanted if there are none. */
    fun without(vararg strings: String) {
        unwanted = strings.toList().ifEmpty { listOf("") }
    }

    /** Calls these, written like `Ljava/util/Set;->contains(Ljava/lang/Object;)Z`. */
    fun calls(vararg methods: String) {
        calls = methods.toList()
    }

    /** Calls another target. */
    fun calls(method: MethodTarget) {
        callsTo = callsTo + method
    }

    /** Calls some method of [type], which has this real name, with [params]. */
    fun callsInto(type: String, vararg params: String) {
        callsInto = type to params.toList()
    }

    /** Uses these fields, written like `Landroid/os/Build$VERSION;->RELEASE:Ljava/lang/String;`. */
    fun reads(vararg fields: String) {
        reads = fields.toList()
    }

    /** Uses these text fields of its own class, whose names are real. */
    fun fields(vararg names: String) {
        fields = names.toList()
    }

    /** Has all of these, like [Modifier.PROTECTED]. */
    fun modifiers(flags: Int) {
        modifiers = flags
    }

    /** In one of these packages, where others would be found first. */
    fun inside(vararg packages: String) {
        inside = packages.toList()
    }

    fun describe(): String = buildList {
        owner?.let { add("in ${it.what}") }
        if (ownerStrings.isNotEmpty()) add("in a class using ${ownerStrings.quoted()}")
        if (inside.isNotEmpty()) add("inside ${inside.joinToString()}")
        name?.let { add("named $it") }
        if (modifiers != 0) add(Modifier.toString(modifiers))
        if (strings.isNotEmpty()) add("using ${strings.quoted()}")
        if (numbers.isNotEmpty()) add("numbers ${numbers.joinToString()}")
        if (unwanted.isNotEmpty()) add("without ${unwanted.quoted()}")
        if (calls.isNotEmpty()) add("calling ${calls.joinToString()}")
        if (callsTo.isNotEmpty()) add("calling ${callsTo.joinToString { "#${it.key}" }}")
        callsInto?.let { (type, params) -> add("calling $type(${params.joinToString()})") }
        if (reads.isNotEmpty()) add("reading ${reads.joinToString()}")
        if (fields.isNotEmpty()) add("fields ${fields.joinToString()}")
        if (isEmpty()) add("signature")
    }.joinToString("; ")

    fun search(bridge: DexKitBridge, loader: ClassLoader): List<MethodData> {
        // Without the class it is in, this could be a method of any other.
        val type = owner?.let { it.name(loader) ?: return emptyList() }
        val matcher = MethodMatcher.create()
        when {
            type != null -> matcher.declaredClass(type)
            ownerStrings.isNotEmpty() -> matcher.declaredClass(ClassMatcher.create().usingStrings(ownerStrings))
        }
        name?.let(matcher::name)
        look.returns?.let(matcher::returnType)
        when {
            !look.params.isNullOrEmpty() -> matcher.paramTypes(look.params)
            look.count != null -> matcher.paramCount(look.count)
        }
        val flags = modifiers or if (look.isStatic == true) Modifier.STATIC else 0
        if (flags != 0) matcher.modifiers(flags)
        if (strings.isNotEmpty()) matcher.usingStrings(strings)
        if (numbers.isNotEmpty()) matcher.usingNumbers(numbers)
        calls.forEach(matcher::addInvoke)
        callsTo.forEach { matcher.addInvoke((it.find(loader) ?: return emptyList()).descriptor()) }
        callsInto?.let { (type, params) -> matcher.addInvoke(MethodMatcher.create().declaredClass(type).paramTypes(params)) }
        reads.forEach { matcher.addUsingField(it) }
        fields.forEach { matcher.addUsingField("L${checkNotNull(type).replace('.', '/')};->$it:Ljava/lang/String;") }
        val query = FindMethod.create().matcher(matcher).excludePackages(LIBRARIES)
        if (inside.isNotEmpty()) query.searchPackages(inside)
        return bridge.findMethod(query).filter { method ->
            (look.isStatic != false || !Modifier.isStatic(method.modifiers)) && !Modifier.isAbstract(method.modifiers) &&
                !method.isConstructor && !method.isStaticInitializer &&
                (unwanted.isEmpty() || method.usingStrings.none { text -> unwanted.any { it in text } })
        }
    }
}

/** The way the dex file writes this method. */
private fun Method.descriptor(): String {
    fun Class<*>.written() = descriptorString()
    return declaringClass.written() + "->" + name + parameterTypes.joinToString("", "(", ")") { it.written() } + returnType.written()
}

/** What stands in a class. */
internal class TypeContent {
    private var strings: List<String> = emptyList()
    private var parent: String? = null
    private var interfaces: List<String> = emptyList()
    private var fieldNames: List<String> = emptyList()
    private var fieldCount: Int? = null
    private var fieldOwner: Owner? = null

    fun strings(vararg strings: String) {
        this.strings = strings.toList()
    }

    fun extends(type: String) {
        parent = type
    }

    fun implements(vararg types: String) {
        interfaces = types.toList()
    }

    /** Has a field with this real name. */
    fun field(name: String) {
        fieldNames = fieldNames + name
    }

    /** Has a single field, and that is of this [type]: it keeps the only instance of it. */
    fun holderOf(type: TypeTarget) {
        fieldCount = 1
        fieldOwner = Owner("#${type.key}") { type.find(it)?.name }
    }

    /** The same for the class of [method]. */
    fun holderOf(method: MethodTarget) {
        fieldCount = 1
        fieldOwner = Owner("the class of #${method.key}") { method.find(it)?.declaringClass?.name }
    }

    fun describe(): String = buildList {
        parent?.let { add("extends $it") }
        if (interfaces.isNotEmpty()) add("implements ${interfaces.joinToString()}")
        if (strings.isNotEmpty()) add("using ${strings.quoted()}")
        if (fieldNames.isNotEmpty()) add("fields ${fieldNames.joinToString()}")
        fieldOwner?.let { add("holder of ${it.what}") }
    }.joinToString("; ")

    fun search(bridge: DexKitBridge, loader: ClassLoader, only: Boolean): String? {
        val matcher = ClassMatcher.create()
        parent?.let(matcher::superClass)
        interfaces.forEach(matcher::addInterface)
        if (strings.isNotEmpty()) matcher.usingStrings(strings)
        fieldNames.forEach { matcher.addField(FieldMatcher.create().name(it)) }
        fieldCount?.let(matcher::fieldCount)
        fieldOwner?.let { matcher.addFieldForType(it.name(loader) ?: return null) }
        val query = FindClass.create().matcher(matcher)
        query.excludePackages(LIBRARIES)
        val found = bridge.findClass(query)
        return (if (only) found.singleOrNull() else found.firstOrNull())?.name
    }
}

private fun List<String>.quoted() = joinToString { "\"$it\"" }
