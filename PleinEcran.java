package com.example.matv;

import android.app.Activity;
import android.os.Build;
import android.view.View;
import android.view.WindowManager;

/** Plein écran commun à tous les lecteurs : sans barres du téléphone, image sur toute la surface. */
final class PleinEcran {

    /** À ajouter à une page qui contient un lecteur YouTube : étire la vidéo pour remplir l'écran. */
    static final String ETIRER = "<style>html,body{overflow:hidden}</style><script>"
            + "function etirer(){var f=document.querySelector('iframe');if(!f||!innerHeight)return;"
            + "var r=innerWidth/innerHeight/(16/9);"
            + "f.style.transform=r>1?'scaleX('+r+')':'scaleY('+(1/r)+')';}"
            + "addEventListener('resize',etirer);setInterval(etirer,1000);</script>";

    static void activer(Activity a, boolean oui) {
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams p = a.getWindow().getAttributes();
            p.layoutInDisplayCutoutMode = oui
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
            a.getWindow().setAttributes(p);
        }
        a.getWindow().getDecorView().setSystemUiVisibility(oui
                ? View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                  | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                  | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                : 0);
    }
}
