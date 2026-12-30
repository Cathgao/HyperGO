package miui.systemui.controlcenter.panel.main;

import android.view.ViewGroup;
import java.util.List;
import miui.systemui.controlcenter.panel.main.recyclerview.MainPanelItemViewHolder;
import miui.systemui.controlcenter.panel.main.recyclerview.MainPanelListItem;

public interface MainPanelContent {
    boolean available(boolean horizontal);
    MainPanelItemViewHolder createViewHolder(ViewGroup parent, int type);
    List<MainPanelListItem> getListItems();
    int getPriority();
    boolean getRightOrLeft();
}
