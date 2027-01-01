package com.eggfine.hypergo.ccapi;

/** A layout manager from here, which keeps the one of the control centre that it replaced. */
public interface CcStandIn {
    Object original();

    /** The columns that the original had at that time. */
    int spans();
}
