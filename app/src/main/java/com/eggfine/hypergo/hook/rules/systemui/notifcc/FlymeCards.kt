package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.eggfine.hypergo.ccapi.CcCard
import com.eggfine.hypergo.hook.core.ReflectHelper
import java.lang.reflect.Proxy
import java.util.concurrent.Executors

/** A tile behind a card of Flyme. */
internal class FlymeTile(private val skin: FlymeSkin, spec: String, changed: () -> Unit) :
    PanelTile(skin.loader, { skin.controllers }, spec, FlymeNetworkCard.TYPE, changed) {
    override fun clicked() = skin.clicked(spec)
}

/** The round icon of a card, which alone shows by its colour whether something is on. */
@SuppressLint("ViewConstructor")
internal class FlymeDisc(context: Context, private val skin: FlymeSkin) : View(context) {
    private val look = PanelLook(context)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fade = FlymeFade(this, 2)
    private var key: String? = null
    private var generation = -1
    private var own: Drawable? = null
    private var picture: Drawable? = null
    private var film: FlymeFilm? = null
    private var filmAt = 0L

    /** Null where the disc is no switch. */
    private var checked: Boolean? = null

    fun show(key: String, tile: FlymeTile?, ground: Int, ink: Int) {
        val before = checked
        checked = tile?.let { it.level == 2 }
        if (key != this.key || generation != skin.generation) {
            this.key = key
            generation = skin.generation
            own = if (tile == null) skin.role(context, key) else skin.glyph(context, key)
            film = null
        } else if (checked != before) {
            film = skin.film(key, FlymeFiles.nameOf(key) + if (checked == true) "_on" else "_off")
            filmAt = SystemClock.uptimeMillis()
        }
        picture = own ?: skin.picture(tile?.state)
        fade.show(isShown, ground, ink)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        paint.color = fade[0]
        canvas.drawCircle(width / 2f, height / 2f, minOf(width, height) / 2f, paint)
        film?.let {
            if (it.draw(canvas, SystemClock.uptimeMillis() - filmAt, width / 2f, height / 2f, look.dp(20f), fade[1])) return postInvalidateOnAnimation()
            film = null
        }
        val it = picture ?: return
        // The pictures of HyperOS fill their field, those of Flyme leave some room in it.
        val half = look.dp(if (own != null) 10f else 9f).toInt()
        it.setBounds(width / 2 - half, height / 2 - half, width / 2 + half, height / 2 + half)
        it.setTint(fade[1])
        it.draw(canvas)
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        val on = checked ?: return
        info.className = "android.widget.Switch"
        info.isCheckable = true
        info.setChecked(on)
    }
}

/** A disc, a name with a second line below, and the arrow that says that there is more. */
@SuppressLint("ViewConstructor")
internal class FlymeRow(context: Context, private val skin: FlymeSkin) : LinearLayout(context) {
    private val look = PanelLook(context)
    val disc = FlymeDisc(context, skin)
    private val title = line(12f, 500)
    private val second = line(10f, 400)
    private val arrow = ImageView(context)
    private var generation = skin.generation
    private var glyph = skin.glyph(context, "caret")

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPaddingRelative(look.dp(14f).toInt(), 0, look.dp(12f).toInt(), 0)
        clipChildren = false
        val round = look.dp(38f).toInt()
        addView(disc, LayoutParams(round, round))
        addView(LinearLayout(context).apply {
            orientation = VERTICAL
            addView(title)
            addView(second)
        }, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = look.dp(6f).toInt() })
        val small = look.dp(16f).toInt()
        arrow.setImageDrawable(glyph ?: FlymeShape("caret"))
        arrow.scaleType = ImageView.ScaleType.FIT_CENTER
        addView(arrow, LayoutParams(small, small))
        FlymeDraw.press(disc)
    }

    private fun line(size: Float, weight: Int) = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        typeface = FlymeDraw.weight(weight)
        includeFontPadding = false
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.MARQUEE
        marqueeRepeatLimit = 1
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun show(colors: FlymeColors, name: CharSequence, below: CharSequence?, isThere: Boolean, more: Boolean) {
        put(title, name, if (isThere) colors.title else colors.titleNone)
        put(second, below, colors.second)
        second.visibility = if (below.isNullOrBlank()) GONE else VISIBLE
        arrow.visibility = if (more) VISIBLE else GONE
        if (generation != skin.generation) {
            generation = skin.generation
            glyph = skin.glyph(context, "caret")
            arrow.setImageDrawable(glyph ?: FlymeShape("caret"))
        }
        // Flyme's arrow is faint already.
        arrow.drawable?.setTint(if (glyph != null) colors.title else colors.hint)
        contentDescription = if (below.isNullOrBlank()) name else "$name, $below"
    }

    private fun put(view: TextView, text: CharSequence?, color: Int) {
        view.setTextColor(color)
        if (view.text?.toString() != text?.toString().orEmpty()) view.text = text
        view.isSelected = true
    }
}

/** What the cards of Flyme have in common. */
internal abstract class FlymeCard(protected val skin: FlymeSkin) : CcCard {
    private var context: Context? = null

    // The details grow out of the whole card, as the cards of Flyme do.
    override fun icon(): Any? = null
    override fun corner() = context?.let { PanelLook(it).dp(FlymeSkin.CORNER) } ?: 0f

    protected fun <T : View> size(view: T, rows: Int): T {
        val look = PanelLook(view.context)
        context = view.context
        look.place(view)
        if (rows == 2) (view.layoutParams as ViewGroup.MarginLayoutParams).height = look.size("control_center_universal_2_rows_size", 157f).toInt()
        return view
    }

    /** HyperOS puts its material on [card] whenever something changes, and that must go. */
    protected fun ground(card: View, on: View = card) {
        skin.plain(card)
        on.background = FlymeDraw.ground(FlymeColors(card.context).card, PanelLook(card.context).dp(FlymeSkin.CORNER))
    }
}

/** Wi-Fi, mobile data and Bluetooth below each other. */
internal class FlymeNetworkCard(skin: FlymeSkin) : FlymeCard(skin) {
    private val tiles = NetworkCard.SPECS.map { spec -> FlymeTile(skin, spec) { show(spec) } }
    private var rows = emptyMap<String, FlymeRow>()
    private var holder: Any? = null
    private var listening = false

    override fun type() = TYPE

    override fun create(parent: ViewGroup): View = size(LinearLayout(parent.context), 2).apply {
        orientation = LinearLayout.VERTICAL
        clipChildren = false
        val room = PanelLook(context).dp(8f).toInt()
        setPadding(0, room, 0, room)
        ground(this)
    }

    override fun bind(view: View, holder: Any) {
        if (this.holder === holder && rows.isNotEmpty() && rows.values.first().parent === view) return tiles.forEach { show(it.spec) }
        release()
        this.holder = holder
        val box = view as LinearLayout
        box.removeAllViews()
        rows = tiles.associate { it.spec to row(it, box.context) }
        for (tile in tiles) {
            box.addView(rows.getValue(tile.spec), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            tile.attach(holder, listening)
            show(tile.spec)
        }
    }

    private fun row(tile: FlymeTile, context: Context) = FlymeRow(context, skin).apply {
        disc.setOnClickListener { tile.toggle(it) }
        disc.setOnLongClickListener { tile.details(it, true); true }
        // Without a second SIM there are no details of the mobile data, and the whole row is its switch.
        setOnClickListener { if (tile.spec == "cell" && !tile.flag("dualTarget")) tile.toggle(it) else tile.details(it, false) }
        setOnLongClickListener { tile.details(it, true); true }
    }

    private fun show(spec: String) {
        val row = rows[spec] ?: return
        val tile = tiles.first { it.spec == spec }
        val colors = FlymeColors(row.context)
        val level = tile.level
        row.disc.show(
            spec, tile, if (level != 2) colors.discOff else if (spec == "cell") colors.discData else colors.discOn,
            if (level == 2) 0xFFFFFFFF.toInt() else if (level == 1) colors.iconOff else colors.iconNone
        )
        val name = skin.word(spec) ?: tile.name ?: tile.text("label") ?: ""
        row.show(colors, name, below(tile, level, row.context), level != 0, spec != "cell" || tile.flag("dualTarget"))
        row.disc.contentDescription = tile.text("contentDescription") ?: name
    }

    /** The network or the device, and otherwise that there is none. */
    private fun below(tile: FlymeTile, level: Int, context: Context): CharSequence {
        val look = PanelLook(context)
        fun state(name: String) = look.text("qs_control_big_tile_state_$name")
        return when {
            level == 0 -> state("unavailable")
            level == 2 && tile.flag("isTransient") -> state("opening")
            level != 2 -> state("disconnected")
            tile.spec == "cell" -> carrier() ?: tile.text("secondaryLabel") ?: state("opened")
            tile.isConnected -> tile.text("label") ?: state("connected")
            else -> state("disconnected")
        }
    }

    private fun carrier(): String? = runCatching {
        ReflectHelper.currentApplication()?.getSystemService(TelephonyManager::class.java)
            ?.createForSubscriptionId(SubscriptionManager.getDefaultDataSubscriptionId())?.networkOperatorName?.takeIf { it.isNotBlank() }
    }.getOrNull()

    override fun refresh(view: View) {
        ground(view)
        for (tile in tiles) show(tile.spec)
    }

    override fun listen(on: Boolean) {
        listening = on
        if (on) skin.glyphs.look()
        for (tile in tiles) tile.listen(on)
    }

    fun release() {
        for (tile in tiles) tile.release()
        for (row in rows.values) (row.parent as? ViewGroup)?.removeView(row)
        rows = emptyMap()
        holder = null
    }

    companion object {
        const val TYPE = 7340103
    }
}

/** Do not disturb. The card itself gets smaller while it is touched, and not only its disc. */
internal class FlymeDndCard(skin: FlymeSkin) : FlymeCard(skin) {
    private val tile = FlymeTile(skin, "quietmode") { show() }
    private var row: FlymeRow? = null
    private var listening = false

    override fun type() = 7340105

    // HyperOS moves and scales the outer view, so the press has one of its own.
    override fun create(parent: ViewGroup): View = size(FrameLayout(parent.context), 1).apply {
        clipChildren = false
        addView(FlymeRow(context, skin), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    override fun bind(view: View, holder: Any) {
        val next = (view as ViewGroup).getChildAt(0) as FlymeRow
        if (next !== row) {
            row = next
            FlymeDraw.press(next)
            FlymeDraw.press(next.disc) { next }
            next.disc.setOnClickListener { tile.toggle(it) }
            next.setOnClickListener { tile.details(it, false) }
            for (part in listOf<View>(next, next.disc)) part.setOnLongClickListener { tile.details(it, true); true }
        }
        tile.attach(holder, listening)
        ground(view, next)
        show()
    }

    private fun show() {
        val row = row ?: return
        val colors = FlymeColors(row.context)
        val look = PanelLook(row.context)
        val on = tile.level == 2
        row.disc.show("quietmode", tile, if (on) colors.discOn else colors.discOff, if (on) 0xFFFFFFFF.toInt() else if (tile.level == 1) colors.iconOff else colors.iconNone)
        val name = skin.word("quietmode") ?: tile.name ?: tile.text("label") ?: ""
        val below = when {
            on -> tile.text("secondaryLabel") ?: look.text("qs_control_big_tile_state_opened")
            tile.level == 1 -> look.text("switch_bar_off")
            else -> look.text("qs_control_big_tile_state_unavailable")
        }
        row.show(colors, name, below, tile.level != 0, true)
        row.disc.contentDescription = tile.text("contentDescription") ?: name
    }

    override fun refresh(view: View) {
        (view as ViewGroup).getChildAt(0)?.let { ground(view, it) }
        show()
    }

    override fun listen(on: Boolean) {
        listening = on
        tile.listen(on)
    }

    fun release() = tile.release()
}

/** Opens the device centre of HyperOS, in the way its own entry does. */
internal class FlymeHubCard(skin: FlymeSkin) : FlymeCard(skin) {
    override fun type() = 7340106

    private fun intent() = Intent("com.milink.service.deviceworld").addCategory(Intent.CATEGORY_DEFAULT).putExtra("ref", "control_center")

    fun usable(): Boolean = runCatching {
        val context = ReflectHelper.currentApplication() ?: return true
        // The panel is made before the phone is unlocked for the first time, when most apps are not found otherwise.
        val anytime = PackageManager.MATCH_DIRECT_BOOT_AWARE or PackageManager.MATCH_DIRECT_BOOT_UNAWARE
        context.packageManager.resolveActivity(intent(), anytime) != null
    }.getOrDefault(true)

    override fun create(parent: ViewGroup): View {
        val row = size(FlymeRow(parent.context, skin), 1)
        for (part in listOf<View>(row, row.disc)) part.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            skin.open(it.context, intent(), false)
        }
        row.disc.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        return row
    }

    override fun bind(view: View, holder: Any) = refresh(view)

    override fun refresh(view: View) {
        ground(view)
        val colors = FlymeColors(view.context)
        val row = view as FlymeRow
        row.disc.show("hub", null, colors.discOff, colors.iconOff)
        row.show(colors, skin.word("hub") ?: PanelLook(view.context).text("mi_smart_hub_entry_title"), null, true, false)
    }

    override fun listen(on: Boolean) = Unit
}

/** What plays, from the sessions of the system. */
internal class FlymeMediaCard(skin: FlymeSkin) : FlymeCard(skin) {
    class Shown(val title: CharSequence, val artist: CharSequence?, val art: Bitmap?, val badge: Drawable?, val isPlaying: Boolean)

    private val main = Handler(Looper.getMainLooper())
    private val worker by lazy { Executors.newSingleThreadExecutor() }
    private val manager by lazy { ReflectHelper.currentApplication()?.getSystemService(MediaSessionManager::class.java) }
    private var view: FlymeMediaView? = null
    private var controller: MediaController? = null
    private var last: MediaSession.Token? = null
    private var listening = false

    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { choose(it.orEmpty()) }
    private val follow = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = show()
        override fun onPlaybackStateChanged(state: PlaybackState?) = show()
        override fun onSessionDestroyed() = look()
    }

    override fun type() = 7340104

    override fun create(parent: ViewGroup): View = size(FlymeMediaView(parent.context, skin, ::act), 2)

    override fun bind(view: View, holder: Any) {
        this.view = view as FlymeMediaView
        refresh(view)
        show()
    }

    override fun refresh(view: View) {
        ground(view)
        (view as FlymeMediaView).colors()
    }

    override fun listen(on: Boolean) {
        if (on == listening) return
        listening = on
        runCatching {
            if (on) {
                manager?.addOnActiveSessionsChangedListener(sessions, null, main)
                look()
            } else {
                manager?.removeOnActiveSessionsChangedListener(sessions)
                controller?.unregisterCallback(follow)
                controller = null
            }
        }.onFailure { skin.warn("media sessions", it) }
    }

    fun release() = listen(false)

    private fun look() {
        runCatching { choose(manager?.getActiveSessions(null).orEmpty()) }.onFailure { skin.warn("media sessions", it) }
    }

    /** The one that plays, or the one that was shown last. */
    private fun choose(list: List<MediaController>) {
        if (!listening) return
        val next = list.firstOrNull { it.playbackState?.isActive == true } ?: list.firstOrNull { it.sessionToken == last } ?: list.firstOrNull { it.metadata != null }
        if (next == null || next.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(follow)
            controller = next
            next?.registerCallback(follow, main)
        }
        last = next?.sessionToken ?: last
        show()
    }

    private fun show() {
        val from = controller
        val target = view ?: return
        if (from == null) return target.show(null)
        val context = target.context
        // Reading a session asks its app, and the picture may be large.
        worker.execute {
            val now = runCatching { read(context, from) }.onFailure { skin.warn("media", it) }.getOrNull()
            main.post { if (controller === from && view === target) target.show(now) }
        }
    }

    private fun read(context: Context, from: MediaController): Shown? {
        val data = from.metadata ?: return null
        fun text(vararg keys: String) = keys.firstNotNullOfOrNull { key -> data.getText(key)?.takeIf { it.isNotBlank() } }
        val title = text(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: return null
        val artist = text(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
        val art = listOf(MediaMetadata.METADATA_KEY_ALBUM_ART, MediaMetadata.METADATA_KEY_ART, MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            .firstNotNullOfOrNull { data.getBitmap(it) }
            ?: listOf(MediaMetadata.METADATA_KEY_ALBUM_ART_URI, MediaMetadata.METADATA_KEY_ART_URI, MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
                .firstNotNullOfOrNull { data.getString(it) }?.let { load(context, it) }
        val badge = runCatching { context.packageManager.getApplicationIcon(from.packageName) }.getOrNull()
        return Shown(title, artist, art, badge, from.playbackState?.isActive == true)
    }

    /** Only what lies on the phone. */
    private fun load(context: Context, address: String): Bitmap? = runCatching {
        val uri = Uri.parse(address)
        if (uri.scheme != ContentResolver.SCHEME_CONTENT && uri.scheme != ContentResolver.SCHEME_ANDROID_RESOURCE) return null
        context.contentResolver.openInputStream(uri)?.use(BitmapFactory::decodeStream)
    }.getOrNull()

    private fun act(role: String) {
        val context = view?.context ?: return
        val now = controller
        runCatching {
            when (role) {
                "media_prev" -> now?.transportControls?.skipToPrevious()
                "media_next" -> now?.transportControls?.skipToNext()
                "media_play" -> if (now == null) resume() else if (now.playbackState?.isActive == true) now.transportControls.pause() else now.transportControls.play()
                "media_output" -> output(context, now?.packageName)
                else -> app(context, now)
            }
        }.onFailure { skin.warn("media $role", it) }
    }

    private fun app(context: Context, from: MediaController?) {
        from ?: return
        val page = from.sessionActivity
        if (page != null) return skin.open(context, page)
        context.packageManager.getLaunchIntentForPackage(from.packageName)?.let { skin.open(context, it, true) }
    }

    /** As the button of a headset does: the app that played last goes on. */
    private fun resume() {
        val audio = ReflectHelper.currentApplication()?.getSystemService(AudioManager::class.java) ?: return
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) audio.dispatchMediaKeyEvent(KeyEvent(action, KeyEvent.KEYCODE_MEDIA_PLAY))
    }

    /** Where the sound goes: the page of HyperOS, or the dialog of Android without it. */
    private fun output(context: Context, app: String?) {
        val page = Intent("miui.intent.action.ACTIVITY_MIPLAY_DETAIL").addCategory(Intent.CATEGORY_DEFAULT).putExtra("ref", "control_center")
        val system = ReflectHelper.currentApplication() ?: context
        if (system.packageManager.resolveActivity(page, 0) != null) return skin.open(context, page, true)
        system.sendBroadcast(Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG").setPackage("com.android.systemui").putExtra("package_name", app))
    }
}

@SuppressLint("ViewConstructor")
internal class FlymeMediaView(context: Context, private val skin: FlymeSkin, private val act: (String) -> Unit) : LinearLayout(context) {
    private val look = PanelLook(context)
    private val art = FlymeArt(context, skin)
    private val title = line(13f, 500)
    private val artist = line(10f, 400)
    private val output = button("media_output", "miplay_accessibility_cast")
    private val previous = button("media_prev", "miplay_accessibility_prev")
    private val play = button("media_play", "miplay_accessibility_play")
    private val next = button("media_next", "miplay_accessibility_next")
    private var isIdle = true
    private var generation = skin.generation

    init {
        orientation = VERTICAL
        clipChildren = false
        val room = look.dp(12f).toInt()
        // The buttons reach down to the edge, so that they are easier to hit.
        setPadding(room, room, room, 0)
        addView(FrameLayout(context).apply {
            addView(art, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START))
            val box = look.dp(28f).toInt()
            output.setPaddingRelative(look.dp(8f).toInt(), 0, 0, look.dp(8f).toInt())
            addView(output, FrameLayout.LayoutParams(box, box, Gravity.TOP or Gravity.END))
        }, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(title, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = look.dp(4f).toInt() })
        addView(artist, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = look.dp(1f).toInt() })
        addView(FrameLayout(context).apply {
            clipChildren = false
            // Back and forth do not change sides with the language.
            layoutDirection = LAYOUT_DIRECTION_LTR
            for ((view, place, side) in listOf(Triple(previous, Gravity.LEFT, 4f), Triple(play, Gravity.CENTER_HORIZONTAL, 10f), Triple(next, Gravity.RIGHT, 4f))) {
                val beside = look.dp(side).toInt()
                view.setPadding(beside, look.dp(11f).toInt(), beside, look.dp(12f).toInt())
                addView(view, FrameLayout.LayoutParams(look.dp(24f).toInt() + 2 * beside, ViewGroup.LayoutParams.MATCH_PARENT, place))
            }
        }, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, look.dp(47f).toInt()))
        setOnClickListener { act("open") }
    }

    private fun line(size: Float, weight: Int) = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        typeface = FlymeDraw.weight(weight)
        includeFontPadding = false
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.END
    }

    private fun button(role: String, words: String) = ImageView(context).apply {
        setImageDrawable(skin.role(context, role))
        scaleType = ImageView.ScaleType.FIT_CENTER
        contentDescription = look.text(words)
        FlymeDraw.press(this, .85f)
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            act(role)
        }
    }

    /** Null while nothing plays. */
    fun show(now: FlymeMediaCard.Shown?) {
        isIdle = now == null
        title.text = now?.title ?: skin.word("idle") ?: look.text("miplay_detail_header_no_song")
        artist.text = now?.artist
        // It keeps its place, so that the picture stays as large as it is.
        artist.visibility = if (now?.artist == null) INVISIBLE else VISIBLE
        art.show(now?.art, now?.badge)
        val playing = now?.isPlaying == true
        if (play.tag != playing) {
            play.tag = playing
            play.setImageDrawable(skin.role(context, if (playing) "media_pause" else "media_play"))
            play.contentDescription = look.text(if (playing) "miplay_accessibility_pause" else "miplay_accessibility_play")
        }
        colors()
    }

    fun colors() {
        val colors = FlymeColors(context)
        title.setTextColor(colors.title)
        artist.setTextColor(colors.second)
        if (generation != skin.generation) {
            generation = skin.generation
            for ((view, role) in listOf(output to "media_output", previous to "media_prev", play to if (play.tag == true) "media_pause" else "media_play", next to "media_next")) {
                view.setImageDrawable(skin.role(context, role))
            }
        }
        // Flyme's pictures are as faint as they have to be.
        val isReal = skin.glyphs.has("media_play")
        for (view in listOf(previous, play, next)) {
            view.drawable?.setTint(
                if (isReal) (if (isIdle) colors.titleIdle else colors.title)
                else if (isIdle) colors.buttonIdle else if (view === play && view.tag == true) colors.title else colors.button
            )
        }
        output.drawable?.setTint(if (isReal) colors.title else colors.hint)
        art.invalidate()
    }
}

/** The picture of the album, as wide as it is high, with the icon of the app in its corner. */
@SuppressLint("ViewConstructor")
private class FlymeArt(context: Context, private val skin: FlymeSkin) : View(context) {
    private val look = PanelLook(context)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val corner = Path()
    private val note by lazy { skin.role(context, "media_note") }
    private var art: Bitmap? = null
    private var badge: Drawable? = null
    private var shader: BitmapShader? = null

    fun show(art: Bitmap?, badge: Drawable?) {
        if (art !== this.art) {
            this.art = art
            shader = null
        }
        this.badge = badge
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val side = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(side, side)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        shader = null
    }

    override fun onDraw(canvas: Canvas) {
        val side = width.toFloat()
        val r = look.dp(8f)
        val picture = art
        if (picture == null) {
            skin.glyph(context, "album")?.let {
                corner.rewind()
                corner.addRoundRect(0f, 0f, side, side, r, r, Path.Direction.CW)
                canvas.save()
                canvas.clipPath(corner)
                it.setBounds(0, 0, width, height)
                it.draw(canvas)
                canvas.restore()
                return
            }
            val colors = FlymeColors(context)
            paint.shader = null
            paint.color = colors.discOff
            canvas.drawRoundRect(0f, 0f, side, side, r, r, paint)
            paint.color = colors.record
            canvas.drawCircle(side / 2, side / 2, side * .267f, paint)
            val half = width / 4
            note.setBounds(width / 2 - half, height / 2 - half, width / 2 + half, height / 2 + half)
            note.setTint(colors.note)
            note.draw(canvas)
            return
        }
        paint.color = 0xFFFFFFFF.toInt()
        paint.shader = shader ?: BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            val scale = maxOf(side / picture.width, side / picture.height)
            setLocalMatrix(Matrix().apply {
                setScale(scale, scale)
                postTranslate((side - picture.width * scale) / 2, (side - picture.height * scale) / 2)
            })
            shader = this
        }
        canvas.drawRoundRect(0f, 0f, side, side, r, r, paint)
        val icon = badge ?: return
        val small = look.dp(14f)
        val end = side - look.dp(4f)
        val round = look.dp(4f)
        corner.rewind()
        corner.addRoundRect(end - small, end - small, end, end, round, round, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(corner)
        icon.setBounds((end - small).toInt(), (end - small).toInt(), end.toInt(), end.toInt())
        icon.draw(canvas)
        canvas.restore()
    }
}
