package com.eggfine.hypergo.ccbridge;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.eggfine.hypergo.ccapi.CcHost;
import com.eggfine.hypergo.ccapi.CcPlan;
import com.eggfine.hypergo.ccapi.CcStandIn;

/**
 * Puts the items of the control centre where the user wants them. HyperOS keeps the items, their looks and their
 * animations, which all go by the place that a view has on the screen.
 *
 * This package is loaded with the class loader of the control centre (see `BridgeLoader`). So there is no Kotlin here,
 * nothing of the module but `ccapi`, and no lambda, as their classes would get names outside of this package.
 */
public final class GridLm extends GridLayoutManager implements CcStandIn {
    private static final int PASSES = 3;

    private final CcHost host;
    private final GridLayoutManager original;
    private final int spans;
    private CcPlan plan;
    private int scroll;

    public GridLm(Context context, int spans, GridLayoutManager original, CcHost host) {
        super(context, spans);
        this.host = host;
        this.original = original;
        this.spans = spans;
        setSpanSizeLookup(new Lookup(this, original.getSpanSizeLookup()));
        // Everything is always there, so there is nothing to fetch in advance.
        setItemPrefetchEnabled(false);
    }

    @Override
    public Object original() {
        return original;
    }

    @Override
    public int spans() {
        return spans;
    }

    private boolean active() {
        return host.active();
    }

    /** The plan as long as it still fits the items. */
    private CcPlan current() {
        return active() ? plan : null;
    }

    @Override
    public void onLayoutChildren(RecyclerView.Recycler recycler, RecyclerView.State state) {
        if (!active()) {
            forget();
            super.onLayoutChildren(recycler, state);
            return;
        }
        try {
            int count = state.getItemCount();
            int width = getWidth() - getPaddingLeft() - getPaddingRight();
            for (int pass = 0; pass < PASSES; pass++) {
                plan = host.plan(count, width, getLayoutDirection() == View.LAYOUT_DIRECTION_RTL);
                scroll = Math.max(0, Math.min(scroll, limit()));
                detachAndScrapAttachedViews(recycler);
                if (!fill(recycler, count)) break;
            }
        } catch (Throwable error) {
            host.failed(error);
            forget();
            detachAndScrapAttachedViews(recycler);
            super.onLayoutChildren(recycler, state);
        }
    }

    private void forget() {
        plan = null;
        scroll = 0;
    }

    private int limit() {
        return Math.max(0, plan.height + getPaddingTop() + getPaddingBottom() - getHeight());
    }

    /** Says whether an item turned out to be higher or lower than planned. */
    private boolean fill(RecyclerView.Recycler recycler, int count) {
        boolean news = false;
        for (int i = 0; i < count; i++) {
            View view = recycler.getViewForPosition(i);
            addView(view);
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
            int aside = lp.leftMargin + lp.rightMargin;
            int above = lp.topMargin + lp.bottomMargin;
            int width = Math.max(0, plan.right[i] - plan.left[i] - aside);
            int height = Math.max(0, plan.bottom[i] - plan.top[i] - above);
            int across = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY);
            int wanted = lp.height > 0 ? lp.height : 0;
            if (lp.height == ViewGroup.LayoutParams.WRAP_CONTENT) {
                view.measure(across, View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                wanted = view.getMeasuredHeight();
            }
            news |= host.measured(i, wanted + above);
            if (plan.exact[i]) host.size(i, view, width, height);
            view.measure(across, View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
            int top = getPaddingTop() - scroll;
            layoutDecoratedWithMargins(view, getPaddingLeft() + plan.left[i], top + plan.top[i], getPaddingLeft() + plan.right[i], top + plan.bottom[i]);
        }
        return news;
    }

    @Override
    public int scrollVerticallyBy(int dy, RecyclerView.Recycler recycler, RecyclerView.State state) {
        if (current() == null) return super.scrollVerticallyBy(dy, recycler, state);
        int to = Math.max(0, Math.min(scroll + dy, limit()));
        int by = to - scroll;
        if (by != 0) offsetChildrenVertical(-by);
        scroll = to;
        return by;
    }

    @Override
    public int computeVerticalScrollOffset(RecyclerView.State state) {
        return current() == null ? super.computeVerticalScrollOffset(state) : scroll;
    }

    @Override
    public int computeVerticalScrollExtent(RecyclerView.State state) {
        return current() == null ? super.computeVerticalScrollExtent(state) : getHeight();
    }

    @Override
    public int computeVerticalScrollRange(RecyclerView.State state) {
        return current() == null ? super.computeVerticalScrollRange(state) : getHeight() + limit();
    }

    @Override
    public void scrollToPosition(int position) {
        CcPlan now = current();
        if (now == null) super.scrollToPosition(position);
        else jump(now, position, 0);
    }

    @Override
    public void scrollToPositionWithOffset(int position, int offset) {
        CcPlan now = current();
        if (now == null) super.scrollToPositionWithOffset(position, offset);
        else jump(now, position, offset);
    }

    private void jump(CcPlan now, int position, int offset) {
        if (position < 0 || position >= now.top.length) return;
        scroll = Math.max(0, Math.min(now.top[position] - offset, limit()));
        requestLayout();
    }

    @Override
    public boolean supportsPredictiveItemAnimations() {
        return !active() && super.supportsPredictiveItemAnimations();
    }

    @Override
    public View onFocusSearchFailed(View focused, int direction, RecyclerView.Recycler recycler, RecyclerView.State state) {
        return active() ? null : super.onFocusSearchFailed(focused, direction, recycler, state);
    }

    @Override
    public void prepareForDrop(View view, View target, int x, int y) {
        if (!active()) super.prepareForDrop(view, target, x, y);
    }

    @Override
    public void onInitializeAccessibilityNodeInfoForItem(RecyclerView.Recycler recycler, RecyclerView.State state, View view, AccessibilityNodeInfoCompat info) {
        if (!active()) super.onInitializeAccessibilityNodeInfoForItem(recycler, state, view, info);
    }

    /** Asks the one of HyperOS for sizes. Only the row, from which an item slides in, comes from the plan. */
    private static final class Lookup extends SpanSizeLookup {
        private final GridLm owner;
        private final SpanSizeLookup original;

        Lookup(GridLm owner, SpanSizeLookup original) {
            this.owner = owner;
            this.original = original;
        }

        @Override
        public int getSpanSize(int position) {
            return original.getSpanSize(position);
        }

        @Override
        public int getSpanGroupIndex(int position, int spanCount) {
            CcPlan now = owner.current();
            if (now == null) return super.getSpanGroupIndex(position, spanCount);
            return position >= 0 && position < now.row.length ? now.row[position] : 0;
        }
    }
}
