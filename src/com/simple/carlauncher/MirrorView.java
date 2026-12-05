package com.simple.carlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;

/** Soft floor reflection of the car photo: upside down, faint and fading out downwards. */
public class MirrorView extends View {

    private Drawable image;
    private final Paint mask = new Paint();
    private int maskH;

    public MirrorView(Context c) {
        super(c);
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        setAlpha(0.14f);
    }

    void setImage(Drawable d) {
        image = d == null ? null : d.getConstantState() != null ? d.getConstantState().newDrawable().mutate() : d;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (image == null) return;
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        int layer = c.saveLayer(0, 0, w, h, null);
        c.save();
        c.scale(1, -1, w / 2f, h / 2f);
        image.setBounds(0, 0, w, h);
        image.draw(c);
        c.restore();
        if (maskH != h) {
            maskH = h;
            mask.setShader(new LinearGradient(0, 0, 0, h * 0.45f, 0xFF000000, 0x00000000, Shader.TileMode.CLAMP));
        }
        c.drawRect(0, 0, w, h, mask);
        c.restoreToCount(layer);
    }
}
