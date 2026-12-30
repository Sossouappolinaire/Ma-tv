package com.example.matv;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.webkit.WebView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import com.google.android.gms.auth.api.identity.AuthorizationRequest;
import com.google.android.gms.auth.api.identity.AuthorizationResult;
import com.google.android.gms.auth.api.identity.Identity;
import com.google.android.gms.common.api.Scope;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

/** Films YouTube : connexion au compte Google, import des vidéos, lecture avec le lecteur officiel. */
public class FilmsYoutubeActivity extends Activity {

    private static final int DEMANDE = 41;
    private static final String API = "https://www.googleapis.com/youtube/v3/";

    private final List<String> ids = new ArrayList<>();
    private ArrayAdapter<CharSequence> liste;
    private TextView etat;
    private Button connecter, deconnecter;
    private WebView lecteur;
    private LecteurYoutube client;
    private boolean attenteTv;
    private String affiche = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.fenetre(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackground(Ui.fond());
        page.setFitsSystemWindows(true);
        Ui.ajouter(page, Ui.retour(this), 8);
        Ui.ajouter(page, Ui.texte(this, "▶ Films YouTube", 22, Ui.TXT, true), 8);
        compte = Ui.boutonContour(this, "👤 Mon compte", Ui.TXT);
        compte.setOnClickListener(v -> { montrerCompte = !montrerCompte; majSession(); });
        Ui.ajouter(page, compte, 6);
        connecter = Ui.bouton(this, "Importer depuis mon compte (facultatif)", 0xFFE53935);
        connecter.setOnClickListener(v -> connecter(true));
        Ui.ajouter(page, connecter, 10);
        deconnecter = Ui.boutonContour(this, "Se déconnecter", Ui.VIOLET);
        deconnecter.setOnClickListener(v -> deconnecter());
        Ui.ajouter(page, deconnecter, 6);
        majSession();
        etat = Ui.texte(this, "", 14, Ui.TXT, false);
        Ui.ajouter(page, etat, 8);
        ListView vue = new ListView(this);
        liste = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1);
        vue.setAdapter(liste);
        vue.setOnItemClickListener((p, v, pos, id) -> { vu(ids.get(pos)); lire(pos); });
        Button tv = Ui.bouton(this, "📺 Regarder TV YouTube", Ui.VIOLET);
        tv.setOnClickListener(v -> lire(0));
        Ui.ajouter(page, tv, 8);
        page.addView(vue, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
        afficher(getSharedPreferences("youtube", MODE_PRIVATE).getString("videos", "[]"));
        attenteTv = getIntent().getBooleanExtra("tv", false);
        demarrerTv();
        boolean state_nul = b == null;
        boolean demandee = state_nul && getIntent().getBooleanExtra("connexion", false);
        if (demandee || connecte()) connecter(demandee);
    }

    /** Ouverture par le bouton « TV YouTube » : la lecture démarre dès qu'il y a des vidéos. */
    private void demarrerTv() {
        if (!attenteTv || ids.isEmpty()) return;
        attenteTv = false;
        lire(0);
    }

    private void connecter(boolean demandee) {
        AuthorizationRequest demande = AuthorizationRequest.builder()
                .setRequestedScopes(Collections.singletonList(
                        new Scope("https://www.googleapis.com/auth/youtube.readonly")))
                .build();
        etat.setText("Connexion…");
        Ui.occupe(connecter, "Connexion…");
        Identity.getAuthorizationClient(this).authorize(demande)
                .addOnSuccessListener(this, r -> {
                    if (!r.hasResolution()) { importer(r.getAccessToken()); return; }
                    if (!demandee) { Ui.libre(connecter); etat.setText("Google demande de confirmer : touchez le bouton d'importation."); return; }
                    try {
                        startIntentSenderForResult(r.getPendingIntent().getIntentSender(), DEMANDE, null, 0, 0, 0);
                    } catch (Exception e) { echec(e); }
                })
                .addOnFailureListener(this, e -> { Ui.libre(connecter); if (demandee) echec(e); });
    }

    @Override
    protected void onActivityResult(int code, int resultat, Intent data) {
        super.onActivityResult(code, resultat, data);
        if (code != DEMANDE) return;
        try {
            AuthorizationResult r = Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data);
            importer(r.getAccessToken());
        } catch (Exception e) { echec(e); }
    }

    private void echec(Exception e) {
        Ui.libre(connecter);
        Ui.libre(deconnecter);
        etat.setText("⚠ Échec : " + e.getMessage());
    }

    private void importer(String jeton) {
        getSharedPreferences("youtube", MODE_PRIVATE).edit().putBoolean("connecte", true).apply();
        majSession();
        Ui.occupe(connecter, "Importation…");
        deconnecter.setEnabled(false);
        etat.setText("Importation des vidéos…");
        new Thread(() -> {
            try {
                JSONObject moi = lireJson("channels?part=contentDetails&mine=true", jeton);
                JSONArray chaines = moi.optJSONArray("items");
                if (chaines == null || chaines.length() == 0)
                    chaines = new JSONArray();
                JSONObject listes = chaines.length() == 0 ? new JSONObject()
                        : chaines.getJSONObject(0).getJSONObject("contentDetails").getJSONObject("relatedPlaylists");
                Map<String, String> videos = new LinkedHashMap<>();
                // Mes vidéos mises en ligne, puis les vidéos aimées (500 maximum par liste)
                Exception erreur = null;
                for (String cle : new String[]{"uploads", "likes"}) try {
                    String id = listes.optString(cle), suite = "";
                    for (int n = 0; n < 10 && !id.isEmpty() && suite != null; n++) {
                        JSONObject r = lireJson("playlistItems?part=snippet,status&maxResults=50&playlistId="
                                + id + "&pageToken=" + suite, jeton);
                        JSONArray items = r.getJSONArray("items");
                        for (int i = 0; i < items.length(); i++) {
                            JSONObject it = items.getJSONObject(i), s = it.getJSONObject("snippet");
                            JSONObject st = it.optJSONObject("status");
                            if (st != null && "private".equals(st.optString("privacyStatus"))) continue;
                            videos.put(s.getJSONObject("resourceId").getString("videoId"), s.getString("title"));
                        }
                        suite = r.has("nextPageToken") ? r.getString("nextPageToken") : null;
                        final int nombre = videos.size();
                        runOnUiThread(() -> etat.setText("Importation… " + nombre + " vidéos"));
                    }
                } catch (Exception e) {
                    erreur = e;
                }
                if (videos.isEmpty() && erreur != null) throw erreur;
                JSONArray tout = assembler(videos, jeton);
                getSharedPreferences("youtube", MODE_PRIVATE).edit().putString("videos", tout.toString()).putBoolean("connecte", true).apply();
                // Grille automatique : les nouveaux contenus entrent dès aujourd'hui
                if (getSharedPreferences("celestin", MODE_PRIVATE).getBoolean("auto", true)) Planning.liberer(this);
                runOnUiThread(() -> { Ui.libre(connecter); deconnecter.setEnabled(true); afficher(tout.toString()); demarrerTv(); });
            } catch (Exception e) {
                runOnUiThread(() -> echec(e));
            }
        }).start();
    }

    private boolean connecte() {
        return getSharedPreferences("youtube", MODE_PRIVATE).getBoolean("connecte", false);
    }

    private Button compte;
    private boolean montrerCompte;

    private void majSession() {
        boolean importe = connecte() && ids != null && !ids.isEmpty();
        boolean cache = importe && !montrerCompte;
        compte.setVisibility(importe ? android.view.View.VISIBLE : android.view.View.GONE);
        connecter.setVisibility(cache ? android.view.View.GONE : android.view.View.VISIBLE);
        deconnecter.setVisibility(!cache && connecte() ? android.view.View.VISIBLE : android.view.View.GONE);
    }

    /** Ferme la session : retire l'accès chez Google et les vidéos du compte (les imports manuels restent). */
    private void deconnecter() {
        Ui.occupe(deconnecter, "Déconnexion…");
        connecter.setEnabled(false);
        AuthorizationRequest demande = AuthorizationRequest.builder()
                .setRequestedScopes(Collections.singletonList(
                        new Scope("https://www.googleapis.com/auth/youtube.readonly")))
                .build();
        Identity.getAuthorizationClient(this).authorize(demande)
                .addOnSuccessListener(this, r -> {
                    String jeton = r.getAccessToken();
                    if (jeton != null) new Thread(() -> {
                        try {
                            HttpURLConnection c = (HttpURLConnection) new URL(
                                    "https://oauth2.googleapis.com/revoke?token=" + jeton).openConnection();
                            c.setRequestMethod("POST");
                            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                            c.getResponseCode();
                            c.disconnect();
                        } catch (Exception ignore) { }
                    }).start();
                    fermerSession();
                })
                .addOnFailureListener(this, e -> fermerSession());
    }

    private void fermerSession() {
        JSONArray garde = new JSONArray();
        try {
            JSONArray a = new JSONArray(affiche.isEmpty() ? "[]" : affiche);
            for (int i = 0; i < a.length(); i++)
                if (a.getJSONObject(i).optBoolean("m")) garde.put(a.getJSONObject(i));
        } catch (Exception ignore) { }
        getSharedPreferences("youtube", MODE_PRIVATE).edit()
                .putString("videos", garde.toString()).putBoolean("connecte", false).apply();
        Ui.libre(deconnecter);
        connecter.setEnabled(true);
        majSession();
        afficher(garde.toString());
    }

    private static final String[][] CATEGORIES = {
            {"Vidéos chrétiennes", "film chrétien complet en français", ""},
            {"Musique chrétienne", "musique chrétienne louange adoration", "&videoCategoryId=10"},
            {"IA", "film IA complet en français", "&videoDuration=long"},
            {"IA", "vidéo chinoise IA en français", "&videoDuration=medium"},
            {"Action", "film d'action complet en français VF", "&videoDuration=long"},
            {"Vidéos françaises", "reportage divertissement en français", "&videoDuration=medium"},
            {"Chine", "film chinois complet en français", "&videoDuration=long"},
            {"Chine", "film chinois action arts martiaux complet VF", "&videoDuration=long"}};

    /** Films locaux : trois pays à chaque recherche, à tour de rôle, pour ménager le quota. */
    private static final String[][] PAYS = {
            {"Nigeria", "film nigérian complet en français", "&videoDuration=long"},
            {"Ghana", "film ghanéen complet en français", "&videoDuration=long"},
            {"Burkina", "film burkinabè complet en français", "&videoDuration=long"},
            {"Côte d'Ivoire", "film ivoirien complet en français", "&videoDuration=long"},
            {"Gabon", "film gabonais complet en français", "&videoDuration=long"},
            {"Sénégal", "film sénégalais complet en français", "&videoDuration=long"},
            {"Cameroun", "film camerounais complet en français", "&videoDuration=long"},
            {"Bénin", "film béninois complet en français", "&videoDuration=long"},
            {"Togo", "film togolais complet en français", "&videoDuration=long"}};

    /** Nouveautés des catégories en tête, puis les vidéos du compte, puis les anciennes. */
    private JSONArray assembler(Map<String, String> compte, String jeton) throws Exception {
        android.content.SharedPreferences p = getSharedPreferences("youtube", MODE_PRIVATE);
        JSONArray avant = new JSONArray(p.getString("videos", "[]"));
        Map<String, JSONObject> anciens = new LinkedHashMap<>();
        for (int i = 0; i < avant.length(); i++)
            anciens.put(avant.getJSONObject(i).getString("id"), avant.getJSONObject(i));
        Map<String, JSONObject> tout = new LinkedHashMap<>();

        // Une recherche toutes les 12 heures au plus : le quota YouTube est limité
        if (System.currentTimeMillis() - p.getLong("recherche5", 0) > 12 * 3600_000L) {
            java.text.SimpleDateFormat iso = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US);
            iso.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
            String depuis = iso.format(new java.util.Date(System.currentTimeMillis() - 7 * 86400_000L));
            String depuisFilms = iso.format(new java.util.Date(System.currentTimeMillis() - 30 * 86400_000L));
            boolean reussi = false;
            try {
                ajouterLmtv(tout, anciens, jeton);
                reussi = true;
            } catch (Exception ignore) { }
            try {
                ajouterUrhc(tout, anciens, jeton);
                reussi = true;
            } catch (Exception ignore) { }
            try {
                ajouterFon(tout, anciens, jeton);
                reussi = true;
            } catch (Exception ignore) { }
            java.util.List<String[]> recherches = new ArrayList<>(java.util.Arrays.asList(CATEGORIES));
            int rang = p.getInt("pays", 0);
            for (int k = 0; k < 3; k++) recherches.add(PAYS[(rang + k) % PAYS.length]);
            boolean paysLus = false;
            for (String[] c : recherches) try {
                boolean local = java.util.Arrays.asList(PAYS).contains(c);
                boolean films = local || c[2].contains("long");
                JSONArray items = lireJson("search?part=snippet&type=video&videoEmbeddable=true&relevanceLanguage=fr&maxResults=" + (films ? 50 : 15)
                        + (local ? "" : "&order=date&publishedAfter=" + (films ? depuisFilms : depuis)) + c[2]
                        + "&q=" + java.net.URLEncoder.encode(c[1], "UTF-8"), jeton).getJSONArray("items");
                reussi = true;
                if (local) paysLus = true;
                for (int i = 0; i < items.length(); i++) {
                    JSONObject it = items.getJSONObject(i);
                    String id = it.getJSONObject("id").getString("videoId");
                    if (anciens.containsKey(id)) continue;
                    String titre = android.text.Html.fromHtml(it.getJSONObject("snippet").getString("title")).toString();
                    String annonce = titre + " " + it.getJSONObject("snippet").optString("description");
                    tout.put(id, new JSONObject().put("id", id).put("titre", titre)
                            .put("c", c[0]).put("m", true).put("n", true).put("fr", francaisOuFon(annonce)));
                }
            } catch (Exception ignore) { }
            if (paysLus) p.edit().putInt("pays", (rang + 3) % PAYS.length).apply();
            if (reussi) p.edit().putLong("recherche5", System.currentTimeMillis()).apply();
        }

        for (Map.Entry<String, String> v : compte.entrySet()) {
            JSONObject o = anciens.get(v.getKey());
            if (o == null) o = new JSONObject().put("id", v.getKey()).put("titre", v.getValue())
                    .put("n", !anciens.isEmpty());
            tout.put(v.getKey(), o);
        }
        for (Map.Entry<String, JSONObject> a : anciens.entrySet())
            if (a.getValue().optBoolean("m") && !tout.containsKey(a.getKey()) && tout.size() < 600)
                tout.put(a.getKey(), a.getValue());
        ajouterDurees(tout, jeton);
        return new JSONArray(tout.values().toArray());
    }

    /** Chaîne officielle LMTV (Lumière du Monde Télévision) : liste de ses mises en ligne. */
    private static final String LMTV = "UU99HJnTzJ2snfqwNkMccLIQ";

    /** « Point d'accord » et les prédications, d'après le titre des 200 dernières vidéos de LMTV. */
    private void ajouterLmtv(Map<String, JSONObject> tout, Map<String, JSONObject> anciens, String jeton)
            throws Exception {
        String suite = "";
        for (int n = 0; n < 4 && suite != null; n++) {
            JSONObject r = lireJson("playlistItems?part=snippet&maxResults=50&playlistId=" + LMTV
                    + "&pageToken=" + suite, jeton);
            JSONArray items = r.getJSONArray("items");
            for (int i = 0; i < items.length(); i++) {
                JSONObject s = items.getJSONObject(i).getJSONObject("snippet");
                String id = s.getJSONObject("resourceId").getString("videoId");
                String titre = s.getString("title");
                String t = java.text.Normalizer.normalize(titre, java.text.Normalizer.Form.NFD)
                        .replaceAll("\\p{M}", "").toLowerCase(java.util.Locale.ROOT).replace('’', '\'');
                String c;
                if (t.contains("point d'accord")) c = "Point d'accord";
                else if (t.matches(".*(\\bps\\b|pasteur|culte|predication|enseignement|apotre|prophete|evangeliste).*"))
                    c = "Prédications LMTV";
                else continue;
                JSONObject ancien = anciens.get(id);
                tout.put(id, ancien != null ? ancien.put("c", c)
                        : new JSONObject().put("id", id).put("titre", titre)
                                .put("c", c).put("m", true).put("n", true));
            }
            suite = r.has("nextPageToken") ? r.getString("nextPageToken") : null;
        }
    }

    /** Chaîne officielle URHC TV (@urhctv-officiel, lien donné par urhctv.bj). */
    private static final String URHC = "UURpMMeEr7fiLxJRSn6imegg";

    /** Chants et vidéos des 200 dernières mises en ligne d'URHC TV. */
    private void ajouterUrhc(Map<String, JSONObject> tout, Map<String, JSONObject> anciens, String jeton)
            throws Exception {
        String suite = "";
        for (int n = 0; n < 4 && suite != null; n++) {
            JSONObject r = lireJson("playlistItems?part=snippet&maxResults=50&playlistId=" + URHC
                    + "&pageToken=" + suite, jeton);
            JSONArray items = r.getJSONArray("items");
            for (int i = 0; i < items.length(); i++) {
                JSONObject s = items.getJSONObject(i).getJSONObject("snippet");
                String id = s.getJSONObject("resourceId").getString("videoId");
                String titre = s.getString("title");
                String t = java.text.Normalizer.normalize(titre, java.text.Normalizer.Form.NFD)
                        .replaceAll("\\p{M}", "").toLowerCase(java.util.Locale.ROOT);
                String c = enFon(t) ? "En fon" : t.matches(".*\\b(chorale|chants?|cantiques?|louanges?|adoration|musique|concert)\\b.*")
                        ? "URHC Chants" : "URHC TV";
                JSONObject ancien = anciens.get(id);
                tout.put(id, ancien != null ? ancien.put("c", c)
                        : new JSONObject().put("id", id).put("titre", titre)
                                .put("c", c).put("m", true).put("n", true));
            }
            suite = r.has("nextPageToken") ? r.getString("nextPageToken") : null;
        }
    }

    private static final String[] RECHERCHES_FON = {"prédication en fon Bénin", "chants chrétiens en fon Bénin",
            "film béninois en langue fon"};

    /** Vrai si le texte annonce du fon (« fon », « fɔn », « fongbé »). */
    private static boolean enFon(String texte) {
        String t = java.text.Normalizer.normalize(texte, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(java.util.Locale.ROOT);
        return t.matches("(?s).*(?<![a-z])f[oɔ]n(gbe)?(?![a-z]).*");
    }

    /** Vrai si le titre ou la description annonce du français ou du fon. */
    private static boolean francaisOuFon(String texte) {
        String t = java.text.Normalizer.normalize(texte, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(java.util.Locale.ROOT);
        return enFon(texte) || t.matches("(?s).*(francais|french|\\bvf\\b|film complet).*");
    }

    /** Vidéos en fon, sans limite de date : elles sont plus rares. Gardées seulement si le fon est annoncé. */
    private void ajouterFon(Map<String, JSONObject> tout, Map<String, JSONObject> anciens, String jeton)
            throws Exception {
        for (String q : RECHERCHES_FON) {
            JSONArray items = lireJson("search?part=snippet&type=video&maxResults=50&videoEmbeddable=true&q="
                    + java.net.URLEncoder.encode(q, "UTF-8"), jeton).getJSONArray("items");
            for (int i = 0; i < items.length(); i++) {
                JSONObject it = items.getJSONObject(i), s = it.getJSONObject("snippet");
                String id = it.getJSONObject("id").getString("videoId");
                String titre = android.text.Html.fromHtml(s.getString("title")).toString();
                if (!enFon(titre + " " + s.optString("description"))) continue;
                JSONObject ancien = anciens.get(id);
                tout.put(id, ancien != null ? ancien.put("c", "En fon")
                        : new JSONObject().put("id", id).put("titre", titre)
                                .put("c", "En fon").put("m", true).put("n", true).put("fr", true));
            }
        }
    }

    /** Ajoute la durée (« d », en secondes) aux vidéos qui ne l'ont pas encore. */
    private void ajouterDurees(Map<String, JSONObject> tout, String jeton) {
        List<String> manque = new ArrayList<>();
        for (Map.Entry<String, JSONObject> e : tout.entrySet())
            if (!e.getValue().has("d")) manque.add(e.getKey());
        java.util.regex.Pattern iso = java.util.regex.Pattern.compile("PT(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?");
        for (int i = 0; i < manque.size(); i += 50) try {
            JSONArray items = lireJson("videos?part=contentDetails&id="
                    + android.text.TextUtils.join(",", manque.subList(i, Math.min(i + 50, manque.size()))), jeton)
                    .getJSONArray("items");
            for (int j = 0; j < items.length(); j++) {
                JSONObject it = items.getJSONObject(j);
                java.util.regex.Matcher m = iso.matcher(it.getJSONObject("contentDetails").getString("duration"));
                if (!m.matches()) continue;
                int s = 0;
                for (int k = 1; k <= 3; k++) s = s * 60 + (m.group(k) == null ? 0 : Integer.parseInt(m.group(k)));
                tout.get(it.getString("id")).put("d", s);
            }
        } catch (Exception ignore) { }
    }

    /** La vidéo ouverte n'est plus « NEW ». */
    private void vu(String id) {
        try {
            JSONArray a = new JSONArray(affiche);
            for (int i = 0; i < a.length(); i++)
                if (id.equals(a.getJSONObject(i).getString("id"))) a.getJSONObject(i).put("n", false);
            getSharedPreferences("youtube", MODE_PRIVATE).edit().putString("videos", a.toString()).apply();
            afficher(a.toString());
        } catch (Exception ignore) { }
    }

    private static CharSequence libelle(JSONObject o) throws org.json.JSONException {
        android.text.SpannableStringBuilder t = new android.text.SpannableStringBuilder();
        if (o.optBoolean("n")) {
            t.append(" NEW ");
            t.setSpan(new android.text.style.BackgroundColorSpan(0xFF1E9E4A), 0, t.length(), 33);
            t.setSpan(new android.text.style.ForegroundColorSpan(Color.WHITE), 0, t.length(), 33);
            t.append("  ");
        }
        if (o.has("c")) t.append(o.getString("c") + " · ");
        return t.append(o.getString("titre"));
    }

    private JSONObject lireJson(String chemin, String jeton) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(API + chemin).openConnection();
        c.setRequestProperty("Authorization", "Bearer " + jeton);
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        try {
            if (c.getResponseCode() != 200) throw new Exception("YouTube a répondu " + c.getResponseCode());
            try (InputStream in = c.getInputStream(); Scanner s = new Scanner(in, "UTF-8")) {
                return new JSONObject(s.useDelimiter("\\A").next());
            }
        } finally {
            c.disconnect();
        }
    }

    private void afficher(String json) {
        affiche = json;
        liste.clear();
        ids.clear();
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                ids.add(a.getJSONObject(i).getString("id"));
                liste.add(libelle(a.getJSONObject(i)));
            }
        } catch (Exception ignore) { }
        etat.setText(ids.isEmpty() ? "Aucune vidéo importée." : ids.size() + " vidéos");
        majSession();
    }

    /** Lit la vidéo choisie puis enchaîne les suivantes, en boucle. Une vidéo non lisible est sautée. */
    private void lire(int depart) {
        if (ids.isEmpty() || lecteur != null) return;
        lecteur = new WebView(this);
        lecteur.setBackgroundColor(Color.BLACK);
        lecteur.getSettings().setJavaScriptEnabled(true);
        lecteur.getSettings().setDomStorageEnabled(true);
        lecteur.getSettings().setMediaPlaybackRequiresUserGesture(false);
        String html = "<style>body{margin:0;background:#000}#p{width:100vw;height:100vh}</style><div id='p'></div>"
                + PleinEcran.ETIRER + "<script src='https://www.youtube.com/iframe_api'></script><script>"
                + "var v=" + new JSONArray(ids) + ",i=" + depart + ",p,e=0;"
                + "function suite(){i=(i+1)%v.length;p.loadVideoById(v[i]);}"
                + "function onYouTubeIframeAPIReady(){p=new YT.Player('p',{videoId:v[i],"
                + "playerVars:{autoplay:1,playsinline:1},events:{"
                + "onStateChange:function(x){if(x.data==1)e=0;if(x.data==0)suite();},"
                + "onError:function(){if(++e<v.length)suite();}}});}</script>";
        client = LecteurYoutube.charger(lecteur, "https://" + getPackageName(), html);
        addContentView(lecteur, new LinearLayout.LayoutParams(-1, -1));
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        PleinEcran.activer(this, true);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Override
    public void onBackPressed() {
        if (lecteur != null && client.retour(lecteur)) return;
        if (lecteur == null) { super.onBackPressed(); return; }
        ((android.view.ViewGroup) lecteur.getParent()).removeView(lecteur);
        lecteur.destroy();
        lecteur = null;
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        PleinEcran.activer(this, false);
    }

    @Override
    protected void onPause() { super.onPause(); if (lecteur != null) lecteur.onPause(); }

    @Override
    protected void onResume() {
        super.onResume();
        if (lecteur != null) lecteur.onResume();
        else {
            String json = getSharedPreferences("youtube", MODE_PRIVATE).getString("videos", "[]");
            if (!json.equals(affiche)) afficher(json);
        }
    }
}
