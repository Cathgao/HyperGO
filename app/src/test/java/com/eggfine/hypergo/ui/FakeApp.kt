package com.eggfine.hypergo.ui

import android.app.Application
import android.content.SharedPreferences
import com.eggfine.hypergo.data.MapPreferences
import java.lang.reflect.Proxy

/** An app without a phone. It keeps what is stored in its preferences. */
internal class FakeApp : Application() {
    private val stored = HashMap<String, SharedPreferences>()

    override fun getApplicationContext() = this

    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = stored.getOrPut(name) { memory(HashMap()) }

    private fun memory(values: MutableMap<String, Any?>) = object : SharedPreferences by MapPreferences(values) {
        override fun edit(): SharedPreferences.Editor {
            val type = SharedPreferences.Editor::class.java
            return Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { editor, method, args ->
                when (method.name) {
                    "apply" -> null
                    "commit" -> true
                    else -> {
                        when (method.name) {
                            "remove" -> values.remove(args[0])
                            "clear" -> values.clear()
                            else -> values[args[0] as String] = args[1]
                        }
                        editor
                    }
                }
            } as SharedPreferences.Editor
        }
    }
}
