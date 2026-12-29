package com.eggfine.hypergo.alive.scene

import android.content.Context
import com.eggfine.hypergo.alive.AliveDesign
import com.eggfine.hypergo.alive.AliveKnobs
import com.eggfine.hypergo.alive.AliveSeries
import com.eggfine.hypergo.alive.AliveWallpaper
import com.eggfine.hypergo.alive.MusicColors
import com.eggfine.hypergo.alive.OriginalFiles

internal object Renderers {
    /** Needs a current GL context. */
    fun create(context: Context, wallpaper: AliveWallpaper): AliveRenderer {
        val variant = wallpaper.variant
        val own = wallpaper.own
        return when (wallpaper.series) {
            AliveSeries.COSMIC -> CosmicRenderer(scenes(context, wallpaper))
            AliveSeries.PHOENIX -> PhoenixRenderer(scenes(context, wallpaper), tempo(own))
            AliveSeries.BUBBLE -> BubbleRenderer(scenes(context, wallpaper), pace(own))
            AliveSeries.MUSIC -> MusicRenderer(AliveKnobs.musicLook(own, variant), tempo(own), colors(own, variant))
            AliveSeries.FLOWER -> FilmRenderer(OriginalFiles.flower(context, variant))
            AliveSeries.PHOTO -> PhotoRenderer(context, PhotoSetup.of(context, own))
            AliveSeries.FLOW -> FlowRenderer(scenes(context, wallpaper))
            AliveSeries.RIBBON -> RibbonRenderer(scenes(context, wallpaper))
            AliveSeries.WORD -> WordRenderer(context, WordSetup.of(context, own))
        }
    }

    /** Turns the picture of [old] into that of [new] without building it again. Returns whether that was possible. */
    fun adopt(context: Context, renderer: AliveRenderer, old: AliveWallpaper, new: AliveWallpaper): Boolean {
        val own = new.own
        if (own == null || old.id != new.id || old.series != new.series || old.variant != new.variant) return false
        when (renderer) {
            is BubbleRenderer -> renderer.take(scenes(context, new), pace(own))
            is PhoenixRenderer -> renderer.take(scenes(context, new), tempo(own))
            is PhotoRenderer -> return renderer.take(PhotoSetup.of(context, own))
            is WordRenderer -> return renderer.take(WordSetup.of(context, own))
            is SceneRenderer -> renderer.take(scenes(context, new))
            is MusicRenderer -> return renderer.take(AliveKnobs.musicLook(own, new.variant), tempo(own), colors(own, new.variant),
                isNew = old.own?.colors != own.colors || old.own.shuffle != own.shuffle)
            else -> return false
        }
        return true
    }

    /** Three for the day and three for the night. */
    fun scenes(context: Context, wallpaper: AliveWallpaper): List<FloatArray> {
        val variant = wallpaper.variant
        val scenes = when (wallpaper.series) {
            AliveSeries.FLOW -> OwnScenes.flow(variant)
            AliveSeries.RIBBON -> OwnScenes.ribbon(variant)
            AliveSeries.BUBBLE -> SceneBook.of(context).bubble(variant)
            else -> SceneBook.of(context).scenes(wallpaper.series.name.lowercase(), variant)
        }
        return wallpaper.own?.let { AliveKnobs.scenes(it, scenes) } ?: scenes
    }

    private fun pace(own: AliveDesign?): BubblePace {
        fun share(key: String) = own?.numbers?.get(key) ?: 1f
        return BubblePace(share(AliveKnobs.SPEED), share(AliveKnobs.SWAY), share(AliveKnobs.LEAN))
    }

    private fun tempo(own: AliveDesign?) = own?.numbers?.get(AliveKnobs.SPEED) ?: 1f

    private fun colors(own: AliveDesign?, variant: Int): () -> FloatArray =
        { MusicColors.shades(AliveKnobs.musicColors(own) ?: MusicColors.random(), variant != 2) }
}
