package com.eggfine.hypergo.hook.rules.systemui.statusbar

import java.util.Collections
import java.util.WeakHashMap

/** The class loaders of the plugin that have their hooks. An update of the plugin brings a new one while SystemUI goes on. */
internal class SeenLoaders {
    private val loaders: MutableSet<ClassLoader> = Collections.newSetFromMap(WeakHashMap())

    val count: Int get() = synchronized(loaders) { loaders.size }

    /** False if [loader] was added before. */
    fun add(loader: ClassLoader): Boolean = synchronized(loaders) { loaders.add(loader) }
}
