package com.eggfine.hypergo.hook.core

import android.app.ActivityManager
import android.content.Context
import android.os.Process
import android.os.UserHandle

private const val UIDS_PER_USER = 100_000

/** SystemUI runs once for all users. This is [context] for the one who uses the phone now, or null when that cannot be had. */
internal fun contextOfCurrentUser(context: Context): Context? = runCatching {
    val id = ReflectHelper.invokeStaticMethod(ActivityManager::class.java, "getCurrentUser") as? Int ?: return null
    if (id == Process.myUid() / UIDS_PER_USER) return context
    context.javaClass.getMethod("createContextAsUser", UserHandle::class.java, Int::class.javaPrimitiveType)
        .invoke(context, UserHandle.getUserHandleForUid(id * UIDS_PER_USER), 0) as Context
}.getOrNull()
