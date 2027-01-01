package com.example.matv;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Accueil : les télévisions, les vidéos, et en bas le programme et les paramètres. Rien n'est répété. */
public class MainActivity extends Activity {

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = colonne();
        page.setBackgroundColor(0xFF062A1C);
        page.setFitsSystemWindows(true);

        LinearLayout contenu = colonne();
        int p = Ui.dp(this, 14);
        contenu.setPadding(p, p, p, p);

        contenu.addView(new Drapeau(this), new LinearLayout.LayoutParams(-1, Ui.dp(this, 190)));

        Ui.ajouter(contenu, Ui.texte(this, "Télévision", 18, Color.WHITE, true), 22);
        Ui.ajouter(contenu, rangee(0xFF008751,
                tuile("📺", "TV Sossou", SossouActivity.class),
                tuile("📡", "TV Kouamé", TvKouameActivity.class),
                tuile("🎬", "TV Célestin", CelestinActivity.class)), 8);
        android.widget.Button favoris = Ui.bouton(this, "⭐ Mes chaînes favorites", 0xFFFCD116);
        favoris.setTextColor(0xFF1B1B1F);
        favoris.setOnClickListener(v -> startActivity(
                new Intent(this, TvKouameActivity.class).putExtra("favoris", true)));
        Ui.ajouter(contenu, favoris, 10);

        Ui.ajouter(contenu, Ui.texte(this, "Vidéos", 18, Color.WHITE, true), 22);
        Ui.ajouter(contenu, rangee(0xFFB80F26,
                tuile("▶", "YouTube", YoutubeActivity.class),
                tuile("🎵", "TikTok", TikTokActivity.class)), 8);

        Ui.ajouter(contenu, Ui.texte(this, "Séries africaines", 18, Color.WHITE, true), 22);
        Ui.ajouter(contenu, rangee(0xFF008751,
                lien("🎭", "A+ Ivoire", "https://www.youtube.com/@AplusIvoire_divertissement/videos"),
                lien("📺", "RTI", "https://www.youtube.com/user/RTIOFFICIEL/streams"),
                lien("🎬", "A+ sur Canal+", "https://play.google.com/store/search?q=canal%2B&c=apps")), 8);

        Ui.ajouter(contenu, rangee(0xFF008751,
                lien("🌍", "Afro Séries", "https://www.youtube.com/@AfroSeries_Officiel"),
                lien("🎥", "Nollywood TV", "https://www.youtube.com/@Nollywoodtvfr/videos")), 8);

        ScrollView defile = new ScrollView(this);
        defile.addView(contenu);
        page.addView(defile, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView signature = Ui.texte(this, "★  En Dieu nous comptons  ★", 17, 0xFFFCD116, false);
        signature.setTypeface(android.graphics.Typeface.create("serif", android.graphics.Typeface.BOLD_ITALIC));
        signature.setGravity(Gravity.CENTER);
        signature.setPadding(0, p / 2, 0, p / 2);
        page.addView(signature);

        LinearLayout bas = new LinearLayout(this);
        bas.setBackgroundColor(0xFFFFFFFF);
        bas.setElevation(Ui.dp(this, 8));
        String[] noms = {"🏠\nAccueil", "🗓\nProgramme", "⚙\nParamètres"};
        Class<?>[] ecrans = {null, ProgrammeActivity.class, SettingsActivity.class};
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
        importerChaines();
    }

    private long importe;

    /** Importe les chaînes du serveur à l'ouverture (au plus toutes les 10 minutes). */
    private void importerChaines() {
        if (!getSharedPreferences("tvkouame_affiches", MODE_PRIVATE).getBoolean("code_ok", false)) return;
        if (System.currentTimeMillis() - importe < 600_000L) return;
        importe = System.currentTimeMillis();
        new Thread(() -> {
            if (TvKouameActivity.importerServeur(this) == 0) { importe = 0; return; }
        }).start();
    }

    /** Version plus sombre d'une couleur, pour le dégradé des tuiles. */
    private static int melange(int c) {
        return Color.rgb(Color.red(c) / 2, Color.green(c) / 2, Color.blue(c) / 2);
    }

    private LinearLayout colonne() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView tuile(String icone, String nom, Class<?> ecran) {
        TextView t = Ui.texte(this, icone + "\n" + nom, 14, Color.WHITE, true);
        t.setLineSpacing(Ui.dp(this, 6), 1);
        t.setGravity(Gravity.CENTER);
        Ui.tactile(t);
        t.setOnClickListener(v -> startActivity(new Intent(this, ecran)));
        return t;
    }

    /** Tuile qui ouvre la page officielle dans son application. */
    private TextView lien(String icone, String nom, String adresse) {
        TextView t = tuile(icone, nom, null);
        t.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(adresse)));
            } catch (android.content.ActivityNotFoundException e) {
                android.widget.Toast.makeText(this, "Aucune application pour ouvrir ce lien",
                        android.widget.Toast.LENGTH_SHORT).show();
            }
        });
        return t;
    }

    private LinearLayout rangee(int couleur, TextView... tuiles) {
        LinearLayout r = new LinearLayout(this);
        for (TextView t : tuiles) {
            GradientDrawable fond = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{couleur, melange(couleur)});
            fond.setCornerRadius(Ui.dp(this, 20));
            fond.setStroke(Ui.dp(this, 1), 0x55FCD116);
            t.setBackground(fond);
            t.setElevation(Ui.dp(this, 4));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 104), 1);
            lp.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
            r.addView(t, lp);
        }
        return r;
    }
}
