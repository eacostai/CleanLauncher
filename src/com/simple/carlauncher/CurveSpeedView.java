package com.simple.carlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/**
 * Long speed line (home screen v10): a gentle S curve from 0 to 140 km/h that runs to the right
 * edge. The part up to the current speed is orange with a soft fill below it, a vertical bar marks
 * the speed, the big number sits left of the bar, and a red mark shows LÍMITE 100.
 */
public class CurveSpeedView extends View {

    private static final float MAX = 140f, LIMIT = 100f;

    private final float d;
    private final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG), on = new Paint(Paint.ANTI_ALIAS_FLAG),
            fill = new Paint(Paint.ANTI_ALIAS_FLAG), bar = new Paint(Paint.ANTI_ALIAS_FLAG),
            limit = new Paint(Paint.ANTI_ALIAS_FLAG), tick = new Paint(Paint.ANTI_ALIAS_FLAG),
            number = new Paint(Paint.ANTI_ALIAS_FLAG), unit = new Paint(Paint.ANTI_ALIAS_FLAG),
            limitText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private int fg = 0xFF16191E, mut = 0x8C191E28;
    private float speed, shown;
    private boolean hasFix;
    private String noFixLabel = "buscando GPS";
    private int shaderH;

    public CurveSpeedView(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        base.setStyle(Paint.Style.STROKE);
        base.setStrokeWidth(1.4f * d);
        on.setStyle(Paint.Style.STROKE);
        on.setStrokeWidth(3 * d);
        on.setStrokeCap(Paint.Cap.ROUND);
        on.setStrokeJoin(Paint.Join.ROUND);
        on.setColor(Ui.ACCENT);
        bar.setStrokeWidth(2.5f * d);
        limit.setStrokeWidth(1.6f * d);
        limit.setColor(0xFFFF3B3B);
        tick.setTextAlign(Paint.Align.CENTER);
        tick.setTextSize(11 * d);
        number.setTextAlign(Paint.Align.RIGHT);
        number.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        number.setTextSize(44 * d);
        unit.setTypeface(Typeface.DEFAULT_BOLD);
        unit.setTextSize(12 * d);
        limitText.setTypeface(Typeface.DEFAULT_BOLD);
        limitText.setTextSize(9.5f * d);
        limitText.setColor(0xFFFF3B3B);
        setDark(false);
    }

    void setDark(boolean dark) {
        fg = dark ? 0xFFF1F3F7 : 0xFF15181D;
        mut = dark ? 0x99E1E8F2 : 0x8C191E28;
        base.setColor(mut);
        bar.setColor(fg);
        tick.setColor(mut);
        number.setColor(fg);
        unit.setColor(mut);
        invalidate();
    }

    void setSpeed(float kmh) {
        speed = Math.max(0, kmh);
        hasFix = true;
        invalidate();
    }

    void setNoFix(String label) {
        hasFix = false;
        noFixLabel = label;
        speed = 0;
        invalidate();
    }

    private float x0, x1, h;

    private float xo(float v) {
        return x0 + (x1 - x0) * v / MAX;
    }

    private static float smooth(float t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    /** Rises to 60 km/h, flat to 85, then falls towards 140 (like the approved sketch). */
    private float yv(float v) {
        return h - 12 * d - (h - 34 * d) * (smooth(v / 60f) - smooth((v - 85f) / 55f));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        h = getHeight();
        x0 = 20 * d;
        x1 = w - 10 * d;
        float bottom = h - 12 * d;
        shown += (speed - shown) * 0.25f;
        if (Math.abs(speed - shown) > 0.3f) postInvalidateOnAnimation();
        else shown = speed;
        float sp = Math.min(MAX, shown);

        path.reset();
        for (int v = 0; v <= MAX; v++) {
            if (v == 0) path.moveTo(xo(v), yv(v));
            else path.lineTo(xo(v), yv(v));
        }
        c.drawPath(path, base);

        if (shaderH != (int) h) {
            shaderH = (int) h;
            fill.setShader(new LinearGradient(0, 0, 0, h, (Ui.ACCENT & 0x00FFFFFF) | 0x8C000000,
                    (Ui.ACCENT & 0x00FFFFFF) | 0x0D000000, Shader.TileMode.CLAMP));
        }
        if (sp > 0.5f) {
            path.reset();
            path.moveTo(x0, bottom);
            for (float v = 0; v <= sp; v += 1f) path.lineTo(xo(v), yv(v));
            path.lineTo(xo(sp), yv(sp));
            path.lineTo(xo(sp), bottom);
            path.close();
            c.drawPath(path, fill);
            path.reset();
            path.moveTo(xo(0), yv(0));
            for (float v = 1; v <= sp; v += 1f) path.lineTo(xo(v), yv(v));
            path.lineTo(xo(sp), yv(sp));
            c.drawPath(path, on);
        }

        // Limit mark.
        float lx = xo(LIMIT);
        c.drawLine(lx, yv(LIMIT) - 4 * d, lx, bottom, limit);
        c.drawText("LÍMITE 100", lx + 6 * d, h - 30 * d, limitText);

        for (int t : new int[]{20, 40, 80, 120}) c.drawText(String.valueOf(t), xo(t), yv(t) - 8 * d, tick);
        c.drawText("100", lx, yv(LIMIT) - 10 * d, tick);

        // Speed bar and number.
        float bx = Math.max(xo(sp), x0 + 150 * d);
        c.drawLine(xo(sp), yv(sp) - 6 * d, xo(sp), bottom, bar);
        if (hasFix) {
            c.drawText(String.valueOf(Math.round(shown)), bx - 10 * d, h - 18 * d, number);
            c.drawText("KM/H", bx + 10 * d, h - 22 * d, unit);
        } else {
            number.setTextSize(22 * d);
            c.drawText("--", x0 + 140 * d, h - 22 * d, number);
            number.setTextSize(44 * d);
            c.drawText("KM/H · " + noFixLabel, x0 + 150 * d, h - 22 * d, unit);
        }
    }
}
