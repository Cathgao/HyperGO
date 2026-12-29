package com.eggfine.hypergo.alive

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.opengl.GLES30
import android.util.Log
import android.util.LruCache
import com.eggfine.hypergo.alive.gl.GlContext
import com.eggfine.hypergo.alive.scene.AliveRenderer
import com.eggfine.hypergo.alive.scene.PhotoRenderer
import com.eggfine.hypergo.alive.scene.PhotoSetup
import com.eggfine.hypergo.alive.scene.Renderers
import com.eggfine.hypergo.utils.IdleMemory
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/** Still pictures of the wallpapers, drawn by the same code as the moving ones. */
object AliveSnapshots {
    private data class Key(val id: String, val scene: AliveScene, val dark: Boolean, val width: Int, val height: Int, val version: Long)

    private val worker = Executors.newSingleThreadExecutor { Thread(it, "HyperGoAliveStill") }.asCoroutineDispatcher()
    private val cache = object : LruCache<Key, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: Key, value: Bitmap) = value.byteCount
    }

    init {
        IdleMemory.whenHidden(cache::evictAll)
    }

    suspend fun take(
        context: Context, wallpaper: AliveWallpaper, scene: AliveScene, dark: Boolean, width: Int, height: Int
    ): Bitmap? {
        // Only these two change with the settings.
        val version = if (wallpaper.series == AliveSeries.PHOTO || wallpaper.series == AliveSeries.WORD) AliveSettings.of(context).version else 0
        return keep(Key(wallpaper.id, scene, dark, width, height, version.toLong())) {
            if (wallpaper.series == AliveSeries.FLOWER) film(context, wallpaper, scene, width, height)
            else draw(scene, dark, width, height) { Renderers.create(context.applicationContext, wallpaper) }
        }
    }

    /** The photo wallpaper with other effects than the chosen ones. */
    internal suspend fun effect(context: Context, setup: PhotoSetup, scene: AliveScene, dark: Boolean, width: Int, height: Int): Bitmap? {
        val id = with(setup) { "photo:$aod:$lock:$home:$lockColor:$homeColor:$shift:$homeShift" }
        return keep(Key(id, scene, dark, width, height, AlivePhotos.stamp(context))) {
            draw(scene, dark, width, height) { PhotoRenderer(context.applicationContext, setup) }
        }
    }

    private suspend fun keep(key: Key, make: () -> Bitmap?): Bitmap? {
        cache[key]?.let { return it }
        return withContext(worker) {
            cache[key] ?: runCatching(make).onFailure { Log.w("HyperGoAlive", "still", it) }.getOrNull()?.also { cache.put(key, it) }
        }
    }

    private fun draw(scene: AliveScene, dark: Boolean, width: Int, height: Int, create: () -> AliveRenderer): Bitmap? {
        val gl = GlContext()
        try {
            if (!gl.picture(width, height)) return null
            val renderer = create()
            try {
                renderer.resize(width, height)
                renderer.playing(true)
                renderer.show(scene, dark, false)
                // Early on, the relief of the profile looks most like a face.
                repeat(4) { renderer.advance(.1f, 1f) }
                GLES30.glViewport(0, 0, width, height)
                GLES30.glClearColor(0f, 0f, 0f, 1f)
                GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
                renderer.draw()
                return gl.read(width, height)
            } finally {
                renderer.delete()
            }
        } finally {
            gl.delete()
        }
    }

    private fun film(context: Context, wallpaper: AliveWallpaper, scene: AliveScene, width: Int, height: Int): Bitmap? {
        val file = OriginalFiles.flower(context, wallpaper.variant)
        if (!file.isFile) return null
        val source = MediaMetadataRetriever()
        try {
            source.setDataSource(file.path)
            val at = when (scene) { AliveScene.AOD -> 400_000L; AliveScene.KEYGUARD -> 3_700_000L; AliveScene.UNLOCKED -> 7_200_000L }
            return source.getScaledFrameAtTime(at, MediaMetadataRetriever.OPTION_CLOSEST, width, height)
        } finally {
            source.release()
        }
    }
}
