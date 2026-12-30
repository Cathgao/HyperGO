package androidx.recyclerview.widget;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;

public abstract class RecyclerView extends ViewGroup {
    public RecyclerView(Context context) { super(context); }

    public abstract static class ViewHolder {
        public final View itemView;
        public ViewHolder(View itemView) { this.itemView = itemView; }
    }

    public static class State {
        public int getItemCount() { throw new RuntimeException(); }
    }

    public final class Recycler {
        public View getViewForPosition(int position) { throw new RuntimeException(); }
    }

    public abstract static class LayoutManager {
        public void addView(View child) { throw new RuntimeException(); }
        public void detachAndScrapAttachedViews(Recycler recycler) { throw new RuntimeException(); }
        public int getChildCount() { throw new RuntimeException(); }
        public int getWidth() { throw new RuntimeException(); }
        public int getHeight() { throw new RuntimeException(); }
        public int getPaddingLeft() { throw new RuntimeException(); }
        public int getPaddingTop() { throw new RuntimeException(); }
        public int getPaddingRight() { throw new RuntimeException(); }
        public int getPaddingBottom() { throw new RuntimeException(); }
        public int getLayoutDirection() { throw new RuntimeException(); }
        public void layoutDecoratedWithMargins(View child, int left, int top, int right, int bottom) { throw new RuntimeException(); }
        public void offsetChildrenVertical(int dy) { throw new RuntimeException(); }
        public void requestLayout() { throw new RuntimeException(); }
        public final void setItemPrefetchEnabled(boolean enabled) { throw new RuntimeException(); }
    }
}
