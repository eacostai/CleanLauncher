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
 * Home screen, glass style (v8). Left glass column: the round sport speedometer and the Sorento
 * seen from above (solid roof, carbon-fibre bonnet; headlights at night or on touch). Top bar:
 * time, date, alerts, greeting, Wi-Fi, Bluetooth and theme. Centre: the offline Peru map, Tesla
 * style, following the GPS live. Right: a compact weather card and the "Mantenimiento" card with
 * only SOAT, revisión técnica, mantenimiento, km recorridos hoy and horas recorridas hoy.
 * Bottom: music bar and the icon dock. Day and night looks; auto switches at 6 p.m. / car lights.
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

    private TextView greeting, weatherTemp, weatherDesc, weatherCity, weatherMore, docAlert, placeLine, gpsLine;
    private WeatherSkyView sky;
    private TextView mSoat, mRt, mOil, mKm, mHours;
    private View mSoatBar, mRtBar, mOilBar;
    private ImageView car, carLights;
    private boolean hasLightsImage;
    private TextView themePill, soatShort;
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
    private SportGaugeView gauge;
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
            txt = 0xFFF0F2F5; sub = 0xFF97A0AD; sep = 0x1FFFFFFF;
            glass0 = 0x24FFFFFF; glass1 = 0x0FFFFFFF; glassLine = 0x2EFFFFFF; sheen = 0x1AFFFFFF; chipBg = 0x99141822;
        } else {
            txt = 0xFF16191E; sub = 0xFF667080; sep = 0x1A10204A;
            glass0 = 0xB3FFFFFF; glass1 = 0x80FFFFFF; glassLine = 0xE6FFFFFF; sheen = 0x66FFFFFF; chipBg = 0xD9FFFFFF;
        }

        FrameLayout root = new FrameLayout(this);
        // Plain background with soft coloured glows behind the glass (no city picture).
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, dark
                ? new int[]{0xFF0D1220, 0xFF0A0C14, 0xFF05060A} : new int[]{0xFFEDF2F9, 0xFFF4F1EE, 0xFFE2E8F0}));
        addGlow(root, Gravity.TOP | Gravity.END, 520, dark ? 0x40FF7A1A : 0x4DFFB070);
        addGlow(root, Gravity.BOTTOM | Gravity.START, 460, dark ? 0x382E6BFF : 0x405AA0FF);
        addGlow(root, Gravity.BOTTOM | Gravity.END, 360, dark ? 0x2200BFC8 : 0x3378DCD2);

        LinearLayout row = new LinearLayout(this);
        row.setPadding(dp(8), dp(8), dp(10), dp(8));
        row.addView(buildLeft(), new LinearLayout.LayoutParams(dp(232), -1));
        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.addView(buildTopBar(), new LinearLayout.LayoutParams(-1, dp(36)));
        LinearLayout middle = new LinearLayout(this);
        middle.addView(buildMapCard(), new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(dp(196), -1);
        rlp.leftMargin = dp(8);
        middle.addView(buildRight(), rlp);
        main.addView(middle, new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, dp(56));
        mlp.topMargin = dp(8);
        main.addView(buildMusicBar(), mlp);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, dp(48));
        dlp.topMargin = dp(8);
        main.addView(buildDock(), dlp);
        LinearLayout.LayoutParams mainLp = new LinearLayout.LayoutParams(0, -1, 1f);
        mainLp.leftMargin = dp(10);
        row.addView(main, mainLp);
        root.addView(row, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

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

    /** Frosted glass panel: translucent fill, bright thin edge and a diagonal sheen. */
    private Drawable glassBg(int radius) {
        GradientDrawable base = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{glass0, glass1});
        base.setCornerRadius(dp(radius));
        base.setStroke(dp(1), glassLine);
        GradientDrawable shine = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{sheen, 0x00FFFFFF, 0x00FFFFFF});
        shine.setCornerRadius(dp(radius));
        return new LayerDrawable(new Drawable[]{base, shine});
    }

    private <T extends View> T glass(T v, int radius) {
        v.setBackground(glassBg(radius));
        return v;
    }

    private GradientDrawable chip(int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(radius));
        g.setColor(chipBg);
        g.setStroke(dp(1), glassLine);
        return g;
    }

    // ---------- Left column: sport speedometer and the Sorento from above ----------

    private View buildLeft() {
        LinearLayout col = glass(new LinearLayout(this), 22);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(dp(8), dp(8), dp(8), dp(6));

        gauge = new SportGaugeView(this);
        gauge.setOnClickListener(v -> fixGps());
        col.addView(gauge, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout info = new LinearLayout(this);
        info.setGravity(Gravity.CENTER_VERTICAL);
        info.setPadding(dp(6), dp(4), dp(6), dp(2));
        View dot = new View(this);
        dot.setBackground(Ui.circle(0xFF33D17A));
        info.addView(dot, new LinearLayout.LayoutParams(dp(7), dp(7)));
        gpsLine = Ui.text(this, "GPS", 10, sub);
        gpsLine.setTypeface(Typeface.DEFAULT_BOLD);
        gpsLine.setPadding(dp(5), 0, 0, 0);
        info.addView(gpsLine, new LinearLayout.LayoutParams(0, -2, 1f));
        soatShort = Ui.text(this, "", 10, Ui.ACCENT);
        soatShort.setTypeface(Typeface.DEFAULT_BOLD);
        info.addView(soatShort);
        col.addView(info, new LinearLayout.LayoutParams(-1, -2));

        col.addView(buildCar(), new LinearLayout.LayoutParams(-1, 0, 1f));
        TextView model = Ui.text(this, spaced(Profile.MODEL), 10, sub);
        model.setLetterSpacing(0.3f);
        col.addView(model, new LinearLayout.LayoutParams(-1, -2));
        return col;
    }

    private View buildCar() {
        FrameLayout carBox = new FrameLayout(this);
        car = new ImageView(this);
        car.setScaleType(ImageView.ScaleType.FIT_CENTER);
        carLights = new ImageView(this);
        carLights.setScaleType(ImageView.ScaleType.FIT_CENTER);
        carLights.setAlpha(0f);
        Bitmap own = Profile.carPhoto(this);
        int top = getResources().getIdentifier("sorento_top", "drawable", getPackageName());
        int topLights = getResources().getIdentifier("sorento_top_lights", "drawable", getPackageName());
        int bundled = Profile.bundledCar(this, false), bundledLights = Profile.bundledCar(this, true);
        if (own != null) {
            car.setImageBitmap(own);
        } else if (top != 0 && bundled != 0) {
            // The owner's Sorento, seen from above (shared builds leave it out with the photos).
            car.setImageResource(top);
            if (topLights != 0) {
                carLights.setImageResource(topLights);
                hasLightsImage = true;
            }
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
        carBox.addView(car, new FrameLayout.LayoutParams(-1, -1));
        carBox.addView(carLights, new FrameLayout.LayoutParams(-1, -1));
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

    // ---------- Top bar: time and date, alerts, greeting, Wi-Fi / Bluetooth, theme ----------

    private View buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(4), 0, dp(2), dp(4));

        TextClock time = new TextClock(this);
        time.setFormat12Hour("h:mm a");
        time.setFormat24Hour("H:mm");
        time.setTextSize(17);
        time.setTextColor(txt);
        time.setTypeface(Typeface.DEFAULT_BOLD);
        bar.addView(time);
        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEEE d 'de' MMMM");
        date.setFormat24Hour("EEEE d 'de' MMMM");
        date.setTextSize(12);
        date.setTextColor(sub);
        date.setPadding(dp(12), 0, 0, 0);
        bar.addView(date);
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        // SOAT / revisión técnica about to expire: an orange (or red) pill; touch opens the papers.
        docAlert = Ui.text(this, "", 11, Color.WHITE);
        docAlert.setTypeface(Typeface.DEFAULT_BOLD);
        docAlert.setPadding(dp(10), dp(4), dp(12), dp(4));
        docAlert.setCompoundDrawablePadding(dp(6));
        Ui.pressable(docAlert, 0.94f);
        docAlert.setOnClickListener(v -> startActivity(new Intent(this, DocsActivity.class)));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-2, -2);
        alp.rightMargin = dp(12);
        bar.addView(docAlert, alp);

        greeting = Ui.text(this, "", 12, sub);
        greeting.setSingleLine(true);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-2, -2);
        glp.rightMargin = dp(8);
        bar.addView(greeting, glp);
        bar.addView(barIcon(R.drawable.ic_wifi, "WiFi", this::openWifi), new LinearLayout.LayoutParams(dp(30), dp(30)));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(30), dp(30));
        blp.setMargins(dp(2), 0, dp(8), 0);
        bar.addView(barIcon(R.drawable.ic_bluetooth, "Bluetooth", this::openBluetooth), blp);
        themePill = Ui.text(this, "", 10, txt);
        themePill.setTypeface(Typeface.DEFAULT_BOLD);
        themePill.setLetterSpacing(0.06f);
        themePill.setPadding(dp(11), dp(4), dp(11), dp(4));
        themePill.setBackground(chip(12));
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
        String g = h < 5 ? "Buenas noches" : h < 12 ? "Buenos días" : h < 19 ? "Buenas tardes" : "Buenas noches";
        greeting.setText(g + ", " + Profile.name(this));
    }

    // ---------- Centre: offline Peru map, live GPS ----------

    private View buildMapCard() {
        FrameLayout card = glass(new FrameLayout(this), 22);
        card.setPadding(dp(1), dp(1), dp(1), dp(1));
        FrameLayout clip = new FrameLayout(this);
        clip.setClipToOutline(true);
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(21));
        shape.setColor(0xFF000000);
        clip.setBackground(shape);
        map = new PeruMapView(this);
        map.setDark(dark);
        map.setListener(place -> placeLine.setText(place));
        clip.addView(map, new FrameLayout.LayoutParams(-1, -1));
        card.addView(clip, new FrameLayout.LayoutParams(-1, -1));

        // Top left: offline badge and the live position.
        LinearLayout tl = new LinearLayout(this);
        tl.setOrientation(LinearLayout.VERTICAL);
        TextView badge = Ui.text(this, "Mapa de Perú · sin conexión", 11, txt);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setPadding(dp(10), dp(6), dp(12), dp(6));
        badge.setBackground(chip(12));
        Drawable gps = getDrawable(R.drawable.ic_gps).mutate();
        gps.setTint(Ui.ACCENT);
        gps.setBounds(0, 0, dp(14), dp(14));
        badge.setCompoundDrawables(gps, null, null, null);
        badge.setCompoundDrawablePadding(dp(6));
        tl.addView(badge, new LinearLayout.LayoutParams(-2, -2));
        placeLine = Ui.text(this, "Buscando tu ubicación…", 11, txt);
        placeLine.setPadding(dp(10), dp(4), dp(12), dp(4));
        placeLine.setBackground(chip(11));
        Drawable live = Ui.circle(0xFFFF3B3B);
        live.setBounds(0, 0, dp(7), dp(7));
        placeLine.setCompoundDrawables(live, null, null, null);
        placeLine.setCompoundDrawablePadding(dp(6));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-2, -2);
        plp.topMargin = dp(6);
        tl.addView(placeLine, plp);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
        tlp.setMargins(dp(12), dp(12), 0, 0);
        card.addView(tl, tlp);

        // Right: zoom, whole Peru, follow me.
        LinearLayout ctl = new LinearLayout(this);
        ctl.setOrientation(LinearLayout.VERTICAL);
        ctl.setBackground(chip(12));
        ctl.addView(mapButton(R.drawable.ic_add, "Acercar", map::zoomIn));
        ctl.addView(mapButton(R.drawable.ic_remove, "Alejar", map::zoomOut));
        ctl.addView(mapButton(R.drawable.ic_compass, "Ver todo Perú", map::showPeru));
        ctl.addView(mapButton(R.drawable.ic_gps, "Seguir mi posición", map::recenter));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(dp(40), -2, Gravity.TOP | Gravity.END);
        clp.setMargins(0, dp(12), dp(12), 0);
        card.addView(ctl, clp);

        // Bottom: open Google Maps for turn-by-turn navigation (needs internet).
        TextView nav = Ui.text(this, "Navegar con Google Maps", 12, Color.WHITE);
        nav.setTypeface(Typeface.DEFAULT_BOLD);
        nav.setPadding(dp(14), dp(8), dp(16), dp(8));
        GradientDrawable nb = new GradientDrawable();
        nb.setCornerRadius(dp(14));
        nb.setColor(Ui.ACCENT);
        nav.setBackground(nb);
        Drawable navIc = getDrawable(R.drawable.ic_nav).mutate();
        navIc.setTint(Color.WHITE);
        navIc.setBounds(0, 0, dp(16), dp(16));
        nav.setCompoundDrawables(navIc, null, null, null);
        nav.setCompoundDrawablePadding(dp(8));
        Ui.pressable(nav, 0.95f);
        nav.setOnClickListener(v -> openMaps());
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        nlp.setMargins(0, 0, dp(12), dp(12));
        card.addView(nav, nlp);
        return card;
    }

    private View mapButton(int icon, String name, Runnable action) {
        ImageView iv = new ImageView(this);
        iv.setImageResource(icon);
        iv.setColorFilter(txt);
        iv.setContentDescription(name);
        iv.setPadding(dp(10), dp(10), dp(10), dp(10));
        Ui.pressable(iv, 0.85f);
        iv.setOnClickListener(v -> action.run());
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
        return iv;
    }

    // ---------- Right: compact weather and the maintenance card ----------

    private View buildRight() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        // Weather: live animated sky, small.
        FrameLayout w = glass(new FrameLayout(this), 18);
        w.setPadding(dp(1), dp(1), dp(1), dp(1));
        FrameLayout skyClip = new FrameLayout(this);
        skyClip.setClipToOutline(true);
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(17));
        shape.setColor(0xFF000000);
        skyClip.setBackground(shape);
        sky = new WeatherSkyView(this);
        skyClip.addView(sky, new FrameLayout.LayoutParams(-1, -1));
        w.addView(skyClip, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout now = new LinearLayout(this);
        now.setOrientation(LinearLayout.VERTICAL);
        now.setPadding(dp(12), dp(8), dp(12), dp(8));
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        weatherTemp = Ui.text(this, "--°", 28, Color.WHITE);
        weatherTemp.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        weatherTemp.setIncludeFontPadding(false);
        weatherTemp.setShadowLayer(dp(4), 0, dp(1), 0x66000000);
        top.addView(weatherTemp);
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.setPadding(dp(10), 0, 0, 0);
        weatherDesc = left(Ui.text(this, "Cargando el clima…", 11, Color.WHITE));
        weatherDesc.setTypeface(Typeface.DEFAULT_BOLD);
        weatherDesc.setShadowLayer(dp(3), 0, dp(1), 0x66000000);
        weatherDesc.setSingleLine(true);
        weatherDesc.setEllipsize(TextUtils.TruncateAt.END);
        tx.addView(weatherDesc);
        weatherCity = left(Ui.text(this, "", 9, 0xE6FFFFFF));
        weatherCity.setShadowLayer(dp(3), 0, dp(1), 0x66000000);
        tx.addView(weatherCity);
        top.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        now.addView(top);
        weatherMore = left(Ui.text(this, "", 10, Color.WHITE));
        weatherMore.setShadowLayer(dp(3), 0, dp(1), 0x66000000);
        weatherMore.setPadding(0, dp(6), 0, 0);
        now.addView(weatherMore);
        w.addView(now, new FrameLayout.LayoutParams(-1, -2));
        Ui.pressable(w, 0.98f);
        w.setOnClickListener(v -> fetchWeather(true));
        col.addView(w, new LinearLayout.LayoutParams(-1, dp(92)));

        // Maintenance: only the five things the driver asked for.
        LinearLayout m = glass(new LinearLayout(this), 18);
        m.setOrientation(LinearLayout.VERTICAL);
        m.setPadding(dp(12), dp(10), dp(12), dp(8));
        TextView title = left(Ui.text(this, "MANTENIMIENTO", 9, sub));
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLetterSpacing(0.14f);
        m.addView(title);
        mSoat = maintRow(m, R.drawable.ic_shield, "SOAT", () -> startActivity(new Intent(this, DocsActivity.class)));
        mSoatBar = (View) ((View) mSoat.getParent()).getTag();
        mRt = maintRow(m, R.drawable.ic_inspection, "Revisión técnica", () -> startActivity(new Intent(this, DocsActivity.class)));
        mRtBar = (View) ((View) mRt.getParent()).getTag();
        mOil = maintRow(m, R.drawable.ic_wrench, "Mantenimiento", () -> startActivity(new Intent(this, OilActivity.class)));
        mOilBar = (View) ((View) mOil.getParent()).getTag();
        mKm = maintRow(m, R.drawable.ic_road, "Km recorridos hoy", null);
        mHours = maintRow(m, R.drawable.ic_clock, "Horas recorridas hoy", null);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, 0, 1f);
        mlp.topMargin = dp(8);
        col.addView(m, mlp);
        return col;
    }

    /** One maintenance row: coloured bar, icon, label and value; the bar view is kept in the row's tag. */
    private TextView maintRow(LinearLayout parent, int icon, String label, Runnable action) {
        View d = new View(this);
        d.setBackgroundColor(sep);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, dp(1));
        dl.topMargin = dp(6);
        parent.addView(d, dl);
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(6), 0, 0);
        View bar = new View(this);
        GradientDrawable bb = new GradientDrawable();
        bb.setCornerRadius(dp(2));
        bb.setColor(sub);
        bar.setBackground(bb);
        r.addView(bar, new LinearLayout.LayoutParams(dp(3), dp(14)));
        ImageView iv = new ImageView(this);
        iv.setImageResource(icon);
        iv.setColorFilter(sub);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(dp(14), dp(14));
        il.setMargins(dp(7), 0, dp(7), 0);
        r.addView(iv, il);
        TextView l = left(Ui.text(this, label, 11, txt));
        l.setSingleLine(true);
        l.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView v = Ui.text(this, "", 12, txt);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        r.addView(v);
        r.setTag(bar);
        if (action != null) {
            Ui.pressable(r, 0.97f);
            r.setOnClickListener(x -> action.run());
        }
        parent.addView(r, new LinearLayout.LayoutParams(-1, 0, 1f));
        return v;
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
        sb.setSpan(new AbsoluteSizeSpan(9, true), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new ForegroundColorSpan(sub), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new android.text.style.StyleSpan(Typeface.NORMAL), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    private void updateStats() {
        float km = Odometer.todayKm(this);
        mKm.setText(withUnit(String.format(new Locale("es", "PE"), "%.1f", km).replace('.', ','), "km"));
        int min = Odometer.todayMovingMinutes(this);
        mHours.setText(min < 60 ? withUnit(String.valueOf(min), "min")
                : withUnit(min / 60 + " h " + (min % 60 < 10 ? "0" : "") + min % 60, ""));
        if (!Odometer.isConfigured(this)) {
            mOil.setText("Configurar");
            mOil.setTextColor(txt);
            tint(mOilBar, sub);
        } else {
            int left = Odometer.remainingKm(this);
            mOil.setText(left < 0 ? "¡Ya toca!" : withUnit(OilActivity.fmt(left), "km"));
            int col = left < 0 ? Ui.ERROR : left <= Odometer.WARN_KM ? Ui.WARN : txt;
            mOil.setTextColor(col);
            tint(mOilBar, left < 0 ? Ui.ERROR : left <= Odometer.WARN_KM ? Ui.WARN : sub);
        }
        updateDocs();
    }

    private void showDoc(TextView v, View bar, String doc) {
        int d = Docs.daysLeft(this, doc);
        if (d == Docs.NONE) {
            v.setText("Configurar");
            v.setTextColor(txt);
            tint(bar, sub);
            return;
        }
        v.setText(d < 0 ? "¡Vencido!" : withUnit(String.valueOf(d), d == 1 ? "día" : "días"));
        int lv = Docs.level(this, doc);
        int col = lv >= Docs.URGENT ? Ui.ERROR : lv == Docs.SOON ? Ui.ACCENT : txt;
        v.setTextColor(col);
        tint(bar, lv >= Docs.URGENT ? Ui.ERROR : lv == Docs.SOON ? Ui.ACCENT : 0xFF33C46A);
    }

    /** SOAT / revisión técnica: their rows, the short line under the speedometer and the top-bar pill. */
    private void updateDocs() {
        showDoc(mSoat, mSoatBar, Docs.SOAT);
        showDoc(mRt, mRtBar, Docs.RT);
        int ds = Docs.daysLeft(this, Docs.SOAT);
        soatShort.setText(ds == Docs.NONE ? "" : ds < 0 ? "SOAT vencido" : "SOAT " + ds + (ds == 1 ? " día" : " días"));
        soatShort.setTextColor(Docs.level(this, Docs.SOAT) >= Docs.URGENT ? Ui.ERROR : Ui.ACCENT);
        String alert = Docs.alertText(this);
        if (alert == null) {
            docAlert.setVisibility(View.GONE);
        } else {
            String urgent = Docs.mostUrgent(this);
            boolean red = Docs.level(this, urgent) >= Docs.URGENT;
            docAlert.setText(alert);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(12));
            bg.setColor(red ? 0xFFE53935 : Ui.ACCENT);
            docAlert.setBackground(bg);
            Drawable warn = getDrawable(R.drawable.ic_warning).mutate();
            warn.setTint(Color.WHITE);
            warn.setBounds(0, 0, dp(14), dp(14));
            docAlert.setCompoundDrawables(warn, null, null, null);
            docAlert.setVisibility(View.VISIBLE);
        }
    }

    // ---------- Music bar ----------

    private View buildMusicBar() {
        LinearLayout c = glass(new LinearLayout(this), 16);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(10), 0, dp(12), 0);
        c.addView(control(R.drawable.ic_prev, false, () -> nowPlaying.skip(false)), new LinearLayout.LayoutParams(dp(38), dp(38)));
        playBtn = control(R.drawable.ic_play, true, () -> nowPlaying.playPause());
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(38), dp(38));
        plp.setMargins(dp(6), 0, dp(6), 0);
        c.addView(playBtn, plp);
        c.addView(control(R.drawable.ic_next, false, () -> nowPlaying.skip(true)), new LinearLayout.LayoutParams(dp(38), dp(38)));

        LinearLayout song = new LinearLayout(this);
        song.setGravity(Gravity.CENTER_VERTICAL);
        sourceIcon = new ImageView(this);
        sourceIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        sourceIcon.setPadding(dp(5), dp(5), dp(5), dp(5));
        GradientDrawable art = new GradientDrawable();
        art.setCornerRadius(dp(8));
        art.setColor(dark ? 0x1FFFFFFF : 0x14000000);
        sourceIcon.setBackground(art);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(38), dp(38));
        slp.leftMargin = dp(12);
        song.addView(sourceIcon, slp);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(10), 0, dp(10), 0);
        songTitle = left(Ui.text(this, "", 13, txt));
        songTitle.setTypeface(Typeface.DEFAULT_BOLD);
        songTitle.setSingleLine(true);
        songTitle.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(songTitle);
        songArtist = left(Ui.text(this, "", 10, sub));
        songArtist.setSingleLine(true);
        songArtist.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(songArtist);
        song.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        Ui.pressable(song, 0.98f);
        song.setOnClickListener(v -> openMusic());
        c.addView(song, new LinearLayout.LayoutParams(0, -1, 1f));

        progress = new LevelBar(this);
        progress.setTrack(sep);
        LinearLayout.LayoutParams prl = new LinearLayout.LayoutParams(0, dp(4), 1f);
        prl.rightMargin = dp(12);
        c.addView(progress, prl);
        musicApps = new LinearLayout(this);
        musicApps.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        c.addView(musicApps, new LinearLayout.LayoutParams(-2, dp(40)));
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
        weatherMore.setText("↑" + w.max + "° ↓" + w.min + "°   💧" + w.humidity + "%   " + w.wind + " km/h");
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
        gpsLine.setText("GPS en vivo");
    }

    private final Runnable gpsWatch = new Runnable() {
        public void run() {
            if (SystemClock.elapsedRealtime() - lastGpsAt > GPS_STALE_MS) {
                String why = gpsProblem();
                gauge.setNoFix(why);
                gpsLine.setText("GPS: " + why);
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
        glass(dock, 16);
        dock.addView(dockIcon(R.drawable.ic_compass, "Mapa", this::openMaps), weight());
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
