package miui.systemui.controlcenter.panel.main.recyclerview;

import android.view.View;
import androidx.recyclerview.widget.RecyclerView;
import miuix.animation.base.AnimConfig;

public abstract class ControlCenterViewHolder extends RecyclerView.ViewHolder {
    public ControlCenterViewHolder(View itemView) { super(itemView); }
    public abstract AnimConfig updateAnimConfig(boolean show, boolean moved, int position, int count);
}
