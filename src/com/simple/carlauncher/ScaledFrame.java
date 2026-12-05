package com.simple.carlauncher;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;

/**
 * Holds one child laid out on a fixed design width (1280 dp, like the approved sketch) and scales
 * it to fill the real screen width, so the home screen keeps the same proportions on any head
 * unit. The child gets the real height divided by the same factor (720 dp on a 16:9 screen).
 */
public class ScaledFrame extends FrameLayout {

    static final int DESIGN_W = 1280;
    private float factor = 1f;

    public ScaledFrame(Context c) {
        super(c);
        setClipChildren(false);
    }

    /** Design height for the current screen, in dp (720 on 16:9, 750 on 1024 × 600). */
    float designHeight() {
        return getHeight() / factor / getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
        setMeasuredDimension(w, h);
        float density = getResources().getDisplayMetrics().density;
        factor = w / (DESIGN_W * density);
        int cw = Math.round(w / factor), ch = Math.round(h / factor);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(ch, MeasureSpec.EXACTLY));
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight());
            v.setPivotX(0);
            v.setPivotY(0);
            v.setScaleX(factor);
            v.setScaleY(factor);
        }
    }
}
