package com.eggfine.hypergo.hook.core

/** What `system_server` tells the app about the package to share. Only the system can start that activity. */
internal object AppShareContract {
    const val APP = "com.eggfine.hypergo"
    const val ACTIVITY = "com.eggfine.hypergo.ui.share.ShareAppActivity"

    const val EXTRA_PACKAGE = "package"
    const val EXTRA_LABEL = "label"
    const val EXTRA_VERSION = "version"
    /** The paths of the package and its splits, as another user's copy of it may not be visible to the app. */
    const val EXTRA_FILES = "files"
}
