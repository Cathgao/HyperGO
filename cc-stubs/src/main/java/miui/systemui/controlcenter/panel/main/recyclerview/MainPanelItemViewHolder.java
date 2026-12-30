package miui.systemui.controlcenter.panel.main.recyclerview;

import android.view.View;

public abstract class MainPanelItemViewHolder extends ControlCenterViewHolder {
    public MainPanelItemViewHolder(View itemView) { super(itemView); }
    public final AnimatorConfigHelper getAnimatorConfigHelper() { throw new RuntimeException(); }
    public abstract void onConfigurationChanged(int change);
    public void updateBlendBlur(boolean themeChanged) { throw new RuntimeException(); }
}
