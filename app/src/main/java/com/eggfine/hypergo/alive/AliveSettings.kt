package com.eggfine.hypergo.alive

import android.content.Context
import android.content.SharedPreferences
import com.eggfine.hypergo.alive.scene.PhotoSetup
import com.eggfine.hypergo.alive.scene.WordSetup
import com.eggfine.hypergo.ui.share.undoItems
import java.io.File
import java.time.LocalDateTime

/** What the user chose for the wallpaper. The wallpaper runs inside the app, so plain storage is enough. */
class AliveSettings private constructor(context: Context) {
    private val app = context.applicationContext
    private val prefs: SharedPreferences = app.getSharedPreferences("alive_wallpaper", Context.MODE_PRIVATE)

    var wallpaper: AliveWallpaper
        get() = find(prefs.getString("wallpaper", null))
        set(value) = prefs.edit().putString("wallpaper", value.id).apply()

    private var read = "" to emptyList<AliveDesign>()

    /** What the user made, the newest first. */
    val designs: List<AliveDesign>
        @Synchronized get() {
            val text = prefs.getString(DESIGNS, null).orEmpty()
            if (text != read.first) read = text to AliveDesignText.read(text)
            return read.second
        }

    fun find(id: String?): AliveWallpaper = designs.firstOrNull { it.id == id }?.wallpaper() ?: AliveCatalog.find(id)

    /** Whether [id] is a wallpaper that can be shown right now. */
    fun canShow(id: String): Boolean =
        (designs.firstOrNull { it.id == id }?.wallpaper() ?: AliveCatalog.all.firstOrNull { it.id == id })?.let { it.pack?.isHere(app) != false } == true

    internal var schedule: AliveSchedule
        get() = AliveSchedule.of(this)
        set(value) = prefs.edit().putInt(AliveSchedule.MODE, value.mode.ordinal).putString(AliveSchedule.LIST, value.list.joinToString(" "))
            .putInt(AliveSchedule.AT, AliveSchedule.minutes(value.at)).putInt(AliveSchedule.SHUFFLED, if (value.shuffled) 1 else 0)
            .putString(AliveSchedule.TIMES, AliveSchedule.textOf(value.times))
            .putString(AliveSchedule.TURN, value.turnAfter(schedule, text(AliveSchedule.TURN), LocalDateTime.now(), ::canShow)).apply()

    /** The user's own choice stays until the schedule has another turn. */
    fun choose(wallpaper: AliveWallpaper) {
        val turn = schedule.due(LocalDateTime.now(), ::canShow)?.turn
        prefs.edit().putString(AliveSchedule.TURN, turn).putString("wallpaper", wallpaper.id).apply()
    }

    /** Changes the wallpaper if the schedule asks for it. Returns whether it did. */
    fun follow(now: LocalDateTime = LocalDateTime.now()): Boolean {
        val due = schedule.due(now, ::canShow) ?: return false
        if (due.turn == text(AliveSchedule.TURN)) return false
        val changes = wallpaper.id != due.wallpaper
        prefs.edit().putString(AliveSchedule.TURN, due.turn).putString("wallpaper", due.wallpaper).apply()
        return changes
    }

    /** Puts [design] in the place of its former version, or first when it is new. */
    fun store(design: AliveDesign) {
        val old = designs
        write(if (old.any { it.id == design.id }) old.map { if (it.id == design.id) design else it } else listOf(design) + old)
    }

    /** A wallpaper that is in use goes back to what the design was made from. */
    fun delete(design: AliveDesign) {
        if (wallpaper.id == design.id) wallpaper = AliveCatalog.find(design.base)
        write(designs.filter { it.id != design.id })
    }

    /** Adds what comes from others or from a copy, each under a name that is still free. Returns those that found room. */
    fun add(designs: List<AliveDesign>): List<AliveDesign> {
        val all = this.designs.toMutableList()
        val added = designs.take((AliveDesign.MAX_COUNT - all.size).coerceAtLeast(0)).map { new ->
            val name = new.name.ifEmpty { app.getString(AliveCatalog.find(new.base).name) }
            new.copy(id = AliveDesign.newId(), name = if (all.any { it.name == name }) AliveDesign.freeName(name, all.map { it.name }) else name).also { all += it }
        }
        // The newest first.
        if (added.isNotEmpty()) write(added + this.designs)
        return added
    }

    /** Everything that is chosen here, for a backup or to take a change back. */
    fun saved(): Map<String, Any> = prefs.all.filterKeys { it in KINDS }.mapNotNull { (key, value) -> value?.let { key to it } }.toMap()

    /** Whether the user ever chose something here. Nothing is stored before that. */
    val isUsed: Boolean get() = saved().isNotEmpty()

    /** What [undo] would store, by key; `null` stands for nothing. */
    fun undone(before: Map<String, Any>, after: Map<String, Any>): Map<String, Any?> {
        if (before == after) return emptyMap()
        val now = saved()
        val back = (before.keys + after.keys).filter { before[it] != after[it] && now[it] == after[it] }.associateWith { before[it] }
        if (before[DESIGNS] == after[DESIGNS] || DESIGNS in back) return back
        // What was made since stays, next to what was there before.
        fun read(from: Map<String, Any>) = AliveDesignText.read(from[DESIGNS] as? String ?: "")
        val designs = undoItems(read(before), read(after), read(now), AliveDesign.MAX_STORED) { it.id } ?: return back
        return if (designs == read(now)) back else back + (DESIGNS to AliveDesignText.write(designs))
    }

    /** Goes back to [before] where nothing but [after] has been there since. */
    fun undo(before: Map<String, Any>, after: Map<String, Any>) {
        val back = undone(before, after)
        if (back.isEmpty()) return
        val now = saved()
        val kept = AliveDesignText.read((if (DESIGNS in back) back[DESIGNS] else now[DESIGNS]) as? String ?: "")
        change {
            back.forEach { (key, value) -> put(key, value) }
            keepUsed((if ("wallpaper" in back) back["wallpaper"] else now["wallpaper"]) as? String, kept)
        }
    }

    /** A design that is in use and will be gone goes back to what it was made from. */
    private fun SharedPreferences.Editor.keepUsed(used: String?, designs: List<AliveDesign>) {
        if (used == null || designs.any { it.id == used }) return
        this@AliveSettings.designs.firstOrNull { it.id == used }?.let { putString("wallpaper", it.base) }
    }

    /** Takes over a backup. Designs that are only here stay as long as there is room. */
    fun restore(backup: Map<String, Any>) {
        val merged = merged(backup)
        (merged[DESIGNS] as? String)?.let { release(AliveDesignText.read(it)) }
        change {
            merged.forEach { (key, value) -> put(key, value) }
            (merged[DESIGNS] as? String)?.let { keepUsed((merged["wallpaper"] ?: text("wallpaper")) as? String, AliveDesignText.read(it)) }
        }
    }

    /** Whether [backup] would change anything. */
    fun differs(backup: Map<String, Any>): Boolean = saved().let { now -> merged(backup).any { (key, value) -> now[key] != value } }

    private fun merged(backup: Map<String, Any>): Map<String, Any> {
        val known = backup.filter { (key, value) -> KINDS[key]?.isInstance(value) == true }
        val theirs = (known[DESIGNS] as? String)?.let(AliveDesignText::read).orEmpty().map { old -> old.withFilesOf(designs.firstOrNull { it.id == old.id }) }
        val ids = theirs.mapTo(HashSet()) { it.id }
        val all = (theirs + designs.filter { it.id !in ids }).take(AliveDesign.MAX_STORED)
        // Nothing would be seen of a wallpaper whose files are not on this phone.
        val used = known["wallpaper"]
        val seen = (all.firstOrNull { it.id == used }?.wallpaper() ?: AliveCatalog.all.firstOrNull { it.id == used })?.let { it.pack?.isHere(app) != false } == true
        return (if (seen) known else known - "wallpaper") + if (DESIGNS in known) mapOf(DESIGNS to AliveDesignText.write(all)) else emptyMap()
    }

    /** A backup has no files. Where its own are gone, the ones that the design has [here] stay. */
    private fun AliveDesign.withFilesOf(here: AliveDesign?): AliveDesign {
        if (here == null) return this
        var texts = texts
        for (key in listOf(PhotoSetup.PHOTO, PhotoSetup.HOME_PHOTO)) {
            val now = here.texts[key]
            if (key in texts && AliveFiles.photo(app, texts[key]) == null && AliveFiles.photo(app, now) != null) texts = texts + (key to now!!)
        }
        val font = here.texts[WordSetup.FONT]
        if (texts[WordSetup.FONT]?.let { !WordFont.isKnown(it) && AliveFiles.font(app, it) == null } == true && AliveFiles.font(app, font) != null)
            texts = texts + (WordSetup.FONT to font!!) + (WordSetup.FONT_NAME to here.texts[WordSetup.FONT_NAME].orEmpty())
        return copy(texts = texts)
    }

    private fun SharedPreferences.Editor.put(key: String, value: Any?) {
        when (value) {
            null -> remove(key)
            is Int -> putInt(key, value)
            is String -> putString(key, value)
            is Boolean -> putBoolean(key, value)
        }
    }

    private fun write(designs: List<AliveDesign>) {
        release(designs)
        prefs.edit().putString(DESIGNS, AliveDesignText.write(designs)).apply()
    }

    private fun release(next: List<AliveDesign>) =
        AliveFiles.release(app, designs.flatMapTo(HashSet()) { it.texts.values } - next.flatMapTo(HashSet()) { it.texts.values })

    /** Goes up whenever a photo or a text changes, so that old pictures are not shown again. */
    val version: Int get() = prefs.getInt("version", 0)

    fun int(key: String, default: Int = 0): Int = prefs.getInt(key, default)
    fun text(key: String, default: String = ""): String = prefs.getString(key, null) ?: default

    fun change(edit: SharedPreferences.Editor.() -> Unit) =
        prefs.edit().apply(edit).putInt("version", version + 1).apply()

    fun listen(listener: SharedPreferences.OnSharedPreferenceChangeListener) = prefs.registerOnSharedPreferenceChangeListener(listener)
    fun ignore(listener: SharedPreferences.OnSharedPreferenceChangeListener) = prefs.unregisterOnSharedPreferenceChangeListener(listener)

    companion object {
        const val DESIGNS = "designs"

        /** All that is worth a backup, with the type it has to have. */
        private val KINDS: Map<String, Class<*>> = listOf("wallpaper", DESIGNS, WordSetup.TEXT, AliveSchedule.LIST, AliveSchedule.TIMES).associateWith { String::class.java } +
            listOf(PhotoSetup.AOD, PhotoSetup.LOCK, PhotoSetup.HOME, PhotoSetup.LOCK_COLOR, PhotoSetup.HOME_COLOR, PhotoSetup.SHIFT, PhotoSetup.HOME_SHIFT,
                WordSetup.VERTICAL, WordSetup.STYLE, WordSetup.LAYOUT,
                AliveSchedule.MODE, AliveSchedule.AT, AliveSchedule.SHUFFLED).associateWith { Int::class.javaObjectType }

        /** [backup] without the values that are not of the type they have to be. */
        fun fitting(backup: Map<String, Any>): Map<String, Any> = backup.filter { (key, value) -> KINDS[key]?.isInstance(value) != false }

        @Volatile
        private var instance: AliveSettings? = null

        fun of(context: Context): AliveSettings = instance ?: synchronized(this) {
            instance ?: AliveSettings(context).also { instance = it }
        }

        /** Photos and films stay on the phone and out of backups. */
        fun folder(context: Context): File = File(context.applicationContext.noBackupFilesDir, "alive").apply { mkdirs() }
    }
}
