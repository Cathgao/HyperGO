package com.eggfine.hypergo.ccbridge;

import android.view.View;
import android.view.ViewGroup;
import com.eggfine.hypergo.ccapi.CcCard;
import java.util.Collections;
import java.util.List;
import miui.systemui.controlcenter.panel.main.MainPanelContent;
import miui.systemui.controlcenter.panel.main.recyclerview.MainPanelItemViewHolder;
import miui.systemui.controlcenter.panel.main.recyclerview.MainPanelListItem;
import miui.systemui.controlcenter.panel.main.recyclerview.ScaleItemViewHolder;
import miui.systemui.controlcenter.panel.secondary.DetailFromView;
import miui.systemui.controlcenter.qs.tileview.QSItemIconView;
import miuix.animation.base.AnimConfig;

/** A card of the module as an item of the control centre. */
public final class CardContent implements MainPanelContent, MainPanelListItem {
    public final CcCard card;
    private MainPanelItemViewHolder holder;

    public CardContent(CcCard card) {
        this.card = card;
    }

    @Override public boolean available(boolean horizontal) { return !horizontal; }
    @Override public List<MainPanelListItem> getListItems() { return Collections.<MainPanelListItem>singletonList(this); }
    @Override public int getPriority() { return 40; }
    @Override public boolean getRightOrLeft() { return true; }
    @Override public int getSpanSize() { return 4; }
    @Override public int getType() { return card.type(); }
    @Override public MainPanelItemViewHolder getHolder() { return holder; }
    @Override public void setHolder(MainPanelItemViewHolder holder) { this.holder = holder; }

    @Override
    public MainPanelItemViewHolder createViewHolder(ViewGroup parent, int type) {
        return type == card.type() ? new Holder(card.create(parent), card) : null;
    }

    @Override
    public void onBindViewHolder() {
        if (holder != null) card.bind(holder.itemView, holder);
    }

    @Override public void onViewAttachedToWindow() { card.listen(true); }
    @Override public void onViewDetachedFromWindow() { card.listen(false); }

    private static final class Holder extends ScaleItemViewHolder implements DetailFromView {
        private final CcCard card;
        private float corner = -1f;

        Holder(View view, CcCard card) {
            super(view);
            this.card = card;
        }

        @Override
        public void onConfigurationChanged(int change) {
            card.refresh(itemView);
        }

        @Override
        public void updateBlendBlur(boolean themeChanged) {
            super.updateBlendBlur(themeChanged);
            card.refresh(itemView);
        }

        @Override
        public AnimConfig updateAnimConfig(boolean show, boolean moved, int position, int count) {
            return getAnimatorConfigHelper().updateAnimEase(this, show, moved, position, count);
        }

        @Override public float getCornerRadius() { return corner < 0f ? card.corner() : corner; }
        @Override public void setCornerRadius(float radius) { corner = radius; }
        @Override public QSItemIconView getIcon() { return (QSItemIconView) card.icon(); }
        @Override public View getIconFrame() { return null; }
        @Override public ViewGroup getItemFrame() { return (ViewGroup) itemView; }
    }
}
