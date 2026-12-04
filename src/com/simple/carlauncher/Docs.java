package com.simple.carlauncher;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/**
 * Vehicle papers that Peru requires on the road: SOAT (compulsory traffic-accident insurance)
 * and the Revisión Técnica (CITV inspection certificate). The driver types the expiry dates and
 * details; the home screen, the voice greeting and the documents screen warn before they expire.
 */
final class Docs {

    private Docs() { }

    static final String SOAT = "soat", RT = "rt";

    /** Days before expiry when the warnings start; the driver can change it. */
    static final int[] WARN_CHOICES = {7, 15, 30, 60};
    private static final int DEFAULT_WARN = 30;

    /** Unknown date (never entered). */
    static final int NONE = Integer.MIN_VALUE;

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("docs", Context.MODE_PRIVATE);
    }

    static String label(String doc) {
        return SOAT.equals(doc) ? "SOAT" : "Revisión técnica";
    }

    // ---------- Expiry date (midnight, local time, in millis; 0 = not set) ----------

    static long expiry(Context c, String doc) {
        return prefs(c).getLong(doc + "_exp", 0);
    }

    static void setExpiry(Context c, String doc, int year, int month, int day) {
        Calendar cal = Calendar.getInstance();
        cal.clear();
        cal.set(year, month, day);
        prefs(c).edit().putLong(doc + "_exp", cal.getTimeInMillis())
                .remove(doc + "_spoken").apply();
    }

    /** Renewed today: both papers are valid for one year from the renewal day. */
    static void renewToday(Context c, String doc) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.YEAR, 1);
        setExpiry(c, doc, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH));
    }

    /** Whole days from today to the expiry day: 0 = expires today, negative = expired. */
    static int daysLeft(Context c, String doc) {
        long exp = expiry(c, doc);
        if (exp == 0) return NONE;
        Calendar today = Calendar.getInstance();
        Calendar t = Calendar.getInstance();
        t.clear();
        t.set(today.get(Calendar.YEAR), today.get(Calendar.MONTH), today.get(Calendar.DAY_OF_MONTH));
        return (int) Math.round((exp - t.getTimeInMillis()) / 86_400_000.0);
    }

    static String dateText(long millis) {
        if (millis == 0) return "Sin fecha";
        return new SimpleDateFormat("d 'de' MMMM 'de' yyyy", new Locale("es", "PE")).format(millis);
    }

    static String shortDate(long millis) {
        if (millis == 0) return "—";
        return new SimpleDateFormat("dd/MM/yyyy", new Locale("es", "PE")).format(millis);
    }

    // ---------- Free text fields: insurer, policy, inspection centre, certificate, plate ----------

    static String field(Context c, String key) {
        return prefs(c).getString(key, "");
    }

    /** The car's plate: what the driver typed, or the owner's plate by default. */
    static String plate(Context c) {
        String p = field(c, "plate");
        return p.isEmpty() ? DEFAULT_PLATE : p;
    }

    static final String DEFAULT_PLATE = "C4O-211";

    static void setField(Context c, String key, String value) {
        prefs(c).edit().putString(key, value == null ? "" : value.trim()).apply();
    }

    static int warnDays(Context c) {
        return prefs(c).getInt("warn_days", DEFAULT_WARN);
    }

    static void setWarnDays(Context c, int days) {
        prefs(c).edit().putInt("warn_days", days).apply();
    }

    // ---------- Status ----------

    static final int OK = 0, SOON = 1, URGENT = 2, EXPIRED = 3, UNKNOWN = -1;

    static int level(Context c, String doc) {
        int d = daysLeft(c, doc);
        if (d == NONE) return UNKNOWN;
        if (d < 0) return EXPIRED;
        if (d <= 7) return URGENT;
        if (d <= warnDays(c)) return SOON;
        return OK;
    }

    /** "Vence en 12 días", "Vence mañana", "Vence hoy", "Venció hace 3 días", "Sin fecha". */
    static String status(Context c, String doc) {
        int d = daysLeft(c, doc);
        if (d == NONE) return "Agrega la fecha de vencimiento";
        if (d < -1) return "Venció hace " + (-d) + " días";
        if (d == -1) return "Venció ayer";
        if (d == 0) return "Vence hoy";
        if (d == 1) return "Vence mañana";
        return "Vence en " + d + " días";
    }

    /** The most urgent of both papers (expired or inside the warning window), or null. */
    static String mostUrgent(Context c) {
        String worst = null;
        int worstDays = Integer.MAX_VALUE;
        for (String doc : new String[]{SOAT, RT}) {
            int lv = level(c, doc);
            if (lv < SOON) continue;
            int d = daysLeft(c, doc);
            if (d < worstDays) {
                worstDays = d;
                worst = doc;
            }
        }
        return worst;
    }

    /** Home-screen alert: "SOAT · vence en 12 días", or null when both are fine. */
    static String alertText(Context c) {
        String doc = mostUrgent(c);
        if (doc == null) return null;
        String s = status(c, doc);
        return label(doc) + " · " + Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }

    /** Sentence for the voice greeting, or null. Spoken at most once a day per paper. */
    static String spokenWarning(Context c) {
        StringBuilder sb = new StringBuilder();
        String today = new SimpleDateFormat("yyyyMMdd", Locale.US).format(System.currentTimeMillis());
        SharedPreferences.Editor e = prefs(c).edit();
        for (String doc : new String[]{SOAT, RT}) {
            int lv = level(c, doc);
            if (lv < SOON) continue;
            if (today.equals(prefs(c).getString(doc + "_spoken", ""))) continue;
            e.putString(doc + "_spoken", today);
            int d = daysLeft(c, doc);
            String name = SOAT.equals(doc) ? "El SOAT" : "La revisión técnica";
            if (d < 0) sb.append(name).append(" está vencido. Renuévalo cuanto antes. ");
            else if (d == 0) sb.append(name).append(" vence hoy. ");
            else if (d == 1) sb.append(name).append(" vence mañana. ");
            else sb.append(name).append(" vence en ").append(d).append(" días. ");
        }
        e.apply();
        String s = sb.toString().trim();
        // "está vencido" agrees with SOAT; the inspection is feminine.
        return s.isEmpty() ? null : s.replace("La revisión técnica está vencido", "La revisión técnica está vencida");
    }
}
