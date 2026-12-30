package com.eggfine.hypergo.hook.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** What the hooks rely on when they look for members of a system that differs from phone to phone. */
class ReflectHelperTest {
    @Suppress("unused")
    private open class Base {
        private val hidden = "base"
        private var count = 1
        fun inherited() = "inherited"
    }

    @Suppress("unused", "FunctionName")
    private class Host : Base() {
        val own = "own"
        fun `update$12`() = "suffix"
        fun `update$1b`() = "no suffix of R8"
        fun `exact$3`(x: Int) = "suffix $x"
        fun exact(x: Int) = "exact $x"
        fun title(x: Int) = "id $x"
        fun title(x: CharSequence?) = "text $x"
        fun wide(x: Long) = "long $x"
        fun part(x: Float) = "float $x"
        fun nothing(): String? = null
        fun fails(): String = error("no")
        fun getValue() = 7
    }

    /** As `QSTile` has it: a plain click is only there in the interface, and calls the one of the class. */
    @Suppress("unused")
    private interface Touched {
        fun click(from: String?): String
        fun click() = click(null)
    }

    private interface Tile : Touched

    private open class TileBase : Tile {
        override fun click(from: String?) = "click $from"
    }

    private class WifiTile : TileBase()

    private class Other {
        val own = "other"
    }

    @After
    fun forget() = ReflectHelper.clearCaches()

    @Test
    fun `finds fields up the class tree and tells apart what is missing`() = twice {
        val host = Host()
        assertEquals("own", ReflectHelper.getFieldValue<String>(host, "own"))
        assertEquals("base", ReflectHelper.getFieldValue<String>(host, "hidden"))
        assertNull(ReflectHelper.getFieldValue<String>(host, "gone"))
        assertEquals("other", ReflectHelper.getFieldValue<String>(Other(), "own"))
        assertEquals(true, ReflectHelper.setFieldValue(host, "count", 5))
        assertEquals(5, ReflectHelper.getFieldValue<Int>(host, "count"))
        assertEquals(false, ReflectHelper.setFieldValue(host, "gone", 5))
        assertNull(ReflectHelper.getFieldValue<String>(null, "own"))
    }

    @Test
    fun `prefers the exact name to one that R8 has changed`() = twice {
        val int = Int::class.javaPrimitiveType!!
        assertEquals("exact", ReflectHelper.findMethodExactOrR8(Host::class.java, "exact", int)?.name)
        assertEquals("update$12", ReflectHelper.findMethodExactOrR8(Host::class.java, "update")?.name)
        assertEquals("update$12", ReflectHelper.findMethodByNameOrR8(Host::class.java, "update", 0)?.name)
        assertEquals("exact", ReflectHelper.findMethodByNameOrR8(Host::class.java, "exact")?.name)
        assertEquals("inherited", ReflectHelper.findMethodByNameOrR8(Host::class.java, "inherited", 0)?.name)
        assertNull(ReflectHelper.findMethodExactOrR8(Host::class.java, "exact"))
        assertNull(ReflectHelper.findMethodByNameOrR8(Host::class.java, "exact", 2))
        assertNull(ReflectHelper.findMethodByNameOrR8(Host::class.java, "gone"))
        assertSame(
            ReflectHelper.findMethodExactOrR8(Host::class.java, "exact", int),
            ReflectHelper.findMethodExactOrR8(Host::class.java, "exact", int)
        )
    }

    @Test
    fun `calls what only an interface has a body for`() = twice {
        assertEquals("click null", ReflectHelper.invokeMethod(WifiTile(), "click"))
        assertEquals("click there", ReflectHelper.invokeMethod(WifiTile(), "click", "there"))
        assertNull(ReflectHelper.findMethodByNameOrR8(WifiTile::class.java, "click", 2))
    }

    @Test
    fun `calls the overload that takes the arguments`() = twice {
        val host = Host()
        assertEquals("id 3", ReflectHelper.invokeMethod(host, "title", 3))
        assertEquals("text a", ReflectHelper.invokeMethod(host, "title", "a"))
        assertEquals("text null", ReflectHelper.invokeMethod(host, "title", null))
        assertEquals("long 3", ReflectHelper.invokeMethod(host, "wide", 3))
        assertEquals("float 3.0", ReflectHelper.invokeMethod(host, "part", 3))
        assertEquals("inherited", ReflectHelper.invokeMethod(host, "inherited"))
        assertNull(ReflectHelper.invokeMethod(host, "wide", "text"))
        assertNull(ReflectHelper.invokeMethod(host, "nothing"))
        assertNull(ReflectHelper.invokeMethod(host, "fails"))
        assertNull(ReflectHelper.invokeMethod(host, "gone"))
    }

    @Test
    fun `reads the value of a flow`() = twice {
        assertNull(ReflectHelper.readStateFlowValue(null))
        assertNull(ReflectHelper.readStateFlowValue(Other()))
        assertEquals("flow", ReflectHelper.readStateFlowValue(Flow("flow")))
    }

    class Flow(val value: String)

    /** Once by searching and once from the cache. */
    private fun twice(check: () -> Unit) = repeat(2) { check() }
}
