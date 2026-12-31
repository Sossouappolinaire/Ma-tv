package com.example.matv;

import android.app.Activity;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

public class SettingsActivity extends Activity {

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setPadding(24, 24, 24, 24);

        TextView help = new TextView(this);
        help.setText("Liens de vos playlists M3U autorisées (un par ligne) :");

        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_URI
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMinLines(5);
        input.setGravity(Gravity.TOP);
        input.setHint("https://exemple.com/playlist.m3u");
        input.setText(getSharedPreferences("matv", MODE_PRIVATE).getString("sources", ""));

        Button save = Ui.bouton(this, "💾 Enregistrer et importer", Ui.VIOLET);
        save.setOnClickListener(v -> {
            getSharedPreferences("matv", MODE_PRIVATE).edit()
                    .putString("sources", input.getText().toString().trim())
                    .apply();
            android.widget.Toast.makeText(this, "✅ Enregistré", android.widget.Toast.LENGTH_SHORT).show();
            finish();
        });

        root.addView(Ui.retour(this));
        root.addView(help);
        root.addView(input);
        root.addView(save);
        Button mesChaines = Ui.bouton(this, "📡 Voir les chaînes de mes playlists", Ui.VIOLET);
        mesChaines.setOnClickListener(v -> startActivity(new android.content.Intent(this, ChainesActivity.class)));
        Ui.ajouter(root, mesChaines, 12);

        Button vider = Ui.bouton(this, "", Ui.TXT);
        vider.setText("🧹 Vider le cache (" + taille(getCacheDir()) / 1048576 + " Mo)");
        vider.setOnClickListener(v -> {
            Ui.occupe(vider, "Nettoyage…");
            new android.webkit.WebView(this).clearCache(true);
            new Thread(() -> {
                long libere = effacer(getCacheDir());
                // La liste téléchargée ne sert plus quand la recherche est terminée
                java.io.File index = new java.io.File(getFilesDir(), "index.m3u");
                if (getSharedPreferences("tvkouame_affiches", MODE_PRIVATE).getBoolean("fini", false)) {
                    long t = index.length();
                    if (index.delete()) libere += t;
                }
                final long mo = libere / 1048576;
                runOnUiThread(() -> {
                    Ui.libre(vider);
                    vider.setText("✅ Cache vidé (" + mo + " Mo libérés)");
                });
            }).start();
        });
        Ui.ajouter(root, vider, 12);
        Button genres = Ui.bouton(this, "🎯 Mes préférences TV Célestin", Ui.VIOLET);
        genres.setOnClickListener(v -> choisirGenres());
        Ui.ajouter(root, genres, 12);
        setContentView(root);
    }

    /** Cases à cocher : TV Célestin ne programme que les genres choisis. */
    private void choisirGenres() {
        java.util.Set<String> exclus = Planning.exclus(this);
        boolean[] coches = new boolean[Planning.GENRES.length];
        for (int i = 0; i < coches.length; i++) coches[i] = !exclus.contains(Planning.GENRES[i]);
        new android.app.AlertDialog.Builder(this)
                .setTitle("Que voulez-vous voir ?")
                .setMultiChoiceItems(Planning.GENRES, coches, (d, i, coche) -> coches[i] = coche)
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Enregistrer", (d, w) -> {
                    java.util.Set<String> refuses = new java.util.HashSet<>();
                    for (int i = 0; i < coches.length; i++)
                        if (!coches[i]) refuses.add(Planning.GENRES[i]);
                    if (refuses.size() == coches.length) {
                        android.widget.Toast.makeText(this, "Cochez au moins un genre.",
                                android.widget.Toast.LENGTH_LONG).show();
                        return;
                    }
                    getSharedPreferences("celestin", MODE_PRIVATE).edit()
                            .putStringSet("genres_exclus", refuses).putBoolean("auto", true).apply();
                    Planning.liberer(this);     // la suite du programme est refaite
                })
                .show();
    }

    private static long taille(java.io.File f) {
        java.io.File[] l = f.listFiles();
        if (l == null) return f.length();
        long t = 0;
        for (java.io.File x : l) t += taille(x);
        return t;
    }

    /** Vide un dossier et renvoie les octets libérés. */
    private static long effacer(java.io.File dossier) {
        long t = 0;
        java.io.File[] l = dossier.listFiles();
        if (l != null)
            for (java.io.File x : l) {
                if (x.isDirectory()) t += effacer(x);
                long n = x.isFile() ? x.length() : 0;
                if (x.delete()) t += n;
            }
        return t;
    }
}
