package miui.systemui.controlcenter.panel.main.recyclerview;

import android.view.View;
import miui.systemui.controlcenter.panel.secondary.ChangeFromView;

public abstract class ScaleItemViewHolder extends MainPanelItemViewHolder implements View.OnTouchListener, ChangeFromView {
    public ScaleItemViewHolder(View itemView) { super(itemView); }
    @Override public boolean onTouch(View view, android.view.MotionEvent event) { throw new RuntimeException(); }
}
