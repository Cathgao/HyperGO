package com.eggfine.hypergo.hook.rules.systemui.media

import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Outline
import android.graphics.drawable.BitmapDrawable
import android.os.Handler
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import com.eggfine.hypergo.hook.core.MediaProgress
import com.eggfine.hypergo.hook.core.NotifAndControlCenterConfig
import com.eggfine.hypergo.hook.core.ReflectHelper
import java.util.WeakHashMap

/** The bars that are drawn by [ProgressLine], which every bar of its class asks for. Used on the main thread only. */
internal typealias ProgressLines = WeakHashMap<View, ProgressLine>

/**
 * One media card, the one among the notifications or the one in the island. [owner] is the class of HyperOS that fills it,
 * and [settings] gives `null` while HyperGO is paused. The island has two of the same views, which take turns while it opens.
 */
internal class MediaCard(
    private val owner: Any,
    private val isIsland: Boolean,
    private val covers: CoverMaker,
    private val lines: ProgressLines,
    private val main: Handler,
    private val settings: () -> NotifAndControlCenterConfig?
) {
    private val faces = ArrayList<MediaFace>()

    /** The picture that the background is made of, and what came out. */
    private var source: Bitmap? = null
    private var cover: Bitmap? = null
    private val leave = Runnable(::uncover)

    fun attach() {
        for (name in if (isIsland) listOf("holder", "dummyHolder") else listOf("holder")) {
            ReflectHelper.getFieldValue<Any>(owner, name)?.let { MediaFace.of(it, isIsland) }?.let(faces::add)
        }
        refresh()
    }

    fun detach() {
        main.removeCallbacks(leave)
        faces.forEach { face ->
            face.bare()
            // The same views come back for the next song.
            face.keepTextFromEdge(false)
            face.bar?.let(lines::remove)
        }
        faces.clear()
        source = null
        cover = null
    }

    /** After HyperOS has filled the card, and after a change of the settings. */
    fun refresh() {
        val settings = settings()
        val data = ReflectHelper.getFieldValue<Any>(owner, "mediaData")
        refreshOutput()
        refreshLines(settings?.mediaProgress ?: MediaProgress.SYSTEM, ReflectHelper.getFieldValue<Boolean>(data, "isPlaying") == true)
        refreshCover(settings?.mediaCover == true, data)
    }

    /** HyperOS shows the button again whenever it fills the card or lays it out. */
    fun refreshOutput() {
        val isHidden = settings()?.mediaHideOutput == true
        faces.forEach { face ->
            if (!isHidden && !face.isOutputHidden) return@forEach
            face.isOutputHidden = isHidden
            // It is gone while a video is cast as well.
            val isCasting = ReflectHelper.getFieldValue<Boolean>(owner, "isCastingVideo") == true
            face.output?.visibility = if (isHidden || isCasting) View.GONE else View.VISIBLE
            face.keepTextFromEdge(isHidden)
        }
    }

    private fun refreshLines(style: Int, isPlaying: Boolean) {
        faces.forEach { face ->
            val bar = face.bar ?: return@forEach
            if (style == MediaProgress.SYSTEM) {
                if (lines.remove(bar) == null) return@forEach
            } else {
                val line = lines.getOrPut(bar) { ProgressLine(style) }
                line.style = style
                line.isPlaying = isPlaying
                line.ink = face.lineInk()
            }
            bar.invalidate()
        }
    }

    private fun refreshCover(isOn: Boolean, data: Any?) {
        // The always-on display leaves out the progress, and is better off without a picture as well.
        val isAwake = faces.firstOrNull()?.bar?.visibility == View.VISIBLE
        val hasCover = ReflectHelper.getFieldValue<Any>(data, "artwork") != null
        val picture = ReflectHelper.getFieldValue<Any>(owner, "artWorkDrawable").let { (it as? BitmapDrawable)?.bitmap }
        main.removeCallbacks(leave)
        when {
            !isOn || !isAwake || picture != null && picture.isRecycled -> uncover()
            // Between two songs there may be none for a moment.
            !hasCover || picture == null -> if (source != null) main.postDelayed(leave, PATIENCE)
            picture === source -> cover?.let(::wear)
            else -> {
                source = picture
                covers.make(picture) { made ->
                    if (source !== picture) return@make
                    if (made == null) uncover() else wear(made)
                }
            }
        }
    }

    private fun wear(made: Bitmap) {
        cover = made
        faces.forEach { it.wear(made) }
        recolour()
    }

    private fun uncover() {
        source = null
        cover = null
        val wereCovered = faces.count { it.bare() }
        // HyperOS knows the colours that belong to its own background.
        if (wereCovered > 0) faces.forEach { face ->
            if (isIsland) ReflectHelper.invokeMethod(owner, "updateForegroundColors", face.holder)
            else ReflectHelper.invokeMethod(owner, "updateForegroundColors")
        }
        recolour()
    }

    /** HyperOS has just set its own colours, which are made for its own background. */
    fun recolour() = faces.forEach { face ->
        if (face.isCovered) face.whiten()
        lines[face.bar ?: return@forEach]?.let { line ->
            line.ink = face.lineInk()
            face.bar.invalidate()
        }
    }

    private companion object {
        /** How long the last cover stays when the next song has none yet. */
        const val PATIENCE = 700L
    }
}

/** The views of a card, as HyperOS keeps them in [holder]. */
internal class MediaFace private constructor(val holder: Any, private val background: View, private val isIsland: Boolean) {
    private val title = view<TextView>("titleText")
    private val artist = view<TextView>("artistText")
    private val times = listOfNotNull(view<TextView>("elapsedTimeView"), view<TextView>("totalTimeView"))
    private val icons = (0..4).mapNotNull { view<ImageView>("action$it") } + listOfNotNull(view<ImageView>("seamlessIcon"))
    val bar = view<ProgressBar>("seekBar")
    val output = view<View>("seamless")
    var isOutputHidden = false

    /** The distance that HyperOS gives title and artist while there is no button after them. */
    private val ownDistances = HashMap<View, Int>()

    private val outline = Outline()
    private val drawable = CoverDrawable(::corner)

    /** Lies between the background and everything else. */
    private var sheet: View? = null
    val isCovered get() = sheet != null || background.foreground === drawable

    private inline fun <reified T : View> view(name: String): T? = ReflectHelper.getFieldValue<Any>(holder, name) as? T

    /** As round as HyperOS has made the card. */
    private fun corner(): Float {
        outline.setEmpty()
        background.outlineProvider?.getOutline(background, outline)
        return outline.radius.coerceAtLeast(0f)
    }

    fun wear(cover: Bitmap) {
        if (!isCovered) {
            // The one of the island clips itself and is drawn like any other. The one among the notifications blurs what is
            // behind it, which HyperOS does in the view itself, so that the cover gets a view of its own above it.
            if (isIsland) background.foreground = drawable
            else sheet = runCatching {
                val card = background.parent as ViewGroup
                View(background.context).also {
                    it.id = View.generateViewId()
                    it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    it.background = drawable
                    card.addView(it, card.indexOfChild(background) + 1, likeBackground())
                }
            }.getOrNull()
        }
        // Where the layout is not the known one, the card stays as HyperOS made it.
        if (isCovered) drawable.show(cover)
    }

    /** Holds the sheet to the edges of the background, wherever HyperOS puts them. A view without an id would stop its layout. */
    private fun likeBackground(): ViewGroup.LayoutParams {
        val int = Int::class.javaPrimitiveType!!
        val made = background.layoutParams.javaClass.getDeclaredConstructor(int, int).apply { isAccessible = true }.newInstance(0, 0)
        for (edge in listOf("startToStart", "endToEnd", "topToTop", "bottomToBottom")) {
            check(ReflectHelper.setFieldValue(made, edge, background.id)) { edge }
        }
        return made as ViewGroup.LayoutParams
    }

    /** Without the button, title and artist end where it did instead of right at the round edge of the card. */
    fun keepTextFromEdge(isOutputHidden: Boolean) {
        val edge = (output?.layoutParams as? ViewGroup.MarginLayoutParams)?.marginEnd ?: return
        for (text in listOfNotNull(title, artist)) {
            val params = text.layoutParams
            val now = ReflectHelper.getFieldValue<Int>(params, DISTANCE) ?: continue
            val wanted = if (isOutputHidden) {
                ownDistances.getOrPut(text) { now }
                edge
            } else {
                ownDistances.remove(text) ?: continue
            }
            if (now != wanted && ReflectHelper.setFieldValue(params, DISTANCE, wanted)) text.layoutParams = params
        }
    }

    /** Says whether there was a cover. */
    fun bare(): Boolean {
        if (!isCovered) return false
        sheet?.let { (it.parent as? ViewGroup)?.removeView(it) }
        sheet = null
        if (background.foreground === drawable) background.foreground = null
        drawable.forget()
        return true
    }

    fun whiten() {
        title?.setTextColor(TITLE)
        artist?.setTextColor(ARTIST)
        times.forEach { it.setTextColor(TIME) }
        val tint = ColorStateList.valueOf(ICON)
        icons.forEach { it.imageTintList = tint }
    }

    fun lineInk(): Int = OPAQUE or (title?.currentTextColor ?: -1)

    companion object {
        private const val OPAQUE = 0xFF shl 24

        /** Of the layout, for a neighbour that is gone. */
        private const val DISTANCE = "goneEndMargin"

        /** Stronger than those of HyperOS, as a cover is never as even as its background. */
        const val TITLE = -1
        const val ARTIST = 0xC7FFFFFF.toInt()
        const val TIME = 0xB3FFFFFF.toInt()
        private const val ICON = 0xF2FFFFFF.toInt()

        fun of(holder: Any, isIsland: Boolean): MediaFace? =
            ReflectHelper.getFieldValue<View>(holder, if (isIsland) "mediaBgView" else "mediaBg")?.let { MediaFace(holder, it, isIsland) }
    }
}
