package com.example.matv;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.Toast;

/** Le site TikTok dans Ma TV : connexion au compte, vidéos, et envoi de fichiers. */
public class TikTokActivity extends Activity {

    private static final int FICHIER = 1;
    private WebView web;
    private LinearLayout haut;
    private boolean grand;                   // barres masquées
    private ValueCallback<Uri[]> choix;      // fichier attendu par la page
    private android.view.View video;         // vidéo en plein écran
    private WebChromeClient.CustomViewCallback finVideo;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setFitsSystemWindows(true);

        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setMediaPlaybackRequiresUserGesture(false);
        // Se présenter comme un ordinateur : site en grand écran, adapté à la télé, avec connexion par code QR
        web.getSettings().setUserAgentString(web.getSettings().getUserAgentString()
                .replaceFirst("\\(.*?\\)", "(Windows NT 10.0; Win64; x64)")
                .replace("Version/4.0 ", "").replace("Mobile ", ""));
        web.getSettings().setUseWideViewPort(true);
        web.getSettings().setLoadWithOverviewMode(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                // TikTok tente d'ouvrir son application (snssdk://, intent://, market://) : on reste ici
                String schema = String.valueOf(r.getUrl().getScheme());
                return !schema.equals("https") && !schema.equals("http");
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> retour, FileChooserParams p) {
                if (choix != null) choix.onReceiveValue(null);
                choix = retour;
                try {
                    startActivityForResult(p.createIntent(), FICHIER);
                } catch (Exception e) {
                    choix = null;
                    Toast.makeText(TikTokActivity.this, "Impossible de choisir un fichier.", Toast.LENGTH_SHORT).show();
                    return false;
                }
                return true;
            }

            @Override
            public void onShowCustomView(android.view.View v, CustomViewCallback f) {
                if (video != null) { f.onCustomViewHidden(); return; }
                video = v;
                finVideo = f;
                v.setBackgroundColor(0xFF000000);
                ((android.view.ViewGroup) getWindow().getDecorView()).addView(v,
                        new android.widget.FrameLayout.LayoutParams(-1, -1));
                PleinEcran.activer(TikTokActivity.this, true);
            }

            @Override
            public void onHideCustomView() { quitterPleinEcran(); }
        });

        android.widget.Button connexion = Ui.bouton(this, "👤 Se connecter", Ui.VIOLET);
        connexion.setOnClickListener(v -> web.loadUrl("https://www.tiktok.com/login/qrcode"));
        android.widget.Button publier = Ui.bouton(this, "➕ Publier", Ui.VIOLET);
        publier.setOnClickListener(v -> web.loadUrl("https://www.tiktok.com/upload"));
        android.widget.Button agrandir = Ui.bouton(this, "⛶ Plein écran", Ui.TXT);
        agrandir.setOnClickListener(v -> agrandir(true));
        haut = new LinearLayout(this);
        haut.addView(Ui.retour(this), new LinearLayout.LayoutParams(0, -2, 1));
        haut.addView(connexion, new LinearLayout.LayoutParams(0, -2, 1));
        haut.addView(publier, new LinearLayout.LayoutParams(0, -2, 1));
        haut.addView(agrandir, new LinearLayout.LayoutParams(0, -2, 1));
        page.addView(haut);
        page.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
        web.loadUrl("https://www.tiktok.com/foryou");
    }

    /** Plein écran : la page TikTok prend tout ; la touche Retour du téléphone ramène les boutons. */
    private void agrandir(boolean oui) {
        grand = oui;
        haut.setVisibility(oui ? android.view.View.GONE : android.view.View.VISIBLE);
        PleinEcran.activer(this, oui);
        if (oui) Toast.makeText(this, "Touche Retour pour quitter le plein écran", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onWindowFocusChanged(boolean actif) {
        super.onWindowFocusChanged(actif);
        if (actif && (grand || video != null)) PleinEcran.activer(this, true);
    }

    @Override
    protected void onActivityResult(int code, int resultat, Intent data) {
        if (code != FICHIER || choix == null) return;
        choix.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultat, data));
        choix = null;
    }

    private void quitterPleinEcran() {
        if (video == null) return;
        ((android.view.ViewGroup) getWindow().getDecorView()).removeView(video);
        video = null;
        PleinEcran.activer(this, grand);
        finVideo.onCustomViewHidden();
    }

    @Override
    public void onBackPressed() {
        if (video != null) quitterPleinEcran();
        else if (grand) agrandir(false);
        else if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (web != null) web.onPause();
        CookieManager.getInstance().flush();   // garde la connexion au compte
    }

    @Override
    protected void onResume() { super.onResume(); if (web != null) web.onResume(); }

    @Override
    protected void onDestroy() { if (web != null) web.destroy(); super.onDestroy(); }
}
