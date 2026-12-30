package com.example.matv;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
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
import android.widget.ListView;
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
    static final long TROIS_JOURS = 3L * 24 * 3600 * 1000;

    static class Chaine {
        String nom, url, texte, cc = "";
    }

    final List<String[]> paysMarche = new ArrayList<>();   // {libellé, code}
    final List<Chaine> affichees = new ArrayList<>();
    final List<Chaine> marche = new ArrayList<>();         // chaînes vérifiées
    volatile Chaine enLecture = null;
    final Set<String> urlsMarche = new HashSet<>();
    final List<View> cachables = new ArrayList<>();

    SharedPreferences prefs;
    volatile boolean arret = false, scanEnCours = false;
    boolean plein = false;
    int courant = -1, hauteurVideo;
    String nomActuel = "";

    ExoPlayer player;
    PlayerView vue;
    LinearLayout root, panneauScan;
    ListView liste;
    ArrayAdapter<String> adapter;
    Spinner spPays;
    EditText etRecherche;
    TextView tvInfo, tvEtat, tvScan;
    ProgressBar progres;
    Button bScan;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.fenetre(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("tvkouame_chaines", MODE_PRIVATE);
        hauteurVideo = Ui.dp(this, 220);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.fond());
        root.setFitsSystemWindows(true);
        int p = Ui.dp(this, 14);
        root.setPadding(p, p, p, p);

        ajouter(Ui.texte(this, "📺 TV Kouamé", 24, Ui.TXT, true), 0);

        spPays = new Spinner(this);
        spPays.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> a, View v, int pos, long id) {
                filtrer();
            }
            public void onNothingSelected(AdapterView<?> a) {}
        });
        ajouter(spPays, 8);

        etRecherche = new EditText(this);
        etRecherche.setHint("Rechercher une chaîne…");
        etRecherche.setSingleLine();
        etRecherche.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b2, int c) {}
            public void onTextChanged(CharSequence s, int a, int b2, int c) {}
            public void afterTextChanged(Editable e) { filtrer(); }
        });
        ajouter(etRecherche, 8);

        panneauScan = new LinearLayout(this);
        panneauScan.setOrientation(LinearLayout.VERTICAL);
        panneauScan.setBackground(Ui.rond(0xFFF0F0F4, 14, this));
        int q = Ui.dp(this, 10);
        panneauScan.setPadding(q, q, q, q);
        tvScan = Ui.texte(this, "", 13, Ui.TXT2, false);
        progres = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progres.setProgressTintList(ColorStateList.valueOf(Ui.VIOLET));
        bScan = Ui.bouton(this, "🔍 Analyser", Ui.VIOLET);
        bScan.setOnClickListener(v -> {
            if (scanEnCours) { arret = true; Ui.occupe(bScan, "Arrêt…"); }
            else lancerScan();
        });
        panneauScan.addView(tvScan);
        panneauScan.addView(progres, lp(-1, -2, 0f, 6, 0));
        panneauScan.addView(bScan, lp(-1, -2, 0f, 6, 0));
        root.addView(panneauScan, lp(-1, -2, 0f, 8, 0));

        tvInfo = Ui.texte(this, "Chargement…", 13, Ui.TXT2, false);
        ajouter(tvInfo, 8);

        vue = new PlayerView(this);
        vue.setUseController(true);
        vue.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS);   // roue pendant la connexion
        vue.setBackgroundColor(0xFF000000);
        root.addView(vue, lp(-1, hauteurVideo, 0f, 8, 0));

        tvEtat = Ui.texte(this, "Choisissez une chaîne", 16, Ui.TXT, true);
        tvEtat.setGravity(Gravity.CENTER);
        ajouter(tvEtat, 8);

        LinearLayout commandes = new LinearLayout(this);
        Button prec = Ui.bouton(this, "◀ Chaîne −", Ui.VIOLET);
        Button pleinEcran = Ui.bouton(this, "⛶ Plein écran", Ui.TXT);
        Button suiv = Ui.bouton(this, "Chaîne + ▶", Ui.VIOLET);
        prec.setOnClickListener(v -> deplacer(-1));
        suiv.setOnClickListener(v -> deplacer(1));
        pleinEcran.setOnClickListener(v -> basculerPleinEcran());
        commandes.addView(prec, lp(0, -2, 1f, 0, 0));
        commandes.addView(pleinEcran, lp(0, -2, 1.3f, 0, 8));
        commandes.addView(suiv, lp(0, -2, 1f, 0, 8));
        ajouter(commandes, 8);

        liste = new ListView(this);
        liste.setChoiceMode(ListView.CHOICE_MODE_SINGLE);
        liste.setDivider(new ColorDrawable(0x22000000));
        liste.setDividerHeight(1);
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_activated_1);
        liste.setAdapter(adapter);
        liste.setOnItemClickListener((a, v, pos, id) -> jouer(pos));
        root.addView(liste, lp(-1, 0, 1f, 8, 0));
        cachables.add(liste);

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

        chargerMarche();
        majPaysMarche();
        filtrer();

        // Analyse automatique : première fois, reprise, ou liste de plus de 3 jours
        boolean fini = prefs.getBoolean("fini", false);
        long age = System.currentTimeMillis() - prefs.getLong("date", 0);
        if (!fini || age > TROIS_JOURS) {
            lancerScan();
        } else {
            tvScan.setText("✅ Dernière analyse terminée : " + nbMarche() + " chaînes qui marchent");
            progres.setMax(1);
            progres.setProgress(1);
            bScan.setText("🔍 Analyser à nouveau");
        }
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
        if (code == KeyEvent.KEYCODE_CHANNEL_UP) { deplacer(1); return true; }
        if (code == KeyEvent.KEYCODE_CHANNEL_DOWN) { deplacer(-1); return true; }
        if (tactile() && code == KeyEvent.KEYCODE_VOLUME_UP) { deplacer(1); return true; }
        if (tactile() && code == KeyEvent.KEYCODE_VOLUME_DOWN) { deplacer(-1); return true; }
        return super.onKeyDown(code, e);
    }

    @Override
    public boolean onKeyUp(int code, KeyEvent e) {
        if (tactile() && (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN)) return true;
        return super.onKeyUp(code, e);
    }

    @Override
    public void onBackPressed() {
        if (plein) basculerPleinEcran();
        else super.onBackPressed();
    }

    boolean tactile() {
        return getPackageManager().hasSystemFeature("android.hardware.touchscreen");
    }

    // ---------- Pays ----------

    void majPaysMarche() {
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
        String nom = null, groupe = "", cc = "";
        for (String l : m3u.split("\\r?\\n")) {
            l = l.trim();
            if (l.startsWith("#EXTINF")) {
                int v = l.lastIndexOf(',');
                nom = v >= 0 ? l.substring(v + 1).trim() : "Chaîne";
                Matcher m = pg.matcher(l);
                groupe = m.find() ? m.group(1).trim() : "";
                cc = "";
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

    void lancerScan() {
        if (scanEnCours) return;
        scanEnCours = true;
        arret = false;
        bScan.setText("⏹ Arrêter");
        tvScan.setText("Préparation de l'analyse…");
        progres.setIndeterminate(true);   // barre animée pendant le téléchargement de la liste
        new Thread(() -> {
            boolean termine = false;
            try {
                File cache = new File(getFilesDir(), "index.m3u");
                List<Chaine> tous = null;
                int debut = prefs.getInt("index", 0);
                if (debut > 0 && !prefs.getBoolean("fini", false) && cache.exists()) {
                    tous = dedoublonner(parser(lire(cache)));
                    if (debut >= tous.size()) tous = null;
                }
                if (tous == null) {
                    debut = 0;
                    String t = get(BASE + "index.m3u");     // liste fraîche : nouvelles chaînes incluses
                    if (t == null) throw new Exception("index introuvable");
                    ecrire(cache, t);
                    tous = dedoublonner(parser(t));
                    synchronized (marche) { marche.clear(); urlsMarche.clear(); }
                    prefs.edit().putInt("index", 0).putBoolean("fini", false).apply();
                }
                // Bénin, voisins et francophones testés en premier : résultats utiles plus vite
                final String priorite = "BJ,TG,CI,NE,BF,SN,NG,GH,ML,CM,GA,CD,CG,GN,FR,BE,CH,CA";
                Collections.sort(tous, (x, y) -> Integer.compare(rang(priorite, x.cc), rang(priorite, y.cc)));
                final List<Chaine> aTester = tous;
                final int total = aTester.size();
                final AtomicInteger faits = new AtomicInteger(debut);
                runOnUiThread(() -> majScan(faits.get(), total));

                ExecutorService pool = Executors.newFixedThreadPool(24);
                int i = debut;
                while (i < total && !arret) {
                    int fin = Math.min(total, i + 240);
                    List<Callable<Void>> taches = new ArrayList<>();
                    for (int j = i; j < fin; j++) {
                        final Chaine c = aTester.get(j);
                        taches.add(() -> {
                            if (!arret && testerFlux(c.url)) ajouterMarche(c);
                            int f = faits.incrementAndGet();
                            if (f % 10 == 0) runOnUiThread(() -> majScan(f, total));
                            return null;
                        });
                    }
                    pool.invokeAll(taches);
                    if (!arret) {
                        prefs.edit().putInt("index", fin).apply();
                        sauver();
                        runOnUiThread(this::apresLot);
                        i = fin;
                    }
                }
                pool.shutdownNow();
                termine = !arret && i >= total;
                if (termine)
                    prefs.edit().putBoolean("fini", true)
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
        if (termine) {
            tvScan.setText("✅ Analyse terminée : " + nbMarche() + " chaînes qui marchent");
            bScan.setText("🔍 Analyser à nouveau");
        } else if (arret) {
            tvScan.setText("⏸ Analyse en pause : " + nbMarche() + " chaînes qui marchent");
            bScan.setText("▶ Reprendre l'analyse");
        } else {
            tvScan.setText("⚠ Analyse interrompue (réseau ?) : " + nbMarche() + " chaînes trouvées");
            bScan.setText("▶ Reprendre l'analyse");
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
        FileOutputStream o = new FileOutputStream(f);
        o.write(s.getBytes("UTF-8"));
        o.close();
    }

    static String versTsv(List<Chaine> l) {
        StringBuilder sb = new StringBuilder();
        for (Chaine c : l)
            sb.append(c.nom.replace('\t', ' ')).append('\t').append(c.cc)
                    .append('\t').append(c.url).append('\n');
        return sb.toString();
    }

    void sauver() {
        try {
            String t;
            synchronized (marche) { t = versTsv(marche); }
            ecrire(new File(getFilesDir(), "marche.tsv"), t);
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
                c.texte = norm(c.nom);
                ajouterMarche(c);
            }
        } catch (Exception ignored) {}
    }

    void chargerMarche() {
        lireTsv("marche.tsv");
    }

    // ---------- Liste affichée ----------

    void filtrer() {
        affichees.clear();
        String q = norm(etRecherche.getText().toString().trim());
        int pos = spPays.getSelectedItemPosition();
        String code = pos >= 0 && pos < paysMarche.size() ? paysMarche.get(pos)[1] : "";
        List<Chaine> source;
        synchronized (marche) { source = new ArrayList<>(marche); }
        for (Chaine c : source) {
            if (!code.isEmpty() && !code.equalsIgnoreCase(c.cc)) continue;
            if (!q.isEmpty() && !c.texte.contains(q)) continue;
            affichees.add(c);
        }
        Collections.sort(affichees, (x, y) -> x.nom.compareToIgnoreCase(y.nom));

        tvInfo.setText(source.isEmpty()
                ? "Aucune chaîne vérifiée pour l'instant"
                : affichees.size() + " chaîne(s) vérifiée(s)");

        adapter.clear();
        for (Chaine c : affichees)
            adapter.add(c.nom + (!c.cc.isEmpty() ? "  · " + nomPays(c.cc) : ""));
        courant = -1;
    }

    // ---------- Lecture ----------

    void jouer(int i) {
        if (i < 0 || i >= affichees.size()) return;
        courant = i;
        liste.setItemChecked(i, true);
        liste.smoothScrollToPosition(i);
        Chaine c = affichees.get(i);
        enLecture = c;
        nomActuel = c.nom;
        tvEtat.setText(nomActuel + "\nConnexion…");
        if (plein) Toast.makeText(this, c.nom, Toast.LENGTH_SHORT).show();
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

    void basculerPleinEcran() {
        plein = !plein;
        int vis = plein ? View.GONE : View.VISIBLE;
        for (View v : cachables) v.setVisibility(vis);
        if (plein) panneauScan.setVisibility(View.GONE);
        else panneauScan.setVisibility(View.VISIBLE);
        vue.setLayoutParams(plein ? new LinearLayout.LayoutParams(-1, -1)
                                  : lp(-1, hauteurVideo, 0f, 8, 0));
        int p = plein ? 0 : Ui.dp(this, 14);
        root.setPadding(p, p, p, p);
        setRequestedOrientation(plein ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                      : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        getWindow().getDecorView().setSystemUiVisibility(plein
                ? View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                  | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                : 0);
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
        if (player != null) { player.release(); player = null; }
        super.onDestroy();
    }
}
