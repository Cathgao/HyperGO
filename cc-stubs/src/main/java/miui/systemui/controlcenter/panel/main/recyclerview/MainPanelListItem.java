package miui.systemui.controlcenter.panel.main.recyclerview;

public interface MainPanelListItem {
    MainPanelItemViewHolder getHolder();
    void setHolder(MainPanelItemViewHolder holder);
    int getSpanSize();
    int getType();
    default void onBindViewHolder() { }
    default void onUnbindViewHolder() { }
    default void onViewAttachedToWindow() { }
    default void onViewDetachedFromWindow() { }
}
