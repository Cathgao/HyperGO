package com.eggfine.hypergo.hook.rules.systemui.statusbar

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Turns the icons of apps into glyphs of one colour, in the manner of Flyme: the mark alone, as large as it can be, with
 * no line or gap in it that is too thin to be seen.
 *
 * A mark is found by what differs from the colour of the plate that it lies on. What cannot be told apart, such as a
 * photo, gives none. Marks are [N] pixels wide and hold the alpha of each. The numbers in here were set by eye on a few
 * hundred icons.
 */
internal object NotificationGlyphs {
    /** What the small icon of a notification is good for. */
    enum class Worth {
        /** A glyph already. Only its alpha counts, so any single colour will do. */
        GOOD,

        /** A full square or disc, which is all that would be left of it in one colour. */
        PLATE,

        /** The same, but with something on it that can be cut out. */
        MARKED_PLATE,

        /** A shape of its own whose colours matter. */
        COLOURED,
        BLANK
    }

    private const val N = 96
    private const val JUDGED = 64

    /** The box that HyperOS draws notification icons in, in dp. All sizes below are parts of it. */
    private const val BOX = 13f
    private const val PLATE = 11.6f
    private const val PLATE_CORNER = 3f

    /** Lines get as thick as this, but not by more than [GROWTH] on either side. */
    private const val LINE = 1.1f
    private const val GROWTH = .28f

    /** Gaps get as wide as [GAP] where that leaves [CORE] of the lines next to them. */
    private const val GAP = .36f
    private const val CORE = .3f

    /** Gaps up to this wide, such as eyes, do not get smaller when the lines around them get thicker. */
    private const val WIDE_GAP = 2.4f

    /** How far edges are evened out. */
    private const val SOFT = .09f

    /** About how many pixels wide the sheet is that glyphs are drawn on before they get their size. */
    private const val SHEET = 250

    /** How high the pictures of Flyme are, most of which is empty. */
    private const val DRAWN_HIGH = 22f

    /** From this alpha on, a pixel belongs to the mark. */
    private const val INK = .4f

    /** The least that is taken for more than a flaw, as a part of the sheet. */
    private const val DOT = .001f
    /** How much the colours on both sides of a seam differ. */
    private const val SEAM = 36f

    /** Half of how wide the change from one colour to the other may be. */
    private const val SEAM_WIDTH = 3.5f

    /** With as many small holes a mark is one that nobody could make out. */
    private const val BUSY = 45
    private const val TERMS = 6
    private const val ROUNDS = 6

    private val grid = GlyphGrid(N)
    private val everything = BooleanArray(N * N) { true }

    /** What a colour surface is made of, at every pixel: 1, x, y, x², xy and y², with x and y from -1 to 1. */
    private val terms = FloatArray(N * N * TERMS).also {
        for (i in 0 until N * N) {
            val x = ((i % N) / N.toFloat() - .5f) * 2f
            val y = ((i / N) / N.toFloat() - .5f) * 2f
            it[i * TERMS] = 1f
            it[i * TERMS + 1] = x
            it[i * TERMS + 2] = y
            it[i * TERMS + 3] = x * x
            it[i * TERMS + 4] = x * y
            it[i * TERMS + 5] = y * y
        }
    }

    // ---- Small icons ----

    fun judge(icon: GlyphPicture): Worth {
        val small = GlyphGrid(JUDGED)
        val sheet = GlyphSheet.of(icon, GlyphBox(0, 0, icon.width, icon.height).square(), JUDGED)
        val solid = BooleanArray(small.size) { sheet.alpha[it] > .5f }
        if (solid.count { it } < .02f * small.size) return Worth.BLANK
        val whole = small.filled(solid)
        val cutOut = 1f - mean(pick(sheet.alpha) { whole[it] })

        // The edges have colours of their own.
        val core = small.erode(solid).takeIf { inner -> inner.count { it } > 30 } ?: solid
        val light = pick(sheet.colours.l) { core[it] }
        val a = pick(sheet.colours.a) { core[it] }
        val b = pick(sheet.colours.b) { core[it] }
        val vivid = FloatArray(a.size) { sqrt(a[it] * a[it] + b[it] * b[it]) }
        val hasTones = spread(light) > 16f ||
            vivid.count { it > 14f } > .12f * vivid.size && (spread(light) > 9f || spread(vivid) > 9f)
        return when {
            isBlob(small, whole) && cutOut < .05f -> if (hasTones) Worth.MARKED_PLATE else Worth.PLATE
            hasTones -> Worth.COLOURED
            else -> Worth.GOOD
        }
    }

    /** A drawing that is good as it is, in the size of the others. */
    fun own(icon: GlyphPicture, size: Int): FloatArray? {
        val alpha = icon.alpha()
        val box = GlyphGrid(icon.width, icon.height).bounds(BooleanArray(alpha.size) { alpha[it] > .3f }) ?: return null
        var sum = 0f
        for (y in box.top until box.top + box.height) for (x in box.left until box.left + box.width) sum += alpha[y * icon.width + x]
        return place(alpha, icon.width, icon.height, box, size, freeSide(sum / (box.width * box.height)) * size / BOX)
    }

    // ---- Marks ----

    /** The mark on a whole icon, or null when there is none that says anything. */
    fun mark(icon: GlyphPicture): FloatArray? {
        val alpha = icon.alpha()
        val bounds = GlyphGrid(icon.width, icon.height).bounds(BooleanArray(alpha.size) { alpha[it] > .4f }) ?: return null
        val sheet = GlyphSheet.of(icon, bounds.square(), N)
        val area = mask { sheet.alpha[it] > .5f }
        val solid = share(area)
        val start = when {
            solid > .74f && share(grid.filled(area)) - solid < .02f -> onPlate(sheet.colours, withoutRibbons(sheet.colours, area)) ?: return null
            solid > .9f -> return null
            else -> sheet.alpha.copyOf()
        }
        val whole = grid.filled(mask { start[it] > INK })
        val within = if (solid > .74f && isBlob(grid, whole)) onPlate(sheet.colours, grid.erode(whole)) else null
        return finish(start, sheet, within)
    }

    /** The mark on a layer that a launcher would put on a background, or null when the layer is more than a mark. */
    fun markOfLayer(layer: GlyphPicture): FloatArray? {
        val sheet = GlyphSheet.of(layer, GlyphBox(0, 0, layer.width, layer.height).square(), N)
        val area = mask { sheet.alpha[it] > .5f }
        if (share(area) !in 0.03f..<0.7f) return null
        val inside = grid.erode(everything, 3)
        val frame = pick(sheet.alpha) { !inside[it] }
        if (frame.count { it > .5f } >= .25f * frame.size) return null
        return finish(clean(withoutScenery(sheet.alpha.copyOf(), everything, sheet.colours, null)), sheet)
    }

    /**
     * [area] without a banner along the bottom and without badges in the corners. They have a colour of their own, which
     * goes from side to side or fills a corner.
     */
    private fun withoutRibbons(colours: LabColours, area: BooleanArray): BooleanArray {
        val contrast = grid.contrast(colours)
        val box = grid.bounds(area) ?: return area
        val inner = grid.erode(area, 2)
        val outer = grid.erode(area, 5)
        val rim = mask { inner[it] && !outer[it] }
        val plate = FloatArray(3) { p -> percentile(pick(planeOf(colours, p)) { rim[it] && it / N < box.top + box.height / 2 }, .5f) }
        var rest = area
        val size = area.count { it }
        val reach = box.longSide / 9
        for (corner in 0 until 4) {
            val isRight = corner % 2 == 1
            val isBottom = corner >= 2
            val near = mask {
                val x = if (isRight) box.left + box.width - 1 - it % N else it % N - box.left
                val y = if (isBottom) box.top + box.height - 1 - it / N else it / N - box.top
                inner[it] && x + y < reach * 2 && x < reach && y < reach
            }
            if (near.none { it }) continue
            val own = FloatArray(3) { p -> percentile(pick(planeOf(colours, p)) { near[it] }, .5f) }
            if (distance(own, plate) < 20f) continue
            val parts = grid.parts(mask { rest[it] && colours.distance(it, own[0], own[1], own[2]) < 18f })
            val count = IntArray(parts.count + 1)
            for (i in near.indices) if (near[i]) count[parts.of[i]]++
            count[0] = 0
            val part = count.indices.maxBy { count[it] }
            if (part == 0 || count[part] < .5f * near.count { it }) continue
            // Together with what is written on it.
            val ribbon = grid.filled(mask { parts.of[it] == part || !area[it] && isBottom && it / N >= box.top + box.height - 2 })
            val ends = grid.bounds(mask { parts.of[it] == part }) ?: continue
            val isBanner = isBottom && ends.width > .9f * box.width && ends.height < .55f * box.height
            val isBadge = ends.width < .55f * box.width && ends.height < .55f * box.height
            val taken = count { ribbon[it] && area[it] }
            if (!isBanner && !isBadge || taken > (if (isBanner) .42f else .14f) * size) continue
            val gone = grid.dilate(ribbon, 2)
            // The other end of a plate that slowly changes its colour has none.
            val edge = pick(contrast) { gone[it] && !ribbon[it] && outer[it] }
            if (edge.size < 8 || percentile(edge, .12f) < 13f) continue
            rest = BooleanArray(grid.size) { rest[it] && !gone[it] }
        }
        return rest
    }

    private fun planeOf(colours: LabColours, number: Int) = when (number) { 0 -> colours.l; 1 -> colours.a; else -> colours.b }

    private fun distance(a: FloatArray, b: FloatArray): Float {
        var sum = 0f
        for (p in a.indices) sum += (a[p] - b[p]) * (a[p] - b[p])
        return sqrt(sum)
    }

    private fun onPlate(colours: LabColours, area: BooleanArray): FloatArray? {
        val inside = grid.erode(area)
        val found = markOn(colours, inside, 2, 9, .45f)
        val plain = blackOrWhite(colours, inside)
        if (found == null) return plain?.let { tidy(it, area, colours, null) }
        if (plain != null) {
            // A plate of two halves, of which only one was taken for it.
            val inner = grid.erode(inside, 2)
            val rim = mask { inside[it] && !inner[it] }
            if (count { rim[it] && found.alpha[it] > INK } > .3f * rim.count { it } && count { rim[it] && plain[it] > INK } < .02f * rim.count { it }) {
                return tidy(plain, area, colours, null)
            }
            // Simpler and cleaner, if it is as good as all there is.
            val strong = mask { found.strength[it] > .62f && found.alpha[it] > INK }
            val strongSize = strong.count { it }
            if (strongSize > 0 && count { strong[it] && plain[it] > .5f } > .86f * strongSize &&
                count { plain[it] > .5f } > .78f * count { found.alpha[it] > INK }
            ) return tidy(withOthers(plain, found, strong), area, colours, null)
        }
        return tidy(found.alpha, area, colours, found.strength)
    }

    /** Adds what is there in another colour, like the one yellow dot of a white sign. */
    private fun withOthers(plain: FloatArray, found: Found, strong: BooleanArray): FloatArray {
        val parts = grid.parts(strong)
        val covered = IntArray(parts.count + 1)
        for (i in plain.indices) if (plain[i] > .2f) covered[parts.of[i]]++
        val others = grid.dilate(mask { val p = parts.of[it]; p != 0 && parts.sizes[p] > .002f * grid.size && covered[p] < .1f * parts.sizes[p] })
        return FloatArray(grid.size) { if (others[it]) max(plain[it], found.alpha[it]) else plain[it] }
    }

    private fun tidy(alpha: FloatArray, area: BooleanArray, colours: LabColours, strength: FloatArray?): FloatArray =
        withoutPrint(clean(withoutScenery(alpha, area, colours, strength)))

    /** [strength] says how far a pixel is from the plate, 1 being as far as most of the mark, which is [reach] away. */
    private class Found(val alpha: FloatArray, val strength: FloatArray, val reach: Float)

    /**
     * What lies on the plate [area], whose colour is that of the band from [near] to [far] pixels inside of its edge.
     * Null when less than [need] of the band is of one colour, which may change slowly across it.
     */
    private fun markOn(colours: LabColours, area: BooleanArray, near: Int, far: Int, need: Float): Found? {
        val outer = grid.erode(area, near)
        val inner = grid.erode(outer, far - near)
        val band = mask { outer[it] && !inner[it] }
        if (band.count { it } < 60) return null
        val plate = surface(colours, band)
        if (plate.share < need) return null

        val distance = FloatArray(grid.size) {
            val dl = .8f * (colours.l[it] - plate.colours.l[it])
            val da = colours.a[it] - plate.colours.a[it]
            val db = colours.b[it] - plate.colours.b[it]
            sqrt(dl * dl + da * da + db * db)
        }
        val least = max(9f, 3f * plate.spread)
        val clear = pick(distance) { area[it] && distance[it] > least + 4f }
        if (clear.size < .01f * area.count { it }) return Found(FloatArray(grid.size), FloatArray(grid.size), 0f)
        val reach = percentile(clear, .8f)

        // Shadow or shine: what is faint and on the other side of the plate than the mark, be it lighter or darker.
        val isLighter = mask { colours.l[it] > plate.colours.l[it] }
        val strong = mask { area[it] && distance[it] > .6f * reach }
        val lighter = count { strong[it] && isLighter[it] } / max(1, strong.count { it }).toFloat()
        if (strong.any { it } && (lighter > .8f || lighter < .2f)) {
            for (i in distance.indices) if (isLighter[i] != (lighter > .8f) && distance[i] < .55f * reach) distance[i] = 0f
        }
        val most = max(least + 8f, .42f * reach)
        return Found(
            alpha = FloatArray(grid.size) { if (area[it]) smoothStep(least, most, distance[it]) else 0f },
            strength = FloatArray(grid.size) { if (area[it]) distance[it] / max(reach, 1f) else 0f },
            reach = reach
        )
    }

    /** The colours of a plate where it is covered, too. [share] of the band fits them, and is off by [spread]. */
    private class Surface(val colours: LabColours, val share: Float, val spread: Float)

    /** Fits a surface through the colours of [band], again and again without what does not lie on it. */
    private fun surface(colours: LabColours, band: BooleanArray): Surface {
        val at = IntArray(band.count { it })
        var next = 0
        for (i in band.indices) if (band[i]) at[next++] = i
        val planes = arrayOf(colours.l, colours.a, colours.b)
        val middle = FloatArray(3) { p -> percentile(FloatArray(at.size) { planes[p][at[it]] }, .5f) }
        var off = FloatArray(at.size) { colours.distance(at[it], middle[0], middle[1], middle[2]) }
        val start = max(18f, percentile(off, .6f))
        var isKept = BooleanArray(at.size) { off[it] < start }
        var best: Array<DoubleArray>? = null
        for (round in 0 until ROUNDS) {
            val kept = isKept.count { it }
            if (kept < 30) break
            val fit = leastSquares(planes, at, isKept, kept) ?: break
            best = fit
            off = FloatArray(at.size) { k -> colours.distance(at[k], level(fit[0], at[k]), level(fit[1], at[k]), level(fit[2], at[k])) }
            val limit = max(9f, 12f - round)
            isKept = BooleanArray(at.size) { off[it] < limit }
        }
        val fit = best ?: return Surface(
            LabColours(FloatArray(grid.size) { middle[0] }, FloatArray(grid.size) { middle[1] }, FloatArray(grid.size) { middle[2] }), 0f, 99f
        )
        val close = pick(off) { off[it] < 12f }
        return Surface(
            LabColours(
                FloatArray(grid.size) { level(fit[0], it) }, FloatArray(grid.size) { level(fit[1], it) }, FloatArray(grid.size) { level(fit[2], it) }
            ),
            share = close.size / off.size.toFloat(),
            spread = if (close.isEmpty()) 99f else sqrt(mean(FloatArray(close.size) { close[it] * close[it] }))
        )
    }

    private fun level(fit: DoubleArray, i: Int): Float {
        var sum = 0.0
        for (t in 0 until TERMS) sum += fit[t] * terms[i * TERMS + t]
        return sum.toFloat()
    }

    /** Least squares, for all [planes] at once. Bends cost something, as the band says little about the middle. */
    private fun leastSquares(planes: Array<FloatArray>, at: IntArray, isKept: BooleanArray, kept: Int): Array<DoubleArray>? {
        val columns = TERMS + planes.size
        val rows = Array(TERMS) { DoubleArray(columns) }
        for (k in at.indices) {
            if (!isKept[k]) continue
            val i = at[k]
            for (r in 0 until TERMS) {
                val term = terms[i * TERMS + r].toDouble()
                for (c in 0 until TERMS) rows[r][c] += term * terms[i * TERMS + c]
                for (p in planes.indices) rows[r][TERMS + p] += term * planes[p][i]
            }
        }
        for (t in 1 until TERMS) rows[t][t] += (if (t < 3) .02 else .2) * kept
        for (step in 0 until TERMS) {
            val pivot = (step until TERMS).maxBy { abs(rows[it][step]) }
            if (abs(rows[pivot][step]) < 1e-9) return null
            val swapped = rows[step]
            rows[step] = rows[pivot]
            rows[pivot] = swapped
            for (r in 0 until TERMS) {
                if (r == step) continue
                val times = rows[r][step] / rows[step][step]
                if (times != 0.0) for (c in step until columns) rows[r][c] -= times * rows[step][c]
            }
        }
        return Array(planes.size) { p -> DoubleArray(TERMS) { rows[it][TERMS + p] / rows[it][it] } }
    }

    /** A white mark, or else a black one, on a plate of colours that change too much to follow them. */
    private fun blackOrWhite(colours: LabColours, area: BooleanArray): FloatArray? {
        val inside = grid.erode(area, 9)
        val band = mask { area[it] && !inside[it] }
        val bandSize = band.count { it }
        val areaSize = area.count { it }
        if (bandSize == 0) return null
        for (light in floatArrayOf(100f, 0f)) {
            val alpha = FloatArray(grid.size) { if (area[it]) 1f - smoothStep(16f, 34f, colours.distance(it, light, 0f, 0f)) else 0f }
            val ink = count { alpha[it] > .5f }
            if (count { band[it] && alpha[it] > .5f } < .12f * bandSize && ink > .05f * areaSize && ink < .62f * areaSize) return alpha
        }
        return null
    }

    // ---- What does not belong to a mark. These change the alpha they are given. ----

    /** Specks go, but not the dots of an i, which are close to something bigger. */
    private fun clean(alpha: FloatArray, least: Float = .004f): FloatArray {
        val parts = grid.parts(mask { alpha[it] > .35f })
        val near = grid.dilate(mask { parts.sizes[parts.of[it]] >= least * grid.size && parts.of[it] != 0 }, 4)
        val isNear = BooleanArray(parts.count + 1)
        for (i in alpha.indices) if (near[i]) isNear[parts.of[i]] = true
        var small = 0
        for (number in 1..parts.count) if (parts.sizes[number] < least * grid.size) small += parts.sizes[number]
        // Drawn with nothing but dots.
        if (small > .3f * parts.sizes.sum() && small > .03f * grid.size) return alpha
        val specks = mask {
            val part = parts.of[it]
            part != 0 && parts.sizes[part] < (if (isNear[part]) min(least, DOT) else least) * grid.size
        }
        if (specks.any { it }) {
            val around = grid.dilate(specks)
            for (i in alpha.indices) if (around[i]) alpha[i] = 0f
        }
        return alpha
    }

    /** Takes out hills, streets, banners and the like: they reach the edge of the plate and are not the biggest part. */
    private fun withoutScenery(alpha: FloatArray, area: BooleanArray, colours: LabColours, strength: FloatArray?): FloatArray {
        val parts = grid.parts(mask { alpha[it] > .2f })
        if (parts.count == 0) return alpha
        val sums = FloatArray(parts.count + 1)
        for (i in alpha.indices) sums[parts.of[i]] += alpha[i]
        val main = (1..parts.count).maxBy { sums[it] }
        val inside = grid.erode(area, 3)
        val touching = IntArray(parts.count + 1)
        for (i in alpha.indices) if (area[i] && !inside[i]) touching[parts.of[i]]++
        val isScenery = BooleanArray(parts.count + 1) { it != 0 && it != main && touching[it] > 30 && !belongs(parts, it, main, colours) }
        val scenery = grid.dilate(mask { isScenery[parts.of[it]] })
        for (i in alpha.indices) if (scenery[i]) alpha[i] = 0f
        if (strength == null) return alpha

        // The same where it hangs together with the mark, but is fainter.
        val faint = mask { alpha[it] > .12f && strength[it] < .62f }
        val patches = grid.parts(grid.erode(faint))
        val outer = grid.erode(area)
        val inner = grid.erode(outer, 3)
        val reaching = IntArray(patches.count + 1)
        for (i in alpha.indices) if (outer[i] && !inner[i]) reaching[patches.of[i]]++
        val gone = grid.dilate(mask { val p = patches.of[it]; p != 0 && patches.sizes[p] > .015f * grid.size && reaching[p] > 3 }, 2)
        for (i in alpha.indices) if (gone[i] && faint[i]) alpha[i] = 0f
        return alpha
    }

    /** Whether [part] is more of the same as [main]: the body below a head. */
    private fun belongs(parts: GlyphParts, part: Int, main: Int, colours: LabColours): Boolean {
        val own = mask { parts.of[it] == part }
        val box = grid.bounds(own) ?: return false
        if (box.width > .7f * N || box.height > .5f * N) return false
        val around = grid.dilate(own, 7)
        if ((0 until grid.size).none { around[it] && parts.of[it] == main }) return false
        fun middle(values: FloatArray, number: Int) = percentile(pick(values) { parts.of[it] == number }, .5f)
        val dl = middle(colours.l, part) - middle(colours.l, main)
        val da = middle(colours.a, part) - middle(colours.a, main)
        val db = middle(colours.b, part) - middle(colours.b, main)
        return dl * dl + da * da + db * db < 14f * 14f
    }

    /** Takes out small print and bars above or below a mark, which nobody could read at this size. */
    private fun withoutPrint(alpha: FloatArray): FloatArray {
        val hasInk = BooleanArray(N) { y -> (0 until N).any { alpha[y * N + it] > INK } }
        val rows = ArrayList<IntRange>()
        var y = 0
        while (y < N) {
            if (!hasInk[y]) {
                y++
                continue
            }
            val from = y
            while (y < N && hasInk[y]) y++
            rows.add(from until y)
        }
        if (rows.size < 2) return alpha
        fun height(row: IntRange) = row.last - row.first + 1
        val sums = rows.map { row -> var sum = 0f; for (i in row.first * N until (row.last + 1) * N) sum += alpha[i]; sum }
        val main = sums.indices.maxBy { sums[it] }
        for ((number, row) in rows.withIndex()) {
            val high = height(row)
            if (number == main || high >= .5f * height(rows[main]) || sums[number] >= .3f * sums[main] || high >= .2f * N) continue
            val ink = mask { it / N in row && alpha[it] > INK }
            val wide = (grid.bounds(ink)?.width ?: continue) - 1
            if (grid.parts(ink).count >= 4 || wide > 4.5f * high) for (i in row.first * N until (row.last + 1) * N) alpha[i] = 0f
        }
        return alpha
    }

    // ---- What makes one colour enough ----

    /** Either the mark or, where that would lose too much of it, a print of the picture. [within] is what a disc shows. */
    private fun finish(start: FloatArray, sheet: GlyphSheet, within: FloatArray? = null): FloatArray? {
        val contrast = grid.contrast(sheet.colours)
        var figure = start.copyOf()
        var print: FloatArray? = null
        if (within != null) {
            print = print(within.copyOf(), sheet)
            if (print != null) figure = within
        }
        if (print == null) print = print(start.copyOf(), sheet)
        val mark = markOf(start.copyOf(), sheet, contrast, SEAM)
        val whole = grid.dilate(grid.filled(mask { figure[it] > INK }), 2)
        val likePrint = print?.let { likeness(it, whole, contrast) } ?: 0f
        var best = if (print != null && (mark == null || isBetter(print, likePrint, mark, whole, contrast))) print else mark
        if (best == null) return null
        val likeMark = mark?.let { likeness(it, whole, contrast) } ?: 0f
        var like = if (best === print) max(likePrint, likeMark) + .06f else likeMark
        // Finer seams, if too much is lost without them.
        for (limit in floatArrayOf(22f, 14f)) {
            if (mark == null || like >= .66f) break
            val finer = markOf(start.copyOf(), sheet, contrast, limit) ?: continue
            val now = likeness(finer, whole, contrast)
            if (now > like + .1f) {
                best = finer
                like = now
            }
        }
        return firstOfTwo(best!!)
    }

    private fun isBetter(print: FloatArray, likePrint: Float, mark: FloatArray, whole: BooleanArray, contrast: FloatArray): Boolean {
        val likeMark = likeness(mark, whole, contrast)
        return when {
            // A light sign says the same as a dark one, and better in full than with a line around it.
            sameTones(mark, print, whole) < -.85f -> false
            likeMark < .85f && spots(print, whole, 7).size >= 2 -> likePrint > likeMark - .12f
            hasEyes(spots(print, whole, 10)) -> likePrint > likeMark - .16f
            likeMark < .66f -> likePrint > likeMark - .13f
            likeMark < .76f -> likePrint >= likeMark
            else -> likePrint > likeMark + .1f
        }
    }

    /** The small dark spots in the light parts of a figure, [far] from its outline, and how big they are. */
    private fun spots(print: FloatArray, whole: BooleanArray, far: Int): List<Pair<GlyphBox, Int>> {
        val inside = grid.erode(whole, far)
        val parts = grid.parts(mask { print[it] > .5f })
        val isIn = BooleanArray(parts.count + 1) { true }
        for (i in inside.indices) if (!inside[i]) isIn[parts.of[i]] = false
        return (1..parts.count).filter { isIn[it] && parts.sizes[it] < .03f * grid.size }
            .mapNotNull { number -> grid.bounds(mask { parts.of[it] == number })?.let { it to parts.sizes[number] } }
    }

    /** Whether two of [spots] are about the same size and next to each other. */
    private fun hasEyes(spots: List<Pair<GlyphBox, Int>>): Boolean {
        fun x(box: GlyphBox) = box.left + box.width / 2f
        fun y(box: GlyphBox) = box.top + box.height / 2f
        for ((one, size) in spots) for ((other, otherSize) in spots) {
            val across = x(other) - x(one)
            if (across < .13f * N || across > .45f * N || abs(y(other) - y(one)) > .3f * across) continue
            if (size !in otherSize / 2..otherSize * 2) continue
            // In a word there are letters in between.
            if (spots.none { (box, _) -> box !== one && box !== other && x(box) in x(one)..x(other) && abs(y(box) - y(one)) < one.height / 2f }) return true
        }
        return false
    }

    /** From -1 to 1: whether [mark] has its ink where [print] does, or, like a negative, everywhere else. */
    private fun sameTones(mark: FloatArray, print: FloatArray, whole: BooleanArray): Float {
        val inside = grid.erode(whole, 6)
        val counts = IntArray(4)
        for (i in inside.indices) if (inside[i]) counts[(if (mark[i] > .5f) 2 else 0) + (if (print[i] > .5f) 1 else 0)]++
        val (none, onlyPrint, onlyMark, both) = counts.map { it.toDouble() }
        val all = (both + onlyMark) * (both + onlyPrint) * (none + onlyMark) * (none + onlyPrint)
        return if (all == 0.0) 0f else ((both * none - onlyMark * onlyPrint) / sqrt(all)).toFloat()
    }

    /** How much of the outlines in [whole] can be found in a glyph, less what is lost of it when it gets small. */
    private fun likeness(glyph: FloatArray, whole: BooleanArray, contrast: FloatArray): Float {
        val ink = mask { glyph[it] > .5f }
        val inner = grid.erode(ink)
        val near = grid.dilate(mask { ink[it] && !inner[it] }, 2)
        var all = 0f
        var found = 0f
        for (i in near.indices) {
            if (!whole[i] || contrast[i] < 16f) continue
            val weight = min(contrast[i], 60f)
            all += weight
            if (near[i]) found += weight
        }
        val small = grid.smooth(glyph, 1.6f)
        val both = count { small[it] && ink[it] }
        val either = count { small[it] || ink[it] }
        return if (all == 0f) 0f else found / all * both / max(1, either)
    }

    /**
     * Like a woodcut: what is dark in a figure becomes ink and what is light stays free, with a line around it all. For
     * faces and the like, which are more than a sign in one colour.
     */
    private fun print(start: FloatArray, sheet: GlyphSheet): FloatArray? {
        val alpha = clean(start)
        val whole = grid.filled(mask { alpha[it] > INK })
        if (share(whole) < .1f || isBusy(alpha)) return null
        val inside = grid.erode(whole, 2)
        val light = pick(sheet.colours.l) { inside[it] }
        if (light.size < 200) return null
        val (limit, low, high) = tones(light)
        val deep = grid.erode(whole, 5)
        val part = count { deep[it] && sheet.colours.l[it] < limit } / max(1, deep.count { it }).toFloat()
        if (high - low < 24f || part < .1f || part > .9f) return null
        val soft = (high - low) * .2f
        val core = grid.erode(whole, 3)
        val out = FloatArray(grid.size) {
            if (!whole[it]) 0f else if (!core[it]) 1f else 1f - smoothStep(limit - soft, limit + soft, sheet.colours.l[it])
        }
        // What is too small to be seen, on either side.
        for (isInk in booleanArrayOf(true, false)) {
            val parts = grid.parts(mask { out[it] > .5f == isInk })
            for (i in out.indices) if (parts.of[i] != 0 && parts.sizes[parts.of[i]] < .0025f * grid.size) out[i] = if (isInk) 0f else 1f
        }
        val made = withoutCrumbs(withoutBanner(withTrueEdges(out, sheet)))
        return if (isBlob(grid, mask { made[it] > .5f })) null else made
    }

    /** Where [light] falls into two parts best (Otsu), and the middle of each. */
    private fun tones(light: FloatArray): FloatArray {
        val sorted = light.sortedArray()
        val total = sorted.sum()
        var sum = 0f
        var best = -1f
        val out = FloatArray(3)
        for (i in 0 until sorted.size - 1) {
            sum += sorted[i]
            if (sorted[i + 1] - sorted[i] < 1e-4f) continue
            val n = i + 1
            val low = sum / n
            val high = (total - sum) / (sorted.size - n)
            val apart = n.toFloat() * (sorted.size - n) * (high - low) * (high - low)
            if (apart > best) {
                best = apart
                out[0] = (sorted[i] + sorted[i + 1]) / 2f
                out[1] = low
                out[2] = high
            }
        }
        return out
    }

    private fun markOf(start: FloatArray, sheet: GlyphSheet, contrast: FloatArray, seam: Float): FloatArray? {
        val colours = sheet.colours
        var alpha = clean(start)
        if (count { alpha[it] > INK } < .02f * grid.size) return null
        val core = grid.erode(mask { alpha[it] > .15f }, 3)
        // A mark that is half transparent all over.
        if (count { core[it] && alpha[it] > .2f && alpha[it] < .8f } > .45f * max(1, core.count { it })) {
            for (i in alpha.indices) alpha[i] = if (alpha[i] > .5f) 1f else 0f
        }
        cutSigns(alpha, colours, contrast)
        alpha = clean(withSeams(alpha, contrast, seam), .002f)
        for (i in alpha.indices) alpha[i] = smoothStep(.12f, .78f, alpha[i])
        alpha = calm(withoutCrumbs(withoutBanner(withTrueEdges(alpha, sheet))))
        val ink = mask { alpha[it] > .5f }
        return if (ink.count { it } < .02f * grid.size || isBlob(grid, ink)) null else alpha
    }

    /**
     * Everything so far says whether a pixel is ink, which would give jagged edges. How much of one is comes out of its
     * colour, between that of the ink and that of the ground next to it.
     */
    private fun withTrueEdges(alpha: FloatArray, sheet: GlyphSheet): FloatArray {
        val planes = arrayOf(
            FloatArray(grid.size) { sheet.colours.l[it] * sheet.alpha[it] }, FloatArray(grid.size) { sheet.colours.a[it] * sheet.alpha[it] },
            FloatArray(grid.size) { sheet.colours.b[it] * sheet.alpha[it] }, FloatArray(grid.size) { 100f * sheet.alpha[it] }
        )
        val ink = mask { alpha[it] > .5f }
        val ground = mask { !ink[it] }
        val deepInk = grid.erode(ink)
        // Unlike erode, this keeps the pixels along the sides.
        val nearInk = grid.dilate(ink)
        val nearGround = grid.dilate(ground)
        val out = alpha.copyOf()
        val inkColour = FloatArray(planes.size)
        val groundColour = FloatArray(planes.size)
        for (i in 0 until grid.size) {
            if (!nearInk[i] || !nearGround[i]) continue
            if (!around(i, planes, inkColour) { deepInk[it] } || !around(i, planes, groundColour) { !nearInk[it] }) continue
            var along = 0f
            var whole = 0f
            for (p in planes.indices) {
                val step = inkColour[p] - groundColour[p]
                along += (planes[p][i] - groundColour[p]) * step
                whole += step * step
            }
            if (whole > 12f * 12f) out[i] = (along / whole).coerceIn(0f, 1f)
        }
        return out
    }

    /** Puts the mean of those pixels around [i] that pass [test] into [into]. */
    private inline fun around(i: Int, planes: Array<FloatArray>, into: FloatArray, test: (Int) -> Boolean): Boolean {
        into.fill(0f)
        var count = 0
        for (y in max(0, i / N - 2)..min(N - 1, i / N + 2)) for (x in max(0, i % N - 2)..min(N - 1, i % N + 2)) {
            val near = y * N + x
            if (!test(near)) continue
            count++
            for (p in planes.indices) into[p] += planes[p][near]
        }
        if (count == 0) return false
        for (p in into.indices) into[p] /= count
        return true
    }

    /** Takes out a banner from side to side, if there is a mark besides it. */
    private fun withoutBanner(alpha: FloatArray): FloatArray {
        val parts = grid.parts(mask { alpha[it] > INK })
        for (number in 1..parts.count) {
            val box = grid.bounds(mask { parts.of[it] == number }) ?: continue
            val rows = box.top until box.top + box.height
            if (box.width < .9f * N || box.height > .5f * N || rows.first > 2 && rows.last < N - 3) continue
            val rest = FloatArray(grid.size) { if (it / N in rows.first - 1..rows.last + 1) 0f else alpha[it] }
            if (count { rest[it] > INK } > .035f * grid.size) return rest
        }
        return alpha
    }

    /** Takes out what is left of something that was not found as a whole: small, and away from everything else. */
    private fun withoutCrumbs(alpha: FloatArray): FloatArray {
        val parts = grid.parts(mask { alpha[it] > INK })
        val all = parts.sizes.sum()
        if (parts.sizes.max() < .6f * all) return alpha
        for (number in 1..parts.count) {
            if (parts.sizes[number] > .025f * all) continue
            val around = grid.dilate(mask { parts.of[it] == number }, 6)
            if ((0 until grid.size).any { around[it] && parts.of[it] != 0 && parts.of[it] != number }) continue
            val gone = grid.dilate(mask { parts.of[it] == number }, 2)
            for (i in alpha.indices) if (gone[i]) alpha[i] = 0f
        }
        return alpha
    }

    private fun isBusy(alpha: FloatArray): Boolean {
        val holes = grid.parts(mask { alpha[it] <= .5f })
        return (1..holes.count).count { holes.sizes[it] < .012f * grid.size } >= BUSY
    }

    /** Fills the gaps of a mark that has so many holes that none of them could be made out. */
    private fun calm(alpha: FloatArray): FloatArray {
        if (!isBusy(alpha)) return alpha
        val ink = mask { alpha[it] > .5f && it % N in 1 until N - 1 && it / N in 1 until N - 1 }
        val closed = grid.erode(grid.dilate(ink, 3), 3)
        val whole = grid.filled(mask { alpha[it] > .5f || closed[it] })
        return FloatArray(grid.size) { if (whole[it]) 1f else alpha[it] }
    }

    /** The first of two signs next to each other, as both would be too small to read. */
    private fun firstOfTwo(alpha: FloatArray): FloatArray {
        val ink = mask { alpha[it] > INK }
        val box = grid.bounds(ink) ?: return alpha
        val high = box.height
        if (box.width < 1.6f * high || box.width > 2.6f * high) return alpha
        // More than one line.
        if ((box.top until box.top + high).any { y -> (0 until N).none { ink[y * N + it] } }) return alpha
        val isEmpty = BooleanArray(box.width) { x -> (0 until high).none { ink[(box.top + it) * N + box.left + x] } }
        var from = 0
        var to = 0
        var widest = 0
        var x = 0
        while (x < box.width) {
            var end = x
            while (end < box.width && isEmpty[end]) end++
            if (end - x > to - from && abs((x + end) / 2f - box.width / 2f) < .12f * box.width) {
                widest = max(widest, to - from)
                from = x
                to = end
            } else {
                widest = max(widest, end - x)
            }
            x = end + 1
        }
        // Between the letters of a word, all gaps are alike.
        if (to - from <= widest || to - from < .05f * high) return alpha
        val second = box.width - to
        if (from !in (.72f * high).toInt()..(1.35f * high).toInt() || second !in (.72f * high).toInt()..(1.35f * high).toInt()) return alpha
        // The same twice is one word.
        var same = 0
        var either = 0
        for (y in box.top until box.top + high) for (column in 0 until min(from, second)) {
            val a = ink[y * N + box.left + column]
            val b = ink[y * N + box.left + to + column]
            if (a && b) same++
            if (a || b) either++
        }
        if (same > .55f * either) return alpha
        return FloatArray(grid.size) { if (it % N < box.left + from) alpha[it] else 0f }
    }

    /** Cuts out of a disc or a bubble what is drawn on it. */
    private fun cutSigns(alpha: FloatArray, colours: LabColours, contrast: FloatArray) {
        val parts = grid.parts(mask { alpha[it] > INK })
        for (number in 1..parts.count) {
            if (parts.sizes[number] < .08f * grid.size) continue
            val part = mask { parts.of[it] == number }
            val found = markOn(colours, grid.erode(part), 1, 6, .55f) ?: continue
            if (found.reach < 24f) continue
            val inside = grid.erode(grid.filled(part), 4)
            val signs = grid.parts(mask { found.alpha[it] > .3f })
            val cut = FloatArray(grid.size)
            for (n in 1..signs.count) {
                val size = signs.sizes[n]
                if (size < DOT * grid.size || size >= .6f * parts.sizes[number]) continue
                val sign = mask { signs.of[it] == n }
                // Something small has to be a line, like a smile.
                if (size < .004f * grid.size && (grid.bounds(sign)?.longSide ?: 0) < 9) continue
                // What reaches the edge gets a seam later. Cut out, it would open the mark: the belly below a scarf.
                if (count { sign[it] && !inside[it] } >= .03f * size) continue
                val within = grid.erode(sign)
                // A glow has no outline.
                if (percentile(pick(contrast) { sign[it] && !within[it] }, .5f) < 22f) continue
                val back = drawnAgain(colours, sign)
                val around = grid.dilate(sign)
                // Thin lines are paler than they were drawn.
                val most = percentile(pick(found.alpha) { sign[it] }, .6f).coerceIn(.5f, 1f)
                for (i in cut.indices) if (around[i]) cut[i] = max(cut[i], min(1f, found.alpha[i] / most) * (1f - (back?.get(i) ?: 0f)))
            }
            if (cut.any { it > INK }) for (i in alpha.indices) if (part[i]) alpha[i] *= 1f - cut[i]
        }
    }

    /** What is drawn on a [sign] that gets cut out, and has to stay for that: the pupil of an eye. */
    private fun drawnAgain(colours: LabColours, sign: BooleanArray): FloatArray? {
        val deep = grid.erode(sign, 3)
        if (deep.count { it } <= 40) return null
        val l = percentile(pick(colours.l) { deep[it] }, .5f)
        val a = percentile(pick(colours.a) { deep[it] }, .5f)
        val b = percentile(pick(colours.b) { deep[it] }, .5f)
        val within = grid.erode(sign, 2)
        return FloatArray(grid.size) { if (within[it]) smoothStep(34f, 48f, colours.distance(it, l, a, b)) else 0f }
    }

    /**
     * Parts a mark where two of its colours meet, as someone who draws it in one colour would. One that would be nothing
     * but an outline is also parted along the folds and shades within it, such as those of an envelope.
     */
    private fun withSeams(alpha: FloatArray, contrast: FloatArray, seam: Float): FloatArray {
        val solid = mask { alpha[it] > .6f }
        // Around what is cut out already, the colour changes anyway.
        val whole = grid.filled(solid)
        val nearHoles = grid.dilate(mask { whole[it] && !solid[it] }, 5)
        val edge = grid.erode(solid, 3)
        val inside = mask { edge[it] && !nearHoles[it] }
        if (inside.count { it } < 80) return alpha
        val deep = grid.erode(inside, 3)
        val isPlain = grid.parts(solid).count == 1 && grid.filled(solid).count { it } - solid.count { it } < .01f * grid.size
        for (limit in if (isPlain) floatArrayOf(seam, 22f, 14f, 9f, 6.5f) else floatArrayOf(seam)) {
            // Only the middle of where the colour changes. One that slowly turns into another has none.
            val middle = grid.ridges(mask { inside[it] && contrast[it] > limit }, SEAM_WIDTH)
            val lines = grid.discs(middle) { 1f }
            // Something drawn on the mark lies deep in it. All others have to part it when they are cut through to the
            // outline, and may not run along that, which a fringe or a shine does.
            val cut = grid.dilate(lines, 4)
            val pieces = grid.parts(mask { solid[it] && !cut[it] })
            val parts = grid.parts(lines)
            val long = BooleanArray(grid.size)
            for (number in 1..parts.count) {
                if (parts.sizes[number] < 45) continue
                val line = mask { parts.of[it] == number }
                val within = count { line[it] && deep[it] } / parts.sizes[number].toFloat()
                if (within < .3f) continue
                if (within > .85f && limit > 30f) {
                    for (i in line.indices) if (line[i]) long[i] = true
                    continue
                }
                val around = grid.dilate(line, 6)
                val beside = HashSet<Int>()
                for (i in around.indices) if (around[i] && pieces.sizes[pieces.of[i]] > .006f * grid.size && pieces.of[i] != 0) beside.add(pieces.of[i])
                if (beside.size > 1) for (i in line.indices) if (line[i]) long[i] = true
            }
            if (long.none { it }) continue
            val parted = FloatArray(grid.size) { if (long[it]) 0f else alpha[it] }
            // Not if only thin lines would be left.
            if (thickness(parted) >= if (isPlain) min(8f, .62f * thickness(alpha)) else .62f * thickness(alpha)) return parted
        }
        return alpha
    }

    private fun thickness(alpha: FloatArray): Float {
        val ink = mask { alpha[it] > INK }
        val within = grid.erode(ink)
        return 2f * ink.count { it } / max(1, count { ink[it] && !within[it] })
    }

    /** Whether nothing but a disc, a square or something in between is left. */
    private fun isBlob(grid: GlyphGrid, mask: BooleanArray): Boolean {
        val box = grid.bounds(mask) ?: return true
        if (box.shortSide < .8f * box.longSide) return false
        fun has(x: Int, y: Int) = x in 0 until box.width && y in 0 until box.height && mask[(box.top + y) * grid.width + box.left + x]
        for (power in intArrayOf(2, 3, 4, 8)) {
            var both = 0
            var either = 0
            for (y in 0 until box.height) for (x in 0 until box.width) {
                val across = abs((x + .5f) / box.width * 2f - 1f).pow(power)
                val down = abs((y + .5f) / box.height * 2f - 1f).pow(power)
                val isInShape = across + down <= 1f
                val isInMask = has(x, y)
                if (isInShape && isInMask) both++
                if (isInShape || isInMask) either++
            }
            if (both > .955f * either) return true
        }
        return false
    }

    // ---- Drawing. All of these give the alpha of a picture that is size pixels wide and high. ----

    fun draw(mark: FloatArray, size: Int): FloatArray {
        val ink = mask { mark[it] > INK }
        val box = grid.bounds(ink) ?: return FloatArray(size * size)
        var sum = 0f
        for (i in ink.indices) if (ink[i]) sum += mark[i]
        return cast(mark, N, N, box, size, markSide(sum / (box.width * box.height), box), true)
    }

    /** What somebody drew for this very place, [DRAWN_HIGH] dp high with the room around it, as it is and with sharp edges. */
    fun drawn(picture: GlyphPicture, size: Int): FloatArray? {
        val alpha = picture.alpha()
        val all = GlyphGrid(picture.width, picture.height)
        val box = all.bounds(BooleanArray(all.size) { alpha[it] > .1f }) ?: return null
        val side = min(BOX, box.longSide * DRAWN_HIGH / picture.height)
        // Tones that are meant to be there would get lost.
        val inside = all.erode(BooleanArray(all.size) { alpha[it] > .1f })
        val tones = pick(alpha) { inside[it] }.count { it < .8f }
        if (tones > .1f * inside.count { it }) return place(alpha, picture.width, picture.height, box, size, side * size / BOX)
        return cast(alpha, picture.width, picture.height, box, size, side, false)
    }

    /** The part [box] of [alpha] as a shape whose longer side is [longSide] dp, [isThin] if its lines may need to be thicker. */
    private fun cast(alpha: FloatArray, width: Int, height: Int, box: GlyphBox, size: Int, longSide: Float, isThin: Boolean): FloatArray {
        val fine = (SHEET / size.toFloat()).roundToInt().coerceIn(1, 8)
        val unit = size * fine / BOX
        val scale = longSide * unit / box.longSide
        val wide = (box.width * scale).roundToInt().coerceAtLeast(1)
        val high = (box.height * scale).roundToInt().coerceAtLeast(1)
        val drawn = resample(width, height, box, wide, high, GlyphFilter.CUBIC) { alpha[it] }

        // Room for lines that get thicker, and for moving the mark by a part of a pixel.
        val side = (size + 2) * fine
        val left = (side - wide) / 2
        val top = (side - high) / 2
        val sheet = GlyphGrid(side)
        val rough = FloatArray(sheet.size)
        for (y in 0 until high) for (x in 0 until wide) rough[(top + y) * side + left + x] = drawn[y * wide + x]
        if (!isThin) return sharpest(BooleanArray(sheet.size) { rough[it] > .5f }, side, size, fine)
        val soft = SOFT * unit
        val shape = legible(sheet.smooth(rough, soft), sheet, unit)
        return sharpest(sheet.smooth(FloatArray(sheet.size) { if (shape[it]) 1f else 0f }, soft), side, size, fine)
    }

    /** [shape] with thin lines made thicker and thin gaps wider, neither at the cost of the other. */
    private fun legible(shape: BooleanArray, sheet: GlyphGrid, unit: Float): BooleanArray {
        val lines = sheet.ridges(shape, LINE / 2f * unit)
        val gaps = sheet.ridges(BooleanArray(shape.size) { !shape[it] }, WIDE_GAP / 2f * unit)
        val thicker = sheet.discs(lines) { min(LINE / 2f * unit, it + GROWTH * unit) }
        val open = sheet.discs(gaps) { max(GAP / 2f * unit, .85f * it) }
        val core = sheet.discs(lines) { min(CORE / 2f * unit, it) }
        return BooleanArray(shape.size) { (shape[it] || thicker[it]) && (!open[it] || core[it]) }
    }

    /** Brings [shape] to its size, moved by less than a pixel so that most of its edges fall between two pixels. */
    private fun sharpest(shape: BooleanArray, side: Int, size: Int, fine: Int): FloatArray {
        var best = FloatArray(size * size)
        var most = -1f
        val start = (side - size * fine) / 2
        for (down in 0 until fine) for (across in 0 until fine) {
            val out = FloatArray(size * size)
            var sharpness = 0f
            for (y in 0 until size) for (x in 0 until size) {
                var hits = 0
                val first = (start + down - fine / 2 + y * fine) * side + start + across - fine / 2 + x * fine
                for (row in 0 until fine) for (column in 0 until fine) if (shape[first + row * side + column]) hits++
                val cover = hits / (fine * fine).toFloat()
                out[y * size + x] = cover
                sharpness += cover * cover
            }
            if (sharpness > most) {
                most = sharpness
                best = out
            }
        }
        return best
    }

    /** How long a mark is on its longer side, in dp: full and round ones look bigger than open ones. */
    private fun markSide(fill: Float, box: GlyphBox): Float {
        val side = when {
            fill < .45f -> 12.6f
            fill < .62f -> 12.3f
            fill < .78f -> 11.9f
            else -> 11.2f
        }
        return if (box.longSide < 1.15f * box.shortSide) side - .3f else side
    }

    /** A letter or the like, cut out of the plate. */
    fun cutOut(sign: GlyphPicture, size: Int): FloatArray? {
        val alpha = sign.alpha()
        val box = GlyphGrid(sign.width, sign.height).bounds(BooleanArray(alpha.size) { alpha[it] > INK }) ?: return null
        return cutOut(alpha, sign.width, sign.height, box, size, 8.6f * size / BOX)
    }

    /** What stands for an app by the name of [name], if there is anything in it that can be read. */
    fun letterOf(name: String): String? {
        var at = 0
        while (at < name.length) {
            val code = name.codePointAt(at)
            if (Character.isLetterOrDigit(code)) return String(Character.toChars(code)).uppercase()
            at += Character.charCount(code)
        }
        return null
    }

    /** A speech bubble, for want of anything better. */
    fun bubble(size: Int): FloatArray = covered(size) { px, py ->
        val x = px / size * 2f - 1f
        val y = py / size * 2f - 1f
        val isBody = abs(x / .95f).pow(2.5f) + abs((y + .12f) / .78f).pow(2.5f) <= 1f
        // The tail, below on the left.
        isBody || y >= .3f && y <= .95f && x >= -.72f && x <= -.1f - (y - .3f) * .9f
    }

    /** White, as the system tints it. */
    fun white(alpha: FloatArray): IntArray = IntArray(alpha.size) { ((alpha[it] * 255f).roundToInt().coerceIn(0, 255) shl 24) or 0xFFFFFF }

    /** Full shapes look bigger than open ones of the same size. */
    private fun freeSide(fill: Float): Float = when {
        fill < .6f -> 13f
        fill < .8f -> 12.4f
        else -> 11.8f
    }

    private fun place(alpha: FloatArray, width: Int, height: Int, box: GlyphBox, size: Int, side: Float): FloatArray {
        val scale = min(side.roundToInt(), size) / box.longSide.toFloat()
        val outWidth = (box.width * scale).roundToInt().coerceIn(1, size)
        val outHeight = (box.height * scale).roundToInt().coerceIn(1, size)
        val filter = if (scale < 1f) GlyphFilter.LANCZOS else GlyphFilter.CUBIC
        val drawn = resample(width, height, box, outWidth, outHeight, filter) { alpha[it] }
        val left = (size - outWidth) / 2
        val top = (size - outHeight) / 2
        val out = FloatArray(size * size)
        for (y in 0 until outHeight) for (x in 0 until outWidth) {
            out[(top + y) * size + left + x] = drawn[y * outWidth + x].coerceIn(0f, 1f)
        }
        return out
    }

    private fun cutOut(alpha: FloatArray, width: Int, height: Int, box: GlyphBox, size: Int, side: Float): FloatArray {
        // Whole pixels, so that its edges are sharp.
        val plate = (PLATE * size / BOX).roundToInt()
        val corner = PLATE_CORNER * size / BOX
        val full = covered(plate) { x, y ->
            val dx = max(0f, max(corner - x, x - (plate - corner)))
            val dy = max(0f, max(corner - y, y - (plate - corner)))
            dx * dx + dy * dy <= corner * corner
        }
        val sign = place(alpha, width, height, box, plate, side)
        val start = (size - plate) / 2
        val out = FloatArray(size * size)
        for (y in 0 until plate) for (x in 0 until plate) {
            out[(start + y) * size + start + x] = full[y * plate + x] * (1f - sign[y * plate + x])
        }
        return out
    }

    /** How much of each pixel lies in the shape that [isIn] describes. */
    private inline fun covered(size: Int, isIn: (Float, Float) -> Boolean): FloatArray {
        val out = FloatArray(size * size)
        for (y in 0 until size) for (x in 0 until size) {
            var hits = 0
            for (sample in 0 until 16) if (isIn(x + (sample % 4 + .5f) / 4f, y + (sample / 4 + .5f) / 4f)) hits++
            out[y * size + x] = hits / 16f
        }
        return out
    }

    // ---- Counting ----

    private inline fun mask(test: (Int) -> Boolean): BooleanArray = BooleanArray(grid.size) { test(it) }

    private inline fun count(test: (Int) -> Boolean): Int {
        var count = 0
        for (i in 0 until grid.size) if (test(i)) count++
        return count
    }

    private fun share(mask: BooleanArray): Float = mask.count { it } / grid.size.toFloat()

    private fun mean(values: FloatArray): Float = if (values.isEmpty()) 0f else values.sum() / values.size

    private fun spread(values: FloatArray): Float {
        val middle = mean(values)
        return sqrt(mean(FloatArray(values.size) { (values[it] - middle) * (values[it] - middle) }))
    }
}
