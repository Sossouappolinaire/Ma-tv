package com.example.matv;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

/** TV Célestin : diffusion en direct selon les horaires de la grille. */
public class CelestinActivity extends Activity {

    private final Handler horloge = new Handler(Looper.getMainLooper());
    private TextView bandeau, liste;
    private WebView lecteur;
    private LecteurYoutube client;
    private ScrollView infos;
    private Button taille;
    private LinearLayout barre;
    private android.widget.FrameLayout cadre;
    private boolean toucheReduit;
    private boolean grand = true;
    private final Runnable cacherBarre = () -> { if (grand) barre.setVisibility(View.GONE); };
    private String joue = "";
    private int erreurs;

    private final Runnable verifier = new Runnable() {
        @Override public void run() {
            diffuser();
            horloge.postDelayed(this, 20000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Planning.completer(this);
        JSONObject direct = Planning.enCours(this);
        if (direct == null) {
            Toast.makeText(this, "Aucun film à diffuser : tous ont déjà été programmés. Actualisez « Mes films » dans YouTube.",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Color.BLACK);

        // La vidéo remplit le cadre ; logo, boutons et bandeau sont posés dessus
        android.widget.FrameLayout cadre = new android.widget.FrameLayout(this);
        this.cadre = cadre;
        LinearLayout coin = new LinearLayout(this);
        Ui.logo(coin, "Ce");

        barre = new LinearLayout(this);
        barre.setVisibility(View.GONE);             // aucun bouton en plein écran
        Button retour = Ui.bouton(this, "← Retour", 0x99444444);
        retour.setOnClickListener(v -> finish());
        taille = Ui.bouton(this, "🔽 Réduire", 0x99444444);
        taille.setOnClickListener(v -> redimensionner());
        barre.addView(retour);
        barre.addView(taille);

        lecteur = new WebView(this);
        lecteur.setBackgroundColor(Color.BLACK);
        lecteur.getSettings().setJavaScriptEnabled(true);
        lecteur.getSettings().setDomStorageEnabled(true);
        lecteur.getSettings().setMediaPlaybackRequiresUserGesture(false);
        lecteur.addJavascriptInterface(this, "tv");
        // En plein écran, un toucher affiche ou cache les boutons
        lecteur.setOnTouchListener((v, e) -> {
            if (!grand) return false;
            if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
                horloge.removeCallbacks(cacherBarre);
                if (barre.getVisibility() == View.VISIBLE) barre.setVisibility(View.GONE);
                else {
                    barre.setVisibility(View.VISIBLE);
                    horloge.postDelayed(cacherBarre, 5000);
                }
            }
            return true;
        });
        cadre.addView(lecteur, new android.widget.FrameLayout.LayoutParams(-1, -1));
        cadre.addView(coin, new android.widget.FrameLayout.LayoutParams(-2, -2));
        cadre.addView(barre, new android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END));

        bandeau = Ui.texte(this, "", 16, Color.WHITE, true);
        bandeau.setSingleLine(true);
        bandeau.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        bandeau.setMarqueeRepeatLimit(-1);
        bandeau.setHorizontallyScrolling(true);
        bandeau.setBackgroundColor(0xFF8E0F3A);
        bandeau.setGravity(Gravity.CENTER_VERTICAL);
        cadre.addView(bandeau, new android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        page.addView(cadre, new LinearLayout.LayoutParams(-1, 0, 1));

        liste = Ui.texte(this, "", 15, Color.WHITE, false);
        infos = new ScrollView(this);
        infos.addView(liste);
        infos.setVisibility(View.GONE);
        page.addView(infos, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
        ecranEntier(true);

        joue = direct.optString("id");
        long depuis = (System.currentTimeMillis() - direct.optLong("h")) / 1000;
        String html = "<style>body{margin:0;background:#000}#p{width:100vw;height:100vh}</style><div id='p'></div>"
                + PleinEcran.ETIRER + "<script src='https://www.youtube.com/iframe_api'></script><script>"
                + "var p,v=" + JSONObject.quote(joue) + ";"
                + "function jouer(i,s){v=i;p.loadVideoById(i,s);}"
                + "function onYouTubeIframeAPIReady(){p=new YT.Player('p',{videoId:v,"
                + "playerVars:{autoplay:1,playsinline:1,controls:0,start:" + depuis + "},events:{"
                + "onStateChange:function(x){if(x.data==1)tv.lecture();if(x.data==0)tv.fini(v,false);},"
                + "onError:function(){tv.fini(v,true);}}});}</script>";
        client = LecteurYoutube.charger(lecteur, "https://" + getPackageName(), html);
        ecrire();
    }

    @JavascriptInterface
    public void lecture() { runOnUiThread(() -> erreurs = 0); }

    @JavascriptInterface
    public void fini(String id, boolean erreur) {
        runOnUiThread(() -> {
            if (!id.equals(joue)) return;
            if (erreur && ++erreurs > 3) {      // sans doute un problème de connexion : on garde la grille
                Toast.makeText(this, "Lecture impossible : vérifiez la connexion.", Toast.LENGTH_LONG).show();
                return;
            }
            Planning.terminer(this, id);
            diffuser();
        });
    }

    /** Passe au film prévu à cette heure. */
    private void diffuser() {
        Planning.completer(this);
        JSONObject direct = Planning.enCours(this);
        String id = direct == null ? "" : direct.optString("id");
        if (!id.equals(joue)) {
            joue = id;
            if (direct == null) lecteur.evaluateJavascript("if(p)p.stopVideo()", null);
            else lecteur.evaluateJavascript("jouer(" + JSONObject.quote(id) + ","
                    + (System.currentTimeMillis() - direct.optLong("h")) / 1000 + ")", null);
        }
        ecrire();
    }

    /** Bandeau et programme du jour. */
    private void ecrire() {
        long maintenant = System.currentTimeMillis();
        String aujourdHui = Planning.jour(maintenant);
        StringBuilder b = new StringBuilder(Publicites.texte(this));
        Publicites.rafraichir(this, this::ecrire);
        StringBuilder t = new StringBuilder("Programme du " + aujourdHui + "\n\n");
        int suivants = 0;
        for (JSONObject o : Planning.tout(this)) {
            long h = o.optLong("h");
            boolean direct = o.optString("id").equals(joue);
            if (direct) b.append("   •   🔴 EN DIRECT : ").append(o.optString("titre"));
            else if (h > maintenant && suivants++ < 2)
                b.append("   •   ").append(Planning.heure(h)).append(" : ").append(o.optString("titre"));
            if (Planning.jour(h).equals(aujourdHui))
                t.append(direct ? "🔴 " : "").append(Planning.heure(h)).append("  ").append(o.optString("titre")).append("\n\n");
        }
        if (joue.isEmpty()) b.append("   •   Programme terminé");
        String texte = b.append("          ").toString();
        if (!texte.contentEquals(bandeau.getText())) bandeau.setText(texte);
        bandeau.setSelected(true);
        liste.setText(t);
    }

    /** Grand écran en paysage, ou petit écran avec le programme en dessous. */
    private void redimensionner() {
        grand = !grand;
        taille.setText(grand ? "🔽 Réduire" : "⛶ Plein écran");
        infos.setVisibility(grand ? View.GONE : View.VISIBLE);
        barre.setVisibility(grand ? View.GONE : View.VISIBLE);
        horloge.removeCallbacks(cacherBarre);
        cadre.setLayoutParams(grand ? new LinearLayout.LayoutParams(-1, 0, 1)
                : new LinearLayout.LayoutParams(-1, Ui.dp(this, 230)));
        setRequestedOrientation(grand ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        ecranEntier(grand);
    }

    private void ecranEntier(boolean oui) {
        PleinEcran.activer(this, oui);
    }

    @Override
    public void onWindowFocusChanged(boolean actif) {
        super.onWindowFocusChanged(actif);
        if (actif && grand) ecranEntier(true);
    }

    @Override
    protected void onPause() {
        super.onPause();
        horloge.removeCallbacks(verifier);
        if (lecteur != null) lecteur.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (lecteur == null) return;
        lecteur.onResume();
        horloge.postDelayed(verifier, 5000);
    }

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
