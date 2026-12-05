package com.simple.carlauncher;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

import java.util.Calendar;
import java.util.Locale;

/**
 * Home screen v10, photo in the centre (approved sketch). Laid out on a 1280-dp design width and
 * scaled to the screen. Left: greeting and the live weather (animated sky, feels like, rain, UV,
 * next hours, driving tip) over the music card. Centre: the Sorento photo with the Peruvian plate
 * on the front bumper and a soft floor reflection. Right: the compact "HOY" card (km today, time
 * moving, SOAT, revisión técnica, maintenance) and a frameless offline mini map. Bottom: the long
 * speed line to the right edge and the full-width icon bar. Day and night looks.
 */
public class MainActivity extends Activity implements NowPlaying.Listener {

    private static final String EQ = "com.nwd.audioset/.home_horizontalActivity";
    private static final String SETTINGS = "com.android.car.setting/.home_horizontalActivity";

    private static final long WEATHER_EVERY_MS = 15 * 60 * 1000;

    private final Handler handler = new Handler();
    private NowPlaying nowPlaying;

    // Home palette (day or night).
    private boolean dark;
    private int txt, sub, sep, glass0, glass1, glassLine, sheen, chipBg;

    private TextView greeting, nameLine, askLine, weatherTemp, weatherDesc, weatherCity, weatherTip, docAlert, placeLine;
    private final TextView[] weatherChips = new TextView[3], statLabel = new TextView[3], statValue = new TextView[3];
    private LinearLayout hours;
    private WeatherSkyView sky;
    private TextView hKm, hTime, hSoat, hRt, hOil;
    private PlateView plateView;
    private MirrorView mirror;
    private ImageView car, carLights;
    private boolean hasLightsImage;
    private TextView themePill;
    private boolean createdDark;
    private String createdProfile;
    private long lastWeatherFetch;

    /** Headlights: null = automatic (car lights or night by the clock), otherwise the driver's choice. */
    private Boolean lightsManual;
    private boolean lightsAutoLast;

    private ImageView playBtn, sourceIcon;
    private TextView songTitle, songArtist;
    private LinearLayout musicApps;
    private LevelBar progress;

    private static final long GPS_STALE_MS = 5000;
    private CurveSpeedView gauge;
    private PeruMapView map;
    private Location lastGps;
    private long lastGpsAt = -GPS_STALE_MS;

    private String profileStamp() {
        return Profile.name(this) + "|" + Profile.carPhotoFile(this).lastModified();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        dark = Ui.isDark(this);
        if (dark) {
            txt = 0xFFF1F3F7; sub = 0x99E1E8F2; sep = 0x14FFFFFF;
            glass0 = 0x17FFFFFF; glass1 = 0x0AFFFFFF; glassLine = 0x1FFFFFFF; sheen = 0x24FFFFFF; chipBg = 0x1AFFFFFF;
        } else {
            txt = 0xFF15181D; sub = 0x8C191E28; sep = 0x1414203A;
            glass0 = 0xA6FFFFFF; glass1 = 0x80FFFFFF; glassLine = 0xE6FFFFFF; sheen = 0xF2FFFFFF; chipBg = 0x8CFFFFFF;
        }

        ScaledFrame frame = new ScaledFrame(this);
        frame.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, dark
                ? new int[]{0xFF141821, 0xFF0A0C11, 0xFF050608} : new int[]{0xFFF7F8FA, 0xFFECEFF3, 0xFFDFE4EA}));
        FrameLayout root = new FrameLayout(this);
        root.setClipChildren(false);
        addGlow(root, Gravity.TOP | Gravity.END, 520, dark ? 0x29FF7A1A : 0x47FFB070);
        addGlow(root, Gravity.BOTTOM | Gravity.START, 480, dark ? 0x292E6BFF : 0x385AA0FF);

        // Design coordinates (dp on a 1280-wide screen), as in the approved sketch.
        root.addView(buildTopBar(), at(20, 10, 1240, 36));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.kia_logo);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (!dark) logo.setColorFilter(0xFF000000, PorterDuff.Mode.SRC_IN);
        logo.setAlpha(0.92f);
        logo.setContentDescription("KIA");
        root.addView(logo, at(640 - 44, 14, 88, 26));

        root.addView(buildWeatherCard(), at(16, 56, 284, 418));
        buildCarArea(root);
        root.addView(buildHoyCard(), at(1100, 56, 168, 312));
        root.addView(buildMiniMap(), at(950, 378, 330, 116));
        root.addView(buildMusicCard(), fromBottom(16, 76, 350, 158));

        gauge = new CurveSpeedView(this);
        gauge.setDark(dark);
        gauge.setOnClickListener(v -> fixGps());
        root.addView(gauge, fromBottom(390, 100, 880, 120));

        root.addView(buildDock(), fromBottom(0, 0, 1280, 64));
        frame.addView(root);
        setContentView(frame);

        nowPlaying = NowPlaying.get(this);
        createdDark = dark;
        createdProfile = profileStamp();
        lightsAutoLast = lightsAuto();
        // Shared installs: ask for name, car photo and permissions on first start.
        if (!Profile.isSetupDone(this) && Profile.bundledCar(this, false) == 0) {
            startActivity(new Intent(this, SetupActivity.class));
        }
        if (Profile.isNwd(this)) startService(new Intent(this, VolumeOverlay.class));
        // Greet when the launcher opens (not when it is only recreated for a theme change).
        startService(new Intent(this, GreeterService.class)
                .putExtra(GreeterService.EXTRA_GREET_NOW, savedInstanceState == null));
        startService(new Intent(this, Odometer.class));
        startService(new Intent(this, WifiKeeper.class));
        if (savedInstanceState == null) SplashActivity.show(this);
    }

    private FrameLayout.LayoutParams at(int x, int y, int w, int h) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(w), dp(h), Gravity.TOP | Gravity.START);
        lp.leftMargin = dp(x);
        lp.topMargin = dp(y);
        return lp;
    }

    /** Anchored to the bottom, so taller screens (1024 × 600) only add room in the middle. */
    private FrameLayout.LayoutParams fromBottom(int x, int bottom, int w, int h) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(w), dp(h), Gravity.BOTTOM | Gravity.START);
        lp.leftMargin = dp(x);
        lp.bottomMargin = dp(bottom);
        return lp;
    }

    /** Text in dp, so the system font size cannot push the fixed layout out of place. */
    private TextView tx(CharSequence s, float size, int color) {
        TextView tv = Ui.text(this, s, size, color);
        tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, size);
        tv.setIncludeFontPadding(false);
        return tv;
    }

    private TextView bold(TextView tv) {
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private TextView label(String s) {
        TextView tv = bold(left(tx(s, 10, sub)));
        tv.setLetterSpacing(0.2f);
        return tv;
    }

    private void addGlow(FrameLayout root, int gravity, int sizeDp, int color) {
        View v = new View(this);
        GradientDrawable g = new GradientDrawable();
        g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g.setColors(new int[]{color, color & 0x00FFFFFF});
        g.setGradientRadius(dp(sizeDp) / 2f);
        v.setBackground(g);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(sizeDp), dp(sizeDp), gravity);
        int off = -dp(sizeDp) / 4;
        lp.setMargins(off, off, off, off);
        root.addView(v, lp);
    }

    /** Gloss glass panel: translucent fill, a soft thin edge and a bright band on the upper half. */
    private Drawable glassBg(float[] radii) {
        GradientDrawable base = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{glass0, glass1});
        base.setCornerRadii(radii);
        base.setStroke(dp(1), glassLine);
        GradientDrawable gloss = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{dark ? 0x12FFFFFF : 0x8CFFFFFF, 0x00FFFFFF, 0x00FFFFFF});
        gloss.setCornerRadii(radii);
        return new LayerDrawable(new Drawable[]{base, gloss});
    }

    private float[] radii(int tl, int tr, int br, int bl) {
        return new float[]{dp(tl), dp(tl), dp(tr), dp(tr), dp(br), dp(br), dp(bl), dp(bl)};
    }

    private <T extends View> T glass(T v, int radius) {
        v.setBackground(glassBg(radii(radius, radius, radius, radius)));
        v.setElevation(dp(dark ? 6 : 3));
        return v;
    }

    private GradientDrawable chip(int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(radius));
        g.setColor(chipBg);
        g.setStroke(dp(1), glassLine);
        return g;
    }

    // ---------- Top bar: time, date, SOAT alert, Wi-Fi, Bluetooth, theme ----------

    private View buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextClock time = new TextClock(this);
        time.setFormat12Hour("h:mm a");
        time.setFormat24Hour("H:mm");
        time.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 19);
        time.setTextColor(txt);
        time.setTypeface(Typeface.DEFAULT_BOLD);
        bar.addView(time);
        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEEE d 'de' MMMM");
        date.setFormat24Hour("EEEE d 'de' MMMM");
        date.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        date.setTextColor(sub);
        date.setPadding(dp(14), 0, 0, 0);
        bar.addView(date);
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        // SOAT / revisión técnica about to expire: an orange (or red) pill; touch opens the papers.
        docAlert = bold(tx("", 10.5f, Color.WHITE));
        docAlert.setPadding(dp(10), dp(5), dp(12), dp(5));
        docAlert.setCompoundDrawablePadding(dp(5));
        docAlert.setElevation(dp(3));
        Ui.pressable(docAlert, 0.94f);
        docAlert.setOnClickListener(v -> startActivity(new Intent(this, DocsActivity.class)));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-2, -2);
        alp.rightMargin = dp(10);
        bar.addView(docAlert, alp);

        bar.addView(barIcon(R.drawable.ic_wifi, "WiFi", this::openWifi), new LinearLayout.LayoutParams(dp(30), dp(30)));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(30), dp(30));
        blp.setMargins(dp(4), 0, dp(10), 0);
        bar.addView(barIcon(R.drawable.ic_bluetooth, "Bluetooth", this::openBluetooth), blp);
        themePill = bold(tx("", 10.5f, txt));
        themePill.setLetterSpacing(0.08f);
        themePill.setPadding(dp(12), dp(6), dp(12), dp(6));
        themePill.setBackground(chip(14));
        Ui.pressable(themePill, 0.94f);
        themePill.setOnClickListener(v -> cycleTheme());
        bar.addView(themePill);
        updateThemePill();
        return bar;
    }

    private ImageView barIcon(int icon, String name, Runnable action) {
        ImageView iv = new ImageView(this);
        iv.setImageResource(icon);
        iv.setColorFilter(sub);
        iv.setContentDescription(name);
        iv.setPadding(dp(6), dp(6), dp(6), dp(6));
        Ui.pressable(iv, 0.85f);
        iv.setOnClickListener(v -> action.run());
        return iv;
    }

    private void updateGreeting() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String g = h < 5 ? "BUENAS NOCHES" : h < 12 ? "BUENOS DÍAS" : h < 19 ? "BUENAS TARDES" : "BUENAS NOCHES";
        greeting.setText(g);
        nameLine.setText(Profile.name(this));
        askLine.setText(h >= 19 || h < 5 ? "¿A dónde vamos esta noche?" : "¿A dónde vamos hoy?");
    }

    // ---------- Left: greeting and the live weather ----------

    private View buildWeatherCard() {
        LinearLayout card = glass(new LinearLayout(this), 20);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(12));
        greeting = label("");
        card.addView(greeting);
        nameLine = bold(left(tx("", 28, txt)));
        nameLine.setLetterSpacing(-0.01f);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
        nl.topMargin = dp(4);
        card.addView(nameLine, nl);
        askLine = left(tx("", 12.5f, sub));
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, -2);
        al.topMargin = dp(4);
        card.addView(askLine, al);

        // Animated sky with the current weather on top.
        FrameLayout skyBox = new FrameLayout(this);
        skyBox.setClipToOutline(true);
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(16));
        shape.setColor(0xFF000000);
        skyBox.setBackground(shape);
        skyBox.setElevation(dp(4));
        sky = new WeatherSkyView(this);
        skyBox.addView(sky, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout now = new LinearLayout(this);
        now.setOrientation(LinearLayout.VERTICAL);
        now.setPadding(dp(14), dp(10), dp(14), 0);
        weatherTemp = left(tx("--°", 40, Color.WHITE));
        weatherTemp.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        weatherTemp.setShadowLayer(dp(4), 0, dp(1), 0x59000000);
        now.addView(weatherTemp);
        weatherDesc = bold(left(tx("Cargando el clima…", 13, Color.WHITE)));
        weatherDesc.setShadowLayer(dp(4), 0, dp(1), 0x59000000);
        weatherDesc.setPadding(0, dp(4), 0, 0);
        now.addView(weatherDesc);
        weatherCity = left(tx("", 10, 0xE6FFFFFF));
        weatherCity.setShadowLayer(dp(4), 0, dp(1), 0x59000000);
        weatherCity.setPadding(0, dp(2), 0, 0);
        now.addView(weatherCity);
        skyBox.addView(now, new FrameLayout.LayoutParams(-1, -2));
        LinearLayout chips = new LinearLayout(this);
        for (int i = 0; i < 3; i++) {
            TextView c = bold(tx("", 10, Color.WHITE));
            c.setPadding(0, dp(3), 0, dp(3));
            GradientDrawable cb = new GradientDrawable();
            cb.setCornerRadius(dp(8));
            cb.setColor(0x38FFFFFF);
            cb.setStroke(dp(1), 0x4DFFFFFF);
            c.setBackground(cb);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) cl.leftMargin = dp(5);
            chips.addView(c, cl);
            weatherChips[i] = c;
        }
        FrameLayout.LayoutParams chl = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        chl.setMargins(dp(10), 0, dp(10), dp(8));
        skyBox.addView(chips, chl);
        Ui.pressable(skyBox, 0.98f);
        skyBox.setOnClickListener(v -> fetchWeather(true));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, dp(132));
        sl.topMargin = dp(12);
        card.addView(skyBox, sl);

        // Feels like, rain, UV (or wind at night), each on its own line.
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = dp(10);
        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < 3; i++) {
            if (i > 0) stats.addView(line(), new LinearLayout.LayoutParams(-1, dp(1)));
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, dp(6), 0, dp(6));
            statLabel[i] = left(tx("", 12.5f, sub));
            r.addView(statLabel[i], new LinearLayout.LayoutParams(0, -2, 1f));
            statValue[i] = bold(tx("—", 12.5f, txt));
            r.addView(statValue[i]);
            stats.addView(r);
        }
        card.addView(stats, sp);
        card.addView(line(), new LinearLayout.LayoutParams(-1, dp(1)));

        hours = new LinearLayout(this);
        hours.setPadding(0, dp(6), 0, 0);
        card.addView(hours, new LinearLayout.LayoutParams(-1, -2));
        weatherTip = bold(left(tx("", 11, Ui.ACCENT)));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
        tl.topMargin = dp(6);
        card.addView(weatherTip, tl);
        return card;
    }

    private View line() {
        View v = new View(this);
        v.setBackgroundColor(sep);
        return v;
    }

    // ---------- Centre: the Sorento with its plate on the front bumper ----------

    /** Front three-quarter photo 800 × 451; the plate goes on the bumper below the grille. */
    private static final float PHOTO_RATIO = 451f / 800f, PLATE_X = 0.157f, PLATE_Y = 0.612f, PLATE_W = 0.114f;

    private void buildCarArea(FrameLayout root) {
        int cw = 580, ch = Math.round(cw * PHOTO_RATIO);

        // Soft shadow on the floor.
        View floor = new View(this);
        GradientDrawable fg = new GradientDrawable();
        fg.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        fg.setColors(new int[]{dark ? 0xBF000000 : 0x59283246, 0x00000000});
        fg.setGradientRadius(dp(300));
        floor.setBackground(fg);
        floor.setScaleY(46f / 600f);
        root.addView(floor, at(340, 335 - 300, 600, 600));

        mirror = new MirrorView(this);
        root.addView(mirror, at(350, 62 + ch + 3 - 0, cw, ch));

        FrameLayout carBox = buildCar();
        root.addView(carBox, at(350, 62, cw, ch));

        TextView model = tx(spaced(Profile.MODEL), 12, sub);
        model.setTypeface(Typeface.DEFAULT_BOLD);
        model.setLetterSpacing(0.6f);
        root.addView(model, at(350, 414, cw, 20));
    }

    private FrameLayout buildCar() {
        FrameLayout carBox = new FrameLayout(this);
        carBox.setClipChildren(false);
        car = new ImageView(this);
        car.setScaleType(ImageView.ScaleType.FIT_CENTER);
        carLights = new ImageView(this);
        carLights.setScaleType(ImageView.ScaleType.FIT_CENTER);
        carLights.setAlpha(0f);
        Bitmap own = Profile.carPhoto(this);
        int front = getResources().getIdentifier("sorento_front", "drawable", getPackageName());
        int frontLights = getResources().getIdentifier("sorento_front_lights", "drawable", getPackageName());
        int bundled = Profile.bundledCar(this, false), bundledLights = Profile.bundledCar(this, true);
        boolean plateFits = false;
        if (own != null) {
            car.setImageBitmap(own);
        } else if (front != 0 && bundled != 0) {
            car.setImageResource(front);
            if (frontLights != 0) {
                carLights.setImageResource(frontLights);
                hasLightsImage = true;
            }
            plateFits = true;
        } else if (bundled != 0) {
            car.setImageResource(bundled);
            if (bundledLights != 0) {
                carLights.setImageResource(bundledLights);
                hasLightsImage = true;
            }
        } else {
            car.setImageResource(R.drawable.ic_car);
            car.setColorFilter(dark ? 0x40FFFFFF : 0x40000000);
        }
        mirror.setImage(car.getDrawable());
        carBox.addView(car, new FrameLayout.LayoutParams(-1, -1));
        carBox.addView(carLights, new FrameLayout.LayoutParams(-1, -1));

        // The Peruvian plate, as if mounted on the front bumper (turned with the car).
        plateView = new PlateView(this);
        if (plateFits) {
            int cw = 580, ch = Math.round(cw * PHOTO_RATIO);
            int pw = Math.round(cw * PLATE_W), ph = pw / 2;
            FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(dp(pw), dp(ph), Gravity.TOP | Gravity.START);
            pl.leftMargin = dp(Math.round(cw * PLATE_X - pw / 2f));
            pl.topMargin = dp(Math.round(ch * PLATE_Y - ph / 2f));
            plateView.setCameraDistance(dp(300) * 8f);
            plateView.setRotationY(-22);
            plateView.setRotation(4);
            if (dark) plateView.setAlpha(0.9f);
            plateView.setOnClickListener(v -> startActivity(new Intent(this, DocsActivity.class)));
            carBox.addView(plateView, pl);
        }

        // Touch: headlights on / off. Long press: profile (name, car photo).
        carBox.setOnClickListener(v -> {
            lightsManual = !lightsShown();
            showCarLights(lightsManual, true);
        });
        carBox.setOnLongClickListener(v -> {
            startActivity(new Intent(this, SetupActivity.class));
            return true;
        });
        return carBox;
    }

    private static String spaced(String s) {
        StringBuilder b = new StringBuilder();
        for (char ch : s.toCharArray()) b.append(b.length() == 0 ? "" : " ").append(ch);
        return b.toString();
    }

    // ---------- Right: compact "HOY" card and the frameless mini map ----------

    private View buildHoyCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor(dark ? 0x0FFFFFFF : 0xD1FFFFFF);
        bg.setStroke(dp(1), dark ? 0x14FFFFFF : 0x0F141E32);
        card.setBackground(bg);
        card.setElevation(dp(dark ? 4 : 2));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        TextView t = label("HOY");
        t.setLetterSpacing(0.3f);
        head.addView(t);
        View dot = new View(this);
        dot.setBackground(Ui.circle(Ui.ACCENT));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(7), dp(7));
        dl.leftMargin = dp(6);
        head.addView(dot, dl);
        card.addView(head, new LinearLayout.LayoutParams(-1, -2));

        hKm = hoyRow(card, "RUTA DE HOY", false, null);
        hTime = hoyRow(card, "EN MOVIMIENTO", true, null);
        hSoat = hoyRow(card, "VENCE EL SOAT", true, () -> startActivity(new Intent(this, DocsActivity.class)));
        hRt = hoyRow(card, "REVISIÓN TÉCNICA", true, () -> startActivity(new Intent(this, DocsActivity.class)));
        hOil = hoyRow(card, "MANTENIMIENTO EN", true, () -> startActivity(new Intent(this, OilActivity.class)));
        return card;
    }

    /** One right-aligned figure with its small caption; the rows share the card's height evenly. */
    private TextView hoyRow(LinearLayout card, String caption, boolean divider, Runnable action) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        TextView v = bold(tx("—", 21, txt));
        v.setGravity(Gravity.END);
        r.addView(v, new LinearLayout.LayoutParams(-1, -2));
        TextView c = bold(tx(caption, 8, sub));
        c.setGravity(Gravity.END);
        c.setLetterSpacing(0.1f);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.topMargin = dp(3);
        r.addView(c, cl);
        if (action != null) {
            Ui.pressable(r, 0.97f);
            r.setOnClickListener(x -> action.run());
        }
        if (divider) card.addView(line(), new LinearLayout.LayoutParams(-1, dp(1)));
        card.addView(r, new LinearLayout.LayoutParams(-1, 0, 1f));
        return v;
    }

    private View buildMiniMap() {
        FrameLayout box = new FrameLayout(this);
        map = new PeruMapView(this);
        map.setBare(true);
        map.setDark(dark);
        map.setListener(place -> placeLine.setText(place == null ? "" : place));
        map.setContentDescription("Mapa sin conexión: toca para navegar");
        map.setOnClickListener(v -> openNavigation());
        box.addView(map, new FrameLayout.LayoutParams(-1, -1));
        TextView t = label("MAPA OFFLINE");
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 9.5f);
        t.setLetterSpacing(0.1f);
        FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
        tl.setMargins(dp(16), dp(10), 0, 0);
        box.addView(t, tl);
        placeLine = tx("", 10, sub);
        placeLine.setGravity(Gravity.END);
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(dp(220), -2, Gravity.BOTTOM | Gravity.END);
        pl.setMargins(0, 0, dp(24), dp(9));
        box.addView(placeLine, pl);
        return box;
    }

    private void tint(View bar, int color) {
        ((GradientDrawable) bar.getBackground()).setColor(color);
    }

    /** "42,6" bold with "km" small and grey beside it. */
    private CharSequence withUnit(String value, String unit) {
        SpannableStringBuilder sb = new SpannableStringBuilder(value);
        if (unit.isEmpty()) return sb;
        int s = sb.length();
        sb.append(" ").append(unit);
        sb.setSpan(new AbsoluteSizeSpan(10, true), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new ForegroundColorSpan(sub), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new android.text.style.StyleSpan(Typeface.NORMAL), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    private void updateStats() {
        plateView.setPlate(Docs.plate(this));
        float km = Odometer.todayKm(this);
        hKm.setText(withUnit(String.format(Locale.getDefault(), "%.1f", km), "km"));
        int min = Odometer.todayMovingMinutes(this);
        hTime.setText(min < 60 ? withUnit(String.valueOf(min), "min") : (min / 60) + " h " + String.format(Locale.US, "%02d", min % 60));
        if (!Odometer.isConfigured(this)) {
            hOil.setText(withUnit("—", "configurar"));
            hOil.setTextColor(txt);
        } else {
            int left = Odometer.remainingKm(this);
            hOil.setText(left < 0 ? "¡Ya toca!" : withUnit(OilActivity.fmt(left), "km"));
            hOil.setTextColor(left < 0 ? Ui.ERROR : left <= Odometer.WARN_KM ? Ui.WARN : txt);
        }
        updateDocs();
    }

    private void showDoc(TextView v, String doc) {
        int d = Docs.daysLeft(this, doc);
        if (d == Docs.NONE) {
            v.setText(withUnit("—", "poner fecha"));
            v.setTextColor(txt);
            return;
        }
        v.setText(d < 0 ? "¡Vencido!" : withUnit(String.valueOf(d), d == 1 ? "día" : "días"));
        int lv = Docs.level(this, doc);
        v.setTextColor(lv >= Docs.URGENT ? Ui.ERROR : lv == Docs.SOON ? Ui.ACCENT : 0xFF2FB862);
    }

    /** SOAT / revisión técnica: their figures in HOY and the top-bar pill. */
    private void updateDocs() {
        showDoc(hSoat, Docs.SOAT);
        showDoc(hRt, Docs.RT);
        String alert = Docs.alertText(this);
        if (alert == null) {
            docAlert.setVisibility(View.GONE);
        } else {
            String urgent = Docs.mostUrgent(this);
            boolean red = Docs.level(this, urgent) >= Docs.URGENT;
            docAlert.setText(alert);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(14));
            bg.setColor(red ? 0xFFE53935 : Ui.ACCENT);
            docAlert.setBackground(bg);
            Drawable warn = getDrawable(R.drawable.ic_warning).mutate();
            warn.setTint(Color.WHITE);
            warn.setBounds(0, 0, dp(13), dp(13));
            docAlert.setCompoundDrawables(warn, null, null, null);
            docAlert.setVisibility(View.VISIBLE);
        }
    }

    // ---------- Music card ----------

    private View buildMusicCard() {
        LinearLayout c = glass(new LinearLayout(this), 20);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(10));

        LinearLayout song = new LinearLayout(this);
        song.setGravity(Gravity.CENTER_VERTICAL);
        sourceIcon = new ImageView(this);
        sourceIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        sourceIcon.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable art = new GradientDrawable();
        art.setCornerRadius(dp(12));
        art.setColor(dark ? 0x1FFFFFFF : 0x14000000);
        sourceIcon.setBackground(art);
        song.addView(sourceIcon, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(12), 0, 0, 0);
        songTitle = bold(left(tx("", 15, txt)));
        texts.addView(songTitle, new LinearLayout.LayoutParams(-1, -2));
        songArtist = left(tx("", 11.5f, sub));
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, -2);
        al.topMargin = dp(4);
        texts.addView(songArtist, al);
        song.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        Ui.pressable(song, 0.98f);
        song.setOnClickListener(v -> openMusic());
        c.addView(song, new LinearLayout.LayoutParams(-1, -2));

        progress = new LevelBar(this);
        progress.setTrack(sep == 0 ? 0x1F000000 : (dark ? 0x1FFFFFFF : 0x1F141E32));
        LinearLayout.LayoutParams prl = new LinearLayout.LayoutParams(-1, dp(4));
        prl.setMargins(0, dp(14), 0, dp(8));
        c.addView(progress, prl);

        LinearLayout ctl = new LinearLayout(this);
        ctl.setGravity(Gravity.CENTER_VERTICAL);
        ctl.addView(control(R.drawable.ic_prev, false, () -> nowPlaying.skip(false)), new LinearLayout.LayoutParams(dp(38), dp(38)));
        playBtn = control(R.drawable.ic_play, true, () -> nowPlaying.playPause());
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(44), dp(44));
        plp.setMargins(dp(8), 0, dp(8), 0);
        ctl.addView(playBtn, plp);
        ctl.addView(control(R.drawable.ic_next, false, () -> nowPlaying.skip(true)), new LinearLayout.LayoutParams(dp(38), dp(38)));
        ctl.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        musicApps = new LinearLayout(this);
        musicApps.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        ctl.addView(musicApps, new LinearLayout.LayoutParams(-2, dp(40)));
        c.addView(ctl, new LinearLayout.LayoutParams(-1, -2));
        fillMusicApps();
        return c;
    }

    private ImageView control(int icon, boolean round, Runnable action) {
        ImageView b = new ImageView(this);
        b.setImageResource(icon);
        b.setColorFilter(round ? Color.WHITE : txt);
        b.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int pad = dp(9);
        b.setPadding(pad, pad, pad, pad);
        if (round) {
            b.setBackground(Ui.circle(Ui.ACCENT));
            b.setElevation(dp(3));
        }
        Ui.pressable(b, 0.88f);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void cycleTheme() {
        String m = Ui.themeMode(this);
        Ui.setThemeMode(this, Ui.THEME_AUTO.equals(m) ? Ui.THEME_LIGHT
                : Ui.THEME_LIGHT.equals(m) ? Ui.THEME_DARK : Ui.THEME_AUTO);
        if (Ui.isDark(this) != createdDark) recreate();
        else updateThemePill();
    }

    private void updateThemePill() {
        String m = Ui.themeMode(this);
        String look = dark ? "NOCHE" : "DÍA";
        themePill.setText(Ui.THEME_AUTO.equals(m) ? "AUTO · " + look : look);
    }

    private void showWeather(Weather w) {
        if (w == null) return;
        sky.setWeather(w.code, w.isDay);
        weatherTemp.setText(w.temp + "°");
        weatherDesc.setText(w.description());
        weatherCity.setText(w.city.isEmpty() ? "Clima ahora" : w.city + " · ahora");
        weatherChips[0].setText("↑" + w.max + "° ↓" + w.min + "°");
        weatherChips[1].setText("💧" + w.humidity + "%");
        weatherChips[2].setText(w.wind + " km/h");
        statLabel[0].setText("Sensación térmica");
        statValue[0].setText(w.feelsLike + "°");
        statLabel[1].setText("Lluvia hoy");
        statValue[1].setText(w.rainChance < 0 ? "—" : w.rainChance + "%");
        if (w.isDay && w.uv >= 0) {
            String lvl = w.uv >= 11 ? "extremo" : w.uv >= 8 ? "muy alto" : w.uv >= 6 ? "alto" : w.uv >= 3 ? "moderado" : "bajo";
            statLabel[2].setText("Índice UV");
            statValue[2].setText(w.uv + " · " + lvl);
            statValue[2].setTextColor(w.uv >= 8 ? 0xFFE5322D : w.uv >= 6 ? Ui.ACCENT : txt);
        } else {
            statLabel[2].setText("Viento");
            statValue[2].setText(w.wind + " km/h");
            statValue[2].setTextColor(txt);
        }
        weatherTip.setText(w.tip());
        hours.removeAllViews();
        for (int i = 0; i < w.hourTemp.length; i++) {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.addView(tx(i == 0 ? "Ahora" : i + " h", 9.5f, sub));
            ImageView ic = new ImageView(this);
            ic.setImageResource(Weather.iconFor(w.hourCode[i], w.hourDay[i]));
            ic.setColorFilter(w.hourDay[i] ? 0xFFFFB300 : 0xFFE8E4C9);
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(dp(14), dp(14));
            il.setMargins(0, dp(4), 0, dp(4));
            col.addView(ic, il);
            col.addView(bold(tx(w.hourTemp[i] + "°", 11, txt)));
            hours.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        hours.setVisibility(w.hourTemp.length == 0 ? View.GONE : View.VISIBLE);
    }

    private void fetchWeather(boolean force) {
        long now = SystemClock.elapsedRealtime();
        if (!force && lastWeatherFetch != 0 && now - lastWeatherFetch < WEATHER_EVERY_MS) return;
        lastWeatherFetch = now;
        Weather.fetch(this, this::showWeather);
    }

    private final Runnable periodic = new Runnable() {
        public void run() {
            if (Ui.isDark(MainActivity.this) != createdDark) {
                recreate();
                return;
            }
            updateGreeting();
            updateStats();
            updateLights();
            fetchWeather(false);
            handler.postDelayed(this, 30 * 1000);
        }
    };

    // ---------- Car lights: ILL wire, night by the clock, or touch ----------

    private final android.content.BroadcastReceiver illReceiver = new android.content.BroadcastReceiver() {
        @Override
        public void onReceive(android.content.Context c, Intent i) {
            android.util.Log.d("CarLights", "ILL broadcast extras=" + i.getExtras());
            // Give the kernel a moment to store the state, then follow it (theme and headlights).
            handler.postDelayed(() -> {
                if (Ui.isDark(MainActivity.this) != createdDark) recreate();
                else updateLights();
            }, 1500);
        }
    };

    /** The kernel keeps the light state as bit 2 of mcu_no_source_device_state. */
    private boolean carLightsOn() {
        int state = android.provider.Settings.System.getInt(getContentResolver(), "mcu_no_source_device_state", 0);
        return (state & 2) != 0;
    }

    /** Headlights on by themselves: the car's lights are on, or it is 6 p.m. to 6 a.m. */
    private boolean lightsAuto() {
        return carLightsOn() || Ui.isNightHour();
    }

    private boolean lightsShown() {
        return lightsManual != null ? lightsManual : lightsAuto();
    }

    /** Follows the automatic rule; a touch overrides it until the rule itself changes. */
    private void updateLights() {
        boolean auto = lightsAuto();
        if (auto != lightsAutoLast) {
            lightsAutoLast = auto;
            lightsManual = null;
        }
        showCarLights(lightsShown(), true);
    }

    private void showCarLights(boolean on, boolean animate) {
        // Cross-fade between the "lights off" and "lights on" photos.
        if (!hasLightsImage) return;
        if (!animate) {
            carLights.setAlpha(on ? 1f : 0f);
            car.setAlpha(on ? 0f : 1f);
            return;
        }
        carLights.animate().alpha(on ? 1f : 0f).setDuration(600).start();
        car.animate().alpha(on ? 0f : 1f).setDuration(600).start();
    }

    // ---------- Music (any source: Bluetooth, USB or any music app) ----------

    private void fillMusicApps() {
        musicApps.removeAllViews();
        java.util.List<MusicApps.App> apps = MusicApps.find(this);
        int shown = Math.min(apps.size(), apps.size() > 3 ? 2 : 3);
        for (int i = 0; i < shown; i++) {
            MusicApps.App a = apps.get(i);
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(a.icon);
            if ("Bluetooth".equals(a.label) && a.launch.getComponent() != null
                    && a.launch.getComponent().getPackageName().equals(getPackageName())) {
                iv.setColorFilter(Ui.ACCENT);
            }
            iv.setPadding(dp(3), dp(3), dp(3), dp(3));
            iv.setContentDescription(a.label);
            Ui.pressable(iv, 0.85f);
            iv.setOnClickListener(v -> MusicApps.play(this, a));
            iv.setOnLongClickListener(v -> {
                MusicApps.launch(this, a);
                return true;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(30), dp(30));
            lp.leftMargin = dp(4);
            musicApps.addView(iv, lp);
        }
        if (apps.size() > shown) {
            ImageView more = control(R.drawable.ic_apps, false, () -> MusicApps.choose(this, apps));
            more.setPadding(dp(6), dp(6), dp(6), dp(6));
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(dp(30), dp(30));
            mlp.leftMargin = dp(4);
            musicApps.addView(more, mlp);
        }
    }

    /** Opens what is playing; with nothing played yet, lets the driver pick a music app. */
    private void openMusic() {
        if (!nowPlaying.hasAccess()) {
            safeStart(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
            return;
        }
        if (nowPlaying.current() != null) {
            nowPlaying.open(this);
            return;
        }
        java.util.List<MusicApps.App> apps = MusicApps.find(this);
        if (apps.isEmpty()) toast("No se encontró una app de música");
        else MusicApps.choose(this, apps);
    }

    @Override
    public void onNowPlayingChanged() {
        NowPlaying.Source s = nowPlaying.current();
        NowPlaying.Track t = s == null ? null : nowPlaying.track(s);
        boolean empty = t == null || t.title.isEmpty();
        String app = s == null ? "" : nowPlaying.label(s);
        songTitle.setText(empty ? "Nada sonando" : t.title);
        songArtist.setText(empty ? "Elige una app de música"
                : t.artist.isEmpty() ? app : app.isEmpty() ? t.artist : t.artist + " · " + app);
        if (!nowPlaying.hasAccess() && s != NowPlaying.Source.BT && s != NowPlaying.Source.LOCAL) {
            // Without notification access the launcher cannot see YouTube, Spotify…
            songTitle.setText("Permite ver la música");
            songArtist.setText("Toca aquí para activarlo");
        }

        // The playing app's own icon; a note or Bluetooth symbol otherwise.
        android.graphics.drawable.Drawable appIcon = null;
        if (s == NowPlaying.Source.APP) {
            try {
                appIcon = getPackageManager().getApplicationIcon(nowPlaying.appPackage());
            } catch (Exception ignored) { }
        }
        if (appIcon != null) {
            sourceIcon.clearColorFilter();
            sourceIcon.setImageDrawable(appIcon);
        } else {
            sourceIcon.setImageResource(s == NowPlaying.Source.BT ? R.drawable.ic_bluetooth : R.drawable.ic_music);
            sourceIcon.setColorFilter(txt);
        }
        updateProgress();
        playBtn.setImageResource(t != null && t.playing ? R.drawable.ic_pause : R.drawable.ic_play);
    }

    private void updateProgress() {
        NowPlaying.Source s = nowPlaying.current();
        NowPlaying.Track t = s == null ? null : nowPlaying.track(s);
        boolean show = s == NowPlaying.Source.APP && t != null && t.duration > 0;
        progress.setLevel(show ? t.positionNow() / (float) t.duration : 0);
    }

    private final Runnable progressTick = new Runnable() {
        public void run() {
            updateProgress();
            handler.postDelayed(this, 1000);
        }
    };

    // ---------- GPS: speedometer and map position ----------

    private final LocationListener locationListener = new LocationListener() {
        @Override
        public void onLocationChanged(Location l) {
            onFix(l);
        }

        @Override
        public void onStatusChanged(String provider, int status, Bundle extras) { }

        @Override
        public void onProviderEnabled(String provider) { }

        @Override
        public void onProviderDisabled(String provider) { }
    };

    private void onFix(Location l) {
        boolean gps = LocationManager.GPS_PROVIDER.equals(l.getProvider());
        // A recent GPS fix wins over the coarse network position for the map.
        if (!gps && SystemClock.elapsedRealtime() - lastGpsAt < GPS_STALE_MS) return;
        map.setLocation(l);
        if (!gps) return;
        float kmh;
        if (l.hasSpeed()) {
            kmh = l.getSpeed() * 3.6f;
        } else if (lastGps != null && l.getTime() > lastGps.getTime()) {
            kmh = lastGps.distanceTo(l) / ((l.getTime() - lastGps.getTime()) / 1000f) * 3.6f;
        } else {
            kmh = 0;
        }
        if (kmh < 2) kmh = 0; // GPS jitter while parked
        lastGps = l;
        lastGpsAt = SystemClock.elapsedRealtime();
        gauge.setSpeed(kmh);
        map.setSpeed(kmh);
    }

    private final Runnable gpsWatch = new Runnable() {
        public void run() {
            if (SystemClock.elapsedRealtime() - lastGpsAt > GPS_STALE_MS) {
                String why = gpsProblem();
                gauge.setNoFix(why);
            }
            handler.postDelayed(this, 2000);
        }
    };

    /** Why there is no GPS speed right now, as shown next to the speedometer. */
    private String gpsProblem() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return "toca para permitir";
        }
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (lm.getProvider(LocationManager.GPS_PROVIDER) == null) return "sin GPS";
        if (!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) return "activa la ubicación";
        return "buscando GPS";
    }

    /** Tap on the speedometer: fix whatever keeps the GPS from working. */
    private void fixGps() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 1);
            return;
        }
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (lm.getProvider(LocationManager.GPS_PROVIDER) != null && !lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            safeStart(new Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        }
    }

    private void startLocation() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        Location last = null;
        for (String p : lm.getAllProviders()) {
            try {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (last == null || l.getTime() > last.getTime())) last = l;
            } catch (SecurityException ignored) { }
        }
        if (last != null) map.setLocation(last);
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, locationListener);
        } catch (Exception ignored) { } // no GPS receiver
        try {
            lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 10_000, 0, locationListener);
        } catch (Exception ignored) { }
        handler.post(gpsWatch);
    }

    private void stopLocation() {
        handler.removeCallbacks(gpsWatch);
        ((LocationManager) getSystemService(LOCATION_SERVICE)).removeUpdates(locationListener);
    }

    // ---------- Dock ----------

    private View buildDock() {
        LinearLayout dock = new LinearLayout(this);
        dock.setGravity(Gravity.CENTER_VERTICAL);
        dock.setBackground(glassBg(radii(20, 20, 0, 0)));
        dock.setElevation(dp(dark ? 6 : 3));
        dock.setPadding(dp(40), 0, dp(40), 0);
        dock.addView(dockIcon(R.drawable.ic_nav, "Navegar", this::openNavigation), weight());
        dock.addView(dockIcon(R.drawable.ic_bluetooth, "Bluetooth", this::openBluetooth), weight());
        dock.addView(dockIcon(R.drawable.ic_wifi, "WiFi", this::openWifi), weight());
        dock.addView(dockIcon(R.drawable.ic_music, "Música", this::openMusic), weight());

        FrameLayout center = new FrameLayout(this);
        RingView ring = new RingView(this);
        ring.setContentDescription("Apps");
        center.addView(ring, new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER));
        Ui.pressable(ring, 0.88f);
        ring.setOnClickListener(v -> startActivity(new Intent(this, AppsActivity.class)));
        dock.addView(center, weight());

        dock.addView(dockIcon(R.drawable.ic_video, "Video", this::openVideo), weight());
        dock.addView(dockIcon(R.drawable.ic_settings, "Ecualizador", this::openEqualizer), weight());
        dock.addView(dockIcon(R.drawable.ic_w_moon, "Apagar pantalla",
                () -> startActivity(new Intent(this, ScreenOffActivity.class))), weight());
        dock.addView(dockIcon(R.drawable.ic_gear, "Ajustes", this::openSettings), weight());
        return dock;
    }

    private View dockIcon(int icon, String name, Runnable action) {
        FrameLayout f = new FrameLayout(this);
        ImageView iv = new ImageView(this);
        iv.setImageResource(icon);
        iv.setColorFilter(txt);
        iv.setContentDescription(name);
        iv.setPadding(dp(11), dp(11), dp(11), dp(11));
        f.addView(iv, new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER));
        Ui.pressable(iv, 0.85f);
        iv.setOnClickListener(v -> action.run());
        return f;
    }

    private LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, -1, 1f);
    }

    // ---------- Shortcuts: NWD screens, or the head unit's own apps elsewhere ----------

    /** Wi-Fi settings: the system screen, or the wireless settings on units without it. */
    private void openWifi() {
        startActivity(new Intent(this, WifiActivity.class));
    }

    private void openBluetooth() {
        if (Profile.isNwd(this)) startActivity(new Intent(this, BtActivity.class));
        else if (!launchByKeyword("bluetooth", "bt music", "btmusic", "phone link"))
            safeStart(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS));
    }

    private void openVideo() {
        Intent yt = getPackageManager().getLaunchIntentForPackage("com.google.android.youtube");
        if (yt != null && safeStart(yt)) return;
        if (!launchByKeyword("youtube", "video", "vídeo", "movie")) toast("No se encontró una app de video");
    }

    private void openEqualizer() {
        if (Profile.isNwd(this)) {
            startActivity(new Intent(this, EqActivity.class));
            return;
        }
        Intent eq = new Intent(android.media.audiofx.AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL);
        if (!safeStart(eq) && !launchByKeyword("ecualiz", "equaliz", "audio", "sonido", "dsp"))
            toast("No se encontró un ecualizador");
    }

    private void openSettings() {
        if (Profile.isNwd(this)) Ui.launch(this, SETTINGS);
        else safeStart(new Intent(android.provider.Settings.ACTION_SETTINGS));
    }

    /** Turn-by-turn: Organic Maps (works offline with Peru downloaded), else Waze, else Google Maps. */
    private void openNavigation() {
        for (String pkg : new String[]{"app.organicmaps", "app.organicmaps.web", "com.waze"}) {
            Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
            if (i != null && safeStart(i)) return;
        }
        toast("Instala Organic Maps y descarga el mapa de Perú para navegar sin internet");
        openMaps();
    }

    private void openMaps() {
        Intent maps = getPackageManager().getLaunchIntentForPackage("com.google.android.apps.maps");
        if (maps == null || !safeStart(maps)) {
            safeStart(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("geo:0,0?q=")));
        }
    }

    /** Opens the first installed app whose name or package matches one of the keywords. */
    private boolean launchByKeyword(String... keywords) {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (android.content.pm.ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
            if (ri.activityInfo.packageName.equals(getPackageName())) continue;
            String label = (ri.loadLabel(pm) + " " + ri.activityInfo.packageName).toLowerCase();
            for (String k : keywords) {
                if (label.contains(k)) {
                    Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                            .setClassName(ri.activityInfo.packageName, ri.activityInfo.name);
                    return safeStart(i);
                }
            }
        }
        return false;
    }

    private boolean safeStart(Intent i) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void toast(String s) {
        android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show();
    }

    // ---------- Lifecycle & helpers ----------

    @Override
    protected void onResume() {
        super.onResume();
        if (Ui.isDark(this) != createdDark || !profileStamp().equals(createdProfile)) {
            // theme (setting, night or car lights) or profile (name, car photo) changed
            recreate();
            return;
        }
        updateGreeting();
        updateStats();
        updateThemePill();
        showWeather(Weather.cached(this));
        registerReceiver(illReceiver, new android.content.IntentFilter("com.nwd.ACTION_ILL_STATE_CHANGE"));
        boolean auto = lightsAuto();
        if (auto != lightsAutoLast) {
            lightsAutoLast = auto;
            lightsManual = null;
        }
        android.util.Log.d("CarLights", "onResume lights=" + lightsShown());
        showCarLights(lightsShown(), false);
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 1);
        }
        handler.post(periodic);
        startLocation();
        nowPlaying.addListener(this);
        onNowPlayingChanged();
        handler.post(progressTick);
        fillMusicApps(); // apps installed or removed meanwhile
        WifiKeeper.kick(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        unregisterReceiver(illReceiver);
        handler.removeCallbacks(periodic);
        stopLocation();
        handler.removeCallbacks(progressTick);
        nowPlaying.removeListener(this);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            fetchWeather(true);
            stopLocation();
            startLocation();
        }
    }

    private TextView left(TextView tv) {
        tv.setGravity(Gravity.START);
        return tv;
    }

    private int dp(int v) {
        return Ui.dp(this, v);
    }

    static void pressable(View v) {
        Ui.pressable(v, 0.94f);
    }

    @Override
    public void onBackPressed() {
        // Home screen: nothing to go back to.
    }
}
