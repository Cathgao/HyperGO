package com.eggfine.hypergo.ui

import androidx.lifecycle.SavedStateHandle

/** Where the user is in the app. */
internal data class Place(val tab: HyperGoTab = HyperGoTab.HOME, val pages: List<HyperGoSubPage> = emptyList())

private const val TAB = "tab"
private const val PAGES = "pages"

/** They show something that is not stored anywhere yet, so after the app was ended there is nothing left to show. */
private val PAGES_OF_A_DRAFT = setOf(HyperGoSubPage.LIGHT_WORKSHOP, HyperGoSubPage.SHARE_SETTINGS, HyperGoSubPage.IMPORT_SETTINGS)

/** Kept by name, as the app may have been updated in between. What it no longer knows is left out. */
internal var SavedStateHandle.place: Place
    get() {
        val tab = get<String>(TAB)
        val pages = get<ArrayList<String>>(PAGES).orEmpty()
        return Place(
            tab = HyperGoTab.entries.firstOrNull { it.name == tab } ?: HyperGoTab.HOME,
            pages = pages.mapNotNull { name -> HyperGoSubPage.entries.firstOrNull { it.name == name } }
                .takeWhile { it !in PAGES_OF_A_DRAFT }
        )
    }
    set(value) {
        set(TAB, value.tab.name)
        set(PAGES, value.pages.mapTo(ArrayList()) { it.name })
    }
