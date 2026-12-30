package com.eggfine.hypergo.ccapi;

import android.view.View;
import android.view.ViewGroup;

/** A card that HyperOS does not have. */
public interface CcCard {
    int type();

    View create(ViewGroup parent);

    /** [holder] shows [view] from now on. */
    void bind(View view, Object holder);

    /** Only while the control centre is open. */
    void listen(boolean on);

    /** Colours, sizes, language or the material have changed. */
    void refresh(View view);

    /** The round icon of the row that opens its details, for the way there. May be null. */
    Object icon();

    float corner();
}
