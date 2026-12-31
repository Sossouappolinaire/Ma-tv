package com.example.matv;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URL;
import java.net.URLEncoder;
import java.util.Scanner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** YouTube dans l'application, sans compte : on ouvre une vidéo puis on l'importe. */
public class YoutubeActivity extends Activity {

    private static final Pattern ID = Pattern.compile("(?:[?&]v=|/shorts/|/live/|youtu\\.be/)([A-Za-z0-9_-]{11})");
    private WebView web;
    private Button importer;
    private android.view.View video;   // vidéo en plein écran
    private android.webkit.WebChromeClient.CustomViewCallback finVideo;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setFitsSystemWindows(true);
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient());
        Progression barre = new Progression(this);
        web.setWebChromeClient(new android.webkit.WebChromeClient() {
            @Override
            public void onShowCustomView(android.view.View v, CustomViewCallback fin) {
                if (video != null) { fin.onCustomViewHidden(); return; }
                video = v;
                finVideo = fin;
                v.setBackgroundColor(0xFF000000);
                ((android.view.ViewGroup) getWindow().getDecorView()).addView(v,
                        new android.widget.FrameLayout.LayoutParams(-1, -1));
                setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
                PleinEcran.activer(YoutubeActivity.this, true);
                web.evaluateJavascript("var m=document.querySelector('video');if(m)m.style.objectFit='fill';", null);
            }

            @Override
            public void onHideCustomView() { quitterPleinEcran(); }

            @Override
            public void onProgressChanged(WebView v, int n) {
                barre.setProgress(n);
                barre.setVisibility(n < 100 ? android.view.View.VISIBLE : android.view.View.GONE);
            }
        });
        android.widget.Button films = Ui.bouton(this, "🎞 Mes films", Ui.VIOLET);
        films.setOnClickListener(v -> startActivity(new android.content.Intent(this, FilmsYoutubeActivity.class)));
        LinearLayout haut = new LinearLayout(this);
        haut.addView(Ui.retour(this), new LinearLayout.LayoutParams(0, -2, 1));
        haut.addView(films, new LinearLayout.LayoutParams(0, -2, 1));
        page.addView(haut);
        page.addView(barre, new LinearLayout.LayoutParams(-1, -2));
        String recherche = getIntent().getStringExtra("recherche");
        web.loadUrl(recherche == null || recherche.isEmpty() ? "https://m.youtube.com"
                : "https://m.youtube.com/results?search_query=" + android.net.Uri.encode(recherche));
        importer = Ui.bouton(this, "➕ Importer cette vidéo", Ui.VIOLET);
        importer.setOnClickListener(v -> importer());
        page.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        page.addView(importer);
        setContentView(page);
    }

    private void importer() {
        Matcher m = ID.matcher(String.valueOf(web.getUrl()));
        if (!m.find()) { dire("Ouvrez d'abord une vidéo."); return; }
        String id = m.group(1);
        Ui.occupe(importer, "Importation…");
        new Thread(() -> {
            try {
                // Titre public de la vidéo : ni compte ni clé
                String adresse = "https://www.youtube.com/oembed?format=json&url="
                        + URLEncoder.encode("https://www.youtube.com/watch?v=" + id, "UTF-8");
                String titre;
                try (Scanner s = new Scanner(flux(adresse), "UTF-8")) {
                    titre = new JSONObject(s.useDelimiter("\\A").next()).getString("title");
                }
                runOnUiThread(() -> { Ui.libre(importer); enregistrer(id, titre); });
            } catch (Exception e) {
                runOnUiThread(() -> { Ui.libre(importer); dire("Impossible d'importer cette vidéo."); });
            }
        }).start();
    }

    /** Avec délai maximal, pour que la roue ne tourne pas sans fin. */
    private static java.io.InputStream flux(String adresse) throws java.io.IOException {
        java.net.URLConnection c = new URL(adresse).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        return c.getInputStream();
    }

    private void enregistrer(String id, String titre) {
        try {
            JSONArray a = new JSONArray(getSharedPreferences("youtube", MODE_PRIVATE).getString("videos", "[]"));
            for (int i = 0; i < a.length(); i++)
                if (id.equals(a.getJSONObject(i).getString("id"))) { dire("Déjà importée."); return; }
            a.put(new JSONObject().put("id", id).put("titre", titre).put("m", true));
            getSharedPreferences("youtube", MODE_PRIVATE).edit().putString("videos", a.toString()).apply();
            dire("✅ Importée : " + titre);
        } catch (Exception e) {
            dire("Enregistrement impossible.");
        }
    }

    private void dire(String t) { Toast.makeText(this, t, Toast.LENGTH_SHORT).show(); }

    private void quitterPleinEcran() {
        if (video == null) return;
        ((android.view.ViewGroup) getWindow().getDecorView()).removeView(video);
        video = null;
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        PleinEcran.activer(this, false);
        web.evaluateJavascript("var m=document.querySelector('video');if(m)m.style.objectFit='';", null);
        finVideo.onCustomViewHidden();
    }

    @Override
    public void onBackPressed() {
        if (video != null) quitterPleinEcran();
        else if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onPause() { super.onPause(); web.onPause(); }

    @Override
    protected void onResume() { super.onResume(); web.onResume(); }

    @Override
    protected void onDestroy() { web.destroy(); super.onDestroy(); }
}
