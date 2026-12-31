package com.eggfine.hypergo

import android.app.Application
import androidx.annotation.StringRes
import com.eggfine.hypergo.data.Framework
import com.eggfine.hypergo.data.HyperGoPreferences
import com.eggfine.hypergo.data.TempSourceAvailability
import com.eggfine.hypergo.ui.share.Bundles
import com.eggfine.hypergo.utils.IdleMemory
import io.github.libxposed.service.XposedServiceHelper

class HyperGoApp : Application() {

    companion object {
        @Volatile
        lateinit var instance: HyperGoApp
            private set

        /** Localized text for code that runs outside composition. */
        fun str(@StringRes id: Int, vararg args: Any): String {
            // Text without arguments may contain a literal '%', so it must not go through the formatter.
            return if (args.isEmpty()) instance.getString(id) else instance.getString(id, *args)
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        // Android reads them in the background, while the first page is not there yet to wait for them.
        HyperGoPreferences.preload(this)
        registerActivityLifecycleCallbacks(IdleMemory)
        runCatching {
            XposedServiceHelper.registerListener(Framework)
        }
        TempSourceAvailability.detectOnceAsync()
        Bundles.tidyLater(this)
    }
}
