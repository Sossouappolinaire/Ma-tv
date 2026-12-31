package com.example.matv;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Scanner;

/** TV Sossou : suit toute seule la grille du serveur (journaux, émissions, publicités, films et séries). */
public class SossouActivity extends Activity {

    private final Handler horloge = new Handler(Looper.getMainLooper());
    private final Runnable tic = this::suivre;
    private ExoPlayer lecteur;
    private TextView titre, ecranPub, bande;
    private JSONArray grille = new JSONArray();
    private String enCours = "";
    private final Runnable relance = () -> { enCours = ""; suivre(); };
    private long luLe = 0, importeLe = 0, debutEmission = 0;
    private boolean aCaler;
    private static volatile long decalage = 0;   // heure du serveur - heure du téléphone
    private String secours = "";
    private boolean actif;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout page = new FrameLayout(this);
        page.setBackgroundColor(Color.BLACK);
        PlayerView vue = new PlayerView(this);
        vue.setUseController(false);
        page.addView(vue, new FrameLayout.LayoutParams(-1, -1));
        ecranPub = Ui.texte(this, "", 26, Color.WHITE, true);
        ecranPub.setGravity(Gravity.CENTER);
        ecranPub.setBackgroundColor(0xFF8E0F3A);
        ecranPub.setVisibility(android.view.View.GONE);
        page.addView(ecranPub, new FrameLayout.LayoutParams(-1, -1));
        titre = Ui.texte(this, "TV Sossou · chargement…", 16, Color.WHITE, true);
        titre.setBackgroundColor(0x99000000);
        page.addView(titre, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START));
        bande = Ui.texte(this, "", 18, Color.WHITE, true);
        bande.setBackgroundColor(0xCC000000);
        bande.setSingleLine(true);
        bande.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
        bande.setMarqueeRepeatLimit(-1);
        bande.setSelected(true);   // fait défiler le texte
        bande.setVisibility(android.view.View.GONE);
        page.addView(bande, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        setContentView(page);
        PleinEcran.activer(this, true);

        lecteur = new ExoPlayer.Builder(this).build();
        vue.setPlayer(lecteur);
        lecteur.addListener(new Player.Listener() {
            @Override
            public void onPlayerError(PlaybackException e) {
                if (secours.isEmpty()) {
                    titre.setText("TV Sossou · chaîne indisponible, nouvel essai…");
                    horloge.removeCallbacks(relance);
                    horloge.postDelayed(relance, 30000);
                    return;
                }
                String autre = secours;
                secours = "";
                titre.setText("TV Sossou · chaîne de remplacement");
                jouer(autre);
            }

            @Override
            public void onPlaybackStateChanged(int etat) {
                if (etat == Player.STATE_READY && aCaler) {
                    aCaler = false;
                    // vidéo enregistrée : on reprend au point prévu par l'horaire (jamais pour un direct)
                    long ecoule = System.currentTimeMillis() + decalage - debutEmission;
                    if (!lecteur.isCurrentMediaItemLive() && ecoule > 10000 && ecoule < lecteur.getDuration())
                        lecteur.seekTo(ecoule);
                } else if (etat == Player.STATE_ENDED && !secours.isEmpty()) {
                    String autre = secours;
                    secours = "";
                    jouer(autre);   // la vidéo finit avant l'horaire : on meuble avec la chaîne de secours
                }
            }
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        actif = true;
        enCours = "";
        suivre();
    }

    @Override
    protected void onStop() {
        super.onStop();
        actif = false;
        horloge.removeCallbacks(tic);
        horloge.removeCallbacks(relance);
        lecteur.stop();
    }

    @Override
    protected void onDestroy() {
        lecteur.release();
        super.onDestroy();
    }

    private void jouer(String url) {
        lecteur.setMediaItem(MediaItem.fromUri(url));
        lecteur.prepare();
        lecteur.play();
    }

    private void suivre() {
        horloge.removeCallbacks(tic);
        if (!actif) return;
        long local = System.currentTimeMillis();
        if (local - importeLe > 3600000) {   // programmes importés sans appuyer sur un bouton
            importeLe = local;
            Publicites.importerProgrammes();
        }
        if (local - luLe > 120000) {
            luLe = local;
            new Thread(() -> {
                JSONArray g = lire();
                runOnUiThread(() -> {
                    if (g == null) luLe = System.currentTimeMillis() - 90000;   // nouvel essai dans 30 s
                    else { grille = g; suivre(); }
                });
            }).start();
        }
        long maintenant = System.currentTimeMillis() + decalage;
        boolean trouve = false;
        for (int i = 0; i < grille.length(); i++) {
            JSONObject p = grille.optJSONObject(i);
            if (p == null || p.optLong("debut") > maintenant || p.optLong("fin") <= maintenant) continue;
            trouve = true;
            // toute correction de la grille (chaîne, titre, type) est prise en compte
            String cle = p.optLong("debut") + "|" + p.optString("type") + "|" + p.optString("url") + "|" + p.optString("titre");
            if (cle.equals(enCours)) break;
            enCours = cle;
            horloge.removeCallbacks(relance);
            titre.setText("TV Sossou · " + p.optString("titre"));
            boolean pub = "publicite".equals(p.optString("type"));
            ecranPub.setVisibility(pub ? android.view.View.VISIBLE : android.view.View.GONE);
            if (pub) {
                secours = "";
                aCaler = false;
                lecteur.stop();
                String annonces = Publicites.texte(this);
                ecranPub.setText(annonces.isEmpty() ? "Publicité" : annonces.replace("   •   ", "\n\n"));
                Publicites.rafraichir(this, null);
            } else {
                secours = p.optString("secours");
                debutEmission = p.optLong("debut");
                aCaler = true;
                jouer(p.optString("url"));
            }
            break;
        }
        if (!trouve && grille.length() > 0 && !"vide".equals(enCours)) {
            enCours = "vide";   // trou dans la grille : l'émission terminée ne continue pas
            secours = "";
            horloge.removeCallbacks(relance);
            lecteur.stop();
            titre.setText("TV Sossou");
            ecranPub.setText("Reprise des programmes dans un instant");
            ecranPub.setVisibility(android.view.View.VISIBLE);
        }
        // bande toujours visible (sauf écran de publicité) : annonce de la grille, sinon annonces de la base
        Publicites.rafraichir(this, null);
        long t = System.currentTimeMillis() + decalage;
        String texte = "";
        for (int i = 0; i < grille.length(); i++) {
            JSONObject p = grille.optJSONObject(i);
            if (p == null || p.isNull("annonce")) continue;
            if (p.optLong("annonce_debut") <= t && t < p.optLong("annonce_fin")) texte = p.optString("annonce");
        }
        if (texte.isEmpty()) texte = Publicites.texte(this);
        annoncer(ecranPub.getVisibility() == android.view.View.VISIBLE ? "" : texte);
        horloge.postDelayed(tic, 5000);
    }

    /** Bande défilante du bas ; vide = cachée. */
    private void annoncer(String texte) {
        bande.setVisibility(texte.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
        if (!texte.contentEquals(bande.getText())) bande.setText(texte);
    }

    /** Grille du serveur ; null si indisponible. */
    static JSONArray lire() {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL("https://nhsdckpvykikrgsntisw.supabase.co/rest/v1/rpc/tv_sossou_programme").openConnection();
            c.setRequestMethod("POST");
            c.setRequestProperty("apikey", "sb_publishable_K8q5huqPUKBj6njcIt11SA_tLay1eqy");
            c.setRequestProperty("Content-Type", "application/json");
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setDoOutput(true);
            try (OutputStream o = c.getOutputStream()) { o.write("{}".getBytes("UTF-8")); }
            if (c.getResponseCode() != 200) return null;
            if (c.getDate() > 0) decalage = c.getDate() - System.currentTimeMillis();
            try (Scanner s = new Scanner(c.getInputStream(), "UTF-8")) {
                return new JSONArray(s.useDelimiter("\\A").next());
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }
}
