package com.example.matv;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

/** TV Célestin : le programme validé, en boucle, avec le bandeau sous l'image. */
public class CelestinActivity extends Activity {

    private final List<String> titres = new ArrayList<>();
    private String pub = "";
    private TextView bandeau;
    private WebView lecteur;
    private LecteurYoutube client;
    private TextView entete, liste;
    private android.widget.ScrollView infos;
    private android.widget.Button taille;
    private boolean grand = true;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        SharedPreferences prog = getSharedPreferences("celestin", MODE_PRIVATE);
        JSONArray ids = new JSONArray();
        // Sans programme validé par l'utilisateur, la chaîne le fabrique elle-même
        if (prog.getBoolean("auto", false) || prog.getString("programme", "[]").equals("[]")) programmeAuto(prog);
        try {
            JSONArray a = new JSONArray(prog.getString("programme", "[]"));
            for (int i = 0; i < a.length(); i++) {
                ids.put(a.getJSONObject(i).getString("id"));
                titres.add(a.getJSONObject(i).getString("titre"));
            }
        } catch (Exception ignore) { }
        if (titres.isEmpty()) {
            Toast.makeText(this, "Aucun film de 50 min à 4 h. Ouvrez « Films » pour actualiser.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        pub = prog.getString("pub", ProgrammeActivity.PUB).replace("\n", "   •   ");
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Color.BLACK);
        page.setFitsSystemWindows(true);

        lecteur = new WebView(this);
        lecteur.setBackgroundColor(Color.BLACK);
        lecteur.getSettings().setJavaScriptEnabled(true);
        lecteur.getSettings().setDomStorageEnabled(true);
        lecteur.getSettings().setMediaPlaybackRequiresUserGesture(false);
        lecteur.addJavascriptInterface(this, "tv");

        bandeau = Ui.texte(this, "", 16, Color.WHITE, true);
        bandeau.setSingleLine(true);
        bandeau.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        bandeau.setMarqueeRepeatLimit(-1);
        bandeau.setHorizontallyScrolling(true);
        bandeau.setBackgroundColor(0xFF8E0F3A);

        entete = Ui.texte(this, "📺 TV Célestin", 16, Ui.JAUNE, true);
        page.addView(entete);
        page.addView(lecteur, new LinearLayout.LayoutParams(-1, 0, 1));
        page.addView(bandeau, new LinearLayout.LayoutParams(-1, -2));
        taille = Ui.bouton(this, "🔽 Réduire", 0x55FFFFFF);
        taille.setOnClickListener(v -> redimensionner());
        page.addView(taille, new LinearLayout.LayoutParams(-1, Ui.dp(this, 40)));
        liste = Ui.texte(this, "", 15, Color.WHITE, false);
        infos = new android.widget.ScrollView(this);
        infos.addView(liste);
        infos.setVisibility(android.view.View.GONE);
        page.addView(infos, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
        entete.setVisibility(android.view.View.GONE);
        courant(0);

        String html = "<style>body{margin:0;background:#000}#p{width:100vw;height:100vh}</style><div id='p'></div>"
                + "<script src='https://www.youtube.com/iframe_api'></script><script>"
                + "var v=" + ids + ",i=0,p,e=0;"
                + "function suite(){i=(i+1)%v.length;tv.courant(i);p.loadVideoById(v[i]);}"
                + "function onYouTubeIframeAPIReady(){p=new YT.Player('p',{videoId:v[0],"
                + "playerVars:{autoplay:1,playsinline:1},events:{"
                + "onStateChange:function(x){if(x.data==1)e=0;if(x.data==0)suite();},"
                + "onError:function(){if(++e<v.length)suite();}}});}</script>";
        client = LecteurYoutube.charger(lecteur, "https://" + getPackageName(), html);
    }

    /** Appelé par le lecteur à chaque changement de vidéo : met le bandeau à jour. */
    @JavascriptInterface
    public void courant(int i) {
        runOnUiThread(() -> {
            int n = titres.size();
            if (i < 0 || i >= n) return;
            bandeau.setText("📢 " + pub + "   •   EN CE MOMENT : " + titres.get(i)
                    + "   •   À SUIVRE : " + titres.get((i + 1) % n)
                    + "   •   ENSUITE : " + titres.get((i + 2) % n) + "          ");
            bandeau.setSelected(true);
            StringBuilder t = new StringBuilder("Programme\n\n");
            for (int k = 0; k < n; k++) t.append(k == i ? "▶ " : "• ").append(titres.get(k)).append("\n\n");
            liste.setText(t);
        });
    }

    /** Grand écran en paysage, ou petit écran avec le programme en dessous. */
    private void redimensionner() {
        grand = !grand;
        taille.setText(grand ? "🔽 Réduire" : "⛶ Agrandir");
        entete.setVisibility(grand ? android.view.View.GONE : android.view.View.VISIBLE);
        infos.setVisibility(grand ? android.view.View.GONE : android.view.View.VISIBLE);
        lecteur.setLayoutParams(grand ? new LinearLayout.LayoutParams(-1, 0, 1)
                : new LinearLayout.LayoutParams(-1, Ui.dp(this, 230)));
        setRequestedOrientation(grand ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
    }

    /** Films et vidéos IA de 50 min à 4 h, les nouveautés d'abord, environ 24 h au total. */
    private void programmeAuto(SharedPreferences prog) {
        try {
            JSONArray videos = new JSONArray(getSharedPreferences("youtube", MODE_PRIVATE).getString("videos", "[]"));
            JSONArray choix = new JSONArray();
            int total = 0;
            for (int passe = 0; passe < 2; passe++)
                for (int i = 0; i < videos.length() && total < 86400; i++) {
                    org.json.JSONObject o = videos.getJSONObject(i);
                    int d = o.optInt("d");
                    if (o.optBoolean("n") != (passe == 0) || d < 50 * 60 || d > 4 * 3600) continue;
                    choix.put(o);
                    total += d;
                }
            prog.edit().putString("programme", choix.toString()).putBoolean("auto", true).apply();
        } catch (Exception ignore) { }
    }

    @Override
    protected void onPause() { super.onPause(); if (lecteur != null) lecteur.onPause(); }

    @Override
    protected void onResume() { super.onResume(); if (lecteur != null) lecteur.onResume(); }

    @Override
    protected void onDestroy() {
        if (lecteur != null) lecteur.destroy();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (client != null && client.retour(lecteur)) return;
        super.onBackPressed();
    }
}
