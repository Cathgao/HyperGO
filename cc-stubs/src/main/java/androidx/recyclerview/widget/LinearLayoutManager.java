package androidx.recyclerview.widget;

import android.view.View;

public class LinearLayoutManager extends RecyclerView.LayoutManager {
    public int computeVerticalScrollExtent(RecyclerView.State state) { throw new RuntimeException(); }
    public void prepareForDrop(View view, View target, int x, int y) { throw new RuntimeException(); }
    public void scrollToPosition(int position) { throw new RuntimeException(); }
    public void scrollToPositionWithOffset(int position, int offset) { throw new RuntimeException(); }
}
