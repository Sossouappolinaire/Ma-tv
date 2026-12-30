package com.example.matv;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;

/** Accueil : carte d'en-tête, tuiles, programme récent et barre du bas. */
public class MainActivity extends Activity {

    private LinearLayout recents;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = colonne();
        page.setBackground(Ui.fond());
        page.setFitsSystemWindows(true);

        LinearLayout contenu = colonne();
        int p = Ui.dp(this, 14);
        contenu.setPadding(p, p, p, p);

        LinearLayout carte = colonne();
        carte.setPadding(p, p, p, p);
        carte.setBackground(Ui.rond(Ui.OR, 24, this));
        carte.addView(Ui.texte(this, "Bonjour,", 16, Ui.TXT, false));
        carte.addView(Ui.texte(this, "MA TV", 24, Ui.TXT, true));
        Ui.ajouter(carte, rangee(0xFFFFFFFF,
                tuile("📺", "TV Kouamé", TvKouameActivity.class, false),
                tuile("🎬", "TV Célestin", CelestinActivity.class, false),
                tuile("▶", "TV YouTube", FilmsYoutubeActivity.class, true),
                tuile("📡", "Chaînes", ChainesActivity.class, false)), 16);
        contenu.addView(carte);

        Ui.ajouter(contenu, Ui.texte(this, "Menu", 18, Ui.TXT, true), 18);
        Ui.ajouter(contenu, rangee(0xFFFFF4CC,
                tuile("🔎", "YouTube", YoutubeActivity.class, false),
                tuile("🎞", "Films", FilmsYoutubeActivity.class, false),
                tuile("🗓", "Programme", ProgrammeActivity.class, false),
                tuile("⚙", "Paramètres", SettingsActivity.class, false)), 8);

        Ui.ajouter(contenu, Ui.texte(this, "Programme récent", 18, Ui.TXT, true), 18);
        recents = colonne();
        Ui.ajouter(contenu, recents, 8);

        ScrollView defile = new ScrollView(this);
        defile.addView(contenu);
        page.addView(defile, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout bas = new LinearLayout(this);
        bas.setBackgroundColor(0xFFFFFFFF);
        bas.setElevation(Ui.dp(this, 8));
        String[] noms = {"🏠\nAccueil", "📡\nChaînes", "🗓\nProgramme", "⚙\nParamètres"};
        Class<?>[] ecrans = {null, ChainesActivity.class, ProgrammeActivity.class, SettingsActivity.class};
        for (int i = 0; i < noms.length; i++) {
            TextView t = Ui.texte(this, noms[i], 12, i == 0 ? Ui.VIOLET : Ui.TXT2, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, p / 2, 0, p / 2);
            Ui.tactile(t);
            Class<?> c = ecrans[i];
            if (c != null) t.setOnClickListener(v -> startActivity(new Intent(this, c)));
            bas.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
        page.addView(bas);
        setContentView(page);

        // À l'ouverture, tant qu'aucun compte n'est connecté
        if (state == null && !getSharedPreferences("youtube", MODE_PRIVATE).getBoolean("connecte", false)) {
            new android.app.AlertDialog.Builder(this)
                    .setTitle("Connexion à un compte YouTube")
                    .setMessage("Choisissez un compte Gmail de ce téléphone pour importer vos vidéos.")
                    .setPositiveButton("Se connecter", (d, w) -> startActivity(
                            new Intent(this, FilmsYoutubeActivity.class).putExtra("connexion", true)))
                    .setNegativeButton("Plus tard", null)
                    .show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        recents.removeAllViews();
        try {
            JSONArray a = new JSONArray(getSharedPreferences("celestin", MODE_PRIVATE).getString("programme", "[]"));
            for (int i = 0; i < Math.min(5, a.length()); i++) {
                TextView t = Ui.texte(this, "▶  " + a.getJSONObject(i).getString("titre"), 15, Ui.TXT, false);
                int p = Ui.dp(this, 12);
                t.setPadding(p, p, p, p);
                t.setBackground(Ui.rond(0xFFF0F0F4, 14, this));
                Ui.tactile(t);
                t.setOnClickListener(v -> startActivity(new Intent(this, CelestinActivity.class)));
                Ui.ajouter(recents, t, 6);
            }
        } catch (Exception ignore) { }
        if (recents.getChildCount() == 0)
            recents.addView(Ui.texte(this, "Aucun programme validé.", 14, Ui.TXT2, false));
    }

    private LinearLayout colonne() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView tuile(String icone, String nom, Class<?> ecran, boolean tv) {
        TextView t = Ui.texte(this, icone + "\n" + nom, 12, Ui.TXT, true);
        t.setGravity(Gravity.CENTER);
        Ui.tactile(t);
        t.setOnClickListener(v -> startActivity(new Intent(this, ecran).putExtra("tv", tv)));
        return t;
    }

    private LinearLayout rangee(int couleur, TextView... tuiles) {
        LinearLayout r = new LinearLayout(this);
        for (TextView t : tuiles) {
            t.setBackground(Ui.rond(couleur, 16, this));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 82), 1);
            lp.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
            r.addView(t, lp);
        }
        return r;
    }
}
