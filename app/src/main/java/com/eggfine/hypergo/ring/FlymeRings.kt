package com.eggfine.hypergo.ring

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.core.content.edit
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.FlymePack
import com.eggfine.hypergo.hook.rules.telecom.RingBridge
import com.eggfine.hypergo.hook.rules.telecom.RingBridge.Card
import java.io.File
import org.json.JSONArray

/** One ringtone of Flyme by the [name] of its file, and by the [title] that Flyme shows. */
internal class FlymeRing(val name: String, val title: String) {
    fun file(context: Context) = File(FlymePack.RINGS.home(context), "$name.ogg")
}

/** The ringtones of Flyme on this phone, from [FlymePack.RINGS]. */
internal object FlymeRings {
    private const val FOLDER = "Ringtones/"
    private const val BEFORE = "before"

    /** In the order of Flyme. */
    fun all(context: Context): List<FlymeRing> {
        val titles = context.resources.getStringArray(R.array.fly_ring_titles)
        return RingScore.NAMES.mapIndexed { i, name -> FlymeRing(name, titles[i]) }
    }

    private fun store(context: Context) = context.getSharedPreferences("flyme_rings", Context.MODE_PRIVATE)

    /**
     * Makes [ring] the ringtone. It goes to the ringtones of the phone first, where it stays, so that it also rings
     * without HyperGO and can be chosen for a contact.
     */
    fun use(context: Context, ring: FlymeRing, card: Card, now: RingBridge.Current): Boolean {
        val uri = publish(context, ring) ?: return false
        remember(context, now)
        val resolver = context.contentResolver
        // The long form is still right after the phone has counted its media anew.
        val lasting = runCatching { resolver.canonicalize(uri) }.getOrNull() ?: uri
        return ParcelFileDescriptor.open(ring.file(context), ParcelFileDescriptor.MODE_READ_ONLY).use { RingBridge.set(card.keys, lasting.toString(), it) }
    }

    private fun publish(context: Context, ring: FlymeRing): Uri? {
        val resolver = context.contentResolver
        val place = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val source = ring.file(context)
        val mine = "${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.SIZE}=?"
        resolver.query(place, arrayOf(MediaStore.MediaColumns._ID), mine, arrayOf(FOLDER, source.name, source.length().toString()), null)?.use {
            if (it.moveToFirst()) return Uri.withAppendedPath(place, it.getLong(0).toString())
        }
        val uri = resolver.insert(place, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, source.name)
            put(MediaStore.MediaColumns.MIME_TYPE, "audio/ogg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, FOLDER)
            put(MediaStore.Audio.AudioColumns.IS_RINGTONE, true)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }) ?: return null
        val isDone = runCatching {
            resolver.openOutputStream(uri)!!.use { to -> source.inputStream().use { it.copyTo(to) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) > 0
        }.getOrDefault(false)
        if (!isDone) resolver.delete(uri, null, null)
        return uri.takeIf { isDone }
    }

    /** What rang before the first ringtone of Flyme, by card. */
    private fun remember(context: Context, now: RingBridge.Current) {
        val old = before(context)
        // One that came from somewhere else in the meantime is the one to go back to.
        val next = now.uris.mapIndexed { i, uri -> if (now.files[i]?.let(RingScore::nameOf) == null || old == null) uri.orEmpty() else old[i] }
        store(context).edit { putString(BEFORE, JSONArray(next).toString()) }
    }

    private fun before(context: Context): List<String>? = store(context).getString(BEFORE, null)?.let { text ->
        runCatching { JSONArray(text).let { list -> List(list.length()) { list.getString(it) } } }.getOrNull()?.takeIf { it.size == 3 }
    }

    /** Whether [now] can be taken back. */
    fun canGoBack(context: Context, now: RingBridge.Current) = now.files.any { it?.let(RingScore::nameOf) != null } && before(context) != null

    fun goBack(context: Context, now: RingBridge.Current): Boolean {
        val before = before(context) ?: return false
        return now.files.indices.all { i -> now.files[i]?.let(RingScore::nameOf) == null || RingBridge.set(1 shl i, before[i].ifEmpty { null }) }
    }
}
