package com.example.matv;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ListView;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Accueil : tuiles, programmes de TV Célestin par catégorie et chaînes de TV Kouamé. */
public class MainActivity extends Activity {

    private ListView liste;
    private final List<Object> lignes = new ArrayList<>();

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
                tuile("▶", "YouTube", YoutubeActivity.class, false),
                tuile("📡", "Chaînes", ChainesActivity.class, false)), 16);
        android.widget.Button sossou = Ui.bouton(this, "📺 TV Sossou", Ui.VIOLET);
        sossou.setOnClickListener(v -> startActivity(new Intent(this, SossouActivity.class)));
        Ui.ajouter(carte, sossou, 10);
        android.widget.Button favoris = Ui.bouton(this, "⭐ TV Kouamé Direct Favoris", Ui.VIOLET);
        favoris.setOnClickListener(v -> startActivity(
                new Intent(this, TvKouameActivity.class).putExtra("favoris", true)));
        Ui.ajouter(carte, favoris, 10);
        contenu.addView(carte);

        Ui.ajouter(contenu, Ui.texte(this, "Menu", 18, Ui.TXT, true), 18);
        Ui.ajouter(contenu, rangee(0xFFFFF4CC,
                tuile("🎞", "Films", FilmsYoutubeActivity.class, false),
                tuile("🗓", "Programme", ProgrammeActivity.class, false),
                tuile("⚙", "Paramètres", SettingsActivity.class, false)), 8);

        liste = new ListView(this);
        liste.setDivider(null);
        liste.addHeaderView(contenu, null, false);
        liste.setAdapter(sections);
        page.addView(liste, new LinearLayout.LayoutParams(-1, 0, 1));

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
        importerChaines();
        lignes.clear();
        ajouterCelestin();
        ajouterChaines();
        sections.notifyDataSetChanged();
    }

    private long importe;

    /** Importe les chaînes du serveur à l'ouverture (au plus toutes les 10 minutes). */
    private void importerChaines() {
        if (!getSharedPreferences("tvkouame_affiches", MODE_PRIVATE).getBoolean("code_ok", false)) return;
        if (System.currentTimeMillis() - importe < 600_000L) return;
        importe = System.currentTimeMillis();
        new Thread(() -> {
            if (TvKouameActivity.importerServeur(this) == 0) { importe = 0; return; }
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                lignes.clear();
                ajouterCelestin();
                ajouterChaines();
                sections.notifyDataSetChanged();
            });
        }).start();
    }

    // ---------- Grille de TV Célestin : en direct puis à suivre ----------

    private void ajouterCelestin() {
        lignes.add("🎬 TV Célestin");
        Planning.completer(this);
        long maintenant = System.currentTimeMillis();
        List<JSONObject> aVenir = new ArrayList<>();
        for (JSONObject o : Planning.tout(this)) if (Planning.fin(o) > maintenant) aVenir.add(o);
        for (int i = 0; i < aVenir.size(); i += 2)
            lignes.add(aVenir.subList(i, Math.min(i + 2, aVenir.size())).toArray(new JSONObject[0]));
        if (aVenir.isEmpty())
            lignes.add(new Info("Aucun film à diffuser. Touchez ici pour actualiser les vidéos.", FilmsYoutubeActivity.class));
        lignes.add(new Info("📅 Voir les programmes par date", null));
    }

    private void historique() {
        Map<String, StringBuilder> jours = new LinkedHashMap<>();
        for (JSONObject o : Planning.tout(this)) {
            String j = Planning.jour(o.optLong("h"));
            if (!jours.containsKey(j)) jours.put(j, new StringBuilder());
            jours.get(j).append(Planning.heure(o.optLong("h"))).append("  ").append(o.optString("titre")).append("\n\n");
        }
        if (jours.isEmpty()) {
            android.widget.Toast.makeText(this, "Aucun programme enregistré.", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        List<String> dates = new ArrayList<>(jours.keySet());
        Collections.reverse(dates);
        new android.app.AlertDialog.Builder(this)
                .setTitle("Programmes par date")
                .setItems(dates.toArray(new String[0]), (d, i) -> new android.app.AlertDialog.Builder(this)
                        .setTitle(dates.get(i))
                        .setMessage(jours.get(dates.get(i)))
                        .setPositiveButton("← Retour", (x, y) -> historique())
                        .show())
                .setNegativeButton("Fermer", null)
                .show();
    }

    private static String icone(String categorie) {
        switch (categorie) {
            case "Point d'accord": return "🤝";
            case "Prédications LMTV": return "🙏";
            case "Musique chrétienne":
            case "URHC Chants": return "🎵";
            case "URHC TV": return "📡";
            case "En fon":
            case "Bénin": return "🇧🇯";
            case "Action": return "💥";
            case "Vidéos françaises": return "🇫🇷";
            case "Burkina": return "🇧🇫";
            case "Côte d'Ivoire": return "🇨🇮";
            case "Gabon": return "🇬🇦";
            case "Sénégal": return "🇸🇳";
            case "Cameroun": return "🇨🇲";
            case "Togo": return "🇹🇬";
            case "Vidéos chrétiennes": return "✝";
            case "IA": return "🤖";
            case "Nigeria": return "🇳🇬";
            case "Ghana": return "🇬🇭";
            case "Chine": return "🇨🇳";
            default: return "📁";
        }
    }

    private static String duree(int s) {
        if (s <= 0) return "";
        if (s < 60) return s + " s";
        int h = s / 3600, m = (s % 3600) / 60;
        return h == 0 ? m + " min" : h + " h " + (m < 10 ? "0" : "") + m;
    }

    // ---------- Chaînes de TV Kouamé qui marchent ----------

    private void ajouterChaines() {
        TvKouameActivity.chargerFrancais(this);
        List<String[]> chaines = new ArrayList<>();      // {nom, pays, adresse, logo}
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream(new File(getFilesDir(), "affiches.tsv")), "UTF-8"))) {
            String l;
            while ((l = r.readLine()) != null) {
                String[] t = l.split("\t");
                if (t.length >= 3) chaines.add(new String[]{t[0], t[1], t[2], t.length > 3 ? t[3] : ""});
            }
        } catch (Exception ignore) { }      // pas encore d'analyse
        final String ordre = "BJ,TG,CI,NE,BF,SN,NG,GH";
        Collections.sort(chaines, (x, y) -> {
            int a = x[1].isEmpty() ? -1 : ordre.indexOf(x[1]), b = y[1].isEmpty() ? -1 : ordre.indexOf(y[1]);
            String kx = TvKouameActivity.categorie(x[0]), ky = TvKouameActivity.categorie(y[0]);
            int k = Integer.compare(TvKouameActivity.rangCategorie(kx), TvKouameActivity.rangCategorie(ky));
            if (k == 0) k = kx.compareTo(ky);
            if (k == 0) k = Integer.compare(TvKouameActivity.rangLangue(x[2], x[1]),
                    TvKouameActivity.rangLangue(y[2], y[1]));
            if (k != 0) return k;
            int r = Integer.compare(a < 0 ? 1000 : a, b < 0 ? 1000 : b);
            return r != 0 ? r : x[0].compareToIgnoreCase(y[0]);
        });
        lignes.add("📺 TV Kouamé (" + chaines.size() + " chaînes)");
        if (chaines.isEmpty())
            lignes.add(new Info("Aucune chaîne pour l'instant. Touchez ici et tapez le code chaîne.", TvKouameActivity.class));
        for (int i = 0; i < chaines.size(); ) {
            String k = TvKouameActivity.categorie(chaines.get(i)[0]);
            int fin = i;
            while (fin < chaines.size() && k.equals(TvKouameActivity.categorie(chaines.get(fin)[0]))) fin++;
            lignes.add(k + " (" + (fin - i) + ")");
            for (; i < fin; i += 3)
                lignes.add(chaines.subList(i, Math.min(i + 3, fin)).toArray(new String[0][]));
            i = fin;
        }
    }

    // ---------- Affichage ----------

    private static final class Info {
        final String texte;
        final Class<?> ecran;
        Info(String t, Class<?> e) { texte = t; ecran = e; }
    }

    private final BaseAdapter sections = new BaseAdapter() {
        @Override public int getCount() { return lignes.size(); }
        @Override public Object getItem(int i) { return lignes.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public boolean areAllItemsEnabled() { return false; }
        @Override public boolean isEnabled(int i) { return false; }
        @Override public int getViewTypeCount() { return 4; }
        @Override public int getItemViewType(int i) {
            Object o = lignes.get(i);
            return o instanceof String ? 0 : o instanceof JSONObject[] ? 1 : o instanceof Info ? 2 : 3;
        }

        @Override public View getView(int i, View vieux, ViewGroup parent) {
            Object o = lignes.get(i);
            int m = Ui.dp(MainActivity.this, 14);
            if (o instanceof String || o instanceof Info) {
                boolean titre = o instanceof String;
                TextView t = vieux != null ? (TextView) vieux
                        : Ui.texte(MainActivity.this, "", titre ? 18 : 14, titre ? Ui.TXT : Ui.TXT2, titre);
                t.setPadding(m, titre ? m : m / 2, m, m / 2);
                t.setText(titre ? (String) o : ((Info) o).texte);
                if (!titre) t.setOnClickListener(v -> {
                    if (((Info) o).ecran == null) historique();
                    else startActivity(new Intent(MainActivity.this, ((Info) o).ecran));
                });
                return t;
            }
            if (o instanceof JSONObject[]) {
                JSONObject[] duo = (JSONObject[]) o;
                LinearLayout r = vieux != null ? (LinearLayout) vieux : new LinearLayout(MainActivity.this);
                r.setPadding(m, 0, m, Ui.dp(MainActivity.this, 10));
                r.removeAllViews();
                for (int k = 0; k < 2; k++) {
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
                    lp.setMargins(Ui.dp(MainActivity.this, 4), 0, Ui.dp(MainActivity.this, 4), 0);
                    r.addView(k < duo.length ? carteVideo(duo[k]) : new View(MainActivity.this), lp);
                }
                return r;
            }
            String[][] trio = (String[][]) o;
            LinearLayout r = vieux != null ? (LinearLayout) vieux : new LinearLayout(MainActivity.this);
            r.setPadding(m, 0, m, Ui.dp(MainActivity.this, 10));
            r.removeAllViews();
            for (int k = 0; k < 3; k++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
                lp.setMargins(Ui.dp(MainActivity.this, 3), 0, Ui.dp(MainActivity.this, 3), 0);
                r.addView(k < trio.length ? carteChaine(trio[k]) : new View(MainActivity.this), lp);
            }
            return r;
        }
    };

    private View carte(String image, String secours, int hauteur, String nom, String detail) {
        LinearLayout c = colonne();
        FrameLayout cadre = new FrameLayout(this);
        cadre.setBackground(Ui.rond(0xFF23232B, 12, this));
        TextView t = Ui.texte(this, secours, 24, 0xFFFFFFFF, true);
        t.setGravity(Gravity.CENTER);
        ImageView v = new ImageView(this);
        int m = Ui.dp(this, 4);
        v.setPadding(m, m, m, m);
        cadre.addView(t, new FrameLayout.LayoutParams(-1, -1));
        cadre.addView(v, new FrameLayout.LayoutParams(-1, -1));
        Images.charger(v, image);
        c.addView(cadre, new LinearLayout.LayoutParams(-1, Ui.dp(this, hauteur)));
        TextView n = Ui.texte(this, nom, 12, Ui.TXT, false);
        n.setLines(2);
        n.setEllipsize(TextUtils.TruncateAt.END);
        c.addView(n);
        if (!detail.isEmpty()) c.addView(Ui.texte(this, detail, 11, Ui.TXT2, false));
        Ui.tactile(c);
        return c;
    }

    private View carteChaine(String[] ch) {
        View c = carte(ch[3], ch[0].substring(0, Math.min(2, ch[0].length())).toUpperCase(), 90, ch[0], "");
        c.setOnClickListener(v -> startActivity(new Intent(this, TvKouameActivity.class).putExtra("url", ch[2])));
        return c;
    }

    private View carteVideo(JSONObject o) {
        long h = o.optLong("h");
        boolean direct = h <= System.currentTimeMillis();
        String horaire = direct ? "🔴 EN DIRECT depuis " + Planning.heure(h) : "⏰ " + Planning.heure(h);
        String categorie = o.optString("c", "Mes vidéos");
        View c = carte("https://i.ytimg.com/vi/" + o.optString("id") + "/mqdefault.jpg", "🎬", 100,
                o.optString("titre"), horaire + "\n" + icone(categorie) + " " + categorie + " · ⏱ " + duree(o.optInt("d")));
        c.setOnClickListener(v -> {
            if (direct) startActivity(new Intent(this, CelestinActivity.class));
            else android.widget.Toast.makeText(this, "Diffusion à " + Planning.heure(h),
                    android.widget.Toast.LENGTH_SHORT).show();
        });
        return c;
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
