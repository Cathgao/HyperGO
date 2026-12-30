package com.eggfine.hypergo.alive.scene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30.*
import android.os.Looper
import com.eggfine.hypergo.alive.*
import com.eggfine.hypergo.alive.MusicColors.rgb
import com.eggfine.hypergo.alive.gl.*
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** The photo of the lock screen, or `null` for the sample, and the one of the home screen if it has its own. */
internal data class PhotoFiles(val lock: File?, val home: File?)

/** How strong the effects are, as shares of the original, and the colours that do not come from the photo. */
internal data class PhotoTune(
    val lockLight: Float = 1f, val homeLight: Float = 1f, val dim: Float = .4f,
    val lensSize: Float = 1f, val lensBlur: Float = 1f, val lensSpin: Float = 1f,
    val rodWidth: Float = 1f, val rodForce: Float = 1f, val wave: Float = 1f, val grain: Float = 1f, val frost: Float = 1f,
    val blur: Float = 1f, val speed: Float = 1f,
    val lockFlat: Int = 0x808080, val homeFlat: Int = 0x808080, val play: List<Int?> = listOf(null, null, null)
)

/** Which effect each screen has. The numbers are those of the original. */
internal data class PhotoSetup(
    val aod: Int, val lock: Int, val home: Int, val lockColor: Int, val homeColor: Int, val shift: Float, val homeShift: Float,
    val files: PhotoFiles, val tune: PhotoTune = PhotoTune()
) {
    /** Whether a picture that is already there can turn into [other], as it needs the same programs and photos. */
    fun fits(other: PhotoSetup) = aod == other.aod && lock == other.lock && home == other.home && files == other.files &&
        (tune.homeLight == tune.lockLight) == (other.tune.homeLight == other.tune.lockLight)

    companion object {
        // The names of the files of a design.
        const val PHOTO = "photo"
        const val HOME_PHOTO = "home_photo"

        const val AOD = "photo_aod"
        const val LOCK = "photo_lock"
        const val HOME = "photo_home"
        const val LOCK_COLOR = "photo_lock_color"
        const val HOME_COLOR = "photo_home_color"
        const val SHIFT = "photo_shift"
        const val HOME_SHIFT = "photo_home_shift"

        const val AOD_LENS = 0
        const val AOD_DIM = 101
        const val AOD_BLACK = -1
        val AOD_CLIPS = 1..5

        const val LOCK_PLAIN = 0
        const val LOCK_RODS = 1
        const val LOCK_WAVES = 2
        const val LOCK_FROST = 3
        const val LOCK_FLAT = 4

        val HOME_MOVING = 0..5
        const val HOME_PLAIN = 6
        const val HOME_BLUR = 7
        const val HOME_FLAT = 8

        /** The choice after black, white and the three colours of the photo. */
        const val OWN_COLOR = 5

        fun of(context: Context, design: AliveDesign? = null): PhotoSetup = if (design == null) shared(context) else own(context, design)

        private fun own(context: Context, design: AliveDesign): PhotoSetup {
            fun number(key: String) = design.numbers[key] ?: AliveKnobs.number(AliveSeries.PHOTO, key).usual
            fun light(scene: AliveScene) = design.numbers[AliveDesign.slot(AliveKnobs.LIGHT, scene, false)] ?: 1f
            val aod = number(AOD).toInt().let { if (it in AOD_CLIPS && !OriginalFiles.hasClips(context) || it in 6 until AOD_DIM) AOD_LENS else it }
            return PhotoSetup(
                aod, number(LOCK).toInt(), number(HOME).toInt(), number(LOCK_COLOR).toInt(), number(HOME_COLOR).toInt(), number(SHIFT), number(HOME_SHIFT),
                // A design from somebody else comes without its photo.
                PhotoFiles(AliveFiles.photo(context, design.texts[PHOTO]) ?: AlivePhotos.shared(context, false), AliveFiles.photo(context, design.texts[HOME_PHOTO])),
                PhotoTune(
                    light(AliveScene.KEYGUARD), light(AliveScene.UNLOCKED), number(AliveKnobs.DIM),
                    number(AliveKnobs.LENS_SIZE), number(AliveKnobs.LENS_BLUR), number(AliveKnobs.LENS_SPIN),
                    number(AliveKnobs.ROD_WIDTH), number(AliveKnobs.ROD_FORCE), number(AliveKnobs.WAVE), number(AliveKnobs.GRAIN), number(AliveKnobs.FROST),
                    number(AliveKnobs.BLUR), number(AliveKnobs.SPEED),
                    design.colors["flat_lock"] ?: 0x808080, design.colors["flat_home"] ?: 0x808080, (1..3).map { design.colors["play$it"] }
                )
            )
        }

        private fun shared(context: Context): PhotoSetup {
            val s = AliveSettings.of(context)
            val aod = s.int(AOD, AOD_LENS).let { if (it in AOD_CLIPS && !OriginalFiles.hasClips(context)) AOD_LENS else it }
            return PhotoSetup(aod, s.int(LOCK, LOCK_RODS), s.int(HOME, HOME_PLAIN), s.int(LOCK_COLOR), s.int(HOME_COLOR),
                s.int(SHIFT, 50) / 100f, s.int(HOME_SHIFT, 50) / 100f, PhotoFiles(AlivePhotos.shared(context, false), AlivePhotos.shared(context, true)))
        }

        /** Black, white, the three colours of the photo, and one of the user's [own]. */
        fun flat(choice: Int, photo: IntArray, own: Int): Int = when (choice) {
            0 -> 0
            1 -> 0xffffff
            OWN_COLOR -> own
            else -> photo[(choice - 2).coerceIn(photo.indices)]
        }
    }
}

/**
 * The user's own photo. While the screen is off it hides in a small shape, on the lock screen it
 * lies behind glass, and the home screen shows it plainly, softly or as a play of its colours.
 */
internal class PhotoRenderer(private val context: Context, private var setup: PhotoSetup) : AliveRenderer() {
    private val crop = GlProgram(Shaders.SCREEN_VERTEX, PhotoShaders.CROP)
    private val shown = GlProgram(Shaders.SCREEN_VERTEX, PhotoShaders.SHOW)
    private val fill = GlProgram(Shaders.SCREEN_VERTEX, PhotoShaders.FILL)
    private val glass: GlProgram? = when (setup.lock) {
        PhotoSetup.LOCK_RODS, PhotoSetup.LOCK_WAVES -> GlProgram(Shaders.SCREEN_VERTEX, PhotoShaders.RODS)
        PhotoSetup.LOCK_FROST -> GlProgram(Shaders.SCREEN_VERTEX, PhotoShaders.FROST)
        else -> null
    }
    private val cover: GlProgram? = when (setup.aod) {
        PhotoSetup.AOD_LENS -> GlProgram(Shaders.SCREEN_VERTEX, PhotoShaders.LENS)
        in PhotoSetup.AOD_CLIPS -> GlProgram(PhotoShaders.CLIP_VERTEX, PhotoShaders.CLIP_FRAGMENT)
        else -> null
    }
    private val play: GlProgram? = when (setup.home) {
        0, 1 -> PhotoShaders.FOLDS
        2 -> PhotoShaders.DRIFT
        3 -> PhotoShaders.MELT
        4 -> PhotoShaders.FOG
        5 -> PhotoShaders.FLOW
        else -> null
    }?.let { GlProgram(Shaders.SCREEN_VERTEX, it) }
    private val soft = Blur(screen)
    private val homeSoft = Blur(screen)

    private val grain = if (setup.lock == PhotoSetup.LOCK_FROST) GlTexture.of(Rough.grain(512), 1, 512, 512, GL_REPEAT) else null
    private val cloud = if (setup.lock == PhotoSetup.LOCK_FROST) GlTexture.of(Rough.clouds(256), 1, 256, 256, GL_REPEAT) else null

    private var lockPhoto: GlTarget? = null
    private var homePhoto: GlTarget? = null
    private var lockPicture: GlTarget? = null
    private var homePicture: GlTarget? = null
    private var colors = IntArray(3)
    private var homeColors = IntArray(3)
    private var blurred: GlTexture? = null

    private val clip = PhotoClip.all.getOrNull(setup.aod - 1)
    private val clipStart = if (clip == null) null else
        BitmapFactory.decodeFile(OriginalFiles.clipStart(context, setup.aod).path)?.let { GlTexture.of(it).also { _ -> it.recycle() } }
    /** The film of the shape opening. It needs a looper, which stills do not have. */
    private val film = if (clip == null || Looper.myLooper() == null) null else Film(OriginalFiles.clip(context, setup.aod)) { redraw() }

    private val rods = Motion(rodScene(AliveScene.AOD))
    private val frost = Motion(floatArrayOf(1f, 1f))
    private val lens = Motion(lensScene(AliveScene.AOD))
    private val shape = Motion(clipScene(AliveScene.AOD))
    private val dim = Motion(floatArrayOf(1f))
    /** Dark layer, home screen, night. */
    private val mix = Motion(floatArrayOf(1f, 0f, 0f))

    private var scene = AliveScene.AOD
    private var time = 0f
    private var turn = 0f
    private var turning = 1f
    private var cloudX = 0f
    private var cloudY = 0f
    private var opening = false

    private val lively get() = scene == AliveScene.UNLOCKED && setup.home in PhotoSetup.HOME_MOVING ||
        scene == AliveScene.AOD && setup.aod == PhotoSetup.AOD_LENS

    override fun awakeSeconds(scene: AliveScene) = if (!lively) .1f else if (scene == AliveScene.AOD) 3f else 10f

    override fun still(scene: AliveScene) = !lively

    override fun framesPerSecond(speed: Float, moving: Boolean) = if (moving) 120 else 60

    override fun resize(width: Int, height: Int) {
        val changed = width != this.width || height != this.height
        super.resize(width, height)
        if (!changed) return
        listOf(lockPhoto, homePhoto, lockPicture, homePicture).forEach { it?.delete() }
        lockPicture = null
        homePicture = null
        blurred = null
        dropSources()
        val own = setup.files.home != null
        val tune = setup.tune
        val photo = AlivePhotos.load(setup.files.lock, width, height)
        colors = AlivePhotos.colors(photo)
        lockPhoto = cut(photo, setup.shift, tune.lockLight)
        if (own) {
            val second = AlivePhotos.load(setup.files.home, width, height)
            homeColors = AlivePhotos.colors(second)
            homePhoto = cut(second, setup.homeShift, tune.homeLight)
            second.recycle()
        } else {
            homeColors = colors
            homePhoto = if (tune.homeLight == tune.lockLight) null else cut(photo, setup.shift, tune.homeLight)
        }
        photo.recycle()
        if (scene == AliveScene.AOD) { lens.jump(lensScene(scene)); shape.jump(clipScene(scene)) }
    }

    private class Source(val picture: GlTexture, val aspect: Float)

    /** The whole photos, only kept while a finger moves them. */
    private var lockSource: Source? = null
    private var homeSource: Source? = null

    private fun whole(photo: Bitmap) = Source(GlTexture.of(photo).also { it.shrinkable() }, photo.width.toFloat() / photo.height)

    /** The part of the photo that fills the screen. */
    private fun cut(photo: Bitmap, shift: Float, light: Float): GlTarget {
        val source = whole(photo)
        return GlTarget(width, height).also { cut(source, shift, light, it) }.also { source.picture.delete() }
    }

    private fun cut(source: Source, shift: Float, light: Float, target: GlTarget) {
        val here = width.toFloat() / height
        val w = min(1f, here / source.aspect)
        val h = min(1f, source.aspect / here)
        target.draw {
            crop.use()
            crop.texture("uPicture", source.picture)
            crop.set("uPart", (1f - w) * shift, (1f - h) * shift, w, h)
            crop.set("uLight", light)
            screen.draw()
        }
    }

    override fun place(lock: Float, home: Float) {
        fun of(file: File?) = AlivePhotos.load(file, width, height).let { photo -> whole(photo).also { photo.recycle() } }
        fun lockSource() = lockSource ?: of(setup.files.lock).also { lockSource = it }
        lockPhoto?.let { cut(lockSource(), lock, setup.tune.lockLight, it) }
        homePhoto?.let {
            if (setup.files.home == null) cut(lockSource(), lock, setup.tune.homeLight, it)
            else cut(homeSource ?: of(setup.files.home).also { new -> homeSource = new }, home, setup.tune.homeLight, it)
        }
        blurred = null
    }

    /** The same photos with other numbers, at once. Another effect needs other programs. */
    fun take(next: PhotoSetup): Boolean {
        val old = setup
        if (!old.fits(next)) return false
        setup = next
        if (old.shift != next.shift || old.homeShift != next.homeShift || old.tune.lockLight != next.tune.lockLight || old.tune.homeLight != next.tune.homeLight)
            place(next.shift, next.homeShift)
        blurred = null
        rods.jump(rodScene(scene))
        lens.jump(lensScene(scene))
        if (!seen) dropSources()
        return true
    }

    private var seen = false

    override fun visible(visible: Boolean) {
        seen = visible
        // The whole photos are large.
        if (!visible) dropSources()
    }

    private fun dropSources() {
        lockSource?.picture?.delete()
        homeSource?.picture?.delete()
        lockSource = null
        homeSource = null
    }

    override fun show(scene: AliveScene, dark: Boolean, animate: Boolean) {
        val before = this.scene
        this.scene = scene
        if (pull.active) {
            // The finger decides how much of each photo is seen.
            if (animate && dark == this.dark && scene != AliveScene.AOD) return
            mix.jump(floatArrayOf(0f, 1f - pull.share, mix.now[2]))
            pull.stop()
        }
        this.dark = dark
        val off = scene == AliveScene.AOD
        val open = scene == AliveScene.UNLOCKED
        val goal = floatArrayOf(if (off) 1f else 0f, if (open) 1f else 0f, if (dark && !off) 1f else 0f)
        val front = floatArrayOf(if (scene == AliveScene.KEYGUARD) 0f else 1f)
        val rough = floatArrayOf(front[0], front[0])
        if (!animate) {
            mix.jump(goal)
            rods.jump(rodScene(scene))
            frost.jump(rough)
            lens.jump(lensScene(scene))
            shape.jump(clipScene(scene))
            dim.jump(floatArrayOf(if (off) 1f else 0f))
            turn = 0f
            turning = if (off) 1f else 0f
            opening = false
            if (off) film?.rest(0L)
            return
        }
        val same = before == scene
        mix.animate(goal, listOf(PhotoPace.blend(setup, before, scene).let { (time, ease) -> Track(0..2, time, ease) }))
        rods.animate(rodScene(scene), PhotoPace.rods(before, scene, setup.lock == PhotoSetup.LOCK_WAVES))
        val spread = if (scene == AliveScene.KEYGUARD) 1500 else 200
        frost.animate(rough, listOf(Track(0..1, spread, Ease.Linear)))
        if (before == AliveScene.KEYGUARD && !same) { cloudX = Random.nextFloat() * 100f; cloudY = Random.nextFloat() * 100f }
        lens.animate(lensScene(scene), PhotoPace.lens(before, scene))
        dim.animate(floatArrayOf(if (off) 1f else 0f), listOf(when {
            !off -> Track(0..0, 250, Ease.cubic(.4f, 0f, .2f, 1f))
            before == AliveScene.KEYGUARD -> Track(0..0, 1300, Ease.cubic(.19f, 1.91f, .47f, 1.02f))
            else -> Track(0..0, 800, Ease.cubic(.25f, .1f, .25f, 1f))
        }))
        if (clip != null && !same) {
            shape.animate(clipScene(scene), clip.pace(before, scene))
            opening = before == AliveScene.AOD && film != null
            if (opening) film?.startFrom(0L) else if (off) film?.rest(0L)
        }
    }

    private val pull = Pull()
    private var dark = false

    override fun pull(share: Float): Boolean {
        if (scene == AliveScene.AOD) return false
        if (!pull.active) {
            rods.jump(rodScene(AliveScene.KEYGUARD))
            frost.jump(floatArrayOf(0f, 0f))
            lens.jump(lensScene(AliveScene.KEYGUARD))
            shape.jump(clipScene(AliveScene.KEYGUARD))
            dim.jump(floatArrayOf(0f))
            opening = false
        }
        pull.at(share)
        return true
    }

    override fun letGo(open: Boolean) = pull.letGo(open)

    /** The home screen turns into the lock screen, which is blurred until most of it is there. */
    private fun drawPull(photo: GlTexture) {
        val share = pull.share
        val night = mix.now[2]
        val lock = soft.of(lock(photo), 85f * CLEARS.at(((.8f - share) / .3f).coerceIn(.01f, 1f)) * width / 1080f)
        if (share >= .75f) return layer(lock, 1f, 1f, night)
        layer(home(), 1f, 1f, night)
        blending { layer(lock, share / .75f, 1f, night) }
    }

    private fun rodScene(scene: AliveScene): FloatArray {
        val wavy = setup.lock == PhotoSetup.LOCK_WAVES
        val wide = if (wavy) .072f else .076f
        return when (scene) {
            AliveScene.AOD -> floatArrayOf(.87f, wide, 1f, 0f, 0f)
            AliveScene.KEYGUARD -> setup.tune.let { floatArrayOf(1f, (if (wavy) .05f else .04f) * it.rodWidth, 0f, .03f * it.rodForce, if (wavy) .007f * it.rodForce else 0f) }
            AliveScene.UNLOCKED -> floatArrayOf(1f, wide, 1f, 0f, 0f)
        }
    }

    /** Blur, shadow, radius, middle, bend times radius, turn of the shadow. */
    private fun lensScene(scene: AliveScene): FloatArray {
        val tall = height.toFloat() / width
        val whole = max(1.24f, .01f + kotlin.math.hypot(1f, tall) / 2f)
        return when (scene) {
            AliveScene.AOD -> setup.tune.let { floatArrayOf(22f * it.lensBlur, 1f, .22f * it.lensSize, .5f, (.5f + .335f) * tall, 9f / it.lensSize, 0f) }
            AliveScene.KEYGUARD -> floatArrayOf(0f, 0f, whole, .5f, .5f * tall, 0f, -149f)
            AliveScene.UNLOCKED -> floatArrayOf(16f, 0f, whole, .5f, .5f * tall, 0f, -149f)
        }
    }

    /** Middle, size, content size, turn, blur, how much is the lock photo, how far the shape is open. */
    private fun clipScene(scene: AliveScene): FloatArray {
        val clip = clip ?: return FloatArray(8)
        val tall = height.toFloat() / width
        // The square has to cover the screen when it is open.
        val whole = max(2.35f, tall + .02f)
        return when (scene) {
            AliveScene.AOD -> floatArrayOf(0f, .315f - clip.lower / 360f / tall, clip.size, clip.content, clip.turn, clip.blur, 1f, 0f)
            else -> floatArrayOf(0f, 0f, whole, tall / whole, 0f, 0f, if (scene == AliveScene.UNLOCKED) 0f else 1f, 1f)
        }
    }

    override fun advance(seconds: Float, speed: Float): Boolean {
        time += seconds * speed * setup.tune.speed
        val goal = if (scene == AliveScene.AOD) 1f else 0f
        turning += (goal - turning).coerceIn(-seconds / .024f, seconds / .65f)
        if (scene == AliveScene.AOD) turn = (turn + 40f * setup.tune.lensSpin * seconds * turning * speed).mod(360f)
        else if (turn != 0f) {
            // Upright again within a blink.
            if (turn > 180f) turn -= 360f
            turn *= (1f - seconds / .024f).coerceAtLeast(0f)
        }
        val pulled = pull.advance(seconds)
        if (pulled && !pull.active) show(if (pull.share > .5f) AliveScene.KEYGUARD else AliveScene.UNLOCKED, dark, false)
        val busy = pulled or mix.advance(seconds) or rods.advance(seconds) or frost.advance(seconds) or lens.advance(seconds) or
            shape.advance(seconds) or dim.advance(seconds)
        if (opening && film?.finished == true) opening = false
        return busy || opening
    }

    override fun draw() {
        val photo = lockPhoto ?: return
        if (pull.active) return drawPull(photo.texture)
        val away = mix.now[1]
        val night = mix.now[2]
        val lock = if (away >= 1f && !shape.running) photo.texture else lock(photo.texture)
        val home = if (away > 0f || clip != null && shape.now[6] < 1f) home() else null
        when {
            // The shape carries both pictures, so nothing is laid over it.
            clip != null -> {
                if (home != null && !shape.running && !opening) return layer(home, 1f, 1f, night)
                if (shape.now[7] >= 1f && !shape.running && !opening) return layer(lock, 1f, 1f, night)
                return drawClip(lock, home ?: lock, night)
            }
            away >= 1f -> Unit
            setup.aod == PhotoSetup.AOD_LENS && (lens.running || scene == AliveScene.AOD) -> drawLens(lock, night)
            setup.aod == PhotoSetup.AOD_DIM -> layer(lock, 1f, 1f + (setup.tune.dim - 1f) * dim.now[0], night)
            setup.aod == PhotoSetup.AOD_BLACK -> layer(lock, 1f, 1f - mix.now[0], night)
            else -> layer(lock, 1f, 1f, night)
        }
        if (home == null) return
        val round = setup.aod == PhotoSetup.AOD_LENS && lens.running
        if (away >= 1f && !round) layer(home, 1f, 1f, night)
        else blending { layer(home, away, 1f, night, round) }
    }

    private fun layer(picture: GlTexture, alpha: Float, light: Float, night: Float, round: Boolean = false) {
        shown.use()
        shown.texture("uPicture", picture)
        shown.set("uAlpha", alpha)
        shown.set("uLight", light)
        shown.set("uNight", night)
        if (round) shown.set("uHole", lens.now[3], lens.now[4], lens.now[2], height.toFloat() / width) else shown.set("uHole", 0f, 0f, 0f, 0f)
        screen.draw()
    }

    private fun drawLens(lock: GlTexture, night: Float) {
        val v = lens.now
        val picture = soft.of(lock, v[0] * width / 1080f)
        val cover = cover ?: return
        cover.use()
        cover.texture("uPicture", picture)
        // Divided only here, as in the original. Halfway open, the ball would else fold the photo three times as much.
        cover.set("uLens", v[3], v[4], v[2], v[5] / v[2])
        cover.set("uTall", height.toFloat() / width)
        cover.set("uSink", 200f / 1080f)
        cover.set("uDepth", v[1])
        cover.set("uNight", night)
        turn(cover, "uTurn", turn)
        turn(cover, "uShadow", -v[6])
        screen.draw()
    }

    private fun drawClip(lock: GlTexture, home: GlTexture, night: Float) {
        val v = shape.now
        val start = clipStart
        val cover = cover ?: return
        if (start == null) return layer(lock, 1f, 1f, night)
        film?.update()
        val picture = soft.of(lock, v[5] * width / 1080f)
        val tall = height.toFloat() / width
        val moving = opening && film?.drawn == true && film.position > 0L
        cover.use()
        cover.texture("uPicture", picture, 0)
        cover.texture("uHome", home, 1)
        cover.texture("uStart", start, 2)
        film?.let { cover.texture("uFilm", it.picture, 3); cover.matrix("uMatrix", it.matrix) }
        cover.set("uPlace", v[0], v[1], v[2], 0f)
        cover.set("uContent", tall / v[3], 1f / v[3])
        cover.set("uTall", tall)
        turn(cover, "uTurn", v[4])
        cover.set3("uMain", colors[0].rgb())
        cover.set("uMoving", if (moving) 1f else 0f)
        // The film opens by itself. Without it, and on the way back, the shape fades into the whole photo.
        cover.set("uOpen", if (opening) 0f else v[7])
        cover.set("uLock", v[6])
        cover.set("uNight", night)
        screen.draw()
    }

    private fun turn(program: GlProgram, name: String, degrees: Float) {
        val angle = degrees * PI.toFloat() / 180f
        program.set(name, sin(angle), cos(angle))
    }

    /** The photo as the lock screen shows it. */
    private fun lock(photo: GlTexture): GlTexture {
        when (setup.lock) {
            PhotoSetup.LOCK_RODS, PhotoSetup.LOCK_WAVES -> if (rods.now[2] >= 1f && rods.now[0] >= 1f) return photo
            PhotoSetup.LOCK_FROST -> if (frost.now[1] >= 1f) return photo
            PhotoSetup.LOCK_FLAT -> Unit
            else -> return photo
        }
        // One colour needs no pixels of its own.
        val part = if (setup.lock == PhotoSetup.LOCK_FLAT) .02f else 1f
        val target = lockPicture ?: target(part).also { lockPicture = it }
        target.draw {
            if (setup.lock == PhotoSetup.LOCK_FLAT) fill(PhotoSetup.flat(setup.lockColor, colors, setup.tune.lockFlat)) else {
                val glass = glass!!
                glass.use()
                glass.texture("uPicture", photo)
                if (setup.lock == PhotoSetup.LOCK_FROST) {
                    glass.texture("uGrain", grain!!, 1)
                    glass.texture("uCloud", cloud!!, 2)
                    // Eight texels are one grain, and a grain is 6.7 by 8.4 pixels on a screen 1080 wide.
                    glass.set("uTile", 1080f / 429f / setup.tune.grain, 1080f / 538f * height / width / setup.tune.grain)
                    glass.set("uPush", .1f * setup.tune.frost)
                    glass.set("uOffset", cloudX, cloudY)
                    glass.set("uFlat", frost.now[0])
                    glass.set("uFront", frost.now[1])
                } else {
                    val v = rods.now
                    glass.set("uShown", v[0])
                    glass.set("uWidth", v[1])
                    glass.set("uPitch", v[1])
                    glass.set("uFront", v[2])
                    glass.set("uForce", v[3], v[4])
                    glass.set("uWave", if (setup.lock == PhotoSetup.LOCK_WAVES) .045f * setup.tune.wave else 0f)
                }
                screen.draw()
            }
        }
        return target.texture
    }

    /** What the home screen shows. */
    private fun home(): GlTexture {
        val photo = (homePhoto ?: lockPhoto)!!.texture
        when (setup.home) {
            PhotoSetup.HOME_BLUR -> return blurred ?: homeSoft.of(photo, 22f * setup.tune.blur * width / 1080f).also { blurred = it }
            in PhotoSetup.HOME_MOVING, PhotoSetup.HOME_FLAT -> Unit
            else -> return photo
        }
        val part = when (setup.home) { 0, 1 -> 1f; 3 -> .4f; PhotoSetup.HOME_FLAT -> .02f; else -> .5f }
        val target = homePicture ?: target(part).also { homePicture = it }
        target.draw {
            val play = play
            if (play == null) fill(PhotoSetup.flat(setup.homeColor, homeColors, setup.tune.homeFlat)) else {
                play.use()
                play.set3("uOne", playColor(0))
                play.set3("uTwo", playColor(1))
                play.set3("uThree", playColor(2))
                play.set("uSize", target.texture.width.toFloat(), target.texture.height.toFloat())
                play.set("uTime", time)
                if (setup.home <= 1) play.set("uKind", setup.home.toFloat())
                if (setup.home == 2) play.set2("uPoint", points(), 0, 4)
                screen.draw()
            }
        }
        return target.texture
    }

    private fun playColor(n: Int): FloatArray {
        val color = (setup.tune.play[n] ?: homeColors[n]).rgb()
        return FloatArray(3) { color[it] * setup.tune.homeLight }
    }

    private fun target(part: Float) = GlTarget(max(1, (width * part).toInt()), max(1, (height * part).toInt()))

    /** Each of the four colours wanders inside its own quarter. */
    private fun points() = FloatArray(8) { i ->
        val n = i / 2
        val cell = if (i % 2 == 0) n / 2 else n % 2
        (cell + .5f + .5f * sin(time * .5f + PHASE[i])) * .5f
    }

    private fun fill(color: Int) {
        fill.use()
        fill.set3("uColor", color.rgb())
        screen.draw()
    }

    override fun release() {
        film?.release()
    }

    override fun delete() {
        dropSources()
        listOf(lockPhoto, homePhoto, lockPicture, homePicture).forEach { it?.delete() }
        listOf(grain, cloud, clipStart, film?.picture).forEach { it?.delete() }
        listOf(crop, shown, fill, glass, cover, play).forEach { it?.delete() }
        soft.delete()
        homeSoft.delete()
        super.delete()
    }

    private companion object {
        val CLEARS = Ease.cubic(.34f, 0f, .69f, 1f)
        val PHASE = floatArrayOf(12.8f, 15.1f, 20.7f, 23.4f, 24.9f, 28.2f, 11.2f, 13.6f)
    }
}

/** How long the changes of the photo take. */
internal object PhotoPace {
    private val SOFT = Ease.cubic(.33f, 0f, .67f, 1f)

    // From dark to lock, lock to dark, dark to home, home to dark, lock to home, home to lock.
    private fun step(from: AliveScene, to: AliveScene) = when {
        from == AliveScene.AOD -> if (to == AliveScene.UNLOCKED) 2 else 0
        to == AliveScene.AOD -> if (from == AliveScene.UNLOCKED) 3 else 1
        else -> if (to == AliveScene.UNLOCKED) 4 else 5
    }

    /** The slower of the two screens sets the pace. */
    fun blend(setup: PhotoSetup, from: AliveScene, to: AliveScene): Pair<Int, Ease> {
        val step = step(from, to)
        val dark = when (setup.aod) {
            PhotoSetup.AOD_LENS -> intArrayOf(950, 650, 300, 650, 650, 300)
            PhotoSetup.AOD_DIM -> intArrayOf(250, 1200, 350, 350, 300, 300)
            PhotoSetup.AOD_BLACK -> intArrayOf(250, 250, 250, 250, 0, 0)
            else -> intArrayOf(750, 750, 750, 750, 800, 400)
        }
        val lock = when (setup.lock) {
            PhotoSetup.LOCK_PLAIN -> intArrayOf(250, 250, 250, 250, 400, 400)
            PhotoSetup.LOCK_RODS, PhotoSetup.LOCK_WAVES -> intArrayOf(850, 200, 200, 200, 500, 850)
            PhotoSetup.LOCK_FROST -> intArrayOf(1500, 200, 200, 200, 200, 1500)
            else -> intArrayOf(250, 250, 250, 250, 500, 500)
        }
        val home = if (setup.home in PhotoSetup.HOME_MOVING) IntArray(6) else intArrayOf(250, 250, 250, 250, 500, 500)
        val time = when (step) {
            0, 1 -> if (setup.aod == PhotoSetup.AOD_BLACK) 250 else max(dark[step], lock[step])
            2, 3 -> if (setup.aod == PhotoSetup.AOD_BLACK) 250 else max(dark[step], home[step])
            else -> max(lock[step], home[step])
        }
        return time to if (step == 2 || step == 3) SOFT else Ease.Linear
    }

    /** Shown part, rod width, front, force. */
    fun rods(from: AliveScene, to: AliveScene, wavy: Boolean): List<Track> {
        val quick = Ease.cubic(.23f, .09f, .16f, 1f)
        val late = Ease.cubic(.48f, .22f, .46f, 1f)
        return when (step(from, to)) {
            2 -> listOf(Track(0..4, 200, quick))
            1, 4 -> listOf(Track(0..0, 1500, Ease.cubic(.22f, .66f, .15f, 1f)), Track(1..2, 1500, late), Track(3..4, 700, late))
            3 -> listOf(Track(0..0, 800, Ease.cubic(.1f, 0f, .3f, 1f)), Track(1..4, 200, quick))
            else -> listOf(Track(0..1, 850, quick), Track(2..2, if (wavy) 470 else 425, quick), Track(3..4, 850, quick))
        }
    }

    /** Blur, shadow, radius and middle, bend, turn of the shadow. */
    fun lens(from: AliveScene, to: AliveScene): List<Track> {
        val bend = Ease.cubic(0f, .5f, 0f, 1f)
        return when (step(from, to)) {
            0, 5 -> listOf(Track(0..0, 183, SOFT), Track(1..1, 33, SOFT), Track(2..4, 950, Ease.cubic(.13f, .04f, 0f, 1f)),
                Track(5..5, 800, bend), Track(6..6, 1000))
            2 -> listOf(Track(0..0, 183, SOFT), Track(1..1, 33, SOFT), Track(2..4, 1000, Ease.cubic(0f, 0f, 0f, 1f)),
                Track(5..5, 900, bend), Track(6..6, 1000))
            4 -> listOf(Track(0..0, 3840, SOFT), Track(1..6, 650, Ease.cubic(.13f, .04f, 0f, 1f)))
            else -> listOf(Track(0..0, 650, Ease.cubic(.17f, 0f, .83f, 1f)), Track(1..1, 650, SOFT),
                Track(2..4, 650, Ease.cubic(.37f, .04f, .04f, 1f)), Track(5..5, 650, SOFT), Track(6..6, 650, Ease.cubic(.37f, .02f, .04f, 1f)))
        }
    }
}

/** One of the five shapes that need the original films. [lower] is in dp of a screen 360 wide. */
internal class PhotoClip private constructor(
    val length: Int, val turn: Float, val blur: Float, val size: Float, val content: Float, val lower: Float,
    private val wake: List<Track>, private val sleep: List<Track>
) {
    fun pace(from: AliveScene, to: AliveScene): List<Track> {
        val photo = Track(6..6, if (from == AliveScene.KEYGUARD && to == AliveScene.UNLOCKED) 800 else 400, SOFT)
        val open = Track(7..7, length, Ease.Linear)
        return when {
            from == AliveScene.AOD -> wake + photo + open
            to == AliveScene.AOD -> sleep + photo + open
            else -> listOf(Track(0..5, 400), photo, open)
        }
    }

    companion object {
        private val SOFT = Ease.cubic(.33f, 0f, .67f, 1f)
        private val PLAIN = Ease.cubic(.25f, 0f, .25f, 1f)

        // Middle, size, content size, turn, blur.
        private fun tracks(move: Track, size: Track, content: Track, turn: Track, blur: Track) = listOf(move, size, content, turn, blur)

        val all: List<PhotoClip> = listOf(
            Ease.cubic(.28f, 0f, .33f, 1f).let { e ->
                PhotoClip(484, 5f, 0f, .70486f, 1f, 0f,
                    tracks(Track(0..1, 517, e, 50), Track(2..2, 517, e, 50), Track(3..3, 517, e, 50), Track(4..4, 167, SOFT), Track(5..5, 400)),
                    tracks(Track(0..1, 450, e), Track(2..2, 450, e), Track(3..3, 450, e), Track(4..4, 450, e), Track(5..5, 400)))
            },
            Ease.cubic(.37f, .01f, .34f, 1f).let { e ->
                PhotoClip(517, 0f, 22f, .986f, 2.34f, 92f,
                    tracks(Track(0..1, 367, Ease.cubic(.32f, .01f, .1f, 1f)), Track(2..2, 367, Ease.cubic(.32f, .03f, .1f, .99f)),
                        Track(3..3, 533, e), Track(4..4, 400), Track(5..5, 533, e)),
                    tracks(Track(0..1, 467, Ease.cubic(.32f, .01f, .1f, 1f), 176), Track(2..2, 567, Ease.cubic(.32f, -.04f, .1f, 1.01f), 176),
                        Track(3..3, 600, SOFT), Track(4..4, 400), Track(5..5, 600, SOFT)))
            },
            Ease.cubic(.06f, .12f, .25f, 1f).let { e ->
                PhotoClip(617, 0f, 100f, .917f, 2.34f, 0f,
                    tracks(Track(0..1, 250, e, 133), Track(2..2, 267, e, 133), Track(3..3, 717, Ease.cubic(.17f, 0f, .25f, 1f)),
                        Track(4..4, 400), Track(5..5, 717, PLAIN)),
                    tracks(Track(0..1, 433, PLAIN, 200), Track(2..2, 533, PLAIN, 200), Track(3..3, 667, SOFT), Track(4..4, 400), Track(5..5, 667, SOFT)))
            },
            PhotoClip(717, 0f, 100f, .833f, 2.34f, 0f,
                tracks(Track(0..1, 483, PLAIN), Track(2..2, 483, PLAIN), Track(3..3, 750, PLAIN), Track(4..4, 400), Track(5..5, 750, PLAIN)),
                tracks(Track(0..1, 433, Ease.cubic(.14f, 0f, .33f, .95f), 217), Track(2..2, 467, Ease.cubic(.14f, 0f, .67f, 1f), 217),
                    Track(3..3, 667, PLAIN), Track(4..4, 400), Track(5..5, 667, PLAIN))),
            PhotoClip(917, 0f, 100f, .833f, 2.34f, 0f,
                tracks(Track(0..1, 450, PLAIN, 383), Track(2..2, 517, PLAIN, 317), Track(3..3, 600, PLAIN, 350), Track(4..4, 400), Track(5..5, 600, PLAIN, 350)),
                tracks(Track(0..1, 433, Ease.cubic(.14f, 0f, .1f, 1f), 267), Track(2..2, 533, Ease.cubic(.14f, 0f, .1f, 1f), 267),
                    Track(3..3, 600, PLAIN), Track(4..4, 400), Track(5..5, 600, PLAIN)))
        )
    }
}
