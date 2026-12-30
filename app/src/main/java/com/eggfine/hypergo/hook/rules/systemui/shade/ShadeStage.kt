package com.eggfine.hypergo.hook.rules.systemui.shade

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.Choreographer
import android.view.SurfaceControl
import android.view.ViewTreeObserver
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.SafeModeFuse
import com.eggfine.hypergo.hook.rules.framework.LockWallpaperStrategy
import io.github.libxposed.api.XposedModule

/**
 * Plays one opening of the shade after the other, on the main thread. The strategy says where the finger is and when the
 * panel comes to rest; from this follow the wallpaper, the notifications, the blur of HyperOS and what the wallpaper hears.
 *
 * If the wallpaper does not come in time the background stays that of HyperOS. After an error nothing is tried again in
 * this process.
 */
internal class ShadeStage(
    private val module: XposedModule,
    private val host: ShadeHost,
    private val wallpapers: ShadeWallpapers,
    private val commands: ShadeCommands,
    private val place: ShadePlace
) : Choreographer.FrameCallback, ViewTreeObserver.OnPreDrawListener {
    /** Everything that belongs to one opening. */
    private class Opening(val views: ShadeViews, val layer: ShadeLayer, val blur: ShadeBlur, val source: ShadeSource, val report: ShadeReport) {
        val startedAt = SystemClock.uptimeMillis()
        val width = views.window.width
        val height = views.window.height
        val isLandscape = width > height
        val ink = ShadeInk(views.header)

        /** Only fades in, like the background of HyperOS, and the notifications stay where they are. */
        var isFade = false

        /** An app grows out of a notification: everything stays in its place and the wallpaper fades. */
        var isStill = false
        var hunt: ShadeWallpapers.Hunt? = null
        var soft: Bitmap? = null
        var mirror: SurfaceControl? = null

        /** The layer has its picture or its mirror. */
        var isReady = false
        var isWaiting = true
        var readyAt = 0L

        /** From 0 to 1 while the background of HyperOS gives way to the wallpaper, as of the last frame. */
        var arrived = 0f
        var listAlpha = 1f

        /** From 0 to 1 while the finger swipes over from the control centre, behind which there is only blur. */
        var side = 1f

        val turn = SceneTurn()

        /** The side has changed since the last frame. */
        var isStale = false
        var renderedAt = 0L
        var isGone = false
    }

    private var opening: Opening? = null
    private var count = 0

    /** The blur that is taken over now, for the hooks that run with every frame. */
    @Volatile
    var blur: ShadeBlur? = null
        private set

    @Volatile
    var isBroken = false
        private set

    /** The strategy put its flag on the window for this opening. */
    @Volatile
    var isFlagged = false

    /** The calmer style of the settings, for the next opening. */
    @Volatile
    var isFade = false

    private val track = PullTrack()
    private val spring = SheetSpring()
    private val look = ShadeLook()
    private var open = 0f
    private var isSpringing = false
    private var springAt = 0L
    private var staysOpen = false

    /** As [Opening.side], and null while nobody swipes from one panel to the other. */
    private var swiped: Float? = null
    private var wasTracking = false

    /** This opening goes without a wallpaper. */
    private var isRefused = false
    private var isScheduled = false

    // region What the panel does

    /** [height] is the way of the finger or, at rest, [threshold] for open and 0 for closed. */
    fun onHeight(panel: Any, height: Float, threshold: Float, isTracking: Boolean, animate: Boolean) = guarded {
        val isNewPull = isTracking && !wasTracking
        wasTracking = isTracking
        if (opening == null) {
            val wasClosed = track.restHeight < threshold
            if (isRefused && (height <= 0f || isNewPull && wasClosed)) isRefused = false
            val opens = wasClosed && if (isTracking) height > 0f else height >= threshold
            if (isRefused || !opens || !begin(panel)) {
                if (opens) isRefused = true
                if (!isTracking) track.rest(height, SystemClock.uptimeMillis())
                return@guarded
            }
        }
        val now = opening ?: return@guarded
        staysOpen = height >= threshold
        if (isTracking || staysOpen) now.isGone = false
        if (swiped == null && now.side == 0f) {
            // Behind the control centre this one closes without anybody seeing it. HyperOS may say once more that it is open.
            track.rest(height, SystemClock.uptimeMillis())
            if (!staysOpen) return@guarded end("-")
            isSpringing = false
            open = 1f
        } else if (isTracking) {
            isSpringing = false
            open = track.pull(height, now.height, open, SystemClock.uptimeMillis())
            commands.tell(open, if (isNewPull) CommandPace.FINGER else CommandPace.MOVES, staysOpen)
        } else {
            val pace = track.rest(height, SystemClock.uptimeMillis())
            if (!staysOpen && !now.isFade && host.isLaunching()) now.isStill = true
            if (animate) {
                spring.toward(open, staysOpen, pace)
                springAt = System.nanoTime()
                isSpringing = true
                commands.tell(open, CommandPace.RELEASED, staysOpen)
            } else {
                isSpringing = false
                open = if (staysOpen) 1f else 0f
                settle(now)
            }
        }
        render(now)
        schedule()
    }

    /**
     * A finger swipes from one panel to the other, or what is left of the way is played: 0 is the control centre and 1 the
     * notifications. Null when that is over.
     */
    fun onSwipe(progress: Float?) = guarded {
        swiped = progress?.coerceIn(0f, 1f)
        val now = opening ?: return@guarded
        // A panel that closes meanwhile does so as it is. HyperOS then sets this back at once, which nobody should see.
        if (!staysOpen) return@guarded
        now.side = ShadeCurve.side(now.side, swiped)
        now.report.swipes++
        now.isStale = true
        if (swiped == null) {
            if (now.side > 0f && open == 1f) settle(now) else follow(now)
            render(now)
        } else {
            if (now.turn.move(now.side)) if (now.turn.isLock) follow(now) else commands.away()
            schedule()
        }
    }

    /** The wallpaper has its look for the lock screen behind the notifications, and that for the home screen elsewhere. */
    private fun follow(now: Opening) {
        if (swiped == null && now.side == 0f) return commands.away()
        commands.tell(open, CommandPace.RELEASED, staysOpen)
        commands.insist()
    }

    /** HyperOS is about to hide the window. */
    fun onHidden() = guarded {
        isRefused = false
        track.rest(0f, SystemClock.uptimeMillis())
        end("-")
    }

    private fun begin(panel: Any): Boolean {
        val known = wallpapers.known
        val why = host.obstacle(panel) ?: when {
            known.source == ShadeSource.NONE -> "no_wallpaper_yet"
            known.source == ShadeSource.PICTURE && known.soft == null -> "no_picture"
            else -> null
        }
        if (why == "") return false
        val report = ShadeReport(++count)
        report.source = known.source
        report.live = known.live ?: "-"
        report.place = place.name.lowercase()
        val views = if (why == null) host.views() else null
        val problem = why ?: when {
            views == null -> "no_views"
            !views.window.isAttachedToWindow || views.window.width == 0 || views.window.height == 0 -> "no_window"
            else -> null
        }
        val blur = if (problem == null) host.blur?.let { ShadeBlur.of(it, ::onNativeBlur) } else null
        if (problem != null || views == null || blur == null) {
            report.why = problem ?: "no_blur"
            HookLogger.info(module, EVENT, report.opening())
            return false
        }
        val now = Opening(views, ShadeLayer.of(place, known.source, views.window, views.backdrop), blur, known.source, report)
        val isFromHeadsUp = host.isFromHeadsUp(panel)
        now.isFade = isFade || isFromHeadsUp
        report.style = if (isFade) "fade" else if (isFromHeadsUp) "fade_heads_up" else "curtain"
        now.soft = known.soft
        now.side = swiped ?: 1f
        now.turn.begin(now.side)
        report.clock = host.hideLockClock()
        open = 0f
        isSpringing = false
        opening = now
        this.blur = blur
        views.window.viewTreeObserver.addOnPreDrawListener(this)
        commands.begin(views.window.context, if (known.source.isMirror && wallpapers.isOurs) views.window.windowToken else null)
        if (known.source.isMirror) hunt(now) else {
            wallpapers.loadSharp { picture -> guarded { onSharp(now, picture) } }
            prepare(now)
        }
        return true
    }

    // endregion

    // region The wallpaper arrives

    private fun hunt(now: Opening) {
        now.hunt?.cancel()
        val hunt = wallpapers.Hunt(if (now.source == ShadeSource.LOCK_MIRROR) LockWallpaperStrategy.LOCK_WALLPAPER else now.views.window.display?.displayId ?: 0) { surface, tries, error ->
            if (opening === now) guarded { onMirror(now, surface, tries, error) } else surface?.release()
        }
        now.hunt = hunt
        hunt.start()
    }

    private fun onMirror(now: Opening, surface: SurfaceControl?, tries: Int, error: Throwable?) {
        now.report.tries = tries
        if (error != null) throw error
        if (surface == null) return giveUp(now, "no_mirror")
        now.mirror = surface
        prepare(now)
        // From here on the wallpaper is awake and the window stands on it.
        commands.again()
        schedule()
    }

    /** Puts what there is into the layer. The window may not have a surface yet when the finger comes down. */
    private fun prepare(now: Opening) {
        if (now.source.isMirror && now.mirror == null) return
        if (!now.layer.open()) {
            if (SystemClock.uptimeMillis() - now.startedAt > SURFACE_MS) giveUp(now, "no_surface")
            return
        }
        now.mirror?.let(now.layer::mirror)
        now.mirror = null
        if (now.source == ShadeSource.PICTURE) now.layer.picture(now.soft, wallpapers.sharp)
        now.soft = null
        val isLater = now.isReady
        now.isReady = true
        now.isWaiting = false
        if (isLater) return
        val waited = SystemClock.uptimeMillis() - now.startedAt
        // Nothing has been blurred yet, so nothing has to fade.
        now.readyAt = if (waited < AT_ONCE_MS) 0L else System.nanoTime()
        now.report.readyMs = waited
    }

    private fun onSharp(now: Opening, picture: Bitmap?) {
        if (opening !== now) return wallpapers.forgetSharp(KEEP_MS)
        if (picture == null) return
        now.report.sharpMs = SystemClock.uptimeMillis() - now.startedAt
        // Together with a soft one that is up to date.
        if (now.isReady) now.layer.picture(wallpapers.known.soft, picture)
        render(now)
    }

    /** The sheet still slides this time, over the blur of HyperOS. */
    private fun giveUp(now: Opening, why: String) {
        now.isWaiting = false
        now.report.why = why
        writeOpening(now)
    }

    /** Another wallpaper, or the same one by night. */
    fun onWallpaperChanged() = guarded {
        val now = opening ?: return@guarded
        val known = wallpapers.known
        if (known.source != now.source) return@guarded end("changed")
        if (now.source.isMirror) hunt(now) else {
            wallpapers.loadSharp { picture -> guarded { onSharp(now, picture) } }
        }
    }

    private fun onNativeBlur() {
        if (opening?.isFade == true) schedule()
    }

    // endregion

    // region Frames

    private fun schedule() {
        if (isScheduled || opening == null) return
        isScheduled = true
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) = guarded {
        isScheduled = false
        val now = opening ?: return@guarded
        now.report.frames++
        if (!now.isReady && now.isWaiting) prepare(now)
        if (isSpringing) {
            val seconds = (frameTimeNanos - springAt).coerceAtLeast(0L) / 1e9f
            if (spring.isDone(seconds)) {
                isSpringing = false
                open = spring.goal
                settle(now)
            } else {
                open = spring.at(seconds).coerceAtLeast(0f)
                commands.tell(open, CommandPace.RELEASED, staysOpen)
            }
        }
        val isReturning = swiped == null && staysOpen && now.side > 0f && now.side < 1f
        if (isReturning) now.side = ShadeCurve.returning(now.side, ((System.nanoTime() - now.renderedAt) / 1e9f).coerceIn(0f, .05f))
        render(now)
        // A mirror that is still being looked for calls by itself.
        val isWaitingForSurface = !now.isReady && now.isWaiting && (now.source == ShadeSource.PICTURE || now.mirror != null)
        if (isSpringing || isReturning || isWaitingForSurface || now.isReady && now.arrived < 1f) schedule()
    }

    /** On large screens the list fades while the finger swipes between notifications and control centre. */
    override fun onPreDraw(): Boolean {
        val now = opening ?: return true
        // Once for each frame, whatever comes from the finger, the animation or both.
        if (now.isStale || now.views.list.alpha != now.listAlpha) guarded { render(now) }
        if (now.views.window.width != now.width || now.views.window.height != now.height) guarded { end("resized") }
        return true
    }

    /** The panel stands still. */
    private fun settle(now: Opening) {
        if (staysOpen && (swiped != null || now.side > 0f)) {
            follow(now)
            note(now)
            // A live wallpaper needs a moment until it looks as it will.
            now.views.window.postDelayed({
                if (opening === now && open == 1f && !isSpringing) wallpapers.look { guarded { opening?.let(::render) } }
            }, LOOK_MS)
        } else {
            now.isGone = true
            commands.away()
        }
    }

    private fun arrival(now: Opening): Float = when {
        !now.isReady -> 0f
        now.readyAt == 0L -> 1f
        else -> ((System.nanoTime() - now.readyAt) / ARRIVAL_NANOS).coerceIn(0f, 1f)
    }

    private fun render(now: Opening) {
        val isSwipe = now.isStale && swiped != null
        now.isStale = false
        val begin = System.nanoTime()
        draw(now)
        if (isSwipe) now.report.run {
            val pause = begin - now.renderedAt
            val took = (System.nanoTime() - begin) / 1000
            swipeFrames++
            cost += took
            mostCost = maxOf(mostCost, took)
            // Longer ones are a finger that rests.
            if (pause in LATE_NANOS..REST_NANOS) lateFrames++
        }
        now.renderedAt = begin
    }

    private fun draw(now: Opening) {
        val report = now.report
        report.open = open
        report.mostOpen = maxOf(report.mostOpen, open)
        now.arrived = arrival(now)
        now.listAlpha = now.views.list.alpha
        // While somebody swipes the list keeps its alpha, or fades at a time of its own.
        val cover = now.arrived * if (swiped != null) 1f else now.listAlpha.coerceIn(0f, 1f)
        val isWhole = now.isFade || now.isStill
        if (now.isReady) {
            look.cover = if (now.isGone || now.side == 0f) 0f else cover
            look.height = if (isWhole) now.height else ShadeCurve.height(open, now.height)
            look.blur = ShadeCurve.blur(open, now.isLandscape)
            look.alpha = when {
                now.isFade -> now.blur.ratio.coerceIn(0f, 1f)
                now.isStill -> open.coerceAtMost(1f)
                else -> ShadeCurve.alpha(open, now.isLandscape)
            } * now.side
            look.below = if (now.side < 1f) now.blur.fullRadius * ShadeCurve.below(now.side) else 0f
            look.haze = if (isWhole) look.blur * look.alpha else look.blur
            now.layer.show(look)
            now.ink.update(if (wallpapers.known.isBright) look.cover * look.alpha else 0f)
        }
        // Two large blurs at a time cost too much, so that of HyperOS is off for most of the way, and its grey with it.
        now.blur.update(cover * (1f - ShadeCurve.handover(now.side)))
        if (!isWhole) slide(now, ShadeCurve.offset(open, now.height))
        // Only now is the blur of HyperOS as it is going to stay.
        if (!report.isOpeningWritten && now.arrived == 1f) writeOpening(now)
    }

    private fun slide(now: Opening, offset: Float) {
        for (view in now.views.sheet) if (view.translationY != offset) view.translationY = offset
    }

    // endregion

    // region The end

    fun end(why: String) {
        val now = opening ?: return
        opening = null
        isSpringing = false
        now.hunt?.cancel()
        // One after the other, since whatever fails here must not keep the rest from being put back.
        val failures = listOf<() -> Unit>(
            { if (!now.isGone) commands.away() },
            { now.views.window.viewTreeObserver.removeOnPreDrawListener(this) },
            { now.layer.close() },
            { now.mirror?.release() },
            { now.blur.end() },
            { blur = null },
            { slide(now, 0f) },
            { now.ink.update(0f) },
            { wallpapers.forgetSharp(KEEP_MS) }
        ).mapNotNull { step -> runCatching { step() }.exceptionOrNull() }
        if (why != "-") now.report.why = why
        if (!now.report.isOpeningWritten) writeOpening(now)
        note(now)
        HookLogger.info(module, EVENT, now.report.closing())
        isFlagged = false
        failures.firstOrNull()?.let(::breakDown)
    }

    private fun writeOpening(now: Opening) {
        note(now)
        HookLogger.info(module, EVENT, now.report.opening())
    }

    private fun note(now: Opening) {
        now.report.run {
            hasSurface = now.layer.hasParent
            hasLayer = now.isReady
            hasHaze = hasHaze || now.layer.hasHaze
            hasFlag = hasFlag || isFlagged
            taken = now.blur.taken
            commands = this@ShadeStage.commands.sent
            lostCommands = this@ShadeStage.commands.lost
            // Afterwards it is that of HyperOS again.
            if (opening === now) blurState = now.blur.describe()
        }
    }

    private inline fun guarded(action: () -> Unit) {
        try {
            action()
        } catch (t: Throwable) {
            breakDown(t)
        }
    }

    /** System UI must not suffer from this, so it is over until System UI starts again. */
    private fun breakDown(cause: Throwable) {
        if (isBroken) return
        isBroken = true
        SafeModeFuse.recordFailure(module, FUSE, cause)
        HookLogger.warn(module, EVENT, "off reason=${cause.javaClass.simpleName}:${cause.message}", cause)
        end("error_${cause.javaClass.simpleName}")
    }

    // endregion

    companion object {
        const val FUSE = "shade_wallpaper_stage"
        private const val EVENT = "shade_wallpaper"

        /** How long the window may take to get its surface. */
        private const val SURFACE_MS = 600L

        /** The finger has hardly moved by then. */
        private const val AT_ONCE_MS = 34L
        private const val ARRIVAL_NANOS = 120_000_000f
        private const val KEEP_MS = 10_000L
        private const val LOOK_MS = 900L

        /** More than one frame at 120 Hz. */
        private const val LATE_NANOS = 12_500_000L
        private const val REST_NANOS = 80_000_000L
    }
}
