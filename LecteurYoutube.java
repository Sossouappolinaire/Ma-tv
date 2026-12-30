package com.example.matv;

import android.net.Uri;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** Garde « Se connecter » dans l'application au lieu d'ouvrir le navigateur. */
final class LecteurYoutube extends WebViewClient {

    private final String base, html;
    private boolean connexion;

    private LecteurYoutube(String base, String html) {
        this.base = base;
        this.html = html;
    }

    static LecteurYoutube charger(WebView web, String base, String html) {
        LecteurYoutube client = new LecteurYoutube(base, html);
        // Sans cela, le lecteur intégré ne voit pas le compte connecté
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.setWebViewClient(client);
        client.relancer(web);
        return client;
    }

    private void relancer(WebView web) {
        connexion = false;
        web.loadDataWithBaseURL(base, html, "text/html", "UTF-8", null);
    }

    /** Touche Retour pendant la connexion : revient à la vidéo. */
    boolean retour(WebView web) {
        if (!connexion) return false;
        relancer(web);
        return true;
    }

    @Override
    public boolean shouldOverrideUrlLoading(WebView web, WebResourceRequest demande) {
        Uri u = demande.getUrl();
        String schema = u.getScheme();
        if (!"https".equals(schema) && !"http".equals(schema)) return true;   // pas d'appli externe
        if (demande.isForMainFrame()) connexion = true;
        return false;
    }

    @Override
    public void onPageFinished(WebView web, String url) {
        Uri u = Uri.parse(url);
        String h = u.getHost(), chemin = u.getPath();
        // Connexion terminée : Google renvoie sur YouTube
        if (connexion && h != null && (h.equals("youtube.com") || h.endsWith(".youtube.com"))
                && (chemin == null || !chemin.startsWith("/signin"))) relancer(web);
    }
}
