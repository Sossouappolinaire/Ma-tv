package com.example.matv;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Scanner;

/** Liste des chaînes qui ont un programme, puis les émissions de la chaîne choisie. */
final class Grille {

    static void ouvrir(Activity a) {
        Toast.makeText(a, "Chargement des programmes…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            JSONArray grille = lire();
            a.runOnUiThread(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                if (grille == null || grille.length() == 0) {
                    Toast.makeText(a, grille == null ? "Programmes indisponibles" : "Aucun programme à venir",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                liste(a, grille);
            });
        }).start();
    }

    private static void liste(Activity a, JSONArray grille) {
        String[] noms = new String[grille.length()];
        for (int i = 0; i < noms.length; i++) noms[i] = grille.optJSONObject(i).optString("chaine");
        new AlertDialog.Builder(a)
                .setTitle(noms.length + " chaînes avec programme")
                .setItems(noms, (d, i) -> {
                    JSONObject c = grille.optJSONObject(i);
                    JSONArray e = c.optJSONArray("emissions");
                    StringBuilder t = new StringBuilder();
                    for (int k = 0; e != null && k < e.length(); k++) t.append(e.optString(k)).append("\n\n");
                    String url = c.isNull("url") ? "" : c.optString("url");
                    AlertDialog.Builder fiche = new AlertDialog.Builder(a).setTitle(noms[i]).setMessage(t);
                    if (!url.isEmpty())
                        fiche.setNeutralButton("▶ Regarder", (x, y) -> a.startActivity(
                                new android.content.Intent(a, PlayerActivity.class)
                                        .putExtra("url", url).putExtra("name", noms[i])));
                    fiche
                            .setPositiveButton("Retour", (x, y) -> liste(a, grille))
                            .setNegativeButton("Fermer", null).show();
                })
                .setNegativeButton("Fermer", null)
                .show();
    }

    private static JSONArray lire() {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL("https://nhsdckpvykikrgsntisw.supabase.co/rest/v1/rpc/tv_programmes_grille").openConnection();
            c.setRequestMethod("POST");
            c.setRequestProperty("apikey", "sb_publishable_K8q5huqPUKBj6njcIt11SA_tLay1eqy");
            c.setRequestProperty("Content-Type", "application/json");
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setDoOutput(true);
            try (OutputStream o = c.getOutputStream()) { o.write("{}".getBytes("UTF-8")); }
            if (c.getResponseCode() != 200) return null;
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
