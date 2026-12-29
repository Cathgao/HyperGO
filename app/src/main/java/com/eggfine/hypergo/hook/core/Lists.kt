package com.eggfine.hypergo.hook.core

private val SEPARATORS = charArrayOf(',', ';', '\n', '\r', ' ', '\t')

/** The parts of a list of packages that somebody typed, or that the app has stored. */
internal fun packageList(text: String): List<String> = text.split(*SEPARATORS).map { it.trim() }.filter { it.isNotEmpty() }.distinct()

/** The parts of a stored list. */
internal fun csvList(text: String?): List<String> = text?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
