package com.albrhi.tvwidget;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

/**
 * Tiles that wrap onto new lines at a fixed width, so every row lines up with the dock above it.
 * With {@code rtl} the first tile sits on the right and each line fills towards the left.
 */
final class FlowGrid extends LinearLayout {
    private final int maxW;
    private final boolean rtl;

    FlowGrid(Context c, int maxW, boolean rtl) {
        super(c);
        this.maxW = maxW;
        this.rtl = rtl;
    }

    @Override protected void onMeasure(int wSpec, int hSpec) {
        int x = 0, y = 0, lineH = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            if (v.getVisibility() == GONE) continue;
            v.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            MarginLayoutParams lp = (MarginLayoutParams) v.getLayoutParams();
            int cw = v.getMeasuredWidth() + lp.leftMargin + lp.rightMargin;
            int ch = v.getMeasuredHeight() + lp.topMargin + lp.bottomMargin;
            if (x > 0 && x + cw > maxW) { y += lineH; x = 0; lineH = 0; }
            x += cw;
            lineH = Math.max(lineH, ch);
        }
        setMeasuredDimension(maxW, y + lineH);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int x = 0, y = 0, lineH = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            if (v.getVisibility() == GONE) continue;
            MarginLayoutParams lp = (MarginLayoutParams) v.getLayoutParams();
            int cw = v.getMeasuredWidth() + lp.leftMargin + lp.rightMargin;
            int ch = v.getMeasuredHeight() + lp.topMargin + lp.bottomMargin;
            if (x > 0 && x + cw > maxW) { y += lineH; x = 0; lineH = 0; }
            int left = rtl ? maxW - x - cw + lp.leftMargin : x + lp.leftMargin;
            v.layout(left, y + lp.topMargin, left + v.getMeasuredWidth(), y + lp.topMargin + v.getMeasuredHeight());
            x += cw;
            lineH = Math.max(lineH, ch);
        }
    }
}
