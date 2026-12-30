package com.eggfine.hypergo.ccapi;

import android.view.View;

/** What the layout of the control centre asks the module. */
public interface CcHost {
    /** Whether there is a layout to follow now. Otherwise HyperOS arranges everything itself. */
    boolean active();

    CcPlan plan(int count, int width, boolean rtl);

    /** The item gets this size next, without its margins. */
    void size(int position, View view, int width, int height);

    /** The height that the item wants, with its margins. Says whether that is news, so that a new plan is needed. */
    boolean measured(int position, int height);

    void failed(Throwable error);
}
