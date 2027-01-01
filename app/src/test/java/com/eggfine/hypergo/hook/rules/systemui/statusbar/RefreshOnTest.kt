package com.eggfine.hypergo.hook.rules.systemui.statusbar

import com.eggfine.hypergo.hook.core.FiveGaStyle
import com.eggfine.hypergo.hook.core.KeyAction
import com.eggfine.hypergo.hook.core.KeyShortcut
import com.eggfine.hypergo.hook.core.StatusBarConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.util.spi.ToolProvider
import java.util.zip.ZipFile

/**
 * A feature that reads a setting but is not told when it changes would show the old one until System UI starts again.
 * So this looks up in the compiled code which settings each feature reads, in its own file and wherever it passes the
 * settings on to, and compares them with what it has in [RefreshOn].
 */
class RefreshOnTest {
    private data class Member(val owner: String, val name: String)
    private class Use(val target: Member, val isField: Boolean, val parameters: String)

    /** Read once for all tests, as that takes a few seconds. */
    private object Code {
        /** What each method uses, and the source file of each class. */
        val uses = HashMap<Member, MutableList<Use>>()
        val sourceOf = HashMap<String, String>()
        private val methodsOf by lazy { uses.keys.groupBy({ it.owner }, { it.name }) }

        /** The settings themselves, without those that are worked out from others. */
        val settings = StatusBarConfig::class.java.declaredFields
            .filter { !it.name.endsWith("\$delegate") && !it.isSynthetic && it.modifiers and java.lang.reflect.Modifier.STATIC == 0 }
            .associateBy { it.name }
        private val getters = settings.keys.associateBy { "get" + it.replaceFirstChar(Char::uppercaseChar) }

        init {
            val place = File(StatusBarConfig::class.java.protectionDomain.codeSource.location.toURI())
            val all = if (place.isDirectory) place.walk().map { it.relativeTo(place).invariantSeparatorsPath }.toList()
            else ZipFile(place).use { zip -> zip.entries().asSequence().map { it.name }.toList() }
            val names = all.filter { it.endsWith(".class") && it.substringBeforeLast('/') in PACKAGES }.map { it.removeSuffix(".class") }
            val text = StringWriter()
            val javap = ToolProvider.findFirst("javap").get()
            PrintWriter(text).use { out -> javap.run(out, out, "-c", "-p", "-cp", place.path, *names.toTypedArray()) }
            text.toString().split("Compiled from \"").drop(1).forEach(::read)
            assertTrue(settings.size > 150 && uses.size > 2000)
        }

        private fun read(printed: String) {
            val owner = CLASS.find(printed)!!.groupValues[1].replace('.', '/')
            sourceOf[owner] = printed.substringBefore('"')
            var current: MutableList<Use>? = null
            for (line in printed.lineSequence()) {
                METHOD.matchEntire(line)?.let { current = uses.getOrPut(Member(owner, it.groupValues[1])) { ArrayList() } }
                if (line == "  static {};") current = uses.getOrPut(Member(owner, "<clinit>")) { ArrayList() }
                val (kind, other, name, type) = USE.find(line)?.destructured ?: continue
                current?.add(Use(Member(other.ifEmpty { owner }, name), kind == "Field", type.substringBefore(')')))
            }
        }

        /** All settings that the methods in [start] read, also through others that are given the settings. */
        fun readBy(start: List<Member>): Set<String> {
            val found = HashSet<String>()
            val seen = HashSet<Member>()
            val waiting = ArrayDeque(start)
            while (waiting.isNotEmpty()) {
                val member = waiting.removeLast()
                if (!seen.add(member)) continue
                val own = member.name.removePrefix("get").replaceFirstChar(Char::lowercaseChar)
                methodsOf[member.owner].orEmpty()
                    .filter { it.startsWith("${member.name}\$lambda\$") || it.startsWith("${own}_delegate\$lambda\$") }
                    .mapTo(waiting) { Member(member.owner, it) }
                for (use in uses[member].orEmpty()) {
                    val target = use.target
                    when {
                        target.owner == CONFIG -> {
                            val setting = if (use.isField) target.name.takeIf { it in settings } else getters[target.name]
                            if (setting != null) found += setting else if (!use.isField && !AS_A_WHOLE.matches(target.name)) waiting += target
                        }
                        target.owner == REFRESH_ON -> if (member.owner == REFRESH_ON) waiting += target
                        !use.isField && target.owner != STORE && ("$CONFIG;" in use.parameters || "$STORE;" in use.parameters) -> waiting += target
                    }
                }
            }
            return found
        }
    }

    private class Feature(val file: String, val reads: Set<String>, val refreshesOn: Set<String>, val isToldOfAll: Boolean)

    private val features = Code.uses.keys.groupBy { Code.sourceOf.getValue(it.owner) }.filterKeys { it != "RefreshOn.kt" && it != "HookConfigStore.kt" }
        .mapNotNull { (file, members) ->
            val targets = members.flatMap { Code.uses.getValue(it) }.filter { !it.isField }.map { it.target }
            val lists = targets.filter { it.owner == REFRESH_ON }.distinct()
            val isToldOfAll = Member(STORE, "addOnChangeListener") in targets
            if (lists.isEmpty() && !isToldOfAll) null else Feature(file, Code.readBy(members), Code.readBy(lists), isToldOfAll)
        }

    @Test
    fun `each feature is told of every setting that it reads`() {
        assertTrue("only ${features.map { it.file }}", features.count { it.refreshesOn.isNotEmpty() } >= 14)
        val missing = features.filter { !it.isToldOfAll }.flatMap { feature ->
            (feature.reads - feature.refreshesOn).sorted().map { "${feature.file} reads $it, but is not told when it changes: add it in RefreshOn.kt" }
        }
        assertEquals("", missing.joinToString("\n"))
    }

    @Test
    fun `whoever shows the current goes by the unit that was chosen`() {
        val showing = Code.uses.filter { (_, uses) -> uses.any { it.target.name == "read" && it.target.owner.substringAfterLast('/') in READ_THE_CURRENT } }
            .keys.map { Code.sourceOf.getValue(it.owner) }.toSet() - setOf("SegmentTokens.kt", "DeviceTokens.kt")
        assertEquals(setOf("BatteryHookStrategy.kt", "ClockHookStrategy.kt", "DualRowStatusBarStrategy.kt"), showing)
        for (file in showing) assertTrue(file, "batteryDetailCurrentRatio" in features.single { it.file == file }.reads)
    }

    @Test
    fun `nobody else starts over with every setting`() {
        assertEquals("use observeStatusBar() and RefreshOn, or compare in the listener and say so here", TOLD_OF_ALL.keys, features.filter { it.isToldOfAll }.map { it.file }.toSet())
    }

    /** For [setting] changed and nothing else. */
    private fun changed(setting: String): StatusBarConfig = StatusBarConfig().also { config ->
        val field = Code.settings.getValue(setting).apply { isAccessible = true }
        field.set(
            config,
            when (val value = field.get(config)) {
                is Boolean -> !value
                is Int -> value + 1
                is Float -> value + .1f
                is String -> "${value}x"
                is Set<*> -> value + "x"
                is List<*> -> value + "x"
                is FiveGaStyle -> value.copy(enabled = !value.enabled)
                is KeyShortcut -> KeyShortcut(KeyAction.entries.first { it != value.action })
                else -> error("$setting needs a value to try")
            }
        )
    }

    private val lists: Map<String, (StatusBarConfig) -> Any> = RefreshOn::class.java.declaredMethods
        .filter { it.parameterTypes.contentEquals(arrayOf(StatusBarConfig::class.java)) && !it.isSynthetic }
        .associate { method -> method.name to { config -> method.apply { isAccessible = true }.invoke(RefreshOn, config) } }

    private fun toldOf(setting: String) = lists.filterValues { it(changed(setting)) != it(StatusBarConfig()) }.keys - "fonts"

    @Test
    fun `a change shows in every list that has the setting`() {
        for (name in lists.keys) {
            val inIt = Code.readBy(listOf(Member(REFRESH_ON, name)))
            assertTrue(name, inIt.isNotEmpty())
            assertEquals(name, inIt, Code.settings.keys.filterTo(HashSet()) { name in toldOf(it) || name == "fonts" && it in inIt })
        }
    }

    @Test
    fun `a slider only reaches what it is for`() {
        assertEquals(setOf("netSpeed"), toldOf("netSpeedScale"))
        assertEquals(setOf("battery"), toldOf("batteryIconScale"))
        assertEquals(setOf("wifi"), toldOf("wifiCustomIconScale"))
        assertEquals(setOf("mobile"), toldOf("stackedSignalScale"))
        assertEquals(setOf("margins", "island"), toldOf("rowLeftMarginDp"))
        assertEquals(emptySet<String>(), toldOf("gestureSingleTap"))
        assertEquals("for the current in the texts", setOf("battery", "clock", "rows", "dualRow"), toldOf("batteryDetailCurrentRatio"))
    }

    /** HyperOS asks for these only when an icon is put in, which the two rows do for those at the start of the first one. */
    @Test
    fun `parts of an icon at the start of the first row come back at once`() {
        for (setting in listOf(
            "mobileHideType", "mobileStandaloneType", "mobileHideActivity", "mobileHideRoam", "mobileHideSmallRoam",
            "mobileDisableGlobalRoam", "mobileHideVolteNoService", "mobileHideVowifi", "mobileHideHd", "stackedSignalEnabled",
            "wifiHideActivity", "wifiStandardMode", "wifiActivityRight"
        )) assertTrue(setting, "dualRow" in toldOf(setting))
    }

    @Test
    fun `hooks that every image passes through wait until they are needed`() {
        val upToTheHook = Regex("""\(\s*ImageView::class\.java,\s*"set\w+"[\s\S]*?ReflectHelper\.hook""")
        val found = File("src/main/java/${REFRESH_ON.substringBeforeLast('/')}").walk().filter { it.extension == "kt" }
            .flatMap { file -> upToTheHook.findAll(file.readText()).map { file.name to it.value } }.toList()
        assertEquals(4, found.size)
        assertEquals(emptyList<String>(), found.filter { "config.whenNeeded(" !in it.second }.map { it.first })
    }

    private companion object {
        const val CONFIG = "com/eggfine/hypergo/hook/core/StatusBarConfig"
        const val STORE = "com/eggfine/hypergo/hook/core/HookConfigStore"
        const val REFRESH_ON = "com/eggfine/hypergo/hook/rules/systemui/statusbar/RefreshOn"
        val PACKAGES = setOf(CONFIG.substringBeforeLast('/'), REFRESH_ON.substringBeforeLast('/'))

        val READ_THE_CURRENT = setOf("BatteryCurrent\$Companion", "BatteryValues\$Companion")

        /** These take all settings along without looking at any of them. */
        val AS_A_WHOLE = Regex("""copy(\${'$'}default)?|<init>|equals|hashCode|toString|component\d+|writeTo|stored|with[A-Z]\w*""")

        val CLASS = Regex("""(?:class|interface) ([\w.$]+)""")
        val METHOD = Regex("""  \S.*?([\w$<>]+)\(.*\).*;""")
        val USE = Regex("""// (?:Interface)?(Method|Field) (?:"?([\w/$]+)"?\.)?"?([\w$<>]+)"?:(\S+)""")

        /** Those that do not go by [RefreshOn], and why. */
        val TOLD_OF_ALL = mapOf(
            "NotificationGlyphStrategy.kt" to "compares by itself, and looks for its pictures until they are there",
            "NotificationMaxNumberStrategy.kt" to "compares by itself",
            "RealSignalLevelStrategy.kt" to "compares by itself",
            "RegionSamplingStrategy.kt" to "compares by itself"
        )
    }
}
