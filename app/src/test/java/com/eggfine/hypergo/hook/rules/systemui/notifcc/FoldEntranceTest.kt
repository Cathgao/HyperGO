package com.eggfine.hypergo.hook.rules.systemui.notifcc

import com.eggfine.hypergo.hook.core.ReflectHelper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/** The classes below have the names of the members that 4.0.6 and 4.0.10 both have. */
class FoldEntranceTest {
    private val calls = mutableListOf<String>()

    @Suppress("unused")
    private inner class Manager {
        fun cancelAsUser(tag: String?, id: Int, user: String) {
            calls += "cancel $tag $id $user"
        }

        fun cancelAll() {
            calls += "cancel all"
        }
    }

    @Suppress("unused")
    private class Tracker {
        fun getUserHandle() = "owner"
    }

    @Suppress("unused", "PropertyName")
    private inner class Controller(manager: Any?) {
        private val `mNm$delegate`: Any = lazyOf(manager)
        private val userTracker = Tracker()
        var entranceShowing = true
        var lastEntrancePackageList: List<String> = listOf("com.example")

        fun checkFoldEntrance(isNeeded: Boolean, user: String) {
            calls += "check $isNeeded $user"
        }
    }

    @Suppress("unused")
    private class Coordinator(private val foldEntranceController: Any, private val isNeeded: Boolean) {
        fun shouldShow() = isNeeded
    }

    @After
    fun forget() = ReflectHelper.clearCaches()

    @Test
    fun onlyTheEntranceIsTakenBack() {
        val controller = Controller(Manager())
        FoldEntrance.remove(controller)
        assertEquals(listOf("cancel UNIMPORTANT ${"UNIMPORTANT".hashCode()} owner"), calls)
        assertEquals(false, controller.entranceShowing)
        assertEquals(emptyList<String>(), controller.lastEntrancePackageList)
    }

    @Test
    fun theEntranceOfTheUserInQuestionIsTakenBack() {
        FoldEntrance.remove(Controller(Manager()), "guest")
        assertEquals(listOf("cancel UNIMPORTANT ${"UNIMPORTANT".hashCode()} guest"), calls)
    }

    @Test
    fun withoutAManagerHyperOsStillKnowsOfTheEntrance() {
        val controller = Controller(null)
        FoldEntrance.remove(controller)
        FoldEntrance.remove(Any())
        assertEquals(emptyList<String>(), calls)
        assertEquals(true, controller.entranceShowing)
    }

    @Test
    fun hyperOsDecidesWhetherTheEntranceComesBack() {
        FoldEntrance.check(Coordinator(Controller(null), isNeeded = true))
        FoldEntrance.check(Coordinator(Controller(null), isNeeded = false))
        FoldEntrance.check(Any())
        assertEquals(listOf("check true owner", "check false owner"), calls)
    }
}
