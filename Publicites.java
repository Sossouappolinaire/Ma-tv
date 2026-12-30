package com.example.matv;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Scanner;

/** Annonces du bandeau : elles viennent uniquement de la base (table tv_publicites). */
final class Publicites {

    private static long dernierEssai = 0;

    /** Dernières annonces reçues, prêtes à défiler. Vide s'il n'y en a aucune. */
    static String texte(Context c) {
        return c.getSharedPreferences("publicites", Context.MODE_PRIVATE).getString("texte", "");
    }

    /** Relit la base (au plus une fois par minute), puis appelle « apres » sur l'écran. */
    static void rafraichir(Context contexte, Runnable apres) {
        long maintenant = System.currentTimeMillis();
        if (maintenant - dernierEssai < 60000) return;
        dernierEssai = maintenant;
        SharedPreferences p = contexte.getApplicationContext().getSharedPreferences("publicites", Context.MODE_PRIVATE);
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL("https://nhsdckpvykikrgsntisw.supabase.co/rest/v1/rpc/tv_publicites_public").openConnection();
                c.setRequestMethod("POST");
                c.setRequestProperty("apikey", "sb_publishable_K8q5huqPUKBj6njcIt11SA_tLay1eqy");
                c.setRequestProperty("Content-Type", "application/json");
                c.setConnectTimeout(15000);
                c.setReadTimeout(15000);
                c.setDoOutput(true);
                try (OutputStream o = c.getOutputStream()) { o.write("{}".getBytes("UTF-8")); }
                if (c.getResponseCode() != 200) return;
                try (Scanner s = new Scanner(c.getInputStream(), "UTF-8")) {
                    JSONArray a = new JSONArray(s.useDelimiter("\\A").next());
                    StringBuilder b = new StringBuilder();
                    for (int i = 0; i < a.length(); i++)
                        b.append(i > 0 ? "   •   " : "").append("📢 ").append(a.getString(i).replace('\n', ' '));
                    for (String annonce : programmes())
                        b.append(b.length() > 0 ? "   •   " : "").append(annonce);
                    p.edit().putString("texte", b.toString()).apply();
                    if (apres != null) new Handler(Looper.getMainLooper()).post(apres);
                }
            } catch (Exception ignored) {
                // hors connexion : on garde les dernières annonces reçues
            } finally {
                if (c != null) c.disconnect();
            }
        }).start();
    }

    /** Prochaines émissions des chaînes (table tv_programmes). Liste vide si indisponible. */
    private static java.util.List<String> programmes() {
        SossouActivity.lire();   // prépare la grille TV Sossou du jour avant les annonces
        java.util.List<String> annonces = new java.util.ArrayList<>();
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL("https://nhsdckpvykikrgsntisw.supabase.co/rest/v1/rpc/tv_programmes_a_venir").openConnection();
            c.setRequestMethod("POST");
            c.setRequestProperty("apikey", "sb_publishable_K8q5huqPUKBj6njcIt11SA_tLay1eqy");
            c.setRequestProperty("Content-Type", "application/json");
            c.setConnectTimeout(15000);
            c.setReadTimeout(15000);
            c.setDoOutput(true);
            try (OutputStream o = c.getOutputStream()) { o.write("{}".getBytes("UTF-8")); }
            if (c.getResponseCode() != 200) return annonces;
            try (Scanner s = new Scanner(c.getInputStream(), "UTF-8")) {
                JSONArray a = new JSONArray(s.useDelimiter("\\A").next());
                for (int i = 0; i < a.length(); i++) annonces.add("🕒 " + a.getString(i));
            }
        } catch (Exception ignored) {
            // hors connexion : pas d'émissions cette fois
        } finally {
            if (c != null) c.disconnect();
        }
        return annonces;
    }

    /** Demande au serveur d'importer les programmes, un guide après l'autre. Aucune clé secrète ici. */
    static void importerProgrammes() {
        new Thread(() -> {
            for (String guide : new String[]{"FR1", "DE1", "US2", "UK1", "CA2", "NG1", "PLUTOFR"}) {
                HttpURLConnection c = null;
                try {
                    c = (HttpURLConnection) new URL(
                            "https://nhsdckpvykikrgsntisw.supabase.co/functions/v1/importer-programmes?guide=" + guide)
                            .openConnection();
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(150000);
                    c.getResponseCode();
                } catch (Exception ignored) {
                    // hors connexion : on réessaiera au prochain appui
                } finally {
                    if (c != null) c.disconnect();
                }
            }
        }).start();
    }
}
