package com.simple.carlauncher;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.wifi.ScanResult;
import android.net.wifi.SupplicantState;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.Log;

import java.util.List;

/**
 * Keeps the head unit on the Wi-Fi it always uses (usually the phone's hotspot). It remembers the
 * last network it was connected to and, whenever Wi-Fi drops or the car is switched on, turns
 * Wi-Fi on (if allowed) and reconnects to that network as soon as it shows up in a scan.
 * The system's own auto-join often gives up on these units after ACC off/on; this retries.
 */
public class WifiKeeper extends Service {

    private static final String TAG = "WifiKeeper";
    static final String ACTION_KICK = "com.simple.carlauncher.WIFI_KICK";

    /** Fast retries for the first minutes after a kick (phone hotspot still starting), then slow. */
    private static final long FAST_MS = 10_000, SLOW_MS = 60_000, FAST_WINDOW_MS = 4 * 60_000;

    private final Handler handler = new Handler();
    private WifiManager wifi;
    private long kickedAt;
    private boolean othersDisabled;

    // ---------- Settings and state shared with the Wi-Fi screen ----------

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("wifi", Context.MODE_PRIVATE);
    }

    static boolean autoConnect(Context c) {
        return prefs(c).getBoolean("auto", true);
    }

    static void setAutoConnect(Context c, boolean on) {
        prefs(c).edit().putBoolean("auto", on).apply();
        if (on) kick(c);
    }

    /** Turn Wi-Fi on by itself when the car starts (the unit often comes up with it off). */
    static boolean keepOn(Context c) {
        return prefs(c).getBoolean("keep_on", true);
    }

    static void setKeepOn(Context c, boolean on) {
        prefs(c).edit().putBoolean("keep_on", on).apply();
        if (on) kick(c);
    }

    /** The network to come back to: the last one the unit was connected to. */
    static String savedSsid(Context c) {
        return prefs(c).getString("ssid", "");
    }

    static String status(Context c) {
        return prefs(c).getString("status", "");
    }

    /** Ask the service to check now (car on, screen opened, button pressed). */
    static void kick(Context c) {
        try {
            c.startService(new Intent(c, WifiKeeper.class).setAction(ACTION_KICK));
        } catch (Exception ignored) { }
    }

    /** Network name without the quotes Android puts around it; "" when unknown. */
    static String clean(String ssid) {
        if (ssid == null || ssid.equals("<unknown ssid>") || ssid.equals("0x")) return "";
        if (ssid.length() >= 2 && ssid.startsWith("\"") && ssid.endsWith("\"")) return ssid.substring(1, ssid.length() - 1);
        return ssid;
    }

    /** Connected Wi-Fi name, or "" when not connected. */
    static String connectedSsid(Context c) {
        WifiManager wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm == null || !wm.isWifiEnabled()) return "";
        ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo ni = cm == null ? null : cm.getNetworkInfo(ConnectivityManager.TYPE_WIFI);
        WifiInfo info = wm.getConnectionInfo();
        if (info == null || info.getNetworkId() == -1) return "";
        if (ni != null && !ni.isConnected() && info.getSupplicantState() != SupplicantState.COMPLETED) return "";
        return clean(info.getSSID());
    }

    // ---------- Service ----------

    @Override
    public void onCreate() {
        super.onCreate();
        wifi = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        IntentFilter f = new IntentFilter();
        f.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        f.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        f.addAction(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction("com.nwd.action.ACTION_MCU_STATE_CHANGE"); // ACC on (1)
        registerReceiver(events, f);
        kickedAt = SystemClock.elapsedRealtime();
        handler.post(check);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_KICK.equals(intent.getAction())) {
            kickedAt = SystemClock.elapsedRealtime();
            handler.removeCallbacks(check);
            handler.post(check);
        }
        return START_STICKY;
    }

    private final BroadcastReceiver events = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (WifiManager.SCAN_RESULTS_AVAILABLE_ACTION.equals(a)) {
                connectIfVisible();
                return;
            }
            if ("com.nwd.action.ACTION_MCU_STATE_CHANGE".equals(a)
                    && i.getByteExtra("extra_mcu_state", (byte) -1) != 1) {
                return; // only ACC on
            }
            if (Intent.ACTION_SCREEN_ON.equals(a) || "com.nwd.action.ACTION_MCU_STATE_CHANGE".equals(a)) {
                kickedAt = SystemClock.elapsedRealtime();
            }
            handler.removeCallbacks(check);
            handler.postDelayed(check, 1500);
        }
    };

    private final Runnable check = new Runnable() {
        public void run() {
            long next = SystemClock.elapsedRealtime() - kickedAt < FAST_WINDOW_MS ? FAST_MS : SLOW_MS;
            try {
                if (step()) next = SLOW_MS;
            } catch (Exception e) {
                Log.w(TAG, "check failed", e); // e.g. missing permission on a test device
            }
            handler.removeCallbacks(this);
            handler.postDelayed(this, next);
        }
    };

    /** One check. Returns true when connected (nothing to do). */
    private boolean step() {
        if (wifi == null) return true;
        String now = connectedSsid(this);
        if (!now.isEmpty()) {
            if (!now.equals(savedSsid(this))) Log.d(TAG, "remember " + now);
            prefs(this).edit().putString("ssid", now).putString("status", "Conectado a " + now).apply();
            if (othersDisabled) reenableOthers();
            return true;
        }
        if (!wifi.isWifiEnabled()) {
            if (keepOn(this) && autoConnect(this)) {
                Log.d(TAG, "Wi-Fi off, turning it on");
                setStatus("Encendiendo el WiFi…");
                wifi.setWifiEnabled(true);
            } else {
                setStatus("WiFi apagado");
            }
            return false;
        }
        if (!autoConnect(this) || savedSsid(this).isEmpty()) {
            setStatus(savedSsid(this).isEmpty() ? "Conéctate una vez a tu red y la recordaré" : "Sin conexión");
            return false;
        }
        setStatus("Buscando " + savedSsid(this) + "…");
        if (!wifi.startScan()) connectIfVisible(); // scan refused (throttled): use the last results
        return false;
    }

    /** After a scan: if the usual network is in range, connect to it. */
    private void connectIfVisible() {
        if (wifi == null || !autoConnect(this) || !wifi.isWifiEnabled()) return;
        String target = savedSsid(this);
        if (target.isEmpty() || !connectedSsid(this).isEmpty()) return;
        boolean visible = false;
        try {
            List<ScanResult> results = wifi.getScanResults();
            if (results != null) {
                for (ScanResult r : results) {
                    if (target.equals(r.SSID)) {
                        visible = true;
                        break;
                    }
                }
            }
        } catch (SecurityException e) {
            visible = true; // cannot read the scan (no location permission): just try
        }
        if (!visible) {
            setStatus(target + " no está cerca todavía");
            return;
        }
        WifiConfiguration conf = configFor(target);
        if (conf == null) {
            setStatus("La red " + target + " ya no está guardada");
            return;
        }
        Log.d(TAG, "connecting to " + target);
        setStatus("Conectando a " + target + "…");
        othersDisabled = true;
        wifi.enableNetwork(conf.networkId, true);
        wifi.reconnect();
    }

    private WifiConfiguration configFor(String ssid) {
        try {
            List<WifiConfiguration> list = wifi.getConfiguredNetworks();
            if (list == null) return null;
            for (WifiConfiguration c : list) {
                if (ssid.equals(clean(c.SSID))) return c;
            }
        } catch (SecurityException ignored) { }
        return null;
    }

    /** enableNetwork(id, true) pauses the other saved networks; give them back once connected. */
    private void reenableOthers() {
        othersDisabled = false;
        try {
            List<WifiConfiguration> list = wifi.getConfiguredNetworks();
            if (list == null) return;
            for (WifiConfiguration c : list) wifi.enableNetwork(c.networkId, false);
        } catch (SecurityException ignored) { }
    }

    private void setStatus(String s) {
        prefs(this).edit().putString("status", s).apply();
    }

    @Override
    public void onDestroy() {
        unregisterReceiver(events);
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
