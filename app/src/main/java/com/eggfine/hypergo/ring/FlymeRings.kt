package com.eggfine.hypergo.ring

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.edit
import com.eggfine.hypergo.hook.rules.telecom.RingBridge
import java.io.File
import org.json.JSONArray

/** One sound of Flyme by the [name] of its file, and by the [title] that Flyme shows. */
internal class FlymeRing(val kind: RingKind, val name: String, val title: String) {
    fun file(context: Context) = File(kind.pack.home(context), "$name.ogg")
}

/** The sounds of Flyme on this phone, from the pack of each [RingKind]. */
internal object FlymeRings {

    /** In the order of Flyme. */
    fun all(context: Context, kind: RingKind): List<FlymeRing> {
        val titles = context.resources.getStringArray(kind.titles)
        return kind.place.names.mapIndexed { i, name -> FlymeRing(kind, name, titles[i]) }
    }

    private fun store(context: Context) = context.getSharedPreferences("flyme_rings", Context.MODE_PRIVATE)

    /**
     * Makes [ring] the sound of those that [keys] stands for, as a set of bits. It goes to the sounds of the phone first,
     * where it stays, so that it also rings without HyperGO and can be chosen for a contact or an app.
     */
    fun use(context: Context, ring: FlymeRing, keys: Int, now: RingBridge.Current): Boolean {
        val uri = publish(context, ring) ?: return false
        remember(context, ring.kind, now)
        val resolver = context.contentResolver
        // The long form is still right after the phone has counted its media anew.
        val lasting = runCatching { resolver.canonicalize(uri) }.getOrNull() ?: uri
        return ParcelFileDescriptor.open(ring.file(context), ParcelFileDescriptor.MODE_READ_ONLY).use { RingBridge.set(ring.kind.place, keys, lasting.toString(), it) }
    }

    private fun publish(context: Context, ring: FlymeRing): Uri? {
        val resolver = context.contentResolver
        val place = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val source = ring.file(context)
        val mine = "${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.SIZE}=?"
        resolver.query(place, arrayOf(MediaStore.MediaColumns._ID), mine, arrayOf(ring.kind.folder, source.name, source.length().toString()), null)?.use {
            if (it.moveToFirst()) return Uri.withAppendedPath(place, it.getLong(0).toString())
        }
        val uri = resolver.insert(place, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, source.name)
            put(MediaStore.MediaColumns.MIME_TYPE, "audio/ogg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, ring.kind.folder)
            put(ring.kind.column, true)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }) ?: return null
        val isDone = runCatching {
            resolver.openOutputStream(uri)!!.use { to -> source.inputStream().use { it.copyTo(to) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) > 0
        }.getOrDefault(false)
        if (!isDone) resolver.delete(uri, null, null)
        return uri.takeIf { isDone }
    }

    private fun key(kind: RingKind) = if (kind == RingKind.CALL) "before" else "before_" + kind.name.lowercase()

    /** What was heard before the first sound of Flyme, in the order of the keys. */
    private fun remember(context: Context, kind: RingKind, now: RingBridge.Current) {
        val old = before(context, kind)
        // One that came from somewhere else in the meantime is the one to go back to.
        val next = now.uris.mapIndexed { i, uri -> if (now.files[i]?.let(kind.place::nameOf) == null) uri.orEmpty() else old?.get(i).orEmpty() }
        store(context).edit { putString(key(kind), JSONArray(next).toString()) }
    }

    private fun before(context: Context, kind: RingKind): List<String>? = store(context).getString(key(kind), null)?.let { text ->
        runCatching { JSONArray(text).let { list -> List(list.length()) { list.getString(it) } } }.getOrNull()?.takeIf { it.size >= kind.place.keys.size }
    }

    /** Whether [now] can be taken back. */
    fun canGoBack(context: Context, kind: RingKind, now: RingBridge.Current) = now.files.any { it?.let(kind.place::nameOf) != null } && before(context, kind) != null

    fun goBack(context: Context, kind: RingKind, now: RingBridge.Current): Boolean {
        val before = before(context, kind) ?: return false
        // Where nobody knows what it was, messages and the calendar sound like all others.
        val others = if (kind == RingKind.MESSAGE || kind == RingKind.CALENDAR) Settings.System.getString(context.contentResolver, Settings.System.NOTIFICATION_SOUND) else null
        return now.files.indices.all { i -> now.files[i]?.let(kind.place::nameOf) == null || RingBridge.set(kind.place, 1 shl i, before[i].ifEmpty { others }) }
    }
}
