package com.simple.carlauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Calendar;

/**
 * SOAT and Revisión Técnica: editable expiry dates and details, with the status of each
 * (valid, expiring soon, expired) and how many days before expiry the warnings start.
 */
public class DocsActivity extends Activity {

    /** One paper's widgets, refreshed after every change. */
    private final class Card {
        final String doc;
        GradientDrawable statusBg;
        TextView big, unit, when, state;
        LevelBar bar;
        TextView[] values;
        String[] keys;

        Card(String doc) {
            this.doc = doc;
        }
    }

    private Card soat, rt;
    private TextView plate;
    private final TextView[] warnChips = new TextView[Docs.WARN_CHOICES.length];
    private int txt, sub;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        txt = Ui.text1(this);
        sub = Ui.text2(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(10), dp(16), dp(12));
        root.setBackground(Ui.background(this));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.iconButton(this, R.drawable.ic_back, 44, false, this::finish),
                new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(14), 0, 0, 0);
        TextView title = left(Ui.text(this, "Documentos del vehículo", 22, txt));
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titles.addView(title);
        titles.addView(left(Ui.text(this, "SOAT y revisión técnica vigentes: obligatorios para circular en Perú", 12, sub)));
        top.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        plate = Ui.text(this, "", 16, txt);
        plate.setTypeface(Typeface.DEFAULT_BOLD);
        plate.setLetterSpacing(0.12f);
        plate.setPadding(dp(16), dp(8), dp(16), dp(8));
        GradientDrawable pbg = new GradientDrawable();
        pbg.setCornerRadius(dp(8));
        pbg.setColor(Ui.isDark(this) ? 0xFF24272C : 0xF2FFFFFF);
        pbg.setStroke(dp(2), Ui.ACCENT);
        plate.setBackground(pbg);
        if (!Ui.isDark(this)) plate.setTextColor(0xFF17191C);
        Ui.pressable(plate, 0.94f);
        plate.setOnClickListener(v -> askText("Placa del vehículo", "plate", "ABC-123", true));
        top.addView(plate);
        root.addView(top, new LinearLayout.LayoutParams(-1, dp(56)));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        LinearLayout cards = new LinearLayout(this);
        soat = new Card(Docs.SOAT);
        rt = new Card(Docs.RT);
        cards.addView(buildCard(soat, R.drawable.ic_shield, "Seguro obligatorio de accidentes",
                new String[]{"soat_company", "soat_policy"}, new String[]{"Aseguradora", "N.º de póliza"},
                new String[]{"Ej.: Rímac, Pacífico, La Positiva", "Número del certificado"}),
                new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, -2, 1f);
        rlp.leftMargin = dp(12);
        cards.addView(buildCard(rt, R.drawable.ic_inspection, "Inspección técnica vehicular (CITV)",
                new String[]{"rt_center", "rt_cert"}, new String[]{"Centro de inspección", "N.º de certificado"},
                new String[]{"Nombre del CITV", "Número del certificado"}), rlp);
        body.addView(cards);
        body.addView(buildWarnRow());
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, 0, 1f);
        slp.topMargin = dp(8);
        root.addView(scroll, slp);
        setContentView(root);
    }

    private View buildCard(Card card, int icon, String subtitle, String[] keys, String[] labels, String[] hints) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(Ui.card(this));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView iv = new ImageView(this);
        iv.setImageResource(icon);
        iv.setColorFilter(Ui.ACCENT);
        head.addView(iv, new LinearLayout.LayoutParams(dp(30), dp(30)));
        LinearLayout ht = new LinearLayout(this);
        ht.setOrientation(LinearLayout.VERTICAL);
        ht.setPadding(dp(10), 0, 0, 0);
        TextView name = left(Ui.text(this, Docs.label(card.doc).toUpperCase(), 16, txt));
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setLetterSpacing(0.08f);
        ht.addView(name);
        ht.addView(left(Ui.text(this, subtitle, 11, sub)));
        head.addView(ht, new LinearLayout.LayoutParams(0, -2, 1f));
        card.state = Ui.text(this, "", 11, Color.WHITE);
        card.state.setTypeface(Typeface.DEFAULT_BOLD);
        card.state.setPadding(dp(10), dp(4), dp(10), dp(4));
        head.addView(card.state);
        c.addView(head);

        // Status: days left, big, on a colour that follows the urgency.
        LinearLayout status = new LinearLayout(this);
        status.setOrientation(LinearLayout.VERTICAL);
        status.setPadding(dp(16), dp(10), dp(16), dp(12));
        card.statusBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0, 0});
        card.statusBg.setCornerRadius(dp(14));
        status.setBackground(card.statusBg);
        LinearLayout num = new LinearLayout(this);
        num.setGravity(Gravity.BOTTOM);
        card.big = Ui.text(this, "", 44, Color.WHITE);
        card.big.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        card.big.setIncludeFontPadding(false);
        num.addView(card.big);
        card.unit = Ui.text(this, "", 15, 0xCCFFFFFF);
        card.unit.setPadding(dp(8), 0, 0, dp(6));
        num.addView(card.unit);
        status.addView(num);
        card.when = left(Ui.text(this, "", 13, 0xE6FFFFFF));
        status.addView(card.when);
        card.bar = new LevelBar(this);
        card.bar.setTrack(0x40FFFFFF);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, dp(4));
        blp.topMargin = dp(10);
        status.addView(card.bar, blp);
        Ui.pressable(status, 0.98f);
        status.setOnClickListener(v -> pickDate(card.doc));
        LinearLayout.LayoutParams stl = new LinearLayout.LayoutParams(-1, -2);
        stl.setMargins(0, dp(12), 0, dp(6));
        c.addView(status, stl);

        // Editable details.
        card.keys = keys;
        card.values = new TextView[keys.length + 1];
        for (int i = 0; i < keys.length; i++) {
            String key = keys[i], label = labels[i], hint = hints[i];
            card.values[i] = fieldRow(c, label, () -> askText(label, key, hint, false));
        }
        card.values[keys.length] = fieldRow(c, "Fecha de vencimiento", () -> pickDate(card.doc));

        LinearLayout buttons = new LinearLayout(this);
        buttons.addView(button("Cambiar fecha", false, () -> pickDate(card.doc)), new LinearLayout.LayoutParams(0, dp(44), 1f));
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, dp(44), 1f);
        b2.leftMargin = dp(8);
        buttons.addView(button("Renové hoy (+1 año)", true, () -> confirmRenew(card.doc)), b2);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
        bl.topMargin = dp(10);
        c.addView(buttons, bl);
        return c;
    }

    private TextView fieldRow(LinearLayout parent, String label, Runnable edit) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(2), dp(9), dp(2), dp(9));
        r.addView(left(Ui.text(this, label, 13, sub)), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView v = Ui.text(this, "", 14, txt);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        r.addView(v);
        ImageView pen = new ImageView(this);
        pen.setImageResource(R.drawable.ic_edit);
        pen.setColorFilter(Ui.ACCENT);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(18), dp(18));
        plp.leftMargin = dp(10);
        r.addView(pen, plp);
        Ui.pressable(r, 0.98f);
        r.setOnClickListener(x -> edit.run());
        parent.addView(r);
        View d = new View(this);
        d.setBackgroundColor(Ui.isDark(this) ? Ui.STROKE : 0x26FFFFFF);
        parent.addView(d, new LinearLayout.LayoutParams(-1, dp(1)));
        return v;
    }

    private View buildWarnRow() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(10), dp(16), dp(10));
        row.setBackground(Ui.card(this));
        ImageView bell = new ImageView(this);
        bell.setImageResource(R.drawable.ic_bell);
        bell.setColorFilter(Ui.ACCENT);
        row.addView(bell, new LinearLayout.LayoutParams(dp(22), dp(22)));
        TextView t = left(Ui.text(this, "Avisarme antes del vencimiento", 14, txt));
        t.setPadding(dp(10), 0, dp(12), 0);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        for (int i = 0; i < Docs.WARN_CHOICES.length; i++) {
            int days = Docs.WARN_CHOICES[i];
            TextView chip = Ui.text(this, days + " días", 13, Color.WHITE);
            chip.setPadding(dp(14), dp(8), dp(14), dp(8));
            Ui.pressable(chip, 0.92f);
            chip.setOnClickListener(v -> {
                Docs.setWarnDays(this, days);
                refresh();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.leftMargin = dp(6);
            row.addView(chip, lp);
            warnChips[i] = chip;
        }
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(12);
        wrap.addView(row, lp);
        TextView note = left(Ui.text(this, "El aviso sale en la pantalla de inicio y en el saludo por voz al encender el carro. "
                + "Toca la fecha o cualquier dato para corregirlo.", 11, sub));
        note.setSingleLine(false);
        note.setPadding(dp(4), dp(8), dp(4), 0);
        wrap.addView(note);
        return wrap;
    }

    private TextView button(String label, boolean primary, Runnable r) {
        TextView b = Ui.text(this, label, 14, Color.WHITE);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(primary ? Ui.ACCENT : Ui.fill(this));
        b.setBackground(bg);
        if (!primary) b.setTextColor(txt);
        Ui.pressable(b, 0.95f);
        b.setOnClickListener(v -> r.run());
        return b;
    }

    // ---------- Editing ----------

    private void pickDate(String doc) {
        Calendar cal = Calendar.getInstance();
        long exp = Docs.expiry(this, doc);
        if (exp != 0) cal.setTimeInMillis(exp);
        else cal.add(Calendar.YEAR, 1);
        DatePickerDialog d = new DatePickerDialog(this, android.R.style.Theme_Material_Dialog_Alert,
                (view, y, m, day) -> {
                    Docs.setExpiry(this, doc, y, m, day);
                    refresh();
                }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH));
        d.setTitle("Vencimiento del " + (Docs.SOAT.equals(doc) ? "SOAT" : "certificado de revisión técnica"));
        d.show();
    }

    private void confirmRenew(String doc) {
        Calendar next = Calendar.getInstance();
        next.add(Calendar.YEAR, 1);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("¿Renovaste " + (Docs.SOAT.equals(doc) ? "el SOAT" : "la revisión técnica") + " hoy?")
                .setMessage("La nueva fecha de vencimiento será el " + Docs.dateText(next.getTimeInMillis())
                        + ". Si tu certificado dice otra fecha, usa «Cambiar fecha».")
                .setPositiveButton("Sí, renové hoy", (dl, w) -> {
                    Docs.renewToday(this, doc);
                    Toast.makeText(this, "¡Listo! " + Docs.label(doc) + " renovado", Toast.LENGTH_SHORT).show();
                    refresh();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void askText(String title, String key, String hint, boolean caps) {
        EditText input = new EditText(this);
        input.setInputType(caps ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setText(Docs.field(this, key));
        input.setHint(hint);
        input.setSelectAllOnFocus(true);
        input.setTextSize(22);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(title)
                .setView(input)
                .setPositiveButton("Guardar", (d, w) -> {
                    String s = input.getText().toString();
                    Docs.setField(this, key, caps ? s.toUpperCase() : s);
                    refresh();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // ---------- Display ----------

    private void refresh() {
        String p = Docs.field(this, "plate");
        plate.setText(p.isEmpty() ? "PLACA" : p);
        show(soat);
        show(rt);
        int warn = Docs.warnDays(this);
        for (int i = 0; i < warnChips.length; i++) {
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(12));
            boolean on = Docs.WARN_CHOICES[i] == warn;
            bg.setColor(on ? Ui.ACCENT : Ui.fill(this));
            warnChips[i].setBackground(bg);
            warnChips[i].setTextColor(on ? Color.WHITE : txt);
        }
    }

    private void show(Card card) {
        int days = Docs.daysLeft(this, card.doc);
        int level = Docs.level(this, card.doc);
        long exp = Docs.expiry(this, card.doc);
        int[] colors;
        String state;
        switch (level) {
            case Docs.EXPIRED: colors = new int[]{0xFFE53935, 0xFF8E1B1B}; state = "VENCIDO"; break;
            case Docs.URGENT: colors = new int[]{0xFFFF5A1F, 0xFFB3260E}; state = "URGENTE"; break;
            case Docs.SOON: colors = new int[]{0xFFFFA23A, 0xFFE0661A}; state = "POR VENCER"; break;
            case Docs.OK: colors = new int[]{0xFF2BB673, 0xFF15784A}; state = "VIGENTE"; break;
            default: colors = new int[]{0xFF5A5F68, 0xFF33363C}; state = "SIN DATOS"; break;
        }
        if (Docs.RT.equals(card.doc) && level == Docs.EXPIRED) state = "VENCIDA";
        card.statusBg.setColors(colors);
        GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(dp(10));
        pill.setColor(colors[0]);
        card.state.setBackground(pill);
        card.state.setText(state);

        if (days == Docs.NONE) {
            card.big.setText("—");
            card.unit.setText("");
            card.when.setText("Toca para poner la fecha de vencimiento");
            card.bar.setLevel(0);
        } else if (days < 0) {
            card.big.setText(String.valueOf(-days));
            card.unit.setText(-days == 1 ? "día vencido" : "días vencido");
            card.when.setText("Venció el " + Docs.dateText(exp));
            card.bar.setLevel(0);
        } else {
            card.big.setText(String.valueOf(days));
            card.unit.setText(days == 1 ? "día restante" : "días restantes");
            card.when.setText((days == 0 ? "Vence hoy, " : "Vence el ") + Docs.dateText(exp));
            card.bar.setLevel(Math.min(1f, days / 365f));
        }
        for (int i = 0; i < card.keys.length; i++) {
            String v = Docs.field(this, card.keys[i]);
            card.values[i].setText(v.isEmpty() ? "Agregar" : v);
            card.values[i].setTextColor(v.isEmpty() ? sub : txt);
        }
        card.values[card.keys.length].setText(Docs.shortDate(exp));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private TextView left(TextView tv) {
        tv.setGravity(Gravity.START);
        return tv;
    }

    private int dp(int v) {
        return Ui.dp(this, v);
    }
}
