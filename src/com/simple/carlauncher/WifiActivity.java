package com.simple.carlauncher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/**
 * Wi-Fi screen: shows the network the unit is on and the one it always comes back to, and lets
 * the driver switch the automatic reconnection on or off. "Other networks" opens the system list.
 */
public class WifiActivity extends Activity {

    private final Handler handler = new Handler();
    private TextView state, detail, saved, signal;
    private ImageView bigIcon;
    private GradientDrawable iconBg;
    private Switch autoSw, keepSw;
    private int txt, sub;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        txt = Ui.text1(this);
        sub = Ui.text2(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(10), dp(16), dp(16));
        root.setBackground(Ui.background(this));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.iconButton(this, R.drawable.ic_back, 44, false, this::finish),
                new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView title = Ui.text(this, "WiFi", 22, txt);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.START);
        title.setPadding(dp(14), 0, 0, 0);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(top, new LinearLayout.LayoutParams(-1, dp(56)));

        LinearLayout body = new LinearLayout(this);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, 0, 1f);
        blp.topMargin = dp(10);
        root.addView(body, blp);

        // Left: current connection.
        LinearLayout now = new LinearLayout(this);
        now.setOrientation(LinearLayout.VERTICAL);
        now.setGravity(Gravity.CENTER);
        now.setPadding(dp(24), dp(20), dp(24), dp(20));
        now.setBackground(Ui.card(this));
        bigIcon = new ImageView(this);
        bigIcon.setPadding(dp(22), dp(22), dp(22), dp(22));
        iconBg = new GradientDrawable();
        iconBg.setShape(GradientDrawable.OVAL);
        bigIcon.setBackground(iconBg);
        bigIcon.setColorFilter(Color.WHITE);
        now.addView(bigIcon, new LinearLayout.LayoutParams(dp(110), dp(110)));
        state = Ui.text(this, "", 24, txt);
        state.setTypeface(Typeface.DEFAULT_BOLD);
        state.setPadding(0, dp(16), 0, dp(4));
        now.addView(state);
        detail = Ui.text(this, "", 14, sub);
        now.addView(detail);
        signal = Ui.text(this, "", 13, sub);
        signal.setPadding(0, dp(4), 0, 0);
        now.addView(signal);
        body.addView(now, new LinearLayout.LayoutParams(0, -1, 1f));

        // Right: the usual network and the options.
        LinearLayout opts = new LinearLayout(this);
        opts.setOrientation(LinearLayout.VERTICAL);
        opts.setPadding(dp(18), dp(16), dp(18), dp(16));
        opts.setBackground(Ui.card(this));
        TextView cap = left(Ui.text(this, "RED DE SIEMPRE", 11, sub));
        cap.setLetterSpacing(0.12f);
        opts.addView(cap);
        saved = left(Ui.text(this, "", 20, txt));
        saved.setTypeface(Typeface.DEFAULT_BOLD);
        saved.setPadding(0, dp(4), 0, dp(12));
        opts.addView(saved);
        autoSw = switchRow(opts, "Conectar automáticamente", "Al arrancar o si se corta, vuelve a la última red conectada");
        autoSw.setOnCheckedChangeListener((b, on) -> {
            WifiKeeper.setAutoConnect(this, on);
            refresh();
        });
        keepSw = switchRow(opts, "Encender el WiFi solo", "Si la radio arranca con el WiFi apagado, lo enciende");
        keepSw.setOnCheckedChangeListener((b, on) -> WifiKeeper.setKeepOn(this, on));
        TextView how = left(Ui.text(this, "Al dar contacto enciende el WiFi y busca tu red cada 10 s; "
                + "se conecta apenas aparece (por ejemplo, el punto de acceso de tu teléfono).", 12, sub));
        how.setSingleLine(false);
        how.setPadding(0, dp(14), 0, 0);
        opts.addView(how);
        opts.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));
        LinearLayout buttons = new LinearLayout(this);
        buttons.addView(button("Conectar ahora", true, () -> {
            WifiKeeper.kick(this);
            handler.postDelayed(this::refresh, 800);
        }), new LinearLayout.LayoutParams(0, dp(48), 1f));
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, dp(48), 1f);
        b2.leftMargin = dp(10);
        buttons.addView(button("Elegir otra red", false, this::openSystemWifi), b2);
        opts.addView(buttons);
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(0, -1, 1f);
        olp.leftMargin = dp(12);
        body.addView(opts, olp);
        setContentView(root);
    }

    private Switch switchRow(LinearLayout parent, String label, String hint) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(10), 0, dp(10));
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.addView(left(Ui.text(this, label, 16, txt)));
        TextView h = left(Ui.text(this, hint, 11, sub));
        h.setSingleLine(false);
        t.addView(h);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        Switch s = new Switch(this);
        s.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        s.setTrackTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT_LIGHT));
        r.addView(s);
        parent.addView(r);
        View d = new View(this);
        d.setBackgroundColor(Ui.isDark(this) ? Ui.STROKE : 0x26FFFFFF);
        parent.addView(d, new LinearLayout.LayoutParams(-1, dp(1)));
        return s;
    }

    private TextView button(String label, boolean primary, Runnable r) {
        TextView b = Ui.text(this, label, 15, primary ? Color.WHITE : txt);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(primary ? Ui.ACCENT : Ui.fill(this));
        b.setBackground(bg);
        Ui.pressable(b, 0.95f);
        b.setOnClickListener(v -> r.run());
        return b;
    }

    private void openSystemWifi() {
        for (Intent i : new Intent[]{new Intent(android.provider.Settings.ACTION_WIFI_SETTINGS),
                new Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS)}) {
            try {
                startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            } catch (Exception ignored) { }
        }
    }

    private void refresh() {
        String conn = WifiKeeper.connectedSsid(this);
        String usual = WifiKeeper.savedSsid(this);
        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        boolean on = wm != null && wm.isWifiEnabled();
        if (!conn.isEmpty()) {
            state.setText("Conectado");
            detail.setText(conn);
            iconBg.setColor(0xFF2BB673);
            bigIcon.setImageResource(R.drawable.ic_wifi);
            WifiInfo info = wm.getConnectionInfo();
            int bars = info == null ? 0 : WifiManager.calculateSignalLevel(info.getRssi(), 5);
            signal.setText("Señal " + new String[]{"muy débil", "débil", "regular", "buena", "excelente"}[Math.max(0, Math.min(4, bars))]);
        } else {
            state.setText(on ? "Sin conexión" : "WiFi apagado");
            String st = WifiKeeper.status(this);
            detail.setText(st.isEmpty() ? (on ? "Buscando redes…" : "") : st);
            iconBg.setColor(on ? Ui.ACCENT : 0xFF5A5F68);
            bigIcon.setImageResource(on ? R.drawable.ic_wifi : R.drawable.ic_wifi_off);
            signal.setText("");
        }
        saved.setText(usual.isEmpty() ? "Aún ninguna" : usual);
        autoSw.setChecked(WifiKeeper.autoConnect(this));
        keepSw.setChecked(WifiKeeper.keepOn(this));
    }

    private final Runnable tick = new Runnable() {
        public void run() {
            refresh();
            handler.postDelayed(this, 2000);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        WifiKeeper.kick(this);
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    private TextView left(TextView tv) {
        tv.setGravity(Gravity.START);
        return tv;
    }

    private int dp(int v) {
        return Ui.dp(this, v);
    }
}
