package com.eggfine.hypergo.ui

import androidx.compose.runtime.saveable.Saver
import androidx.lifecycle.SavedStateHandle

/** Where the user is in the app. */
internal data class Place(val tab: HyperGoTab = HyperGoTab.HOME, val pages: List<HyperGoSubPage> = emptyList())

private const val TAB = "tab"
private const val PAGES = "pages"

/** They show something that is not stored anywhere yet, so after the app was ended there is nothing left to show. */
private val PAGES_OF_A_DRAFT = setOf(HyperGoSubPage.LIGHT_WORKSHOP, HyperGoSubPage.SHARE_SETTINGS, HyperGoSubPage.IMPORT_SETTINGS)

private val PROCESS = System.nanoTime()

/** Goes into the key of [page] on the screen. Where such a page was scrolled to ends with its draft, and is not for the next one. */
internal fun draftOf(page: HyperGoSubPage): Long = if (page in PAGES_OF_A_DRAFT) PROCESS else 0L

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

/** Keeps a choice by its name, as [place] does. The entry itself would be kept with the name of its class, which R8 makes up anew for every version. */
internal inline fun <reified T : Enum<T>> nameSaver(): Saver<T?, String> =
    Saver({ it?.name }, { name -> enumValues<T>().firstOrNull { it.name == name } })

/** The same for a choice that is always made: [default] stands in for the name of another version. */
internal inline fun <reified T : Enum<T>> nameSaver(default: T): Saver<T, String> =
    Saver({ it.name }, { name -> enumValues<T>().firstOrNull { it.name == name } ?: default })
