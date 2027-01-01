package androidx.recyclerview.widget;

import android.content.Context;
import android.view.View;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;

public class GridLayoutManager extends LinearLayoutManager {
    public GridLayoutManager(Context context, int spanCount) { throw new RuntimeException(); }

    public SpanSizeLookup getSpanSizeLookup() { throw new RuntimeException(); }
    public void setSpanSizeLookup(SpanSizeLookup lookup) { throw new RuntimeException(); }
    public int computeVerticalScrollOffset(RecyclerView.State state) { throw new RuntimeException(); }
    public int computeVerticalScrollRange(RecyclerView.State state) { throw new RuntimeException(); }
    public View onFocusSearchFailed(View focused, int direction, RecyclerView.Recycler recycler, RecyclerView.State state) { throw new RuntimeException(); }
    public void onInitializeAccessibilityNodeInfoForItem(RecyclerView.Recycler recycler, RecyclerView.State state, View host, AccessibilityNodeInfoCompat info) { throw new RuntimeException(); }
    public void onLayoutChildren(RecyclerView.Recycler recycler, RecyclerView.State state) { throw new RuntimeException(); }
    public int scrollVerticallyBy(int dy, RecyclerView.Recycler recycler, RecyclerView.State state) { throw new RuntimeException(); }
    public boolean supportsPredictiveItemAnimations() { throw new RuntimeException(); }

    public abstract static class SpanSizeLookup {
        public abstract int getSpanSize(int position);
        public int getSpanGroupIndex(int position, int spanCount) { throw new RuntimeException(); }
    }
}
