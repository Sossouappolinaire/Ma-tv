package com.example.matv;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** TV Kouamé : recherche de chaînes reprise de Tv-main, seules les chaînes qui marchent. */
public class TvKouameActivity extends Activity {

    static final String BASE = "https://iptv-org.github.io/iptv/";

    static class Chaine {
        String nom, url, texte, cc = "", logo = "";
    }

    final List<String[]> paysMarche = new ArrayList<>();   // {libellé, code}
    final List<Chaine> affichees = new ArrayList<>();
    final List<Chaine> marche = new ArrayList<>();         // chaînes vérifiées
    volatile Chaine enLecture = null;
    final Set<String> urlsMarche = new HashSet<>();
    final List<View> cachables = new ArrayList<>();

    SharedPreferences prefs;
    volatile boolean arret = false, scanEnCours = false;
    View logoHaut;
    boolean modeFavoris = false;
    LinearLayout barreFavoris;
    Button bReduireVideo;
    private final Runnable cacherBarre = () -> barreFavoris.setVisibility(View.GONE);
    android.widget.FrameLayout cadre;
    LinearLayout coin;
    android.widget.TextView bandeau;
    boolean plein = false, mini = false, direct = false, relancer = false;
    static final int GRILLE = 0, PLEIN = 1, MINI = 2;
    Button bReduire;
    int courant = -1, hauteurVideo;
    String nomActuel = "";

    ExoPlayer player;
    PlayerView vue;
    LinearLayout root, panneauScan;
    GridView grille;
    Affiches adapter;
    LinearLayout commandes;
    Spinner spPays, spCat;
    final List<String> categories = new ArrayList<>();      // "" = toutes
    EditText etRecherche;
    TextView tvInfo, tvEtat, tvScan;
    Progression progres;
    Button bScan;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.fenetre(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("tvkouame_affiches", MODE_PRIVATE);
        hauteurVideo = Ui.dp(this, 220);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.fond());
        root.setFitsSystemWindows(true);
        int p = Ui.dp(this, 14);
        root.setPadding(p, p, p, p);

        ajouter(Ui.retour(this), 0);
        Ui.logo(root, "K");
        logoHaut = root.getChildAt(root.getChildCount() - 1);

        spPays = new Spinner(this);
        spPays.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> a, View v, int pos, long id) {
                filtrer();
            }
            public void onNothingSelected(AdapterView<?> a) {}
        });
        ajouter(spPays, 8);

        spCat = new Spinner(this);
        spCat.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> a, View v, int pos, long id) {
                filtrer();
            }
            public void onNothingSelected(AdapterView<?> a) {}
        });
        ajouter(spCat, 8);

        etRecherche = new EditText(this);
        etRecherche.setHint("Rechercher une chaîne…");
        etRecherche.setSingleLine();
        etRecherche.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b2, int c) {}
            public void onTextChanged(CharSequence s, int a, int b2, int c) {}
            public void afterTextChanged(Editable e) { filtrer(); }
        });
        ajouter(etRecherche, 8);

        Button bProgrammes = Ui.bouton(this, "📅 Chaînes avec programme", Ui.VIOLET);
        bProgrammes.setOnClickListener(v -> Grille.ouvrir(this));
        ajouter(bProgrammes, 8);


        panneauScan = new LinearLayout(this);
        panneauScan.setOrientation(LinearLayout.VERTICAL);
        panneauScan.setBackground(Ui.rond(0xFFF0F0F4, 14, this));
        int q = Ui.dp(this, 10);
        panneauScan.setPadding(q, q, q, q);
        tvScan = Ui.texte(this, "", 13, Ui.TXT2, false);
        progres = new Progression(this);
        bScan = Ui.bouton(this, "🔍 Analyser", Ui.VIOLET);
        bScan.setOnClickListener(v -> {
            if (scanEnCours) { arret = true; Ui.occupe(bScan, "Arrêt…"); }
            else lancerScan();
            if (arret) prefs.edit().putBoolean("pause", true).apply();
        });
        Button bNeuf = Ui.bouton(this, "🔄 Nouvelle recherche", Ui.TXT);
        bNeuf.setOnClickListener(v -> {
            if (scanEnCours) { relancer = true; arret = true; Ui.occupe(bScan, "Redémarrage…"); }
            else rechercherANouveau();
        });
        EditText etCode = new EditText(this);
        etCode.setHint("Code chaîne");
        etCode.setSingleLine();
        Button bCode = Ui.bouton(this, "📥 Importer", Ui.VIOLET);
        bCode.setOnClickListener(v -> {
            if (!etCode.getText().toString().trim().equalsIgnoreCase("arrow")) {
                Toast.makeText(this, "Code chaîne incorrect", Toast.LENGTH_SHORT).show();
            } else if (scanEnCours) {
                Toast.makeText(this, "Arrêtez d'abord la recherche", Toast.LENGTH_SHORT).show();
            } else {
                prefs.edit().putBoolean("code_ok", true).apply();
                etCode.setText("");
                importerDepuisBase();
                Publicites.importerProgrammes();
            }
        });
        panneauScan.addView(etCode);
        panneauScan.addView(bCode, lp(-1, -2, 0f, 6, 0));
        panneauScan.addView(tvScan);
        panneauScan.addView(progres, lp(-1, -2, 0f, 6, 0));
        panneauScan.addView(bScan, lp(-1, -2, 0f, 6, 0));
        panneauScan.addView(bNeuf, lp(-1, -2, 0f, 6, 0));
        root.addView(panneauScan, lp(-1, -2, 0f, 8, 0));

        tvInfo = Ui.texte(this, "Chargement…", 13, Ui.TXT2, false);
        ajouter(tvInfo, 8);

        vue = new PlayerView(this);
        vue.setUseController(false);
        vue.setOnClickListener(v -> toucherVideo());
        vue.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS);   // roue pendant la connexion
        vue.setBackgroundColor(0xFF000000);
        // En plein écran, le logo est posé sur la vidéo pour ne pas lui prendre de place
        cadre = new android.widget.FrameLayout(this);
        cadre.addView(vue, new android.widget.FrameLayout.LayoutParams(-1, -1));
        coin = new LinearLayout(this);
        Ui.logo(coin, "K");
        coin.setVisibility(View.GONE);
        cadre.addView(coin, new android.widget.FrameLayout.LayoutParams(-2, -2));
        // Favoris : un toucher affiche « Précédent » et « Suivant » par-dessus la vidéo
        barreFavoris = new LinearLayout(this);
        barreFavoris.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 48));   // au-dessus du bandeau
        Button avant = Ui.bouton(this, "⏮ Précédent", 0xCC333333);
        Button apres = Ui.bouton(this, "Suivant ⏭", 0xCC333333);
        avant.setOnClickListener(v -> { deplacer(-1); montrerBarre(); });
        apres.setOnClickListener(v -> { deplacer(1); montrerBarre(); });
        barreFavoris.addView(avant, lp(0, -2, 1f, 0, 0));
        barreFavoris.addView(apres, lp(0, -2, 1f, 0, 16));
        bReduireVideo = Ui.bouton(this, "🔽 Réduire", 0xCC333333);
        bReduireVideo.setOnClickListener(v -> afficherMode(MINI));
        barreFavoris.addView(bReduireVideo, lp(0, -2, 1f, 0, 16));
        barreFavoris.setVisibility(View.GONE);
        cadre.addView(barreFavoris, new android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        root.addView(cadre, lp(-1, 0, 1f, 0, 0));
        cadre.setVisibility(View.GONE);

        bandeau = Ui.texte(this, "", 16, Color.WHITE, true);
        bandeau.setSingleLine(true);
        bandeau.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
        bandeau.setMarqueeRepeatLimit(-1);
        bandeau.setHorizontallyScrolling(true);
        bandeau.setBackgroundColor(0xFF8E0F3A);
        bandeau.setVisibility(View.GONE);
        // posé sur le bas de la vidéo pour ne pas réduire sa hauteur
        cadre.addView(bandeau, new android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        tvEtat = Ui.texte(this, "", 14, Color.WHITE, true);
        tvEtat.setGravity(Gravity.CENTER);
        tvEtat.setVisibility(View.GONE);
        root.addView(tvEtat, lp(-1, -2, 0f, 0, 0));

        commandes = new LinearLayout(this);
        Button prec = Ui.bouton(this, "◀ Chaîne −", Ui.VIOLET);
        bReduire = Ui.bouton(this, "🔽 Réduire", 0xFF444444);
        Button fermer = Ui.bouton(this, "✖ Fermer", 0xFF444444);
        Button suiv = Ui.bouton(this, "Chaîne + ▶", Ui.VIOLET);
        prec.setOnClickListener(v -> deplacer(-1));
        suiv.setOnClickListener(v -> deplacer(1));
        fermer.setOnClickListener(v -> fermerLecteur());
        bReduire.setOnClickListener(v -> afficherMode(plein ? MINI : PLEIN));
        commandes.addView(prec, lp(0, -2, 1f, 0, 0));
        commandes.addView(bReduire, lp(0, -2, 1f, 0, 8));
        commandes.addView(fermer, lp(0, -2, 1f, 0, 8));
        commandes.addView(suiv, lp(0, -2, 1f, 0, 8));
        commandes.setVisibility(View.GONE);
        root.addView(commandes, lp(-1, -2, 0f, 0, 0));

        grille = new GridView(this);
        grille.setNumColumns(GridView.AUTO_FIT);
        grille.setColumnWidth(Ui.dp(this, 105));
        grille.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grille.setHorizontalSpacing(Ui.dp(this, 8));
        grille.setVerticalSpacing(Ui.dp(this, 10));
        adapter = new Affiches();
        grille.setAdapter(adapter);
        grille.setOnItemClickListener((a, v, pos, id) -> jouer(pos));
        // Appui long : ajouter ou retirer des favoris
        grille.setOnItemLongClickListener((a, v, pos, id) -> { basculerFavori(affichees.get(pos)); return true; });
        root.addView(grille, lp(-1, 0, 1f, 8, 0));
        cachables.add(grille);

        setContentView(root);

        player = new ExoPlayer.Builder(this).build();
        vue.setPlayer(player);
        player.addListener(new Player.Listener() {
            @Override
            public void onPlayerError(PlaybackException e) {
                tvEtat.setText(nomActuel + "\n⚠ Flux indisponible");
                retirerSiMorte(enLecture);
            }
            @Override
            public void onPlaybackStateChanged(int s) {
                if (s == Player.STATE_READY) {
                    tvEtat.setText(nomActuel + "\n▶ En lecture");
                }
                else if (s == Player.STATE_BUFFERING) tvEtat.setText(nomActuel + "\nChargement…");
            }
        });

        chargerFrancais(this);
        chargerMarche();
        majPaysMarche();
        filtrer();

        if (getIntent().getBooleanExtra("favoris", false)) {
            modeFavoris = true;
            filtrer();
            if (affichees.isEmpty()) {
                modeFavoris = false;
                filtrer();
                Toast.makeText(this, "Aucun favori disponible : restez appuyé sur une chaîne pour l'ajouter.",
                        Toast.LENGTH_LONG).show();
            } else {
                direct = true;   // Retour ramène à l'accueil
                jouer(0);
            }
        }

        // Chaîne choisie sur l'accueil : lecture directe
        String voulue = getIntent().getStringExtra("url");
        for (int i = 0; voulue != null && i < affichees.size(); i++)
            if (affichees.get(i).url.equals(voulue)) { direct = true; jouer(i); break; }

        // La base n'est lue qu'après saisie du code chaîne (retenu ensuite sur ce téléphone)
        bScan.setVisibility(View.GONE);
        if (prefs.getBoolean("code_ok", false)) importerDepuisBase();
        else tvScan.setText("Tapez le code chaîne puis « Importer »");
    }

    void importerDepuisBase() {
        tvScan.setText("Importation des chaînes…");
        progres.setIndeterminate(true);
        new Thread(() -> {
            int recues = importerServeur(this);
            runOnUiThread(() -> {
                if (isDestroyed() || scanEnCours) return;
                progres.setIndeterminate(false);
                if (recues == 0) {
                    tvScan.setText("⚠ Importation impossible. Vérifiez la connexion et réessayez.");
                    return;
                }
                synchronized (marche) { marche.clear(); urlsMarche.clear(); }
                chargerMarche();
                if (courant < 0) { majPaysMarche(); filtrer(); }
                tvScan.setText("✅ " + nbMarche() + " chaînes, mises à jour par le serveur");
                progres.setMax(1);
                progres.setProgress(1);
            });
        }).start();
    }

    LinearLayout.LayoutParams lp(int l, int h, float poids, int haut, int gauche) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(l, h, poids);
        p.topMargin = Ui.dp(this, haut);
        p.leftMargin = Ui.dp(this, gauche);
        return p;
    }

    void ajouter(View v, int hautDp) {
        root.addView(v, lp(-1, -2, 0f, hautDp, 0));
        cachables.add(v);
    }

    // Les boutons de volume changent de chaîne
    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        if (plein && barreFavoris.getVisibility() != View.VISIBLE) {   // télécommande
            if (code == KeyEvent.KEYCODE_DPAD_LEFT) { deplacer(-1); return true; }
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT) { deplacer(1); return true; }
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) { montrerBarre(); return true; }
        }
        if (code == KeyEvent.KEYCODE_CHANNEL_UP) { deplacer(1); return true; }
        if (code == KeyEvent.KEYCODE_CHANNEL_DOWN) { deplacer(-1); return true; }
        if ((plein || mini) && tactile() && code == KeyEvent.KEYCODE_VOLUME_UP) { deplacer(1); return true; }
        if ((plein || mini) && tactile() && code == KeyEvent.KEYCODE_VOLUME_DOWN) { deplacer(-1); return true; }
        return super.onKeyDown(code, e);
    }

    @Override
    public boolean onKeyUp(int code, KeyEvent e) {
        if ((plein || mini) && tactile() && (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN)) return true;
        return super.onKeyUp(code, e);
    }

    @Override
    public void onBackPressed() {
        if (plein || mini) fermerLecteur();
        else super.onBackPressed();
    }

    boolean tactile() {
        return getPackageManager().hasSystemFeature("android.hardware.touchscreen");
    }

    // ---------- Catégories ----------

    /** Catégories mises en avant, toujours en tête. */
    static final String[] PRIORITE = {"🎬 Cinéma", "⚽ Sport", "💞 Novelas", "🅰 Chaînes A+"};

    /** Catégorie d'après le nom affiché : « Nom  (Groupe iptv-org) ». */
    static String categorie(String nom) {
        String connue = CATEGORIES_CONNUES.get(nom);
        if (connue == null) CATEGORIES_CONNUES.put(nom, connue = calculerCategorie(nom));
        return connue;
    }

    private static final java.util.Map<String, String> CATEGORIES_CONNUES =
            new java.util.concurrent.ConcurrentHashMap<>();

    private static String calculerCategorie(String nom) {
        String n = norm(nom), groupe = "";
        Matcher m = Pattern.compile("\\s{2}\\(([^()]*)\\)$").matcher(n);
        if (m.find()) {
            groupe = m.group(1);
            n = n.substring(0, m.start());
        }
        if (n.matches("a ?(\\+|plus\\b).*")) return PRIORITE[3];
        if (n.matches(".*(novela|telenovela).*")) return PRIORITE[2];
        if (groupe.equals("sports") || n.matches(".*\\bsports?\\b.*")) return PRIORITE[1];
        if (groupe.equals("movies") || n.matches(".*\\b(cine|cinema|films?|movies?)\\b.*")) return PRIORITE[0];
        switch (groupe) {
            case "series": return "📺 Séries";
            case "news": return "📰 Infos";
            case "music": return "🎵 Musique";
            case "religious": return "✝ Religion";
            case "kids":
            case "animation": return "🧒 Jeunesse";
            case "documentary": return "🌍 Documentaires";
            case "general":
            case "entertainment": return "🎭 Général et divertissement";
            default: return "📁 Autres";
        }
    }

    /** Adresses des chaînes en français ou en fon, d'après les listes par langue d'iptv-org. */
    static final Set<String> FRANCAIS = Collections.synchronizedSet(new HashSet<>());

    static void chargerFrancais(android.content.Context c) {
        try {
            File f = new File(c.getFilesDir(), "francais.txt");
            if (f.exists()) Collections.addAll(FRANCAIS, lire(f).split("\n"));
        } catch (Exception ignore) { }
    }

    void majFrancais() {
        StringBuilder sb = new StringBuilder();
        for (String langue : new String[]{"fra"}) try {
            String t = get(BASE + "languages/" + langue + ".m3u");
            if (t != null) for (Chaine c : parser(t)) sb.append(c.url).append('\n');
        } catch (Exception ignore) { }          // sans réseau : on garde l'ancienne liste
        if (sb.length() == 0) return;
        try { ecrire(new File(getFilesDir(), "francais.txt"), sb.toString()); } catch (Exception ignore) { }
        Collections.addAll(FRANCAIS, sb.toString().split("\n"));
    }

    /** 0 pour une chaîne en français (liste par langue, ou pays francophone), 1 sinon. */
    static int rangLangue(String url, String cc) {
        if (FRANCAIS.contains(url)) return 0;
        return !cc.isEmpty() && "BJ,TG,CI,NE,BF,SN,ML,GN,GA,CG,CD,FR".contains(cc) ? 0 : 1;
    }

    /** Ajoute à la liste enregistrée les chaînes vérifiées par Supabase. Renvoie le nombre reçu. */
    static synchronized int importerServeur(android.content.Context contexte) {
        org.json.JSONArray a = Supabase.tvChaines();
        if (a == null || a.length() == 0) return 0;
        try {
            File f = new File(contexte.getFilesDir(), "affiches.tsv");
            java.util.Map<String, String> lignes = new java.util.LinkedHashMap<>();
            for (int i = 0; i < a.length(); i++) {
                org.json.JSONArray x = a.getJSONArray(i);
                String url = x.getString(2);
                lignes.put(url, x.getString(0).replace('\t', ' ') + "\t" + x.getString(1) + "\t" + url
                        + "\t" + x.optString(3));
                if (x.optBoolean(4)) FRANCAIS.add(url);
            }
            StringBuilder sb = new StringBuilder();
            for (String l : lignes.values()) sb.append(l).append('\n');
            ecrire(f, sb.toString());
            return a.length();
        } catch (Exception e) {
            return 0;
        }
    }

    static int rangCategorie(String categorie) {
        for (int i = 0; i < PRIORITE.length; i++) if (PRIORITE[i].equals(categorie)) return i;
        return PRIORITE.length;
    }

    void majCategories() {
        int pos = spCat.getSelectedItemPosition();
        String choisie = pos >= 0 && pos < categories.size() ? categories.get(pos) : "";
        java.util.Map<String, Integer> nb = new java.util.LinkedHashMap<>();
        for (String c : PRIORITE) nb.put(c, 0);
        int total;
        synchronized (marche) {
            total = marche.size();
            for (Chaine c : marche) {
                String k = categorie(c.nom);
                nb.put(k, nb.containsKey(k) ? nb.get(k) + 1 : 1);
            }
        }
        categories.clear();
        categories.add("");
        List<String> noms = new ArrayList<>();
        noms.add("Toutes les catégories (" + total + ")");
        for (java.util.Map.Entry<String, Integer> e : nb.entrySet()) {
            categories.add(e.getKey());
            noms.add(e.getKey() + " (" + e.getValue() + ")");
        }
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, noms);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spCat.setAdapter(a);
        spCat.setSelection(Math.max(0, categories.indexOf(choisie)));
    }

    // ---------- Pays ----------

    void majPaysMarche() {
        majCategories();
        String codeChoisi = "";
        int pos = spPays.getSelectedItemPosition();
        if (pos >= 0 && pos < paysMarche.size())
            codeChoisi = paysMarche.get(pos)[1];

        java.util.Map<String, Integer> nb = new java.util.TreeMap<>();
        int total;
        synchronized (marche) {
            total = marche.size();
            for (Chaine c : marche) {
                if (c.cc.isEmpty()) continue;
                Integer n = nb.get(c.cc);
                nb.put(c.cc, n == null ? 1 : n + 1);
            }
        }
        List<String[]> tmp = new ArrayList<>();
        for (java.util.Map.Entry<String, Integer> e : nb.entrySet())
            tmp.add(new String[]{nomPays(e.getKey()) + " (" + e.getValue() + ")", e.getKey()});
        Collator col = Collator.getInstance(Locale.FRENCH);
        Collections.sort(tmp, (x, y) -> col.compare(x[0], y[0]));

        paysMarche.clear();
        paysMarche.add(new String[]{"Tous les pays (" + total + ")", ""});
        paysMarche.addAll(tmp);

        List<String> noms = new ArrayList<>();
        for (String[] x : paysMarche) noms.add(x[0]);
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, noms);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spPays.setAdapter(a);
        for (int i = 0; i < paysMarche.size(); i++)
            if (paysMarche.get(i)[1].equals(codeChoisi)) spPays.setSelection(i);
    }

    static String nomPays(String cc) {
        String n = new Locale("", cc).getDisplayCountry(Locale.FRENCH);
        return (n == null || n.isEmpty()) ? cc : n;
    }

    // ---------- Réseau ----------

    String get(String adresse) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(adresse).openConnection();
        c.setRequestProperty("User-Agent", "MaTV/1.0");
        c.setConnectTimeout(10000);
        c.setReadTimeout(30000);
        if (c.getResponseCode() == 404) return null;
        BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String l;
        while ((l = r.readLine()) != null) sb.append(l).append('\n');
        r.close();
        return sb.toString();
    }

    List<Chaine> parser(String m3u) {
        List<Chaine> res = new ArrayList<>();
        Pattern pg = Pattern.compile("group-title=\"([^\"]*)\"");
        Pattern pi = Pattern.compile("tvg-id=\"([^\"]*)\"");
        Pattern pl = Pattern.compile("tvg-logo=\"([^\"]*)\"");
        String nom = null, groupe = "", cc = "", logo = "";
        for (String l : m3u.split("\\r?\\n")) {
            l = l.trim();
            if (l.startsWith("#EXTINF")) {
                int v = l.lastIndexOf(',');
                nom = v >= 0 ? l.substring(v + 1).trim() : "Chaîne";
                Matcher m = pg.matcher(l);
                groupe = m.find() ? m.group(1).trim() : "";
                cc = "";
                Matcher ml = pl.matcher(l);
                logo = ml.find() ? ml.group(1) : "";
                Matcher mi = pi.matcher(l);
                if (mi.find()) {
                    String id = mi.group(1);
                    int at = id.indexOf('@');
                    String base = at >= 0 ? id.substring(0, at) : id;
                    int dot = base.lastIndexOf('.');
                    if (dot >= 0 && base.length() - dot - 1 == 2)
                        cc = base.substring(dot + 1).toUpperCase(Locale.ROOT);
                }
            } else if (!l.isEmpty() && !l.startsWith("#") && nom != null) {
                Chaine c = new Chaine();
                c.nom = nom.isEmpty() ? "Chaîne" : nom;
                c.url = l;
                c.cc = cc;
                c.logo = logo;
                c.texte = norm(c.nom);
                if (!groupe.isEmpty()) c.nom = c.nom + "  (" + groupe.split(";")[0] + ")";
                res.add(c);
                nom = null;
            }
        }
        return res;
    }

    static String norm(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    // ---------- Analyse automatique des chaînes qui marchent ----------

    boolean testerFlux(String adresse) {
        return testerFlux(adresse, 0);
    }

    /** Vrai seulement si des données vidéo arrivent : pour une liste HLS, on descend jusqu'au segment. */
    boolean testerFlux(String adresse, int niveau) {
        HttpURLConnection c = null;
        try {
            String u = adresse;
            for (int k = 0; k < 4; k++) {
                c = (HttpURLConnection) new URL(u).openConnection();
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(5000);
                c.setReadTimeout(5000);
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13)");
                int code = c.getResponseCode();
                if (code >= 300 && code < 400) {
                    String loc = c.getHeaderField("Location");
                    c.disconnect();
                    if (loc == null) return false;
                    u = new URL(new URL(u), loc).toString();
                    continue;
                }
                if (code != 200) return false;
                String type = c.getContentType();
                type = type == null ? "" : type.toLowerCase(Locale.ROOT);
                try (InputStream in = c.getInputStream()) {
                    byte[] buf = new byte[2048];
                    int n = in.read(buf);
                    if (n <= 0) return false;
                    String tete = new String(buf, 0, n, "UTF-8").trim();
                    if (!tete.startsWith("#EXTM3U")) {
                        if (tete.startsWith("<")) return false;          // page web d'erreur
                        return type.startsWith("video/") || type.startsWith("audio/")
                                || type.contains("octet-stream") || type.contains("mp2t")
                                || niveau > 0;                           // segment d'une liste
                    }
                    // Liste HLS : on la lit en entier (limitée à 256 Ko)
                    java.io.ByteArrayOutputStream tout = new java.io.ByteArrayOutputStream();
                    do { tout.write(buf, 0, n); }
                    while (tout.size() < 262144 && (n = in.read(buf)) > 0);
                    if (niveau >= 2) return false;
                    String suivant = suivantHls(tout.toString("UTF-8"));
                    return suivant != null
                            && testerFlux(new URL(new URL(u), suivant).toString(), niveau + 1);
                }
            }
            return false;
        } catch (Exception e) {
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** Première variante d'une liste principale, sinon le dernier segment (le plus récent). */
    static String suivantHls(String liste) {
        boolean principale = liste.contains("#EXT-X-STREAM-INF");
        String choix = null;
        for (String l : liste.split("\\r?\\n")) {
            l = l.trim();
            if (l.isEmpty() || l.startsWith("#")) continue;
            choix = l;
            if (principale) break;
        }
        return choix;
    }

    /** Chaîne qui ne démarre pas : retirée, seulement si internet fonctionne. */
    void retirerSiMorte(Chaine c) {
        if (c == null) return;
        new Thread(() -> {
            try { if (get(BASE + "countries/bj.m3u") == null) return; }
            catch (Exception e) { return; }
            if (testerFlux(c.url)) return;
            synchronized (marche) {
                for (int i = marche.size() - 1; i >= 0; i--)
                    if (marche.get(i).url.equals(c.url)) marche.remove(i);
                urlsMarche.remove(c.url);
            }
            sauver();
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                majPaysMarche();
                filtrer();
                Toast.makeText(this, "Chaîne retirée : elle ne marche plus", Toast.LENGTH_SHORT).show();
            });
        }).start();
    }

    /** Retire de la liste les chaînes qui ne répondent plus. Sans internet, on garde tout. */
    void retirer(Set<String> mortes) {
        synchronized (marche) {
            if (Collections.disjoint(urlsMarche, mortes)) return;
        }
        try { if (get(BASE + "countries/bj.m3u") == null) return; }
        catch (Exception e) { return; }
        synchronized (marche) {
            for (int i = marche.size() - 1; i >= 0; i--)
                if (mortes.contains(marche.get(i).url)) marche.remove(i);
            urlsMarche.removeAll(mortes);
        }
    }

    void ajouterMarche(Chaine c) {
        synchronized (marche) {
            if (urlsMarche.add(c.url)) marche.add(c);
        }
    }

    int nbMarche() {
        synchronized (marche) { return marche.size(); }
    }

    List<Chaine> dedoublonner(List<Chaine> l) {
        Set<String> vus = new HashSet<>();
        List<Chaine> r = new ArrayList<>();
        for (Chaine c : l) if (vus.add(c.url)) r.add(c);
        return r;
    }

    /** Comme get(), en affichant ce qui est déjà reçu : utile quand la connexion est lente. */
    String telechargerListe(String adresse) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(adresse).openConnection();
        c.setRequestProperty("User-Agent", "MaTV/1.0");
        c.setRequestProperty("Accept-Encoding", "identity");
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        if (c.getResponseCode() != 200) return null;
        final int taille = c.getContentLength();   // -1 si le serveur ne l'indique pas
        final long depart = System.currentTimeMillis();
        ByteArrayOutputStream tout = new ByteArrayOutputStream();
        try (InputStream in = c.getInputStream()) {
            byte[] buf = new byte[8192];
            int n;
            long affiche = 0;
            while (!arret && (n = in.read(buf)) > 0) {
                tout.write(buf, 0, n);
                if (System.currentTimeMillis() - affiche > 300) {
                    affiche = System.currentTimeMillis();
                    int ko = tout.size() / 1024;
                    final int recu = tout.size();
                    final long vitesse = ko * 1000L / Math.max(1, affiche - depart);
                    runOnUiThread(() -> {
                        if (taille > 0) { progres.setMax(taille); progres.setProgress(recu); }
                        tvScan.setText("Téléchargement de la liste : " + ko
                                + (taille > 0 ? " / " + taille / 1024 : "") + " Ko  ·  " + vitesse + " Ko/s");
                    });
                }
            }
        }
        return arret ? null : tout.toString("UTF-8");
    }

    void lancerScan() {
        if (scanEnCours) return;
        scanEnCours = true;
        arret = false;
        prefs.edit().putBoolean("pause", false).apply();
        bScan.setVisibility(View.VISIBLE);
        bScan.setText("⏹ Arrêter");
        tvScan.setText("Préparation de l'analyse…");
        progres.setIndeterminate(true);   // barre animée pendant le téléchargement de la liste
        new Thread(() -> {
            boolean termine = false;
            try {
                File cache = new File(getFilesDir(), "fra.m3u");
                List<Chaine> tous = null;
                int debut = prefs.getInt("index4", 0);
                if (debut > 0 && !prefs.getBoolean("fini4", false) && cache.exists()) {
                    tous = dedoublonner(parser(lire(cache)));
                    if (debut >= tous.size()) tous = null;
                }
                if (tous == null) {
                    debut = 0;
                    String t = telechargerListe(BASE + "languages/fra.m3u");     // chaînes en français seulement
                    if (t == null) throw new Exception("index introuvable");
                    ecrire(cache, t);
                    tous = dedoublonner(parser(t));
                    // on retire les chaînes enregistrées qui ne sont pas en français
                    Set<String> enFrancais = new HashSet<>();
                    for (Chaine c : tous) enFrancais.add(c.url);
                    if (!enFrancais.isEmpty()) synchronized (marche) {
                        for (int k = marche.size() - 1; k >= 0; k--)
                            if (!enFrancais.contains(marche.get(k).url)) marche.remove(k);
                        urlsMarche.retainAll(enFrancais);
                    }
                    prefs.edit().putInt("index4", 0).putBoolean("fini4", false).apply();
                }
                if (debut == 0 || FRANCAIS.isEmpty()) majFrancais();
                // Bénin, voisins et francophones testés en premier : résultats utiles plus vite
                final String priorite = "BJ,TG,CI,NE,BF,SN,NG,GH,ML,CM,GA,CD,CG,GN,FR,BE,CH,CA";
                Collections.sort(tous, (x, y) -> {
                    int k = Integer.compare(rangCategorie(categorie(x.nom)), rangCategorie(categorie(y.nom)));
                    if (k == 0) k = Integer.compare(rangLangue(x.url, x.cc), rangLangue(y.url, y.cc));
                    return k != 0 ? k : Integer.compare(rang(priorite, x.cc), rang(priorite, y.cc));
                });
                final List<Chaine> aTester = tous;
                final int total = aTester.size();
                final AtomicInteger faits = new AtomicInteger(debut);
                runOnUiThread(() -> majScan(faits.get(), total));

                ExecutorService pool = Executors.newFixedThreadPool(24);
                int i = debut;
                while (i < total && !arret) {
                    int fin = Math.min(total, i + 240);
                    List<Callable<Void>> taches = new ArrayList<>();
                    final Set<String> mortes = Collections.synchronizedSet(new HashSet<>());
                    for (int j = i; j < fin; j++) {
                        final Chaine c = aTester.get(j);
                        taches.add(() -> {
                            if (!arret) {
                                if (testerFlux(c.url)) ajouterMarche(c);
                                else mortes.add(c.url);
                            }
                            int f = faits.incrementAndGet();
                            if (f % 10 == 0) runOnUiThread(() -> majScan(f, total));
                            return null;
                        });
                    }
                    pool.invokeAll(taches);
                    if (!arret) {
                        Set<String> enregistrees = new HashSet<>();
                        for (int j = i; j < fin; j++) enregistrees.add(aTester.get(j).url);
                        synchronized (marche) { enregistrees.retainAll(urlsMarche); }
                        int total_ = enregistrees.size();
                        enregistrees.retainAll(mortes);
                        if (enregistrees.size() * 2 <= total_) retirer(mortes);
                    }
                    if (!arret) {
                        prefs.edit().putInt("index4", fin).apply();
                        sauver();
                        runOnUiThread(this::apresLot);
                        i = fin;
                    }
                }
                pool.shutdownNow();
                termine = !arret && i >= total;
                if (termine)
                    prefs.edit().putBoolean("fini4", true)
                            .putLong("date", System.currentTimeMillis()).apply();
            } catch (Exception ignored) {
            }
            sauver();
            final boolean ok = termine;
            runOnUiThread(() -> finScan(ok));
        }).start();
    }

    static int rang(String priorite, String cc) {
        int i = cc.isEmpty() ? -1 : priorite.indexOf(cc);
        return i < 0 ? 1000 : i;
    }

    void majScan(int faits, int total) {
        progres.setIndeterminate(false);
        tvScan.setText("Analyse " + (total > 0 ? faits * 100 / total : 0) + " % : " + faits + " / " + total + "  ·  "
                + nbMarche() + " chaînes qui marchent");
        progres.setMax(total);
        progres.setProgress(faits);
    }

    void apresLot() {
        if (courant < 0) {
            majPaysMarche();
            filtrer();
        }
    }

    void finScan(boolean termine) {
        scanEnCours = false;
        Ui.libre(bScan);
        progres.setIndeterminate(false);
        if (relancer) {
            relancer = false;
            rechercherANouveau();
            return;
        }
        bScan.setVisibility(termine ? View.GONE : View.VISIBLE);
        if (termine) {
            tvScan.setText("✅ Analyse terminée : " + nbMarche() + " chaînes qui marchent");
            bScan.setText("🔍 Analyser à nouveau");
        } else if (arret) {
            tvScan.setText("⏸ Analyse en pause : " + nbMarche() + " chaînes qui marchent");
            bScan.setText("▶ Continuer");
        } else {
            tvScan.setText("⚠ Analyse interrompue (réseau ?) : " + nbMarche() + " chaînes trouvées");
            bScan.setText("▶ Continuer");
        }
        apresLot();
    }

    // ---------- Sauvegarde locale de la liste ----------

    static String lire(File f) throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String l;
        while ((l = r.readLine()) != null) sb.append(l).append('\n');
        r.close();
        return sb.toString();
    }

    static void ecrire(File f, String s) throws Exception {
        File temp = new File(f.getPath() + ".tmp" + Thread.currentThread().getId());
        try (FileOutputStream o = new FileOutputStream(temp)) {
            o.write(s.getBytes("UTF-8"));
        }
        if (!temp.renameTo(f)) throw new java.io.IOException("Enregistrement impossible");
    }

    static String versTsv(List<Chaine> l) {
        StringBuilder sb = new StringBuilder();
        for (Chaine c : l)
            sb.append(c.nom.replace('\t', ' ')).append('\t').append(c.cc)
                    .append('\t').append(c.url).append('\t').append(c.logo).append('\n');
        return sb.toString();
    }

    void sauver() {
        try {
            String t;
            synchronized (marche) { t = versTsv(marche); }
            ecrire(new File(getFilesDir(), "affiches.tsv"), t);
        } catch (Exception ignored) {}
    }

    void lireTsv(String nomFichier) {
        try {
            File f = new File(getFilesDir(), nomFichier);
            if (!f.exists()) return;
            for (String l : lire(f).split("\n")) {
                String[] t = l.split("\t");
                if (t.length < 3) continue;
                Chaine c = new Chaine();
                c.nom = t[0];
                c.cc = t[1];
                c.url = t[2];
                if (t.length > 3) c.logo = t[3];
                c.texte = norm(c.nom);
                ajouterMarche(c);
            }
        } catch (Exception ignored) {}
    }

    void chargerMarche() {
        lireTsv("affiches.tsv");
    }

    // ---------- Liste affichée ----------

    void filtrer() {
        affichees.clear();
        String q = norm(etRecherche.getText().toString().trim());
        int pos = spPays.getSelectedItemPosition();
        String code = pos >= 0 && pos < paysMarche.size() ? paysMarche.get(pos)[1] : "";
        int posCat = spCat.getSelectedItemPosition();
        String voulue = posCat >= 0 && posCat < categories.size() ? categories.get(posCat) : "";
        List<Chaine> source;
        synchronized (marche) { source = new ArrayList<>(marche); }
        for (Chaine c : source) {
            if (!code.isEmpty() && !code.equalsIgnoreCase(c.cc)) continue;
            if (!q.isEmpty() && !c.texte.contains(q)) continue;
            if (!voulue.isEmpty() && !voulue.equals(categorie(c.nom))) continue;
            affichees.add(c);
        }
        // Par catégorie (cinéma, sport, novelas, A+ d'abord), puis Bénin et voisins, puis alphabétique
        Collections.sort(affichees, (x, y) -> {
            String kx = categorie(x.nom), ky = categorie(y.nom);
            int k = Integer.compare(rangCategorie(kx), rangCategorie(ky));
            if (k == 0) k = kx.compareTo(ky);
            if (k == 0) k = Integer.compare(rangLangue(x.url, x.cc), rangLangue(y.url, y.cc));
            if (k != 0) return k;
            int r = Integer.compare(rang("BJ,TG,CI,NE,BF,SN,NG,GH", x.cc), rang("BJ,TG,CI,NE,BF,SN,NG,GH", y.cc));
            return r != 0 ? r : x.nom.compareToIgnoreCase(y.nom);
        });

        tvInfo.setText(source.isEmpty()
                ? "Aucune chaîne vérifiée pour l'instant"
                : affichees.size() + " chaîne(s) vérifiée(s)");

        if (modeFavoris) {
            affichees.clear();
            affichees.addAll(chainesFavorites(source));   // dans l'ordre où elles ont été choisies
        }

        adapter.notifyDataSetChanged();
        courant = -1;
        for (int i = 0; enLecture != null && i < affichees.size(); i++)
            if (affichees.get(i).url.equals(enLecture.url)) courant = i;
    }

    // ---------- Lecture ----------

    void jouer(int i) {
        if (i < 0 || i >= affichees.size()) return;
        courant = i;
        Chaine c = affichees.get(i);
        enLecture = c;
        nomActuel = c.nom;
        tvEtat.setText(nomActuel + "\nConnexion…");
        if (!plein && !mini) afficherMode(PLEIN);
        player.setMediaItem(MediaItem.fromUri(c.url));
        player.prepare();
        player.play();
    }

    void deplacer(int sens) {
        if (affichees.isEmpty()) {
            Toast.makeText(this, "Aucune chaîne pour l'instant", Toast.LENGTH_SHORT).show();
            return;
        }
        int n = affichees.size();
        int i = courant < 0 ? (sens > 0 ? 0 : n - 1) : (courant + sens + n) % n;
        jouer(i);
    }

    /** Un toucher sur la vidéo : réduit le plein écran, ou agrandit le petit écran. */
    void toucherVideo() {
        if (plein) {
            if (barreFavoris.getVisibility() == View.VISIBLE) cacherBarre.run();
            else montrerBarre();
            return;
        }
        afficherMode(PLEIN);
    }

    private void montrerBarre() {
        bReduireVideo.setVisibility(modeFavoris ? View.GONE : View.VISIBLE);
        barreFavoris.setVisibility(View.VISIBLE);
        cadre.removeCallbacks(cacherBarre);
        cadre.postDelayed(cacherBarre, 5000);
    }

    // ---------- Favoris : liste ordonnée de [adresse, nom] ----------

    private org.json.JSONArray favoris() {
        try {
            return new org.json.JSONArray(prefs.getString("favoris", "[]"));
        } catch (org.json.JSONException e) {
            return new org.json.JSONArray();
        }
    }

    /** Position dans les favoris ; le nom sert de secours si l'adresse de la chaîne a changé. */
    private int rangFavori(Chaine c) {
        org.json.JSONArray a = favoris();
        for (int i = 0; i < a.length(); i++) {
            org.json.JSONArray f = a.optJSONArray(i);
            if (f != null && (c.url.equals(f.optString(0)) || c.nom.equals(f.optString(1)))) return i;
        }
        return -1;
    }

    private void basculerFavori(Chaine c) {
        org.json.JSONArray a = favoris();
        int i = rangFavori(c);
        if (i >= 0) a.remove(i);
        else a.put(new org.json.JSONArray().put(c.url).put(c.nom));
        prefs.edit().putString("favoris", a.toString()).apply();
        adapter.notifyDataSetChanged();
        Toast.makeText(this, (i >= 0 ? "Retirée des favoris : " : "⭐ Ajoutée aux favoris : ") + c.nom,
                Toast.LENGTH_SHORT).show();
    }

    private List<Chaine> chainesFavorites(List<Chaine> source) {
        List<Chaine> liste = new ArrayList<>();
        org.json.JSONArray a = favoris();
        for (int i = 0; i < a.length(); i++) {
            org.json.JSONArray f = a.optJSONArray(i);
            if (f == null) continue;
            Chaine trouvee = null;
            for (Chaine c : source) if (c.url.equals(f.optString(0))) { trouvee = c; break; }
            if (trouvee == null)
                for (Chaine c : source) if (c.nom.equals(f.optString(1))) { trouvee = c; break; }
            if (trouvee != null && !liste.contains(trouvee)) liste.add(trouvee);
        }
        return liste;
    }

    void fermerLecteur() {
        if (direct) { finish(); return; }          // venu de l'accueil : on y retourne
        player.stop();
        enLecture = null;
        courant = -1;
        afficherMode(GRILLE);
    }

    /** Affiches seules, vidéo en plein écran, ou petite vidéo avec les affiches dessous. */
    void afficherMode(int mode) {
        plein = mode == PLEIN;
        mini = mode == MINI;
        for (View v : cachables) v.setVisibility(mode == GRILLE ? View.VISIBLE : View.GONE);
        grille.setVisibility(plein ? View.GONE : View.VISIBLE);
        panneauScan.setVisibility(mode == GRILLE ? View.VISIBLE : View.GONE);
        cadre.setVisibility(mode == GRILLE ? View.GONE : View.VISIBLE);
        logoHaut.setVisibility(plein ? View.GONE : View.VISIBLE);
        coin.setVisibility(plein ? View.VISIBLE : View.GONE);
        // Plein écran : l'image est étirée pour remplir tout l'écran
        vue.setResizeMode(plein ? androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL
                : androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT);
        majBandeau();
        if (!plein) barreFavoris.setVisibility(View.GONE);
        root.setFitsSystemWindows(!plein);
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            android.view.WindowManager.LayoutParams fenetre = getWindow().getAttributes();
            fenetre.layoutInDisplayCutoutMode = plein
                    ? android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    : android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
            getWindow().setAttributes(fenetre);
        }
        cadre.setLayoutParams(plein ? lp(-1, 0, 1f, 0, 0) : lp(-1, hauteurVideo, 0f, 0, 0));
        tvEtat.setVisibility(mini ? View.VISIBLE : View.GONE);
        tvEtat.setTextColor(mini ? Ui.TXT : Color.WHITE);
        commandes.setVisibility(mini ? View.VISIBLE : View.GONE);
        bReduire.setText(mini ? "⛶ Agrandir" : "🔽 Réduire");
        int p = plein ? 0 : Ui.dp(this, 14);
        root.setPadding(p, p, p, p);
        if (plein) root.setBackgroundColor(Color.BLACK);
        else root.setBackground(Ui.fond());
        setRequestedOrientation(plein ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                      : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        getWindow().getDecorView().setSystemUiVisibility(plein
                ? View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                  | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                  | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                : 0);
        root.requestApplyInsets();
    }

    /** Annonces de la base, visibles pendant la lecture et relues toutes les 5 minutes. */
    private final Runnable relirePub = this::majBandeau;

    private void majBandeau() {
        root.removeCallbacks(relirePub);
        if (!plein && !mini) {
            bandeau.setVisibility(View.GONE);
            return;
        }
        String pub = Publicites.texte(this);
        String texte = pub.isEmpty() ? "" : pub + "          ";
        if (!texte.contentEquals(bandeau.getText())) bandeau.setText(texte);
        bandeau.setVisibility(pub.isEmpty() ? View.GONE : View.VISIBLE);
        bandeau.setSelected(true);
        Publicites.rafraichir(this, this::majBandeau);
        root.postDelayed(relirePub, 300000);
    }

    @Override
    public void onWindowFocusChanged(boolean actif) {
        super.onWindowFocusChanged(actif);
        if (actif && plein) afficherMode(PLEIN);
    }

    void rechercherANouveau() {
        prefs.edit().putInt("index4", 0).putBoolean("fini4", false).apply();
        lancerScan();
    }

    // ---------- Affiches ----------

    final LruCache<String, Bitmap> images = new LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    final Set<String> demandees = new HashSet<>();
    final ExecutorService telechargeur = Executors.newFixedThreadPool(4);

    class Affiches extends BaseAdapter {
        @Override public int getCount() { return affichees.size(); }
        @Override public Object getItem(int i) { return affichees.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int i, View vieux, ViewGroup parent) {
            LinearLayout carte = (LinearLayout) vieux;
            if (carte == null) {
                carte = new LinearLayout(TvKouameActivity.this);
                carte.setOrientation(LinearLayout.VERTICAL);
                FrameLayout cadre = new FrameLayout(TvKouameActivity.this);
                cadre.setBackground(Ui.rond(0xFF23232B, 12, TvKouameActivity.this));
                TextView initiales = Ui.texte(TvKouameActivity.this, "", 28, Color.WHITE, true);
                initiales.setGravity(Gravity.CENTER);
                ImageView image = new ImageView(TvKouameActivity.this);
                int m = Ui.dp(TvKouameActivity.this, 8);
                image.setPadding(m, m, m, m);
                cadre.addView(initiales, new FrameLayout.LayoutParams(-1, -1));
                cadre.addView(image, new FrameLayout.LayoutParams(-1, -1));
                // Case « favori » en haut à droite ; non focalisable pour que toucher l'affiche lise la chaîne
                android.widget.CheckBox coche = new android.widget.CheckBox(TvKouameActivity.this);
                coche.setFocusable(false);
                coche.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.OR));
                cadre.addView(coche, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END));
                TextView nom = Ui.texte(TvKouameActivity.this, "", 12, Ui.TXT, false);
                nom.setLines(2);
                nom.setEllipsize(TextUtils.TruncateAt.END);
                nom.setGravity(Gravity.CENTER);
                carte.addView(cadre, lp(-1, Ui.dp(TvKouameActivity.this, 130), 0f, 0, 0));
                carte.addView(nom, lp(-1, -2, 0f, 4, 0));
            }
            Chaine c = affichees.get(i);
            FrameLayout cadre = (FrameLayout) carte.getChildAt(0);
            TextView initiales = (TextView) cadre.getChildAt(0);
            ImageView image = (ImageView) cadre.getChildAt(1);
            Bitmap b = c.logo.isEmpty() ? null : images.get(c.logo);
            image.setImageBitmap(b);
            initiales.setText(b != null ? "" : c.nom.substring(0, Math.min(2, c.nom.length())).toUpperCase(Locale.ROOT));
            ((TextView) carte.getChildAt(1)).setText(c.nom);
            android.widget.CheckBox coche = (android.widget.CheckBox) cadre.getChildAt(2);
            coche.setChecked(rangFavori(c) >= 0);
            coche.setOnClickListener(v -> basculerFavori(c));
            if (b == null && !c.logo.isEmpty() && demandees.add(c.logo)) chargerImage(c.logo);
            return carte;
        }
    }

    void chargerImage(String adresse) {
        telechargeur.execute(() -> {
            Bitmap b = null;
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(adresse).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(10000);
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13)");
                ByteArrayOutputStream tout = new ByteArrayOutputStream();
                try (InputStream in = c.getInputStream()) {
                    byte[] buf = new byte[8192];
                    int n;
                    while (tout.size() < 2000000 && (n = in.read(buf)) > 0) tout.write(buf, 0, n);
                }
                byte[] d = tout.toByteArray();
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(d, 0, d.length, o);
                o.inSampleSize = 1;
                while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 320) o.inSampleSize *= 2;
                o.inJustDecodeBounds = false;
                b = BitmapFactory.decodeByteArray(d, 0, d.length, o);
            } catch (Exception ignored) {
            } finally {
                if (c != null) c.disconnect();
            }
            if (b == null) return;          // image absente : les initiales restent
            final Bitmap ok = b;
            runOnUiThread(() -> {
                images.put(adresse, ok);
                demandees.remove(adresse);
                adapter.notifyDataSetChanged();
            });
        });
    }

    @Override
    protected void onStop() {
        if (player != null) player.pause();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        arret = true;
        sauver();
        telechargeur.shutdownNow();
        if (player != null) { player.release(); player = null; }
        super.onDestroy();
    }
}
