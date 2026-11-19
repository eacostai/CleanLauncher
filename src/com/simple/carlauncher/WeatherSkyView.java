package com.simple.carlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

/**
 * Animated sky behind the weather: its colours and motion follow the real current weather
 * (Open-Meteo code, day or night). Sun with turning rays, moon and twinkling stars, drifting
 * clouds, falling rain, fog bands, snow, and lightning flashes in a storm. ~20 fps, and it stops
 * drawing frames while off screen.
 */
public class WeatherSkyView extends View {

    private static final long FRAME_MS = 50;

    private int code = 2;
    private boolean day = true;
    private final float radius;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Random rnd = new Random(7);
    private final float[] starX = new float[28], starY = new float[28], starPhase = new float[28];
    private final float[] dropX = new float[46], dropY = new float[46], dropSpeed = new float[46];
    private final long start = SystemClock.uptimeMillis();
    private Shader sky;
    private int skyFor = -1;

    public WeatherSkyView(Context c) {
        super(c);
        radius = Ui.dp(c, 16);
        for (int i = 0; i < starX.length; i++) {
            starX[i] = rnd.nextFloat();
            starY[i] = rnd.nextFloat() * 0.75f;
            starPhase[i] = rnd.nextFloat() * 6.28f;
        }
        for (int i = 0; i < dropX.length; i++) {
            dropX[i] = rnd.nextFloat();
            dropY[i] = rnd.nextFloat();
            dropSpeed[i] = 0.6f + rnd.nextFloat() * 0.6f;
        }
    }

    void setWeather(int code, boolean isDay) {
        if (code == this.code && isDay == day) return;
        this.code = code;
        this.day = isDay;
        skyFor = -1;
        invalidate();
    }

    // ---------- Kind of weather ----------

    private boolean clear() { return code <= 1; }
    private boolean partly() { return code == 2; }
    private boolean overcast() { return code == 3; }
    private boolean fog() { return code == 45 || code == 48; }
    private boolean snow() { return (code >= 71 && code <= 77) || code == 85 || code == 86; }
    private boolean storm() { return code >= 95; }
    private boolean rain() { return (code >= 51 && code <= 67) || (code >= 80 && code <= 82) || storm(); }

    /** Sky gradient, top to bottom. */
    private int[] skyColors() {
        if (storm()) return new int[]{0xFF1E1B33, 0xFF3B3557, 0xFF5A4A63};
        if (rain()) return day ? new int[]{0xFF35506E, 0xFF52708F, 0xFF7C8FA6} : new int[]{0xFF101A2B, 0xFF1D2C44, 0xFF2D3D57};
        if (snow()) return day ? new int[]{0xFF7FA6D1, 0xFFB9CFE6, 0xFFE8F0F8} : new int[]{0xFF1A2540, 0xFF34466B, 0xFF56678A};
        if (fog()) return day ? new int[]{0xFF8E9AA8, 0xFFB5BEC8, 0xFFD5DAE0} : new int[]{0xFF2A3038, 0xFF3D444E, 0xFF555C66};
        if (overcast()) return day ? new int[]{0xFF5F7894, 0xFF8299B2, 0xFFA9B9CA} : new int[]{0xFF1A2232, 0xFF283348, 0xFF39455C};
        if (day) {
            int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
            if (h < 8) return new int[]{0xFF3D7FD6, 0xFFF29A5B, 0xFFFFC98A};   // sunrise
            if (h >= 17) return new int[]{0xFF2F5FB8, 0xFFE8743A, 0xFFFFB15C}; // sunset over Lima
            return new int[]{0xFF1C7BEA, 0xFF41A3F5, 0xFF9AD3FF};
        }
        return new int[]{0xFF070C24, 0xFF14214A, 0xFF2C2A5E};
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        float t = (SystemClock.uptimeMillis() - start) / 1000f;
        int key = code * 2 + (day ? 1 : 0) + h * 1000;
        if (skyFor != key) {
            int[] cols = skyColors();
            sky = new LinearGradient(0, 0, 0, h, cols, new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP);
            skyFor = key;
        }
        int save = c.save();
        android.graphics.Path clip = new android.graphics.Path();
        rect.set(0, 0, w, h);
        clip.addRoundRect(rect, radius, radius, android.graphics.Path.Direction.CW);
        c.clipPath(clip);
        p.setShader(sky);
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        float cx = w * 0.80f, cy = h * 0.30f, r = Math.min(w, h) * 0.16f;
        if (!day && (clear() || partly())) drawStars(c, w, h, t);
        if (clear() || partly() || (overcast() && day)) {
            if (day) drawSun(c, cx, cy, r, t, overcast() ? 0.35f : 1f);
            else drawMoon(c, cx, cy, r * 0.85f);
        }
        if (!clear()) drawClouds(c, w, h, t);
        if (fog()) drawFog(c, w, h, t);
        if (rain()) drawRain(c, w, h, t, code >= 63 && code != 80 || storm());
        if (snow()) drawSnow(c, w, h, t);
        if (storm()) drawLightning(c, w, h, t);

        // Darken the left side a little so the white text always reads well.
        p.setShader(new LinearGradient(0, 0, w * 0.75f, 0, 0x55000000, 0x00000000, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        c.restoreToCount(save);

        if (isShown()) postInvalidateDelayed(FRAME_MS);
    }

    private void drawSun(Canvas c, float cx, float cy, float r, float t, float strength) {
        p.setShader(new RadialGradient(cx, cy, r * 3.2f, new int[]{alpha(0xFFFFE9A8, strength * 0.8f), 0x00FFE9A8},
                null, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r * 3.2f, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(r * 0.16f);
        p.setColor(alpha(0xFFFFD45C, strength));
        float spin = t * 12f;
        for (int i = 0; i < 12; i++) {
            double a = Math.toRadians(spin + i * 30);
            float pulse = 1f + 0.08f * (float) Math.sin(t * 2 + i);
            float r1 = r * 1.35f, r2 = r * (1.75f + (i % 2) * 0.2f) * pulse;
            c.drawLine(cx + (float) Math.cos(a) * r1, cy + (float) Math.sin(a) * r1,
                    cx + (float) Math.cos(a) * r2, cy + (float) Math.sin(a) * r2, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(cx - r * 0.3f, cy - r * 0.3f, r * 1.3f,
                alpha(0xFFFFF4C2, strength), alpha(0xFFFFA81E, strength), Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, p);
        p.setShader(null);
    }

    private void drawMoon(Canvas c, float cx, float cy, float r) {
        p.setShader(new RadialGradient(cx, cy, r * 3f, 0x55BFD4FF, 0x00BFD4FF, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r * 3f, p);
        p.setShader(null);
        p.setColor(0xFFF4F1E4);
        c.drawCircle(cx, cy, r, p);
        p.setColor(0x22000000);
        c.drawCircle(cx - r * 0.3f, cy - r * 0.2f, r * 0.2f, p);
        c.drawCircle(cx + r * 0.25f, cy + r * 0.3f, r * 0.14f, p);
        c.drawCircle(cx + r * 0.1f, cy - r * 0.45f, r * 0.1f, p);
    }

    private void drawStars(Canvas c, int w, int h, float t) {
        p.setColor(0xFFFFFFFF);
        for (int i = 0; i < starX.length; i++) {
            float tw = 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(t * 1.6f + starPhase[i]));
            p.setAlpha((int) (255 * tw));
            c.drawCircle(starX[i] * w, starY[i] * h, Ui.dp(getContext(), i % 5 == 0 ? 1.6f : 1f), p);
        }
        p.setAlpha(255);
    }

    private void drawClouds(Canvas c, int w, int h, float t) {
        boolean heavy = overcast() || rain() || storm() || snow();
        int far = heavy ? (day ? 0xCCB8C4D2 : 0xCC3A465A) : (day ? 0xE6FFFFFF : 0xB34A5878);
        int near = heavy ? (day ? 0xF2D6DEE8 : 0xF2485670) : (day ? 0xFFFFFFFF : 0xCC5E6C8C);
        if (storm()) {
            far = 0xE6352F4A;
            near = 0xF24A4262;
        }
        float s = Math.min(w, h);
        cloud(c, wrap(0.70f + t * 0.010f, w, s), h * 0.34f, s * 0.20f, far);
        cloud(c, wrap(0.15f + t * 0.014f, w, s), h * 0.22f, s * 0.15f, far);
        if (heavy) cloud(c, wrap(0.45f + t * 0.012f, w, s), h * 0.16f, s * 0.22f, far);
        cloud(c, wrap(0.55f + t * 0.020f, w, s), h * 0.44f, s * 0.24f, near);
        if (heavy) cloud(c, wrap(0.05f + t * 0.024f, w, s), h * 0.40f, s * 0.20f, near);
    }

    /** Horizontal position that drifts to the right and wraps around. */
    private static float wrap(float f, int w, float size) {
        float span = w + size * 4;
        return (f * w) % span - size * 2;
    }

    private void cloud(Canvas c, float x, float y, float r, int color) {
        p.setColor(color);
        c.drawCircle(x, y, r, p);
        c.drawCircle(x + r * 0.95f, y + r * 0.25f, r * 0.8f, p);
        c.drawCircle(x - r * 0.95f, y + r * 0.3f, r * 0.7f, p);
        c.drawCircle(x + r * 0.35f, y - r * 0.45f, r * 0.75f, p);
        rect.set(x - r * 1.6f, y + r * 0.1f, x + r * 1.75f, y + r * 0.95f);
        c.drawRoundRect(rect, r * 0.45f, r * 0.45f, p);
    }

    private void drawRain(Canvas c, int w, int h, float t, boolean heavy) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(Ui.dp(getContext(), heavy ? 1.6f : 1.2f));
        p.setColor(day ? 0xCCE3F1FF : 0xB39CC2FF);
        int n = heavy ? dropX.length : dropX.length * 2 / 3;
        float len = h * (heavy ? 0.09f : 0.06f);
        for (int i = 0; i < n; i++) {
            float y = ((dropY[i] + t * dropSpeed[i] * (heavy ? 1.1f : 0.8f)) % 1f) * (h * 0.75f) + h * 0.35f;
            float x = dropX[i] * w - (y / h) * w * 0.06f;
            c.drawLine(x, y, x - len * 0.25f, y + len, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private void drawSnow(Canvas c, int w, int h, float t) {
        p.setColor(0xF2FFFFFF);
        for (int i = 0; i < dropX.length; i += 2) {
            float y = ((dropY[i] + t * dropSpeed[i] * 0.18f) % 1f) * (h * 0.7f) + h * 0.3f;
            float x = dropX[i] * w + (float) Math.sin(t + i) * Ui.dp(getContext(), 6);
            c.drawCircle(x, y, Ui.dp(getContext(), 2f), p);
        }
    }

    private void drawFog(Canvas c, int w, int h, float t) {
        for (int i = 0; i < 4; i++) {
            float y = h * (0.35f + i * 0.17f);
            float dx = (float) Math.sin(t * 0.3f + i) * w * 0.06f;
            p.setColor(day ? 0x66FFFFFF : 0x44C8D0DA);
            rect.set(-w * 0.1f + dx + (i % 2) * w * 0.2f, y, w * 0.9f + dx, y + h * 0.07f);
            c.drawRoundRect(rect, h * 0.035f, h * 0.035f, p);
        }
    }

    private void drawLightning(Canvas c, int w, int h, float t) {
        float phase = t % 6f; // a flash every ~6 s
        if (phase > 0.35f) return;
        float a = phase < 0.1f || (phase > 0.2f && phase < 0.28f) ? 1f : 0.3f;
        p.setColor(alpha(0xFFFFFFFF, 0.25f * a));
        c.drawRect(0, 0, w, h, p);
        p.setColor(alpha(0xFFFFF3B0, a));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Ui.dp(getContext(), 2.2f));
        float x = w * 0.62f, y = h * 0.42f;
        android.graphics.Path bolt = new android.graphics.Path();
        bolt.moveTo(x, y);
        bolt.lineTo(x - w * 0.04f, y + h * 0.18f);
        bolt.lineTo(x + w * 0.02f, y + h * 0.18f);
        bolt.lineTo(x - w * 0.03f, y + h * 0.40f);
        c.drawPath(bolt, p);
        p.setStyle(Paint.Style.FILL);
    }

    private static int alpha(int color, float f) {
        int a = Math.round(((color >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, f)));
        return (a << 24) | (color & 0xFFFFFF);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        invalidate();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE) invalidate();
    }
}
