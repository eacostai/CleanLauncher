package com.simple.carlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/**
 * Round sport speedometer (0–220 km/h): metal bezel, carbon-fibre face, a ring of LED segments
 * that light up yellow → orange → red up to the GPS speed, red zone from 180, the 100 km/h limit
 * marked with a red triangle, a glowing needle and the speed in big italic numbers.
 * Above the limit the number and the LIMIT pill turn red. Without a GPS fix it says why.
 */
public class SportGaugeView extends View {

    private static final float MAX = 220f, LIMIT = 100f, RED_FROM = 180f;
    private static final float START = 135f, SWEEP = 270f; // Android angles: 0° = 3 o'clock, clockwise
    private static final int SEGMENTS = 44;

    private final float d, sp;
    private final Paint bezel = new Paint(Paint.ANTI_ALIAS_FLAG), face = new Paint(Paint.ANTI_ALIAS_FLAG),
            carbon = new Paint(Paint.ANTI_ALIAS_FLAG), seg = new Paint(Paint.ANTI_ALIAS_FLAG),
            glow = new Paint(Paint.ANTI_ALIAS_FLAG), tick = new Paint(Paint.ANTI_ALIAS_FLAG),
            label = new Paint(Paint.ANTI_ALIAS_FLAG), needle = new Paint(Paint.ANTI_ALIAS_FLAG),
            hub = new Paint(Paint.ANTI_ALIAS_FLAG), number = new Paint(Paint.ANTI_ALIAS_FLAG),
            small = new Paint(Paint.ANTI_ALIAS_FLAG), pill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final Path path = new Path();

    private float speed, shown;
    private boolean hasFix;
    private String noFixLabel = "buscando GPS";
    private int lastSize;

    public SportGaugeView(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        sp = c.getResources().getDisplayMetrics().scaledDensity;
        seg.setStyle(Paint.Style.STROKE);
        glow.setStyle(Paint.Style.STROKE);
        tick.setStrokeCap(Paint.Cap.ROUND);
        Typeface italic = Typeface.create(Typeface.DEFAULT_BOLD, Typeface.BOLD_ITALIC);
        label.setTypeface(italic);
        label.setTextAlign(Paint.Align.CENTER);
        number.setTypeface(italic);
        number.setTextAlign(Paint.Align.CENTER);
        number.setColor(0xFFFFFFFF);
        small.setTypeface(Typeface.DEFAULT_BOLD);
        small.setTextAlign(Paint.Align.CENTER);
        // Carbon weave: a tiny 2×2 tile of light and dark squares, rotated 45°.
        int t = Math.max(2, Math.round(2.5f * d));
        Bitmap tile = Bitmap.createBitmap(t * 2, t * 2, Bitmap.Config.ARGB_8888);
        tile.eraseColor(0x00000000);
        Canvas tc = new Canvas(tile);
        Paint p = new Paint();
        p.setColor(0x10FFFFFF);
        tc.drawRect(0, 0, t, t, p);
        tc.drawRect(t, t, t * 2, t * 2, p);
        BitmapShader bs = new BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setRotate(45);
        bs.setLocalMatrix(m);
        carbon.setShader(bs);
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

    @Override
    protected void onMeasure(int w, int h) {
        int size = MeasureSpec.getSize(w);
        if (MeasureSpec.getMode(h) != MeasureSpec.UNSPECIFIED) size = Math.min(size, MeasureSpec.getSize(h));
        setMeasuredDimension(size, size);
    }

    private float angle(float v) {
        return START + SWEEP * Math.min(1f, Math.max(0f, v / MAX));
    }

    private float px(float cx, float r, float a) {
        return cx + r * (float) Math.cos(Math.toRadians(a));
    }

    private float py(float cy, float r, float a) {
        return cy + r * (float) Math.sin(Math.toRadians(a));
    }

    @Override
    protected void onDraw(Canvas c) {
        int size = Math.min(getWidth(), getHeight());
        if (size == 0) return;
        float cx = getWidth() / 2f, cy = getHeight() / 2f, R = size / 2f - 2 * d;
        if (size != lastSize) {
            lastSize = size;
            bezel.setShader(new LinearGradient(0, cy - R, 0, cy + R,
                    new int[]{0xFFA3AAB3, 0xFF2A2E34, 0xFF767D86}, null, Shader.TileMode.CLAMP));
            face.setShader(new RadialGradient(cx, cy - R * 0.15f, R, 0xFF22262D, 0xFF06070A, Shader.TileMode.CLAMP));
        }
        // Smooth needle: ease towards the real speed.
        shown += (speed - shown) * 0.25f;
        if (Math.abs(speed - shown) > 0.2f) postInvalidateOnAnimation();
        else shown = speed;

        c.drawCircle(cx, cy, R, bezel);
        float rf = R - 4 * d;
        c.drawCircle(cx, cy, rf, face);
        c.drawCircle(cx, cy, rf, carbon);

        // Red zone band along the outer edge.
        float rRed = rf - 3 * d;
        seg.setStrokeWidth(4 * d);
        seg.setColor(0xE6FF1E1E);
        oval.set(cx - rRed, cy - rRed, cx + rRed, cy + rRed);
        c.drawArc(oval, angle(RED_FROM), angle(MAX) - angle(RED_FROM), false, seg);

        // LED ring.
        float rLed = rf - 13 * d;
        oval.set(cx - rLed, cy - rLed, cx + rLed, cy + rLed);
        float step = SWEEP / SEGMENTS;
        seg.setStrokeWidth(9 * d);
        glow.setStrokeWidth(15 * d);
        for (int i = 0; i < SEGMENTS; i++) {
            float vMid = (i + 0.5f) * MAX / SEGMENTS;
            boolean lit = hasFix && vMid <= shown;
            float a = START + i * step + 0.7f;
            if (lit) {
                float f = vMid / Math.max(shown, 1);
                int col = vMid >= RED_FROM || shown > LIMIT && f > 0.75f ? 0xFFFF3B1F
                        : f < 0.45f ? 0xFFFFD23A : f < 0.8f ? 0xFFFF9A1F : 0xFFFF5A1F;
                glow.setColor((col & 0x00FFFFFF) | 0x40000000);
                c.drawArc(oval, a, step - 1.4f, false, glow);
                seg.setColor(col);
            } else {
                seg.setColor(0x14FFFFFF);
            }
            c.drawArc(oval, a, step - 1.4f, false, seg);
        }

        // Ticks and numbers.
        label.setTextSize(Math.max(9 * sp, R * 0.105f));
        for (int v = 0; v <= MAX; v += 10) {
            boolean big = v % 20 == 0;
            float a = angle(v);
            float r1 = rf - 22 * d, r2 = r1 - (big ? 9 : 5) * d;
            int col = v >= RED_FROM ? 0xFFFF3B3B : 0xFFE9EDF3;
            tick.setColor(col);
            tick.setStrokeWidth((big ? 2.4f : 1.2f) * d);
            c.drawLine(px(cx, r1, a), py(cy, r1, a), px(cx, r2, a), py(cy, r2, a), tick);
            if (big) {
                float rt = r2 - label.getTextSize() * 0.9f;
                label.setColor(col);
                c.drawText(String.valueOf(v), px(cx, rt, a), py(cy, rt, a) + label.getTextSize() * 0.35f, label);
            }
        }

        // 100 km/h limit: small red triangle on the rim.
        float al = angle(LIMIT), rt0 = rf + 1 * d, rt1 = rf - 7 * d;
        path.reset();
        path.moveTo(px(cx, rt1, al), py(cy, rt1, al));
        path.lineTo(px(cx, rt0, al - 3), py(cy, rt0, al - 3));
        path.lineTo(px(cx, rt0, al + 3), py(cy, rt0, al + 3));
        path.close();
        pill.setStyle(Paint.Style.FILL);
        pill.setColor(0xFFFF2D2D);
        c.drawPath(path, pill);

        // Needle with a glow.
        float an = angle(hasFix ? shown : 0), rn = rf - 18 * d;
        float rh = R * 0.40f;
        path.reset();
        path.moveTo(px(cx, rn, an), py(cy, rn, an));
        path.lineTo(px(cx, 4 * d, an + 90), py(cy, 4 * d, an + 90));
        path.lineTo(px(cx, 14 * d, an + 180), py(cy, 14 * d, an + 180));
        path.lineTo(px(cx, 4 * d, an - 90), py(cy, 4 * d, an - 90));
        path.close();
        needle.setStyle(Paint.Style.STROKE);
        needle.setStrokeWidth(6 * d);
        needle.setColor(0x40FF7A1A);
        c.drawPath(path, needle);
        needle.setStyle(Paint.Style.FILL);
        needle.setShader(new LinearGradient(cx, cy, px(cx, rn, an), py(cy, rn, an), 0xFFFF3B1F, 0xFFFFB347, Shader.TileMode.CLAMP));
        c.drawPath(path, needle);
        needle.setShader(null);

        // Centre hub with the number.
        hub.setStyle(Paint.Style.FILL);
        hub.setColor(0xFF0B0C0F);
        c.drawCircle(cx, cy, rh, hub);
        hub.setStyle(Paint.Style.STROKE);
        hub.setStrokeWidth(1.5f * d);
        hub.setColor(0xFF3A3F47);
        c.drawCircle(cx, cy, rh, hub);
        hub.setColor(0x59FF7A1A);
        c.drawCircle(cx, cy, rh - 4 * d, hub);

        boolean over = hasFix && speed > LIMIT;
        small.setTextSize(Math.max(8 * sp, R * 0.08f));
        small.setColor(Ui.ACCENT);
        small.setLetterSpacing(0.12f);
        c.drawText("KM/H", cx, cy - rh * 0.48f, small);
        number.setTextSize(rh * 0.95f);
        number.setColor(!hasFix ? 0x66FFFFFF : over ? 0xFFFF4D4F : 0xFFFFFFFF);
        c.drawText(hasFix ? String.valueOf(Math.round(speed)) : "--", cx, cy + rh * 0.32f, number);
        small.setColor(0xFF9AA3AD);
        small.setLetterSpacing(0.2f);
        small.setTextSize(Math.max(7 * sp, R * 0.068f));
        c.drawText(hasFix ? "D · SPORT" : noFixLabel.toUpperCase(), cx, cy + rh * 0.68f, small);

        // LIMIT pill in the gap at the bottom.
        small.setTextSize(Math.max(8 * sp, R * 0.075f));
        small.setLetterSpacing(0.06f);
        String lim = "LÍMITE " + Math.round(LIMIT);
        float tw = small.measureText(lim) + 18 * d, th = small.getTextSize() + 10 * d;
        float pyc = cy + R * 0.78f;
        oval.set(cx - tw / 2, pyc - th / 2, cx + tw / 2, pyc + th / 2);
        pill.setStyle(Paint.Style.FILL);
        pill.setColor(over ? 0xCCFF2D2D : 0x24FF2D2D);
        c.drawRoundRect(oval, th / 2, th / 2, pill);
        pill.setStyle(Paint.Style.STROKE);
        pill.setStrokeWidth(1 * d);
        pill.setColor(0x99FF2D2D);
        c.drawRoundRect(oval, th / 2, th / 2, pill);
        small.setColor(over ? 0xFFFFFFFF : 0xFFFF5A5A);
        c.drawText(lim, cx, pyc + small.getTextSize() * 0.36f, small);
    }
}
