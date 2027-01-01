package com.eggfine.hypergo.hook.rules.gesture

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.PathInterpolator
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.eggfine.hypergo.hook.core.FlymeConfig

/**
 * MoreAppWindow of Flyme 12.7, behind the dots of the corner menu: all apps in four columns, and a tap opens one in a small
 * window. There it is an activity; here it has to be a view in front of the apps, so it also needs the way back itself.
 *
 * @param dark the page of the app has a theme of its own, so it cannot be read from the [context]
 * @param above how much of the screen the status bar and the camera take, in pixels, as [below] for the gesture bar
 */
internal class FlymeAppList(
    context: Context, private var apps: List<PanelApp>, private val config: FlymeConfig, dark: Boolean,
    title: String, back: String, above: Int, below: Int
) : LinearLayout(context) {
    private val dp = resources.displayMetrics.density
    private val ink = if (dark) Color.WHITE else Color.BLACK
    private var closing = false
    private val entries = Entries()
    private var backWay: OnBackInvokedDispatcher? = null
    private val goBack = OnBackInvokedCallback { onDismiss() }
    var onDismiss: () -> Unit = {}

    /** With the middle of the icon, in pixels of this view. */
    var onPick: (PanelApp, Int, Int) -> Unit = { _, _, _ -> }

    val grid = GridView(context).apply {
        setPaddingRelative(px(27f), 0, px(13f), below + px(8f))
        // The last line comes to rest above the gesture bar, and the others pass below it.
        clipToPadding = false
        verticalSpacing = px(4f)
        stretchMode = GridView.STRETCH_COLUMN_WIDTH
        selector = ColorDrawable(Color.TRANSPARENT)
        isVerticalScrollBarEnabled = false
        adapter = entries
        setOnItemClickListener { _, view, position, _ ->
            if (!closing) {
                val at = IntArray(2).also((view as Entry).icon::getLocationInWindow)
                val own = IntArray(2).also(this@FlymeAppList::getLocationInWindow)
                onPick(apps[position], at[0] - own[0] + view.icon.width / 2, at[1] - own[1] + view.icon.height / 2)
            }
        }
    }

    init {
        orientation = VERTICAL
        // The status bar keeps the app below it: its icons have the colours for that one, and not for this page.
        background = InsetDrawable(GradientDrawable().apply {
            // colorSurfaceBright
            setColor(if (dark) 0xFF17171A.toInt() else Color.WHITE)
            val round = ROUND_DP * dp
            cornerRadii = floatArrayOf(round, round, round, round, 0f, 0f, 0f, 0f)
        }, 0, above, 0, 0)
        setPadding(0, above, 0, 0)
        isClickable = true
        isFocusableInTouchMode = true
        defaultFocusHighlightEnabled = false
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(BackArrow(context, ink).apply {
                contentDescription = back
                setOnClickListener { onDismiss() }
            }, LayoutParams(px(52f), px(48f)))
            addView(TextView(context).apply {
                text = title
                setTextColor(ink)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                isAccessibilityHeading = true
            })
        }, LayoutParams(LayoutParams.MATCH_PARENT, px(64f)))
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }

    private fun px(value: Float) = (value * dp).toInt()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val columns = columns(MeasureSpec.getSize(widthMeasureSpec) / dp)
        if (grid.numColumns != columns) grid.numColumns = columns
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    /** An app has come or gone. The place in the list stays. */
    fun update(now: List<PanelApp>) {
        apps = now
        entries.notifyDataSetChanged()
    }

    fun present() {
        alpha = 0f
        translationY = RISE_DP * dp
        animate().alpha(1f).translationY(0f).setInterpolator(EASE).setDuration(config.timing(250)).start()
    }

    fun dismiss(done: Runnable) {
        closing = true
        animate().alpha(0f).translationY(RISE_DP * dp).setInterpolator(EASE).setDuration(config.timing(200)).withEndAction(done).start()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) onDismiss()
        return true
    }

    /** System UI takes part in the predictive back gesture, where no key arrives. */
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        backWay = findOnBackInvokedDispatcher()?.also { it.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, goBack) }
    }

    override fun onDetachedFromWindow() {
        backWay?.unregisterOnBackInvokedCallback(goBack)
        backWay = null
        animate().cancel()
        super.onDetachedFromWindow()
    }

    private inner class Entries : BaseAdapter() {
        override fun getCount() = apps.size
        override fun getItem(position: Int) = apps[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, old: View?, parent: ViewGroup): View = (old as? Entry ?: Entry()).apply {
            icon.setImageBitmap(apps[position].icon)
            name.text = apps[position].label
        }
    }

    /** launcher_more_app_item, with the space to the right that Flyme puts between the columns. */
    private inner class Entry : FrameLayout(context) {
        val icon = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) =
                    outline.setRoundRect(0, 0, view.width, view.height, view.height / 2f * config.roundness / 100f)
            }
        }
        val name = TextView(context).apply {
            setTextColor(ink)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            includeFontPadding = false
            isFallbackLineSpacing = false
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }

        init {
            setPaddingRelative(0, 0, px(14f), 0)
            addView(LinearLayout(context).apply {
                orientation = VERTICAL
                minimumHeight = px(91f)
                addView(icon, LinearLayout.LayoutParams(px(48f), px(48f)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = px(9f) })
                addView(name, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = px(12f) })
            }, LayoutParams(px(66f), LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL))
        }

        override fun setPressed(pressed: Boolean) {
            super.setPressed(pressed)
            icon.alpha = if (pressed) .5f else 1f
        }
    }

    /** Two lines that meet at the left, or at the right where text runs that way. */
    private class BackArrow(context: Context, colour: Int) : View(context) {
        private val dp = resources.displayMetrics.density
        private val path = Path()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.8f * dp
            strokeJoin = Paint.Join.MITER
            color = colour
        }

        override fun onDraw(canvas: Canvas) {
            val turn = if (layoutDirection == LAYOUT_DIRECTION_RTL) -1f else 1f
            val x = width / 2f - 3.5f * turn * dp
            path.rewind()
            path.moveTo(x + 8f * turn * dp, height / 2f - 8f * dp)
            path.lineTo(x, height / 2f)
            path.lineTo(x + 8f * turn * dp, height / 2f + 8f * dp)
            paint.alpha = if (isPressed) 128 else 255
            canvas.drawPath(path, paint)
        }

        override fun dispatchSetPressed(pressed: Boolean) {
            super.dispatchSetPressed(pressed)
            invalidate()
        }
    }

    internal companion object {
        private const val RISE_DP = 24f
        private const val ROUND_DP = 16f
        private val EASE = PathInterpolator(.33f, 0f, .2f, 1f)

        /** Four on every phone held upright, as in Flyme, which does not turn that page. A wide screen gets more instead of gaps. */
        fun columns(width: Float): Int = ((width - 40f) / 108f).toInt().coerceAtLeast(4)
    }
}
