package com.eggfine.hypergo.hook.compat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * tools/compat/check.py wrote down which way finds what in every known version of every app. These tests see to it that
 * nobody takes out a way that a version still needs, as nothing else would tell before someone with that version does.
 */
class CompatLedgerTest {
    private class Line(val kind: String, val version: String, val key: String, val what: String)

    private fun ledger(app: AppTargets): List<Line> = javaClass.getResourceAsStream("/compat/${app.app}.txt")
        ?.bufferedReader()?.readLines().orEmpty()
        .map { it.split('\t') }
        .filter { it[0] == "way" || it[0] == "absent" }
        .map { Line(it[0], it[1], it[2], it[3]) }

    @Test
    fun noVersionLosesAWay() {
        val lost = Targets.all.flatMap { app ->
            ledger(app).filter { line ->
                val target = app.targets.firstOrNull { it.key == line.key }
                target == null || target.ways.none { it.what == line.what && it.on.covers(line.version, app.versions) }
            }.map { "${app.app} ${it.version} needs #${it.key}: ${it.what}" }
        }
        assertEquals("Put these back, or see docs/compat.md if they were changed on purpose", emptyList<String>(), lost)
    }

    @Test
    fun everyVersionIsLookedAfter() {
        for (app in Targets.all) for (version in app.versions) for (target in app.targets) {
            val ways = target.ways.filter { it.on !== Span.UNSEEN }
            if (ways.isEmpty()) continue
            assertTrue("${app.app} $version has no way to #${target.key}", ways.any { it.on.covers(version, app.versions) })
        }
    }

    @Test
    fun everyWayWasChecked() {
        for (app in Targets.all) {
            val known = ledger(app).map { Triple(it.version, it.key, it.what) }.toSet()
            for (target in app.targets) for (way in target.ways) for (version in app.versions) {
                if (!way.on.covers(version, app.versions)) continue
                // What is absent needs nothing else.
                if (target.ways.any { it.kind == Way.Kind.ABSENT && it.on.covers(version, app.versions) } && way.kind != Way.Kind.ABSENT) continue
                assertTrue(
                    "Run tools/compat/check.py --write: ${app.app} $version #${target.key}, ${way.what}",
                    Triple(version, target.key, way.what) in known
                )
            }
        }
    }

    @Test
    fun namesAreRight() {
        for (app in Targets.all) {
            assertEquals(app.app, app.versions.distinct(), app.versions)
            assertEquals(app.app, emptyList<String>(), app.targets.groupBy { it.key }.filter { it.value.size > 1 }.keys.toList())
            for (target in app.targets) for (way in target.ways) for (version in way.on.named) {
                assertTrue("${app.app} #${target.key} names an unknown version $version", version in app.versions)
            }
        }
        assertEquals(Targets.all.map { it.app }.distinct(), Targets.all.map { it.app })
    }

    @Test
    fun spansCoverWhatTheySay() {
        val versions = listOf("1", "2", "3")
        assertEquals(versions, versions.filter { Span.ALL.covers(it, versions) })
        assertEquals(listOf("1", "2"), versions.filter { upTo("2").covers(it, versions) })
        assertEquals(listOf("2", "3"), versions.filter { since("2").covers(it, versions) })
        assertEquals(listOf("2"), versions.filter { Span("2", "2").covers(it, versions) })
        assertEquals(emptyList<String>(), versions.filter { Span.UNSEEN.covers(it, versions) })
    }
}
