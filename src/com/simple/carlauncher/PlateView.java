package com.simple.carlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/**
 * The car's plate drawn like a Peruvian plate: white with a black border, the flag top left,
 * "PERU" on top, a small grey sticker top right, bolt slots and the characters big and narrow.
 */
public class PlateView extends View {

    private final float d;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private String plate = "";

    public PlateView(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        setElevation(4 * d);
    }

    void setPlate(String s) {
        plate = s == null ? "" : s.toUpperCase();
        invalidate();
    }

    @Override
    protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws);
        int h = Math.round(w * 0.5f);
        if (MeasureSpec.getMode(hs) != MeasureSpec.UNSPECIFIED && h > MeasureSpec.getSize(hs)) {
            h = MeasureSpec.getSize(hs);
            w = h * 2;
        }
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (w == 0) return;
        float k = w / 184f; // drawn for a 184 × 92 plate
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF);
        r.set(1, 1, w - 1, h - 1);
        c.drawRoundRect(r, 9 * k, 9 * k, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.5f * k);
        p.setColor(0xFF111111);
        r.inset(1.2f * k, 1.2f * k);
        c.drawRoundRect(r, 8 * k, 8 * k, p);
        p.setStrokeWidth(1 * k);
        p.setColor(0xFFD5D9DF);
        r.inset(3 * k, 3 * k);
        c.drawRoundRect(r, 6 * k, 6 * k, p);

        // Flag: red, white, red.
        float fx = 10 * k, fy = 8 * k, fw = 26 * k, fh = 15 * k;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFD91023);
        c.drawRect(fx, fy, fx + fw / 3, fy + fh, p);
        c.drawRect(fx + fw * 2 / 3, fy, fx + fw, fy + fh, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(0.8f * k);
        p.setColor(0xFF555555);
        c.drawRect(fx, fy, fx + fw, fy + fh, p);

        // Bolt slots.
        p.setStrokeWidth(1.2f * k);
        p.setColor(0xFF444444);
        for (float sx : new float[]{42 * k, w - 53 * k}) {
            for (float sy : new float[]{8 * k, h - 11 * k}) {
                r.set(sx, sy, sx + 11 * k, sy + 5 * k);
                c.drawRoundRect(r, 2.5f * k, 2.5f * k, p);
            }
        }

        // Sticker.
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFC9CDD2);
        r.set(w - 38 * k, 7 * k, w - 8 * k, 24 * k);
        c.drawRoundRect(r, 3 * k, 3 * k, p);
        p.setColor(0xFF6B7078);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextScaleX(1f);
        p.setTextSize(6.2f * k);
        c.drawText(plate, r.centerX(), r.centerY() + 2.2f * k, p);

        // "PERU".
        p.setColor(0xFF111111);
        p.setTextSize(16 * k);
        p.setLetterSpacing(0.18f);
        c.drawText("PERU", w / 2, 20 * k, p);
        p.setLetterSpacing(0);

        // The characters: big, bold and narrow.
        p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        p.setTextSize(52 * k);
        p.setTextScaleX(0.9f);
        float tw = p.measureText(plate);
        float max = w - 16 * k;
        if (tw > max) p.setTextScaleX(0.9f * max / tw);
        c.drawText(plate, w / 2, h - 16 * k, p);
        p.setTextScaleX(1f);
    }
}
