package com.example.matv;

import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.Scanner;

/** Lit le programme de TV Kouamé (clé publique « publishable »). */
final class Supabase {

    static JSONObject tvPlanning() {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL("https://ooccarepvhiqireyxjdl.supabase.co/rest/v1/rpc/tv_planning_public").openConnection();
            c.setRequestMethod("POST");
            c.setRequestProperty("apikey", "sb_publishable_jCxBMntWstbkdcRdsi4EVA_Tl-X4Jt6");
            c.setRequestProperty("Content-Type", "application/json");
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setDoOutput(true);
            try (OutputStream o = c.getOutputStream()) { o.write("{}".getBytes("UTF-8")); }
            if (c.getResponseCode() != 200) return null;
            try (Scanner s = new Scanner(c.getInputStream(), "UTF-8")) {
                return new JSONObject(s.useDelimiter("\\A").next());
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    static String duree(long ms) {
        if (ms <= 0) return "durée inconnue";
        long s = (ms + 500) / 1000;
        long hh = s / 3600, mm = (s % 3600) / 60, ss = s % 60;
        if (hh > 0) return String.format(Locale.FRANCE, "%d h %02d min %02d s", hh, mm, ss);
        if (mm > 0) return String.format(Locale.FRANCE, "%d min %02d s", mm, ss);
        return ss + " s";
    }
}
