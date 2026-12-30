package com.eggfine.hypergo.ccapi;

/** Where each item of the control centre goes, in pixels and by its position in the list. */
public final class CcPlan {
    public final int[] left;
    public final int[] top;
    public final int[] right;
    public final int[] bottom;
    /** The row on the screen, from the top. */
    public final int[] row;
    /** Whether the item takes exactly the size that is given here, or just the width. */
    public final boolean[] exact;
    public int height;

    public CcPlan(int count) {
        left = new int[count];
        top = new int[count];
        right = new int[count];
        bottom = new int[count];
        row = new int[count];
        exact = new boolean[count];
    }
}
