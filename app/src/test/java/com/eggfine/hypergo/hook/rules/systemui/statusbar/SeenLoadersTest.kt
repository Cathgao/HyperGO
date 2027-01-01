package com.eggfine.hypergo.hook.rules.systemui.statusbar

import java.lang.ref.WeakReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeenLoadersTest {
    private class Loader : ClassLoader()

    private val seen = SeenLoaders()

    @Test fun eachLoaderCountsOnce() {
        val first = Loader()
        val updated = Loader()
        assertEquals(listOf(true, false, true, false, false), listOf(first, first, updated, first, updated).map(seen::add))
        assertEquals(2, seen.count)
    }

    @Test fun holdsNoLoaderItself() {
        val gone = addOne()
        for (i in 1..50) {
            if (gone.get() == null) break
            System.gc()
            Thread.sleep(20)
        }
        assertNull(gone.get())
        assertEquals(0, seen.count)
    }

    private fun addOne(): WeakReference<ClassLoader> = Loader().let {
        seen.add(it)
        WeakReference(it)
    }
}
