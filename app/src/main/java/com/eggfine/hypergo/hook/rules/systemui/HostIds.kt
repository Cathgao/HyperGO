package com.eggfine.hypergo.hook.rules.systemui

import android.annotation.SuppressLint
import android.content.res.Resources
import java.util.concurrent.ConcurrentHashMap

/**
 * Ids of resources of SystemUI and its plugins by their names. They stay the same for as long as the process runs, but
 * asking for one is slow, and every change of the signal needs a dozen of them. 0 stands for one that does not exist.
 */
internal object HostIds {
    private val views = ConcurrentHashMap<String, ConcurrentHashMap<String, Int>>()
    private val sizes = ConcurrentHashMap<String, ConcurrentHashMap<String, Int>>()

    fun id(resources: Resources, packageName: String, name: String): Int = find(views, resources, packageName, name, "id")

    fun dimen(resources: Resources, packageName: String, name: String): Int = find(sizes, resources, packageName, name, "dimen")

    @SuppressLint("DiscouragedApi")
    private fun find(
        known: ConcurrentHashMap<String, ConcurrentHashMap<String, Int>>, resources: Resources, packageName: String, name: String, type: String
    ): Int = known.getOrPut(packageName) { ConcurrentHashMap() }.getOrPut(name) { resources.getIdentifier(name, type, packageName) }
}
