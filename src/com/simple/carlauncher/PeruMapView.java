package com.simple.carlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.location.Location;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Offline map of Peru, Tesla style: drawn from data bundled in the app (res/raw/peru_map.txt:
 * the 25 regions, the main highways and the towns), so it works with no internet at all.
 * The view follows the GPS position in real time: the car arrow stays low in the middle, the map
 * turns with the direction of travel (heading up) and is tilted in 3D. Today's route is drawn as a
 * blue trail. Drag to look around, pinch or +/− to zoom, {@link #recenter()} to follow again.
 */
public class PeruMapView extends View {

    interface Listener {
        /** Nearest town, e.g. "Cerca de Lima · 3,2 km", or null before the first fix. */
        void onPlace(String place);
    }

    private static final float TILT = 46f;
    private static final float MIN_SCALE = 0.04f, MAX_SCALE = 60f; // pixels per km, ×density

    private static final class Line {
        final float[] lon, lat;
        final int kind; // 0 region border, 1 main road, 2 other road

        Line(float[] lon, float[] lat, int kind) {
            this.lon = lon;
            this.lat = lat;
            this.kind = kind;
        }
    }

    private static final class Town {
        final String name;
        final int pop;
        final float lon, lat;

        Town(String name, int pop, float lon, float lat) {
            this.name = name;
            this.pop = pop;
            this.lon = lon;
            this.lat = lat;
        }
    }

    private final List<Line> regions = new ArrayList<>(), roads = new ArrayList<>();
    private final List<Town> towns = new ArrayList<>();
    private final List<double[]> trail = new ArrayList<>();
    private volatile boolean loaded;

    private final float d;
    private boolean dark = true;
    private final Paint bg = new Paint(), region = new Paint(Paint.ANTI_ALIAS_FLAG), border = new Paint(Paint.ANTI_ALIAS_FLAG),
            roadCase = new Paint(Paint.ANTI_ALIAS_FLAG), road2Case = new Paint(Paint.ANTI_ALIAS_FLAG), road = new Paint(Paint.ANTI_ALIAS_FLAG),
            road2 = new Paint(Paint.ANTI_ALIAS_FLAG), route = new Paint(Paint.ANTI_ALIAS_FLAG),
            routeGlow = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG),
            text = new Paint(Paint.ANTI_ALIAS_FLAG), halo = new Paint(Paint.ANTI_ALIAS_FLAG),
            arrow = new Paint(Paint.ANTI_ALIAS_FLAG), arrowEdge = new Paint(Paint.ANTI_ALIAS_FLAG),
            pulse = new Paint(Paint.ANTI_ALIAS_FLAG), grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float[] pt = new float[2];

    // View state.
    private double carLon = -77.03, carLat = -12.05, centerLon = carLon, centerLat = carLat;
    private boolean hasFix, follow = true;
    private float bearing, speed;
    private float scale = 3f; // px per km (before density)
    private Listener listener;

    private final ScaleGestureDetector pinch;
    private float lastX, lastY;
    private boolean dragging;

    public PeruMapView(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        region.setStyle(Paint.Style.FILL);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(1.2f * d);
        for (Paint p : new Paint[]{roadCase, road2Case, road, road2, route, routeGlow, grid}) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }
        roadCase.setStrokeWidth(7 * d);
        road2Case.setStrokeWidth(4.6f * d);
        road.setStrokeWidth(4.5f * d);
        road2.setStrokeWidth(2.6f * d);
        route.setStrokeWidth(6 * d);
        route.setColor(0xFF3E8BFF);
        routeGlow.setStrokeWidth(16 * d);
        routeGlow.setColor(0x403E8BFF);
        grid.setStrokeWidth(1 * d);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        halo.setTextAlign(Paint.Align.CENTER);
        halo.setTypeface(Typeface.DEFAULT_BOLD);
        halo.setStyle(Paint.Style.STROKE);
        halo.setStrokeWidth(3 * d);
        arrow.setColor(0xFFFFFFFF);
        arrowEdge.setStyle(Paint.Style.STROKE);
        arrowEdge.setStrokeWidth(2.5f * d);
        arrowEdge.setStrokeJoin(Paint.Join.ROUND);
        arrowEdge.setColor(0xFF3E8BFF);
        setDark(true);
        pinch = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector g) {
                zoomBy(g.getScaleFactor());
                return true;
            }
        });
        load(c);
    }

    void setListener(Listener l) {
        listener = l;
    }

    private boolean bare;
    private Paint edgeMask;
    private int maskW, maskH;
    private String meLabel = "Tu ubicación";

    /**
     * Mini map without a frame (home screen, v10): no background, thin grey streets and roads,
     * the day's route in orange and the edges fading into the screen behind it.
     */
    void setBare(boolean bare) {
        this.bare = bare;
        setDark(dark);
    }

    void setDark(boolean dark) {
        this.dark = dark;
        fade = null;
        if (bare) {
            int line = dark ? 0x2EFFFFFF : 0x2E1E283C, line2 = dark ? 0x52FFFFFF : 0x521E283C;
            bg.setColor(0x00000000);
            region.setColor(0x00000000);
            border.setColor(line);
            roadCase.setColor(0x00000000);
            road2Case.setColor(0x00000000);
            road.setColor(line2);
            road2.setColor(line);
            grid.setColor(dark ? 0x14FFFFFF : 0x141E283C);
            text.setColor(dark ? 0xFFF0F2F5 : 0xFF16191E);
            halo.setColor(0x00000000);
            dot.setColor(dark ? 0x99FFFFFF : 0x99000000);
            route.setColor(0xD9FF7A1A);
            routeGlow.setColor(0x00000000);
            arrowEdge.setColor(0xFFFF7A1A);
            invalidate();
            return;
        }
        // Waze-like colours: navy at night, warm light grey by day; main roads in yellow.
        if (dark) {
            bg.setColor(0xFF0F1A28);
            region.setColor(0xFF1D2A3B);
            border.setColor(0xFF2E4258);
            roadCase.setColor(0xFF13202F);
            road.setColor(0xFFE0A93E);
            road2.setColor(0xFF4A6280);
            road2Case.setColor(0xFF13202F);
            grid.setColor(0x0FFFFFFF);
            text.setColor(0xFFC3D0E0);
            halo.setColor(0xFF1D2A3B);
            dot.setColor(0xFFC3D0E0);
        } else {
            bg.setColor(0xFFA9D3F5);
            region.setColor(0xFFF3F0EA);
            border.setColor(0xFFD3CCC0);
            roadCase.setColor(0xFFE3B440);
            road.setColor(0xFFFFD25E);
            road2.setColor(0xFFFFFFFF);
            road2Case.setColor(0xFFCFC8BC);
            grid.setColor(0x10000000);
            text.setColor(0xFF4F5866);
            halo.setColor(0xFFF3F0EA);
            dot.setColor(0xFF6B7482);
        }
        route.setColor(0xFF33CCFF);
        routeGlow.setColor(0x4D33CCFF);
        arrowEdge.setColor(0xFF1AA7E8);
        invalidate();
    }

    // ---------- Data ----------

    private void load(Context c) {
        new Thread(() -> {
            List<Line> rg = new ArrayList<>(), rd = new ArrayList<>();
            List<Town> tw = new ArrayList<>();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(
                    c.getResources().openRawResource(R.raw.peru_map), "UTF-8"))) {
                String s;
                while ((s = r.readLine()) != null) {
                    if (s.length() < 3) continue;
                    char t = s.charAt(0);
                    if (t == 'C') {
                        String[] p = s.substring(1).split(";");
                        String[] ll = p[2].split(",");
                        tw.add(new Town(p[0], Integer.parseInt(p[1]),
                                Integer.parseInt(ll[0]) / 10000f, Integer.parseInt(ll[1]) / 10000f));
                        continue;
                    }
                    int semi = s.indexOf(';');
                    String[] pts = s.substring(semi + 1).split(" ");
                    float[] lon = new float[pts.length], lat = new float[pts.length];
                    for (int i = 0; i < pts.length; i++) {
                        int comma = pts[i].indexOf(',');
                        lon[i] = Integer.parseInt(pts[i].substring(0, comma)) / 10000f;
                        lat[i] = Integer.parseInt(pts[i].substring(comma + 1)) / 10000f;
                    }
                    if (t == 'D') rg.add(new Line(lon, lat, 0));
                    else rd.add(new Line(lon, lat, s.charAt(1) == '1' ? 1 : 2));
                }
            } catch (Exception e) {
                android.util.Log.w("PeruMap", "map data", e);
            }
            new Handler(Looper.getMainLooper()).post(() -> {
                regions.addAll(rg);
                roads.addAll(rd);
                towns.addAll(tw);
                loaded = true;
                notifyPlace();
                invalidate();
            });
        }).start();
    }

    // ---------- Position ----------

    void setLocation(Location l) {
        carLon = l.getLongitude();
        carLat = l.getLatitude();
        hasFix = true;
        if (l.hasBearing() && speed > 5) bearing = l.getBearing();
        double[] last = trail.isEmpty() ? null : trail.get(trail.size() - 1);
        if (last == null || km(last[0], last[1], carLon, carLat) > 0.02) {
            trail.add(new double[]{carLon, carLat});
            if (trail.size() > 4000) trail.remove(0);
        }
        if (follow) {
            centerLon = carLon;
            centerLat = carLat;
        }
        notifyPlace();
        invalidate();
    }

    void setSpeed(float kmh) {
        speed = kmh;
    }

    void zoomIn() {
        zoomBy(1.6f);
    }

    void zoomOut() {
        zoomBy(1 / 1.6f);
    }

    void recenter() {
        follow = true;
        centerLon = carLon;
        centerLat = carLat;
        invalidate();
    }

    /** Whole Peru on screen. */
    void showPeru() {
        follow = false;
        centerLon = -75.0;
        centerLat = -9.4;
        bearing = 0;
        scale = Math.max(MIN_SCALE, getHeight() / d / 1300f);
        invalidate();
    }

    private void zoomBy(float f) {
        scale = Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale * f));
        invalidate();
    }

    private static double km(double lon1, double lat1, double lon2, double lat2) {
        double kx = 111.32 * Math.cos(Math.toRadians((lat1 + lat2) / 2));
        double dx = (lon2 - lon1) * kx, dy = (lat2 - lat1) * 110.57;
        return Math.sqrt(dx * dx + dy * dy);
    }

    private void notifyPlace() {
        if (listener == null || !loaded || !hasFix) return;
        Town best = null;
        double bd = 1e9;
        for (Town t : towns) {
            double k = km(carLon, carLat, t.lon, t.lat) / Math.max(1, Math.log10(Math.max(10, t.pop)) - 3);
            if (k < bd) {
                bd = k;
                best = t;
            }
        }
        if (best == null) return;
        double dist = km(carLon, carLat, best.lon, best.lat);
        listener.onPlace(dist < 2 ? "En " + best.name
                : "Cerca de " + best.name + " · " + String.format(new Locale("es", "PE"), "%.1f km", dist).replace('.', ','));
    }

    // ---------- Touch ----------

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (bare) return super.onTouchEvent(e); // mini map: a plain tap
        pinch.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = e.getX();
                lastY = e.getY();
                dragging = false;
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (pinch.isInProgress() || e.getPointerCount() > 1) return true;
                float dx = e.getX() - lastX, dy = e.getY() - lastY;
                if (!dragging && Math.hypot(dx, dy) < 8 * d) return true;
                dragging = true;
                follow = false;
                lastX = e.getX();
                lastY = e.getY();
                // Screen movement back to map movement (undo the rotation; the tilt roughly doubles depth).
                double b = Math.toRadians(bearing);
                float mx = (float) (dx * Math.cos(b) - dy * 1.6f * Math.sin(b));
                float my = (float) (dx * Math.sin(b) + dy * 1.6f * Math.cos(b));
                float pxKm = scale * d;
                centerLon -= mx / pxKm / (111.32 * Math.cos(Math.toRadians(centerLat)));
                centerLat += my / pxKm / 110.57;
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
                if (!dragging && !pinch.isInProgress()) performClick();
                return true;
            default:
                return true;
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    // ---------- Drawing ----------

    private float ax, ay; // anchor: where the car (or the centre) sits on screen
    private double cLon, cLat, cosLat;
    private float pxKm, sinB, cosB;

    /** Map coordinates → flat screen coordinates (before the 3D tilt), heading up. */
    private void project(double lon, double lat, float[] out) {
        float x = (float) ((lon - cLon) * 111.32 * cosLat) * pxKm;
        float y = (float) (-(lat - cLat) * 110.57) * pxKm;
        float fx = x * cosB - y * sinB, fy = x * sinB + y * cosB;
        // 3D tilt with perspective: points ahead of the car recede towards the horizon.
        fy = Math.min(fy, depth * 0.7f / tiltSin);
        float z = -fy * tiltSin, f = depth / (depth + z);
        out[0] = ax + fx * f;
        out[1] = ay + fy * tiltCos * f;
    }

    private static final float tiltSin = (float) Math.sin(Math.toRadians(TILT)), tiltCos = (float) Math.cos(Math.toRadians(TILT));
    private float depth;

    private void buildPath(Line l) {
        path.reset();
        for (int i = 0; i < l.lon.length; i++) {
            project(l.lon[i], l.lat[i], pt);
            if (i == 0) path.moveTo(pt[0], pt[1]);
            else path.lineTo(pt[0], pt[1]);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        int layer = -1;
        if (bare) layer = c.saveLayer(0, 0, w, h, null);
        else c.drawRect(0, 0, w, h, bg);
        ax = bare ? w * 0.3f : w / 2f;
        ay = bare ? h * 0.66f : h * 0.70f;
        cLon = centerLon;
        cLat = centerLat;
        cosLat = Math.cos(Math.toRadians(cLat));
        pxKm = scale * d;
        double b = Math.toRadians(-bearing);
        sinB = (float) Math.sin(b);
        cosB = (float) Math.cos(b);

        depth = Math.max(w, h) * 1.1f;
        // A faint grid on the ground gives the plane depth even where there is little data.
        float g = 1f / pxKm * Math.max(48 * d, pxKm * (scale > 2 ? 1 : 10)); // grid step in km
        double gLon = g / (111.32 * cosLat), gLat = g / 110.57;
        double bLon = Math.floor(cLon / gLon) * gLon, bLat = Math.floor(cLat / gLat) * gLat;
        for (int i = -14; i <= 14; i++) {
            path.reset();
            project(bLon + i * gLon, bLat - 14 * gLat, pt);
            path.moveTo(pt[0], pt[1]);
            project(bLon + i * gLon, bLat + 30 * gLat, pt);
            path.lineTo(pt[0], pt[1]);
            project(bLon - 14 * gLon, bLat + i * gLat, pt);
            path.moveTo(pt[0], pt[1]);
            project(bLon + 14 * gLon, bLat + i * gLat, pt);
            path.lineTo(pt[0], pt[1]);
            c.drawPath(path, grid);
        }
        if (loaded) {
            for (Line l : regions) {
                buildPath(l);
                path.close();
                c.drawPath(path, region);
                c.drawPath(path, border);
            }
            for (Line l : roads) {
                if (l.kind != 2) continue;
                buildPath(l);
                c.drawPath(path, road2Case);
                c.drawPath(path, road2);
            }
            for (Line l : roads) {
                if (l.kind != 1) continue;
                buildPath(l);
                c.drawPath(path, roadCase);
                c.drawPath(path, road);
            }
        }
        if (trail.size() > 1) {
            path.reset();
            for (int i = 0; i < trail.size(); i++) {
                double[] p = trail.get(i);
                project(p[0], p[1], pt);
                if (i == 0) path.moveTo(pt[0], pt[1]);
                else path.lineTo(pt[0], pt[1]);
            }
            if (hasFix) {
                project(carLon, carLat, pt);
                path.lineTo(pt[0], pt[1]);
            }
            c.drawPath(path, routeGlow);
            c.drawPath(path, route);
        }

        // Town names stay upright.
        if (loaded && !bare) {
            float minPop = scale > 8 ? 0 : scale > 2 ? 20000 : scale > 0.5f ? 100000 : 400000;
            text.setTextSize(11 * d);
            halo.setTextSize(11 * d);
            for (Town t : towns) {
                if (t.pop < minPop) continue;
                project(t.lon, t.lat, pt);
                if (pt[0] < -50 || pt[0] > w + 50 || pt[1] < h * 0.12f || pt[1] > h + 20) continue;
                c.drawCircle(pt[0], pt[1], 2.5f * d, dot);
                c.drawText(t.name, pt[0], pt[1] - 6 * d, halo);
                c.drawText(t.name, pt[0], pt[1] - 6 * d, text);
            }
        }

        if (bare) {
            // Mini map: an orange dot with a soft halo and "Tu ubicación" beside it.
            project(carLon, carLat, pt);
            float x = pt[0], y = pt[1];
            pulse.setColor(0x38FF7A1A);
            c.drawCircle(x, y, 11 * d, pulse);
            pulse.setColor(0xFFFFFFFF);
            c.drawCircle(x, y, 7 * d, pulse);
            pulse.setColor(hasFix ? 0xFFFF7A1A : 0xFF9AA0A8);
            c.drawCircle(x, y, 5 * d, pulse);
            text.setTextSize(11 * d);
            text.setTextAlign(Paint.Align.LEFT);
            c.drawText(hasFix ? meLabel : "Buscando GPS…", x + 16 * d, y + 4 * d, text);
            text.setTextAlign(Paint.Align.CENTER);
        }
        // The car: arrow at its position (pointing up = direction of travel).
        if (hasFix && !bare) {
            project(carLon, carLat, pt);
            float x = pt[0], y = pt[1];
            if (x > -20 && x < w + 20 && y > -20 && y < h + 20) {
                pulse.setColor(0x333E8BFF);
                c.drawCircle(x, y, 26 * d, pulse);
                pulse.setColor(0x553E8BFF);
                c.drawCircle(x, y, 15 * d, pulse);
                float s = 13 * d;
                path.reset();
                path.moveTo(x, y - s);
                path.lineTo(x + s * 0.8f, y + s * 0.95f);
                path.lineTo(x, y + s * 0.45f);
                path.lineTo(x - s * 0.8f, y + s * 0.95f);
                path.close();
                c.drawPath(path, arrow);
                c.drawPath(path, arrowEdge);
            }
        }

        // Fade the top into the background, like a horizon.
        if (fade == null || fadeH != h) {
            fadeH = h;
            fade = new Paint();
            fade.setShader(new android.graphics.LinearGradient(0, 0, 0, h * 0.3f,
                    bg.getColor(), bg.getColor() & 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP));
        }
        if (bare) {
            // Edges fade out: an oval mask, solid in the middle.
            if (edgeMask == null || maskW != w || maskH != h) {
                maskW = w;
                maskH = h;
                edgeMask = new Paint(Paint.ANTI_ALIAS_FLAG);
                edgeMask.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN));
                android.graphics.RadialGradient rg = new android.graphics.RadialGradient(0, 0, 1,
                        new int[]{0xFF000000, 0xFF000000, 0x00000000}, new float[]{0f, 0.6f, 1f},
                        android.graphics.Shader.TileMode.CLAMP);
                android.graphics.Matrix m = new android.graphics.Matrix();
                m.setScale(w * 0.62f, h * 0.75f);
                m.postTranslate(w * 0.52f, h * 0.55f);
                rg.setLocalMatrix(m);
                edgeMask.setShader(rg);
            }
            c.drawRect(0, 0, w, h, edgeMask);
            c.restoreToCount(layer);
            return;
        }
        c.drawRect(0, 0, w, h * 0.3f, fade);
    }

    private Paint fade;
    private int fadeH;
}
