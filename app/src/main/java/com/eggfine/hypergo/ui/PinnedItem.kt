package com.eggfine.hypergo.ui

import com.eggfine.hypergo.ui.search.FeatureSearchIndex
import com.eggfine.hypergo.ui.search.SearchableFeature

/** A page or a single setting that the user pinned to the home page. */
sealed interface PinnedItem {
    val page: HyperGoSubPage

    /** What is stored for the item. */
    val key: String

    data class Page(override val page: HyperGoSubPage) : PinnedItem {
        override val key: String get() = PAGE_PREFIX + page.name
    }

    data class Setting(val feature: SearchableFeature) : PinnedItem {
        override val page: HyperGoSubPage get() = feature.targetPage
        override val key: String get() = feature.id
    }

    companion object {
        private const val PAGE_PREFIX = "page:"

        /** `null` for something this version does not have any more. */
        fun fromKey(key: String): PinnedItem? =
            if (key.startsWith(PAGE_PREFIX)) {
                val name = key.removePrefix(PAGE_PREFIX)
                HomeCategory.settingPages.firstOrNull { it.name == name }?.let(::Page)
            } else {
                FeatureSearchIndex.byId(key)?.let(::Setting)
            }
    }
}
