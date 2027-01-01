package com.example.matv;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int TXT = 0xFF1B1B1F, TXT2 = 0xFF6B6B73, JAUNE = 0xFFFFD54F, VIOLET = 0xFF008751;
    static final int OR = 0xFFFFC400;
    /** Décoche le bouton qui attend son 2e toucher. */
    private static Runnable arme;

    static void fenetre(Activity a) { a.requestWindowFeature(Window.FEATURE_NO_TITLE); }
    static int dp(Context c, int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
    static GradientDrawable fond() { return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Color.WHITE, 0xFFF7F7FA}); }
    static GradientDrawable rond(int couleur, int rayon, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(couleur);
        g.setCornerRadius(dp(c, rayon));
        return g;
    }
    static TextView texte(Context c, String t, int taille, int couleur, boolean gras) {
        TextView v = new TextView(c);
        v.setText(t);
        v.setTextSize(taille);
        v.setTextColor(couleur);
        if (gras) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }
    /** Logo de la chaîne : pastille « TV » suivie de « K » ou « Ce ». */
    static void logo(LinearLayout parent, String nom) {
        Context c = parent.getContext();
        LinearLayout l = new LinearLayout(c);
        l.setBackground(rond(0xFF15151B, 10, c));
        l.setPadding(dp(c, 4), dp(c, 3), dp(c, 10), dp(c, 3));
        l.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView tv = texte(c, "TV", 14, Color.WHITE, true);
        tv.setBackground(rond(VIOLET, 7, c));
        tv.setPadding(dp(c, 6), dp(c, 2), dp(c, 6), dp(c, 2));
        l.addView(tv);
        TextView n = texte(c, " " + nom, 18, OR, true);
        l.addView(n);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(dp(c, 6), dp(c, 4), 0, dp(c, 4));
        parent.addView(l, lp);
    }

    /** Bouton occupé : roue de progression et bouton bloqué. */
    static void occupe(Button b, String texte) {
        if (b.getTag() == null) b.setTag(b.getText());
        b.setEnabled(false);
        if (!(b.getForeground() instanceof Progression.Reflet)) b.setForeground(new Progression.Reflet());
        b.setText(texte);
        android.graphics.drawable.Drawable d = new android.widget.ProgressBar(b.getContext()).getIndeterminateDrawable();
        d.setTint(b.getCurrentTextColor());   // roue visible sur tous les fonds
        d.setBounds(0, 0, dp(b.getContext(), 22), dp(b.getContext(), 22));
        b.setCompoundDrawables(d, null, null, null);
        if (d instanceof android.graphics.drawable.Animatable) ((android.graphics.drawable.Animatable) d).start();
    }
    static void libre(Button b) {
        if (b.getTag() != null) b.setText((CharSequence) b.getTag());
        b.setTag(null);
        if (b.getForeground() instanceof Progression.Reflet) {
            ((Progression.Reflet) b.getForeground()).stop();
            b.setForeground(null);
        }
        b.setCompoundDrawables(null, null, null, null);
        b.setEnabled(true);
    }
    static void ajouter(LinearLayout parent, View v, int haut) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(parent.getContext(), haut);
        parent.addView(v, lp);
    }
    static Button bouton(Context c, String t, int couleur) {
        // 1er toucher : le bouton change de couleur. 2e toucher : l'action se lance.
        final boolean rouge = Color.red(couleur) >= 0x80 && Color.green(couleur) < 0x60 && Color.blue(couleur) < 0x80;
        Button b = new Button(c) {
            private android.graphics.drawable.Drawable fondAvant;
            private android.content.res.ColorStateList texteAvant;

            @Override
            public boolean performClick() {
                if (fondAvant == null) {
                    if (arme != null) arme.run();   // un seul bouton coché à la fois
                    fondAvant = getBackground();
                    texteAvant = getTextColors();
                    setBackground(appui(rond(rouge ? Color.BLACK : 0xFFD50000, 12, getContext())));
                    setTextColor(Color.WHITE);
                    arme = this::decocher;
                    return true;
                }
                decocher();
                arme = null;
                return super.performClick();
            }

            private void decocher() {
                if (fondAvant == null) return;
                setBackground(fondAvant);
                setTextColor(texteAvant);
                fondAvant = null;
            }

            @Override
            protected void onDetachedFromWindow() {
                if (fondAvant != null) { decocher(); arme = null; }
                super.onDetachedFromWindow();
            }
        };
        b.setText(t);
        b.setTextColor(Color.WHITE);
        b.setBackground(appui(rond(couleur, 12, c)));
        b.setAllCaps(false);
        b.setTextSize(15);
        return b;
    }
    /** Effet visible quand on touche le bouton. */
    static android.graphics.drawable.RippleDrawable appui(GradientDrawable fond) {
        return new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x55888888), fond, null);
    }
    /** Effet d'appui pour les tuiles et les textes cliquables. */
    static void tactile(View v) {
        android.util.TypedValue t = new android.util.TypedValue();
        v.getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, t, true);
        v.setForeground(v.getContext().getDrawable(t.resourceId));
    }
    /** Bouton « ← Retour » des écrans. */
    static Button retour(android.app.Activity a) {
        Button b = bouton(a, "← Retour", TXT);
        b.setOnClickListener(v -> a.finish());
        return b;
    }
    static Button boutonContour(Context c, String t, int couleur) {
        Button b = bouton(c, t, 0x11000000);
        b.setTextColor(couleur);
        return b;
    }
}
